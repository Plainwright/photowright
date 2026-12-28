import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// Release signing. The key never goes into git: Gradle reads where it is and its passwords from these Gradle
// properties or environment variables. Without PW_KEYSTORE_PATH, assembleRelease builds an unsigned APK, which is
// what contributors and F-Droid build from a clean checkout.
val releaseSigning = listOf("PW_KEYSTORE_PATH", "PW_KEYSTORE_PASS", "PW_KEY_ALIAS", "PW_KEY_PASS").associateWith {
    providers.gradleProperty(it).orElse(providers.environmentVariable(it)).orNull?.takeIf(String::isNotBlank)
}

/** The kinds of phones the engine is built for: 64-bit ones, and the older 32-bit ones. */
val phones = providers.gradleProperty("PW_ABIS").getOrElse("arm64-v8a,armeabi-v7a").split(',')

android {
    namespace = "app.plainwright.photo"
    compileSdk = 36

    defaultConfig {
        // Never change the application ID after the first release.
        applicationId = "app.plainwright.photo"
        minSdk = 28 // Android 9
        targetSdk = 36 // Android 16
        // Raise versionCode by 1 for every release; versionName follows CHANGELOG.md.
        versionCode = 7
        versionName = "0.2.0"
        // Libraries come with parts for other kinds too. Without the engine the app couldn't run there, so it doesn't offer itself.
        ndk { abiFilters += phones }
    }

    packaging {
        dex {
            // Compressed in the APK: a download about half as big. The phone unpacks the code once, when it installs the app.
            useLegacyPackaging = true
        }
        // The engine too.
        jniLibs { useLegacyPackaging = true }
    }

    androidResources {
        localeFilters += listOf("en")
    }

    // Leave out the list of libraries the build would otherwise add to the APK's signing block, encrypted with a key
    // only Google can read. F-Droid asks apps to turn it off.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        val keystore = releaseSigning["PW_KEYSTORE_PATH"]
        if (keystore != null) {
            val missing = releaseSigning.filterValues { it == null }.keys
            if (missing.isNotEmpty()) {
                throw GradleException(
                    "PW_KEYSTORE_PATH is set, so release builds are signed, but these are missing: ${missing.joinToString()}"
                )
            }
            create("release") {
                storeFile = file(keystore)
                storePassword = releaseSigning["PW_KEYSTORE_PASS"]
                keyAlias = releaseSigning["PW_KEY_ALIAS"]
                keyPassword = releaseSigning["PW_KEY_PASS"]
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Unsigned unless the four PW_ settings above are given.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    jvmToolchain(17)
}

/**
 * Builds the engine in rust/ with cargo: for each of [abis] into [out], or, when there are none, for this computer, where the unit tests
 * call it.
 */
abstract class Cargo @Inject constructor(private val run: ExecOperations) : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val code: ConfigurableFileCollection
    @get:Input abstract val abis: ListProperty<String>
    @get:Internal abstract val folder: DirectoryProperty
    @get:Internal abstract val target: DirectoryProperty
    @get:Internal abstract val ndk: Property<String>
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun build() {
        val to = out.get().asFile
        to.deleteRecursively()
        to.mkdirs()
        if (abis.get().isEmpty()) {
            cargo(emptyMap(), "build")
            target.get().dir("debug").asFile.listFiles().orEmpty().filter { it.name in setOf("photowright.dll", "libphotowright.so", "libphotowright.dylib") }.forEach { it.copyTo(File(to, it.name)) }
            return
        }
        val home = File(ndk.orNull ?: throw GradleException("The engine needs the Android NDK. Set ANDROID_NDK_HOME, or PW_NDK in gradle.properties."))
        val tools = File(home, "toolchains/llvm/prebuilt").listFiles().orEmpty().firstOrNull()?.resolve("bin") ?: throw GradleException("There is no NDK in $home")
        val windows = System.getProperty("os.name").startsWith("Windows")
        for (abi in abis.get()) {
            val (triple, clang) = TRIPLES[abi] ?: throw GradleException("Unknown ABI $abi")
            val linker = File(tools, "$clang$MIN_SDK-clang" + if (windows) ".cmd" else "")
            cargo(mapOf("CARGO_TARGET_" + triple.uppercase().replace('-', '_') + "_LINKER" to linker.path), "build", "--release", "--target", triple)
            target.get().file("$triple/release/libphotowright.so").asFile.copyTo(File(to, "$abi/libphotowright.so"))
        }
    }

    private fun cargo(also: Map<String, String>, vararg words: String) {
        run.exec {
            workingDir = folder.get().asFile
            environment(also + ("CARGO_TARGET_DIR" to target.get().asFile.path))
            commandLine(listOf("cargo") + words + "--locked")
        }
    }

    private companion object {
        const val MIN_SDK = 28
        val TRIPLES = mapOf("arm64-v8a" to ("aarch64-linux-android" to "aarch64-linux-android"), "armeabi-v7a" to ("armv7-linux-androideabi" to "armv7a-linux-androideabi"), "x86_64" to ("x86_64-linux-android" to "x86_64-linux-android"))
    }
}

fun Cargo.engine(vararg kinds: String) {
    val rust = rootProject.layout.projectDirectory.dir("rust")
    code.from(rust.dir("src"), rust.file("Cargo.toml"), rust.file("Cargo.lock"))
    folder.set(rust)
    target.set(layout.dir(providers.environmentVariable("CARGO_TARGET_DIR").orElse(rust.dir("target").asFile.path).map(::File)))
    ndk.set(providers.gradleProperty("PW_NDK").orElse(providers.environmentVariable("ANDROID_NDK_HOME")).orElse(providers.environmentVariable("ANDROID_NDK_LATEST_HOME")))
    abis.set(kinds.toList())
}

val engineForPhones = tasks.register<Cargo>("engineForPhones") {
    engine(*phones.toTypedArray())
}
val engineForTests = tasks.register<Cargo>("engineForTests") {
    engine()
    out.set(layout.buildDirectory.dir("engine"))
}

androidComponents.onVariants { it.sources.jniLibs?.addGeneratedSourceDirectory(engineForPhones, Cargo::out) }
tasks.withType<Test>().configureEach {
    dependsOn(engineForTests)
    jvmArgs("-Djava.library.path=" + layout.buildDirectory.dir("engine").get().asFile.path)
}

dependencies {
    implementation(project(":common"))

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}

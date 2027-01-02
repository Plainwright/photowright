![PhotoWright: a free, open-source Android app with no ads, no paywalls and no account. In development.](assets/banner.png)

# PhotoWright

A free, open-source photo editor for Android, part of [Plainwright](https://plainwright.app): everyday apps with no ads, no paywalls and no account.

> **Status: in development, version 0.2.0.** Signed APKs are on the [Releases](https://github.com/Plainwright/photowright/releases) page. Your work on a home page, removing things, cutting out a person or a thing, filters, light and colour, cropping, text, borders, collages, and saving or sharing in any size work. The features below are the plan and may change before release.
> To hear when it's out, join the list at [plainwright.app](https://plainwright.app/#join).

PhotoWright is a photo editor for everyday edits: crop, fix, retouch, cut out and add text. Every tool is free and exports have no watermark.

It's an alternative to apps like Photoshop Express, Picsart.

## Planned features

- Crop, rotate and straighten
- Brightness, contrast and colour
- Remove: takes away spots, wires and whole things, and fills in what was behind them
- Cut out a person or a thing on the phone, and change the background
- Text, stickers and frames
- Collages from several photos
- Export at full size with no watermark

## Permissions

None, and never internet access. Photos come through Android's own photo picker, which needs no permission. Your original photo is never changed; edits are saved as a copy.

## Requirements

Android 9 or newer.

## Build it yourself

You need JDK 17, the Android SDK (Android Studio includes both), the Android NDK, and [Rust](https://rustup.rs) 1.95 or newer for the part that
works on pixels:

```
rustup target add aarch64-linux-android armv7-linux-androideabi
```

Set `ANDROID_NDK_HOME` to the folder the NDK is in, or `PW_NDK` in your `~/.gradle/gradle.properties`. With `-PPW_ABIS=arm64-v8a` only the version for
64-bit phones is built, which is quicker.
The shared Plainwright code lives in the `common/` folder as a git submodule, so clone with `--recursive`:

```
git clone --recursive https://github.com/Plainwright/photowright.git
cd photowright
./gradlew assembleDebug
```

On Windows use `gradlew.bat assembleDebug`. The app is written to `app/build/outputs/apk/debug/`.
If you cloned without `--recursive`, run `git submodule update --init` first.

`./gradlew assembleRelease` builds the smaller release version. Without a signing key it makes an unsigned APK in
`app/build/outputs/apk/release/`, which is how F-Droid builds it too. Signed releases use the project's own key, which
is never in this repo: Gradle reads where it is and its passwords from four Gradle properties or environment
variables, `PW_KEYSTORE_PATH` (the full path to the keystore file), `PW_KEYSTORE_PASS`, `PW_KEY_ALIAS` and `PW_KEY_PASS`.

Every push and pull request is also built, tested and linted on GitHub Actions; the debug APK is attached to each run.
Pushing a version tag such as `v0.1.0` drafts a GitHub release with the signed APK and its SHA-256 checksum.

## What changed

See [CHANGELOG.md](CHANGELOG.md). Each version lists what was added, changed and removed.

## Guide

What it is planned to do, step by step: [plainwright.app/guide#photowright](https://plainwright.app/guide#photowright)

## Licence

PhotoWright is free software under the [GNU General Public License v3.0](LICENSE).

## Contact

hello@plainwright.app

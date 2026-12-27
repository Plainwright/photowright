package app.plainwright.photo.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.plainwright.photo.R
import app.plainwright.photo.data.Pictures
import app.plainwright.photo.model.Shape
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PhotoScreen(model: EditorViewModel, onAbout: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val bar = remember { SnackbarHostState() }
    val view = stringResource(R.string.view)
    LaunchedEffect(model) {
        model.events.collect { event ->
            when (event) {
                is Event.Share -> context.startActivity(event.intent)
                is Event.Message -> {
                    val seen = bar.showSnackbar(resources.getString(event.text), event.picture?.let { view }, duration = SnackbarDuration.Short)
                    if (seen == SnackbarResult.ActionPerformed) event.picture?.let { show(context, it) }
                }
            }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { model.open(it) } }
    val choose = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    if (state.photo == null) Home(state.opening, bar, choose, onAbout) else Editor(state, model, bar)
}

private fun show(context: android.content.Context, picture: Uri) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(picture, context.contentResolver.getType(picture)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (_: ActivityNotFoundException) {
        // No gallery on this phone: the copy is saved all the same.
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Home(opening: Boolean, bar: SnackbarHostState, onOpen: () -> Unit, onAbout: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.ExtraBold) },
                actions = { TextButton(onClick = onAbout) { Text(stringResource(R.string.about)) } },
            )
        },
        snackbarHost = { SnackbarHost(bar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (opening) {
                CircularProgressIndicator()
            } else {
                Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(stringResource(R.string.home_body), Modifier.padding(top = 8.dp, bottom = 24.dp).widthIn(max = 420.dp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Button(onClick = onOpen, modifier = Modifier.height(56.dp)) {
                    Icon(Icons.Default.AddPhotoAlternate, null, Modifier.padding(end = 10.dp))
                    Text(stringResource(R.string.open_photo), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private class Ratio(val name: Int?, val text: String, val value: Float?)

private val RATIOS = listOf(
    Ratio(R.string.free, "", null), Ratio(R.string.original, "", Shape.ORIGINAL), Ratio(null, "1:1", 1f),
    Ratio(null, "4:5", 4 / 5f), Ratio(null, "9:16", 9 / 16f), Ratio(null, "16:9", 16 / 9f), Ratio(null, "3:4", 3 / 4f), Ratio(null, "4:3", 4 / 3f),
    Ratio(null, "2:3", 2 / 3f), Ratio(null, "3:2", 3 / 2f), Ratio(null, "5:4", 5 / 4f),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Editor(state: EditorState, model: EditorViewModel, bar: SnackbarHostState) {
    val photo = state.photo ?: return
    var leaving by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // The tilt under the finger; NaN when the slider is at rest.
    var tilting by remember(photo) { mutableFloatStateOf(Float.NaN) }
    val shape = if (tilting.isNaN()) state.shape else state.shape.copy(tilt = tilting)
    val leave = { if (state.unsaved) leaving = true else model.close() }
    BackHandler(onBack = leave)
    val type = Pictures.type(photo.preview)
    val place = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(type)) { uri -> uri?.let { model.save(it) } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = leave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = model::undo, enabled = state.shapes.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo)) }
                    IconButton(onClick = model::redo, enabled = state.shapes.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.redo)) }
                    IconButton(onClick = { model.share() }, enabled = !state.working) { Icon(Icons.Outlined.Share, stringResource(R.string.share)) }
                    Button(
                        onClick = { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) model.save() else place.launch(Pictures.copyName(photo.name, type)) },
                        enabled = !state.working, modifier = Modifier.padding(horizontal = 8.dp),
                    ) { Text(stringResource(R.string.save_copy), fontWeight = FontWeight.Bold) }
                },
            )
        },
        snackbarHost = { SnackbarHost(bar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF11100D))) {
                CropView(photo, shape, stringResource(R.string.photo_is, photo.name), model::change)
                val size = shape.pixels(photo.width, photo.height)
                Text(
                    stringResource(R.string.pixels, size[2], size[3]),
                    Modifier.align(Alignment.BottomCenter).padding(2.dp), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall,
                )
                if (state.working || state.opening) LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth())
            }
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.crop)) })
                Tab(tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.rotate)) })
            }
            Box(Modifier.fillMaxWidth().height(132.dp), contentAlignment = Alignment.Center) {
                if (tab == 0) Ratios(state.shape) { model.change(state.shape.held(it, photo.width, photo.height)) }
                else Rotate(shape, onTilt = { tilting = it }, onTilted = {
                    if (!tilting.isNaN()) model.change(state.shape.copy(tilt = tilting))
                    tilting = Float.NaN
                }, onChange = model::change)
            }
        }
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(stringResource(R.string.leave_title)) },
        text = { Text(stringResource(R.string.leave_body)) },
        confirmButton = { TextButton(onClick = { leaving = false; model.close() }) { Text(stringResource(R.string.leave)) } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text(stringResource(R.string.keep_editing)) } },
    )
}

@Composable
private fun Ratios(shape: Shape, onPick: (Float?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RATIOS.forEach { r ->
            val on = shape.ratio.let { if (it == null || r.value == null) it == r.value else abs(it - r.value) < 1e-3f }
            FilterChip(selected = on, onClick = { onPick(r.value) }, label = { Text(r.name?.let { stringResource(it) } ?: r.text) })
        }
    }
}

@Composable
private fun Rotate(shape: Shape, onTilt: (Float) -> Unit, onTilted: () -> Unit, onChange: (Shape) -> Unit) {
    Column(Modifier.widthIn(max = 560.dp).padding(horizontal = 16.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val name = stringResource(R.string.straighten)
            Slider(
                // Sticks to level, and moves by tenths of a degree.
                value = shape.tilt, onValueChange = { onTilt(if (abs(it) < 0.4f) 0f else (it * 10).roundToInt() / 10f) }, onValueChangeFinished = onTilted,
                valueRange = -Shape.MAX_TILT..Shape.MAX_TILT, modifier = Modifier.weight(1f).semantics { contentDescription = name },
            )
            TextButton(onClick = { onChange(shape.copy(tilt = 0f)) }, enabled = shape.tilt != 0f, modifier = Modifier.widthIn(min = 76.dp)) {
                Text(stringResource(R.string.degrees, shape.tilt))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Tool(Icons.Default.Rotate90DegreesCw, stringResource(R.string.turn)) { onChange(shape.turned()) }
            Tool(Icons.Default.Flip, stringResource(R.string.flip_across)) { onChange(shape.flippedAcross()) }
            Tool(Icons.Default.Flip, stringResource(R.string.flip_down), turned = true) { onChange(shape.flippedDown()) }
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, text: String, turned: Boolean = false, onClick: () -> Unit) = TextButton(onClick = onClick) {
    Icon(icon, null, Modifier.padding(end = 6.dp).rotate(if (turned) 90f else 0f))
    Text(text)
}

package app.plainwright.photo.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.plainwright.photo.R
import app.plainwright.photo.data.Pictures
import app.plainwright.photo.model.Filter
import app.plainwright.photo.model.Knob
import app.plainwright.photo.model.Shape
import app.plainwright.photo.model.Tone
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

private enum class Part(val title: Int) { FILTERS(R.string.filters), ADJUST(R.string.adjust), CROP(R.string.crop), ROTATE(R.string.rotate) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Editor(state: EditorState, model: EditorViewModel, bar: SnackbarHostState) {
    val photo = state.photo ?: return
    var leaving by rememberSaveable { mutableStateOf(false) }
    var part by rememberSaveable { mutableStateOf(Part.FILTERS) }
    var original by remember(photo) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var side by rememberSaveable { mutableStateOf<Int?>(null) }
    // The tilt under the finger; NaN when the slider is at rest.
    var tilting by remember(photo) { mutableFloatStateOf(Float.NaN) }
    val shape = if (tilting.isNaN()) state.shape else state.shape.copy(tilt = tilting)
    val leave = { if (state.unsaved) leaving = true else model.close() }
    BackHandler(onBack = leave)
    val type = Pictures.type(photo.preview)
    val place = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(type)) { uri -> uri?.let { model.save(side, it) } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = leave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = model::undo, enabled = state.edits.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo)) }
                    IconButton(onClick = model::redo, enabled = state.edits.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.redo)) }
                    IconButton(onClick = { model.share() }, enabled = !state.working) { Icon(Icons.Outlined.Share, stringResource(R.string.share)) }
                    Box(Modifier.padding(horizontal = 8.dp)) {
                        val save = { most: Int? ->
                            side = most
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) model.save(most) else place.launch(Pictures.copyName(photo.name, type))
                        }
                        // Only sizes that are smaller than the photo is now; with none, there is nothing to ask.
                        val (_, _, w, h) = state.shape.pixels(photo.width, photo.height)
                        val sides = SIDES.filter { it < maxOf(w, h) }
                        Button(onClick = { if (sides.isEmpty()) save(null) else saving = true }, enabled = !state.working) { Text(stringResource(R.string.save_copy), fontWeight = FontWeight.Bold) }
                        DropdownMenu(saving, onDismissRequest = { saving = false }) {
                            (listOf(null) + sides).forEach { most ->
                                val scale = if (most == null) 1f else most.toFloat() / maxOf(w, h)
                                DropdownMenuItem(
                                    text = {
                                        Column(Modifier.padding(vertical = 4.dp)) {
                                            Text(stringResource(NAMES_OF_SIDES.getValue(most)), fontWeight = FontWeight.Bold)
                                            Text(stringResource(R.string.pixels, (w * scale).roundToInt(), (h * scale).roundToInt()), style = MaterialTheme.typography.bodySmall)
                                        }
                                    },
                                    onClick = {
                                        saving = false
                                        save(most)
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(bar) },
    ) { padding ->
        Split(
            Modifier.fillMaxSize().padding(padding),
            picture = {
                Box(Modifier.fillMaxSize().background(Color(0xFF11100D))) {
                    val spoken = stringResource(R.string.photo_is, photo.name)
                    if (part == Part.CROP || part == Part.ROTATE) {
                        CropView(photo, shape, state.tone, spoken, onChange = { model.change(it) })
                        val size = shape.pixels(photo.width, photo.height)
                        Note(stringResource(R.string.pixels, size[2], size[3]))
                    } else {
                        ResultView(
                            photo, shape, if (original) Tone() else state.tone, spoken,
                            Modifier.pointerInput(photo) { detectTapGestures(onPress = { original = true; tryAwaitRelease(); original = false }) },
                        )
                        Note(stringResource(if (original) R.string.original else R.string.hold_for_original))
                    }
                    if (state.working || state.opening) LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth())
                }
            },
            tools = { wide ->
                PrimaryTabRow(selectedTabIndex = part.ordinal) {
                    Part.entries.forEach { Tab(part == it, onClick = { part = it }, selectedContentColor = MaterialTheme.colorScheme.onSurface, unselectedContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), text = { Text(stringResource(it.title), maxLines = 1) }) }
                }
                Box(Modifier.fillMaxWidth().then(if (wide) Modifier.weight(1f) else Modifier.height(216.dp)), contentAlignment = Alignment.Center) {
                    when (part) {
                        Part.FILTERS -> Filters(photo.preview, state.tone, onLive = model::live, onChange = { model.change(it) }, latest = { model.state.value.tone })
                        Part.ADJUST -> Knobs(state.tone, onLive = model::live, onChange = { model.change(it) }, latest = { model.state.value.tone })
                        Part.CROP -> Ratios(state.shape) { model.change(state.shape.held(it, photo.width, photo.height)) }
                        Part.ROTATE -> Rotate(shape, onTilt = { tilting = it }, onTilted = {
                            if (!tilting.isNaN()) model.change(state.shape.copy(tilt = tilting))
                            tilting = Float.NaN
                        }, onChange = { model.change(it) })
                    }
                }
            },
        )
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(stringResource(R.string.leave_title)) },
        text = { Text(stringResource(R.string.leave_body)) },
        confirmButton = { TextButton(onClick = { leaving = false; model.close() }) { Text(stringResource(R.string.leave)) } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text(stringResource(R.string.keep_editing)) } },
    )
}

/** The picture over its tools, or beside them when the phone lies on its side. */
@Composable
private fun Split(modifier: Modifier, picture: @Composable () -> Unit, tools: @Composable ColumnScope.(wide: Boolean) -> Unit) = BoxWithConstraints(modifier) {
    if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxHeight()) { picture() }
        Column(Modifier.width(minOf(400.dp, this@BoxWithConstraints.maxWidth * 0.48f)).fillMaxHeight()) { tools(true) }
    } else Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) { picture() }
        tools(false)
    }
}

private val SIDES = listOf(2560, 1600, 1080)
private val NAMES_OF_SIDES = mapOf(null to R.string.full_size, 2560 to R.string.large, 1600 to R.string.medium, 1080 to R.string.small)

@Composable
private fun BoxScope.Note(text: String) = Text(
    text, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).background(Color.Black.copy(alpha = 0.45f), MaterialTheme.shapes.small).padding(horizontal = 8.dp, vertical = 1.dp),
    color = Color.White, style = MaterialTheme.typography.labelSmall,
)

/** The photo in every filter, small, and how strong the chosen one is. */
@Composable
private fun Filters(photo: Bitmap, tone: Tone, onLive: (Tone) -> Unit, onChange: (Tone) -> Unit, latest: () -> Tone) {
    val small = remember(photo) {
        val k = 200f / minOf(photo.width, photo.height)
        photo.scale((photo.width * k).roundToInt().coerceAtLeast(1), (photo.height * k).roundToInt().coerceAtLeast(1)).asImageBitmap()
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(Filter.entries) { filter ->
                val on = tone.filter == filter
                val look = remember(filter) { Tone().with(filter).table()?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }
                Column(Modifier.width(76.dp).clip(MaterialTheme.shapes.small).clickable { onChange(tone.with(filter)) }.semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        small, null, contentScale = ContentScale.Crop, colorFilter = look,
                        modifier = Modifier.size(76.dp).clip(MaterialTheme.shapes.small).border(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, MaterialTheme.shapes.small),
                    )
                    Text(stringResource(FILTERS.getValue(filter)), Modifier.padding(vertical = 4.dp), maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 16.dp)) {
            if (tone.filter != Filter.NONE) SliderRow(stringResource(R.string.strength), tone.strength, 0, onMove = { onLive(tone.strong(it)) }, onDone = { onChange(latest()) }, onReset = { onChange(tone.strong(100)) })
        }
    }
}

@Composable
private fun Knobs(tone: Tone, onLive: (Tone) -> Unit, onChange: (Tone) -> Unit, latest: () -> Tone) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp)) {
        Knob.entries.forEach { knob ->
            SliderRow(stringResource(KNOBS.getValue(knob)), tone[knob], knob.least, onMove = { onLive(tone.with(knob, it)) }, onDone = { onChange(latest()) }, onReset = { onChange(tone.with(knob, 0)) })
        }
        TextButton(onClick = { onChange(tone.plain) }, enabled = tone != tone.plain) { Text(stringResource(R.string.reset)) }
    }
}

/** A track that fills from 0, wherever that lies on it. */
@Composable
private fun Track(value: Float, least: Float, most: Float) {
    val on = MaterialTheme.colorScheme.primary
    val off = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
    Canvas(Modifier.fillMaxWidth().height(4.dp)) {
        val y = size.height / 2
        val at = { v: Float -> size.width * (v - least) / (most - least) }
        drawLine(off, Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
        drawLine(on, Offset(at(0f), y), Offset(at(value), y), size.height)
    }
}

/** A name, a track that fills from 0, and a number that sets it back when tapped. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliderRow(name: String, value: Int, least: Int, onMove: (Int) -> Unit, onDone: () -> Unit, onReset: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        Slider(
            value = value.toFloat(), onValueChange = { onMove(if (abs(it) < 2f) 0 else it.roundToInt()) }, onValueChangeFinished = onDone, valueRange = least.toFloat()..100f,
            modifier = Modifier.weight(1f).semantics { contentDescription = name; stateDescription = "$value" },
            track = { Track(value.toFloat(), least.toFloat(), 100f) },
        )
        val spoken = stringResource(R.string.set_back, name)
        TextButton(onClick = onReset, modifier = Modifier.width(68.dp).semantics { contentDescription = "$value, $spoken" }) { Text(if (value > 0 && least < 0) "+$value" else "$value", maxLines = 1) }
    }
}

private val FILTERS = mapOf(
    Filter.NONE to R.string.original, Filter.VIVID to R.string.vivid, Filter.BRIGHT to R.string.bright, Filter.WARM to R.string.warm, Filter.COOL to R.string.cool,
    Filter.FILM to R.string.film, Filter.FADED to R.string.faded, Filter.ROSE to R.string.rose, Filter.GREY to R.string.grey, Filter.NOIR to R.string.noir, Filter.SEPIA to R.string.sepia,
)

private val KNOBS = mapOf(
    Knob.BRIGHTNESS to R.string.brightness, Knob.CONTRAST to R.string.contrast, Knob.COLOUR to R.string.colour,
    Knob.WARMTH to R.string.warmth, Knob.FADE to R.string.fade, Knob.VIGNETTE to R.string.vignette,
)

@Composable
private fun Ratios(shape: Shape, onPick: (Float?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RATIOS.forEach { r ->
            val on = shape.ratio.let { if (it == null || r.value == null) it == r.value else abs(it - r.value) < 1e-3f }
            FilterChip(selected = on, onClick = { onPick(r.value) }, label = { Text(r.name?.let { stringResource(it) } ?: r.text) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Rotate(shape: Shape, onTilt: (Float) -> Unit, onTilted: () -> Unit, onChange: (Shape) -> Unit) {
    Column(Modifier.widthIn(max = 560.dp).padding(horizontal = 16.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val name = stringResource(R.string.straighten)
            Slider(
                // Sticks to level, and moves by tenths of a degree.
                value = shape.tilt, onValueChange = { onTilt(if (abs(it) < 0.4f) 0f else (it * 10).roundToInt() / 10f) }, onValueChangeFinished = onTilted,
                valueRange = -Shape.MAX_TILT..Shape.MAX_TILT, modifier = Modifier.weight(1f).semantics { contentDescription = name },
                track = { Track(shape.tilt, -Shape.MAX_TILT, Shape.MAX_TILT) },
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

package app.plainwright.photo.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.plainwright.common.theme.PlainwrightColors
import app.plainwright.common.theme.PlainwrightTheme
import app.plainwright.photo.PhotoBlueInTheDark
import app.plainwright.photo.R
import app.plainwright.photo.data.Pictures
import app.plainwright.photo.data.Work
import app.plainwright.photo.model.Edit
import app.plainwright.photo.model.MOST_PHOTOS
import app.plainwright.photo.model.Side
import app.plainwright.photo.model.Sweep
import kotlinx.coroutines.launch

@Composable
fun PhotoScreen(model: EditorViewModel, onAbout: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val bar = remember { SnackbarHostState() }
    val view = stringResource(R.string.view)
    val works by model.shelf.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    // A photo that came from the gallery goes back there.
    val leave = {
        val back = model.outside
        model.close()
        if (back) activity?.finish()
    }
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
    val collage by model.collage.collectAsStateWithLifecycle()
    val name = stringResource(R.string.collage)
    val many = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST_PHOTOS)) { if (it.isNotEmpty()) model.startCollage(it.take(MOST_PHOTOS), name) }
    val page = collage
    if (state.photo != null) Darkroom { Editor(state, model, bar, leave) }
    else if (page != null) Darkroom { key(page.id) { CollageScreen(page, onKeep = model::keepCollage, onClose = model::closeCollage) } }
    else Home(state.opening, works, model, bar, choose, { many.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, onAbout)
}

/** The way to something new, and everything someone worked on, the last changed first. */
@Composable
private fun YourWork(works: List<Work>, model: EditorViewModel, padding: PaddingValues, buttons: @Composable () -> Unit) {
    var deleting by remember { mutableStateOf<Work?>(null) }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(156.dp), modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { buttons() }
        item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.your_work), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        items(works, key = Work::id) { work ->
            val picture by produceState<ImageBitmap?>(null, work.id, work.changedAt) { value = model.small(work)?.asImageBitmap() }
            var menu by remember { mutableStateOf(false) }
            Column(Modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer).clickable { model.reopen(work) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFF11100D)), contentAlignment = Alignment.Center) {
                    picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(work.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        val now = System.currentTimeMillis()
                        Text(if (now - work.changedAt < DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.just_now) else DateUtils.getRelativeTimeSpanString(work.changedAt, now, DateUtils.MINUTE_IN_MILLIS).toString(), maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more_for, work.name)) }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) { DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { menu = false; deleting = work }) }
                    }
                }
            }
        }
    }
    deleting?.let { work ->
        AlertDialog(
            onDismissRequest = { deleting = null }, title = { Text(stringResource(R.string.delete_work)) }, text = { Text(stringResource(R.string.delete_work_body)) },
            confirmButton = { TextButton(onClick = { deleting = null; model.delete(work) }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Dark in every mode: next to a bright screen, no photo looks as it is. */
@Composable
private fun Darkroom(content: @Composable () -> Unit) {
    val window = LocalActivity.current?.window
    val light = !isSystemInDarkTheme()
    DisposableEffect(window, light) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            bars?.isAppearanceLightStatusBars = light
            bars?.isAppearanceLightNavigationBars = light
        }
    }
    PlainwrightTheme(accent = PhotoBlueInTheDark, onAccent = PlainwrightColors.Ink, darkTheme = true, content = content)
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
private fun Home(opening: Boolean, works: List<Work>?, model: EditorViewModel, bar: SnackbarHostState, onOpen: () -> Unit, onCollage: () -> Unit, onAbout: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.ExtraBold) },
                actions = { TextButton(onClick = onAbout) { Text(stringResource(R.string.about)) } },
            )
        },
        snackbarHost = { SnackbarHost(bar) },
    ) { padding ->
        val list = works
        if (opening || list == null) Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else if (list.isNotEmpty()) YourWork(list, model, padding) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onOpen, modifier = Modifier.weight(1f).height(60.dp), shape = MaterialTheme.shapes.large) {
                    Icon(Icons.Default.AddPhotoAlternate, null, Modifier.padding(end = 10.dp))
                    Text(stringResource(R.string.open_photo), fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(onClick = onCollage, modifier = Modifier.weight(1f).height(60.dp), shape = MaterialTheme.shapes.large) {
                    Icon(Icons.Default.GridView, null, Modifier.padding(end = 10.dp))
                    Text(stringResource(R.string.collage), fontWeight = FontWeight.Bold)
                }
            }
        } else BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val wide = maxWidth > maxHeight
            val words = @Composable {
                Column(Modifier.widthIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    Text(stringResource(R.string.home_body), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = onOpen, modifier = Modifier.fillMaxWidth().height(60.dp), shape = MaterialTheme.shapes.large) {
                        Icon(Icons.Default.AddPhotoAlternate, null, Modifier.padding(end = 12.dp))
                        Text(stringResource(R.string.open_photo), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(onClick = onCollage, modifier = Modifier.fillMaxWidth().height(60.dp), shape = MaterialTheme.shapes.large) {
                        Icon(Icons.Default.GridView, null, Modifier.padding(end = 12.dp))
                        Text(stringResource(R.string.make_collage), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(stringResource(R.string.home_promise), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (wide) Row(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
                Example(Modifier.weight(1f))
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { words() }
            } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Example(Modifier.widthIn(max = 460.dp))
                words()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Editor(state: EditorState, model: EditorViewModel, bar: SnackbarHostState, onLeave: () -> Unit) {
    val photo = state.photo ?: return
    // None at first, so that the photo is as large as it can be.
    var tool by rememberSaveable { mutableStateOf<Tool?>(null) }
    var original by remember(photo.uri) { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var brush by rememberSaveable { mutableFloatStateOf(36f) }
    var cutting by rememberSaveable { mutableStateOf(Cutting.KEEP) }
    val zoom = remember(photo.uri) { Zoom() }
    // The text being written: 0 for a new one, else the one being changed.
    var writing by rememberSaveable { mutableStateOf<Int?>(null) }
    var side by rememberSaveable { mutableStateOf<Int?>(null) }
    // The tilt under the finger; NaN when the slider is at rest.
    var tilting by remember(photo.uri) { mutableFloatStateOf(Float.NaN) }
    val shape = if (tilting.isNaN()) state.shape else state.shape.copy(tilt = tilting)
    val pick = { next: Tool? ->
        model.pick(null)
        // Cropping shows the whole photo, and a new crop wants to be seen whole.
        if (next == Tool.CROP || tool == Tool.CROP) zoom.reset()
        if (next == Tool.CUT) cutting = if (state.edits.now.cut.none) Cutting.KEEP else Cutting.BEHIND
        tool = next
    }
    // One step back at a time: the picked text, then the tool, then the photo.
    BackHandler { if (state.word != null) model.pick(null) else if (tool != null) pick(null) else onLeave() }
    val type = Pictures.type(photo.preview)
    val place = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(type)) { uri -> uri?.let { model.save(side, it) } }
    val save = { most: Int? ->
        side = most
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) model.save(most) else place.launch(Pictures.copyName(photo.name, type))
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = onLeave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = model::undo, enabled = state.edits.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo)) }
                    IconButton(onClick = model::redo, enabled = state.edits.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.redo)) }
                    val (w, h) = state.edits.now.size(photo.width, photo.height)
                    // With no smaller size to offer, there is nothing to ask.
                    val ask = Side.entries.any { it.most < maxOf(w, h) }
                    Box {
                        IconButton(onClick = { if (ask) sharing = true else model.share(null) }, enabled = !state.working) { Icon(Icons.Outlined.Share, stringResource(R.string.share)) }
                        SizeMenu(sharing, w, h, onClose = { sharing = false }) { model.share(it) }
                    }
                    Box(Modifier.padding(horizontal = 8.dp)) {
                        Button(onClick = { if (ask) saving = true else save(null) }, enabled = !state.working) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
                        SizeMenu(saving, w, h, onClose = { saving = false }) { save(it) }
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
                    val cut = state.edit.cut
                    val painting = tool == Tool.CUT && cutting != Cutting.BEHIND
                    if (painting) key(state.marked == null) {
                        HealView(
                            state.marked ?: photo, state.edit, zoom, brush, emptyList(), spoken, mark = if (cutting == Cutting.KEEP) Color(0x9934D399) else Color(0x99FF3B6B),
                            onPaint = { spots, radius -> model.change(cut.copy(strokes = cut.strokes + Sweep(spots, radius, cutting == Cutting.KEEP))) },
                        )
                    } else when (tool) {
                        Tool.CROP -> {
                            CropView(photo, shape, state.tone, spoken, onChange = { model.change(it) })
                            val size = shape.pixels(photo.width, photo.height)
                            Note(stringResource(R.string.pixels, size[2], size[3]))
                        }
                        Tool.HEAL -> HealView(photo, state.edit, zoom, brush, state.healing, spoken, onPaint = model::paintOver)
                        Tool.TEXT -> WordsView(photo, state.edit, state.word, spoken, onPick = model::pick, onLive = model::live, onDone = model::settle, onEdit = { writing = it.id })
                        else -> {
                            ResultView(if (original) state.plain ?: photo else photo, if (original) Edit(shape) else state.edit, zoom, spoken, onOriginal = { original = it })
                            if (original) Note(stringResource(R.string.original))
                        }
                    }
                    if (zoom.on && tool != Tool.CROP && tool != Tool.TEXT) FilledTonalButton(onClick = zoom::reset, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) { Text(stringResource(R.string.whole_photo)) }
                    if (state.healing.isNotEmpty() || state.working || state.opening) LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth())
                }
            },
            tools = { wide ->
                if (wide) Spacer(Modifier.weight(1f))
                when (tool) {
                    Tool.FILTERS -> FilterTool(photo.preview, state.tone, onLive = model::live, onChange = { model.change(it) }, onDone = model::settle)
                    Tool.ADJUST -> AdjustTool(state.tone, onLive = model::live, onChange = { model.change(it) }, onDone = model::settle)
                    Tool.HEAL -> HealTool(brush, onBrush = { brush = it })
                    Tool.CUT -> CutTool(state.edit.cut, cutting, brush, onCutting = { cutting = it }, onBrush = { brush = it }, onLive = model::live, onChange = { model.change(it) }, onDone = model::settle)
                    Tool.CROP -> CropTool(
                        shape, onTilt = { tilting = it },
                        onTilted = {
                            if (!tilting.isNaN()) model.change(state.shape.copy(tilt = tilting))
                            tilting = Float.NaN
                        },
                        onRatio = { model.change(state.shape.held(it, photo.width, photo.height)) }, onChange = { model.change(it) },
                    )
                    Tool.TEXT -> TextTool(state, model, onWrite = { writing = it })
                    Tool.BORDER -> BorderTool(state.edit.border, onLive = model::live, onDone = model::settle, onChange = { model.change(it) })
                    null -> {}
                }
                ToolBar(tool, pick)
            },
        )
    }
    writing?.let { id ->
        val old = state.edits.now.words.firstOrNull { it.id == id }
        WordsDialog(old?.text.orEmpty(), isNew = old == null, onClose = { writing = null }) { text ->
            writing = null
            if (old == null) { if (text.isNotBlank()) model.addWords(text) } else if (text.isBlank()) model.removeWords(old) else model.change(old.copy(text = text))
        }
    }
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

@Composable
private fun BoxScope.Note(text: String) = Text(
    text, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).background(Color.Black.copy(alpha = 0.45f), MaterialTheme.shapes.small).padding(horizontal = 8.dp, vertical = 1.dp),
    color = Color.White, style = MaterialTheme.typography.labelSmall,
)

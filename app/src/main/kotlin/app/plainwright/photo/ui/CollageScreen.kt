package app.plainwright.photo.ui

import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.plainwright.photo.R
import app.plainwright.photo.data.Pictures
import app.plainwright.photo.image.cell
import app.plainwright.photo.image.collage
import app.plainwright.photo.model.Box as Cell
import app.plainwright.photo.model.Fit
import app.plainwright.photo.model.Layout
import app.plainwright.photo.model.Page
import app.plainwright.photo.model.grids
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Several photos on one page: pick a grid, drag each photo into place, and save or share the page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollageScreen(work: CollageWork, onKeep: (Layout, Bitmap?) -> Unit, onClose: () -> Unit) {
    val start = work.photos
    val first = work.layout
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    var photos by remember { mutableStateOf(first.photos.map { start[it.first] }) }
    var ratio by remember { mutableFloatStateOf(first.page.ratio) }
    var grid by remember { mutableIntStateOf(first.page.grid) }
    var gap by remember { mutableIntStateOf(first.page.gap) }
    var round by remember { mutableIntStateOf(first.page.round) }
    var colour by remember { mutableIntStateOf(first.page.colour) }
    val page = Page(ratio, grid, gap, round, colour)
    val fits = remember { mutableStateMapOf<Uri, Fit>().apply { first.photos.forEach { (i, fit) -> put(start[i], fit) } } }
    // The photo that was tapped; a tap on another one lets the two change places.
    var picked by remember { mutableStateOf<Int?>(null) }
    var working by remember { mutableStateOf(false) }
    val small by produceState(emptyMap<Uri, Bitmap>(), start) {
        val all = HashMap<Uri, Bitmap>()
        for (uri in start) withContext(Dispatchers.IO) { runCatching { Pictures.full(context, uri, 1080) }.getOrNull() }?.let { all[uri] = it; value = all.toMap() }
    }
    val cells = remember(photos.size, grid) { grids(photos.size)[grid].cells() }
    fun make(done: suspend (Bitmap) -> Unit) {
        if (working) return
        working = true
        scope.launch {
            val picture = withContext(Dispatchers.IO) {
                try {
                    val w = (LONG * minOf(1f, page.ratio)).roundToInt()
                    val h = (LONG * minOf(1f, 1 / page.ratio)).roundToInt()
                    // Each as large as its cell needs it, and one after the other out of the file again.
                    val sharp = photos.mapIndexed { i, uri ->
                        val need = maxOf(cells[i].width * w, cells[i].height * h) * (fits[uri]?.zoom ?: 1f) * 1.5f
                        runCatching { Pictures.full(context, uri, need.roundToInt().coerceIn(400, 3000)) }.getOrNull()
                    }
                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { out ->
                        collage(android.graphics.Canvas(out), page, cells, sharp, photos.map { fits[it] ?: Fit() }, RectF(0f, 0f, w.toFloat(), h.toFloat()))
                        out.setHasAlpha(false)
                        sharp.forEach { it?.recycle() }
                    }
                } catch (_: OutOfMemoryError) {
                    null
                }
            }
            if (picture == null) bar.showSnackbar(resources.getString(R.string.cant_save)) else done(picture)
            working = false
        }
    }
    val name = stringResource(R.string.collage)
    suspend fun kept(ok: Boolean) { working = false; bar.showSnackbar(resources.getString(if (ok) R.string.saved else R.string.cant_save)) }
    val place = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        if (uri != null) make { p -> kept(withContext(Dispatchers.IO) { runCatching { Pictures.write(context, p, uri) }.isSuccess }) }
    }
    // Kept a moment after every change, and once more on the way out.
    val layout = Layout(page, photos.map { start.indexOf(it) to (fits[it] ?: Fit()) })
    fun picture(): Bitmap? = if (small.size < start.size) null else {
        val w = (640 * minOf(1f, ratio)).roundToInt()
        val h = (640 * minOf(1f, 1 / ratio)).roundToInt()
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { out ->
            collage(android.graphics.Canvas(out), page, cells, photos.map(small::get), photos.map { fits[it] ?: Fit() }, RectF(0f, 0f, w.toFloat(), h.toFloat()))
            out.setHasAlpha(false)
        }
    }
    LaunchedEffect(layout, small.size) {
        delay(400)
        onKeep(layout, picture())
    }
    val leave = { onKeep(layout, picture()); onClose() }
    BackHandler { if (picked != null) picked = null else leave() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(name, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = leave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = { make { p -> withContext(Dispatchers.IO) { runCatching { Pictures.share(context, p, name) }.getOrNull() }?.let(context::startActivity) } }, enabled = !working) {
                        Icon(Icons.Outlined.Share, stringResource(R.string.share))
                    }
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) make { p -> kept(withContext(Dispatchers.IO) { runCatching { Pictures.saveToGallery(context, p, name) }.isSuccess }) }
                            else place.launch("$name.jpg")
                        },
                        enabled = !working, modifier = Modifier.padding(horizontal = 8.dp),
                    ) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
                },
            )
        },
        snackbarHost = { SnackbarHost(bar) },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val canvas = @Composable { modifier: Modifier ->
                Box(modifier.background(Color(0xFF11100D))) {
                    CollageView(page, cells, photos, small, fits, picked, onTap = { i ->
                        val from = picked
                        picked = if (from == null) i else null
                        if (from != null && i != null && from != i) photos = photos.toMutableList().also { it[from] = photos[i]; it[i] = photos[from] }
                    })
                    Text(
                        stringResource(if (picked == null) R.string.collage_help else R.string.collage_swap),
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).background(Color.Black.copy(alpha = 0.45f), MaterialTheme.shapes.small).padding(horizontal = 8.dp, vertical = 1.dp),
                        color = Color.White, style = MaterialTheme.typography.labelSmall,
                    )
                    if (working || small.size < start.size) LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth())
                }
            }
            val tools = @Composable { modifier: Modifier ->
                Column(modifier.verticalScroll(rememberScrollState()).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        grids(photos.size).forEachIndexed { i, g ->
                            val spoken = stringResource(R.string.grid, i + 1)
                            val on = i == grid
                            val colourOf = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            Canvas(Modifier.size(48.dp).clickable(role = Role.RadioButton) { grid = i }.semantics { contentDescription = spoken; selected = on }.padding(4.dp)) {
                                g.cells().forEach { c ->
                                    val line = 1.5.dp.toPx()
                                    drawRect(colourOf, Offset(c.left * size.width + line, c.top * size.height + line), Size(c.width * size.width - 2 * line, c.height * size.height - 2 * line))
                                }
                            }
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("1:1" to 1f, "4:5" to 4 / 5f, "9:16" to 9 / 16f, "3:4" to 3 / 4f, "4:3" to 4 / 3f, "16:9" to 16 / 9f).forEach { (n, r) -> FilterChip(abs(ratio - r) < 1e-3f, onClick = { ratio = r }, label = { Text(n) }) }
                    }
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        SliderRow(stringResource(R.string.gap), gap, 0, onMove = { gap = it }, onDone = {}, onReset = { gap = 20 })
                        SliderRow(stringResource(R.string.corners), round, 0, onMove = { round = it }, onDone = {}, onReset = { round = 0 })
                    }
                    Colours(colour) { colour = it }
                }
            }
            if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) { canvas(Modifier.weight(1f).fillMaxHeight()); tools(Modifier.width(380.dp).fillMaxHeight()) }
            else Column(Modifier.fillMaxSize()) { canvas(Modifier.weight(1f).fillMaxWidth()); tools(Modifier.fillMaxWidth().heightIn(max = 300.dp)) }
        }
    }
}

/** The longer side of a finished collage. */
private const val LONG = 3000

@Composable
private fun CollageView(page: Page, cells: List<Cell>, photos: List<Uri>, small: Map<Uri, Bitmap>, fits: MutableMap<Uri, Fit>, picked: Int?, onTap: (Int?) -> Unit) {
    val now by rememberUpdatedState(Triple(page, cells, photos))
    val pictures by rememberUpdatedState(small)
    val tap by rememberUpdatedState(onTap)
    val accent = MaterialTheme.colorScheme.primary
    val spoken = stringResource(R.string.collage_of, photos.size)
    fun area(page: Page, screen: Size, pad: Float): RectF {
        val w = min(screen.width - 2 * pad, (screen.height - 2 * pad) * page.ratio)
        val h = w / page.ratio
        return RectF((screen.width - w) / 2, (screen.height - h) / 2, (screen.width + w) / 2, (screen.height + h) / 2)
    }
    fun gap(page: Page, area: RectF) = min(area.width(), area.height()) * page.gap / 100f * 0.06f
    Canvas(
        Modifier.fillMaxSize().semantics { contentDescription = spoken }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val (p, c, all) = now
                val area = area(p, Size(size.width.toFloat(), size.height.toFloat()), 14.dp.toPx())
                val i = c.indices.firstOrNull { cell(c[it], area, gap(p, area)).contains(down.position.x, down.position.y) }
                val box = i?.let { cell(c[it], area, gap(p, area)) }
                var moved = false
                down.consume()
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.none { it.pressed }) break
                    if (!moved && event.changes.count { it.pressed } < 2 && (event.changes[0].position - down.position).getDistance() < viewConfiguration.touchSlop) continue
                    moved = true
                    val photo = i?.let { pictures[all[it]] }
                    if (box != null && photo != null) {
                        val pan = event.calculatePan()
                        fits[all[i]] = (fits[all[i]] ?: Fit()).moved(photo.width.toFloat() / photo.height, box.width(), box.height(), pan.x, pan.y, event.calculateZoom())
                    }
                    event.changes.forEach { it.consume() }
                }
                if (!moved) tap(i)
            }
        },
    ) {
        val area = area(page, size, 14.dp.toPx())
        drawIntoCanvas { collage(it.nativeCanvas, page, cells, photos.map(small::get), photos.map { u -> fits[u] ?: Fit() }, area) }
        picked?.let { i ->
            val b = cell(cells[i], area, gap(page, area))
            drawRect(accent, Offset(b.left, b.top), Size(b.width(), b.height()), style = Stroke(4.dp.toPx()))
        }
    }
}

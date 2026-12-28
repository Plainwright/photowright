package app.plainwright.photo.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.BorderOuter
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.CropDin
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterVintage
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Rectangle
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TextFormat
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vignette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import app.plainwright.photo.R
import app.plainwright.photo.image.typeface
import app.plainwright.photo.model.Behind
import app.plainwright.photo.model.Border
import app.plainwright.photo.model.Cut
import app.plainwright.photo.model.Face
import app.plainwright.photo.model.Filter
import app.plainwright.photo.model.Knob
import app.plainwright.photo.model.Shape
import app.plainwright.photo.model.Tone
import kotlin.math.abs
import kotlin.math.roundToInt

/** The tools, as they lie next to each other at the bottom. */
enum class Tool(val title: Int, val icon: ImageVector) {
    FILTERS(R.string.filters, Icons.Outlined.FilterVintage), ADJUST(R.string.adjust, Icons.Outlined.Tune), HEAL(R.string.heal, Icons.Outlined.Healing), CUT(R.string.cut_out, Icons.Outlined.ContentCut),
    CROP(R.string.crop, Icons.Outlined.Crop), TEXT(R.string.text, Icons.Outlined.TextFields), BORDER(R.string.border, Icons.Outlined.CropDin),
}

/** The row under the thumb. A tap on the tool that is out puts it away again. */
@Composable
fun ToolBar(tool: Tool?, onPick: (Tool?) -> Unit) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).selectableGroup()) {
        Tool.entries.forEach { t ->
            val on = t == tool
            val colour = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            Column(
                Modifier.weight(1f).height(64.dp).selectable(on, role = Role.Tab) { onPick(if (on) null else t) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                Icon(t.icon, null, tint = colour)
                Text(stringResource(t.title), color = colour, style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

/** What every tool has in the same place: one slider or row of choices right under the photo, and the things to pick from below it. */
@Composable
private fun Panel(top: @Composable () -> Unit, strip: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) { top() }
        Box(Modifier.fillMaxWidth().height(92.dp), contentAlignment = Alignment.Center) { strip() }
    }
}

@Composable
private fun Strip(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically, content = content,
)

/** One choice: a picture or icon over its name. */
@Composable
private fun Choice(name: String, on: Boolean, onClick: () -> Unit, note: String? = null, picture: @Composable (Color) -> Unit) {
    val colour = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.widthIn(min = 68.dp).height(84.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).semantics { selected = on }.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.height(30.dp), contentAlignment = Alignment.Center) { picture(colour) }
        Text(name, color = colour, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        Text(note.orEmpty(), Modifier.height(14.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** The one slider: it fills from 0, and its number sets it back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneSlider(name: String, value: Int, least: Int, most: Int = 100, onMove: (Int) -> Unit, onDone: () -> Unit, onReset: () -> Unit, text: String = if (value > 0 && least < 0) "+$value" else "$value") {
    Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val zero = maxOf(least, 0)
        Slider(
            // The last few steps before 0 count as 0, so it is easy to find again.
            value = value.toFloat(), onValueChange = { onMove(if (abs(it - zero) < (most - least) * 0.012f) zero else it.roundToInt()) }, onValueChangeFinished = onDone, valueRange = least.toFloat()..most.toFloat(),
            // At the edge of the screen, Android would take the finger for its Back gesture.
            modifier = Modifier.weight(1f).systemGestureExclusion().semantics { contentDescription = name; stateDescription = text }, track = { Track(value.toFloat(), least.toFloat(), most.toFloat()) },
        )
        val spoken = stringResource(R.string.set_back, name)
        TextButton(onClick = onReset, modifier = Modifier.width(76.dp).semantics { contentDescription = "$text, $spoken" }) { Text(text, color = MaterialTheme.colorScheme.onSurface, maxLines = 1) }
    }
}

@Composable
fun FilterTool(photo: Bitmap, tone: Tone, onLive: (Tone) -> Unit, onChange: (Tone) -> Unit, onDone: () -> Unit) {
    val small = remember(photo) {
        val k = 180f / minOf(photo.width, photo.height)
        photo.scale((photo.width * k).roundToInt().coerceAtLeast(1), (photo.height * k).roundToInt().coerceAtLeast(1)).asImageBitmap()
    }
    Panel(
        top = {
            if (tone.filter == Filter.NONE) Text(stringResource(R.string.filter_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else OneSlider(stringResource(R.string.strength), tone.strength, 0, onMove = { onLive(tone.strong(it)) }, onDone = onDone, onReset = { onChange(tone.strong(100)) })
        },
        strip = {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Filter.entries) { filter ->
                    val on = tone.filter == filter
                    val look = remember(filter) { Tone().with(filter).table()?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }
                    Column(Modifier.width(64.dp).clip(MaterialTheme.shapes.small).clickable { onChange(tone.with(filter)) }.semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            small, null, contentScale = ContentScale.Crop, colorFilter = look,
                            modifier = Modifier.size(64.dp).clip(MaterialTheme.shapes.small).border(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, MaterialTheme.shapes.small),
                        )
                        Text(stringResource(FILTERS.getValue(filter)), Modifier.padding(top = 4.dp), color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
    )
}

@Composable
fun AdjustTool(tone: Tone, onLive: (Tone) -> Unit, onChange: (Tone) -> Unit, onDone: () -> Unit) {
    var knob by rememberSaveable { mutableStateOf(Knob.BRIGHTNESS) }
    val value = tone[knob]
    Panel(
        top = { OneSlider(stringResource(KNOBS.getValue(knob).first), value, knob.least, onMove = { onLive(tone.with(knob, it)) }, onDone = onDone, onReset = { onChange(tone.with(knob, 0)) }) },
        strip = {
            Strip {
                Knob.entries.forEach { k ->
                    val (name, icon) = KNOBS.getValue(k)
                    val v = tone[k]
                    Choice(stringResource(name), k == knob, onClick = { knob = k }, note = if (v == 0) null else if (v > 0 && k.least < 0) "+$v" else "$v") { Icon(icon, null, tint = it) }
                }
            }
        },
    )
}

@Composable
fun HealTool(brush: Float, onBrush: (Float) -> Unit) = Panel(
    top = { OneSlider(stringResource(R.string.brush_size), brush.roundToInt(), 10, onMove = { onBrush(it.toFloat()) }, onDone = {}, onReset = { onBrush(36f) }) },
    strip = { Text(stringResource(R.string.heal_note), Modifier.widthIn(max = 480.dp).padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) },
)

/** What a finger does in Cut out: paint over what stays, paint over what doesn't, or nothing while the background is chosen. */
enum class Cutting { KEEP, DROP, BEHIND }

@Composable
fun CutTool(cut: Cut, cutting: Cutting, brush: Float, onCutting: (Cutting) -> Unit, onBrush: (Float) -> Unit, onLive: (Cut) -> Unit, onChange: (Cut) -> Unit, onDone: () -> Unit) = Panel(
    top = {
        if (cutting != Cutting.BEHIND) OneSlider(stringResource(R.string.brush_size), brush.roundToInt(), 10, onMove = { onBrush(it.toFloat()) }, onDone = {}, onReset = { onBrush(36f) })
        else when (cut.behind) {
            Behind.BLUR -> OneSlider(stringResource(R.string.blur), cut.much, 5, onMove = { onLive(cut.copy(much = it)) }, onDone = onDone, onReset = { onChange(cut.copy(much = 50)) })
            Behind.COLOUR -> Colours(cut.colour) { onChange(cut.copy(colour = it)) }
            else -> Text(stringResource(if (cut.behind == Behind.NOTHING) R.string.nothing_note else R.string.grey_note), Modifier.padding(horizontal = 24.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    },
    strip = {
        if (cut.none && cutting != Cutting.DROP) Text(stringResource(R.string.cut_note), Modifier.widthIn(max = 480.dp).padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else Strip {
            Choice(stringResource(R.string.keep), cutting == Cutting.KEEP, onClick = { onCutting(Cutting.KEEP) }) { Icon(Icons.Outlined.AddCircleOutline, null, tint = it) }
            Choice(stringResource(R.string.leave_out), cutting == Cutting.DROP, onClick = { onCutting(Cutting.DROP) }) { Icon(Icons.Outlined.RemoveCircleOutline, null, tint = it) }
            VerticalDivider(Modifier.height(48.dp).padding(horizontal = 6.dp))
            Behind.entries.forEach { b ->
                val (name, icon) = BEHIND.getValue(b)
                Choice(stringResource(name), cutting == Cutting.BEHIND && cut.behind == b, onClick = { onCutting(Cutting.BEHIND); if (cut.behind != b) onChange(cut.copy(behind = b)) }) { Icon(icon, null, tint = it) }
            }
            VerticalDivider(Modifier.height(48.dp).padding(horizontal = 6.dp))
            Choice(stringResource(R.string.start_again), false, onClick = { onCutting(Cutting.KEEP); onChange(Cut()) }) { Icon(Icons.Default.Refresh, null, tint = it) }
        }
    },
)

private val BEHIND = mapOf(
    Behind.NOTHING to (R.string.nothing to Icons.Outlined.GridOn), Behind.BLUR to (R.string.blur to Icons.Outlined.BlurOn), Behind.COLOUR to (R.string.colour to Icons.Outlined.Palette),
    Behind.GREY to (R.string.grey to Icons.Outlined.InvertColors),
)

@Composable
fun CropTool(shape: Shape, onTilt: (Float) -> Unit, onTilted: () -> Unit, onRatio: (Float?) -> Unit, onChange: (Shape) -> Unit) = Panel(
    // In tenths of a degree, so that the slider can be as fine as it is long.
    top = {
        OneSlider(
            stringResource(R.string.straighten), (shape.tilt * 10).roundToInt(), -(Shape.MAX_TILT * 10).toInt(), (Shape.MAX_TILT * 10).toInt(), onMove = { onTilt(it / 10f) }, onDone = onTilted, onReset = { onChange(shape.copy(tilt = 0f)) },
            text = stringResource(R.string.degrees, shape.tilt),
        )
    },
    strip = {
        Strip {
            Choice(stringResource(R.string.turn), false, onClick = { onChange(shape.turned()) }) { Icon(Icons.Default.Rotate90DegreesCw, null, tint = it) }
            Choice(stringResource(R.string.flip), false, onClick = { onChange(shape.flippedAcross()) }) { Icon(Icons.Default.Flip, null, tint = it) }
            Choice(stringResource(R.string.flip_over), false, onClick = { onChange(shape.flippedDown()) }) { Icon(Icons.Default.Flip, null, Modifier.rotate(90f), tint = it) }
            VerticalDivider(Modifier.height(48.dp).padding(horizontal = 6.dp))
            RATIOS.forEach { r ->
                val on = shape.ratio.let { if (it == null || r.value == null) it == r.value else abs(it - r.value) < 1e-3f }
                Choice(r.name?.let { stringResource(it) } ?: r.text, on, onClick = { onRatio(r.value) }) { colour ->
                    if (r.value == null) Icon(Icons.Outlined.CropFree, null, tint = colour)
                    else if (r.value == Shape.ORIGINAL) Icon(Icons.Outlined.Image, null, tint = colour)
                    else Canvas(Modifier.size(28.dp)) {
                        val w = size.width * minOf(1f, r.value)
                        val h = size.height * minOf(1f, 1 / r.value)
                        drawRoundRect(colour, Offset((size.width - w) / 2, (size.height - h) / 2), Size(w, h), CornerRadius(3.dp.toPx()), style = Stroke(2.dp.toPx()))
                    }
                }
            }
        }
    },
)

/** What the row under the photo shows for a text. */
private enum class Aspect { COLOUR, FONT }

@Composable
fun TextTool(state: EditorState, model: EditorViewModel, onWrite: (Int) -> Unit) {
    val words = state.word
    var aspect by rememberSaveable { mutableStateOf(Aspect.COLOUR) }
    Panel(
        top = {
            if (words == null) Text(stringResource(if (state.edit.words.isEmpty()) R.string.text_hint else R.string.text_pick), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else if (aspect == Aspect.COLOUR) Colours(words.colour) { model.change(words.copy(colour = it)) }
            else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Face.entries.forEach { f -> FilterChip(words.face == f, onClick = { model.change(words.copy(face = f)) }, label = { Text(stringResource(FACES.getValue(f)), fontFamily = remember(f) { FontFamily(typeface(f)) }) }) }
            }
        },
        strip = {
            Strip {
                Choice(stringResource(R.string.add_text), false, onClick = { onWrite(0) }) { Icon(Icons.Default.Add, null, tint = it) }
                if (words != null) {
                    Choice(stringResource(R.string.edit), false, onClick = { onWrite(words.id) }) { Icon(Icons.Outlined.Edit, null, tint = it) }
                    Choice(stringResource(R.string.colour), aspect == Aspect.COLOUR, onClick = { aspect = Aspect.COLOUR }) { Icon(Icons.Outlined.Palette, null, tint = it) }
                    Choice(stringResource(R.string.font), aspect == Aspect.FONT, onClick = { aspect = Aspect.FONT }) { Icon(Icons.Outlined.TextFormat, null, tint = it) }
                    Choice(stringResource(R.string.bold), words.bold, onClick = { model.change(words.copy(bold = !words.bold)) }) { Icon(Icons.Default.FormatBold, null, tint = it) }
                    Choice(stringResource(R.string.plate), words.plate, onClick = { model.change(words.copy(plate = !words.plate)) }) { Icon(Icons.Outlined.Rectangle, null, tint = it) }
                    Choice(stringResource(R.string.delete), false, onClick = { model.removeWords(words) }) { Icon(Icons.Outlined.Delete, null, tint = it) }
                }
            }
        },
    )
}

private val FACES = mapOf(Face.PLAIN to R.string.plain, Face.SERIF to R.string.serif, Face.NARROW to R.string.narrow, Face.MONO to R.string.mono, Face.CASUAL to R.string.casual, Face.SCRIPT to R.string.script)

private enum class Edge { WIDTH, CORNERS, COLOUR }

@Composable
fun BorderTool(border: Border, onLive: (Border) -> Unit, onDone: () -> Unit, onChange: (Border) -> Unit) {
    var edge by rememberSaveable { mutableStateOf(Edge.WIDTH) }
    Panel(
        top = {
            when (edge) {
                Edge.WIDTH -> OneSlider(stringResource(R.string.border_width), border.width, 0, onMove = { onLive(border.copy(width = it)) }, onDone = onDone, onReset = { onChange(border.copy(width = 0)) })
                Edge.CORNERS -> OneSlider(stringResource(R.string.corners), border.round, 0, onMove = { onLive(border.copy(round = it)) }, onDone = onDone, onReset = { onChange(border.copy(round = 0)) })
                Edge.COLOUR -> Colours(border.colour) { onChange(border.copy(colour = it)) }
            }
        },
        strip = {
            Strip {
                Choice(stringResource(R.string.border_width), edge == Edge.WIDTH, onClick = { edge = Edge.WIDTH }, note = border.width.takeIf { it > 0 }?.toString()) { Icon(Icons.Outlined.BorderOuter, null, tint = it) }
                Choice(stringResource(R.string.corners), edge == Edge.CORNERS, onClick = { edge = Edge.CORNERS }, note = border.round.takeIf { it > 0 }?.toString()) { Icon(Icons.Outlined.RoundedCorner, null, tint = it) }
                Choice(stringResource(R.string.colour), edge == Edge.COLOUR, onClick = { edge = Edge.COLOUR }) { Icon(Icons.Outlined.Palette, null, tint = it) }
                Choice(stringResource(R.string.square), border.square, onClick = { onChange(border.copy(square = !border.square)) }) { Icon(Icons.Outlined.CropSquare, null, tint = it) }
            }
        },
    )
}

private val KNOBS = mapOf(
    Knob.BRIGHTNESS to (R.string.brightness to Icons.Outlined.LightMode), Knob.CONTRAST to (R.string.contrast to Icons.Outlined.Contrast), Knob.COLOUR to (R.string.colour to Icons.Outlined.InvertColors),
    Knob.WARMTH to (R.string.warmth to Icons.Outlined.Thermostat), Knob.FADE to (R.string.fade to Icons.Outlined.Gradient), Knob.VIGNETTE to (R.string.vignette to Icons.Outlined.Vignette),
)

private val FILTERS = mapOf(
    Filter.NONE to R.string.original, Filter.VIVID to R.string.vivid, Filter.BRIGHT to R.string.bright, Filter.WARM to R.string.warm, Filter.COOL to R.string.cool,
    Filter.FILM to R.string.film, Filter.FADED to R.string.faded, Filter.ROSE to R.string.rose, Filter.GREY to R.string.grey, Filter.NOIR to R.string.noir, Filter.SEPIA to R.string.sepia,
)

private class Ratio(val name: Int?, val text: String, val value: Float?)

private val RATIOS = listOf(
    Ratio(R.string.free, "", null), Ratio(R.string.original, "", Shape.ORIGINAL), Ratio(null, "1:1", 1f),
    Ratio(null, "4:5", 4 / 5f), Ratio(null, "9:16", 9 / 16f), Ratio(null, "16:9", 16 / 9f), Ratio(null, "3:4", 3 / 4f), Ratio(null, "4:3", 4 / 3f),
    Ratio(null, "2:3", 2 / 3f), Ratio(null, "3:2", 3 / 2f), Ratio(null, "5:4", 5 / 4f),
)

/** A track that fills from 0, wherever that lies on it. */
@Composable
fun Track(value: Float, least: Float, most: Float) {
    val on = MaterialTheme.colorScheme.primary
    val off = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
    Canvas(Modifier.fillMaxWidth().height(4.dp)) {
        val y = size.height / 2
        val at = { v: Float -> size.width * (v - least) / (most - least) }
        drawLine(off, Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
        drawLine(on, Offset(at(maxOf(least, 0f)), y), Offset(at(value), y), size.height)
    }
}

/** A name, a track that fills from 0, and a number that sets it back when tapped. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SliderRow(name: String, value: Int, least: Int, onMove: (Int) -> Unit, onDone: () -> Unit, onReset: () -> Unit) {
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

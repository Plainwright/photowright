package app.plainwright.photo.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.graphics.Canvas
import androidx.core.graphics.scale
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.plainwright.photo.R
import app.plainwright.photo.data.Opened
import app.plainwright.photo.data.Pictures
import app.plainwright.photo.data.Work
import app.plainwright.photo.data.Works
import app.plainwright.photo.image.draw
import app.plainwright.photo.image.findHeal
import app.plainwright.photo.image.heal
import app.plainwright.photo.image.render
import app.plainwright.photo.model.Border
import app.plainwright.photo.model.Edit
import app.plainwright.photo.model.Fit
import app.plainwright.photo.model.Heal
import app.plainwright.photo.model.History
import app.plainwright.photo.model.Layout
import app.plainwright.photo.model.Page
import app.plainwright.photo.model.Shape
import app.plainwright.photo.model.Spot
import app.plainwright.photo.model.Tone
import app.plainwright.photo.model.Words
import app.plainwright.photo.model.readEdit
import app.plainwright.photo.model.readLayout
import app.plainwright.photo.model.sized
import app.plainwright.photo.model.then
import app.plainwright.photo.model.writeEdit
import app.plainwright.photo.model.writeLayout
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What is on the screen. */
data class EditorState(
    /** With everything healed that has been painted over; [plain] is the photo as it was. */
    val photo: Opened? = null,
    val plain: Opened? = null,
    val edits: History<Edit> = History(Edit()),
    /** The edit while a slider is held or text is dragged; null when none is. */
    val live: Edit? = null,
    /** The text whose tools are out. */
    val picked: Int? = null,
    /** What was painted over and is being worked on. */
    val healing: List<Heal> = emptyList(),
    val opening: Boolean = false,
    val working: Boolean = false,
) {
    val shape: Shape get() = edits.now.shape
    val edit: Edit get() = live ?: edits.now
    val tone: Tone get() = edit.tone
    val word: Words? get() = edit.words.firstOrNull { it.id == picked }
}

/** A collage: its folder, its photos as they were picked, and how they lie on the page. */
class CollageWork(val id: String, val name: String, val photos: List<Uri>, val layout: Layout)

sealed interface Event {
    data class Message(val text: Int, val picture: Uri? = null) : Event
    data class Share(val intent: Intent) : Event
}

class EditorViewModel(private val app: Application, private val handle: SavedStateHandle) : AndroidViewModel(app) {
    private val flow = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = flow
    private val channel = Channel<Event>(Channel.BUFFERED)
    val events = channel.receiveAsFlow()
    private val works = Works(app)
    private val shelved = MutableStateFlow<List<Work>?>(null)

    /** Everything someone worked on; null until it was read. */
    val shelf: StateFlow<List<Work>?> = shelved
    private val writing = Mutex()

    /** What was written of each work last. */
    private val written = ConcurrentHashMap<String, String>()
    private var opening: Job? = null
    private var following: Job? = null

    init {
        viewModelScope.launch {
            val last = handle.get<String>(WORK)
            withContext(Dispatchers.IO) { works.tidy(last) }
            refresh()
            // Android may have closed the app in the background; what was open comes back.
            if (last != null) withContext(Dispatchers.IO) { works.read(last) }?.let(::reopen)
        }
    }

    private suspend fun refresh() {
        shelved.value = withContext(Dispatchers.IO) { works.all() }
    }

    /** Whether another app handed the photo over; then leaving it leads back there. */
    val outside: Boolean get() = handle[OUTSIDE] ?: false

    /** Starts on a new photo: it is copied in, so that it stays with the work. */
    fun open(uri: Uri, outside: Boolean = false) = begin(outside) {
        val name = Pictures.name(app.contentResolver, uri)
        Triple(works.keep(listOf(uri)), name, Edit())
    }

    /** Goes on where someone stopped. */
    fun reopen(work: Work) {
        if (work.text.startsWith(PAGE)) openCollage(work)
        else begin(outside = false) { Triple(work.id, work.name, readEdit(work.text)) }
    }

    private fun begin(outside: Boolean, find: () -> Triple<String, String, Edit>) {
        opening?.cancel()
        opening = viewModelScope.launch {
            put()
            handle[OUTSIDE] = outside
            flow.update { it.copy(opening = true) }
            val found = attempt { find().let { (id, name, edit) -> Triple(id, Pictures.open(app, Uri.fromFile(works.photo(id)), PREVIEW, name), edit) } }
            if (found == null) {
                flow.update { it.copy(opening = false) }
                channel.send(Event.Message(R.string.cant_open))
            } else {
                val (id, photo, edit) = found
                handle[WORK] = id
                flow.value = EditorState(photo, photo, History(edit))
                follow(photo)
            }
        }
    }

    /** Keeps the work as it is now, after every change and before it is closed. Only what someone changed counts as work. */
    private suspend fun put() {
        val id = handle.get<String>(WORK) ?: return
        val now = flow.value
        val photo = now.photo ?: return
        writing.withLock {
            val text = writeEdit(now.edits.now)
            if (text == written[id] || now.edits.now.untouched && written[id] == null && works.read(id) == null) return
            val done = attempt { works.write(id, photo.name, text, small(photo, now.edits.now)) }
            if (done != null) written[id] = text else channel.send(Event.Message(R.string.cant_keep))
        }
    }

    suspend fun small(work: Work): Bitmap? = withContext(Dispatchers.IO) { runCatching { works.small(work.id) }.getOrNull() }

    fun delete(work: Work) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { works.delete(work.id) }
            refresh()
        }
    }

    /** Keeps the photo on the screen healed as far as the edit says, also when that is undone. */
    private fun follow(plain: Opened) {
        following?.cancel()
        following = viewModelScope.launch(Dispatchers.Default) {
            var done = emptyList<Heal>()
            var shown = plain
            flow.map { it.edits.now.heals }.distinctUntilChanged().conflate().collect { heals ->
                if (heals == done) return@collect
                // Only the new ones when there are more, else all of them again.
                val more = heals.size > done.size && heals.subList(0, done.size) == done
                val next = (if (more) shown.preview else plain.preview).copy(Bitmap.Config.ARGB_8888, true)
                heal(next, if (more) heals.drop(done.size) else heals)
                done = heals
                shown = if (heals.isEmpty()) plain else plain.with(next)
                flow.update { s -> if (s.plain === plain) s.copy(photo = shown, healing = emptyList()) else s }
            }
        }
    }

    /** The finished picture, small, for the home page. */
    private fun small(photo: Opened, edit: Edit): Bitmap {
        val (w, h) = edit.size(photo.preview.width, photo.preview.height)
        val (wide, high) = sized(w, h, SMALL)
        val out = Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888)
        draw(Canvas(out), photo.preview, edit, RectF(0f, 0f, wide.toFloat(), high.toFloat()))
        out.setHasAlpha(photo.preview.hasAlpha() && edit.border.none)
        return out
    }

    private val pages = MutableStateFlow<CollageWork?>(null)

    /** The collage that is open; null when none is. */
    val collage: StateFlow<CollageWork?> = pages

    /** A new page from [uris]. One photo alone is no collage: it is opened to be edited. */
    fun startCollage(uris: List<Uri>, name: String) {
        if (uris.size == 1) return open(uris[0])
        opening?.cancel()
        opening = viewModelScope.launch {
            flow.update { it.copy(opening = true) }
            val id = attempt { works.keep(uris) }
            flow.update { it.copy(opening = false) }
            if (id == null) channel.send(Event.Message(R.string.cant_open)) else show(id, name, Layout(Page(), List(uris.size) { it to Fit() }))
        }
    }

    private fun openCollage(work: Work) {
        readLayout(work.text)?.let { show(work.id, work.name, it) }
    }

    private fun show(id: String, name: String, layout: Layout) {
        handle[WORK] = id
        pages.value = CollageWork(id, name, layout.photos.indices.map { Uri.fromFile(works.photo(id, it)) }, layout)
    }

    /** Keeps a page as it is now, with a small [picture] of it. */
    fun keepCollage(layout: Layout, picture: Bitmap?) {
        val work = pages.value ?: return
        viewModelScope.launch { writing.withLock { attempt { works.write(work.id, work.name, writeLayout(layout), picture) } } }
    }

    fun closeCollage() {
        handle.remove<String>(WORK)
        pages.value = null
        viewModelScope.launch {
            // After the last of it was written.
            writing.withLock {}
            refresh()
        }
    }

    /** Takes away what was painted over. */
    fun paintOver(spots: List<Spot>, radius: Float) {
        val now = flow.value
        val photo = now.photo ?: return
        if (now.healing.isNotEmpty()) return
        flow.update { it.copy(healing = listOf(Heal(spots, radius, 0f, 0f))) }
        viewModelScope.launch {
            val found = withContext(Dispatchers.Default) { findHeal(photo.preview, spots, radius) }
            if (found != null && flow.value.plain === now.plain) change(flow.value.edits.now.let { it.copy(heals = it.heals + found) })
            else {
                flow.update { it.copy(healing = emptyList()) }
                if (found == null) channel.send(Event.Message(R.string.cant_heal))
            }
        }
    }

    /** Puts the work away. Nothing is lost: it is on the home page. */
    fun close() {
        opening?.cancel()
        viewModelScope.launch {
            put()
            following?.cancel()
            handle.remove<String>(WORK)
            flow.value = EditorState()
            withContext(Dispatchers.IO) { works.tidy(null) }
            refresh()
        }
    }

    /** One finished change: a button, or a finger that let go. */
    fun change(shape: Shape) = change(flow.value.edits.now.copy(shape = shape))

    fun change(tone: Tone) = change(flow.value.edits.now.copy(tone = tone))

    private fun change(edit: Edit) {
        flow.update { it.copy(edits = it.edits.then(edit), live = null) }
        remember()
    }

    /** A slider being moved. */
    fun live(tone: Tone) = flow.update { it.copy(live = it.edits.now.copy(tone = tone)) }

    fun live(words: Words) = flow.update { it.copy(live = it.edits.now.let { e -> e.copy(words = e.words.with(words)) }) }

    fun live(border: Border) = flow.update { it.copy(live = it.edits.now.copy(border = border)) }

    fun change(words: Words) = change(flow.value.edits.now.let { it.copy(words = it.words.with(words)) })

    fun change(border: Border) = change(flow.value.edits.now.copy(border = border))

    /** What a finger was doing, kept as it is now. */
    fun settle() = change(flow.value.edit)

    private fun List<Words>.with(words: Words) = map { if (it.id == words.id) words else it }

    fun pick(id: Int?) = flow.update { it.copy(picked = id) }

    fun addWords(text: String) {
        val now = flow.value.edits.now
        val id = (now.words.maxOfOrNull(Words::id) ?: 0) + 1
        // A little lower each time, so that new text doesn't hide the last one.
        change(now.copy(words = now.words + Words(id, text, y = 0.5f + (now.words.size % 4) * 0.12f)))
        pick(id)
    }

    fun removeWords(words: Words) {
        change(flow.value.edits.now.let { it.copy(words = it.words - words) })
        pick(null)
    }

    fun undo() { flow.update { it.copy(edits = it.edits.undo()) }; remember() }

    fun redo() { flow.update { it.copy(edits = it.edits.redo()) }; remember() }

    /** Saves a copy, its longer side at most [side]: to the gallery, or to [to] where Android has no gallery folder for apps yet. */
    fun save(side: Int? = null, to: Uri? = null) = work { photo, edit ->
        val uri = withPicture(photo, edit, side) { picture ->
            if (to != null) to.also { Pictures.write(app, picture, it) }
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Pictures.saveToGallery(app, picture, photo.name)
            else throw IOException("Needs a place")
        }
        channel.send(if (uri != null) Event.Message(R.string.saved, uri) else Event.Message(R.string.cant_save))
    }

    /** Hands a copy to another app, its longer side at most [side]. */
    fun share(side: Int? = null) = work { photo, edit ->
        val intent = withPicture(photo, edit, side) { Pictures.share(app, it, photo.name) }
        channel.send(if (intent != null) Event.Share(intent) else Event.Message(R.string.cant_save))
    }

    private fun work(block: suspend (Opened, Edit) -> Unit) {
        val now = flow.value
        val photo = now.photo ?: return
        if (now.working) return
        flow.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                block(photo, now.edits.now)
            } finally {
                flow.update { it.copy(working = false) }
            }
        }
    }

    private suspend fun <T> withPicture(photo: Opened, edit: Edit, side: Int?, use: (Bitmap) -> T): T? = attempt {
        // Read smaller to begin with, which is quicker and sharper than shrinking what comes out.
        val (w, h) = edit.size(photo.width, photo.height)
        val (wide, high) = sized(w, h, side)
        val full = Pictures.full(app, photo.uri, side?.let { (maxOf(wide, high).toFloat() / maxOf(w, h) * maxOf(photo.width, photo.height)).roundToInt() })
        heal(full, edit.heals)
        val made = render(full, edit)
        if (made !== full) full.recycle()
        // Rounding can leave it a pixel off.
        val picture = if (made.width == wide && made.height == high) made else made.scale(wide, high).also { made.recycle() }
        try {
            use(picture)
        } finally {
            picture.recycle()
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun remember() {
        viewModelScope.launch { put() }
    }

    private companion object {
        const val WORK = "work"
        const val OUTSIDE = "outside"

        /** How the text of a collage begins. */
        const val PAGE = "page "

        /** The longer side of the picture on the home page. */
        const val SMALL = 640

        /** The longer side of the copy on the screen: sharp on any phone, and quick to draw. */
        const val PREVIEW = 2048
    }
}

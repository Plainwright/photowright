package app.plainwright.photo.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.plainwright.photo.R
import app.plainwright.photo.data.Opened
import app.plainwright.photo.data.Pictures
import app.plainwright.photo.image.render
import app.plainwright.photo.model.Box
import app.plainwright.photo.model.History
import app.plainwright.photo.model.Shape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** What is on the screen. [saved] is the edit that was last saved, so leaving asks only when something would be lost. */
data class EditorState(
    val photo: Opened? = null,
    val shapes: History<Shape> = History(Shape()),
    val saved: Shape = Shape(),
    val opening: Boolean = false,
    val working: Boolean = false,
) {
    val shape: Shape get() = shapes.now
    val unsaved: Boolean get() = photo != null && shape != saved && !shape.untouched
}

sealed interface Event {
    data class Message(val text: Int, val picture: Uri? = null) : Event
    data class Share(val intent: Intent) : Event
}

class EditorViewModel(private val app: Application, private val handle: SavedStateHandle) : AndroidViewModel(app) {
    private val flow = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = flow
    private val channel = Channel<Event>(Channel.BUFFERED)
    val events = channel.receiveAsFlow()
    private var opening: Job? = null

    init {
        // Android may have closed the app in the background; the photo and the edit come back.
        handle.get<String>(PHOTO)?.let { open(it.toUri(), handle.get<FloatArray>(SHAPE)?.let(::unpack)) }
    }

    fun open(uri: Uri, shape: Shape? = null) {
        opening?.cancel()
        opening = viewModelScope.launch {
            flow.update { it.copy(opening = true) }
            val photo = attempt { Pictures.open(app, uri, PREVIEW) }
            if (photo == null) {
                flow.update { it.copy(opening = false) }
                channel.send(Event.Message(R.string.cant_open))
            } else {
                handle[PHOTO] = uri.toString()
                flow.value = EditorState(photo, History(shape ?: Shape()))
                remember()
            }
        }
    }

    fun close() {
        opening?.cancel()
        handle.remove<String>(PHOTO)
        handle.remove<FloatArray>(SHAPE)
        flow.value = EditorState()
    }

    /** One finished change: a button, or a finger that let go. */
    fun change(shape: Shape) {
        flow.update { it.copy(shapes = it.shapes.then(shape)) }
        remember()
    }

    fun undo() { flow.update { it.copy(shapes = it.shapes.undo()) }; remember() }

    fun redo() { flow.update { it.copy(shapes = it.shapes.redo()) }; remember() }

    /** Saves a copy: to the gallery, or to [to] where Android has no gallery folder for apps yet. */
    fun save(to: Uri? = null) = work { photo, shape ->
        val uri = withPicture(photo, shape) { picture ->
            if (to != null) to.also { Pictures.write(app, picture, it) }
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Pictures.saveToGallery(app, picture, photo.name)
            else throw IOException("Needs a place")
        }
        if (uri != null) flow.update { it.copy(saved = shape) }
        channel.send(if (uri != null) Event.Message(R.string.saved, uri) else Event.Message(R.string.cant_save))
    }

    fun share() = work { photo, shape ->
        val intent = withPicture(photo, shape) { Pictures.share(app, it, photo.name) }
        channel.send(if (intent != null) Event.Share(intent) else Event.Message(R.string.cant_save))
    }

    private fun work(block: suspend (Opened, Shape) -> Unit) {
        val now = flow.value
        val photo = now.photo ?: return
        if (now.working) return
        flow.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                block(photo, now.shape)
            } finally {
                flow.update { it.copy(working = false) }
            }
        }
    }

    private suspend fun <T> withPicture(photo: Opened, shape: Shape, use: (android.graphics.Bitmap) -> T): T? = attempt {
        val full = Pictures.full(app, photo.uri)
        val picture = render(full, shape)
        if (picture !== full) full.recycle()
        try {
            use(picture)
        } finally {
            picture.recycle()
        }
    }

    private suspend fun <T> attempt(block: () -> T): T? = withContext(Dispatchers.IO) {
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
        handle[SHAPE] = pack(flow.value.shape)
    }

    private fun pack(s: Shape) = floatArrayOf(s.turns.toFloat(), if (s.mirrored) 1f else 0f, s.tilt, s.crop.left, s.crop.top, s.crop.right, s.crop.bottom, s.ratio ?: Float.NaN)

    private fun unpack(a: FloatArray) = Shape(a[0].toInt(), a[1] == 1f, a[2], Box(a[3], a[4], a[5], a[6]), a[7].takeUnless(Float::isNaN))

    private companion object {
        const val PHOTO = "photo"
        const val SHAPE = "shape"

        /** The longer side of the copy on the screen: sharp on any phone, and quick to draw. */
        const val PREVIEW = 2048
    }
}

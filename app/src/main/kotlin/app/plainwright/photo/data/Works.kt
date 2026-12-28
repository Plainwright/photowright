package app.plainwright.photo.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

/** Something someone worked on: its folder is [id], [name] is what the photo was called, and [text] everything done to it. */
class Work(val id: String, val name: String, val text: String, val changedAt: Long)

/**
 * All of someone's work, kept inside the app. Each has a folder with copies of its photos, what was done to them as text, and a small
 * picture for the home page. So it is still there when the photo is deleted from the gallery, and can always be changed further.
 */
class Works(private val context: Context) {
    private val root = File(context.filesDir, "works")

    /** The last changed first. */
    fun all(): List<Work> = root.listFiles().orEmpty().mapNotNull { read(it.name) }.sortedByDescending(Work::changedAt)

    /** Copies [uris] in, and returns the folder they are in. Throws an [IOException] when one of them can't be read. */
    fun keep(uris: List<Uri>): String {
        val id = UUID.randomUUID().toString()
        folder(id).mkdirs()
        try {
            uris.forEachIndexed { i, uri ->
                (context.contentResolver.openInputStream(uri) ?: throw IOException("Nothing there")).use { from -> photo(id, i).outputStream().use(from::copyTo) }
            }
            return id
        } catch (e: IOException) {
            delete(id)
            throw e
        } catch (e: SecurityException) {
            delete(id)
            throw IOException(e)
        }
    }

    fun photo(id: String, i: Int = 0) = File(folder(id), "photo-$i")

    /** Null for a photo nobody has done anything to yet. */
    fun read(id: String): Work? {
        val file = File(folder(id), WORK)
        return try {
            val text = file.readText()
            Work(id, URLDecoder.decode(text.substringBefore('\n'), "UTF-8"), text.substringAfter('\n', ""), file.lastModified())
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Writes next to the old one first and then puts it in its place, so there is always a whole one. */
    fun write(id: String, name: String, text: String, small: Bitmap?) {
        if (!folder(id).isDirectory) return
        small?.let { picture -> File(folder(id), SMALL).outputStream().use { picture.compress(if (picture.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 85, it) } }
        val new = File(folder(id), "$WORK.new")
        new.writeText(URLEncoder.encode(name, "UTF-8") + "\n" + text)
        if (!new.renameTo(File(folder(id), WORK))) throw IOException("Couldn't keep it")
    }

    fun small(id: String): Bitmap? = BitmapFactory.decodeFile(File(folder(id), SMALL).path)

    fun delete(id: String) {
        folder(id).deleteRecursively()
    }

    /** Photos that were opened and closed again without a change don't pile up. [open] is the one on the screen, if there is one. */
    fun tidy(open: String?) = root.listFiles().orEmpty().filter { it.name != open && !File(it, WORK).isFile }.forEach { it.deleteRecursively() }

    private fun folder(id: String) = File(root, id)

    private companion object {
        const val WORK = "work.txt"
        const val SMALL = "small"
    }
}

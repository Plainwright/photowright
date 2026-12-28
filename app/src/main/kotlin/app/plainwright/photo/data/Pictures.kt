package app.plainwright.photo.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Size
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

/** A photo as it is worked on: a smaller copy for the screen, and how big the real one is. */
class Opened(val uri: Uri, val name: String, val width: Int, val height: Int, val preview: Bitmap) {
    /** The same photo with another picture for the screen. */
    fun with(preview: Bitmap) = Opened(uri, name, width, height, preview)
}

/** Reading photos and writing copies. Nothing here ever writes to the photo that was opened. */
object Pictures {
    const val FOLDER = "PhotoWright"
    private const val QUALITY = 95

    /** Opens [uri] with its longer side at most [side] on the screen. Throws an [IOException] when it isn't a picture this phone can read. */
    fun open(context: Context, uri: Uri, side: Int, name: String = name(context.contentResolver, uri)): Opened {
        var full = Size(1, 1)
        val preview = decode(context.contentResolver, uri) { decoder, size ->
            full = size
            shrink(decoder, size, side)
        }
        return Opened(uri, name, full.width, full.height, preview)
    }

    /** The whole photo, at its full size, or with its longer side at most [side]. */
    fun full(context: Context, uri: Uri, side: Int? = null): Bitmap = decode(context.contentResolver, uri) { decoder, size -> if (side != null) shrink(decoder, size, side) }

    private fun shrink(decoder: ImageDecoder, size: Size, side: Int) {
        val scale = side.toFloat() / maxOf(size.width, size.height)
        if (scale < 1) decoder.setTargetSize((size.width * scale).roundToInt().coerceAtLeast(1), (size.height * scale).roundToInt().coerceAtLeast(1))
    }

    /** Decodes upright: Android turns the picture the way the camera was held. */
    private fun decode(resolver: ContentResolver, uri: Uri, size: (ImageDecoder, Size) -> Unit): Bitmap = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            // Kept in ordinary memory, so its pixels can be read; the graphics chip has a limit on how big a picture may be.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            decoder.isMutableRequired = true
            size(decoder, info.size)
        }
    } catch (e: SecurityException) {
        throw IOException(e)
    } catch (e: IllegalArgumentException) {
        throw IOException(e)
    }

    fun name(resolver: ContentResolver, uri: Uri): String {
        val shown = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        return (shown ?: uri.lastPathSegment.orEmpty()).substringAfterLast('/').substringBeforeLast('.').ifBlank { "Photo" }
    }

    /** A picture with see-through parts stays a PNG; everything else is a JPG. */
    fun type(picture: Bitmap): String = if (picture.hasAlpha()) "image/png" else "image/jpeg"

    fun copyName(name: String, type: String): String = "$name edited" + if (type == "image/png") ".png" else ".jpg"

    /** Puts a copy in the gallery, in Pictures/PhotoWright. An app needs no permission for pictures of its own, from Android 10 on. */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun saveToGallery(context: Context, picture: Bitmap, name: String): Uri {
        val resolver = context.contentResolver
        val type = type(picture)
        val about = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, copyName(name, type))
            put(MediaStore.Images.Media.MIME_TYPE, type)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), about) ?: throw IOException("No place for the picture")
        try {
            write(context, picture, uri)
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    /** Writes [picture] to a place someone chose. */
    fun write(context: Context, picture: Bitmap, to: Uri) {
        val format = if (type(picture) == "image/png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val done = context.contentResolver.openOutputStream(to)?.use { picture.compress(format, QUALITY, it) } ?: false
        if (!done) throw IOException("Couldn't write the picture")
    }

    /** What to hand to Android's share sheet. The copy is only for sharing; the next one replaces it. */
    fun share(context: Context, picture: Bitmap, name: String): Intent {
        val type = type(picture)
        val folder = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val file = File(folder, copyName(name, type).replace('/', '-'))
        val format = if (type == "image/png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        if (!file.outputStream().use { picture.compress(format, QUALITY, it) }) throw IOException("Couldn't write the picture")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        return Intent.createChooser(send, null)
    }
}

package app.wingpad

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** The picture the player has chosen for the banner. It is copied into the app and stays on this device. */
class BannerStore(private val context: Context) {
    private val file = File(context.noBackupFilesDir, "banner.png")
    private val mutable = MutableStateFlow<Bitmap?>(null)
    val picture: StateFlow<Bitmap?> = mutable.asStateFlow()

    /** Reads the saved picture. Call it off the main thread, like the other functions here. */
    fun load() {
        if (file.exists()) mutable.value = file.inputStream().use(BitmapFactory::decodeStream)
    }

    /** Returns false when the picture cannot be read or saved; the old one then stays. */
    fun choose(source: Uri): Boolean = try {
        val picture = decode(source)
        // Many opaque pictures carry an alpha channel; the banner shows only truly transparent ones whole.
        if (picture.hasAlpha() && !picture.isTransparent()) picture.setHasAlpha(false)
        val draft = File(file.path + ".new")
        val written = draft.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!written) throw IOException("Cannot save the picture")
        Files.move(draft.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        mutable.value = picture
        true
    } catch (error: IOException) {
        Log.w(TAG, "Cannot use the picture", error)
        false
    } catch (error: SecurityException) {
        Log.w(TAG, "No access to the picture", error)
        false
    }

    fun clear() {
        if (file.exists() && !file.delete()) Log.w(TAG, "Cannot delete the picture")
        mutable.value = null
    }

    private fun decode(source: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, source)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height))
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read(source, bounds)
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight) }
        return read(source, options) ?: throw IOException("Not a picture")
    }

    private fun read(source: Uri, options: BitmapFactory.Options): Bitmap? =
        (context.contentResolver.openInputStream(source) ?: throw IOException("Cannot open the picture"))
            .use { BitmapFactory.decodeStream(it, null, options) }

    private companion object {
        const val TAG = "WingPad"
    }
}

private fun Bitmap.isTransparent(): Boolean {
    val row = IntArray(width)
    return (0 until height).any { y ->
        getPixels(row, 0, width, 0, y, width, 1)
        row.any { it ushr 24 < 250 }
    }
}

/** By how much a picture shrinks, so that its longer side has at most 2048 pixels. */
internal fun sampleSize(width: Int, height: Int): Int {
    var size = 1
    while (maxOf(width, height) / size > 2048) size *= 2
    return size
}

package syu.justtrace.ui

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream

/** Longest side of a loaded image, in pixels. Larger images are reduced to this. */
internal const val MAX_IMAGE_SIZE = 2048

/**
 * Opens the image at [uri], upright and at most [MAX_IMAGE_SIZE] on its longest side. Returns
 * null if it can't be read. Runs off the main thread.
 */
suspend fun loadImage(resolver: ContentResolver, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.read(uri) { BitmapFactory.decodeStream(it, null, bounds) }

        // An unreadable image has a size of -1 here, and decodes to null below
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
        }
        val exif = readExif(resolver, uri)
        resolver.read(uri) { BitmapFactory.decodeStream(it, null, options) }?.reducedAndTurned(exif)
    } catch (e: Exception) {
        // Apps that provide files can fail in many ways, not only with an IOException
        Log.w("ImageLoader", "Can't open the image", e)
        null
    } catch (e: OutOfMemoryError) {
        Log.w("ImageLoader", "Not enough memory for the image", e)
        null
    }
}

/**
 * How much to reduce an image while decoding it: the largest power of two that still leaves
 * the longest side at [MAX_IMAGE_SIZE] or more. The small rest is done afterwards, which looks better
 * than decoding an image that is already too small.
 */
internal fun sampleSize(width: Int, height: Int): Int {
    var sample = 1
    while (maxOf(width, height) / (sample * 2) >= MAX_IMAGE_SIZE) sample *= 2
    return sample
}

/** The photo's extra data, which says which way up it is; null when it can't be read. */
private fun readExif(resolver: ContentResolver, uri: Uri): ExifInterface? = try {
    resolver.read(uri) { ExifInterface(it) }
} catch (e: Exception) {
    // Never reject a readable picture because of its extra data
    null
}

private fun Bitmap.reducedAndTurned(exif: ExifInterface?): Bitmap {
    val matrix = Matrix()
    val longest = maxOf(width, height)
    if (longest > MAX_IMAGE_SIZE) {
        val scale = MAX_IMAGE_SIZE.toFloat() / longest
        matrix.setScale(scale, scale)
    }
    if (exif != null) {
        // ExifInterface expects this order: first flip, then rotate
        if (exif.isFlipped) matrix.postScale(-1f, 1f)
        matrix.postRotate(exif.rotationDegrees.toFloat())
    }
    if (matrix.isIdentity) return this
    val result = Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
    // Free the larger original at once
    if (result !== this) recycle()
    return result
}

private inline fun <T> ContentResolver.read(uri: Uri, block: (InputStream) -> T): T =
    (openInputStream(uri) ?: throw IOException("No data for this image")).use(block)

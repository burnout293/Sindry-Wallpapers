package io.github.burnout293.wallpapers.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

object Images {
    /** Decodes a picture upright, its longest side at most [maxEdge] pixels. */
    fun decode(file: File, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null

        var sample = 1
        while (longest / (sample * 2) >= maxEdge) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = try {
            BitmapFactory.decodeFile(file.path, options)
        } catch (_: OutOfMemoryError) {
            null
        } ?: return null
        return upright(shrink(decoded, maxEdge), file)
    }

    /** Full size of a picture as one sees it, once turned upright. */
    fun uprightSize(file: File): Pair<Int, Int>? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        val turned = try {
            ExifInterface(file).rotationDegrees % 180 != 0
        } catch (_: IOException) {
            false
        }
        return if (turned) bounds.outHeight to bounds.outWidth else bounds.outWidth to bounds.outHeight
    }

    fun shrink(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val ratio = maxEdge / max(bitmap.width, bitmap.height).toFloat()
        if (ratio >= 1f) return bitmap
        val width = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return bitmap.scale(width, height)
    }

    fun saveJpeg(bitmap: Bitmap, target: File) {
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    }

    private fun upright(bitmap: Bitmap, file: File): Bitmap {
        val exif = try {
            ExifInterface(file)
        } catch (_: IOException) {
            return bitmap
        }
        val matrix = Matrix()
        if (exif.isFlipped) matrix.postScale(-1f, 1f)
        matrix.postRotate(exif.rotationDegrees.toFloat())
        if (matrix.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}

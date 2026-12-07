@file:android.annotation.SuppressLint("ExifInterface") // Used only on Android 8, before ImageDecoder.

package com.overdrive.app.artwork

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

private const val IMAGE_EDGE = 1_024
private const val MAX_SOURCE_PIXELS = 150_000_000L

/** Creates a bounded square copy without carrying EXIF, including GPS, out of Android. */
internal fun ContentResolver.saveCarPhoto(uri: Uri, destination: File) {
    val photo = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(this, uri)) { decoder, info, _ ->
            validateDimensions(info.size.width, info.size.height)
            val scale = (IMAGE_EDGE.toDouble() / maxOf(info.size.width, info.size.height)).coerceAtMost(1.0)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSize(
                (info.size.width * scale).roundToInt().coerceAtLeast(1),
                (info.size.height * scale).roundToInt().coerceAtLeast(1),
            )
        }
    } else decodeLegacyPhoto(uri)

    val square = createBitmap(IMAGE_EDGE, IMAGE_EDGE, Bitmap.Config.ARGB_8888)
    try {
        val scale = IMAGE_EDGE.toDouble() / maxOf(photo.width, photo.height)
        val width = (photo.width * scale).roundToInt().coerceAtLeast(1)
        val height = (photo.height * scale).roundToInt().coerceAtLeast(1)
        val left = (IMAGE_EDGE - width) / 2
        val top = (IMAGE_EDGE - height) / 2
        Canvas(square).apply {
            drawColor(0xff0c1424.toInt())
            drawBitmap(photo, null, Rect(left, top, left + width, top + height), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        destination.outputStream().use { output ->
            if (!square.compress(Bitmap.CompressFormat.JPEG, 88, output)) throw IOException("Invalid photo")
        }
    } finally {
        square.recycle()
        photo.recycle()
    }
}

private fun ContentResolver.decodeLegacyPhoto(uri: Uri): Bitmap {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    validateDimensions(options.outWidth, options.outHeight)
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > IMAGE_EDGE * 2) {
        options.inSampleSize *= 2
    }
    val orientation = openInputStream(uri)?.use { stream ->
        runCatching { ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
            .getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }
    val bitmap = openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: throw IOException("Invalid photo")
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
    }
    if (matrix.isIdentity) return bitmap
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { bitmap.recycle() }
}

private fun validateDimensions(width: Int, height: Int) {
    if (width < 1 || height < 1 || width.toLong() * height > MAX_SOURCE_PIXELS) throw IOException("Invalid photo size")
}

package com.liqa.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import java.io.ByteArrayOutputStream

/** Simple colour filters applied to a photo on this phone before it is uploaded. */
enum class PhotoFilter(val label: String, val matrix: FloatArray?) {
    None(Str.s(R.string.beautyfilters_001), null),
    Mono(Str.s(R.string.beautyfilters_005), ColorMatrix().also { it.setSaturation(0f) }.array),
    Warm(Str.s(R.string.beautyfilters_004), floatArrayOf(1.1f, 0f, 0f, 0f, 8f, 0f, 1.0f, 0f, 0f, 0f, 0f, 0f, 0.88f, 0f, -6f, 0f, 0f, 0f, 1f, 0f)),
    Cool(Str.s(R.string.photofilters_001), floatArrayOf(0.9f, 0f, 0f, 0f, -6f, 0f, 1.0f, 0f, 0f, 0f, 0f, 0f, 1.12f, 0f, 8f, 0f, 0f, 0f, 1f, 0f)),
    Vivid(Str.s(R.string.photofilters_002), ColorMatrix().also { it.setSaturation(1.5f) }.array),
}

object PhotoPipeline {
    const val MAX_SIDE = 1080
    const val MAX_BYTES = 900 * 1024 // server limit is 1 MiB

    /** Scale down, apply [filter], re-encode as JPEG. Re-encoding also drops EXIF (GPS, device) metadata. */
    fun process(src: Bitmap, filter: PhotoFilter): ByteArray {
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(src.width, src.height))
        val w = maxOf(1, (src.width * scale).toInt()); val h = maxOf(1, (src.height * scale).toInt())
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        filter.matrix?.let { paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(it)) }
        Canvas(out).drawBitmap(Bitmap.createScaledBitmap(src, w, h, true), 0f, 0f, paint)
        var q = 85
        while (true) {
            val bos = ByteArrayOutputStream()
            out.compress(Bitmap.CompressFormat.JPEG, q, bos)
            val bytes = bos.toByteArray()
            if (bytes.size <= MAX_BYTES || q <= 40) return bytes
            q -= 15
        }
    }
}

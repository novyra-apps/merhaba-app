package com.liqa.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.io.ByteArrayOutputStream

/**
 * Keeps the last frame of the call on screen, so a report can carry one picture of what the reporter
 * saw. One frame in memory, overwritten constantly, no recording: the point is evidence of one moment,
 * not a copy of the call.
 *
 * Frames arrive as I420; the phone's JPEG encoder wants NV21, so the three planes are copied across
 * respecting their strides. Any failure leaves the previous frame in place instead of throwing into
 * WebRTC's capture thread.
 */
class FrameGrabber : VideoSink {
    @Volatile private var yuv: ByteArray? = null
    @Volatile private var width = 0
    @Volatile private var height = 0
    @Volatile private var rotation = 0

    override fun onFrame(frame: VideoFrame) {
        try {
            val src = frame.buffer.toI420() ?: return
            try {
                val w = src.width
                val h = src.height
                if (w <= 0 || h <= 0) return
                val nv21 = ByteArray(w * h * 3 / 2)
                var out = 0
                for (row in 0 until h) {                       // Y: stride may exceed width
                    val base = row * src.strideY
                    val buf = src.getDataY()
                    buf.position(base)
                    buf.get(nv21, out, w)
                    out += w
                }
                for (row in 0 until h / 2) {                   // interleaved V and U
                    val baseV = row * src.strideV
                    val baseU = row * src.strideU
                    val bufV = src.getDataV()
                    val bufU = src.getDataU()
                    var o = w * h + row * w
                    for (col in 0 until w / 2) {
                        bufV.position(baseV + col); nv21[o++] = bufV.get()
                        bufU.position(baseU + col); nv21[o++] = bufU.get()
                    }
                }
                yuv = nv21
                width = w
                height = h
                rotation = frame.rotation
            } finally {
                src.release()
            }
        } catch (_: Throwable) {
            // Keep whatever we had: a broken frame must never break the call.
        }
    }

    /** The last frame as a JPEG, upright, or null when nothing has been drawn yet. */
    fun jpeg(quality: Int = 70): ByteArray? {
        val data = yuv ?: return null
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return null
        return try {
            val out = ByteArrayOutputStream()
            YuvImage(data, ImageFormat.NV21, w, h, null).compressToJpeg(Rect(0, 0, w, h), quality, out)
            val raw = out.toByteArray()
            if (rotation == 0) raw else rotate(raw, rotation)
        } catch (_: Throwable) {
            null
        }
    }

    private fun rotate(jpeg: ByteArray, degrees: Int): ByteArray? {
        val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return jpeg
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        val turned = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        val out = ByteArrayOutputStream()
        turned.compress(Bitmap.CompressFormat.JPEG, 70, out)
        if (turned !== bmp) turned.recycle()
        bmp.recycle()
        return out.toByteArray()
    }
}

package com.liqa.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.webrtc.JavaI420Buffer
import org.webrtc.VideoFrame
import org.webrtc.VideoProcessor
import org.webrtc.VideoSink
import kotlin.math.roundToInt

/** Camera beauty filters. Applied to the OUTGOING video, so the peer sees the filter too. */
enum class MFilter(val label: String) {
    NONE(Str.s(R.string.beautyfilters_001)),
    SMOOTH(Str.s(R.string.beautyfilters_002)),
    BRIGHT(Str.s(R.string.beautyfilters_003)),
    WARM(Str.s(R.string.beautyfilters_004)),
    MONO(Str.s(R.string.beautyfilters_005)),
}

/** The filter chosen in the UI. Compose state, read by the capture thread once per frame. */
object VideoFilterState {
    var current by mutableStateOf(MFilter.NONE)
}

/**
 * Pure I420 pixel transforms. The ByteArray helpers are JVM-testable;
 * [apply] wires them to WebRTC buffers.
 */
object BeautyEngine {

    private data class Recipe(val lut: IntArray?, val uOffset: Int, val vOffset: Int, val mono: Boolean, val blur: Boolean)

    private fun recipe(filter: MFilter): Recipe = when (filter) {
        MFilter.NONE -> Recipe(null, 0, 0, mono = false, blur = false)
        MFilter.SMOOTH -> Recipe(lut(1.05f, 6), 0, 0, mono = false, blur = true)
        MFilter.BRIGHT -> Recipe(lut(1.10f, 12), 0, 0, mono = false, blur = false)
        MFilter.WARM -> Recipe(lut(1.02f, 3), -6, 10, mono = false, blur = false)
        MFilter.MONO -> Recipe(null, 0, 0, mono = true, blur = false)
    }

    private fun lut(scale: Float, offset: Int): IntArray =
        IntArray(256) { (it * scale + offset).roundToInt().coerceIn(0, 255) }

    /** Copy an 8-bit plane, optionally through a lookup table. */
    fun transformPlane(src: ByteArray, srcStride: Int, dst: ByteArray, dstStride: Int, w: Int, h: Int, lut: IntArray?) {
        for (y in 0 until h) {
            val sRow = y * srcStride
            val dRow = y * dstStride
            if (lut == null) {
                System.arraycopy(src, sRow, dst, dRow, w)
            } else {
                for (x in 0 until w) dst[dRow + x] = lut[src[sRow + x].toInt() and 0xFF].toByte()
            }
        }
    }

    /** Copy a chroma plane applying an offset around the 128 midpoint (or full desaturation). */
    fun transformChroma(src: ByteArray, srcStride: Int, dst: ByteArray, dstStride: Int, w: Int, h: Int, offset: Int, mono: Boolean) {
        for (y in 0 until h) {
            val sRow = y * srcStride
            val dRow = y * dstStride
            for (x in 0 until w) {
                dst[dRow + x] = if (mono) 128.toByte()
                else ((src[sRow + x].toInt() and 0xFF) + offset).coerceIn(0, 255).toByte()
            }
        }
    }

    /** Box blur via an integral image. Radius 2 (5x5 kernel). Input is a packed w*h plane. */
    fun boxBlur(src: ByteArray, w: Int, h: Int, radius: Int = 2): ByteArray {
        val iw = w + 1
        val integral = LongArray(iw * (h + 1))
        for (y in 0 until h) {
            var rowSum = 0L
            val sRow = y * w
            val iRow = (y + 1) * iw
            val iPrev = y * iw
            for (x in 0 until w) {
                rowSum += src[sRow + x].toInt() and 0xFF
                integral[iRow + x + 1] = integral[iPrev + x + 1] + rowSum
            }
        }
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0)
            val y1 = (y + radius).coerceAtMost(h - 1)
            val iTop = y0 * iw
            val iBot = (y1 + 1) * iw
            val oRow = y * w
            for (x in 0 until w) {
                val x0 = (x - radius).coerceAtLeast(0)
                val x1 = (x + radius).coerceAtMost(w - 1)
                val sum = integral[iBot + x1 + 1] - integral[iTop + x1 + 1] - integral[iBot + x0] + integral[iTop + x0]
                out[oRow + x] = (sum / ((x1 - x0 + 1) * (y1 - y0 + 1))).toByte()
            }
        }
        return out
    }

    /** Apply [filter] to an I420 frame, returning a new buffer the caller owns. */
    fun apply(src: VideoFrame.I420Buffer, filter: MFilter): VideoFrame.I420Buffer {
        val r = recipe(filter)
        val w = src.width
        val h = src.height
        require(w % 2 == 0 && h % 2 == 0) { "odd frame size" }
        val dst = JavaI420Buffer.allocate(w, h)

        val sy = ByteArray(h * src.strideY).also { readPlane(src.dataY, it) }
        val su = ByteArray((h / 2) * src.strideU).also { readPlane(src.dataU, it) }
        val sv = ByteArray((h / 2) * src.strideV).also { readPlane(src.dataV, it) }
        val dy = ByteArray(h * dst.strideY)
        val du = ByteArray((h / 2) * dst.strideU)
        val dv = ByteArray((h / 2) * dst.strideV)

        if (r.blur) {
            val packed = ByteArray(w * h)
            for (y in 0 until h) System.arraycopy(sy, y * src.strideY, packed, y * w, w)
            val blurred = boxBlur(packed, w, h)
            for (y in 0 until h) System.arraycopy(blurred, y * w, dy, y * dst.strideY, w)
            if (r.lut != null) {
                val tmp = ByteArray(dy.size)
                transformPlane(dy, dst.strideY, tmp, dst.strideY, w, h, r.lut)
                System.arraycopy(tmp, 0, dy, 0, dy.size)
            }
        } else {
            transformPlane(sy, src.strideY, dy, dst.strideY, w, h, r.lut)
        }
        transformChroma(su, src.strideU, du, dst.strideU, w / 2, h / 2, r.uOffset, r.mono)
        transformChroma(sv, src.strideV, dv, dst.strideV, w / 2, h / 2, r.vOffset, r.mono)

        writePlane(dst.dataY, dy)
        writePlane(dst.dataU, du)
        writePlane(dst.dataV, dv)
        return dst
    }

    private fun readPlane(buf: java.nio.ByteBuffer, into: ByteArray) {
        val dup = buf.duplicate()
        dup.clear()
        dup.get(into)
    }

    private fun writePlane(buf: java.nio.ByteBuffer, from: ByteArray) {
        val dup = buf.duplicate()
        dup.clear()
        dup.put(from)
    }
}

/**
 * WebRTC video processor: every captured frame passes through the active beauty filter
 * before it reaches the encoder and the local preview, so the peer sees the same image.
 * Any failure falls back to the untouched frame.
 */
class BeautyProcessor : VideoProcessor {
    @Volatile private var sink: VideoSink? = null

    override fun setSink(s: VideoSink?) {
        sink = s
    }

    override fun onCapturerStarted(success: Boolean) {}
    override fun onCapturerStopped() {}

    override fun onFrameCaptured(frame: VideoFrame) {
        val s = sink ?: return
        val filter = VideoFilterState.current
        if (filter == MFilter.NONE) {
            s.onFrame(frame)
            return
        }
        val out = try {
            transform(frame, filter)
        } catch (_: Exception) {
            null
        }
        if (out == null) s.onFrame(frame) else {
            s.onFrame(out)
            out.release()
        }
    }

    private fun transform(frame: VideoFrame, filter: MFilter): VideoFrame? {
        val src = frame.buffer.toI420() ?: return null
        try {
            val dst = BeautyEngine.apply(src, filter)
            return VideoFrame(dst, frame.rotation, frame.timestampNs)
        } finally {
            src.release()
        }
    }
}

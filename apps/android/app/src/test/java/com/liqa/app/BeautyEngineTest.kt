package com.liqa.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class BeautyEngineTest {

    @Test
    fun `identity plane copy without lut`() {
        val src = byteArrayOf(1, 2, 3, 4, 5, 6)
        val dst = ByteArray(6)
        BeautyEngine.transformPlane(src, 3, dst, 3, 3, 2, null)
        assertArrayEquals(src, dst)
    }

    @Test
    fun `lut brightens and clamps`() {
        val src = byteArrayOf(100, 200.toByte(), -1) // 100, 200, 255
        val dst = ByteArray(3)
        val lut = IntArray(256) { (it * 2).coerceIn(0, 255) }
        BeautyEngine.transformPlane(src, 3, dst, 3, 3, 1, lut)
        assertEquals(200, dst[0].toInt() and 0xFF)
        assertEquals(255, dst[1].toInt() and 0xFF) // 400 clamped
        assertEquals(255, dst[2].toInt() and 0xFF)
    }

    @Test
    fun `chroma offset respects strides and clamps`() {
        // 2x2 chroma, source stride 3 (one padding byte per row)
        val src = byteArrayOf(120, 5, 99, 130.toByte(), -1, 99)
        val dst = ByteArray(6)
        BeautyEngine.transformChroma(src, 3, dst, 3, 2, 2, offset = 10, mono = false)
        assertEquals(130.toByte(), dst[0])
        assertEquals(15.toByte(), dst[1])
        assertEquals(140.toByte(), dst[3])
        assertEquals(255.toByte(), dst[4]) // 255 + 10 clamped
    }

    @Test
    fun `mono chroma is flat 128`() {
        val src = byteArrayOf(0, 50, 100, 200.toByte())
        val dst = ByteArray(4)
        BeautyEngine.transformChroma(src, 2, dst, 2, 2, 2, offset = 0, mono = true)
        assertTrue(dst.all { it == 128.toByte() })
    }

    @Test
    fun `box blur smooths an impulse`() {
        val w = 9
        val h = 9
        val src = ByteArray(w * h)
        src[4 * w + 4] = 255.toByte() // bright center pixel
        val out = BeautyEngine.boxBlur(src, w, h, radius = 2)
        // Energy spreads over the 5x5 neighborhood: center is no longer 255,
        // neighbors are no longer 0, total roughly preserved.
        val center = out[4 * w + 4].toInt() and 0xFF
        val neighbor = out[4 * w + 5].toInt() and 0xFF
        assertTrue(center in 1..254)
        assertTrue(neighbor > 0)
        assertTrue(center >= neighbor)
        val corner = out[0].toInt() and 0xFF
        assertEquals(0, corner)
    }

    @Test
    fun `box blur of a flat plane is the same flat value`() {
        val src = ByteArray(25) { 77 }
        val out = BeautyEngine.boxBlur(src, 5, 5, radius = 2)
        assertTrue(out.all { (it.toInt() and 0xFF) == 77 })
    }

    @Test
    fun `filters enum labels are arabic`() {
        assertEquals("بدون", MFilter.NONE.label)
        assertEquals(5, MFilter.values().size)
    }
}

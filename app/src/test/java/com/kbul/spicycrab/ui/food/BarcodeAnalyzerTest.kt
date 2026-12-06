package com.kbul.spicycrab.ui.food

import com.google.zxing.BarcodeFormat
import com.google.zxing.oned.EAN13Writer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarcodeAnalyzerTest {

    private val analyzer = BarcodeAnalyzer {}

    /** An EAN-13 as an 8-bit luminance frame, optionally lying sideways like a portrait-held phone sees it. */
    private fun frame(code: String, sideways: Boolean): Triple<ByteArray, Int, Int> {
        val m = EAN13Writer().encode(code, BarcodeFormat.EAN_13, 400, 120)
        val (w, h) = if (sideways) m.height to m.width else m.width to m.height
        val data = ByteArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val black = if (sideways) m.get(y, x) else m.get(x, y)
            (if (black) 0 else 255).toByte()
        }
        return Triple(data, w, h)
    }

    @Test
    fun decodesLevelAndSidewaysBarcodes() {
        for (sideways in listOf(false, true)) {
            val (data, w, h) = frame("3017620422003", sideways)
            assertEquals("sideways=$sideways", "3017620422003", analyzer.decodeEitherWay(data, w, h))
        }
    }

    @Test
    fun blankFrameIsNothing() {
        assertNull(analyzer.decodeEitherWay(ByteArray(200 * 100) { -1 }, 200, 100))
    }
}

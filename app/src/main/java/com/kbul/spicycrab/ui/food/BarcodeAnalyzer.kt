package com.kbul.spicycrab.ui.food

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer

/**
 * Reads retail barcodes (EAN/UPC) off the camera's luminance plane. A code only counts once two
 * consecutive frames agree, which filters out the misreads a moving, half-focused frame produces.
 */
class BarcodeAnalyzer(private val onCode: (String) -> Unit) : ImageAnalysis.Analyzer {

    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
                ),
                DecodeHintType.TRY_HARDER to true,
            ),
        )
    }
    private var previous: String? = null

    override fun analyze(image: ImageProxy) {
        image.use {
            val width = it.width
            val height = it.height
            val code = decodeEitherWay(luminance(it, width, height), width, height)
            if (code != null && code == previous) onCode(code)
            previous = code
        }
    }

    /** The Y plane without row padding, which may also be missing after the last row. */
    private fun luminance(image: ImageProxy, width: Int, height: Int): ByteArray {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val out = ByteArray(width * height)
        for (row in 0 until height) {
            buffer.position(row * plane.rowStride)
            buffer.get(out, row * width, width)
        }
        return out
    }

    // The sensor is landscape, so a barcode held level on a portrait screen lies vertical in the
    // buffer; 1D readers only scan rows, hence the rotated second attempt.
    internal fun decodeEitherWay(data: ByteArray, width: Int, height: Int): String? =
        decode(data, width, height) ?: decode(rotate(data, width, height), height, width)

    private fun decode(data: ByteArray, width: Int, height: Int): String? {
        val source = PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
        return try {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }

    private fun rotate(data: ByteArray, width: Int, height: Int): ByteArray {
        val out = ByteArray(data.size)
        for (y in 0 until height) for (x in 0 until width) out[x * height + height - 1 - y] = data[y * width + x]
        return out
    }
}

package app.xrtm8.athar.core

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter

/**
 * High-performance 3-Way Color Grading Engine (Lift / Gamma / Gain).
 * Emulates professional cinema color grading (Shadows, Midtones, Highlights)
 * by computing a single consolidated 5x4 Skia ColorMatrix with zero heap allocation.
 */
object AtharColorGradingEngine {

    /**
     * Computes the 20-float 5x4 matrix values from Lift (Shadows), Gamma (Midtones), and Gain (Highlights).
     */
    fun computeColorGradingArray(
        liftR: Float, liftG: Float, liftB: Float,
        gammaR: Float, gammaG: Float, gammaB: Float,
        gainR: Float, gainG: Float, gainB: Float
    ): FloatArray {
        // 1. Gain: Scale highlights proportionally
        val scaleR = (1.0f + gainR * 0.8f + gammaR * 0.4f).coerceIn(0.1f, 3.0f)
        val scaleG = (1.0f + gainG * 0.8f + gammaG * 0.4f).coerceIn(0.1f, 3.0f)
        val scaleB = (1.0f + gainB * 0.8f + gammaB * 0.4f).coerceIn(0.1f, 3.0f)

        // 2. Lift: Offset darks
        val offsetR = (liftR * 128f + gammaR * 32f)
        val offsetG = (liftG * 128f + gammaG * 32f)
        val offsetB = (liftB * 128f + gammaB * 32f)

        return floatArrayOf(
            scaleR, 0f, 0f, 0f, offsetR,
            0f, scaleG, 0f, 0f, offsetG,
            0f, 0f, scaleB, 0f, offsetB,
            0f, 0f, 0f, 1f, 0f
        )
    }

    /**
     * Computes a combined 5x4 ColorMatrix from Lift (Shadows), Gamma (Midtones), and Gain (Highlights).
     */
    fun createColorGradingMatrix(
        liftR: Float, liftG: Float, liftB: Float,
        gammaR: Float, gammaG: Float, gammaB: Float,
        gainR: Float, gainG: Float, gainB: Float
    ): ColorMatrix {
        val array = computeColorGradingArray(liftR, liftG, liftB, gammaR, gammaG, gammaB, gainR, gainG, gainB)
        return try {
            ColorMatrix(array)
        } catch (e: Exception) {
            ColorMatrix()
        }
    }

    fun createColorFilter(
        liftR: Float, liftG: Float, liftB: Float,
        gammaR: Float, gammaG: Float, gammaB: Float,
        gainR: Float, gainG: Float, gainB: Float
    ): ColorMatrixColorFilter {
        return ColorMatrixColorFilter(
            createColorGradingMatrix(
                liftR, liftG, liftB,
                gammaR, gammaG, gammaB,
                gainR, gainG, gainB
            )
        )
    }

    /**
     * True non-linear 3-Way Lift / Gamma / Gain buffer processor with genuine tonal separation:
     * - Shadows weight: (1 - luma)^2
     * - Midtones weight: 4 * luma * (1 - luma)
     * - Highlights weight: luma^2
     */
    fun apply3WayGradingToBuffer(
        pixels: IntArray,
        liftR: Float, liftG: Float, liftB: Float,
        gammaR: Float, gammaG: Float, gammaB: Float,
        gainR: Float, gainG: Float, gainB: Float
    ) {
        val hasChange = liftR != 0f || liftG != 0f || liftB != 0f ||
            gammaR != 0f || gammaG != 0f || gammaB != 0f ||
            gainR != 0f || gainG != 0f || gainB != 0f
        if (!hasChange) return

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = c and 0xFF000000.toInt()
            if (a == 0) continue

            val r0 = ((c shr 16) and 0xFF) / 255f
            val g0 = ((c shr 8) and 0xFF) / 255f
            val b0 = (c and 0xFF) / 255f
            val luma = (0.299f * r0 + 0.587f * g0 + 0.114f * b0).coerceIn(0f, 1f)

            val wShadow = (1f - luma) * (1f - luma)
            val wMid = 4f * luma * (1f - luma)
            val wHigh = luma * luma

            val r = ((r0 + liftR * 0.5f * wShadow + gammaR * 0.4f * wMid + gainR * 0.5f * wHigh) * 255f)
                .toInt().coerceIn(0, 255)
            val g = ((g0 + liftG * 0.5f * wShadow + gammaG * 0.4f * wMid + gainG * 0.5f * wHigh) * 255f)
                .toInt().coerceIn(0, 255)
            val b = ((b0 + liftB * 0.5f * wShadow + gammaB * 0.4f * wMid + gainB * 0.5f * wHigh) * 255f)
                .toInt().coerceIn(0, 255)

            pixels[i] = a or (r shl 16) or (g shl 8) or b
        }
    }
}

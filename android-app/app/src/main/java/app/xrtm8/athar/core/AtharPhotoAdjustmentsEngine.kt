package app.xrtm8.athar.core

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/**
 * PicsArt-style Photo Color Adjustments Engine:
 * - Highlights (أبرز الأحداث): recovers or boosts bright tones smoothly without clipping midtones.
 * - Shadows (الظلال): lifts or deepens shadow detail with smooth luminance falloff.
 * - Temperature (درجة الحرارة): warm amber <-> cool cyan-blue white-balance shift.
 * Processes in 64-row strips to prevent 4K heap OOM and preserves source alpha.
 */
object AtharPhotoAdjustmentsEngine {

    private const val STRIP_ROWS = 64

    fun isEnabled(highlights: Float, shadows: Float, temperature: Float): Boolean =
        abs(highlights) > 0.005f || abs(shadows) > 0.005f || abs(temperature) > 0.005f

    @JvmOverloads
    fun processBitmap(
        source: Bitmap,
        highlights: Float,
        shadows: Float,
        temperature: Float,
        inPlace: Boolean = false
    ): Bitmap {
        if (!isEnabled(highlights, shadows, temperature)) return source
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return source

        val target = if (inPlace && source.isMutable) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val stripRows = min(STRIP_ROWS, h)
        val stripBuf = IntArray(w * stripRows)

        var y = 0
        while (y < h) {
            val rows = min(stripRows, h - y)
            target.getPixels(stripBuf, 0, w, 0, y, w, rows)
            applyToBuffer(stripBuf, highlights, shadows, temperature)
            target.setPixels(stripBuf, 0, w, 0, y, w, rows)
            y += rows
        }
        return target
    }

    /**
     * Pure buffer adjustment pass (JVM unit-testable, preserves alpha).
     */
    fun applyToBuffer(
        pixels: IntArray,
        highlights: Float,
        shadows: Float,
        temperature: Float,
        count: Int = pixels.size
    ) {
        if (!isEnabled(highlights, shadows, temperature)) return
        val limit = count.coerceIn(0, pixels.size)

        val hiAmount = highlights.coerceIn(-1f, 1f)
        val shAmount = shadows.coerceIn(-1f, 1f)
        val tempAmount = temperature.coerceIn(-1f, 1f)

        val hasHighlights = abs(hiAmount) > 0.005f
        val hasShadows = abs(shAmount) > 0.005f
        val hasTemp = abs(tempAmount) > 0.005f

        // Precompute 256-entry temperature LUTs once per buffer so the hot pixel loop never calls Math.pow().
        val tempRLut = if (hasTemp) IntArray(256) else null
        val tempGLut = if (hasTemp) IntArray(256) else null
        val tempBLut = if (hasTemp) IntArray(256) else null
        if (hasTemp && tempRLut != null && tempGLut != null && tempBLut != null) {
            if (tempAmount > 0f) {
                for (v in 0..255) {
                    val f = v / 255f
                    tempRLut[v] = ((f + tempAmount * 0.16f * (1f - f * 0.35f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                    tempGLut[v] = ((f + tempAmount * 0.05f * (1f - f * 0.35f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                    tempBLut[v] = ((f - tempAmount * 0.18f * f.pow(0.85f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                }
            } else {
                val cool = -tempAmount
                for (v in 0..255) {
                    val f = v / 255f
                    tempRLut[v] = ((f - cool * 0.16f * f.pow(0.85f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                    tempGLut[v] = ((f + cool * 0.03f * (1f - f * 0.35f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                    tempBLut[v] = ((f + cool * 0.18f * (1f - f * 0.35f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                }
            }
        }

        val inv255 = 1f / 255f
        for (i in 0 until limit) {
            val c = pixels[i]
            val alphaMask = c and 0xFF000000.toInt()
            if (alphaMask == 0) continue

            var ri = (c ushr 16) and 0xFF
            var gi = (c ushr 8) and 0xFF
            var bi = c and 0xFF

            if (hasHighlights || hasShadows) {
                val luma = ((77 * ri + 150 * gi + 29 * bi) shr 8) * inv255
                var delta = 0f
                if (hasHighlights && luma > 0.35f) {
                    val t = ((luma - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    delta += hiAmount * 0.38f * (t * t * (3f - 2f * t))
                }
                if (hasShadows && luma < 0.65f) {
                    val t = ((0.65f - luma) / 0.65f).coerceIn(0f, 1f)
                    delta += shAmount * 0.42f * (t * t * (3f - 2f * t))
                }
                if (delta != 0f) {
                    val deltaI = (delta * 255f).toInt()
                    ri = (ri + deltaI).coerceIn(0, 255)
                    gi = (gi + deltaI).coerceIn(0, 255)
                    bi = (bi + deltaI).coerceIn(0, 255)
                }
            }

            if (tempRLut != null && tempGLut != null && tempBLut != null) {
                ri = tempRLut[ri]
                gi = tempGLut[gi]
                bi = tempBLut[bi]
            }

            pixels[i] = alphaMask or (ri shl 16) or (gi shl 8) or bi
        }
    }
}

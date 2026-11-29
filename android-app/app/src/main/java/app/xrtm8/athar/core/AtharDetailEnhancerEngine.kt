package app.xrtm8.athar.core

import android.graphics.Bitmap
import app.xrtm8.athar.model.DetailEnhancerPreset
import app.xrtm8.athar.model.DetailEnhancerState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin DSP Detail & Clarity Enhancer Engine (Topaz-style local contrast,
 * edge-preserving surface clean, HDR pop, thresholded sharpen, and dramatic B&W).
 */
object AtharDetailEnhancerEngine {

    @JvmOverloads
    fun processBitmap(
        source: Bitmap,
        state: DetailEnhancerState,
        inPlace: Boolean = false
    ): Bitmap {
        if (!state.isEnabled) return source
        val w = source.width
        val h = source.height
        if (w <= 2 || h <= 2) return source

        val target = if (inPlace && source.isMutable) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }
        val pixels = IntArray(w * h)
        target.getPixels(pixels, 0, w, 0, 0, w, h)
        applyToBuffer(pixels, w, h, state)
        target.setPixels(pixels, 0, w, 0, 0, w, h)
        return target
    }

    /**
     * JVM-testable pixel buffer processor. Preserves alpha channel.
     */
    fun applyToBuffer(
        pixels: IntArray,
        width: Int,
        height: Int,
        state: DetailEnhancerState
    ) {
        if (!state.isEnabled || width <= 2 || height <= 2 || pixels.size < width * height) return
        val strength = state.intensity.coerceIn(0f, 1f)
        val radius = when (state.preset) {
            DetailEnhancerPreset.CLARITY -> 3
            DetailEnhancerPreset.SURFACE_CLEAN -> 2
            DetailEnhancerPreset.HDR_POP -> 3
            DetailEnhancerPreset.CRISP_SHARPEN -> 1
            DetailEnhancerPreset.DRAMATIC_BW -> 2
            DetailEnhancerPreset.NONE -> return
        }

        val blurred = separableBoxBlur(pixels, width, height, radius)

        for (i in 0 until width * height) {
            val c = pixels[i]
            val alphaMask = c and 0xFF000000.toInt()
            if (alphaMask == 0) continue

            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF

            val bc = blurred[i]
            val br = (bc shr 16) and 0xFF
            val bg = (bc shr 8) and 0xFF
            val bb = bc and 0xFF

            var outR = r.toFloat()
            var outG = g.toFloat()
            var outB = b.toFloat()

            when (state.preset) {
                DetailEnhancerPreset.CLARITY -> {
                    val gain = strength * 1.15f
                    outR = r + (r - br) * gain
                    outG = g + (g - bg) * gain
                    outB = b + (b - bb) * gain
                }
                DetailEnhancerPreset.SURFACE_CLEAN -> {
                    val lumaDiff = (abs(r - br) + abs(g - bg) + abs(b - bb)) / (3f * 255f)
                    val edgeThreshold = 0.08f + (1f - strength) * 0.04f
                    val blend = if (lumaDiff < edgeThreshold) {
                        val t = 1f - (lumaDiff / edgeThreshold)
                        strength * t * 0.9f
                    } else 0f
                    outR = r + (br - r) * blend
                    outG = g + (bg - g) * blend
                    outB = b + (bb - b) * blend
                }
                DetailEnhancerPreset.HDR_POP -> {
                    val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                    val shadowLift = if (luma < 0.45f) (1f - luma / 0.45f) * 28f * strength else 0f
                    val hiRecover = if (luma > 0.65f) ((luma - 0.65f) / 0.35f) * 22f * strength else 0f
                    val microGain = strength * 0.65f
                    outR = r + (r - br) * microGain + shadowLift - hiRecover
                    outG = g + (g - bg) * microGain + shadowLift - hiRecover
                    outB = b + (b - bb) * microGain + shadowLift - hiRecover
                    // Subtle vibrance boost
                    val avg = (outR + outG + outB) / 3f
                    val vib = strength * 0.22f
                    outR += (outR - avg) * vib
                    outG += (outG - avg) * vib
                    outB += (outB - avg) * vib
                }
                DetailEnhancerPreset.CRISP_SHARPEN -> {
                    val dr = r - br
                    val dg = g - bg
                    val db = b - bb
                    val edgeMag = (abs(dr) + abs(dg) + abs(db)) / (3f * 255f)
                    if (edgeMag > 0.02f) {
                        val gain = strength * 1.45f
                        outR = r + dr * gain
                        outG = g + dg * gain
                        outB = b + db * gain
                    }
                }
                DetailEnhancerPreset.DRAMATIC_BW -> {
                    val mono = 0.28f * r + 0.58f * g + 0.14f * b
                    val bMono = 0.28f * br + 0.58f * bg + 0.14f * bb
                    val contrast = 1f + strength * 0.42f
                    val contrasted = (mono - 127.5f) * contrast + 127.5f + (mono - bMono) * (strength * 0.85f)
                    outR = contrasted
                    outG = contrasted
                    outB = contrasted
                }
                DetailEnhancerPreset.NONE -> Unit
            }

            val ri = outR.toInt().coerceIn(0, 255)
            val gi = outG.toInt().coerceIn(0, 255)
            val bi = outB.toInt().coerceIn(0, 255)
            pixels[i] = alphaMask or (ri shl 16) or (gi shl 8) or bi
        }
    }

    private fun separableBoxBlur(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val temp = IntArray(w * h)
        val dst = IntArray(w * h)
        val div = radius * 2 + 1

        // Horizontal pass
        for (y in 0 until h) {
            val rowOff = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -radius..radius) {
                val x = k.coerceIn(0, w - 1)
                val c = src[rowOff + x]
                rSum += (c shr 16) and 0xFF
                gSum += (c shr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (x in 0 until w) {
                temp[rowOff + x] = ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val xRemove = max(0, x - radius)
                val xAdd = min(w - 1, x + radius + 1)
                val cRem = src[rowOff + xRemove]
                val cAdd = src[rowOff + xAdd]
                rSum += ((cAdd shr 16) and 0xFF) - ((cRem shr 16) and 0xFF)
                gSum += ((cAdd shr 8) and 0xFF) - ((cRem shr 8) and 0xFF)
                bSum += (cAdd and 0xFF) - (cRem and 0xFF)
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -radius..radius) {
                val y = k.coerceIn(0, h - 1)
                val c = temp[y * w + x]
                rSum += (c shr 16) and 0xFF
                gSum += (c shr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val yRemove = max(0, y - radius)
                val yAdd = min(h - 1, y + radius + 1)
                val cRem = temp[yRemove * w + x]
                val cAdd = temp[yAdd * w + x]
                rSum += ((cAdd shr 16) and 0xFF) - ((cRem shr 16) and 0xFF)
                gSum += ((cAdd shr 8) and 0xFF) - ((cRem shr 8) and 0xFF)
                bSum += (cAdd and 0xFF) - (cRem and 0xFF)
            }
        }
        return dst
    }
}

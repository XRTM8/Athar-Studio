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

    private const val STRIP_ROWS = 64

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

        val radius = presetRadius(state.preset)
        if (radius <= 0) return source

        val target = if (inPlace && source.isMutable) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val maxSrcRows = min(h, STRIP_ROWS + radius * 2)
        val stripPixels = IntArray(w * maxSrcRows)
        val tempBuf = IntArray(w * maxSrcRows)
        val blurBuf = IntArray(w * maxSrcRows)

        val isSelfInPlace = (target === source)
        val prevOverlapBuf = if (isSelfInPlace) IntArray(w * radius) else null
        var prevOverlapRows = 0

        var yStart = 0
        while (yStart < h) {
            val rows = min(STRIP_ROWS, h - yStart)
            val srcTop = max(0, yStart - radius)
            val srcBottom = min(h, yStart + rows + radius)
            val srcRows = srcBottom - srcTop

            source.getPixels(stripPixels, 0, w, 0, srcTop, w, srcRows)
            if (isSelfInPlace && prevOverlapBuf != null && prevOverlapRows > 0) {
                System.arraycopy(prevOverlapBuf, 0, stripPixels, 0, prevOverlapRows * w)
            }
            if (isSelfInPlace && prevOverlapBuf != null && yStart + rows < h) {
                val saveRows = min(radius, rows)
                val outOffsetRows = yStart - srcTop
                val saveStartRow = outOffsetRows + rows - saveRows
                System.arraycopy(stripPixels, saveStartRow * w, prevOverlapBuf, 0, saveRows * w)
                prevOverlapRows = saveRows
            } else {
                prevOverlapRows = 0
            }

            applyToBufferInternal(stripPixels, tempBuf, blurBuf, w, srcRows, state, radius)

            val outOffsetRows = yStart - srcTop
            target.setPixels(stripPixels, outOffsetRows * w, w, 0, yStart, w, rows)
            yStart += rows
        }
        return target
    }

    private fun presetRadius(preset: DetailEnhancerPreset): Int = when (preset) {
        DetailEnhancerPreset.CLARITY -> 3
        DetailEnhancerPreset.SURFACE_CLEAN -> 2
        DetailEnhancerPreset.HDR_POP -> 3
        DetailEnhancerPreset.CRISP_SHARPEN -> 1
        DetailEnhancerPreset.DRAMATIC_BW -> 2
        DetailEnhancerPreset.NONE -> 0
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
        val radius = presetRadius(state.preset)
        if (radius <= 0) return
        val tempBuf = IntArray(width * height)
        val blurBuf = IntArray(width * height)
        applyToBufferInternal(pixels, tempBuf, blurBuf, width, height, state, radius)
    }

    private fun applyToBufferInternal(
        pixels: IntArray,
        tempBuf: IntArray,
        blurBuf: IntArray,
        width: Int,
        height: Int,
        state: DetailEnhancerState,
        radius: Int
    ) {
        val strength = state.intensity.coerceIn(0f, 1f)
        separableBoxBlur(pixels, tempBuf, blurBuf, width, height, radius)

        for (i in 0 until width * height) {
            val c = pixels[i]
            val alphaMask = c and 0xFF000000.toInt()
            if (alphaMask == 0) continue

            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF

            val bc = blurBuf[i]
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

    private fun separableBoxBlur(
        src: IntArray,
        temp: IntArray,
        dst: IntArray,
        w: Int,
        h: Int,
        radius: Int
    ) {
        val div = radius * 2 + 1

        // Horizontal pass (alpha-weighted so transparent edges don't bleed RGB=0 black halos)
        for (y in 0 until h) {
            val rowOff = y * w
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -radius..radius) {
                val x = k.coerceIn(0, w - 1)
                val c = src[rowOff + x]
                val a = (c ushr 24) and 0xFF
                aSum += a
                rSum += ((c shr 16) and 0xFF) * a
                gSum += ((c shr 8) and 0xFF) * a
                bSum += (c and 0xFF) * a
            }
            for (x in 0 until w) {
                val avgA = aSum / div
                if (aSum > 0) {
                    temp[rowOff + x] = (avgA shl 24) or ((rSum / aSum) shl 16) or ((gSum / aSum) shl 8) or (bSum / aSum)
                } else {
                    temp[rowOff + x] = 0
                }
                val xRemove = max(0, x - radius)
                val xAdd = min(w - 1, x + radius + 1)
                val cRem = src[rowOff + xRemove]
                val cAdd = src[rowOff + xAdd]
                val aRem = (cRem ushr 24) and 0xFF
                val aAdd = (cAdd ushr 24) and 0xFF
                aSum += aAdd - aRem
                rSum += ((cAdd shr 16) and 0xFF) * aAdd - ((cRem shr 16) and 0xFF) * aRem
                gSum += ((cAdd shr 8) and 0xFF) * aAdd - ((cRem shr 8) and 0xFF) * aRem
                bSum += (cAdd and 0xFF) * aAdd - (cRem and 0xFF) * aRem
            }
        }

        // Vertical pass (alpha-weighted)
        for (x in 0 until w) {
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -radius..radius) {
                val y = k.coerceIn(0, h - 1)
                val c = temp[y * w + x]
                val a = (c ushr 24) and 0xFF
                aSum += a
                rSum += ((c shr 16) and 0xFF) * a
                gSum += ((c shr 8) and 0xFF) * a
                bSum += (c and 0xFF) * a
            }
            for (y in 0 until h) {
                if (aSum > 0) {
                    dst[y * w + x] = ((aSum / div) shl 24) or ((rSum / aSum) shl 16) or ((gSum / aSum) shl 8) or (bSum / aSum)
                } else {
                    dst[y * w + x] = 0
                }
                val yRemove = max(0, y - radius)
                val yAdd = min(h - 1, y + radius + 1)
                val cRem = temp[yRemove * w + x]
                val cAdd = temp[yAdd * w + x]
                val aRem = (cRem ushr 24) and 0xFF
                val aAdd = (cAdd ushr 24) and 0xFF
                aSum += aAdd - aRem
                rSum += ((cAdd shr 16) and 0xFF) * aAdd - ((cRem shr 16) and 0xFF) * aRem
                gSum += ((cAdd shr 8) and 0xFF) * aAdd - ((cRem shr 8) and 0xFF) * aRem
                bSum += (cAdd and 0xFF) * aAdd - (cRem and 0xFF) * aRem
            }
        }
    }
}

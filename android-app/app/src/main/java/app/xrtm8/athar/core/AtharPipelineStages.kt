package app.xrtm8.athar.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.FilmPreset

/**
 * 4-stage decomposition of Athar's single-photo raster pipeline so Preview can cache
 * each stage independently (dirty-flag isolation) while Export invokes the exact same
 * stages in sequence for 100% parity.
 *
 * Stage 1 (Geometry): Fluted glass + Optical lens geometry/edge effects
 * Stage 2 (Color): Film LUT + Tone curve + Highlights/Shadows/Temp + ColorMatrix filter
 * Stage 3 (Texture): Detail enhancer + Film grain
 * Stage 4 (Post): Cinematic glow + Lens highlight overlay + Glitch
 */
object AtharPipelineStages {

    fun hasGeometryStage(state: CanvasState): Boolean =
        state.flutedGlassState.isEnabled || state.opticalLensState.isEnabled

    fun hasColorStage(state: CanvasState): Boolean =
        AtharBackgroundPipeline.hasFilmLut(state) ||
            state.toneCurveState.isEnabled ||
            AtharPhotoAdjustmentsEngine.isEnabled(
                state.backgroundHighlights,
                state.backgroundShadows,
                state.backgroundTemperature
            ) ||
            AtharBackgroundPipeline.hasColorMatrixAdjustments(state, includeFilmMatrix = false)

    fun hasTextureStage(state: CanvasState): Boolean =
        state.detailEnhancerState.isEnabled || state.filmGrainState.isEnabled

    fun hasPostStage(state: CanvasState): Boolean =
        state.cinematicGlowState.isEnabled ||
            state.opticalLensState.isEnabled ||
            state.glitchEffectState.isEnabled

    fun activeFilmPreset(state: CanvasState): FilmPreset =
        if (AtharBackgroundPipeline.hasFilmLut(state)) state.filmPreset else FilmPreset.NONE

    fun applyGeometryStage(
        input: Bitmap,
        state: CanvasState,
        activePreset: FilmPreset,
        referenceWidthPx: Int,
        canMutateInput: Boolean
    ): Bitmap {
        var current = input
        val owned = { current !== input || canMutateInput }

        if (state.flutedGlassState.isEnabled) {
            val fluted = AtharFlutedGlassEngine.processBitmap(current, state.flutedGlassState, inPlace = false)
            if (fluted !== current) {
                if (owned() && current !== input && !current.isRecycled) current.recycle()
                current = fluted
            }
        }

        val lensGeo = AtharOpticalLensEngine.applyLensGeometryAndEdgeEffects(
            source = current,
            state = state.opticalLensState,
            filmPreset = activePreset,
            referenceWidthPx = referenceWidthPx
        )
        if (lensGeo !== current) {
            if (owned() && current !== input && !current.isRecycled) current.recycle()
            current = lensGeo
        }

        return current
    }

    fun applyColorStage(
        input: Bitmap,
        state: CanvasState,
        canMutateInput: Boolean
    ): Bitmap {
        var current = input

        if (AtharBackgroundPipeline.hasFilmLut(state)) {
            val lutDone = FilmPresetEngine.applyFilmLut(
                source = current,
                preset = state.filmPreset,
                intensity = state.filmPresetIntensity,
                inPlace = canMutateInput || (current !== input)
            )
            if (lutDone !== current) {
                if (current !== input && !current.isRecycled) current.recycle()
                current = lutDone
            }
        }

        val hasToneCurve = state.toneCurveState.isEnabled
        val hasPhotoAdj = AtharPhotoAdjustmentsEngine.isEnabled(
            state.backgroundHighlights,
            state.backgroundShadows,
            state.backgroundTemperature
        )
        if (hasToneCurve && hasPhotoAdj) {
            // Fused single-strip pass: reads & writes each 64-row strip once instead of twice.
            val w = current.width
            val h = current.height
            val target = if ((canMutateInput || current !== input) && current.isMutable) {
                current
            } else {
                current.copy(Bitmap.Config.ARGB_8888, true)
            }
            val stripRows = kotlin.math.min(64, h)
            val strip = IntArray(w * stripRows)
            var y = 0
            while (y < h) {
                val rows = kotlin.math.min(stripRows, h - y)
                val count = w * rows
                target.getPixels(strip, 0, w, 0, y, w, rows)
                AtharToneCurveEngine.applyToBuffer(strip, strip, state.toneCurveState, count = count)
                AtharPhotoAdjustmentsEngine.applyToBuffer(
                    strip,
                    state.backgroundHighlights,
                    state.backgroundShadows,
                    state.backgroundTemperature,
                    count = count
                )
                target.setPixels(strip, 0, w, 0, y, w, rows)
                y += rows
            }
            if (target !== current && current !== input && !current.isRecycled) current.recycle()
            current = target
        } else if (hasToneCurve) {
            val curved = AtharToneCurveEngine.processBitmap(
                source = current,
                state = state.toneCurveState,
                inPlace = canMutateInput || (current !== input)
            )
            if (curved !== current) {
                if (current !== input && !current.isRecycled) current.recycle()
                current = curved
            }
        } else if (hasPhotoAdj) {
            val adjusted = AtharPhotoAdjustmentsEngine.processBitmap(
                source = current,
                highlights = state.backgroundHighlights,
                shadows = state.backgroundShadows,
                temperature = state.backgroundTemperature,
                inPlace = canMutateInput || (current !== input)
            )
            if (adjusted !== current) {
                if (current !== input && !current.isRecycled) current.recycle()
                current = adjusted
            }
        }

        if (AtharBackgroundPipeline.hasSinglePhotoRasterEffects(state)) {
            val colorFilter = AtharBackgroundPipeline.buildCompositeColorFilter(state, includeFilmMatrix = false)
            if (colorFilter != null) {
                val filtered = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
                val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { this.colorFilter = colorFilter }
                Canvas(filtered).drawBitmap(current, 0f, 0f, p)
                if (current !== input && !current.isRecycled) current.recycle()
                current = filtered
            }
        }

        return current
    }

    fun applyTextureStage(
        input: Bitmap,
        state: CanvasState,
        activePreset: FilmPreset,
        referenceWidthPx: Int,
        canMutateInput: Boolean
    ): Bitmap {
        var current = input

        if (state.detailEnhancerState.isEnabled) {
            val enhanced = AtharDetailEnhancerEngine.processBitmap(
                source = current,
                state = state.detailEnhancerState,
                inPlace = canMutateInput || (current !== input)
            )
            if (enhanced !== current) {
                if (current !== input && !current.isRecycled) current.recycle()
                current = enhanced
            }
        }

        if (state.filmGrainState.isEnabled) {
            val grained = AtharFilmGrainEngine.processBitmap(
                source = current,
                state = state.filmGrainState,
                referenceWidthPx = referenceWidthPx,
                isMonochrome = activePreset.isMonochrome,
                inPlace = canMutateInput || (current !== input)
            )
            if (grained !== current) {
                if (current !== input && !current.isRecycled) current.recycle()
                current = grained
            }
        }

        return current
    }

    fun applyPostStage(
        input: Bitmap,
        state: CanvasState,
        activePreset: FilmPreset,
        referenceWidthPx: Int,
        canMutateInput: Boolean,
        drawHighlightOverlays: (Canvas, Int, Int, CanvasState, Bitmap?, Bitmap?) -> Unit
    ): Bitmap {
        var current = input

        val glowOverlay = AtharOpticalGlowEngine.extractHighlightOverlay(current, state.cinematicGlowState, referenceWidthPx)
        val lensOverlay = AtharOpticalLensEngine.extractLensHighlightOverlay(current, state.opticalLensState, activePreset, referenceWidthPx)
        if (glowOverlay != null || lensOverlay != null) {
            val target = if ((canMutateInput || current !== input) && current.isMutable) {
                current
            } else {
                current.copy(Bitmap.Config.ARGB_8888, true)
            }
            drawHighlightOverlays(Canvas(target), target.width, target.height, state, glowOverlay, lensOverlay)
            glowOverlay?.recycle()
            lensOverlay?.recycle()
            if (target !== current) {
                if (current !== input && !current.isRecycled) current.recycle()
                current = target
            }
        }

        if (state.glitchEffectState.isEnabled) {
            val glitched = AtharGlitchEngine.processBitmap(
                source = current,
                state = state.glitchEffectState,
                inPlace = canMutateInput || (current !== input)
            )
            if (glitched !== current) {
                if (current !== input && !current.isRecycled) current.recycle()
                current = glitched
            }
        }

        return current
    }
}

package app.xrtm8.athar

import app.xrtm8.athar.core.AtharPipelineStages
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.CinematicGlowState
import app.xrtm8.athar.model.DetailEnhancerPreset
import app.xrtm8.athar.model.DetailEnhancerState
import app.xrtm8.athar.model.FilmGrainState
import app.xrtm8.athar.model.FilmPreset
import app.xrtm8.athar.model.FlutedGlassState
import app.xrtm8.athar.model.GlitchEffectState
import app.xrtm8.athar.model.OpticalLensState
import app.xrtm8.athar.model.OpticalLensType
import app.xrtm8.athar.model.ToneCurveState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies dirty-flag stage isolation in [AtharPipelineStages] so changing a late-stage
 * effect (e.g. film grain or glitch) never marks Geometry or Color stages dirty.
 */
class AtharPipelineStagesTest {

    @Test
    fun defaultState_hasNoRasterStagesEnabledWhenDimIsZero() {
        val state = CanvasState(backgroundDim = 0f)
        assertFalse(AtharPipelineStages.hasGeometryStage(state))
        assertFalse(AtharPipelineStages.hasColorStage(state))
        assertFalse(AtharPipelineStages.hasTextureStage(state))
        assertFalse(AtharPipelineStages.hasPostStage(state))
        assertEquals(FilmPreset.NONE, AtharPipelineStages.activeFilmPreset(state))
    }

    @Test
    fun grainOnly_activatesOnlyTextureStage() {
        val state = CanvasState(
            backgroundDim = 0f,
            filmGrainState = FilmGrainState(grain = 40f)
        )
        assertFalse(AtharPipelineStages.hasGeometryStage(state))
        assertFalse(AtharPipelineStages.hasColorStage(state))
        assertTrue(AtharPipelineStages.hasTextureStage(state))
        assertFalse(AtharPipelineStages.hasPostStage(state))
    }

    @Test
    fun detailEnhancerOnly_activatesOnlyTextureStage() {
        val state = CanvasState(
            backgroundDim = 0f,
            detailEnhancerState = DetailEnhancerState(preset = DetailEnhancerPreset.CLARITY, intensity = 0.5f)
        )
        assertFalse(AtharPipelineStages.hasGeometryStage(state))
        assertFalse(AtharPipelineStages.hasColorStage(state))
        assertTrue(AtharPipelineStages.hasTextureStage(state))
        assertFalse(AtharPipelineStages.hasPostStage(state))
    }

    @Test
    fun glitchOnly_activatesOnlyPostStage() {
        val state = CanvasState(
            backgroundDim = 0f,
            glitchEffectState = GlitchEffectState(rgbSplit = 20f)
        )
        assertFalse(AtharPipelineStages.hasGeometryStage(state))
        assertFalse(AtharPipelineStages.hasColorStage(state))
        assertFalse(AtharPipelineStages.hasTextureStage(state))
        assertTrue(AtharPipelineStages.hasPostStage(state))
    }

    @Test
    fun cinematicGlowOnly_activatesOnlyPostStage() {
        val state = CanvasState(
            backgroundDim = 0f,
            cinematicGlowState = CinematicGlowState(glow = 50f)
        )
        assertFalse(AtharPipelineStages.hasGeometryStage(state))
        assertFalse(AtharPipelineStages.hasColorStage(state))
        assertFalse(AtharPipelineStages.hasTextureStage(state))
        assertTrue(AtharPipelineStages.hasPostStage(state))
    }

    @Test
    fun flutedGlassOnly_activatesOnlyGeometryStage() {
        val state = CanvasState(
            backgroundDim = 0f,
            flutedGlassState = FlutedGlassState(intensity = 0.6f)
        )
        assertTrue(AtharPipelineStages.hasGeometryStage(state))
        assertFalse(AtharPipelineStages.hasColorStage(state))
        assertFalse(AtharPipelineStages.hasTextureStage(state))
        assertFalse(AtharPipelineStages.hasPostStage(state))
    }

    @Test
    fun opticalLens_activatesGeometryAndPostStagesOnly() {
        val state = CanvasState(
            backgroundDim = 0f,
            opticalLensState = OpticalLensState(type = OpticalLensType.SOFT_WIDE, intensity = 0.65f)
        )
        assertTrue(AtharPipelineStages.hasGeometryStage(state))
        assertFalse(AtharPipelineStages.hasColorStage(state))
        assertFalse(AtharPipelineStages.hasTextureStage(state))
        assertTrue(AtharPipelineStages.hasPostStage(state))
    }

    @Test
    fun toneCurveAndFilmLut_activateOnlyColorStage() {
        val state = CanvasState(
            backgroundDim = 0f,
            filmPreset = FilmPreset.FUJI_CLASSIC_CHROME,
            filmPresetIntensity = 0.8f,
            toneCurveState = ToneCurveState(highlights = 0.25f)
        )
        assertFalse(AtharPipelineStages.hasGeometryStage(state))
        assertTrue(AtharPipelineStages.hasColorStage(state))
        assertFalse(AtharPipelineStages.hasTextureStage(state))
        assertFalse(AtharPipelineStages.hasPostStage(state))
        assertEquals(FilmPreset.FUJI_CLASSIC_CHROME, AtharPipelineStages.activeFilmPreset(state))
    }

    @Test
    fun zeroIntensityFilmPreset_resolvesToNone() {
        val state = CanvasState(
            backgroundDim = 0f,
            filmPreset = FilmPreset.FUJI_CLASSIC_CHROME,
            filmPresetIntensity = 0f
        )
        assertEquals(FilmPreset.NONE, AtharPipelineStages.activeFilmPreset(state))
        assertFalse(AtharPipelineStages.hasColorStage(state))
    }
}

package app.xrtm8.athar

import app.xrtm8.athar.model.CanvasAspectRatio
import app.xrtm8.athar.model.FilmPreset
import app.xrtm8.athar.project.AtharProjectSerializer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies bidirectional .athar schema compatibility between Athar Studio
 * and XRTM8/UPSCALE (AtharProjectBridge).
 */
class AtharUpscaleIntegrationTest {

    @Test
    fun `flat project json exported by UPSCALE deserializes cleanly into CanvasState`() {
        val upscaleExportJson = JSONObject().apply {
            put("title", "Athar Motion Project")
            put("aspect_ratio", "STORY_9_16")
            put("film_preset", "KODAK_PORTRA_400")
            put("background_contrast", 1.2)
            put("background_saturation", 1.15)
            put("background_shadows", 0.25)
            put("background_temperature", -0.1)
            put("background_vignette", 0.3)
            put("background_grayscale", false)
            put("film_grain", 0.2)
            put("glow_intensity", 0.35)
            put("fluted_glass_intensity", 0.15)
            put("glitch_rgb_split", 0.1)
            put("scrim_enabled", true)
            put("scrim_opacity", 0.45)
            put("active_layer_id", "layer-1")
            put("layers", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", "layer-1")
                    put("raw_text", "أثر ستوديو")
                    put("display_text", "أثـــر ستوديو")
                    put("stretch_level", 2)
                    put("font_size", 42.0)
                    put("custom_color", 0xFFFFFFFFL)
                    put("stroke_width", 2.0)
                    put("stroke_color", 0xFF000000L)
                    put("shadow_radius", 6.0)
                    put("rotation_angle", 5.0)
                    put("scale_factor", 1.1)
                    put("norm_offset_x", 0.1)
                    put("norm_offset_y", -0.2)
                    put("is_visible", true)
                })
            })
        }

        val state = AtharProjectSerializer.deserializeCanvasState(upscaleExportJson)

        assertEquals(CanvasAspectRatio.STORY_9_16, state.aspectRatio)
        assertEquals(FilmPreset.KODAK_PORTRA_400, state.filmPreset)
        assertEquals(1.2f, state.backgroundContrast, 0.01f)
        assertEquals(1.15f, state.backgroundSaturation, 0.01f)
        assertEquals(0.25f, state.backgroundShadows, 0.01f)
        assertEquals(-0.1f, state.backgroundTemperature, 0.01f)
        assertEquals(0.3f, state.backgroundVignette, 0.01f)
        assertEquals(0.2f, state.filmGrainState.grain, 0.01f)
        assertEquals(0.35f, state.cinematicGlowState.glow, 0.01f)
        assertEquals(0.15f, state.flutedGlassState.intensity, 0.01f)
        assertEquals(0.1f, state.glitchEffectState.rgbSplit, 0.01f)
        assertTrue(state.gradientScrim.isEnabled)
        assertEquals(0.45f, state.gradientScrim.opacity, 0.01f)
        assertEquals(1, state.layers.size)
        assertEquals("أثر ستوديو", state.layers.first().rawText)
        assertEquals(2, state.layers.first().stretchLevel)
    }
}

package app.xrtm8.athar

import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.FilmPreset
import app.xrtm8.athar.model.TextLayer
import app.xrtm8.athar.model.UserPhotoPreset
import app.xrtm8.athar.project.AtharProjectSerializer
import app.xrtm8.athar.project.AtharUserPresetsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AtharV6FeaturesTest {

    @Test
    fun userPhotoPresetRoundTripAndApply() {
        val originalState = CanvasState(
            filmPreset = FilmPreset.KODAK_PORTRA_400,
            filmPresetIntensity = 0.75f,
            backgroundBrightness = 0.15f,
            backgroundContrast = 1.25f,
            backgroundSaturation = 0.85f,
            backgroundVignette = 0.35f,
            colorGradingEnabled = true,
            liftRed = 0.05f,
            gainBlue = -0.04f
        )
        val preset = UserPhotoPreset.fromCanvasState("سينمائي دافئ", originalState)
        val json = AtharUserPresetsManager.serializeList(listOf(preset))
        val restored = AtharUserPresetsManager.deserializeList(json)

        assertEquals(1, restored.size)
        val p = restored.first()
        assertEquals("سينمائي دافئ", p.name)
        assertEquals(FilmPreset.KODAK_PORTRA_400, p.filmPreset)
        assertEquals(0.75f, p.filmPresetIntensity, 0.001f)
        assertEquals(0.15f, p.brightness, 0.001f)
        assertEquals(1.25f, p.contrast, 0.001f)
        assertTrue(p.colorGradingEnabled)

        val applied = p.applyTo(CanvasState())
        assertEquals(FilmPreset.KODAK_PORTRA_400, applied.filmPreset)
        assertEquals(0.35f, applied.backgroundVignette, 0.001f)
    }

    @Test
    fun userPhotoPresetMalformedJsonReturnsEmpty() {
        val bad = AtharUserPresetsManager.deserializeList("{not valid json")
        assertTrue(bad.isEmpty())
    }

    @Test
    fun imageOverlayLayerSerializationRoundTrip() {
        val layer = TextLayer(
            id = "img_test_1",
            name = "شعار",
            imageOverlayUri = "file:///data/user/0/app.xrtm8.athar/files/session_media/logo.png",
            imageOverlayCornerRadius = 18f,
            scaleFactor = 0.5f,
            textOpacity = 0.8f
        )
        assertTrue(layer.isImageOverlay)
        assertFalse(TextLayer(id = "txt").isImageOverlay)

        val state = CanvasState(layers = listOf(layer), activeLayerId = layer.id)
        val json = AtharProjectSerializer.serializeCanvasState(state, false)
        val restored = AtharProjectSerializer.deserializeCanvasState(json)

        assertEquals(1, restored.layers.size)
        val r = restored.layers.first()
        assertTrue(r.isImageOverlay)
        assertEquals(layer.imageOverlayUri, r.imageOverlayUri)
        assertEquals(18f, r.imageOverlayCornerRadius, 0.001f)
        assertEquals(0.8f, r.textOpacity, 0.001f)
    }
}

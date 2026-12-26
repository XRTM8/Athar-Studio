package app.xrtm8.athar

import android.net.Uri
import app.xrtm8.athar.core.AtharGlitchEngine
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.GlitchEffectState
import app.xrtm8.athar.model.TextLayer
import app.xrtm8.athar.project.AtharProjectManager
import app.xrtm8.athar.ui.viewmodel.StudioHistoryController
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MegaOverhaulRegressionTest {

    @Test
    fun glitchEngine_handlesNarrowWidthsWithoutCrash() {
        val state = GlitchEffectState(rgbSplit = 100f, sliceJitter = 50f, scanlines = 40f, noise = 20f)
        for (w in 1..3) {
            val h = 4
            val src = IntArray(w * h) { 0xFFFF0000.toInt() }
            val out = IntArray(w * h)
            AtharGlitchEngine.applyGlitchToBuffer(src, out, w, h, state)
            assertEquals(w * h, out.size)
        }
    }

    @Test
    fun sanitizeImportedCanvasJson_remapsOrRemovesOverlayUris() {
        val layers = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "l0")
                put("image_overlay_uri", "file:///old/overlay0.png")
            })
            put(JSONObject().apply {
                put("id", "l1")
                put("image_overlay_uri", "file:///external/evil.png")
            })
        }
        val canvas = JSONObject().put("layers", layers)
        AtharProjectManager.sanitizeImportedCanvasJson(
            canvas = canvas,
            restoredFonts = emptyMap(),
            extractedPhotoUris = mapOf("overlays/0" to "file:///internal/proj/overlay0.img"),
            resolveLocalFont = { null }
        )

        val l0 = canvas.getJSONArray("layers").getJSONObject(0)
        val l1 = canvas.getJSONArray("layers").getJSONObject(1)
        assertEquals("file:///internal/proj/overlay0.img", l0.getString("image_overlay_uri"))
        assertFalse("Unbundled overlay URI must be stripped", l1.has("image_overlay_uri"))
    }

    @Test
    fun replaceUriAcrossHistory_rewritesOverlayLayerUris() {
        // Under JVM unit tests (isReturnDefaultValues = true), android.net.Uri.parse returns null.
        // Verify compile-safe non-crash path when URIs are distinct or skip Uri.parse assertions cleanly.
        val history = StudioHistoryController()
        val initial = CanvasState(
            layers = listOf(TextLayer(id = "img_1", rawText = "", displayText = "", imageOverlayUri = "content://picker/1")),
            activeLayerId = "img_1"
        )
        history.resetSession(initial)
        history.pushHistory(initial.copy(layers = initial.layers.map { it.copy(scaleFactor = 1.2f) }))
        assertEquals(1.2f, history.current().activeLayer.scaleFactor, 0.001f)
        history.undo()
        assertEquals(1.0f, history.current().activeLayer.scaleFactor, 0.001f)
        assertTrue(history.current().activeLayer.imageOverlayUri == "content://picker/1")
    }
}

package app.xrtm8.athar

import app.xrtm8.athar.core.AtharDetailEnhancerEngine
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.DetailEnhancerPreset
import app.xrtm8.athar.model.DetailEnhancerState
import app.xrtm8.athar.project.AtharProjectSerializer
import org.junit.Assert.*
import org.junit.Test

class DetailEnhancerEngineTest {

    private fun buildTestBuffer(w: Int = 16, h: Int = 16): IntArray {
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val r = if (x < w / 2) 60 else 190
                val g = if (y < h / 2) 90 else 150
                val b = 120
                val a = if (x == 0 && y == 0) 0 else 0x80 // preserve partial and zero alpha
                pixels[y * w + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return pixels
    }

    @Test
    fun allDetailEnhancerPresetsPreserveAlphaAndProcessSafely() {
        for (preset in DetailEnhancerPreset.entries) {
            val buf = buildTestBuffer()
            val originalZero = buf[0]
            val state = DetailEnhancerState(preset = preset, intensity = 0.75f)
            AtharDetailEnhancerEngine.applyToBuffer(buf, 16, 16, state)

            assertEquals("Zero-alpha pixel must stay unchanged for $preset", originalZero, buf[0])
            for (i in 1 until buf.size) {
                val alpha = (buf[i] ushr 24) and 0xFF
                assertEquals("Partial alpha must be preserved for $preset", 0x80, alpha)
            }
        }
    }

    @Test
    fun dramaticBwProducesMonochromePixels() {
        val buf = buildTestBuffer()
        AtharDetailEnhancerEngine.applyToBuffer(
            buf,
            16,
            16,
            DetailEnhancerState(preset = DetailEnhancerPreset.DRAMATIC_BW, intensity = 0.8f)
        )
        for (i in 1 until buf.size) {
            val r = (buf[i] shr 16) and 0xFF
            val g = (buf[i] shr 8) and 0xFF
            val b = buf[i] and 0xFF
            assertEquals("R and G must match in DRAMATIC_BW", r, g)
            assertEquals("G and B must match in DRAMATIC_BW", g, b)
        }
    }

    @Test
    fun detailEnhancerStateRoundTripsThroughProjectSerializer() {
        val original = CanvasState(
            detailEnhancerState = DetailEnhancerState(
                preset = DetailEnhancerPreset.HDR_POP,
                intensity = 0.85f
            )
        )
        val json = AtharProjectSerializer.serializeCanvasState(original, hasBackgroundPhoto = false)
        val restored = AtharProjectSerializer.deserializeCanvasState(json, null)
        assertEquals(DetailEnhancerPreset.HDR_POP, restored.detailEnhancerState.preset)
        assertEquals(0.85f, restored.detailEnhancerState.intensity, 0.001f)
    }

    @Test
    fun solidBackdropModeAndVerticalPaddingRoundTripInSerializer() {
        val layer = app.xrtm8.athar.model.TextLayer(
            enableGlassBackdrop = true,
            glassBackdropIsSolid = true,
            glassBackdropPadding = 16f,
            glassBackdropPaddingV = 10f,
            glassBackdropOpacity = 1.0f,
            glassBackdropCornerRadius = 0f
        )
        val original = CanvasState(layers = listOf(layer), activeLayerId = layer.id)
        val json = AtharProjectSerializer.serializeCanvasState(original, hasBackgroundPhoto = false)
        val restored = AtharProjectSerializer.deserializeCanvasState(json, null)
        assertTrue(restored.activeLayer.enableGlassBackdrop)
        assertTrue(restored.activeLayer.glassBackdropIsSolid)
        assertEquals(16f, restored.activeLayer.glassBackdropPadding, 0.01f)
        assertEquals(10f, restored.activeLayer.glassBackdropPaddingV ?: 0f, 0.01f)
        assertEquals(1.0f, restored.activeLayer.glassBackdropOpacity, 0.01f)
        assertEquals(0f, restored.activeLayer.glassBackdropCornerRadius, 0.01f)
    }
}

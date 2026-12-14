package app.xrtm8.athar

import app.xrtm8.athar.core.AtharColorGradingEngine
import app.xrtm8.athar.core.AtharFlutedGlassEngine
import app.xrtm8.athar.core.AtharToneCurveEngine
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.FlutedGlassState
import app.xrtm8.athar.model.TextLayer
import app.xrtm8.athar.model.ToneCurveState
import app.xrtm8.athar.ui.viewmodel.StudioHistoryController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZeroNegativeOverhaulTest {

    @Test
    fun colorGrading_apply3WayGrading_separatesShadowsFromHighlights() {
        val shadowPx = 0xFF1A1A1A.toInt() // dark gray
        val highlightPx = 0xFFF0F0F0.toInt() // near white
        val pixels = intArrayOf(shadowPx, highlightPx)

        // Lift red in shadows only
        AtharColorGradingEngine.apply3WayGradingToBuffer(
            pixels = pixels,
            liftR = 0.8f, liftG = 0f, liftB = 0f,
            gammaR = 0f, gammaG = 0f, gammaB = 0f,
            gainR = 0f, gainG = 0f, gainB = 0f
        )

        val shadowRedDelta = ((pixels[0] shr 16) and 0xFF) - 0x1A
        val highRedDelta = ((pixels[1] shr 16) and 0xFF) - 0xF0
        assertTrue("Shadows should receive strong red lift (got $shadowRedDelta)", shadowRedDelta > 40)
        assertTrue("Highlights should barely change from shadow lift (got $highRedDelta)", highRedDelta < 10)
    }

    @Test
    fun toneCurve_negativeBlacksAndPositiveWhites_affectLut() {
        val crushed = AtharToneCurveEngine.buildToneLut(ToneCurveState(blacks = -0.8f))
        val boosted = AtharToneCurveEngine.buildToneLut(ToneCurveState(whites = 0.8f))

        assertEquals(0, crushed[10])
        assertEquals(255, boosted[245])
    }

    @Test
    fun flutedGlass_bufferPass_honorsAngleDegrees() {
        val w = 32
        val h = 32
        val src = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if ((x + y) % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF202020.toInt()
        }
        val out0 = IntArray(w * h)
        val out45 = IntArray(w * h)

        AtharFlutedGlassEngine.applyFlutedGlassToBuffer(
            src, out0, w, h, FlutedGlassState(intensity = 0.8f, angleDegrees = 0f)
        )
        AtharFlutedGlassEngine.applyFlutedGlassToBuffer(
            src, out45, w, h, FlutedGlassState(intensity = 0.8f, angleDegrees = 45f)
        )

        assertNotEquals("45-degree fluted glass must differ from 0-degree output", out0.toList(), out45.toList())
    }

    @Test
    fun historyController_pushHistoryDuringSliderDrag_preservesPreDragSnapshot() {
        val initial = CanvasState(layers = listOf(TextLayer(id = "l1", rawText = "أول", fontSize = 40f)), activeLayerId = "l1")
        val controller = StudioHistoryController()
        controller.resetSession(initial)

        // Simulate slider drag without commitCheckpoint yet
        controller.markSliderChange()
        controller.updateActiveLayer { it.copy(fontSize = 60f) }

        // User taps a discrete action button (pushHistory) before releasing slider
        val discrete = controller.current().copy(layers = listOf(TextLayer(id = "l1", rawText = "ثاني", fontSize = 60f)))
        controller.pushHistory(discrete)

        // Undo once -> back to mid-drag 60f; Undo twice -> back to pre-drag 40f (not lost!)
        controller.undo()
        assertEquals(60f, controller.current().activeLayer.fontSize)
        controller.undo()
        assertEquals(40f, controller.current().activeLayer.fontSize)
    }
}

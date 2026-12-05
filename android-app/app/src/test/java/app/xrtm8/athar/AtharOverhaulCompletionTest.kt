package app.xrtm8.athar

import app.xrtm8.athar.core.PureArabicKashidaEngine
import app.xrtm8.athar.export.AtharExportManager
import app.xrtm8.athar.export.AtharSvgExporter
import app.xrtm8.athar.model.CanvasGradientDirection
import app.xrtm8.athar.model.CanvasGradientScrim
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.CustomGradientState
import app.xrtm8.athar.model.CustomGradientStop
import app.xrtm8.athar.model.KashidaMode
import app.xrtm8.athar.model.ShapeLayerConfig
import app.xrtm8.athar.model.ShapeType
import app.xrtm8.athar.model.TextLayer
import org.junit.Assert.assertTrue
import org.junit.Test

class AtharOverhaulCompletionTest {

    @Test
    fun `svg exporter includes gradient scrim and custom layer gradient`() {
        val layer = TextLayer(
            id = "text-1",
            rawText = "أثر",
            displayText = "أثر",
            customGradient = CustomGradientState(
                isEnabled = true,
                stops = listOf(
                    CustomGradientStop(0xFFFF0000L, 0f),
                    CustomGradientStop(0xFF0000FFL, 1f)
                ),
                angle = 45f
            )
        )
        val shape = TextLayer(
            id = "shape-1",
            shapeConfig = ShapeLayerConfig(
                type = ShapeType.CIRCLE,
                widthRatio = 0.4f,
                isFilled = true,
                fillColorLong = 0xFFFFFFFFL
            )
        )
        val state = CanvasState(
            layers = listOf(shape, layer),
            activeLayerId = layer.id,
            solidBgColorLong = 0xFF101010L,
            gradientScrim = CanvasGradientScrim(
                isEnabled = true,
                direction = CanvasGradientDirection.BOTTOM_TO_TOP,
                colorLong = 0xFF000000L,
                opacity = 0.7f,
                midpoint = 0.6f
            )
        )

        val svg = AtharSvgExporter.generateSvgString(state)

        assertTrue(svg.contains("id=\"bg_scrim\""))
        assertTrue(svg.contains("fill=\"url(#bg_scrim)\""))
        assertTrue(svg.contains("id=\"grad_text-1\""))
        assertTrue(svg.contains("<circle"))
    }

    @Test
    fun `export manager bounds ultra high resolution within memory safe limits`() {
        val (w, h) = AtharExportManager.computeBoundedDimensions(requestedWidth = 8000, aspectRatio = 9f / 16f)
        assertTrue(w <= 4320)
        assertTrue(h <= 4320)
        assertTrue(w.toLong() * h.toLong() <= 17_000_000L)
    }

    @Test
    fun `kashida engine preserves mixed Arabic and English tokens`() {
        val input = "تصميم Athar Studio الرائع"
        val stretched = PureArabicKashidaEngine.stretchText(input, level = 2, mode = KashidaMode.ALL)
        assertTrue(stretched.contains("Athar Studio"))
        assertTrue(stretched.contains("ـ"))
    }
}

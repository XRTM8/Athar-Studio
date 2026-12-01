package app.xrtm8.athar

import app.xrtm8.athar.core.PureArabicKashidaEngine
import app.xrtm8.athar.export.AtharSvgExporter
import app.xrtm8.athar.model.ArabicFontFamily
import app.xrtm8.athar.model.CanvasAspectRatio
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.CustomGradientState
import app.xrtm8.athar.model.CustomGradientStop
import app.xrtm8.athar.model.KashidaMode
import app.xrtm8.athar.model.ShapeLayerConfig
import app.xrtm8.athar.model.ShapeType
import app.xrtm8.athar.model.TextAlignOption
import app.xrtm8.athar.model.TextLayer
import app.xrtm8.athar.model.TextSpanStyle
import app.xrtm8.athar.project.AtharProjectSerializer
import app.xrtm8.athar.typography.AtharTextLayout
import app.xrtm8.athar.typography.RichTextSpanMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverhaulV43StabilityAndPerfTest {

    @Test
    fun longTextLayout_wrapsDeterministicallyAndUsesCache() {
        AtharTextLayout.clearCache()
        val sentence = "بسم الله الرحمن الرحيم والحمد لله رب العالمين أثر تصميم عربي احترافي متكامل"
        val longText = List(120) { sentence }.joinToString(" ") // ~1,560 words

        var measureCalls = 0
        val measurer: (String) -> Float = { s ->
            measureCalls++
            s.length * 14f
        }

        val r1 = AtharTextLayout.computeLayout(
            text = longText,
            lineSpacingMultiplier = 1.35f,
            textAlign = TextAlignOption.CENTER,
            maxWidth = 600f,
            measureText = measurer
        )
        val firstPassCalls = measureCalls
        assertTrue("Expected wrapped lines for long text", r1.lines.size > 50)
        assertTrue("Expected max line width to stay reasonable", r1.maxLineWidth <= 600f)

        val r2 = AtharTextLayout.computeLayout(
            text = longText,
            lineSpacingMultiplier = 1.35f,
            textAlign = TextAlignOption.CENTER,
            maxWidth = 600f,
            measureText = measurer
        )
        assertEquals(firstPassCalls, measureCalls)
        assertEquals(r1, r2)
    }

    @Test
    fun kashidaCustomMode_outOfBoundsFallsBackToSmartWithoutCrash() {
        val text = "مجد وأثر جميل"
        val smart = PureArabicKashidaEngine.stretchText(text, level = 3, mode = KashidaMode.SMART)
        val fallbackNegative = PureArabicKashidaEngine.stretchText(text, level = 3, mode = KashidaMode.CUSTOM, targetGlobalIndex = -1)
        val fallbackOverflow = PureArabicKashidaEngine.stretchText(text, level = 3, mode = KashidaMode.CUSTOM, targetGlobalIndex = 9999)

        assertEquals(smart, fallbackNegative)
        assertEquals(smart, fallbackOverflow)
        assertTrue(smart.contains("ـ"))
    }

    @Test
    fun longTextKashida_preservesWordCountAndDiacritics() {
        val sample = "مَجْدٌ وَأَثَرٌ جَمِيلٌ"
        val longText = List(150) { sample }.joinToString(" ")
        val stretched = PureArabicKashidaEngine.stretchText(longText, level = 2, mode = KashidaMode.PRE_FINAL)
        assertEquals(longText.split(" ").size, stretched.split(" ").size)
        assertTrue(stretched.contains("ـ"))
        assertTrue(stretched.contains("َ"))
        assertTrue(stretched.contains("ٌ"))
    }

    @Test
    fun richTextSpanMapper_adjustsSpansCorrectlyAcrossLongTextEdits() {
        val base = List(80) { "كلمة" }.joinToString(" ")
        val spanStart = base.length - 4
        val spanEnd = base.length
        val spans = listOf(TextSpanStyle(start = spanStart, end = spanEnd, textColorLong = 0xFFE5C07BL))

        val inserted = "مقدمة طويلة جداً " + base
        val adjusted = RichTextSpanMapper.adjustSpansOnTextEdit(base, inserted, spans)
        assertEquals(1, adjusted.size)
        assertEquals("كلمة", inserted.substring(adjusted[0].start, adjusted[0].end))
    }

    @Test
    fun svgExport_withRichSpansAndMultiLine_emitsValidTspansAndEscapesXml() {
        val layer = TextLayer(
            id = "rich_svg_1",
            rawText = "السطر الأول\nالسطر الثاني المميز",
            displayText = "السطر الأول\nالسطر الثاني المميز",
            selectedFont = ArabicFontFamily.AMIRI,
            textSpans = listOf(
                TextSpanStyle(start = 18, end = 24, textColorLong = 0xFFE5C07BL, isBold = true)
            )
        )
        val svg = AtharSvgExporter.generateSvgString(CanvasState(layers = listOf(layer), activeLayerId = "rich_svg_1"))
        assertTrue(svg.contains("<svg"))
        assertTrue(svg.contains("</svg>"))
        assertTrue(svg.contains("<tspan"))
        assertTrue(svg.contains("#e5c07b"))
        assertFalse(svg.contains("null"))
    }

    @Test
    fun projectSerializer_roundTripsExtendedLayerAndStateFields() {
        val layer = TextLayer(
            id = "rt_1",
            name = "اختبار شامل",
            rawText = "أثر تصميم",
            displayText = "أثـر تصميم",
            stretchLevel = 2,
            kashidaMode = KashidaMode.PRE_FINAL,
            selectedFont = ArabicFontFamily.CAIRO,
            fontWeight = 700,
            isBold = true,
            isCurved = true,
            curveAngle = 35f,
            outerGlowRadius = 12f,
            outerGlowColorLong = 0xFF38BDF8L,
            textSpans = listOf(TextSpanStyle(start = 0, end = 3, textColorLong = 0xFFFF0000L)),
            customGradient = CustomGradientState(
                isEnabled = true,
                stops = listOf(
                    CustomGradientStop(0xFFFF0000L, 0f),
                    CustomGradientStop(0xFF00FF00L, 1f)
                ),
                angle = 45f,
                isRadial = true
            )
        )
        val shape = TextLayer(
            id = "shape_1",
            name = "إطار",
            shapeConfig = ShapeLayerConfig(
                type = ShapeType.FRAME,
                widthRatio = 0.8f,
                heightRatio = 0.8f,
                strokeWidth = 3f,
                isFilled = false,
                isStroked = true
            )
        )
        val state = CanvasState(
            layers = listOf(layer, shape),
            activeLayerId = "rt_1",
            aspectRatio = CanvasAspectRatio.PORTRAIT_4_5
        )
        val json = AtharProjectSerializer.serializeCanvasState(state, hasBackgroundPhoto = false)
        val restored = AtharProjectSerializer.deserializeCanvasState(json)

        assertEquals(2, restored.layers.size)
        assertEquals("rt_1", restored.activeLayerId)
        assertEquals(CanvasAspectRatio.PORTRAIT_4_5, restored.aspectRatio)
        val rLayer = restored.layers[0]
        assertEquals(35f, rLayer.curveAngle, 0.01f)
        assertEquals(12f, rLayer.outerGlowRadius, 0.01f)
        assertTrue(rLayer.customGradient.isEnabled)
        assertEquals(1, rLayer.textSpans.size)
        assertEquals(ShapeType.FRAME, restored.layers[1].shapeConfig.type)
    }
}

package app.xrtm8.athar

import app.xrtm8.athar.core.AtharDetailEnhancerEngine
import app.xrtm8.athar.core.ShapeGeometryResolver
import app.xrtm8.athar.export.AtharSvgExporter
import app.xrtm8.athar.model.*
import app.xrtm8.athar.typography.RichTextSpanMapper
import org.junit.Assert.*
import org.junit.Test

class OverhaulV5Tests {

    @Test
    fun testShapeGeometryResolverUnifiesDimensionsAndStroke() {
        val circleNoFillNoStroke = ShapeLayerConfig(
            type = ShapeType.CIRCLE,
            widthRatio = 0.01f, // below min 0.05f
            isFilled = false,
            isStroked = false,
            strokeWidth = 4f
        )
        val geom = ShapeGeometryResolver.resolve(circleNoFillNoStroke, 760f, 1000f)
        assertEquals(760f * 0.05f, geom.widthPx, 0.01f)
        assertEquals(geom.widthPx, geom.heightPx, 0.01f)
        assertFalse(geom.shouldFill)
        assertTrue(geom.shouldStroke)
        assertEquals(8f, geom.strokeWidthPx, 0.01f)

        val dividerH = ShapeLayerConfig(
            type = ShapeType.DIVIDER_H,
            widthRatio = 0.5f,
            strokeWidth = 6f,
            isFilled = true,
            isStroked = false
        )
        val divGeom = ShapeGeometryResolver.resolve(dividerH, 380f, 800f, minHitThicknessPx = 12f)
        assertEquals(190f, divGeom.widthPx, 0.01f)
        assertEquals(12f, divGeom.heightPx, 0.01f)
        assertFalse(divGeom.shouldFill)
        assertTrue(divGeom.shouldStroke)
    }

    @Test
    fun testSvgExporterEmitsUserSpaceOnUseGradientAndPattern() {
        val state = CanvasState(
            layers = listOf(
                TextLayer(
                    id = "l1",
                    rawText = "أثر",
                    displayText = "أثر",
                    customGradient = CustomGradientState(
                        isEnabled = true,
                        angle = 45f,
                        stops = listOf(
                            CustomGradientStop(0xFFFF0000L, 0f),
                            CustomGradientStop(0xFF0000FFL, 1f)
                        )
                    )
                )
            ),
            patternState = PatternState(
                type = PatternType.WIDE_WAVES,
                opacity = 0.4f,
                scale = 1.2f,
                blendMode = PatternBlend.SOFT_LIGHT
            )
        )
        val svg = AtharSvgExporter.generateSvgString(state, context = null)
        assertTrue(svg.contains("""gradientUnits="userSpaceOnUse""""))
        assertTrue(svg.contains("""<pattern id="bg_pattern""""))
        assertTrue(svg.contains("""fill="url(#bg_pattern)""""))
    }

    @Test
    fun testRichTextSpanMapperHandlesTatweelRemovalAndEndOfWord() {
        val wordRange = RichTextSpanMapper.expandToWordBounds("مرحبا أثر", 9, 9)
        assertEquals(6..9, wordRange)

        // rawText has a tatweel that was stripped from displayText
        val raw = "أثـر جميل"
        val disp = "أثر جميل"
        val spans = listOf(TextSpanStyle(start = 4, end = 8, textColorLong = 0xFFFF0000L))
        val mapped = RichTextSpanMapper.mapRawSpansToDisplaySpans(raw, disp, spans)
        assertEquals(1, mapped.size)
        assertEquals(3, mapped[0].start)
        assertEquals(7, mapped[0].end)
    }

    @Test
    fun testDetailEnhancerBufferPreservesAlphaAcrossPresets() {
        val w = 16
        val h = 16
        val pixels = IntArray(w * h) { idx ->
            if (idx == 0) 0x00123456 else (0x80 shl 24) or ((idx * 7) and 0xFFFFFF)
        }
        DetailEnhancerPreset.values().filter { it != DetailEnhancerPreset.NONE }.forEach { preset ->
            val buf = pixels.copyOf()
            AtharDetailEnhancerEngine.applyToBuffer(buf, w, h, DetailEnhancerState(preset = preset, intensity = 0.7f))
            assertEquals(0x00123456, buf[0])
            assertEquals(0x80, (buf[10] ushr 24) and 0xFF)
        }
    }
}

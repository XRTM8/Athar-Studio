package app.xrtm8.athar

import app.xrtm8.athar.export.AtharExportManager
import app.xrtm8.athar.export.AtharSvgExporter
import app.xrtm8.athar.model.ArabicFontFamily
import app.xrtm8.athar.model.CanvasAspectRatio
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.CustomGradientState
import app.xrtm8.athar.model.CustomGradientStop
import app.xrtm8.athar.model.LayerBlendMode
import app.xrtm8.athar.model.ShapeLayerConfig
import app.xrtm8.athar.model.ShapeType
import app.xrtm8.athar.model.TextLayer
import app.xrtm8.athar.model.TextSpanStyle
import app.xrtm8.athar.project.AtharProjectManager
import app.xrtm8.athar.ui.viewmodel.StudioLayerTypographyOps
import app.xrtm8.athar.updater.AtharUpdateManager
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverhaulV421Tests {

    @Test
    fun sanitizeImportedCanvasJson_stripsUnbundledFileUris_andRemapsSpanFonts() {
        val canvas = JSONObject().apply {
            put("mask_custom_uri", "file:///data/user/0/app.xrtm8.athar/files/secret.png")
            put("layers", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", "l1")
                    put("custom_font_path", "/evil/path/CustomA.ttf")
                    put("text_spans", JSONArray().apply {
                        put(JSONObject().apply {
                            put("s", 0)
                            put("e", 3)
                            put("cfp", "/old/device/fonts/SpanFont.otf")
                        })
                        put(JSONObject().apply {
                            put("s", 4)
                            put("e", 7)
                            put("cfp", "/old/device/fonts/MissingFont.otf")
                        })
                    })
                })
            })
            put("collage_cells", JSONArray().apply {
                put(JSONObject().apply { put("id", "c0"); put("uri", "file:///etc/passwd") })
                put(JSONObject().apply { put("id", "c1"); put("uri", "file:///stale/local.jpg") })
            })
        }

        AtharProjectManager.sanitizeImportedCanvasJson(
            canvas = canvas,
            restoredFonts = mapOf(
                "CustomA.ttf" to "/app/files/custom_fonts/CustomA.ttf",
                "SpanFont.otf" to "/app/files/custom_fonts/SpanFont.otf"
            ),
            extractedPhotoUris = mapOf(
                "collage/1" to "file:///app/cache/import_1/collage_1.jpg"
            ),
            resolveLocalFont = { null }
        )

        assertFalse("Unbundled mask_custom_uri must be removed", canvas.has("mask_custom_uri"))
        val cells = canvas.getJSONArray("collage_cells")
        assertFalse("Unbundled collage cell 0 URI must be removed", cells.getJSONObject(0).has("uri"))
        assertEquals(
            "file:///app/cache/import_1/collage_1.jpg",
            cells.getJSONObject(1).getString("uri")
        )

        val layer0 = canvas.getJSONArray("layers").getJSONObject(0)
        assertEquals("/app/files/custom_fonts/CustomA.ttf", layer0.getString("custom_font_path"))
        val spans = layer0.getJSONArray("text_spans")
        assertEquals("/app/files/custom_fonts/SpanFont.otf", spans.getJSONObject(0).getString("cfp"))
        assertFalse("Missing span font path must be removed", spans.getJSONObject(1).has("cfp"))
    }

    @Test
    fun exportManager_computeBoundedDimensions_guards4KOomOnTallRatios() {
        val landscape4k = AtharExportManager.computeBoundedDimensions(
            3840,
            CanvasAspectRatio.LANDSCAPE_16_9.ratio!!
        )
        assertEquals(3840 to 2160, landscape4k)

        val wallpaperRatio = CanvasAspectRatio.WALLPAPER_9_19_5.ratio!!
        val (w, h) = AtharExportManager.computeBoundedDimensions(3840, wallpaperRatio)
        assertTrue("Tall 4K export width $w & height $h must stay <= 4320 edge", w <= 4320 && h <= 4320)
        assertTrue("Total 4K pixels ${w.toLong() * h} must stay <= 17M", w.toLong() * h <= 17_000_000L)
    }

    @Test
    fun applyStyle_copiesGradientGlowCurve_andShapeStyleOnlyWhenBothAreShapes() {
        val styleGradient = CustomGradientState(
            isEnabled = true,
            stops = listOf(CustomGradientStop(0xFF112233L, 0f), CustomGradientStop(0xFF445566L, 1f)),
            angle = 45f
        )
        val styleLayer = TextLayer(
            id = "style",
            customGradient = styleGradient,
            outerGlowRadius = 18f,
            outerGlowColorLong = 0xFFFF0099L,
            isCurved = true,
            curveAngle = 35f,
            shapeConfig = ShapeLayerConfig(
                type = ShapeType.RECTANGLE,
                fillColorLong = 0xFF9E1B42L,
                strokeColorLong = 0xFFFFFFFFL,
                strokeWidth = 6f,
                cornerRadius = 24f,
                isFilled = true,
                isStroked = true
            )
        )

        val textTarget = TextLayer(id = "text_1", rawText = "أثر")
        val styledText = StudioLayerTypographyOps.applyStyle(textTarget, styleLayer)
        assertEquals(styleGradient, styledText.customGradient)
        assertEquals(18f, styledText.outerGlowRadius, 0.001f)
        assertEquals(0xFFFF0099L, styledText.outerGlowColorLong)
        assertTrue(styledText.isCurved)
        assertEquals(35f, styledText.curveAngle, 0.001f)
        assertEquals(ShapeType.NONE, styledText.shapeConfig.type)

        val shapeTarget = TextLayer(
            id = "shape_1",
            shapeConfig = ShapeLayerConfig(type = ShapeType.CIRCLE, cornerRadius = 4f)
        )
        val styledShape = StudioLayerTypographyOps.applyStyle(shapeTarget, styleLayer)
        assertEquals(ShapeType.CIRCLE, styledShape.shapeConfig.type)
        assertEquals(0xFF9E1B42L, styledShape.shapeConfig.fillColorLong)
        assertEquals(24f, styledShape.shapeConfig.cornerRadius, 0.001f)
        assertTrue(styledShape.shapeConfig.isStroked)
    }

    @Test
    fun svgExporter_emitsGlassBackdrop_outerGlow_blendMode_andRichTspans() {
        val layer = TextLayer(
            id = "rich_1",
            rawText = "مرحبا أثر",
            displayText = "مرحبا أثر",
            enableGlassBackdrop = true,
            glassBackdropColorLong = 0xFF102030L,
            glassBackdropOpacity = 0.72f,
            outerGlowRadius = 14f,
            outerGlowColorLong = 0xFFE5C07BL,
            blendMode = LayerBlendMode.SCREEN,
            textSpans = listOf(
                TextSpanStyle(
                    start = 6,
                    end = 9,
                    fontFamily = ArabicFontFamily.AMIRI,
                    textColorLong = 0xFFFFAA00L
                )
            )
        )
        val svg = AtharSvgExporter.generateSvgString(CanvasState(layers = listOf(layer), activeLayerId = "rich_1"))

        assertTrue("SVG should emit outer glow filter nodes", svg.contains("glowBlur") && svg.contains("glowFlood"))
        assertTrue("SVG should emit CSS mix-blend-mode", svg.contains("mix-blend-mode: screen"))
        assertTrue("SVG should emit glass backdrop rect", svg.contains("""data-role="glass-backdrop"""") && svg.contains("#102030"))
        assertTrue("SVG should emit styled rich tspan color & font", svg.contains("""fill="#ffaa00"""") && svg.contains("Amiri"))
    }

    @Test
    fun updateManager_fallbackUrlAndAntiRollbackHelpers() {
        assertEquals(
            "https://github.com/XRTM8/Athar-Studio/releases/latest/download/athar-v4.2.1-LTS-universal.apk",
            AtharUpdateManager.buildFallbackApkUrl("v4.2.1-LTS")
        )
        assertTrue(AtharUpdateManager.isUpgradeVersionCode(61, 60))
        assertFalse(AtharUpdateManager.isUpgradeVersionCode(60, 60))
        assertFalse(AtharUpdateManager.isUpgradeVersionCode(59, 60))
    }
}

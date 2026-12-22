package app.xrtm8.athar.ui.canvas

import android.content.Context
import android.graphics.*
import app.xrtm8.athar.model.LayerBlendMode
import app.xrtm8.athar.model.LuxuryGradientPreset
import app.xrtm8.athar.model.TextAlignOption
import app.xrtm8.athar.model.TextLayer
import app.xrtm8.athar.model.VisualEffect
import app.xrtm8.athar.typography.AtharFontManager
import app.xrtm8.athar.typography.AtharRichTextEngine
import app.xrtm8.athar.typography.AtharTextLayout
import app.xrtm8.athar.typography.CurvedTextRenderer
import app.xrtm8.athar.ui.components.CanvasPaintPool
import app.xrtm8.athar.ui.components.CanvasBoundingBoxRenderer
import app.xrtm8.athar.ui.components.CanvasShaderFactory
import app.xrtm8.athar.ui.components.TextGlassBackdropRenderer
import kotlin.math.abs

object CanvasLayerTextRenderer {

    fun renderTextLayer(
        nativeCanvas: Canvas,
        context: Context,
        layer: TextLayer,
        isCurrentActive: Boolean,
        isFramingMode: Boolean,
        layerNormX: Float,
        layerNormY: Float,
        layerScale: Float,
        layerRotation: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        density: Float,
        paints: CanvasPaintPool
    ) {
        if (!layer.isVisible) return
        if (layer.isImageOverlay) {
            renderImageOverlayLayer(
                nativeCanvas = nativeCanvas,
                context = context,
                layer = layer,
                isCurrentActive = isCurrentActive,
                isFramingMode = isFramingMode,
                layerNormX = layerNormX,
                layerNormY = layerNormY,
                layerScale = layerScale,
                layerRotation = layerRotation,
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                density = density,
                paints = paints
            )
            return
        }
        if (layer.shapeConfig.isShape) {
            renderShapeLayer(
                nativeCanvas = nativeCanvas,
                layer = layer,
                isCurrentActive = isCurrentActive,
                isFramingMode = isFramingMode,
                layerNormX = layerNormX,
                layerNormY = layerNormY,
                layerScale = layerScale,
                layerRotation = layerRotation,
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                density = density,
                paints = paints
            )
            return
        }
        if (layer.displayText.isEmpty()) return

        val effectiveWeight = if (layer.isBold && layer.fontWeight < 700) 700 else layer.fontWeight
        val realTypeface = AtharFontManager.getTypeface(context, layer.selectedFont, layer.customFontPath, effectiveWeight)
        val useFakeBold = layer.isBold && !AtharFontManager.hasRealWeight(context, layer.selectedFont, effectiveWeight, layer.customFontPath)
        val canvasDensityFactor = canvasWidth / 380f
        val textSizePx = (layer.fontSize / 380f) * canvasWidth
        val alphaInt = (layer.textOpacity.coerceIn(0f, 1f) * 255).toInt()
        val basePaint = paints.basePaint
        val shadowPaint = paints.shadowPaint
        val strokePaint = paints.strokePaint

        basePaint.typeface = realTypeface
        shadowPaint.typeface = realTypeface
        strokePaint.typeface = realTypeface

        val align = when (layer.textAlign) {
            TextAlignOption.RIGHT -> Paint.Align.RIGHT
            TextAlignOption.CENTER -> Paint.Align.CENTER
            TextAlignOption.LEFT -> Paint.Align.LEFT
        }

        basePaint.textAlign = align
        shadowPaint.textAlign = align
        strokePaint.textAlign = align

        basePaint.textSize = textSizePx
        basePaint.letterSpacing = layer.letterSpacing
        basePaint.isUnderlineText = layer.isUnderline
        basePaint.isFakeBoldText = useFakeBold
        basePaint.textSkewX = if (layer.isItalic) -0.25f else 0f
        shadowPaint.textSize = textSizePx
        shadowPaint.letterSpacing = layer.letterSpacing
        shadowPaint.textSkewX = basePaint.textSkewX
        shadowPaint.isFakeBoldText = useFakeBold

        strokePaint.textSize = textSizePx
        strokePaint.strokeJoin = Paint.Join.ROUND
        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.letterSpacing = layer.letterSpacing
        strokePaint.isUnderlineText = layer.isUnderline
        strokePaint.isFakeBoldText = useFakeBold
        strokePaint.textSkewX = basePaint.textSkewX

        // OpenType Features: Stylistic Sets (ss01..ss20), Swash, and Discretionary Ligatures (cached)
        val fontFeatures = paints.getFontFeatureString(
            stylisticSet = layer.stylisticSet,
            enableSwash = layer.enableSwash,
            enableDlig = layer.enableDiscretionaryLigatures
        )

        basePaint.fontFeatureSettings = fontFeatures
        shadowPaint.fontFeatureSettings = fontFeatures
        strokePaint.fontFeatureSettings = fontFeatures

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val wordSpacingPx = if (layer.wordSpacing != 0f) (layer.wordSpacing / 380f) * canvasWidth else 0f
            basePaint.wordSpacing = wordSpacingPx
            shadowPaint.wordSpacing = wordSpacingPx
            strokePaint.wordSpacing = wordSpacingPx
        }

        val effectiveStroke = if (layer.isHollowText && layer.strokeWidth <= 0f) 2.0f else layer.strokeWidth
        if (effectiveStroke > 0f) {
            strokePaint.strokeWidth = (effectiveStroke / 380f) * canvasWidth
            strokePaint.color = layer.strokeColorLong.toInt()
        }

        val hasRichSpans = layer.textSpans.any { it.hasAnyStyle } && !(layer.isCurved && abs(layer.curveAngle) >= 1f)
        val shadowDxPx = (layer.shadowDx / 380f) * canvasWidth
        val shadowDyPx = (layer.shadowDy / 380f) * canvasWidth
        val shadowRadiusInt = ((layer.shadowRadius / 380f) * canvasWidth).toInt()
        val shadowBlurFilter = if (shadowRadiusInt > 0) {
            paints.shadowBlurFilterCache.getOrPut(shadowRadiusInt) {
                BlurMaskFilter(shadowRadiusInt.toFloat().coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
            }
        } else null

        if (hasRichSpans) {
            nativeCanvas.save()
            val centerX = canvasWidth / 2f + (canvasWidth * layerNormX)
            val centerY = canvasHeight / 2f + (canvasHeight * layerNormY)
            nativeCanvas.translate(centerX, centerY)
            nativeCanvas.rotate(layerRotation)
            nativeCanvas.scale(layerScale, layerScale)

            val contentKey = computeLayerContentKey(layer, fontFeatures)
            val cwBits = canvasWidth.toBits()
            val cached = if (paints.enablePictureCache) paints.layerPictureCache[layer.id] else null
            val richLayout = if (cached != null && cached.contentKey == contentKey && cached.canvasWidthBits == cwBits) {
                cached.layout
            } else {
                AtharRichTextEngine.computeRichLayoutResult(context, layer, canvasWidth, fontFeatures)
            }
            TextGlassBackdropRenderer.drawGlassBackdrop(
                canvas = nativeCanvas,
                layer = layer,
                layout = richLayout,
                textSizePx = textSizePx,
                density = canvasDensityFactor
            )

            val composite = alphaInt < 255 || layer.blendMode != LayerBlendMode.NORMAL
            if (composite) {
                paints.compositePaint.alpha = alphaInt
                paints.compositePaint.xfermode = if (layer.blendMode == LayerBlendMode.NORMAL) null else
                    paints.blendModeXfermode.getOrPut(layer.blendMode) { PorterDuffXfermode(layer.blendMode.porterDuffMode) }
                nativeCanvas.saveLayer(null, paints.compositePaint)
            }
            if (cached != null && cached.contentKey == contentKey && cached.canvasWidthBits == cwBits) {
                nativeCanvas.save()
                nativeCanvas.translate(-cached.picture.width / 2f, -cached.picture.height / 2f)
                nativeCanvas.drawPicture(cached.picture)
                nativeCanvas.restore()
            } else if (paints.enablePictureCache) {
                val picture = Picture()
                val margin = ((textSizePx * 4f) + (abs(layer.shadowDx) + abs(layer.shadowDy) + layer.shadowRadius * 2f + layer.outerGlowRadius * 2f + layer.strokeWidth * 2f) * canvasDensityFactor)
                val recW = ((richLayout.maxLineWidth + margin * 2f).toInt().coerceAtLeast(64) + 1) and 1.inv()
                val recH = ((richLayout.totalHeight + margin * 2f).toInt().coerceAtLeast(64) + 1) and 1.inv()
                val rec = picture.beginRecording(recW, recH)
                rec.translate(recW / 2f, recH / 2f)
                AtharRichTextEngine.drawRichText(
                    canvas = rec,
                    context = context,
                    layer = layer,
                    canvasWidth = canvasWidth,
                    fontFeatures = fontFeatures,
                    shadowBlurFilter = shadowBlurFilter
                )
                picture.endRecording()
                paints.layerPictureCache[layer.id] = CanvasPaintPool.CachedLayerPicture(contentKey, cwBits, picture, richLayout)
                nativeCanvas.save()
                nativeCanvas.translate(-recW / 2f, -recH / 2f)
                nativeCanvas.drawPicture(picture)
                nativeCanvas.restore()
            } else {
                AtharRichTextEngine.drawRichText(
                    canvas = nativeCanvas,
                    context = context,
                    layer = layer,
                    canvasWidth = canvasWidth,
                    fontFeatures = fontFeatures,
                    shadowBlurFilter = shadowBlurFilter
                )
            }
            if (composite) nativeCanvas.restore()

            if (isCurrentActive && !isFramingMode) {
                CanvasBoundingBoxRenderer.drawBoundingBox(
                    nativeCanvas = nativeCanvas,
                    textAlign = layer.textAlign,
                    layout = richLayout,
                    textSizePx = textSizePx,
                    density = density,
                    selectBoxPaint = paints.selectBoxPaint,
                    handlePaint = paints.handlePaint,
                    handleFillPaint = paints.handleFillPaint
                )
            }
            nativeCanvas.restore()
            return
        }

        val plainContentKey = computeLayerContentKey(layer, fontFeatures)
        val cwBits = canvasWidth.toBits()
        val cachedPlain = if (paints.enablePictureCache) paints.layerPictureCache[layer.id] else null
        val layerLayout = if (cachedPlain != null && cachedPlain.contentKey == plainContentKey && cachedPlain.canvasWidthBits == cwBits) {
            cachedPlain.layout
        } else {
            AtharTextLayout.computeLayout(
                text = layer.displayText,
                paint = basePaint,
                lineSpacingMultiplier = layer.lineSpacingMultiplier,
                textAlign = layer.textAlign,
                maxWidth = canvasWidth * layer.boxWidthRatio.coerceIn(0.2f, 1.0f)
            )
        }

        nativeCanvas.save()

        val centerX = canvasWidth / 2f + (canvasWidth * layerNormX)
        val centerY = canvasHeight / 2f + (canvasHeight * layerNormY)

        nativeCanvas.translate(centerX, centerY)
        nativeCanvas.rotate(layerRotation)
        nativeCanvas.scale(layerScale, layerScale)

        // Draw Frosted Glass Plaque
        TextGlassBackdropRenderer.drawGlassBackdrop(
            canvas = nativeCanvas,
            layer = layer,
            layout = layerLayout,
            textSizePx = textSizePx,
            density = canvasDensityFactor
        )

        val composite = alphaInt < 255 || layer.blendMode != LayerBlendMode.NORMAL
        if (composite) {
            paints.compositePaint.alpha = alphaInt
            paints.compositePaint.xfermode = if (layer.blendMode == LayerBlendMode.NORMAL) null else
                paints.blendModeXfermode.getOrPut(layer.blendMode) { PorterDuffXfermode(layer.blendMode.porterDuffMode) }
            nativeCanvas.saveLayer(null, paints.compositePaint)
        }

        if (cachedPlain != null && cachedPlain.contentKey == plainContentKey && cachedPlain.canvasWidthBits == cwBits) {
            nativeCanvas.save()
            nativeCanvas.translate(-cachedPlain.picture.width / 2f, -cachedPlain.picture.height / 2f)
            nativeCanvas.drawPicture(cachedPlain.picture)
            nativeCanvas.restore()
        } else if (paints.enablePictureCache) {
            val picture = Picture()
            val margin = ((textSizePx * 4f) + (abs(layer.shadowDx) + abs(layer.shadowDy) + layer.shadowRadius * 2f + layer.outerGlowRadius * 2f + layer.strokeWidth * 2f) * canvasDensityFactor)
            val curvePad = if (layer.isCurved) layerLayout.maxLineWidth * 0.5f else 0f
            val recW = ((layerLayout.maxLineWidth + margin * 2f + curvePad).toInt().coerceAtLeast(64) + 1) and 1.inv()
            val recH = ((layerLayout.totalHeight + margin * 2f + curvePad).toInt().coerceAtLeast(64) + 1) and 1.inv()
            val rec = picture.beginRecording(recW, recH)
            rec.translate(recW / 2f, recH / 2f)
            drawPlainTextLines(
                nativeCanvas = rec,
                layer = layer,
                layerLayout = layerLayout,
                textSizePx = textSizePx,
                canvasWidth = canvasWidth,
                effectiveStroke = effectiveStroke,
                shadowDxPx = shadowDxPx,
                shadowDyPx = shadowDyPx,
                shadowBlurFilter = shadowBlurFilter,
                paints = paints
            )
            picture.endRecording()
            paints.layerPictureCache[layer.id] = CanvasPaintPool.CachedLayerPicture(plainContentKey, cwBits, picture, layerLayout)
            nativeCanvas.save()
            nativeCanvas.translate(-recW / 2f, -recH / 2f)
            nativeCanvas.drawPicture(picture)
            nativeCanvas.restore()
        } else {
            drawPlainTextLines(
                nativeCanvas = nativeCanvas,
                layer = layer,
                layerLayout = layerLayout,
                textSizePx = textSizePx,
                canvasWidth = canvasWidth,
                effectiveStroke = effectiveStroke,
                shadowDxPx = shadowDxPx,
                shadowDyPx = shadowDyPx,
                shadowBlurFilter = shadowBlurFilter,
                paints = paints
            )
        }

        if (composite) nativeCanvas.restore()

        // 4. Draw Selection Handles on active layer
        if (isCurrentActive && !isFramingMode) {
            CanvasBoundingBoxRenderer.drawBoundingBox(
                nativeCanvas = nativeCanvas,
                textAlign = layer.textAlign,
                layout = layerLayout,
                textSizePx = textSizePx,
                density = density,
                selectBoxPaint = paints.selectBoxPaint,
                handlePaint = paints.handlePaint,
                handleFillPaint = paints.handleFillPaint
            )
        }

        nativeCanvas.restore()
    }

    private fun computeLayerContentKey(layer: TextLayer, fontFeatures: String?): Int {
        var h = layer.displayText.hashCode()
        h = 31 * h + layer.rawText.hashCode()
        h = 31 * h + layer.textSpans.hashCode()
        h = 31 * h + layer.selectedFont.hashCode()
        h = 31 * h + (layer.customFontPath?.hashCode() ?: 0)
        h = 31 * h + layer.fontWeight
        h = 31 * h + layer.fontSize.toBits()
        h = 31 * h + layer.selectedEffect.hashCode()
        h = 31 * h + (layer.customTextColorLong?.hashCode() ?: 0)
        h = 31 * h + layer.strokeWidth.toBits()
        h = 31 * h + layer.strokeColorLong.hashCode()
        h = 31 * h + layer.shadowRadius.toBits()
        h = 31 * h + layer.shadowDx.toBits()
        h = 31 * h + layer.shadowDy.toBits()
        h = 31 * h + layer.shadowColorLong.hashCode()
        h = 31 * h + layer.outerGlowRadius.toBits()
        h = 31 * h + layer.outerGlowColorLong.hashCode()
        h = 31 * h + layer.textAlign.hashCode()
        h = 31 * h + layer.lineSpacingMultiplier.toBits()
        h = 31 * h + layer.letterSpacing.toBits()
        h = 31 * h + layer.wordSpacing.toBits()
        h = 31 * h + layer.boxWidthRatio.toBits()
        h = 31 * h + if (layer.isBold) 1 else 0
        h = 31 * h + if (layer.isItalic) 2 else 0
        h = 31 * h + if (layer.isUnderline) 4 else 0
        h = 31 * h + if (layer.isHollowText) 8 else 0
        h = 31 * h + if (layer.isCurved) 16 else 0
        h = 31 * h + layer.curveAngle.toBits()
        h = 31 * h + layer.gradientPreset.hashCode()
        h = 31 * h + layer.gradientAngle.toBits()
        h = 31 * h + if (layer.isRadialGradient) 32 else 0
        h = 31 * h + layer.customGradient.hashCode()
        h = 31 * h + (fontFeatures?.hashCode() ?: 0)
        return h
    }

    private fun drawPlainTextLines(
        nativeCanvas: Canvas,
        layer: TextLayer,
        layerLayout: app.xrtm8.athar.typography.TypographyLayoutResult,
        textSizePx: Float,
        canvasWidth: Float,
        effectiveStroke: Float,
        shadowDxPx: Float,
        shadowDyPx: Float,
        shadowBlurFilter: BlurMaskFilter?,
        paints: CanvasPaintPool
    ) {
        val basePaint = paints.basePaint
        val shadowPaint = paints.shadowPaint
        val strokePaint = paints.strokePaint
        layerLayout.lines.forEachIndexed { index, line ->
            val lineY = layerLayout.startY + (index * layerLayout.lineHeight)

            // 0.5 Draw Outer Glow (centered ambient glow)
            if (layer.outerGlowRadius > 0.5f) {
                val glowRadiusInt = ((layer.outerGlowRadius / 380f) * canvasWidth).toInt().coerceAtLeast(1)
                shadowPaint.color = layer.outerGlowColorLong.toInt()
                shadowPaint.maskFilter = paints.shadowBlurFilterCache.getOrPut(glowRadiusInt + 10000) {
                    BlurMaskFilter(glowRadiusInt.toFloat(), BlurMaskFilter.Blur.NORMAL)
                }
                if (layer.isCurved && abs(layer.curveAngle) >= 1f) {
                    CurvedTextRenderer.drawCurvedText(nativeCanvas, line, layerLayout.lineX, lineY, shadowPaint, layer.curveAngle)
                } else {
                    nativeCanvas.drawText(line, layerLayout.lineX, lineY, shadowPaint)
                }
            }

            // 1. Draw 2D Directional Shadow
            if (layer.shadowRadius > 0f) {
                shadowPaint.color = layer.shadowColorLong.toInt()
                shadowPaint.maskFilter = shadowBlurFilter
                if (layer.isCurved && abs(layer.curveAngle) >= 1f) {
                    CurvedTextRenderer.drawCurvedText(nativeCanvas, line, layerLayout.lineX + shadowDxPx, lineY + shadowDyPx, shadowPaint, layer.curveAngle)
                } else {
                    nativeCanvas.drawText(line, layerLayout.lineX + shadowDxPx, lineY + shadowDyPx, shadowPaint)
                }
            }

            // 2. Draw Stroke
            if (effectiveStroke > 0f) {
                strokePaint.strokeWidth = (effectiveStroke / 380f) * canvasWidth
                strokePaint.color = layer.strokeColorLong.toInt()
                if (layer.isCurved && abs(layer.curveAngle) >= 1f) {
                    CurvedTextRenderer.drawCurvedText(nativeCanvas, line, layerLayout.lineX, lineY, strokePaint, layer.curveAngle)
                } else {
                    nativeCanvas.drawText(line, layerLayout.lineX, lineY, strokePaint)
                }
            }

            // 3. Fill: Luxury Gradient or Solid Swatch
            if (!layer.isHollowText) {
                val activeGrad = if (layer.gradientPreset != LuxuryGradientPreset.NONE) {
                    layer.gradientPreset
                } else if (layer.customTextColorLong == null) {
                    when (layer.selectedEffect) {
                        VisualEffect.LIQUID_CHROME -> LuxuryGradientPreset.TITANIUM_CHROME
                        VisualEffect.CYBER_NEON -> LuxuryGradientPreset.CYBER_EMERALD
                        VisualEffect.FROSTED_GLASS -> LuxuryGradientPreset.FROSTED_PEARL
                        VisualEffect.MINIMAL_LUXURY, VisualEffect.CINEMATIC_SHADOW -> LuxuryGradientPreset.NONE
                        else -> LuxuryGradientPreset.ANDALUSIAN_GOLD
                    }
                } else {
                    LuxuryGradientPreset.NONE
                }

                if (layer.customGradient.isValid) {
                    var shKey = layer.customGradient.hashCode()
                    shKey = 31 * shKey + index
                    shKey = 31 * shKey + layerLayout.lineX.toBits()
                    shKey = 31 * shKey + lineY.toBits()
                    shKey = 31 * shKey + textSizePx.toBits()
                    basePaint.shader = paints.shaderCache[shKey] ?: CanvasShaderFactory.createCustomGradientShader(
                        state = layer.customGradient,
                        centerX = layerLayout.lineX,
                        centerY = lineY,
                        radiusPx = textSizePx * 3f
                    )?.also { paints.shaderCache[shKey] = it }
                    basePaint.color = Color.WHITE
                } else if (activeGrad != LuxuryGradientPreset.NONE) {
                    var shKey = activeGrad.hashCode()
                    shKey = 31 * shKey + index
                    shKey = 31 * shKey + layer.gradientAngle.toBits()
                    shKey = 31 * shKey + (if (layer.isRadialGradient) 1 else 0)
                    shKey = 31 * shKey + layerLayout.lineX.toBits()
                    shKey = 31 * shKey + lineY.toBits()
                    shKey = 31 * shKey + textSizePx.toBits()
                    basePaint.shader = paints.shaderCache[shKey] ?: CanvasShaderFactory.createMultiStopGradientShader(
                        preset = activeGrad,
                        angle = layer.gradientAngle,
                        isRadial = layer.isRadialGradient,
                        centerX = layerLayout.lineX,
                        centerY = lineY,
                        radiusPx = textSizePx * 3f
                    )?.also { paints.shaderCache[shKey] = it }
                    basePaint.color = Color.WHITE
                } else {
                    basePaint.color = (layer.customTextColorLong ?: 0xFFFFFFFFL).toInt()
                    basePaint.shader = null
                }

                if (layer.isCurved && abs(layer.curveAngle) >= 1f) {
                    CurvedTextRenderer.drawCurvedText(nativeCanvas, line, layerLayout.lineX, lineY, basePaint, layer.curveAngle)
                } else {
                    nativeCanvas.drawText(line, layerLayout.lineX, lineY, basePaint)
                }
            }
        }
    }

    private fun renderShapeLayer(
        nativeCanvas: Canvas,
        layer: TextLayer,
        isCurrentActive: Boolean,
        isFramingMode: Boolean,
        layerNormX: Float,
        layerNormY: Float,
        layerScale: Float,
        layerRotation: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        density: Float,
        paints: CanvasPaintPool
    ) {
        val sc = layer.shapeConfig
        val geom = app.xrtm8.athar.core.ShapeGeometryResolver.resolve(sc, canvasWidth, canvasHeight)
        val halfW = geom.halfWidthPx
        val halfH = geom.halfHeightPx
        val cornerPx = geom.cornerRadiusPx
        val alphaInt = (layer.textOpacity.coerceIn(0f, 1f) * 255).toInt()

        nativeCanvas.save()
        nativeCanvas.translate(canvasWidth / 2f + canvasWidth * layerNormX, canvasHeight / 2f + canvasHeight * layerNormY)
        nativeCanvas.rotate(layerRotation)
        nativeCanvas.scale(layerScale, layerScale)

        val needsLayer = layer.blendMode != LayerBlendMode.NORMAL || alphaInt < 255
        if (needsLayer) {
            paints.compositePaint.alpha = alphaInt
            paints.compositePaint.xfermode = if (layer.blendMode == LayerBlendMode.NORMAL) null else
                paints.blendModeXfermode.getOrPut(layer.blendMode) { PorterDuffXfermode(layer.blendMode.porterDuffMode) }
            nativeCanvas.saveLayer(
                -halfW - canvasWidth * 0.25f,
                -halfH - canvasWidth * 0.25f,
                halfW + canvasWidth * 0.25f,
                halfH + canvasWidth * 0.25f,
                paints.compositePaint
            )
        }

        val rect = paints.shapeRect.apply { set(-halfW, -halfH, halfW, halfH) }
        val paint = paints.shapeFillPaint
        paint.clearShadowLayer()
        val hasGlow = layer.outerGlowRadius > 0f
        val hasShadow = layer.shadowRadius > 0f
        if (hasGlow) {
            val gr = ((layer.outerGlowRadius / 380f) * canvasWidth).coerceAtLeast(1f)
            paint.setShadowLayer(gr, 0f, 0f, layer.outerGlowColorLong.toInt())
        } else if (hasShadow) {
            val sr = ((layer.shadowRadius / 380f) * canvasWidth).coerceAtLeast(1f)
            paint.setShadowLayer(sr, (layer.shadowDx / 380f) * canvasWidth, (layer.shadowDy / 380f) * canvasWidth, layer.shadowColorLong.toInt())
        }

        fun drawShapeGeometry(targetPaint: Paint) {
            if (sc.type == app.xrtm8.athar.model.ShapeType.CIRCLE) {
                if (geom.shouldFill) {
                    targetPaint.style = Paint.Style.FILL
                    targetPaint.color = sc.fillColorLong.toInt()
                    nativeCanvas.drawCircle(0f, 0f, halfW, targetPaint)
                }
                if (geom.shouldStroke) {
                    targetPaint.style = Paint.Style.STROKE
                    targetPaint.strokeWidth = geom.strokeWidthPx
                    targetPaint.color = sc.strokeColorLong.toInt()
                    nativeCanvas.drawCircle(0f, 0f, halfW, targetPaint)
                }
            } else if (sc.type == app.xrtm8.athar.model.ShapeType.DIVIDER_H || sc.type == app.xrtm8.athar.model.ShapeType.DIVIDER_V) {
                targetPaint.style = Paint.Style.STROKE
                targetPaint.strokeCap = Paint.Cap.ROUND
                targetPaint.strokeWidth = geom.strokeWidthPx
                targetPaint.color = (if (sc.isStroked) sc.strokeColorLong else sc.fillColorLong).toInt()
                if (sc.type == app.xrtm8.athar.model.ShapeType.DIVIDER_H) {
                    nativeCanvas.drawLine(-halfW, 0f, halfW, 0f, targetPaint)
                } else {
                    nativeCanvas.drawLine(0f, -halfH, 0f, halfH, targetPaint)
                }
            } else {
                if (geom.shouldFill) {
                    targetPaint.style = Paint.Style.FILL
                    targetPaint.color = sc.fillColorLong.toInt()
                    nativeCanvas.drawRoundRect(rect, cornerPx, cornerPx, targetPaint)
                }
                if (geom.shouldStroke) {
                    targetPaint.style = Paint.Style.STROKE
                    targetPaint.strokeWidth = geom.strokeWidthPx
                    targetPaint.color = sc.strokeColorLong.toInt()
                    nativeCanvas.drawRoundRect(rect, cornerPx, cornerPx, targetPaint)
                }
            }
        }

        drawShapeGeometry(paint)
        if (hasGlow && hasShadow) {
            val sr = ((layer.shadowRadius / 380f) * canvasWidth).coerceAtLeast(1f)
            paint.setShadowLayer(sr, (layer.shadowDx / 380f) * canvasWidth, (layer.shadowDy / 380f) * canvasWidth, layer.shadowColorLong.toInt())
            drawShapeGeometry(paint)
        }
        paint.clearShadowLayer()

        if (needsLayer) {
            nativeCanvas.restore()
        }

        if (isCurrentActive && !isFramingMode) {
            val pad = 8f * density
            nativeCanvas.drawRect(-halfW - pad, -halfH - pad, halfW + pad, halfH + pad, paints.selectBoxPaint)
        }
        nativeCanvas.restore()
    }

    private val overlayBitmapCache = object : android.util.LruCache<String, android.graphics.Bitmap>(12) {}

    private fun loadOverlayBitmap(context: Context, uriStr: String): android.graphics.Bitmap? {
        overlayBitmapCache.get(uriStr)?.let { if (!it.isRecycled) return it }
        val decoded = runCatching {
            val uri = android.net.Uri.parse(uriStr)
            app.xrtm8.athar.core.AtharImageProcessor.decodeSampledBitmap(context, uri, 1024, 1024)
        }.getOrNull() ?: return null
        overlayBitmapCache.put(uriStr, decoded)
        return decoded
    }

    private fun renderImageOverlayLayer(
        nativeCanvas: Canvas,
        context: Context,
        layer: TextLayer,
        isCurrentActive: Boolean,
        isFramingMode: Boolean,
        layerNormX: Float,
        layerNormY: Float,
        layerScale: Float,
        layerRotation: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        density: Float,
        paints: CanvasPaintPool
    ) {
        val uriStr = layer.imageOverlayUri ?: return
        val bmp = loadOverlayBitmap(context, uriStr) ?: return
        val maxBaseDim = canvasWidth * 0.55f
        val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
        val drawW: Float
        val drawH: Float
        if (aspect >= 1f) {
            drawW = maxBaseDim
            drawH = maxBaseDim / aspect
        } else {
            drawH = maxBaseDim
            drawW = maxBaseDim * aspect
        }
        val halfW = drawW / 2f
        val halfH = drawH / 2f
        val alphaInt = (layer.textOpacity.coerceIn(0f, 1f) * 255).toInt()
        val cornerPx = (layer.imageOverlayCornerRadius / 380f) * canvasWidth

        nativeCanvas.save()
        nativeCanvas.translate(canvasWidth / 2f + canvasWidth * layerNormX, canvasHeight / 2f + canvasHeight * layerNormY)
        nativeCanvas.rotate(layerRotation)
        nativeCanvas.scale(layerScale, layerScale)

        val dstRect = paints.shapeRect.apply { set(-halfW, -halfH, halfW, halfH) }
        val imgPaint = paints.compositePaint.apply {
            alpha = alphaInt
            xfermode = if (layer.blendMode == LayerBlendMode.NORMAL) null else
                paints.blendModeXfermode.getOrPut(layer.blendMode) { PorterDuffXfermode(layer.blendMode.porterDuffMode) }
        }

        if (cornerPx > 0.5f) {
            val clipPath = Path().apply { addRoundRect(dstRect, cornerPx, cornerPx, Path.Direction.CW) }
            nativeCanvas.save()
            nativeCanvas.clipPath(clipPath)
            nativeCanvas.drawBitmap(bmp, null, dstRect, imgPaint)
            nativeCanvas.restore()
        } else {
            nativeCanvas.drawBitmap(bmp, null, dstRect, imgPaint)
        }
        imgPaint.xfermode = null
        imgPaint.alpha = 255

        if (isCurrentActive && !isFramingMode) {
            val pad = 8f * density
            nativeCanvas.drawRect(-halfW - pad, -halfH - pad, halfW + pad, halfH + pad, paints.selectBoxPaint)
        }
        nativeCanvas.restore()
    }

    fun drawEmptyPrompt(
        nativeCanvas: Canvas,
        context: Context,
        canvasWidth: Float,
        canvasHeight: Float,
        density: Float,
        isAmoledWhite: Boolean,
        paints: CanvasPaintPool? = null
    ) {
        val promptW = (230f * density).coerceAtMost(canvasWidth * 0.85f)
        val promptH = 68f * density
        val left = (canvasWidth - promptW) / 2f
        val top = (canvasHeight - promptH) / 2f

        val pool = paints ?: CanvasPaintPool(density)
        pool.emptyPromptBgPaint.color = if (isAmoledWhite) 0x14000000.toInt() else 0x33000000.toInt()
        val textPromptPaint = pool.getEmptyPromptTextPaint(
            AtharFontManager.getTypeface(context, app.xrtm8.athar.model.ArabicFontFamily.AREF_RUQAA)
        ).apply {
            color = if (isAmoledWhite) 0xFF0F1014.toInt() else 0xFFF5F5F5.toInt()
        }
        pool.emptyPromptSubPaint.color = if (isAmoledWhite) 0xBB000000.toInt() else 0xCCFFFFFF.toInt()

        pool.emptyPromptRect.set(left, top, left + promptW, top + promptH)
        nativeCanvas.drawRoundRect(pool.emptyPromptRect, 14f * density, 14f * density, pool.emptyPromptBgPaint)
        nativeCanvas.drawRoundRect(pool.emptyPromptRect, 14f * density, 14f * density, pool.emptyPromptDashPaint)
        nativeCanvas.drawText("انقر مرتين هنا لكتابة النص العربي", canvasWidth / 2f, top + 30f * density, textPromptPaint)
        nativeCanvas.drawText("أو استخدم خيار الخط والنص بالأسفل", canvasWidth / 2f, top + 50f * density, pool.emptyPromptSubPaint)
    }
}

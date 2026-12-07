package app.xrtm8.athar.ui.canvas

import android.content.Context
import android.graphics.Paint
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.TextLayer
import app.xrtm8.athar.typography.AtharFontManager
import app.xrtm8.athar.typography.AtharRichTextEngine
import app.xrtm8.athar.typography.AtharTextLayout
import kotlin.math.abs

object CanvasHitTester {

    private val hitTestPaint = ThreadLocal.withInitial { Paint(Paint.ANTI_ALIAS_FLAG) }

    /**
     * Precision canvas hit-testing to detect which text layer the user tapped.
     * Accounts for canvas offset, scaling, rotation angle, and finger touch targets.
     */
    fun findHitLayer(
        context: Context,
        touchX: Float,
        touchY: Float,
        canvasW: Float,
        canvasH: Float,
        state: CanvasState,
        density: Float
    ): TextLayer? {
        val pad = 28f * density
        // Search top-to-bottom in visual z-order
        for (layer in state.layers.asReversed()) {
            if (!layer.isVisible) continue
            if (!layer.shapeConfig.isShape && layer.displayText.isEmpty()) continue

            val cx = canvasW / 2f + (layer.normOffsetX * canvasW)
            val cy = canvasH / 2f + (layer.normOffsetY * canvasH)
            val scale = layer.scaleFactor.coerceAtLeast(0.1f)

            val leftBound: Float
            val rightBound: Float
            val topBound: Float
            val bottomBound: Float
            if (layer.shapeConfig.isShape) {
                val sc = layer.shapeConfig
                val shapeW = if (sc.type == app.xrtm8.athar.model.ShapeType.DIVIDER_V) {
                    (sc.strokeWidth * (canvasW / 380f)).coerceAtLeast(12f)
                } else {
                    canvasW * sc.widthRatio.coerceIn(0.05f, 1.0f)
                }
                val shapeH = when (sc.type) {
                    app.xrtm8.athar.model.ShapeType.CIRCLE -> shapeW
                    app.xrtm8.athar.model.ShapeType.DIVIDER_H -> (sc.strokeWidth * (canvasW / 380f)).coerceAtLeast(12f)
                    app.xrtm8.athar.model.ShapeType.DIVIDER_V -> canvasH * sc.heightRatio.coerceIn(0.05f, 1.0f)
                    else -> canvasH * sc.heightRatio.coerceIn(0.02f, 1.0f)
                }
                val hw = (shapeW / 2f) * scale + pad
                val hh = (shapeH / 2f) * scale + pad
                leftBound = -hw; rightBound = hw
                topBound = -hh; bottomBound = hh
            } else {
                val scaledTextSize = (layer.fontSize / 380f) * canvasW
                val features = buildList {
                    if (layer.stylisticSet > 0) add(String.format(java.util.Locale.US, "'ss%02d'", layer.stylisticSet))
                    if (layer.enableSwash) add("'swsh'")
                    if (layer.enableDiscretionaryLigatures) add("'dlig'")
                }.joinToString(", ").ifEmpty { null }
                val hasRichSpans = layer.textSpans.any { it.hasAnyStyle } && !(layer.isCurved && abs(layer.curveAngle) >= 1f)
                val layout = if (hasRichSpans) {
                    AtharRichTextEngine.computeRichLayoutResult(context, layer, canvasW, features)
                } else {
                    val effectiveWeight = if (layer.isBold && layer.fontWeight < 700) 700 else layer.fontWeight
                    val testPaint = hitTestPaint.get()!!.apply {
                        typeface = AtharFontManager.getTypeface(context, layer.selectedFont, layer.customFontPath, effectiveWeight)
                        isFakeBoldText = layer.isBold && !AtharFontManager.hasRealWeight(context, layer.selectedFont, effectiveWeight, layer.customFontPath)
                        textSkewX = if (layer.isItalic) -0.25f else 0f
                        textSize = scaledTextSize
                        letterSpacing = layer.letterSpacing
                        fontFeatureSettings = features
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            wordSpacing = if (layer.wordSpacing != 0f) (layer.wordSpacing / 380f) * canvasW else 0f
                        }
                    }
                    AtharTextLayout.computeLayout(
                        text = layer.displayText,
                        paint = testPaint,
                        lineSpacingMultiplier = layer.lineSpacingMultiplier,
                        textAlign = layer.textAlign,
                        maxWidth = canvasW * layer.boxWidthRatio.coerceIn(0.2f, 1.0f)
                    )
                }

                val curvePad = if (layer.isCurved && abs(layer.curveAngle) >= 1f) layout.maxLineWidth * 0.18f else 0f
                val totalW = layout.maxLineWidth.coerceAtLeast(scaledTextSize * 1.5f)
                val hw = (totalW / 2f) * scale + pad
                leftBound = -hw; rightBound = hw
                topBound = (layout.startY - scaledTextSize * 0.75f - curvePad * 0.5f) * scale - pad
                bottomBound = (layout.startY + layout.totalHeight + scaledTextSize * 0.25f + curvePad * 0.5f) * scale + pad
            }

            val dx = touchX - cx
            val dy = touchY - cy

            val rad = Math.toRadians(-layer.rotationAngle.toDouble())
            val cosA = Math.cos(rad).toFloat()
            val sinA = Math.sin(rad).toFloat()
            val localX = dx * cosA - dy * sinA
            val localY = dx * sinA + dy * cosA

            if (localX in leftBound..rightBound && localY in topBound..bottomBound) {
                return layer
            }
        }
        return null
    }

    /**
     * Detects if the user tapped inside any collage cell on the canvas.
     */
    fun findHitCollageCell(
        touchX: Float,
        touchY: Float,
        canvasW: Float,
        canvasH: Float,
        state: CanvasState
    ): String? {
        val collage = state.collageState
        if (!collage.isEnabled || canvasW <= 0f || canvasH <= 0f) return null
        val normX = touchX / canvasW
        val normY = touchY / canvasH
        return collage.cells.firstOrNull { cell ->
            normX >= cell.leftNorm && normX <= cell.rightNorm &&
            normY >= cell.topNorm && normY <= cell.bottomNorm
        }?.id
    }
}

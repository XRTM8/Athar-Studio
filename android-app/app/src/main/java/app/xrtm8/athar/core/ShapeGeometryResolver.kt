package app.xrtm8.athar.core

import app.xrtm8.athar.model.ShapeLayerConfig
import app.xrtm8.athar.model.ShapeType

/**
 * Single Source of Truth for geometric resolution of shape layers across:
 * 1. Live Canvas rendering (`CanvasLayerTextRenderer`)
 * 2. Touch hit-testing (`CanvasHitTester`)
 * 3. Vector SVG export (`AtharSvgExporter`)
 */
data class ResolvedShapeGeometry(
    val widthPx: Float,
    val heightPx: Float,
    val halfWidthPx: Float,
    val halfHeightPx: Float,
    val strokeWidthPx: Float,
    val cornerRadiusPx: Float,
    val shouldFill: Boolean,
    val shouldStroke: Boolean
)

object ShapeGeometryResolver {
    fun resolve(
        sc: ShapeLayerConfig,
        canvasWidth: Float,
        canvasHeight: Float,
        minHitThicknessPx: Float = 0f
    ): ResolvedShapeGeometry {
        val density = canvasWidth / 380f
        val strokePx = (sc.strokeWidth * density).coerceAtLeast(if (minHitThicknessPx > 0f) minHitThicknessPx else 0f)
        val wRatio = sc.widthRatio.coerceIn(0.05f, 1.0f)
        val wPx = canvasWidth * wRatio

        val actualW = if (sc.type == ShapeType.DIVIDER_V) strokePx else wPx
        val actualH = when (sc.type) {
            ShapeType.CIRCLE -> actualW
            ShapeType.DIVIDER_H -> strokePx
            ShapeType.DIVIDER_V -> canvasHeight * sc.heightRatio.coerceIn(0.05f, 1.0f)
            else -> canvasHeight * sc.heightRatio.coerceIn(0.02f, 1.0f)
        }

        val shouldFill = when (sc.type) {
            ShapeType.FRAME, ShapeType.DIVIDER_H, ShapeType.DIVIDER_V -> false
            else -> sc.isFilled
        }
        val shouldStroke = when (sc.type) {
            ShapeType.FRAME, ShapeType.DIVIDER_H, ShapeType.DIVIDER_V -> true
            ShapeType.CIRCLE -> sc.isStroked || !sc.isFilled
            else -> sc.isStroked
        }

        return ResolvedShapeGeometry(
            widthPx = actualW,
            heightPx = actualH,
            halfWidthPx = actualW * 0.5f,
            halfHeightPx = actualH * 0.5f,
            strokeWidthPx = sc.strokeWidth * density,
            cornerRadiusPx = sc.cornerRadius * density,
            shouldFill = shouldFill,
            shouldStroke = shouldStroke
        )
    }
}

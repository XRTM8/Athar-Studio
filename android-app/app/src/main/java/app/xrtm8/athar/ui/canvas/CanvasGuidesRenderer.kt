package app.xrtm8.athar.ui.canvas

import android.graphics.Canvas
import android.graphics.Paint
import app.xrtm8.athar.model.TextLayer
import kotlin.math.abs

object CanvasGuidesRenderer {

    fun drawGridGuides(
        nativeCanvas: Canvas,
        canvasWidth: Float,
        canvasHeight: Float,
        gridPaint: Paint
    ) {
        nativeCanvas.drawLine(canvasWidth / 3f, 0f, canvasWidth / 3f, canvasHeight, gridPaint)
        nativeCanvas.drawLine(canvasWidth * 2f / 3f, 0f, canvasWidth * 2f / 3f, canvasHeight, gridPaint)
        nativeCanvas.drawLine(0f, canvasHeight / 3f, canvasWidth, canvasHeight / 3f, gridPaint)
        nativeCanvas.drawLine(0f, canvasHeight * 2f / 3f, canvasWidth, canvasHeight * 2f / 3f, gridPaint)
        drawSocialSafeZones(nativeCanvas, canvasWidth, canvasHeight, gridPaint)
    }

    /**
     * Draws subtle platform UI safe-zone margins on vertical/story canvases
     * (Reels / Stories / TikTok top header & bottom caption/CTA areas).
     * Never included in exported PNG/JPEG/PDF/SVG output.
     */
    fun drawSocialSafeZones(
        nativeCanvas: Canvas,
        canvasWidth: Float,
        canvasHeight: Float,
        gridPaint: Paint
    ) {
        val isVertical = canvasHeight > canvasWidth * 1.35f
        if (!isVertical) return
        val topSafe = canvasHeight * 0.12f
        val bottomSafe = canvasHeight * 0.78f
        val sideSafe = canvasWidth * 0.08f
        val prevAlpha = gridPaint.alpha
        gridPaint.alpha = (prevAlpha * 0.55f).toInt().coerceAtLeast(35)
        nativeCanvas.drawLine(sideSafe, topSafe, canvasWidth - sideSafe, topSafe, gridPaint)
        nativeCanvas.drawLine(sideSafe, bottomSafe, canvasWidth - sideSafe, bottomSafe, gridPaint)
        nativeCanvas.drawLine(sideSafe, topSafe, sideSafe, bottomSafe, gridPaint)
        nativeCanvas.drawLine(canvasWidth - sideSafe, topSafe, canvasWidth - sideSafe, bottomSafe, gridPaint)
        gridPaint.alpha = prevAlpha
    }

    fun drawSnapGuides(
        nativeCanvas: Canvas,
        canvasWidth: Float,
        canvasHeight: Float,
        localNormX: Float,
        localNormY: Float,
        guidePaint: Paint,
        otherLayers: List<TextLayer> = emptyList()
    ) {
        if (abs(localNormX) < 0.006f) {
            nativeCanvas.drawLine(canvasWidth / 2f, 0f, canvasWidth / 2f, canvasHeight, guidePaint)
        }
        if (abs(localNormY) < 0.006f) {
            nativeCanvas.drawLine(0f, canvasHeight / 2f, canvasWidth, canvasHeight / 2f, guidePaint)
        }
        // Layer-to-layer center snapping guides
        otherLayers.forEach { other ->
            if (!other.isVisible) return@forEach
            if (abs(localNormX - other.normOffsetX) < 0.010f) {
                val x = canvasWidth / 2f + canvasWidth * other.normOffsetX
                nativeCanvas.drawLine(x, 0f, x, canvasHeight, guidePaint)
            }
            if (abs(localNormY - other.normOffsetY) < 0.010f) {
                val y = canvasHeight / 2f + canvasHeight * other.normOffsetY
                nativeCanvas.drawLine(0f, y, canvasWidth, y, guidePaint)
            }
        }
    }
}

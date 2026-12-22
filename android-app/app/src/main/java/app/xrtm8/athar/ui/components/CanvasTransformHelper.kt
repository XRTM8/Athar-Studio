package app.xrtm8.athar.ui.components

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

data class CanvasTransformResult(
    val normX: Float,
    val normY: Float,
    val scale: Float,
    val rotation: Float
)

/**
 * Pure, buttery-smooth transform math with magnetic snapping.
 * Callers must pass RAW (unsnapped) accumulated coordinates into [applyRawStep]
 * and use [snapForDisplay] separately so dragging never gets trapped at 0f!
 */
object CanvasTransformHelper {
    private val CARDINAL_ANGLES = floatArrayOf(-180f, -90f, 0f, 90f, 180f)
    private const val SNAP_POS_THRESHOLD = 0.010f
    private const val SNAP_ANGLE_THRESHOLD = 2.5f

    fun applyTransform(
        pan: Offset,
        zoom: Float,
        rotate: Float,
        canvasW: Float,
        canvasH: Float,
        normX: Float,
        normY: Float,
        scale: Float,
        rotation: Float,
        onSnapHaptic: () -> Unit
    ): CanvasTransformResult {
        val raw = applyRawStep(pan, zoom, rotate, canvasW, canvasH, normX, normY, scale, rotation)
        val snapped = snapForDisplay(raw)
        val posJustSnapped = (snapped.normX == 0f && normX != 0f) || (snapped.normY == 0f && normY != 0f)
        val rotJustSnapped = snapped.rotation != raw.rotation && rotation != snapped.rotation
        if (posJustSnapped || rotJustSnapped) onSnapHaptic()
        return snapped
    }

    fun applyRawStep(
        pan: Offset,
        zoom: Float,
        rotate: Float,
        canvasW: Float,
        canvasH: Float,
        rawNormX: Float,
        rawNormY: Float,
        rawScale: Float,
        rawRotation: Float
    ): CanvasTransformResult {
        val cw = canvasW.coerceAtLeast(10f)
        val ch = canvasH.coerceAtLeast(10f)
        val nx = (rawNormX + pan.x / cw).coerceIn(-1.5f, 1.5f)
        val ny = (rawNormY + pan.y / ch).coerceIn(-1.5f, 1.5f)
        val s = (rawScale * zoom).coerceIn(0.25f, 4.0f)
        var rot = (rawRotation + rotate) % 360f
        if (rot > 180f) rot -= 360f
        if (rot < -180f) rot += 360f
        if (rot == -0f) rot = 0f
        return CanvasTransformResult(nx, ny, s, rot)
    }

    fun snapForDisplay(raw: CanvasTransformResult): CanvasTransformResult {
        val nx = if (abs(raw.normX) < SNAP_POS_THRESHOLD) 0f else raw.normX
        val ny = if (abs(raw.normY) < SNAP_POS_THRESHOLD) 0f else raw.normY
        var rot = raw.rotation
        for (cardinal in CARDINAL_ANGLES) {
            if (abs(rot - cardinal) < SNAP_ANGLE_THRESHOLD) {
                rot = cardinal
                break
            }
        }
        if (rot == -0f) rot = 0f
        return CanvasTransformResult(nx, ny, raw.scale, rot)
    }
}

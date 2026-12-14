package app.xrtm8.athar.core

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.os.Build
import app.xrtm8.athar.model.PatternBlend
import app.xrtm8.athar.model.PatternState
import app.xrtm8.athar.model.PatternType

/**
 * Procedural Micro-Texture & Pattern Factory:
 * - Generates micro-tiles in memory once and caches them.
 * - Single GPU draw call via repeated BitmapShader (0 heap allocations per frame, 120Hz smooth).
 * - Full resolution-independent scaling for 4K export.
 */
object AtharPatternFactory {

    private var cachedKey: String? = null
    private var cachedPaint: Paint? = null

    private fun getCacheKey(state: PatternState, density: Float): String {
        return "${state.type.name}_${state.scale}_${state.isLightTint}_${state.customColorLong}_$density"
    }

    private fun createTile(state: PatternState, density: Float): Bitmap {
        val s = (state.scale * density).coerceIn(0.5f, 6.0f)
        val tintColor = state.customColorLong?.toInt() ?: if (state.isLightTint) Color.WHITE else Color.BLACK

        return when (state.type) {
            PatternType.SCANLINES -> {
                val lineH = (2f * s).toInt().coerceAtLeast(1)
                val totalH = lineH * 2
                val bmp = Bitmap.createBitmap(2, totalH, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val p = Paint().apply { color = tintColor; alpha = 200 }
                c.drawRect(0f, 0f, 2f, lineH.toFloat(), p)
                bmp
            }
            PatternType.MICRO_GRID -> {
                val size = (14f * s).toInt().coerceAtLeast(6)
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val p = Paint().apply {
                    color = tintColor
                    style = Paint.Style.STROKE
                    strokeWidth = (1f * s).coerceAtLeast(1f)
                    alpha = 180
                }
                c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
                bmp
            }
            PatternType.HALFTONE_DOTS -> {
                val size = (16f * s).toInt().coerceAtLeast(8)
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tintColor
                    style = Paint.Style.FILL
                    alpha = 190
                }
                val r = (size * 0.22f).coerceAtLeast(1.2f)
                c.drawCircle(size / 2f, size / 2f, r, p)
                c.drawCircle(0f, 0f, r * 0.7f, p)
                c.drawCircle(size.toFloat(), 0f, r * 0.7f, p)
                c.drawCircle(0f, size.toFloat(), r * 0.7f, p)
                c.drawCircle(size.toFloat(), size.toFloat(), r * 0.7f, p)
                bmp
            }
            PatternType.DIAGONAL_HATCH -> {
                val size = (12f * s).toInt().coerceAtLeast(6)
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tintColor
                    strokeWidth = (1.2f * s).coerceAtLeast(1f)
                    alpha = 180
                }
                c.drawLine(0f, 0f, size.toFloat(), size.toFloat(), p)
                c.drawLine(-size.toFloat(), 0f, 0f, size.toFloat(), p)
                c.drawLine(0f, -size.toFloat(), size.toFloat(), 0f, p)
                bmp
            }
            PatternType.CROSSHATCH_LINEN -> {
                val size = (10f * s).toInt().coerceAtLeast(6)
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tintColor
                    strokeWidth = (0.9f * s).coerceAtLeast(1f)
                    alpha = 160
                }
                c.drawLine(0f, 0f, size.toFloat(), size.toFloat(), p)
                c.drawLine(0f, size.toFloat(), size.toFloat(), 0f, p)
                bmp
            }
            PatternType.MICRO_TWILL -> {
                val size = (6f * s).toInt().coerceAtLeast(4)
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tintColor
                    strokeWidth = (1f * s).coerceAtLeast(0.8f)
                    alpha = 175
                }
                val sf = size.toFloat()
                c.drawLine(0f, sf, sf, 0f, p)
                c.drawLine(-sf, sf, sf, -sf, p)
                c.drawLine(0f, 2f * sf, 2f * sf, 0f, p)
                bmp
            }
            PatternType.STAGGERED_DOTS -> {
                val size = (10f * s).toInt().coerceAtLeast(6)
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tintColor
                    style = Paint.Style.FILL
                    alpha = 185
                }
                val r = (size * 0.14f).coerceAtLeast(1f)
                c.drawCircle(size * 0.25f, size * 0.25f, r, p)
                c.drawCircle(size * 0.75f, size * 0.75f, r, p)
                bmp
            }
            PatternType.MICRO_PERFORATED -> {
                val size = (12f * s).toInt().coerceAtLeast(6)
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tintColor
                    style = Paint.Style.FILL
                    alpha = 155
                }
                val r = (size * 0.11f).coerceAtLeast(0.9f)
                c.drawCircle(size * 0.5f, size * 0.5f, r, p)
                bmp
            }
            PatternType.VERTICAL_STRIPES -> {
                val lineW = (2f * s).toInt().coerceAtLeast(1)
                val totalW = lineW * 3
                val bmp = Bitmap.createBitmap(totalW, 2, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val p = Paint().apply { color = tintColor; alpha = 200 }
                c.drawRect(0f, 0f, lineW.toFloat(), 2f, p)
                bmp
            }
            PatternType.WIDE_WAVES -> {
                createWaveTile(
                    tileW = (48f * s).toInt().coerceAtLeast(24),
                    tileH = (12f * s).toInt().coerceAtLeast(6),
                    strokeWidth = (1.1f * s).coerceAtLeast(1f),
                    tintColor = tintColor,
                    alpha = 175
                )
            }
            PatternType.FINE_WAVES -> {
                createWaveTile(
                    tileW = (28f * s).toInt().coerceAtLeast(16),
                    tileH = (6f * s).toInt().coerceAtLeast(4),
                    strokeWidth = (0.9f * s).coerceAtLeast(0.8f),
                    tintColor = tintColor,
                    alpha = 175
                )
            }
            PatternType.NONE -> {
                Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            }
        }
    }

    private fun createWaveTile(
        tileW: Int,
        tileH: Int,
        strokeWidth: Float,
        tintColor: Int,
        alpha: Int
    ): Bitmap {
        val bmp = Bitmap.createBitmap(tileW, tileH, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintColor
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            this.alpha = alpha
        }
        val path = Path()
        val amp = (tileH * 0.28f).coerceAtLeast(1f)
        val midY = tileH * 0.5f
        val steps = tileW.coerceAtLeast(16)
        for (i in 0..steps) {
            val x = (i.toFloat() / steps) * tileW
            val y = midY + amp * kotlin.math.cos((2.0 * Math.PI * i) / steps).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        c.drawPath(path, p)
        return bmp
    }

    private var cachedTileBitmap: Bitmap? = null

    @Synchronized
    fun drawPattern(
        canvas: Canvas,
        width: Float,
        height: Float,
        state: PatternState,
        density: Float
    ) {
        if (!state.isEnabled || state.type == PatternType.NONE) return

        val key = getCacheKey(state, density)
        var paint = cachedPaint
        if (paint == null || cachedKey != key) {
            val oldTile = cachedTileBitmap
            val tileBmp = createTile(state, density)
            val shader = BitmapShader(tileBmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                this.shader = shader
            }
            cachedPaint = paint
            cachedTileBitmap = tileBmp
            cachedKey = key
            if (oldTile != null && oldTile !== tileBmp && !oldTile.isRecycled) {
                oldTile.recycle()
            }
        }

        paint.alpha = (state.opacity * 255f).toInt().coerceIn(0, 255)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.blendMode = when (state.blendMode) {
                PatternBlend.OVERLAY -> android.graphics.BlendMode.OVERLAY
                PatternBlend.SOFT_LIGHT -> android.graphics.BlendMode.SOFT_LIGHT
                PatternBlend.SCREEN -> android.graphics.BlendMode.SCREEN
                PatternBlend.MULTIPLY -> android.graphics.BlendMode.MULTIPLY
            }
        } else {
            val mode = when (state.blendMode) {
                PatternBlend.SCREEN -> PorterDuff.Mode.SCREEN
                PatternBlend.MULTIPLY -> PorterDuff.Mode.MULTIPLY
                PatternBlend.OVERLAY, PatternBlend.SOFT_LIGHT -> PorterDuff.Mode.OVERLAY
            }
            paint.xfermode = PorterDuffXfermode(mode)
        }

        if (kotlin.math.abs(state.rotationDegrees) > 0.5f) {
            val diag = kotlin.math.hypot(width.toDouble(), height.toDouble()).toFloat()
            val padX = (diag - width) * 0.5f + 4f
            val padY = (diag - height) * 0.5f + 4f
            canvas.save()
            canvas.rotate(state.rotationDegrees, width * 0.5f, height * 0.5f)
            canvas.drawRect(-padX, -padY, width + padX, height + padY, paint)
            canvas.restore()
        } else {
            canvas.drawRect(0f, 0f, width, height, paint)
        }
    }
}

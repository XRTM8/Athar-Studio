package app.xrtm8.athar.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import app.xrtm8.athar.core.AtharBackgroundPipeline
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.ExportResolution
import app.xrtm8.athar.model.TextLayer
import app.xrtm8.athar.project.ExportImageFormat
import app.xrtm8.athar.ui.canvas.CanvasLayerTextRenderer
import app.xrtm8.athar.ui.components.CanvasPaintPool
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * High-performance export engine for Athar Studio.
 * Renders vector Skia typography at 1080p, 2K, and 4K resolutions with exact
 * shader gradients, multi-layer compositions, 2D blur shadows, photo backgrounds with framing,
 * film simulation ColorMatrix, directional gradient scrim, frosted glass backdrop cards,
 * and transparent sticker cropping.
 */
object AtharExportManager {

    private const val MAX_EXPORT_PIXELS = 17_000_000L
    private const val MAX_EXPORT_EDGE_PX = 4320

    internal fun computeBoundedDimensions(requestedWidth: Int, aspectRatio: Float): Pair<Int, Int> {
        val safeRatio = aspectRatio.coerceIn(0.25f, 4.0f)
        var w = requestedWidth.coerceIn(360, MAX_EXPORT_EDGE_PX)
        var h = (w / safeRatio).toInt().coerceAtLeast(360)
        if (h > MAX_EXPORT_EDGE_PX) {
            h = MAX_EXPORT_EDGE_PX
            w = (h * safeRatio).toInt().coerceAtLeast(360)
        }
        val pixels = w.toLong() * h.toLong()
        if (pixels > MAX_EXPORT_PIXELS) {
            val scale = kotlin.math.sqrt(MAX_EXPORT_PIXELS.toDouble() / pixels.toDouble())
            w = (w * scale).toInt().coerceAtLeast(360)
            h = (h * scale).toInt().coerceAtLeast(360)
        }
        return w to h
    }

    suspend fun exportDesign(
        context: Context,
        state: CanvasState,
        resolution: ExportResolution = ExportResolution.HD_1080P,
        isTransparent: Boolean = false,
        isStickerTrimmed: Boolean = true,
        onShareRequested: Boolean = false,
        format: ExportImageFormat = ExportImageFormat.JPEG,
        quality: Int = 98,
        customWidthPx: Int? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val requestedWidth = (customWidthPx ?: resolution.width).coerceIn(360, MAX_EXPORT_EDGE_PX)
            val ratio = state.aspectRatio.ratio ?: (9f / 16f)
            val (width, height) = computeBoundedDimensions(requestedWidth, ratio)
            val effectiveTransparent = isTransparent || state.isTransparentBg
            val effectiveFormat = if (effectiveTransparent && format == ExportImageFormat.JPEG) ExportImageFormat.PNG else format
            val bitmap = renderDesign(context, state, width, effectiveTransparent)

            val finalBitmap = if (effectiveTransparent && isStickerTrimmed) {
                val padding = (48f * (width / 1080f)).toInt()
                val cropped = cropTransparentBitmap(bitmap, paddingPx = padding)
                if (cropped != bitmap) {
                    bitmap.recycle()
                }
                cropped
            } else {
                bitmap
            }

            val filename = "Athar_${System.currentTimeMillis()}.${effectiveFormat.ext}"
            val safeQuality = quality.coerceIn(50, 100)

            try {
                if (onShareRequested) {
                    val shareFile = writeBitmapToShareCache(context, finalBitmap, filename, effectiveFormat, safeQuality)
                    saveFileToMediaStore(context, shareFile, filename, effectiveFormat)
                    shareCachedFile(context, shareFile, effectiveFormat)
                } else {
                    saveToMediaStore(context, finalBitmap, filename, effectiveFormat, safeQuality)
                }
            } finally {
                finalBitmap.recycle()
            }

            val successMsg = if (effectiveTransparent && isStickerTrimmed) {
                "تم تصدير الملصق الشفاف بنجاح (${effectiveFormat.label})"
            } else {
                "تم حفظ التصميم في المعرض بنجاح (${width}×${height} • ${effectiveFormat.label})"
            }

            Result.success(successMsg)
        } catch (oom: OutOfMemoryError) {
            Result.failure(Exception("الذاكرة غير كافية لهذه الدقة، جرّب دقة أقل (2K أو 1080p)", oom))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportPdf(
        context: Context,
        state: CanvasState,
        onShareRequested: Boolean = false
    ): Result<String> = AtharPdfExporter.exportPdf(context, state, onShareRequested)

    suspend fun exportSvg(
        context: Context,
        state: CanvasState,
        onShareRequested: Boolean = false
    ): Result<String> = AtharSvgExporter.exportSvg(context, state, onShareRequested)

    internal fun renderDesign(context: Context, state: CanvasState, width: Int, transparent: Boolean): Bitmap {
        val ratio = state.aspectRatio.ratio ?: (9f / 16f)
        val (boundedW, boundedH) = computeBoundedDimensions(width, ratio)
        val bitmap = Bitmap.createBitmap(boundedW, boundedH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            if (!transparent) drawBackground(context, canvas, state, boundedW, boundedH)
            drawLayers(context, canvas, state.layers, boundedW, boundedH)
            return bitmap
        } catch (e: Throwable) {
            bitmap.recycle()
            throw e
        }
    }

    internal fun drawBackground(context: Context, canvas: Canvas, state: CanvasState, width: Int, height: Int) {
        AtharBackgroundPipeline.renderSoftwareBackground(context, canvas, state, width, height)
    }

    internal fun drawLayers(context: Context, canvas: Canvas, layers: List<TextLayer>, width: Int, height: Int) {
        val density = width / 380f
        val paints = CanvasPaintPool(density)
        for (layer in layers) {
            CanvasLayerTextRenderer.renderTextLayer(
                nativeCanvas = canvas, context = context, layer = layer,
                isCurrentActive = false, isFramingMode = false,
                layerNormX = layer.normOffsetX, layerNormY = layer.normOffsetY,
                layerScale = layer.scaleFactor, layerRotation = layer.rotationAngle,
                canvasWidth = width.toFloat(), canvasHeight = height.toFloat(), density = density,
                paints = paints
            )
        }
    }

    private fun cropTransparentBitmap(src: Bitmap, paddingPx: Int): Bitmap {
        val width = src.width
        val height = src.height

        val chunkHeight = 64.coerceAtMost(height)
        val chunkPixels = IntArray(width * chunkHeight)
        var left = width
        var right = -1
        var top = height
        var bottom = -1

        var yStart = 0
        while (yStart < height) {
            val rows = (height - yStart).coerceAtMost(chunkHeight)
            src.getPixels(chunkPixels, 0, width, 0, yStart, width, rows)
            for (r in 0 until rows) {
                val rowOffset = r * width
                var first = -1
                var last = -1
                for (x in 0 until width) {
                    if ((chunkPixels[rowOffset + x] ushr 24) != 0) {
                        first = x
                        break
                    }
                }
                if (first < 0) continue
                for (x in (width - 1) downTo first) {
                    if ((chunkPixels[rowOffset + x] ushr 24) != 0) {
                        last = x
                        break
                    }
                }
                val y = yStart + r
                if (first < left) left = first
                if (last > right) right = last
                if (y < top) top = y
                bottom = y
            }
            yStart += rows
        }
        if (right < 0) return src

        val minX = (left - paddingPx).coerceAtLeast(0)
        val minY = (top - paddingPx).coerceAtLeast(0)
        val maxX = (right + paddingPx).coerceAtMost(width - 1)
        val maxY = (bottom + paddingPx).coerceAtMost(height - 1)

        val cropW = maxX - minX + 1
        val cropH = maxY - minY + 1

        return Bitmap.createBitmap(src, minX, minY, cropW, cropH)
    }

    private fun resolveCompressFormat(format: ExportImageFormat, quality: Int): Bitmap.CompressFormat {
        return when (format) {
            ExportImageFormat.PNG -> Bitmap.CompressFormat.PNG
            ExportImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
            ExportImageFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (quality >= 100) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
        }
    }

    private fun saveToMediaStore(context: Context, bitmap: Bitmap, filename: String, exportFormat: ExportImageFormat, quality: Int) {
        val format = resolveCompressFormat(exportFormat, quality)
        val mime = exportFormat.mime

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Athar")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Failed to create MediaStore entry")

        try {
            val output = checkNotNull(context.contentResolver.openOutputStream(uri)) { "تعذر فتح ملف الصورة" }
            output.use { check(bitmap.compress(format, quality, it)) { "تعذرت كتابة الصورة" } }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                check(context.contentResolver.update(uri, values, null, null) == 1) { "تعذر إتمام الحفظ في المعرض" }
            }
        } catch (e: Exception) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            throw e
        }
    }

    private fun saveFileToMediaStore(context: Context, sourceFile: File, filename: String, exportFormat: ExportImageFormat) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, exportFormat.mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Athar")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Failed to create MediaStore entry")

        try {
            val output = checkNotNull(context.contentResolver.openOutputStream(uri)) { "تعذر فتح ملف الصورة" }
            output.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                check(context.contentResolver.update(uri, values, null, null) == 1) { "تعذر إتمام الحفظ في المعرض" }
            }
        } catch (e: Exception) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            throw e
        }
    }

    private fun writeBitmapToShareCache(context: Context, bitmap: Bitmap, filename: String, exportFormat: ExportImageFormat, quality: Int): File {
        val cacheDir = File(context.cacheDir, "exports").apply {
            mkdirs()
            val cutoff = System.currentTimeMillis() - 3_600_000L
            listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
        }
        val shareFile = File(cacheDir, filename)
        val format = resolveCompressFormat(exportFormat, quality)

        FileOutputStream(shareFile).use { out ->
            check(bitmap.compress(format, quality, out)) { "تعذرت كتابة الصورة" }
        }
        return shareFile
    }

    private fun shareCachedFile(context: Context, shareFile: File, exportFormat: ExportImageFormat) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = exportFormat.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        val chooser = Intent.createChooser(intent, "مشاركة التصميم من أثر")
        chooser.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(chooser)
    }
}

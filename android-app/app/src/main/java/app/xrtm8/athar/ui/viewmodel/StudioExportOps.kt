package app.xrtm8.athar.ui.viewmodel

import android.content.Context
import app.xrtm8.athar.export.AtharExportManager
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.ExportResolution
import app.xrtm8.athar.project.AtharAppSettings

/**
 * Encapsulates raster, PDF, and SVG export execution for [AtharStudioViewModel].
 */
internal object StudioExportOps {

    suspend fun exportRaster(
        context: Context,
        state: CanvasState,
        resolution: ExportResolution,
        isTransparent: Boolean,
        isStickerTrimmed: Boolean,
        onShareRequested: Boolean
    ): String {
        val appContext = context.applicationContext
        val prefs = AtharAppSettings.load(appContext)
        val result = AtharExportManager.exportDesign(
            context = appContext,
            state = state,
            resolution = resolution,
            isTransparent = isTransparent,
            isStickerTrimmed = isStickerTrimmed,
            onShareRequested = onShareRequested,
            format = prefs.defaultFormat,
            quality = prefs.defaultQuality
        )
        return if (result.isSuccess) {
            result.getOrNull() ?: "تم التصدير بنجاح"
        } else {
            "فشل التصدير: ${result.exceptionOrNull()?.message}"
        }
    }

    suspend fun exportPdf(
        context: Context,
        state: CanvasState,
        onShareRequested: Boolean
    ): String {
        val appContext = context.applicationContext
        val result = AtharExportManager.exportPdf(appContext, state, onShareRequested)
        return if (result.isSuccess) {
            result.getOrNull() ?: "تم تصدير PDF بنجاح"
        } else {
            "فشل تصدير PDF: ${result.exceptionOrNull()?.message}"
        }
    }

    suspend fun exportSvg(
        context: Context,
        state: CanvasState,
        onShareRequested: Boolean
    ): String {
        val appContext = context.applicationContext
        val result = AtharExportManager.exportSvg(appContext, state, onShareRequested)
        return if (result.isSuccess) {
            result.getOrNull() ?: "تم تصدير SVG بنجاح"
        } else {
            "فشل تصدير SVG: ${result.exceptionOrNull()?.message}"
        }
    }
}

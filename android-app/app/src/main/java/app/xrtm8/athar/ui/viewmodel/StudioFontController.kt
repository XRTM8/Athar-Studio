package app.xrtm8.athar.ui.viewmodel

import android.content.Context
import android.net.Uri
import app.xrtm8.athar.core.AtharPaletteExtractor
import app.xrtm8.athar.model.CustomFont
import app.xrtm8.athar.typography.AtharFontManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Owns custom font listing/import/deletion and background palette extraction.
 */
class StudioFontController(private val scope: CoroutineScope) {

    private val _customFonts = MutableStateFlow<List<CustomFont>>(emptyList())
    val customFonts: StateFlow<List<CustomFont>> = _customFonts.asStateFlow()

    private val _extractedPalette = MutableStateFlow<AtharPaletteExtractor.ExtractedPalette?>(null)
    val extractedPalette: StateFlow<AtharPaletteExtractor.ExtractedPalette?> = _extractedPalette.asStateFlow()

    fun clearPalette() {
        _extractedPalette.value = null
    }

    private var paletteExtractionJob: kotlinx.coroutines.Job? = null

    fun loadExtractedPalette(context: Context, imageUri: Uri?, isStillCurrent: () -> Boolean = { true }) {
        val uri = imageUri ?: run {
            _extractedPalette.value = null
            return
        }
        val appContext = context.applicationContext
        paletteExtractionJob?.cancel()
        paletteExtractionJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }
                val bmp = appContext.contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, opts)
                } ?: return@launch
                val palette = try {
                    AtharPaletteExtractor.extractPalette(bmp)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
                withContext(Dispatchers.Main) {
                    if (isStillCurrent()) {
                        _extractedPalette.value = palette
                    }
                }
            }
        }
    }

    fun loadCustomFonts(context: Context) {
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            _customFonts.value = AtharFontManager.listCustomFonts(appContext)
        }
    }

    fun importCustomFont(
        context: Context,
        uri: Uri,
        onImported: (CustomFont) -> Unit,
        onError: (String) -> Unit
    ) {
        val appContext = context.applicationContext
        scope.launch {
            val font = withContext(Dispatchers.IO) { AtharFontManager.importFontFromUri(appContext, uri) }
            if (font != null) {
                _customFonts.value = withContext(Dispatchers.IO) { AtharFontManager.listCustomFonts(appContext) }
                onImported(font)
            } else {
                onError("تعذر استيراد الخط، تأكد من صحة الملف (.ttf / .otf)")
            }
        }
    }

    fun deleteCustomFont(
        context: Context,
        fontId: String,
        onDeleted: () -> Unit
    ) {
        val appContext = context.applicationContext
        scope.launch {
            val success = withContext(Dispatchers.IO) { AtharFontManager.deleteCustomFont(appContext, fontId) }
            if (success) {
                _customFonts.value = withContext(Dispatchers.IO) { AtharFontManager.listCustomFonts(appContext) }
                onDeleted()
            }
        }
    }
}

package app.xrtm8.athar.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.xrtm8.athar.core.AtharPaletteExtractor
import app.xrtm8.athar.export.AtharExportManager
import app.xrtm8.athar.model.*
import app.xrtm8.athar.project.AtharAppPreferences
import app.xrtm8.athar.project.AtharAppSettings
import app.xrtm8.athar.project.AtharProjectManager
import app.xrtm8.athar.project.AtharProjectMeta
import app.xrtm8.athar.typography.AtharFontManager
import app.xrtm8.athar.typography.RichTextSpanMapper
import app.xrtm8.athar.ui.viewmodel.StudioEffectsCollageOps
import app.xrtm8.athar.ui.viewmodel.StudioHistoryController
import app.xrtm8.athar.ui.viewmodel.StudioLayerTypographyOps
import app.xrtm8.athar.ui.viewmodel.StudioLayerTypographyOps.withKashida
import app.xrtm8.athar.ui.viewmodel.StudioUiEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Orchestrating ViewModel for Athar Studio.
 * Delegates history/undo state to [StudioHistoryController], typography/layer mutations
 * to [StudioLayerTypographyOps], and background/collage mutations to [StudioEffectsCollageOps].
 */
class AtharStudioViewModel : ViewModel() {

    private val history = StudioHistoryController()
    val canvasState: StateFlow<CanvasState> = history.canvasState
    val canUndo: StateFlow<Boolean> = history.canUndo
    val canRedo: StateFlow<Boolean> = history.canRedo

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _isLoadingProject = MutableStateFlow(false)
    val isLoadingProject: StateFlow<Boolean> = _isLoadingProject.asStateFlow()

    private val _hasRecoveryDraft = MutableStateFlow(false)
    val hasRecoveryDraft: StateFlow<Boolean> = _hasRecoveryDraft.asStateFlow()

    fun checkRecoveryDraft(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            _hasRecoveryDraft.value = app.xrtm8.athar.project.AtharSessionRecovery.hasDraft(context)
        }
    }

    fun persistRecoveryDraft(context: Context) {
        val appContext = context.applicationContext
        val state = history.current()
        val hasContent = state.layers.any { it.displayText.isNotBlank() || it.shapeConfig.isShape } ||
            state.backgroundImageUri != null ||
            state.collageState.cells.any { it.imageUri != null }
        if (!hasContent || !history.isDirty) return
        viewModelScope.launch {
            projectIoMutex.withLock {
                app.xrtm8.athar.project.AtharSessionRecovery.saveDraft(appContext, state, currentProjectId)
            }
        }
    }

    fun restoreRecoveryDraft(context: Context, onRestored: () -> Unit = {}) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isLoadingProject.value = true
            try {
                projectIoMutex.withLock {
                    val recovered = app.xrtm8.athar.project.AtharSessionRecovery.loadDraft(appContext)
                    if (recovered != null) {
                        currentProjectId = recovered.projectId
                        _extractedPalette.value = null
                        history.resetSession(recovered.state)
                        if (recovered.state.backgroundImageUri != null) loadExtractedPalette(appContext)
                        withContext(Dispatchers.IO) {
                            app.xrtm8.athar.project.AtharSessionRecovery.clearDraft(appContext)
                        }
                        _hasRecoveryDraft.value = false
                        _exportMessage.value = "تمت استعادة الجلسة السابقة"
                        onRestored()
                    } else {
                        _hasRecoveryDraft.value = false
                    }
                }
            } finally {
                _isLoadingProject.value = false
            }
        }
    }

    fun dismissRecoveryDraft(context: Context) {
        _hasRecoveryDraft.value = false
        viewModelScope.launch(Dispatchers.IO) {
            app.xrtm8.athar.project.AtharSessionRecovery.clearDraft(context)
        }
    }

    private val _exportMessage = MutableStateFlow<String?>(null)
    val exportMessage: StateFlow<String?> = _exportMessage.asStateFlow()

    private val _projectsList = MutableStateFlow<List<AtharProjectMeta>>(emptyList())
    val projectsList: StateFlow<List<AtharProjectMeta>> = _projectsList.asStateFlow()

    private val _extractedPalette = MutableStateFlow<AtharPaletteExtractor.ExtractedPalette?>(null)
    val extractedPalette: StateFlow<AtharPaletteExtractor.ExtractedPalette?> = _extractedPalette.asStateFlow()

    private val _isAmoledWhite = MutableStateFlow(false)
    val isAmoledWhite: StateFlow<Boolean> = _isAmoledWhite.asStateFlow()

    private val _appPrefs = MutableStateFlow(AtharAppPreferences())
    val appPrefs: StateFlow<AtharAppPreferences> = _appPrefs.asStateFlow()

    private val projectIoMutex = Mutex()

    private val _customFonts = MutableStateFlow<List<CustomFont>>(emptyList())
    val customFonts: StateFlow<List<CustomFont>> = _customFonts.asStateFlow()

    private var copiedLayerStyle: TextLayer? = null
    private val _hasCopiedStyle = MutableStateFlow(false)
    val hasCopiedStyle: StateFlow<Boolean> = _hasCopiedStyle.asStateFlow()

    private val _uiEvents = MutableSharedFlow<StudioUiEvent>(extraBufferCapacity = 8)
    val uiEvents: SharedFlow<StudioUiEvent> = _uiEvents.asSharedFlow()

    @Volatile
    var currentProjectId: String? = null
        private set

    private var initialProjectOpened = false

    fun hasUnsavedChanges(): Boolean = history.isDirty

    fun initTheme(context: Context) {
        runCatching {
            val sp = context.getSharedPreferences("athar_prefs", Context.MODE_PRIVATE)
            _isAmoledWhite.value = sp.getBoolean("pref_amoled_white", false)
            _appPrefs.value = AtharAppSettings.load(context)
        }
    }

    fun refreshPreferences(context: Context) {
        runCatching { _appPrefs.value = AtharAppSettings.load(context) }
    }

    fun toggleAmoledWhite(context: Context) {
        val next = !_isAmoledWhite.value
        _isAmoledWhite.value = next
        runCatching {
            context.getSharedPreferences("athar_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("pref_amoled_white", next).apply()
        }
    }

    fun commitHistoryCheckpoint() = history.commitCheckpoint()
    fun undo() = history.undo()
    fun redo() = history.redo()

    // ==========================================
    // Layers & Typography
    // ==========================================

    fun addTextLayer(initialText: String = "نص جديد") =
        history.pushHistory(StudioLayerTypographyOps.addLayer(history.current(), initialText))

    fun duplicateActiveLayer() =
        history.pushHistory(StudioLayerTypographyOps.duplicateActiveLayer(history.current()))

    fun removeActiveLayer() =
        history.pushHistory(StudioLayerTypographyOps.removeActiveLayer(history.current()))

    fun moveActiveLayerUp() =
        StudioLayerTypographyOps.moveLayer(history.current(), 1)?.let { history.pushHistory(it) }

    fun moveActiveLayerDown() =
        StudioLayerTypographyOps.moveLayer(history.current(), -1)?.let { history.pushHistory(it) }

    fun selectLayer(layerId: String) {
        if (history.current().activeLayerId != layerId) {
            history.updateState(markDirty = false) { it.copy(activeLayerId = layerId) }
        }
    }

    fun toggleLayerVisibility(layerId: String = history.current().activeLayer.id) {
        val cur = history.current()
        val updated = cur.layers.map { if (it.id == layerId) it.copy(isVisible = !it.isVisible) else it }
        if (updated != cur.layers) history.pushHistory(cur.copy(layers = updated))
    }

    fun renameLayer(layerId: String, newName: String) {
        val clean = newName.trim().take(24).ifBlank { return }
        val cur = history.current()
        val updated = cur.layers.map { if (it.id == layerId) it.copy(name = clean) else it }
        if (updated != cur.layers) history.pushHistory(cur.copy(layers = updated))
    }

    private var kashidaRefreshJob: kotlinx.coroutines.Job? = null

    private fun TextLayer.withTypographyRefresh(context: Context?): TextLayer =
        if (paragraphBalanceMode != ParagraphBalanceMode.NONE || stretchLevel > 0) withKashida(context) else this

    private fun updateSliderLayerWithAsyncLongTextRefresh(
        context: Context?,
        transform: (TextLayer) -> TextLayer
    ) {
        val appContext = context?.applicationContext
        val currentLayer = history.current().activeLayer
        val previewTransformed = transform(currentLayer)
        val needsShaping = previewTransformed.paragraphBalanceMode != ParagraphBalanceMode.NONE ||
            previewTransformed.stretchLevel > 0
        if (currentLayer.rawText.length <= 160 || !needsShaping) {
            history.updateActiveLayer { transform(it).withTypographyRefresh(appContext) }
            return
        }
        history.updateActiveLayer { transform(it) }
        val targetLayerId = currentLayer.id
        kashidaRefreshJob?.cancel()
        kashidaRefreshJob = viewModelScope.launch {
            kotlinx.coroutines.delay(70L)
            val latest = history.current().layers.find { it.id == targetLayerId } ?: return@launch
            val shaped = withContext(Dispatchers.Default) { latest.withTypographyRefresh(appContext) }
            if (shaped.displayText != latest.displayText) {
                history.updateState(markDirty = false) { st ->
                    st.copy(layers = st.layers.map { l ->
                        if (l.id == targetLayerId &&
                            l.rawText == latest.rawText &&
                            l.stretchLevel == latest.stretchLevel &&
                            l.fontSize == latest.fontSize &&
                            l.letterSpacing == latest.letterSpacing &&
                            l.boxWidthRatio == latest.boxWidthRatio &&
                            l.paragraphBalanceMode == latest.paragraphBalanceMode
                        ) {
                            l.copy(displayText = shaped.displayText)
                        } else l
                    })
                }
            }
        }
    }

    fun setText(newText: String, context: Context? = null) {
        if (newText == history.current().rawText) return
        history.pushActiveLayerHistory { layer ->
            val adjusted = RichTextSpanMapper.adjustSpansOnTextEdit(layer.rawText, newText, layer.textSpans)
            layer.copy(rawText = newText, textSpans = adjusted).withKashida(context)
        }
    }

    fun setTextWithSpans(newText: String, spans: List<TextSpanStyle>, context: Context? = null) {
        history.pushActiveLayerHistory { layer ->
            layer.copy(rawText = newText, textSpans = spans).withKashida(context)
        }
    }

    fun setTextSpans(spans: List<TextSpanStyle>) {
        history.pushActiveLayerHistory { it.copy(textSpans = spans) }
    }

    fun setCustomGradient(gradient: CustomGradientState) {
        history.markSliderChange()
        history.updateActiveLayer {
            it.copy(
                customGradient = gradient,
                customTextColorLong = if (gradient.isEnabled) null else it.customTextColorLong
            )
        }
    }

    fun setOuterGlowRadius(radius: Float) {
        history.markSliderChange()
        history.updateActiveLayer { it.copy(outerGlowRadius = radius.coerceIn(0f, 60f)) }
    }

    fun setOuterGlowColor(colorLong: Long) =
        history.pushActiveLayerHistory { it.copy(outerGlowColorLong = colorLong) }

    fun addShapeLayer(type: ShapeType) {
        val defaults = when (type) {
            ShapeType.DIVIDER_H -> ShapeLayerConfig(type = type, widthRatio = 0.55f, heightRatio = 0.02f, strokeWidth = 2f)
            ShapeType.DIVIDER_V -> ShapeLayerConfig(type = type, widthRatio = 0.02f, heightRatio = 0.45f, strokeWidth = 2f)
            ShapeType.CIRCLE -> ShapeLayerConfig(type = type, widthRatio = 0.35f, heightRatio = 0.35f)
            ShapeType.FRAME -> ShapeLayerConfig(type = type, widthRatio = 0.85f, heightRatio = 0.85f, isFilled = false, isStroked = true, strokeWidth = 2f)
            else -> ShapeLayerConfig(type = type, widthRatio = 0.50f, heightRatio = 0.14f, cornerRadius = 12f)
        }
        val shapeLayer = TextLayer(
            id = java.util.UUID.randomUUID().toString(),
            name = type.labelAr,
            shapeConfig = defaults
        )
        val cur = history.current()
        history.pushHistory(cur.copy(layers = cur.layers + shapeLayer, activeLayerId = shapeLayer.id))
    }

    fun updateActiveShape(config: ShapeLayerConfig) {
        history.markSliderChange()
        history.updateActiveLayer { it.copy(shapeConfig = config) }
    }

    fun setStretchLevel(newLevel: Int, context: Context? = null) {
        val level = newLevel.coerceIn(0, 8)
        if (level == history.current().stretchLevel &&
            (level != 0 || history.current().activeLayer.paragraphBalanceMode == ParagraphBalanceMode.NONE)
        ) return
        history.markSliderChange()
        updateSliderLayerWithAsyncLongTextRefresh(context) {
            val nextBalance = if (level == 0) ParagraphBalanceMode.NONE else it.paragraphBalanceMode
            it.copy(stretchLevel = level, paragraphBalanceMode = nextBalance)
        }
    }

    fun setKashidaMode(mode: KashidaMode, context: Context? = null) {
        if (mode != history.current().kashidaMode) {
            history.pushActiveLayerHistory { it.copy(kashidaMode = mode).withKashida(context) }
        }
    }

    fun setKashidaTargetIndex(targetIndex: Int, context: Context? = null) =
        history.pushActiveLayerHistory { it.copy(kashidaTargetIndex = targetIndex, kashidaMode = KashidaMode.CUSTOM).withKashida(context) }

    fun justifyActiveLayerLines(context: Context) {
        val active = history.current().activeLayer
        val nextMode = if (active.paragraphBalanceMode == ParagraphBalanceMode.JUSTIFY) {
            ParagraphBalanceMode.NONE
        } else {
            ParagraphBalanceMode.JUSTIFY
        }
        val updated = active.copy(paragraphBalanceMode = nextMode).withKashida(context)
        if (updated.displayText != active.displayText || updated.paragraphBalanceMode != active.paragraphBalanceMode) {
            history.pushActiveLayerHistory { updated }
        }
    }

    fun autoBalanceTypographicBlock(context: Context? = null) {
        val active = history.current().activeLayer
        val nextMode = if (active.paragraphBalanceMode == ParagraphBalanceMode.BALANCE) {
            ParagraphBalanceMode.NONE
        } else {
            ParagraphBalanceMode.BALANCE
        }
        val updated = active.copy(paragraphBalanceMode = nextMode).withKashida(context)
        if (updated.displayText != active.displayText || updated.paragraphBalanceMode != active.paragraphBalanceMode) {
            history.pushActiveLayerHistory { updated }
        }
    }

    fun setEffect(effect: VisualEffect) {
        val mappedPreset = when (effect) {
            VisualEffect.ROYAL_GOLD -> LuxuryGradientPreset.ANDALUSIAN_GOLD
            VisualEffect.LIQUID_CHROME -> LuxuryGradientPreset.TITANIUM_CHROME
            VisualEffect.CYBER_NEON -> LuxuryGradientPreset.CYBER_EMERALD
            VisualEffect.FROSTED_GLASS -> LuxuryGradientPreset.FROSTED_PEARL
            else -> LuxuryGradientPreset.NONE
        }
        val customColor = when (effect) {
            VisualEffect.MINIMAL_LUXURY -> 0xFFFFFFFF
            VisualEffect.CINEMATIC_SHADOW -> 0xFFF2F2F2
            else -> null
        }
        history.pushActiveLayerHistory {
            it.copy(selectedEffect = effect, gradientPreset = mappedPreset, customTextColorLong = customColor)
        }
    }

    fun setFont(font: ArabicFontFamily, context: Context? = null) {
        val defWeight = font.defaultWeight
        history.pushActiveLayerHistory {
            it.copy(selectedFont = font, customFontPath = null, customFontName = null, fontWeight = defWeight, isBold = defWeight >= 700)
                .withTypographyRefresh(context)
        }
    }

    fun setFontWeight(weight: Int, context: Context? = null) {
        val clamped = weight.coerceIn(100, 900)
        history.pushActiveLayerHistory {
            it.copy(fontWeight = clamped, isBold = clamped >= 700).withTypographyRefresh(context)
        }
    }

    fun setCustomColor(colorLong: Long?) = history.pushActiveLayerHistory {
        it.copy(
            customTextColorLong = colorLong,
            gradientPreset = if (colorLong != null) LuxuryGradientPreset.NONE else it.gradientPreset,
            customGradient = if (colorLong != null) it.customGradient.copy(isEnabled = false) else it.customGradient
        )
    }

    fun setStrokeWidth(width: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(strokeWidth = width.coerceIn(0f, 20f)) } }
    fun setStrokeColor(colorLong: Long) = history.pushActiveLayerHistory { it.copy(strokeColorLong = colorLong) }
    fun setShadowRadius(radius: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(shadowRadius = radius.coerceIn(0f, 60f)) } }
    fun setShadowDx(dx: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(shadowDx = dx.coerceIn(-30f, 30f)) } }
    fun setShadowDy(dy: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(shadowDy = dy.coerceIn(-30f, 40f)) } }
    fun setShadowColor(colorLong: Long) = history.pushActiveLayerHistory { it.copy(shadowColorLong = colorLong) }
    fun setLetterSpacing(spacing: Float, context: Context? = null) {
        history.markSliderChange()
        updateSliderLayerWithAsyncLongTextRefresh(context) { it.copy(letterSpacing = spacing.coerceIn(-0.05f, 0.35f)) }
    }
    fun setTextOpacity(opacity: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(textOpacity = opacity.coerceIn(0.1f, 1.0f)) } }
    fun toggleBold(context: Context? = null) = history.pushActiveLayerHistory { it.copy(isBold = !it.isBold).withTypographyRefresh(context) }
    fun toggleItalic() = history.pushActiveLayerHistory { it.copy(isItalic = !it.isItalic) }
    fun toggleUnderline() = history.pushActiveLayerHistory { it.copy(isUnderline = !it.isUnderline) }
    fun toggleLock() = history.pushActiveLayerHistory { it.copy(isLocked = !it.isLocked) }
    fun toggleGridGuides() = history.updateState(markDirty = false) { it.copy(showGridGuides = !it.showGridGuides) }
    private fun normalizeAngle180(angle: Float): Float {
        var a = angle % 360f
        if (a > 180f) a -= 360f
        if (a < -180f) a += 360f
        return if (a == -0f) 0f else a
    }

    fun setRotationAngle(angle: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(rotationAngle = normalizeAngle180(angle)) } }
    fun setScale(scale: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(scaleFactor = scale.coerceIn(0.25f, 4.0f)) } }
    fun setTextAlign(alignment: TextAlignOption) = history.pushActiveLayerHistory { it.copy(textAlign = alignment) }
    fun setLineSpacing(multiplier: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(lineSpacingMultiplier = multiplier.coerceIn(1.0f, 2.5f)) } }
    fun setBoxWidthRatio(ratio: Float, context: Context? = null) {
        history.markSliderChange()
        updateSliderLayerWithAsyncLongTextRefresh(context) { it.copy(boxWidthRatio = ratio.coerceIn(0.30f, 1.0f)) }
    }
    fun setStylisticSet(set: Int) = history.pushActiveLayerHistory { it.copy(stylisticSet = set.coerceIn(0, 20)) }
    fun toggleSwash(enabled: Boolean) = history.pushActiveLayerHistory { it.copy(enableSwash = enabled) }
    fun toggleDiscretionaryLigatures(enabled: Boolean) = history.pushActiveLayerHistory { it.copy(enableDiscretionaryLigatures = enabled) }
    fun setWordSpacing(spacing: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(wordSpacing = spacing.coerceIn(-20f, 60f)) } }
    fun toggleGlassBackdrop(enabled: Boolean) = history.pushActiveLayerHistory { it.copy(enableGlassBackdrop = enabled) }
    fun setGlassBackdropSolidMode(isSolid: Boolean) = history.pushActiveLayerHistory {
        it.copy(
            enableGlassBackdrop = true,
            glassBackdropIsSolid = isSolid,
            glassBackdropBorderWidth = if (isSolid && it.glassBackdropBorderWidth == 1.2f) 0f else it.glassBackdropBorderWidth,
            glassBackdropOpacity = if (isSolid && it.glassBackdropOpacity == 0.65f) 0.90f else it.glassBackdropOpacity
        )
    }
    fun setGlassBackdropOpacity(opacity: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(glassBackdropOpacity = opacity.coerceIn(0.05f, 1.0f)) } }
    fun setGlassBackdropCornerRadius(radius: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(glassBackdropCornerRadius = radius.coerceIn(0f, 48f)) } }
    fun setGlassBackdropPadding(padding: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(glassBackdropPadding = padding.coerceIn(4f, 56f)) } }
    fun setGlassBackdropPaddingV(paddingV: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(glassBackdropPaddingV = paddingV.coerceIn(4f, 56f)) } }
    fun setFontSize(size: Float, context: Context? = null) {
        history.markSliderChange()
        updateSliderLayerWithAsyncLongTextRefresh(context) { it.copy(fontSize = size.coerceIn(6f, 100f)) }
    }
    fun setBlendMode(mode: LayerBlendMode) = history.pushActiveLayerHistory { it.copy(blendMode = mode) }
    fun toggleCurvedText(enabled: Boolean) = history.pushActiveLayerHistory { it.copy(isCurved = enabled) }
    fun setCurveAngle(angle: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(curveAngle = angle.coerceIn(-180f, 180f)) } }
    fun setLuxuryGradient(preset: LuxuryGradientPreset) = history.pushActiveLayerHistory {
        it.copy(
            gradientPreset = preset,
            customTextColorLong = null,
            customGradient = it.customGradient.copy(isEnabled = false)
        )
    }
    fun setGradientAngle(angle: Float) { history.markSliderChange(); history.updateActiveLayer { it.copy(gradientAngle = angle % 360f) } }
    fun setGradientRadial(isRadial: Boolean) = history.pushActiveLayerHistory { it.copy(isRadialGradient = isRadial) }
    fun setHollowText(isHollow: Boolean) = history.pushActiveLayerHistory { it.copy(isHollowText = isHollow) }

    fun setGlassBackdropPreset(preset: GlassBackdropPreset) = history.pushActiveLayerHistory {
        it.copy(
            enableGlassBackdrop = true,
            glassBackdropIsSolid = false,
            glassBackdropColorLong = preset.bgArgb,
            glassBackdropBorderColorLong = preset.strokeArgb,
            glassBackdropOpacity = preset.opacity,
            glassBackdropBorderOpacity = 1.0f
        )
    }
    fun setGlassBackdropColor(colorLong: Long) = history.pushActiveLayerHistory {
        it.copy(enableGlassBackdrop = true, glassBackdropColorLong = colorLong)
    }
    fun setGlassBackdropBorderColor(colorLong: Long) = history.pushActiveLayerHistory {
        it.copy(enableGlassBackdrop = true, glassBackdropBorderColorLong = colorLong)
    }
    fun setGlassBackdropBorderWidth(width: Float) {
        history.markSliderChange()
        history.updateActiveLayer { it.copy(glassBackdropBorderWidth = width.coerceIn(0f, 6f)) }
    }
    fun setGlassBackdropBorderOpacity(opacity: Float) {
        history.markSliderChange()
        history.updateActiveLayer { it.copy(glassBackdropBorderOpacity = opacity.coerceIn(0f, 1f)) }
    }

    fun updateTransform(normX: Float, normY: Float, scale: Float, rotation: Float) {
        history.markSliderChange()
        history.updateActiveLayer {
            it.copy(normOffsetX = normX, normOffsetY = normY, scaleFactor = scale.coerceIn(0.25f, 4.0f), rotationAngle = normalizeAngle180(rotation))
        }
    }

    fun commitTransform(normX: Float, normY: Float, scale: Float, rotation: Float) {
        history.updateActiveLayer {
            it.copy(normOffsetX = normX, normOffsetY = normY, scaleFactor = scale.coerceIn(0.25f, 4.0f), rotationAngle = normalizeAngle180(rotation))
        }
        history.commitCheckpoint()
    }

    fun alignCenter() = history.pushActiveLayerHistory { it.copy(normOffsetX = 0f, normOffsetY = 0f, rotationAngle = 0f) }
    fun alignTop() = history.pushActiveLayerHistory { it.copy(normOffsetX = 0f, normOffsetY = -0.28f, rotationAngle = 0f) }
    fun alignBottom() = history.pushActiveLayerHistory { it.copy(normOffsetX = 0f, normOffsetY = 0.28f, rotationAngle = 0f) }
    fun resetCanvasTransform() = history.pushActiveLayerHistory { it.copy(normOffsetX = 0f, normOffsetY = 0f, scaleFactor = 1.0f, rotationAngle = 0f) }

    fun snapToPosition(normX: Float, normY: Float, textAlign: TextAlignOption? = null) =
        history.pushActiveLayerHistory { it.copy(normOffsetX = normX, normOffsetY = normY, textAlign = textAlign ?: it.textAlign) }

    fun nudgeOffset(deltaNormX: Float, deltaNormY: Float) = history.pushActiveLayerHistory {
        it.copy(normOffsetX = (it.normOffsetX + deltaNormX).coerceIn(-0.45f, 0.45f), normOffsetY = (it.normOffsetY + deltaNormY).coerceIn(-0.45f, 0.45f))
    }

    fun copyActiveLayerStyle() {
        copiedLayerStyle = history.current().activeLayer.copy()
        _hasCopiedStyle.value = true
        _exportMessage.value = "تم نسخ تنسيق الطبقة"
    }

    fun pasteStyleToActiveLayer(context: Context? = null) {
        val style = copiedLayerStyle ?: return
        history.pushActiveLayerHistory { StudioLayerTypographyOps.applyStyle(it, style).withTypographyRefresh(context) }
        _exportMessage.value = "تم تطبيق التنسيق على الطبقة"
    }

    // ==========================================
    // Canvas, Photo, Grading, Effects, Masks, Collage
    // ==========================================

    fun setAspectRatio(ratio: CanvasAspectRatio, autoRefit: Boolean = true) {
        val cur = history.current()
        if (ratio != cur.aspectRatio) {
            history.pushHistory(StudioLayerTypographyOps.refitForAspectRatio(cur, ratio, autoRefit))
        }
    }

    fun setSolidBgColor(colorLong: Long?) = history.pushHistory(history.current().copy(solidBgColorLong = colorLong, isTransparentBg = false))
    fun setBackgroundImageUri(uri: Uri?, context: Context? = null) {
        history.pushHistory(history.current().copy(backgroundImageUri = uri, bgPhotoOffsetX = 0f, bgPhotoOffsetY = 0f, bgPhotoScale = 1.0f))
        if (uri != null && context != null && !app.xrtm8.athar.project.AtharMediaStaging.isInternalPersistentUri(context, uri)) {
            viewModelScope.launch {
                val persisted = app.xrtm8.athar.project.AtharMediaStaging.persistUriIfNeeded(context, uri)
                if (persisted != uri) {
                    history.updateState(markDirty = false) { st ->
                        if (st.backgroundImageUri == uri) st.copy(backgroundImageUri = persisted) else st
                    }
                }
            }
        }
    }
    fun setBackgroundDim(dim: Float) { history.markSliderChange(); history.updateState { it.copy(backgroundDim = dim.coerceIn(0f, 0.95f)) } }
    fun setBackgroundBlur(blur: Float) { history.markSliderChange(); history.updateState { it.copy(backgroundBlur = blur.coerceIn(0f, 35f)) } }
    fun setFlutedGlassState(fluted: FlutedGlassState) {
        history.markSliderChange()
        val sanitized = fluted.copy(
            intensity = fluted.intensity.coerceIn(0f, 1f),
            ribCount = fluted.ribCount.coerceIn(8, 80),
            specular = fluted.specular.coerceIn(0f, 1f),
            coverage = fluted.coverage.coerceIn(0.1f, 1.0f),
            angleDegrees = fluted.angleDegrees.coerceIn(-45f, 90f),
            chromaticDispersion = fluted.chromaticDispersion.coerceIn(0f, 1f),
            edgeSoftness = fluted.edgeSoftness.coerceIn(0f, 1f)
        )
        history.updateState { it.copy(flutedGlassState = sanitized) }
    }

    fun setToneCurveState(tc: ToneCurveState) {
        history.markSliderChange()
        val sanitized = tc.copy(
            blacks = tc.blacks.coerceIn(-0.5f, 0.5f),
            shadows = tc.shadows.coerceIn(-0.5f, 0.5f),
            highlights = tc.highlights.coerceIn(-0.5f, 0.5f),
            whites = tc.whites.coerceIn(-0.5f, 0.5f),
            splitShadowHue = ((tc.splitShadowHue % 360f) + 360f) % 360f,
            splitShadowSat = tc.splitShadowSat.coerceIn(0f, 0.6f),
            splitHighlightHue = ((tc.splitHighlightHue % 360f) + 360f) % 360f,
            splitHighlightSat = tc.splitHighlightSat.coerceIn(0f, 0.6f)
        )
        history.updateState { it.copy(toneCurveState = sanitized) }
    }

    fun resetToneCurve() = history.pushHistory(history.current().copy(toneCurveState = ToneCurveState()))
    fun setBackgroundBrightness(brightness: Float) { history.markSliderChange(); history.updateState { it.copy(backgroundBrightness = brightness.coerceIn(-0.5f, 0.5f)) } }
    fun setBackgroundContrast(contrast: Float) { history.markSliderChange(); history.updateState { it.copy(backgroundContrast = contrast.coerceIn(0.5f, 1.8f)) } }
    fun setBackgroundSaturation(saturation: Float) { history.markSliderChange(); history.updateState { it.copy(backgroundSaturation = saturation.coerceIn(0f, 2.0f)) } }
    fun setBackgroundVignette(vignette: Float) { history.markSliderChange(); history.updateState { it.copy(backgroundVignette = vignette.coerceIn(0f, 1.0f)) } }
    fun setBackgroundHighlights(highlights: Float) { history.markSliderChange(); history.updateState { it.copy(backgroundHighlights = highlights.coerceIn(-1f, 1f)) } }
    fun setBackgroundShadows(shadows: Float) { history.markSliderChange(); history.updateState { it.copy(backgroundShadows = shadows.coerceIn(-1f, 1f)) } }
    fun setBackgroundTemperature(temperature: Float) { history.markSliderChange(); history.updateState { it.copy(backgroundTemperature = temperature.coerceIn(-1f, 1f)) } }
    fun setBackgroundGrayscale(enabled: Boolean) = history.pushHistory(history.current().copy(backgroundGrayscale = enabled))
    fun setTransparentBg(enabled: Boolean) = history.pushHistory(history.current().copy(isTransparentBg = enabled))

    fun setGradientScrimEnabled(enabled: Boolean) = history.pushHistory(history.current().let { it.copy(gradientScrim = it.gradientScrim.copy(isEnabled = enabled)) })
    fun setGradientScrimDirection(direction: CanvasGradientDirection) = history.pushHistory(history.current().let { it.copy(gradientScrim = it.gradientScrim.copy(direction = direction)) })
    fun setGradientScrimColor(colorLong: Long) = history.pushHistory(history.current().let { it.copy(gradientScrim = it.gradientScrim.copy(colorLong = colorLong)) })
    fun setGradientScrimOpacity(opacity: Float) { history.markSliderChange(); history.updateState { it.copy(gradientScrim = it.gradientScrim.copy(opacity = opacity.coerceIn(0f, 1f))) } }
    fun setGradientScrimMidpoint(midpoint: Float) { history.markSliderChange(); history.updateState { it.copy(gradientScrim = it.gradientScrim.copy(midpoint = midpoint.coerceIn(0.1f, 0.9f))) } }

    fun toggleFramingMode(enabled: Boolean) = history.updateState(markDirty = false) { it.copy(isFramingMode = enabled) }
    fun commitPhotoFraming(normX: Float, normY: Float, scale: Float) =
        history.pushHistory(history.current().copy(bgPhotoOffsetX = normX.coerceIn(-1f, 1f), bgPhotoOffsetY = normY.coerceIn(-1f, 1f), bgPhotoScale = scale.coerceIn(1.0f, 4.0f)))
    fun setBgPhotoOffset(normX: Float, normY: Float) { history.markSliderChange(); history.updateState { it.copy(bgPhotoOffsetX = normX.coerceIn(-1f, 1f), bgPhotoOffsetY = normY.coerceIn(-1f, 1f)) } }
    fun setBgPhotoScale(scale: Float) { history.markSliderChange(); history.updateState { it.copy(bgPhotoScale = scale.coerceIn(1.0f, 4.0f)) } }

    fun setFilmPreset(preset: FilmPreset) = history.pushHistory(history.current().copy(filmPreset = preset))
    fun setFilmPresetIntensity(intensity: Float) { history.markSliderChange(); history.updateState { it.copy(filmPresetIntensity = intensity.coerceIn(0f, 1.5f)) } }
    fun setOpticalLensState(lensState: OpticalLensState) {
        history.markSliderChange()
        val sanitized = lensState.copy(
            intensity = lensState.intensity.coerceIn(0f, 1f),
            spread = lensState.spread.coerceIn(0.1f, 1f),
            angleDegrees = ((lensState.angleDegrees % 360f) + 360f) % 360f
        )
        history.updateState { it.copy(opticalLensState = sanitized) }
    }
    fun resetOpticalLens() = history.pushHistory(history.current().copy(opticalLensState = OpticalLensState()))

    fun setColorGradingEnabled(enabled: Boolean) = history.pushHistory(history.current().copy(colorGradingEnabled = enabled))
    fun setColorGradingLift(r: Float, g: Float, b: Float) { history.markSliderChange(); history.updateState { it.copy(liftRed = r.coerceIn(-0.5f, 0.5f), liftGreen = g.coerceIn(-0.5f, 0.5f), liftBlue = b.coerceIn(-0.5f, 0.5f)) } }
    fun setColorGradingGamma(r: Float, g: Float, b: Float) { history.markSliderChange(); history.updateState { it.copy(gammaRed = r.coerceIn(-0.5f, 0.5f), gammaGreen = g.coerceIn(-0.5f, 0.5f), gammaBlue = b.coerceIn(-0.5f, 0.5f)) } }
    fun setColorGradingGain(r: Float, g: Float, b: Float) { history.markSliderChange(); history.updateState { it.copy(gainRed = r.coerceIn(-0.5f, 0.5f), gainGreen = g.coerceIn(-0.5f, 0.5f), gainBlue = b.coerceIn(-0.5f, 0.5f)) } }
    fun resetColorGrading() = history.pushHistory(history.current().copy(liftRed = 0f, liftGreen = 0f, liftBlue = 0f, gammaRed = 0f, gammaGreen = 0f, gammaBlue = 0f, gainRed = 0f, gainGreen = 0f, gainBlue = 0f))

    fun setColorMixEnabled(enabled: Boolean) = history.pushHistory(history.current().let { it.copy(colorMixState = it.colorMixState.copy(isEnabled = enabled)) })
    fun setColorMixChannel(channel: ColorMixChannel, hue: Float, sat: Float, lum: Float) {
        history.markSliderChange()
        history.updateState { StudioEffectsCollageOps.setColorMixChannel(it, channel, hue, sat, lum) }
    }
    fun setIsolatedColorChannel(channel: ColorMixChannel?) = history.pushHistory(history.current().let { it.copy(colorMixState = it.colorMixState.copy(isEnabled = true, isolatedChannel = channel, monochromeChannel = null)) })
    fun setMonochromeColorChannel(channel: ColorMixChannel?) = history.pushHistory(history.current().let { it.copy(colorMixState = it.colorMixState.copy(isEnabled = true, monochromeChannel = channel, isolatedChannel = null)) })
    fun resetColorMixChannel(channel: ColorMixChannel) = history.pushHistory(StudioEffectsCollageOps.resetColorMixChannel(history.current(), channel))
    fun resetAllColorMix() = history.pushHistory(history.current().copy(colorMixState = ColorMixState()))

    fun setPatternType(type: PatternType) = history.pushHistory(history.current().let { it.copy(patternState = it.patternState.copy(type = type)) })
    fun setPatternOpacity(opacity: Float) { history.markSliderChange(); history.updateState { it.copy(patternState = it.patternState.copy(opacity = opacity.coerceIn(0f, 1f))) } }
    fun setPatternScale(scale: Float) { history.markSliderChange(); history.updateState { it.copy(patternState = it.patternState.copy(scale = scale.coerceIn(0.5f, 3.0f))) } }
    fun setPatternBlendMode(blend: PatternBlend) = history.pushHistory(history.current().let { it.copy(patternState = it.patternState.copy(blendMode = blend)) })
    fun setPatternLightTint(isLight: Boolean) = history.pushHistory(history.current().let { it.copy(patternState = it.patternState.copy(isLightTint = isLight, customColorLong = null)) })
    fun setPatternCustomColor(colorLong: Long?) = history.pushHistory(history.current().let { it.copy(patternState = it.patternState.copy(customColorLong = colorLong)) })
    fun setPatternRotation(deg: Float) { history.markSliderChange(); history.updateState { it.copy(patternState = it.patternState.copy(rotationDegrees = deg.coerceIn(0f, 180f))) } }
    fun resetPattern() = history.pushHistory(history.current().copy(patternState = PatternState()))

    fun selectMask(maskId: String?) = history.pushHistory(StudioEffectsCollageOps.selectMask(history.current(), maskId))
    fun setCustomMaskUri(uri: Uri?, context: Context? = null) {
        history.pushHistory(StudioEffectsCollageOps.setCustomMaskUri(history.current(), uri))
        if (uri != null && context != null && !app.xrtm8.athar.project.AtharMediaStaging.isInternalPersistentUri(context, uri)) {
            val rawStr = uri.toString()
            viewModelScope.launch {
                val persisted = app.xrtm8.athar.project.AtharMediaStaging.persistUriIfNeeded(context, uri)
                if (persisted != uri) {
                    history.updateState(markDirty = false) { st ->
                        if (st.maskState.customMaskUri == rawStr) {
                            st.copy(maskState = st.maskState.copy(customMaskUri = persisted.toString()))
                        } else st
                    }
                }
            }
        }
    }
    fun setMaskOpacity(opacity: Float) { history.markSliderChange(); history.updateState { it.copy(maskState = it.maskState.copy(opacity = opacity.coerceIn(0f, 1f))) } }
    fun setMaskBlendMode(mode: MaskBlendMode) = history.pushHistory(history.current().let { it.copy(maskState = it.maskState.copy(blendMode = mode)) })
    fun setMaskHueShift(hue: Float) { history.markSliderChange(); history.updateState { it.copy(maskState = it.maskState.copy(hueShift = hue.coerceIn(-180f, 180f))) } }
    fun setMaskOffsetX(x: Float) { history.markSliderChange(); history.updateState { it.copy(maskState = it.maskState.copy(offsetX = x.coerceIn(-1f, 1f))) } }
    fun setMaskOffsetY(y: Float) { history.markSliderChange(); history.updateState { it.copy(maskState = it.maskState.copy(offsetY = y.coerceIn(-1f, 1f))) } }
    fun setMaskScale(scale: Float) { history.markSliderChange(); history.updateState { it.copy(maskState = it.maskState.copy(scale = scale.coerceIn(0.5f, 3.0f))) } }
    fun toggleMaskFlipH() = history.pushHistory(history.current().let { it.copy(maskState = it.maskState.copy(isFlippedH = !it.maskState.isFlippedH)) })
    fun toggleMaskFlipV() = history.pushHistory(history.current().let { it.copy(maskState = it.maskState.copy(isFlippedV = !it.maskState.isFlippedV)) })
    fun rotateMask90() = history.pushHistory(history.current().let { it.copy(maskState = it.maskState.copy(rotationDegrees = (it.maskState.rotationDegrees + 90) % 360)) })
    fun setMaskRotationDegrees(degrees: Int) { history.markSliderChange(); history.updateState { it.copy(maskState = it.maskState.copy(rotationDegrees = ((degrees % 360) + 360) % 360)) } }
    fun setMaskContrast(contrast: Float) { history.markSliderChange(); history.updateState { it.copy(maskState = it.maskState.copy(contrast = contrast.coerceIn(0.5f, 2.5f))) } }
    fun setMaskSoftness(softness: Float) { history.markSliderChange(); history.updateState { it.copy(maskState = it.maskState.copy(softness = softness.coerceIn(0f, 1f))) } }
    fun setMaskWarmth(warmth: Float) { history.markSliderChange(); history.updateState { it.copy(maskState = it.maskState.copy(warmth = warmth.coerceIn(0f, 1f))) } }
    fun toggleMaskInvert() = history.pushHistory(history.current().let { it.copy(maskState = it.maskState.copy(isInverted = !it.maskState.isInverted)) })
    fun setMaskTintColor(colorLong: Long?) = history.pushHistory(history.current().let { it.copy(maskState = it.maskState.copy(tintColorLong = colorLong)) })
    fun toggleMaskLuminanceMode() = history.pushHistory(history.current().let { it.copy(maskState = it.maskState.copy(isLuminanceMode = !it.maskState.isLuminanceMode)) })
    fun setBlackGradientEnabled(enabled: Boolean) = history.pushHistory(history.current().let { it.copy(maskState = it.maskState.copy(blackGradient = it.maskState.blackGradient.copy(isEnabled = enabled))) })
    fun setBlackGradientOpacity(opacity: Float) { history.markSliderChange(); history.updateState { it.copy(maskState = it.maskState.copy(blackGradient = it.maskState.blackGradient.copy(opacity = opacity.coerceIn(0f, 1f)))) } }
    fun setBlackGradientPlacement(placement: BlackGradientPlacement) = history.pushHistory(history.current().let { it.copy(maskState = it.maskState.copy(blackGradient = it.maskState.blackGradient.copy(placement = placement))) })
    fun setBlackGradientCoverage(coverage: Float) { history.markSliderChange(); history.updateState { it.copy(maskState = it.maskState.copy(blackGradient = it.maskState.blackGradient.copy(coverage = coverage.coerceIn(0.15f, 1.0f)))) } }
    fun resetMask() = history.pushHistory(history.current().copy(maskState = AtharMaskState()))

    fun setCinematicGlow(glow: Float) { history.markSliderChange(); history.updateState { it.copy(cinematicGlowState = it.cinematicGlowState.copy(glow = glow.coerceIn(0f, 100f))) } }
    fun setCinematicRange(range: Float) { history.markSliderChange(); history.updateState { it.copy(cinematicGlowState = it.cinematicGlowState.copy(range = range.coerceIn(0f, 100f))) } }
    fun setCinematicSpread(spread: Float) { history.markSliderChange(); history.updateState { it.copy(cinematicGlowState = it.cinematicGlowState.copy(spread = spread.coerceIn(0f, 100f))) } }
    fun setCinematicWarmth(warmth: Float) { history.markSliderChange(); history.updateState { it.copy(cinematicGlowState = it.cinematicGlowState.copy(warmth = warmth.coerceIn(0f, 100f))) } }
    fun setCinematicStyle(style: GlowStyle) = history.pushHistory(history.current().let { it.copy(cinematicGlowState = it.cinematicGlowState.copy(style = style)) })
    fun resetCinematicGlow() = history.pushHistory(history.current().copy(cinematicGlowState = CinematicGlowState()))

    fun setFilmGrain(grain: Float) { history.markSliderChange(); history.updateState { it.copy(filmGrainState = it.filmGrainState.copy(grain = grain.coerceIn(0f, 100f))) } }
    fun setFilmGrainSize(size: Float) { history.markSliderChange(); history.updateState { it.copy(filmGrainState = it.filmGrainState.copy(size = size.coerceIn(0f, 100f))) } }
    fun setFilmGrainRoughness(roughness: Float) { history.markSliderChange(); history.updateState { it.copy(filmGrainState = it.filmGrainState.copy(roughness = roughness.coerceIn(0f, 100f))) } }
    fun resetFilmGrain() = history.pushHistory(history.current().copy(filmGrainState = FilmGrainState()))

    fun setGlitchRgbSplit(split: Float) { history.markSliderChange(); history.updateState { it.copy(glitchEffectState = it.glitchEffectState.copy(rgbSplit = split.coerceIn(0f, 100f))) } }
    fun setGlitchSliceJitter(jitter: Float) { history.markSliderChange(); history.updateState { it.copy(glitchEffectState = it.glitchEffectState.copy(sliceJitter = jitter.coerceIn(0f, 100f))) } }
    fun setGlitchScanlines(scanlines: Float) { history.markSliderChange(); history.updateState { it.copy(glitchEffectState = it.glitchEffectState.copy(scanlines = scanlines.coerceIn(0f, 100f))) } }
    fun setGlitchNoise(noise: Float) { history.markSliderChange(); history.updateState { it.copy(glitchEffectState = it.glitchEffectState.copy(noise = noise.coerceIn(0f, 100f))) } }
    fun setGlitchPixelate(pixelate: Float) { history.markSliderChange(); history.updateState { it.copy(glitchEffectState = it.glitchEffectState.copy(pixelate = pixelate.coerceIn(0f, 100f))) } }
    fun randomizeGlitchSeed() = history.pushHistory(history.current().let { it.copy(glitchEffectState = it.glitchEffectState.copy(seed = System.currentTimeMillis())) })
    fun resetGlitchEffect() = history.pushHistory(history.current().copy(glitchEffectState = GlitchEffectState()))

    fun setCollageLayout(layout: CollageLayoutType) = history.pushHistory(StudioEffectsCollageOps.setCollageLayout(history.current(), layout))
    fun setCollageCellPhoto(cellId: String, uri: Uri?, context: Context? = null) {
        history.pushHistory(StudioEffectsCollageOps.updateCollageCell(history.current(), cellId) { StudioEffectsCollageOps.resetCellFraming(it).copy(imageUri = uri) })
        if (uri != null && context != null && !app.xrtm8.athar.project.AtharMediaStaging.isInternalPersistentUri(context, uri)) {
            viewModelScope.launch {
                val persisted = app.xrtm8.athar.project.AtharMediaStaging.persistUriIfNeeded(context, uri)
                if (persisted != uri) {
                    history.updateState(markDirty = false) { st ->
                        StudioEffectsCollageOps.updateCollageCell(st, cellId) { cell ->
                            if (cell.imageUri == uri) cell.copy(imageUri = persisted) else cell
                        }
                    }
                }
            }
        }
    }
    fun selectCollageCell(cellId: String) = history.updateState(markDirty = false) { it.copy(collageState = it.collageState.copy(activeCellId = cellId)) }
    fun setCollageSpacing(spacing: Float) { history.markSliderChange(); history.updateState { it.copy(collageState = it.collageState.copy(spacingDp = spacing.coerceIn(0f, 24f))) } }
    fun setCollageCornerRadius(radius: Float) { history.markSliderChange(); history.updateState { it.copy(collageState = it.collageState.copy(cornerRadiusDp = radius.coerceIn(0f, 32f))) } }
    fun setCollageFrameColor(colorLong: Long) = history.pushHistory(history.current().let { it.copy(collageState = it.collageState.copy(frameColorLong = colorLong)) })
    fun resetCollage() = history.pushHistory(history.current().copy(collageState = CollageState()))
    fun setCollageCellPhotoOffset(cellId: String, offsetX: Float, offsetY: Float) {
        history.markSliderChange()
        history.updateState { StudioEffectsCollageOps.updateCollageCell(it, cellId) { cell -> cell.copy(photoOffsetX = offsetX.coerceIn(-1f, 1f), photoOffsetY = offsetY.coerceIn(-1f, 1f)) } }
    }
    fun setCollageCellPhotoScale(cellId: String, scale: Float) {
        history.markSliderChange()
        history.updateState { StudioEffectsCollageOps.updateCollageCell(it, cellId) { cell -> cell.copy(photoScale = scale.coerceIn(CollageState.MIN_CELL_SCALE, CollageState.MAX_CELL_SCALE)) } }
    }
    fun commitCollageCellFraming(cellId: String, offsetX: Float, offsetY: Float, scale: Float) =
        history.pushHistory(StudioEffectsCollageOps.updateCollageCell(history.current(), cellId) {
            it.copy(photoOffsetX = offsetX.coerceIn(-1f, 1f), photoOffsetY = offsetY.coerceIn(-1f, 1f), photoScale = scale.coerceIn(CollageState.MIN_CELL_SCALE, CollageState.MAX_CELL_SCALE))
        })
    fun resetCollageCellFraming(cellId: String) = history.pushHistory(StudioEffectsCollageOps.updateCollageCell(history.current(), cellId) { StudioEffectsCollageOps.resetCellFraming(it) })
    fun rotateCollageCell90(cellId: String) = history.pushHistory(StudioEffectsCollageOps.updateCollageCell(history.current(), cellId) { it.copy(photoRotationDeg = (it.photoRotationDeg + 90) % 360) })
    fun toggleCollageCellFlipH(cellId: String) = history.pushHistory(StudioEffectsCollageOps.updateCollageCell(history.current(), cellId) { it.copy(isFlippedH = !it.isFlippedH) })
    fun toggleCollageCellFlipV(cellId: String) = history.pushHistory(StudioEffectsCollageOps.updateCollageCell(history.current(), cellId) { it.copy(isFlippedV = !it.isFlippedV) })
    fun swapCollageCellWithNext(cellId: String) {
        val cells = history.current().collageState.cells
        if (cells.size < 2) return
        val idx = cells.indexOfFirst { it.id == cellId }
        if (idx < 0) return
        val nextId = cells[(idx + 1) % cells.size].id
        history.pushHistory(StudioEffectsCollageOps.swapCollageCells(history.current(), cellId, nextId))
    }
    fun fillCollageWithPhotos(uris: List<Uri>, context: Context? = null) {
        history.pushHistory(StudioEffectsCollageOps.fillCollageCellsWithUris(history.current(), uris))
        if (context != null && uris.any { !app.xrtm8.athar.project.AtharMediaStaging.isInternalPersistentUri(context, it) }) {
            viewModelScope.launch {
                val mapped = uris.associateWith { uri ->
                    app.xrtm8.athar.project.AtharMediaStaging.persistUriIfNeeded(context, uri)
                }
                if (mapped.any { (k, v) -> k != v }) {
                    history.updateState(markDirty = false) { st ->
                        val updatedCells = st.collageState.cells.map { cell ->
                            val replacement = cell.imageUri?.let { mapped[it] }
                            if (replacement != null && replacement != cell.imageUri) cell.copy(imageUri = replacement) else cell
                        }
                        st.copy(collageState = st.collageState.copy(cells = updatedCells))
                    }
                }
            }
        }
    }
    fun removeCollageCellPhoto(cellId: String) = history.pushHistory(StudioEffectsCollageOps.updateCollageCell(history.current(), cellId) { StudioEffectsCollageOps.resetCellFraming(it, clearPhoto = true) })

    fun setDetailEnhancerState(detailState: DetailEnhancerState) {
        history.markSliderChange()
        history.updateState {
            it.copy(detailEnhancerState = detailState.copy(intensity = detailState.intensity.coerceIn(0f, 1f)))
        }
    }

    fun resetPhotoAdjustments() = history.pushHistory(
        history.current().copy(
            backgroundBlur = 0f,
            flutedGlassState = FlutedGlassState(),
            backgroundBrightness = 0f,
            backgroundContrast = 1.0f,
            backgroundSaturation = 1.0f,
            backgroundVignette = 0f,
            backgroundHighlights = 0f,
            backgroundShadows = 0f,
            backgroundTemperature = 0f,
            backgroundDim = 0.25f,
            detailEnhancerState = DetailEnhancerState()
        )
    )

    // ==========================================
    // Project Lifecycle, Fonts, Palette & Export
    // ==========================================

    private var paletteExtractionJob: kotlinx.coroutines.Job? = null

    fun loadExtractedPalette(context: Context) {
        val appContext = context.applicationContext
        val uri = history.current().backgroundImageUri ?: return
        paletteExtractionJob?.cancel()
        paletteExtractionJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                val bmp = appContext.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@launch
                val palette = AtharPaletteExtractor.extractPalette(bmp)
                bmp.recycle()
                withContext(Dispatchers.Main) {
                    if (history.current().backgroundImageUri == uri) {
                        _extractedPalette.value = palette
                    }
                }
            }
        }
    }

    fun createNewProject(aspectRatio: CanvasAspectRatio = CanvasAspectRatio.STORY_9_16, initialText: String = "") {
        currentProjectId = null
        _extractedPalette.value = null
        val newLayer = TextLayer(id = "layer_primary", name = "نص 1", rawText = initialText).withKashida()
        history.resetSession(
            CanvasState(
                layers = listOf(newLayer),
                activeLayerId = "layer_primary",
                aspectRatio = aspectRatio,
                showGridGuides = _appPrefs.value.autoGridGuides
            )
        )
    }

    fun createNewProjectWithImage(context: Context, imageUri: Uri, aspectRatio: CanvasAspectRatio = CanvasAspectRatio.STORY_9_16) {
        currentProjectId = null
        _extractedPalette.value = null
        val newLayer = TextLayer(id = "layer_primary", name = "نص 1", rawText = "").withKashida()
        history.resetSession(
            CanvasState(
                layers = listOf(newLayer),
                activeLayerId = "layer_primary",
                aspectRatio = aspectRatio,
                backgroundImageUri = imageUri,
                showGridGuides = _appPrefs.value.autoGridGuides
            )
        )
        loadExtractedPalette(context)
        if (!app.xrtm8.athar.project.AtharMediaStaging.isInternalPersistentUri(context, imageUri)) {
            viewModelScope.launch {
                val persisted = app.xrtm8.athar.project.AtharMediaStaging.persistUriIfNeeded(context, imageUri)
                if (persisted != imageUri) {
                    history.updateState(markDirty = false) { st ->
                        if (st.backgroundImageUri == imageUri) st.copy(backgroundImageUri = persisted) else st
                    }
                }
            }
        }
    }

    fun createNewCollageProject(
        aspectRatio: CanvasAspectRatio = CanvasAspectRatio.STORY_9_16,
        layout: CollageLayoutType = CollageLayoutType.QUAD_GRID
    ) {
        currentProjectId = null
        _extractedPalette.value = null
        val cells = app.xrtm8.athar.core.CollageLayoutCalculator.generateCellsForLayout(layout)
        val newLayer = TextLayer(id = "layer_primary", name = "نص 1", rawText = "").withKashida()
        history.resetSession(
            CanvasState(
                layers = listOf(newLayer),
                activeLayerId = "layer_primary",
                aspectRatio = aspectRatio,
                showGridGuides = _appPrefs.value.autoGridGuides,
                collageState = CollageState(
                    layout = layout,
                    cells = cells,
                    activeCellId = cells.firstOrNull()?.id
                )
            )
        )
    }

    fun clearExportMessage() { _exportMessage.value = null }

    fun loadProjectsList(context: Context) {
        viewModelScope.launch { _projectsList.value = AtharProjectManager.listProjects(context) }
    }

    fun saveCurrentProject(
        context: Context,
        title: String? = null,
        silent: Boolean = false,
        onSaved: ((AtharProjectMeta) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            projectIoMutex.withLock {
                try {
                    val meta = AtharProjectManager.saveProject(appContext, history.current(), title, existingProjectId = currentProjectId)
                    currentProjectId = meta.id
                    history.markSaved()
                    withContext(Dispatchers.IO) {
                        app.xrtm8.athar.project.AtharSessionRecovery.clearDraft(appContext)
                    }
                    _hasRecoveryDraft.value = false
                    _projectsList.value = AtharProjectManager.listProjects(appContext)
                    onSaved?.invoke(meta)
                    if (!silent) {
                        _exportMessage.value = "تم حفظ المشروع في مسوداتي بنجاح"
                    }
                } catch (e: Exception) {
                    if (!silent) {
                        _exportMessage.value = "فشل حفظ المشروع: ${e.message}"
                    }
                }
            }
        }
    }

    fun exportProjectAsAthar(context: Context, title: String? = null) {
        viewModelScope.launch {
            projectIoMutex.withLock {
                try {
                    val meta = AtharProjectManager.saveProject(context, history.current(), title, existingProjectId = currentProjectId)
                    currentProjectId = meta.id
                    history.markSaved()
                    val file = AtharProjectManager.getExportableProjectFile(context, meta.id, meta.title)
                    _uiEvents.emit(StudioUiEvent.ShareFile(file, "application/octet-stream", "مشاركة مشروع أَثَــر (.athar)"))
                    _exportMessage.value = "تم تجهيز ملف المشروع (.athar) للمشاركة"
                } catch (e: Exception) {
                    _exportMessage.value = "فشل تصدير المشروع: ${e.message}"
                }
            }
        }
    }

    fun sendProjectToUpscale(context: Context, title: String? = null) {
        viewModelScope.launch {
            projectIoMutex.withLock {
                try {
                    val meta = AtharProjectManager.saveProject(context, history.current(), title, existingProjectId = currentProjectId)
                    currentProjectId = meta.id
                    history.markSaved()
                    val file = AtharProjectManager.getExportableProjectFile(context, meta.id, meta.title)
                    _uiEvents.emit(StudioUiEvent.SendToUpscale(file))
                } catch (e: Exception) {
                    _exportMessage.value = "تعذر إرسال المشروع إلى أثر موشن: ${e.message}"
                }
            }
        }
    }

    fun openProjectById(context: Context, projectId: String) {
        viewModelScope.launch {
            _isLoadingProject.value = true
            try {
                projectIoMutex.withLock {
                    val state = AtharProjectManager.loadProjectById(context, projectId)
                    currentProjectId = projectId
                    _extractedPalette.value = null
                    history.resetSession(state)
                    if (state.backgroundImageUri != null) loadExtractedPalette(context)
                    _exportMessage.value = "تم فتح المشروع بنجاح"
                }
            } catch (e: Exception) {
                _exportMessage.value = "فشل فتح المشروع: ${e.message}"
            } finally {
                _isLoadingProject.value = false
            }
        }
    }

    fun shareProjectById(context: Context, projectId: String) {
        viewModelScope.launch {
            projectIoMutex.withLock {
                try {
                    val proj = _projectsList.value.find { it.id == projectId }
                    val file = AtharProjectManager.getExportableProjectFile(context, projectId, proj?.title ?: "مشروع_أثر")
                    _uiEvents.emit(StudioUiEvent.ShareFile(file, "application/octet-stream", "مشاركة مشروع أَثَــر (.athar)"))
                    _exportMessage.value = "تم تجهيز ملف المشروع للمشاركة"
                } catch (e: Exception) {
                    _exportMessage.value = "فشل مشاركة المشروع: ${e.message}"
                }
            }
        }
    }

    fun openInitialProject(context: Context, uri: Uri) {
        if (initialProjectOpened) return
        initialProjectOpened = true
        openProjectFromUri(context, uri)
    }

    fun openProjectFromUri(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isLoadingProject.value = true
            try {
                projectIoMutex.withLock {
                    val state = withContext(Dispatchers.IO) {
                        val stream = appContext.contentResolver.openInputStream(uri)
                            ?: throw IllegalArgumentException("تعذر قراءة الملف")
                        stream.use { AtharProjectManager.loadProjectFromStream(appContext, it) }
                    }
                    currentProjectId = null
                    _extractedPalette.value = null
                    history.resetSession(state)
                    if (state.backgroundImageUri != null) loadExtractedPalette(appContext)
                    _exportMessage.value = "تم استيراد المشروع بنجاح"
                }
            } catch (e: Exception) {
                _exportMessage.value = "فشل استيراد المشروع: ${e.message}"
            } finally {
                _isLoadingProject.value = false
            }
        }
    }

    fun deleteProject(context: Context, projectId: String) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            projectIoMutex.withLock {
                try {
                    if (currentProjectId == projectId) currentProjectId = null
                    AtharProjectManager.deleteProject(appContext, projectId)
                    _projectsList.value = AtharProjectManager.listProjects(appContext)
                } catch (e: Exception) {
                    _exportMessage.value = "فشل حذف المشروع: ${e.message}"
                }
            }
        }
    }

    fun renameProject(context: Context, projectId: String, newTitle: String) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            projectIoMutex.withLock {
                try {
                    val success = AtharProjectManager.renameProject(appContext, projectId, newTitle)
                    if (success) {
                        _projectsList.value = AtharProjectManager.listProjects(appContext)
                        _exportMessage.value = "تمت إعادة تسمية المشروع بنجاح"
                    } else {
                        _exportMessage.value = "تعذرت إعادة تسمية المشروع"
                    }
                } catch (e: Exception) {
                    _exportMessage.value = "تعذرت إعادة تسمية المشروع: ${e.message}"
                }
            }
        }
    }

    fun loadCustomFonts(context: Context) {
        viewModelScope.launch(Dispatchers.IO) { _customFonts.value = AtharFontManager.listCustomFonts(context) }
    }

    fun importCustomFont(context: Context, uri: Uri) {
        val layer = history.current().activeLayer
        viewModelScope.launch {
            val font = withContext(Dispatchers.IO) { AtharFontManager.importFontFromUri(context, uri) }
            if (font != null) {
                _customFonts.value = withContext(Dispatchers.IO) { AtharFontManager.listCustomFonts(context) }
                if (history.current().activeLayer.id == layer.id) setCustomFont(font, context)
                _exportMessage.value = "تم استيراد الخط: ${font.name}"
            } else {
                _exportMessage.value = "تعذر استيراد الخط، تأكد من صحة الملف (.ttf / .otf)"
            }
        }
    }

    fun deleteCustomFont(context: Context, fontId: String) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) { AtharFontManager.deleteCustomFont(appContext, fontId) }
            if (success) {
                _customFonts.value = withContext(Dispatchers.IO) { AtharFontManager.listCustomFonts(appContext) }
                val current = history.current()
                val updatedLayers = current.layers.map { layer ->
                    val updatedLayerFont = if (layer.customFontPath?.substringAfterLast('/') == fontId) {
                        layer.copy(customFontPath = null, customFontName = null)
                    } else layer
                    val updatedSpans = updatedLayerFont.textSpans.map { span ->
                        if (span.customFontPath?.substringAfterLast('/') == fontId) {
                            span.copy(customFontPath = null, customFontName = null)
                        } else span
                    }
                    if (updatedSpans != updatedLayerFont.textSpans) {
                        updatedLayerFont.copy(textSpans = updatedSpans)
                    } else updatedLayerFont
                }
                history.pushHistory(current.copy(layers = updatedLayers))
                _exportMessage.value = "تم حذف الخط المخصص"
            }
        }
    }

    fun setCustomFont(customFont: CustomFont?, context: Context? = null) {
        val weight = (customFont?.weightClass ?: 400).coerceIn(100, 900)
        history.pushActiveLayerHistory {
            it.copy(customFontPath = customFont?.filePath, customFontName = customFont?.name, fontWeight = weight, isBold = weight >= 700)
                .withTypographyRefresh(context)
        }
    }

    fun exportDesign(
        context: Context,
        resolution: ExportResolution = ExportResolution.HD_1080P,
        isTransparent: Boolean = false,
        isStickerTrimmed: Boolean = true,
        onShareRequested: Boolean = false
    ) {
        if (_isExporting.value) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val prefs = app.xrtm8.athar.project.AtharAppSettings.load(appContext)
                val result = AtharExportManager.exportDesign(
                    context = appContext,
                    state = history.current(),
                    resolution = resolution,
                    isTransparent = isTransparent,
                    isStickerTrimmed = isStickerTrimmed,
                    onShareRequested = onShareRequested,
                    format = prefs.defaultFormat,
                    quality = prefs.defaultQuality
                )
                _exportMessage.value = if (result.isSuccess) result.getOrNull() else "فشل التصدير: ${result.exceptionOrNull()?.message}"
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportPdf(context: Context, onShareRequested: Boolean = false) {
        if (_isExporting.value) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val result = AtharExportManager.exportPdf(appContext, history.current(), onShareRequested)
                _exportMessage.value = if (result.isSuccess) result.getOrNull() else "فشل تصدير PDF: ${result.exceptionOrNull()?.message}"
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportSvg(context: Context, onShareRequested: Boolean = false) {
        if (_isExporting.value) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val result = AtharExportManager.exportSvg(appContext, history.current(), onShareRequested)
                _exportMessage.value = if (result.isSuccess) result.getOrNull() else "فشل تصدير SVG: ${result.exceptionOrNull()?.message}"
            } finally {
                _isExporting.value = false
            }
        }
    }
}

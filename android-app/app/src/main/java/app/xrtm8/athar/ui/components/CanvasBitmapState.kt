package app.xrtm8.athar.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.*
import app.xrtm8.athar.core.AtharBackgroundPipeline
import app.xrtm8.athar.core.AtharColorMixEngine
import app.xrtm8.athar.core.AtharImageProcessor
import app.xrtm8.athar.core.AtharMaskRenderer
import app.xrtm8.athar.core.AtharPipelineStages
import app.xrtm8.athar.model.AtharMaskCatalog
import app.xrtm8.athar.model.CanvasState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.math.max

data class CanvasBitmapHolder(
    val rawBitmap: Bitmap?,
    val processedBitmap: Bitmap?,
    val cellBitmaps: Map<String, Bitmap>,
    val maskBitmap: Bitmap? = null,
    val blurredCellBitmaps: Map<String, Bitmap> = emptyMap(),
    val processedCollagePhotoLayer: Bitmap? = null,
    val processedCollageBitmap: Bitmap? = null
)

@Composable
fun rememberCanvasBackgroundBitmap(
    context: Context,
    state: CanvasState,
    viewportAspectRatio: Float? = null,
    isLiveFramingDrag: Boolean = false
): CanvasBitmapHolder {
    var rawBgBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedBgBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var maskBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(state.maskState.isEnabled, state.maskState.activeMaskId, state.maskState.customMaskUri) {
        val oldMask = maskBitmap
        if (!state.maskState.isEnabled) {
            maskBitmap = null
            recycleIfUnused(oldMask)
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            val customUriStr = state.maskState.customMaskUri
            if (!customUriStr.isNullOrEmpty()) {
                runCatching { AtharMaskRenderer.decodeCappedUriBitmap(context, android.net.Uri.parse(customUriStr), 1080, 1440) }.getOrNull()
            } else {
                val def = AtharMaskCatalog.getById(state.maskState.activeMaskId)
                if (AtharMaskRenderer.shouldDecodeAssetBitmap(def)) AtharMaskRenderer.decodeCappedAssetBitmap(context, def, 1080, 1440) else null
            }
        }
        maskBitmap = loaded
        recycleIfUnused(oldMask, loaded)
    }

    val cellPhotos = remember(state.collageState.cells) {
        state.collageState.cells.mapNotNull { cell -> cell.imageUri?.let { cell.id to it } }
    }
    var cellBitmaps by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    LaunchedEffect(cellPhotos) {
        val oldMap = cellBitmaps
        val newMap = withContext(Dispatchers.IO) {
            cellPhotos.mapNotNull { (id, uri) -> AtharImageProcessor.decodeSampledBitmap(context, uri, 1080, 1920)?.let { id to it } }.toMap()
        }
        cellBitmaps = newMap
        @Suppress("UNUSED_VARIABLE")
        val previous = oldMap
    }

    var singleStageBlur by remember { mutableStateOf<Bitmap?>(null) }
    var singleStageMix by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(state.backgroundImageUri) {
        val oldBg = rawBgBitmap
        val loaded = state.backgroundImageUri?.let { withContext(Dispatchers.IO) { AtharImageProcessor.decodeSampledBitmap(context, it, 1080, 1920) } }
        rawBgBitmap = loaded
        recycleIfUnused(oldBg, loaded, singleStageBlur, singleStageMix, processedBgBitmap)
    }

    LaunchedEffect(rawBgBitmap, state.backgroundBlur, state.collageState.isEnabled) {
        val base = rawBgBitmap
        val next = when {
            base == null || state.collageState.isEnabled -> null
            state.backgroundBlur <= 0.5f -> base
            else -> withContext(Dispatchers.Default) { AtharImageProcessor.fastPreviewBlur(base, state.backgroundBlur.toInt().coerceIn(1, 35)) }
        }
        val prev = singleStageBlur; singleStageBlur = next
        recycleIfUnused(prev, next, rawBgBitmap, singleStageMix, processedBgBitmap)
    }

    val singleBlurProxy = remember(singleStageBlur) { createPreviewProxy(singleStageBlur, 540) }
    LaunchedEffect(singleStageBlur, singleBlurProxy, state.colorMixState, state.collageState.isEnabled) {
        val base = singleStageBlur
        val proxyBase = singleBlurProxy
        fun setMix(next: Bitmap?) {
            val prev = singleStageMix; singleStageMix = next
            recycleIfUnused(prev, next, rawBgBitmap, singleStageBlur, processedBgBitmap)
        }
        if (base == null || base.isRecycled || state.collageState.isEnabled) { setMix(null); return@LaunchedEffect }
        if (!AtharBackgroundPipeline.hasColorMix(state)) { setMix(base); return@LaunchedEffect }
        val fastInput = proxyBase ?: base
        setMix(withContext(Dispatchers.Default) { AtharColorMixEngine.processBitmap(fastInput, state.colorMixState) })
        if (max(base.width, base.height) > 540) { delay(140L); setMix(withContext(Dispatchers.Default) { AtharColorMixEngine.processBitmap(base, state.colorMixState) }) }
    }

    // 4-Stage independent cache for single-photo mode so tweaking Grain/Glow/Glitch skips earlier heavy stages.
    val singleNeedsHeavy = AtharBackgroundPipeline.hasSinglePhotoRasterEffects(state)
    val singleMixProxy = remember(singleStageMix) { createPreviewProxy(singleStageMix, 540) }
    var singleStageGeo by remember { mutableStateOf<Bitmap?>(null) }
    var singleStageColor by remember { mutableStateOf<Bitmap?>(null) }
    var singleStageTexture by remember { mutableStateOf<Bitmap?>(null) }

    val activePresetForStages = AtharPipelineStages.activeFilmPreset(state)

    LaunchedEffect(
        singleStageMix, singleMixProxy, singleNeedsHeavy,
        state.flutedGlassState, state.opticalLensState, activePresetForStages, state.collageState.isEnabled
    ) {
        val base = singleStageMix
        val proxyBase = singleMixProxy
        if (base == null || base.isRecycled || state.collageState.isEnabled || !singleNeedsHeavy) {
            singleStageGeo = null
            return@LaunchedEffect
        }
        if (!AtharPipelineStages.hasGeometryStage(state)) {
            singleStageGeo = base
            return@LaunchedEffect
        }
        val fastInput = proxyBase ?: base
        singleStageGeo = withContext(Dispatchers.Default) {
            AtharPipelineStages.applyGeometryStage(fastInput, state, activePresetForStages, fastInput.width, canMutateInput = false)
        }
        if (max(base.width, base.height) > 540) {
            delay(140L)
            singleStageGeo = withContext(Dispatchers.Default) {
                AtharPipelineStages.applyGeometryStage(base, state, activePresetForStages, base.width, canMutateInput = false)
            }
        }
    }

    val singleGeoProxy = remember(singleStageGeo) { createPreviewProxy(singleStageGeo, 540) }
    LaunchedEffect(
        singleStageGeo, singleGeoProxy, singleNeedsHeavy,
        state.filmPreset, state.filmPresetIntensity, state.toneCurveState,
        state.backgroundHighlights, state.backgroundShadows, state.backgroundTemperature,
        state.colorGradingEnabled, state.liftRed, state.liftGreen, state.liftBlue,
        state.gammaRed, state.gammaGreen, state.gammaBlue, state.gainRed, state.gainGreen, state.gainBlue,
        state.backgroundDim, state.backgroundBrightness, state.backgroundContrast,
        state.backgroundSaturation, state.backgroundGrayscale, state.collageState.isEnabled
    ) {
        val base = singleStageGeo
        val proxyBase = singleGeoProxy
        if (base == null || base.isRecycled || state.collageState.isEnabled || !singleNeedsHeavy) {
            singleStageColor = null
            return@LaunchedEffect
        }
        if (!AtharPipelineStages.hasColorStage(state)) {
            singleStageColor = base
            return@LaunchedEffect
        }
        val fastInput = proxyBase ?: base
        singleStageColor = withContext(Dispatchers.Default) {
            AtharPipelineStages.applyColorStage(fastInput, state, canMutateInput = false)
        }
        if (max(base.width, base.height) > 540) {
            delay(140L)
            singleStageColor = withContext(Dispatchers.Default) {
                AtharPipelineStages.applyColorStage(base, state, canMutateInput = false)
            }
        }
    }

    val singleColorProxy = remember(singleStageColor) { createPreviewProxy(singleStageColor, 540) }
    LaunchedEffect(
        singleStageColor, singleColorProxy, singleNeedsHeavy,
        state.detailEnhancerState, state.filmGrainState, activePresetForStages, state.collageState.isEnabled
    ) {
        val base = singleStageColor
        val proxyBase = singleColorProxy
        if (base == null || base.isRecycled || state.collageState.isEnabled || !singleNeedsHeavy) {
            singleStageTexture = null
            return@LaunchedEffect
        }
        if (!AtharPipelineStages.hasTextureStage(state)) {
            singleStageTexture = base
            return@LaunchedEffect
        }
        val fastInput = proxyBase ?: base
        singleStageTexture = withContext(Dispatchers.Default) {
            AtharPipelineStages.applyTextureStage(fastInput, state, activePresetForStages, fastInput.width, canMutateInput = false)
        }
        if (max(base.width, base.height) > 540) {
            delay(140L)
            singleStageTexture = withContext(Dispatchers.Default) {
                AtharPipelineStages.applyTextureStage(base, state, activePresetForStages, base.width, canMutateInput = false)
            }
        }
    }

    val singleTextureProxy = remember(singleStageTexture) { createPreviewProxy(singleStageTexture, 540) }
    LaunchedEffect(
        singleStageTexture, singleTextureProxy, singleNeedsHeavy,
        state.cinematicGlowState, state.opticalLensState, state.glitchEffectState,
        activePresetForStages, state.collageState.isEnabled
    ) {
        val base = singleStageTexture
        val proxyBase = singleTextureProxy
        if (base == null || base.isRecycled || state.collageState.isEnabled) {
            processedBgBitmap = null
            return@LaunchedEffect
        }
        if (!singleNeedsHeavy) {
            processedBgBitmap = base
            return@LaunchedEffect
        }
        if (!AtharPipelineStages.hasPostStage(state)) {
            processedBgBitmap = base
            return@LaunchedEffect
        }
        val fastInput = proxyBase ?: base
        processedBgBitmap = withContext(Dispatchers.Default) {
            AtharPipelineStages.applyPostStage(
                fastInput, state, activePresetForStages, fastInput.width, canMutateInput = false,
                drawHighlightOverlays = AtharBackgroundPipeline::drawHighlightOverlaysScreen
            )
        }
        if (max(base.width, base.height) > 540) {
            delay(140L)
            processedBgBitmap = withContext(Dispatchers.Default) {
                AtharPipelineStages.applyPostStage(
                    base, state, activePresetForStages, base.width, canMutateInput = false,
                    drawHighlightOverlays = AtharBackgroundPipeline::drawHighlightOverlaysScreen
                )
            }
        }
    }

    var blurredCellBitmaps by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    val collageNeedsHeavy = state.collageState.isEnabled && !state.isTransparentBg && AtharBackgroundPipeline.hasHeavyCollageCompositeEffects(state)

    LaunchedEffect(cellBitmaps, state.backgroundBlur, state.collageState.isEnabled, state.isTransparentBg, collageNeedsHeavy, isLiveFramingDrag) {
        val old = blurredCellBitmaps
        if (!state.collageState.isEnabled || state.isTransparentBg || collageNeedsHeavy || state.backgroundBlur <= 0.5f) {
            if (old.isNotEmpty()) blurredCellBitmaps = emptyMap()
            return@LaunchedEffect
        }
        if (isLiveFramingDrag) return@LaunchedEffect
        val radius = state.backgroundBlur.toInt().coerceIn(1, 35)
        val next = withContext(Dispatchers.Default) { cellBitmaps.mapValues { (_, bmp) -> if (bmp.isRecycled) bmp else AtharImageProcessor.fastPreviewBlur(bmp, radius) } }
        blurredCellBitmaps = next
    }

    val effectiveRatio = state.aspectRatio.ratio ?: viewportAspectRatio ?: (9f / 16f)
    var collageStageBase by remember { mutableStateOf<Bitmap?>(null) }
    var collageStageMix by remember { mutableStateOf<Bitmap?>(null) }
    var processedCollagePhotoLayer by remember { mutableStateOf<Bitmap?>(null) }
    var processedCollageBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(
        cellBitmaps, state.collageState.layout, state.collageState.cells,
        state.collageState.spacingDp, state.collageState.cornerRadiusDp,
        state.backgroundBlur, effectiveRatio, collageNeedsHeavy, isLiveFramingDrag
    ) {
        fun setBase(next: Bitmap?) {
            val prev = collageStageBase; collageStageBase = next
            recycleIfUnused(prev, next, collageStageMix, processedCollagePhotoLayer, processedCollageBitmap)
        }
        if (!collageNeedsHeavy) { setBase(null); return@LaunchedEffect }
        if (isLiveFramingDrag) return@LaunchedEffect
        val (pw, ph) = AtharBackgroundPipeline.computePreviewSize(effectiveRatio, 540)
        setBase(withContext(Dispatchers.Default) { AtharBackgroundPipeline.assembleCollagePhotoLayer(pw, ph, state, true, { cell, _, _ -> cellBitmaps[cell.id] }, false) })
        delay(140L)
        val (fw, fh) = AtharBackgroundPipeline.computePreviewSize(effectiveRatio, 1080)
        setBase(withContext(Dispatchers.Default) { AtharBackgroundPipeline.assembleCollagePhotoLayer(fw, fh, state, true, { cell, _, _ -> cellBitmaps[cell.id] }, false) })
    }

    val collageBaseProxy = remember(collageStageBase) { createPreviewProxy(collageStageBase, 540) }
    LaunchedEffect(collageStageBase, collageBaseProxy, state.colorMixState, collageNeedsHeavy) {
        val base = collageStageBase
        val proxyBase = collageBaseProxy
        fun setMix(next: Bitmap?) {
            val prev = collageStageMix; collageStageMix = next
            recycleIfUnused(prev, next, collageStageBase, processedCollagePhotoLayer, processedCollageBitmap)
        }
        if (base == null || base.isRecycled || !collageNeedsHeavy) { setMix(null); return@LaunchedEffect }
        if (!AtharBackgroundPipeline.hasColorMix(state)) { setMix(base); return@LaunchedEffect }
        val fastInput = proxyBase ?: base
        setMix(withContext(Dispatchers.Default) { AtharColorMixEngine.processBitmap(fastInput, state.colorMixState) })
        if (max(base.width, base.height) > 540) { delay(140L); setMix(withContext(Dispatchers.Default) { AtharColorMixEngine.processBitmap(base, state.colorMixState) }) }
    }

    val collageMixProxy = remember(collageStageMix) { createPreviewProxy(collageStageMix, 540) }
    val needsRasterFinal = singleNeedsHeavy
    LaunchedEffect(
        collageStageMix, collageMixProxy, needsRasterFinal, collageNeedsHeavy,
        state.collageState.frameColorLong, state.collageState.cells, state.collageState.spacingDp, state.collageState.cornerRadiusDp,
        state.filmPreset, state.filmPresetIntensity, state.opticalLensState, state.colorGradingEnabled,
        state.liftRed, state.liftGreen, state.liftBlue, state.gammaRed, state.gammaGreen, state.gammaBlue, state.gainRed, state.gainGreen, state.gainBlue,
        state.backgroundDim, state.backgroundBrightness, state.backgroundContrast, state.backgroundSaturation, state.backgroundGrayscale,
        state.backgroundHighlights, state.backgroundShadows, state.backgroundTemperature,
        state.cinematicGlowState, state.filmGrainState, state.glitchEffectState, state.flutedGlassState, state.toneCurveState,
        state.detailEnhancerState
    ) {
        val mixed = collageStageMix
        val proxyMixed = collageMixProxy
        fun setFinal(photoLayer: Bitmap?, composite: Bitmap?) {
            val prevLayer = processedCollagePhotoLayer; val prevComp = processedCollageBitmap
            processedCollagePhotoLayer = photoLayer; processedCollageBitmap = composite
            recycleIfUnused(prevLayer, photoLayer, composite, collageStageBase, collageStageMix)
            recycleIfUnused(prevComp, photoLayer, composite, collageStageBase, collageStageMix)
        }
        if (mixed == null || mixed.isRecycled || !collageNeedsHeavy) { setFinal(null, null); return@LaunchedEffect }
        if (!needsRasterFinal) { setFinal(mixed, null); return@LaunchedEffect }
        val fastInput = proxyMixed ?: mixed
        val proxy = withContext(Dispatchers.Default) {
            AtharBackgroundPipeline.renderCollageCompositeFromMixedLayer(fastInput, state) { cell -> cellBitmaps[cell.id] == null }
        }
        setFinal(null, proxy)
        if (max(mixed.width, mixed.height) > 540) {
            delay(140L)
            val full = withContext(Dispatchers.Default) {
                AtharBackgroundPipeline.renderCollageCompositeFromMixedLayer(mixed, state) { cell -> cellBitmaps[cell.id] == null }
            }
            setFinal(null, full)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            rawBgBitmap = null
            singleStageBlur = null
            singleStageMix = null
            singleStageGeo = null
            singleStageColor = null
            singleStageTexture = null
            processedBgBitmap = null
            maskBitmap = null
            cellBitmaps = emptyMap()
            blurredCellBitmaps = emptyMap()
            collageStageBase = null
            collageStageMix = null
            processedCollagePhotoLayer = null
            processedCollageBitmap = null
        }
    }

    return CanvasBitmapHolder(
        rawBitmap = rawBgBitmap, processedBitmap = processedBgBitmap, cellBitmaps = cellBitmaps,
        maskBitmap = maskBitmap, blurredCellBitmaps = blurredCellBitmaps,
        processedCollagePhotoLayer = processedCollagePhotoLayer, processedCollageBitmap = processedCollageBitmap
    )
}

/**
 * UI-bound Bitmaps on API 26+ are backed by native memory reclaimed safely by GC once
 * Compose drops references; manual recycle() while RenderThread still holds a RecordingCanvas
 * risks "Canvas: trying to use a recycled bitmap" crashes during rapid scrubbing.
 */
@Suppress("UNUSED_PARAMETER")
private fun recycleIfUnused(candidate: Bitmap?, vararg keep: Bitmap?) {
    // Intentionally left as a no-op for Compose-referenced Bitmaps; GC handles native memory safely.
}

private fun createPreviewProxy(base: Bitmap?, proxyMaxDim: Int): Bitmap? {
    if (base == null || base.isRecycled) return null
    val maxSide = max(base.width, base.height)
    if (maxSide <= proxyMaxDim) return base
    val scale = proxyMaxDim.toFloat() / maxSide
    return Bitmap.createScaledBitmap(
        base,
        (base.width * scale).toInt().coerceAtLeast(16),
        (base.height * scale).toInt().coerceAtLeast(16),
        true
    )
}

package app.xrtm8.athar.ui.panels

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.ColorMixChannel
import app.xrtm8.athar.model.FilmPreset
import app.xrtm8.athar.ui.AtharStudioViewModel
import app.xrtm8.athar.ui.components.ColorGradingWheelsPanel
import app.xrtm8.athar.ui.components.PhotoAdjustmentsPanel
import app.xrtm8.athar.ui.components.StudioSlider
import app.xrtm8.athar.ui.panels.background.CanvasFramingSection
import app.xrtm8.athar.ui.panels.background.CinematicEffectsPanel
import app.xrtm8.athar.ui.panels.background.CollagePanel
import app.xrtm8.athar.ui.panels.background.ColorMixPanel
import app.xrtm8.athar.ui.panels.background.FilmLensStripSection
import app.xrtm8.athar.ui.panels.background.FilmPresetSwatchStrip
import app.xrtm8.athar.ui.panels.background.GradientScrimSection
import app.xrtm8.athar.ui.panels.background.MaskPanel
import app.xrtm8.athar.ui.panels.background.PatternPanel
import app.xrtm8.athar.ui.theme.*

/**
 * Reorganized Photo & Background Hub (4 clear equal-width hubs instead of 9 scrolling tabs).
 * Progressive Disclosure:
 * - ضبط: Basic adjustments immediately visible; Pro tools (Tone Curve, HSL, Color Wheels) one tap away.
 * - فلاتر: One-tap film looks with intensity control.
 * - مؤثرات: Cinematic Glow/Grain, Glitch, and Optical Lens neatly grouped.
 * - خلفية: Canvas/Aspect/Image, Gradient Scrim, Collage, Masks, Pattern.
 * 100% of underlying engines preserved with zero feature loss.
 */
@Composable
fun CanvasBackgroundPanel(
    state: CanvasState,
    viewModel: AtharStudioViewModel,
    onPickImage: () -> Unit,
    onRemoveImage: () -> Unit,
    onPickCollagePhoto: (String) -> Unit = {},
    onPickCustomMask: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val colors = LocalAtharColors.current

    var hubTab by remember { mutableIntStateOf(0) } // 0: ضبط, 1: فلاتر, 2: مؤثرات, 3: خلفية
    var adjustMode by remember { mutableIntStateOf(0) } // 0: أساسي, 1: HSL, 2: منحنى, 3: عجلات
    var fxMode by remember { mutableIntStateOf(0) } // 0: توهج وحبيبات/جلِتش, 1: عدسة بصرية
    var bgMode by remember { mutableIntStateOf(0) } // 0: كانفاس, 1: تدرج, 2: كولاج, 3: أقنعة, 4: باترن

    val hasBasicAdj = remember(state) {
        state.backgroundBlur > 0.5f || state.flutedGlassState.isEnabled || state.backgroundVignette > 0.01f ||
            state.detailEnhancerState.isEnabled || kotlin.math.abs(state.backgroundBrightness) > 0.01f ||
            kotlin.math.abs(state.backgroundContrast - 1f) > 0.01f || kotlin.math.abs(state.backgroundSaturation - 1f) > 0.01f ||
            kotlin.math.abs(state.backgroundHighlights) > 0.01f || kotlin.math.abs(state.backgroundShadows) > 0.01f ||
            kotlin.math.abs(state.backgroundTemperature) > 0.01f
    }
    val hasColorMix = remember(state.colorMixState) {
        state.colorMixState.isEnabled && (state.colorMixState.isolatedChannel != null || state.colorMixState.monochromeChannel != null ||
            ColorMixChannel.values().any { !state.colorMixState.getAdjustment(it).isDefault })
    }
    val hasAdjustActive = hasBasicAdj || hasColorMix || state.toneCurveState.isEnabled || state.colorGradingEnabled
    val hasFiltersActive = state.filmPreset != FilmPreset.NONE
    val hasFxActive = state.cinematicGlowState.isEnabled || state.filmGrainState.isEnabled ||
        state.glitchEffectState.isEnabled || state.opticalLensState.isEnabled
    val hasBgActive = state.backgroundImageUri != null || state.solidBgColorLong != null ||
        state.isTransparentBg || state.gradientScrim.isEnabled || state.collageState.isEnabled ||
        state.patternState.isEnabled ||
        (state.maskState.isEnabled && (!state.maskState.activeMaskId.isNullOrEmpty() ||
            !state.maskState.customMaskUri.isNullOrEmpty() || state.maskState.blackGradient.isEffectActive))

    Column(modifier = modifier.fillMaxWidth()) {
        // 4 Clear Equal-Width Hub Tabs (zero horizontal scrolling)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surface)
                .border(0.5.dp, colors.border, RoundedCornerShape(12.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf(
                Triple(0, "ضبط" to Icons.Default.Tune, hasAdjustActive),
                Triple(1, "فلاتر" to Icons.Default.PhotoFilter, hasFiltersActive),
                Triple(2, "مؤثرات" to Icons.Default.Flare, hasFxActive),
                Triple(3, "خلفية" to Icons.Default.AspectRatio, hasBgActive)
            ).forEach { (idx, pair, active) ->
                val (title, icon) = pair
                val isSelected = hubTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) colors.accentFill else Color.Transparent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            hubTab = idx
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, tint = if (isSelected) colors.onAccent else colors.textSecondary, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = title,
                            color = if (isSelected) colors.onAccent else colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                        if (active) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) colors.onAccent else colors.accentInk)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        AnimatedContent(
            targetState = hubTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "CanvasHubs"
        ) { currentHub ->
            when (currentHub) {
                // HUB 0: ضبط (Basic first, Pro tools one tap away)
                0 -> Column(modifier = Modifier.fillMaxWidth()) {
                    SubModeRow(
                        items = listOf(
                            Triple(0, "أساسي", hasBasicAdj),
                            Triple(1, "HSL ألوان", hasColorMix),
                            Triple(2, "منحنى", state.toneCurveState.isEnabled),
                            Triple(3, "عجلات", state.colorGradingEnabled)
                        ),
                        selected = adjustMode,
                        onSelect = { adjustMode = it }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    when (adjustMode) {
                        0 -> PhotoAdjustmentsPanel(
                            state = state,
                            onBlurChange = { viewModel.setBackgroundBlur(it) },
                            onFlutedGlassChange = { viewModel.setFlutedGlassState(it) },
                            onDimChange = { viewModel.setBackgroundDim(it) },
                            onBrightnessChange = { viewModel.setBackgroundBrightness(it) },
                            onContrastChange = { viewModel.setBackgroundContrast(it) },
                            onSaturationChange = { viewModel.setBackgroundSaturation(it) },
                            onVignetteChange = { viewModel.setBackgroundVignette(it) },
                            onHighlightsChange = { viewModel.setBackgroundHighlights(it) },
                            onShadowsChange = { viewModel.setBackgroundShadows(it) },
                            onTemperatureChange = { viewModel.setBackgroundTemperature(it) },
                            onDetailEnhancerChange = { viewModel.setDetailEnhancerState(it) },
                            onResetAdjustments = { viewModel.resetPhotoAdjustments() },
                            onSliderChangeFinished = { viewModel.commitHistoryCheckpoint() }
                        )
                        1 -> ColorMixPanel(
                            state = state.colorMixState,
                            onChannelAdjust = { ch, h, s, l -> viewModel.setColorMixChannel(ch, h, s, l) },
                            onIsolateChannel = { viewModel.setIsolatedColorChannel(it) },
                            onMonochromeChannel = { viewModel.setMonochromeColorChannel(it) },
                            onResetChannel = { viewModel.resetColorMixChannel(it) },
                            onResetAll = { viewModel.resetAllColorMix() },
                            onSliderChangeFinished = { viewModel.commitHistoryCheckpoint() }
                        )
                        2 -> {
                            val tc = state.toneCurveState
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("منحنى الإضاءة والتقسيم", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    if (tc.isEnabled) {
                                        Text(
                                            "إعادة ضبط",
                                            color = colors.accentInk,
                                            fontSize = 10.5.sp,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { viewModel.resetToneCurve() }
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                StudioSlider(title = "الأسود", value = tc.blacks, onValueChange = { viewModel.setToneCurveState(tc.copy(blacks = it)) }, onValueChangeFinished = { viewModel.commitHistoryCheckpoint() }, valueRange = -0.5f..0.5f, step = 0.02f, defaultValue = 0f, valueDisplay = "${(tc.blacks * 100).toInt()}%")
                                StudioSlider(title = "الظلال", value = tc.shadows, onValueChange = { viewModel.setToneCurveState(tc.copy(shadows = it)) }, onValueChangeFinished = { viewModel.commitHistoryCheckpoint() }, valueRange = -0.5f..0.5f, step = 0.02f, defaultValue = 0f, valueDisplay = "${(tc.shadows * 100).toInt()}%")
                                StudioSlider(title = "الإضاءات", value = tc.highlights, onValueChange = { viewModel.setToneCurveState(tc.copy(highlights = it)) }, onValueChangeFinished = { viewModel.commitHistoryCheckpoint() }, valueRange = -0.5f..0.5f, step = 0.02f, defaultValue = 0f, valueDisplay = "${(tc.highlights * 100).toInt()}%")
                                StudioSlider(title = "الأبيض", value = tc.whites, onValueChange = { viewModel.setToneCurveState(tc.copy(whites = it)) }, onValueChangeFinished = { viewModel.commitHistoryCheckpoint() }, valueRange = -0.5f..0.5f, step = 0.02f, defaultValue = 0f, valueDisplay = "${(tc.whites * 100).toInt()}%")
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("تقسيم الدرجات اللونية", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                StudioSlider(title = "صبغة الظلال", value = tc.splitShadowHue, onValueChange = { viewModel.setToneCurveState(tc.copy(splitShadowHue = it)) }, onValueChangeFinished = { viewModel.commitHistoryCheckpoint() }, valueRange = 0f..360f, step = 5f, defaultValue = 220f, valueDisplay = "${tc.splitShadowHue.toInt()}°")
                                StudioSlider(title = "تشبع الظلال", value = tc.splitShadowSat, onValueChange = { viewModel.setToneCurveState(tc.copy(splitShadowSat = it)) }, onValueChangeFinished = { viewModel.commitHistoryCheckpoint() }, valueRange = 0f..0.6f, step = 0.02f, defaultValue = 0f, valueDisplay = "${(tc.splitShadowSat * 100).toInt()}%")
                                StudioSlider(title = "صبغة الإضاءات", value = tc.splitHighlightHue, onValueChange = { viewModel.setToneCurveState(tc.copy(splitHighlightHue = it)) }, onValueChangeFinished = { viewModel.commitHistoryCheckpoint() }, valueRange = 0f..360f, step = 5f, defaultValue = 40f, valueDisplay = "${tc.splitHighlightHue.toInt()}°")
                                StudioSlider(title = "تشبع الإضاءات", value = tc.splitHighlightSat, onValueChange = { viewModel.setToneCurveState(tc.copy(splitHighlightSat = it)) }, onValueChangeFinished = { viewModel.commitHistoryCheckpoint() }, valueRange = 0f..0.6f, step = 0.02f, defaultValue = 0f, valueDisplay = "${(tc.splitHighlightSat * 100).toInt()}%")
                            }
                        }
                        else -> ColorGradingWheelsPanel(
                            state = state,
                            onToggleColorGrading = { viewModel.setColorGradingEnabled(it) },
                            onLiftChange = { r, g, b -> viewModel.setColorGradingLift(r, g, b) },
                            onGammaChange = { r, g, b -> viewModel.setColorGradingGamma(r, g, b) },
                            onGainChange = { r, g, b -> viewModel.setColorGradingGain(r, g, b) },
                            onResetColorGrading = { viewModel.resetColorGrading() },
                            onSliderChangeFinished = { viewModel.commitHistoryCheckpoint() }
                        )
                    }
                }

                // HUB 1: فلاتر (1-tap Looks + Custom User Presets)
                1 -> Column(modifier = Modifier.fillMaxWidth()) {
                    app.xrtm8.athar.ui.panels.background.UserPresetsStrip(
                        state = state,
                        onApplyPreset = { preset ->
                            viewModel.applyUserPhotoPreset(preset)
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FilmPresetSwatchStrip(
                        selectedPreset = state.filmPreset,
                        filmPresetIntensity = state.filmPresetIntensity,
                        previewThumbnailBitmap = null,
                        onSelectFilmPreset = { viewModel.setFilmPreset(it) },
                        onFilmPresetIntensityChange = { viewModel.setFilmPresetIntensity(it) },
                        onSliderChangeFinished = { viewModel.commitHistoryCheckpoint() }
                    )
                }

                // HUB 2: مؤثرات (Glow/Grain/Glitch + Optical Lens)
                2 -> Column(modifier = Modifier.fillMaxWidth()) {
                    SubModeRow(
                        items = listOf(
                            Triple(0, "سينمائي وجلِتش", state.cinematicGlowState.isEnabled || state.filmGrainState.isEnabled || state.glitchEffectState.isEnabled),
                            Triple(1, "عدسة بصرية", state.opticalLensState.isEnabled)
                        ),
                        selected = fxMode,
                        onSelect = { fxMode = it }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (fxMode == 0) {
                        CinematicEffectsPanel(
                            glowState = state.cinematicGlowState, grainState = state.filmGrainState, glitchState = state.glitchEffectState,
                            onGlowChange = { viewModel.setCinematicGlow(it) }, onRangeChange = { viewModel.setCinematicRange(it) },
                            onSpreadChange = { viewModel.setCinematicSpread(it) }, onWarmthChange = { viewModel.setCinematicWarmth(it) },
                            onStyleChange = { viewModel.setCinematicStyle(it) }, onResetGlow = { viewModel.resetCinematicGlow() },
                            onGrainChange = { viewModel.setFilmGrain(it) }, onGrainSizeChange = { viewModel.setFilmGrainSize(it) },
                            onGrainRoughnessChange = { viewModel.setFilmGrainRoughness(it) }, onResetGrain = { viewModel.resetFilmGrain() },
                            onGlitchRgbSplitChange = { viewModel.setGlitchRgbSplit(it) }, onGlitchSliceJitterChange = { viewModel.setGlitchSliceJitter(it) },
                            onGlitchScanlinesChange = { viewModel.setGlitchScanlines(it) }, onGlitchNoiseChange = { viewModel.setGlitchNoise(it) },
                            onGlitchPixelateChange = { viewModel.setGlitchPixelate(it) }, onRandomizeGlitchSeed = { viewModel.randomizeGlitchSeed() },
                            onResetGlitch = { viewModel.resetGlitchEffect() }, onSliderChangeFinished = { viewModel.commitHistoryCheckpoint() }
                        )
                    } else {
                        FilmLensStripSection(
                            opticalLensState = state.opticalLensState,
                            onOpticalLensChange = { viewModel.setOpticalLensState(it) },
                            onSliderChangeFinished = { viewModel.commitHistoryCheckpoint() }
                        )
                    }
                }

                // HUB 3: خلفية (Canvas, Gradient Scrim, Collage, Masks, Pattern)
                else -> Column(modifier = Modifier.fillMaxWidth()) {
                    SubModeRow(
                        items = listOf(
                            Triple(0, "الكانفاس", state.backgroundImageUri != null || state.solidBgColorLong != null || state.isTransparentBg),
                            Triple(1, "تدرج", state.gradientScrim.isEnabled),
                            Triple(2, "كولاج", state.collageState.isEnabled),
                            Triple(3, "أقنعة", state.maskState.isEnabled && (!state.maskState.activeMaskId.isNullOrEmpty() || !state.maskState.customMaskUri.isNullOrEmpty() || state.maskState.blackGradient.isEffectActive)),
                            Triple(4, "باترن", state.patternState.isEnabled)
                        ),
                        selected = bgMode,
                        onSelect = { bgMode = it },
                        scrollable = true
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    when (bgMode) {
                        0 -> CanvasFramingSection(
                            state = state, onAspectRatioChange = { viewModel.setAspectRatio(it) },
                            onToggleGridGuides = { viewModel.toggleGridGuides() }, onPickImage = onPickImage, onRemoveImage = onRemoveImage,
                            onToggleFramingMode = { viewModel.toggleFramingMode(it) },
                            onBgPhotoOffsetXChange = { viewModel.setBgPhotoOffset(it, state.bgPhotoOffsetY) },
                            onBgPhotoOffsetYChange = { viewModel.setBgPhotoOffset(state.bgPhotoOffsetX, it) },
                            onBgPhotoScaleChange = { viewModel.setBgPhotoScale(it) },
                            onToggleTransparent = { viewModel.setTransparentBg(it) }, onSelectSolidBgColor = { viewModel.setSolidBgColor(it) },
                            onSliderChangeFinished = { viewModel.commitHistoryCheckpoint() }
                        )
                        1 -> GradientScrimSection(
                            state = state, onToggleGradientScrim = { viewModel.setGradientScrimEnabled(it) },
                            onGradientScrimDirectionChange = { viewModel.setGradientScrimDirection(it) },
                            onGradientScrimColorChange = { viewModel.setGradientScrimColor(it) },
                            onGradientScrimOpacityChange = { viewModel.setGradientScrimOpacity(it) },
                            onGradientScrimMidpointChange = { viewModel.setGradientScrimMidpoint(it) },
                            onSliderChangeFinished = { viewModel.commitHistoryCheckpoint() }
                        )
                        2 -> CollagePanel(
                            state = state.collageState, onLayoutChange = { viewModel.setCollageLayout(it) },
                            onSelectCell = { viewModel.selectCollageCell(it) }, onPickCellPhoto = onPickCollagePhoto,
                            onSpacingChange = { viewModel.setCollageSpacing(it) }, onCornerRadiusChange = { viewModel.setCollageCornerRadius(it) },
                            onFrameColorChange = { viewModel.setCollageFrameColor(it) }, onResetCollage = { viewModel.resetCollage() },
                            onCellOffsetYChange = { id, y -> viewModel.setCollageCellPhotoOffset(id, state.collageState.cells.find { it.id == id }?.photoOffsetX ?: 0f, y) },
                            onCellOffsetXChange = { id, x -> viewModel.setCollageCellPhotoOffset(id, x, state.collageState.cells.find { it.id == id }?.photoOffsetY ?: 0f) },
                            onCellScaleChange = { id, s -> viewModel.setCollageCellPhotoScale(id, s) },
                            onResetCellFraming = { viewModel.resetCollageCellFraming(it) }, onRemoveCellPhoto = { viewModel.removeCollageCellPhoto(it) },
                            isFramingMode = state.isFramingMode, onToggleFramingMode = { viewModel.toggleFramingMode(it) },
                            onRotateCell90 = { viewModel.rotateCollageCell90(it) }, onToggleCellFlipH = { viewModel.toggleCollageCellFlipH(it) },
                            onToggleCellFlipV = { viewModel.toggleCollageCellFlipV(it) },
                            onSwapCellWithNext = { viewModel.swapCollageCellWithNext(it) },
                            onBatchPickPhotos = { uris -> viewModel.fillCollageWithPhotos(uris, context) },
                            onSliderChangeFinished = { viewModel.commitHistoryCheckpoint() }
                        )
                        3 -> MaskPanel(
                            state = state.maskState, onSelectMask = { viewModel.selectMask(it) }, onPickCustomMask = onPickCustomMask,
                            onOpacityChange = { viewModel.setMaskOpacity(it) }, onContrastChange = { viewModel.setMaskContrast(it) },
                            onToggleInvert = { viewModel.toggleMaskInvert() }, onTintColorChange = { viewModel.setMaskTintColor(it) },
                            onToggleLuminanceMode = { viewModel.toggleMaskLuminanceMode() }, onBlendModeChange = { viewModel.setMaskBlendMode(it) },
                            onHueShiftChange = { viewModel.setMaskHueShift(it) }, onOffsetXChange = { viewModel.setMaskOffsetX(it) },
                            onOffsetYChange = { viewModel.setMaskOffsetY(it) }, onScaleChange = { viewModel.setMaskScale(it) },
                            onToggleFlipH = { viewModel.toggleMaskFlipH() }, onToggleFlipV = { viewModel.toggleMaskFlipV() },
                            onRotate90 = { viewModel.rotateMask90() }, onToggleBlackGradient = { viewModel.setBlackGradientEnabled(it) },
                            onBlackGradientOpacityChange = { viewModel.setBlackGradientOpacity(it) },
                            onBlackGradientPlacementChange = { viewModel.setBlackGradientPlacement(it) },
                            onBlackGradientCoverageChange = { viewModel.setBlackGradientCoverage(it) },
                            onResetMask = { viewModel.resetMask() }, onSliderChangeFinished = { viewModel.commitHistoryCheckpoint() },
                            onSoftnessChange = { viewModel.setMaskSoftness(it) }, onWarmthChange = { viewModel.setMaskWarmth(it) }
                        )
                        else -> PatternPanel(
                            state = state.patternState, onPatternTypeChange = { viewModel.setPatternType(it) },
                            onOpacityChange = { viewModel.setPatternOpacity(it) }, onScaleChange = { viewModel.setPatternScale(it) },
                            onBlendModeChange = { viewModel.setPatternBlendMode(it) }, onToggleLightTint = { viewModel.setPatternLightTint(it) },
                            onCustomColorChange = { viewModel.setPatternCustomColor(it) },
                            onRotationChange = { viewModel.setPatternRotation(it) },
                            onResetPattern = { viewModel.resetPattern() }, onSliderChangeFinished = { viewModel.commitHistoryCheckpoint() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubModeRow(
    items: List<Triple<Int, String, Boolean>>,
    selected: Int,
    onSelect: (Int) -> Unit,
    scrollable: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val colors = LocalAtharColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (idx, label, isActive) ->
            val isSelected = selected == idx
            Box(
                modifier = Modifier
                    .then(if (!scrollable) Modifier.weight(1f) else Modifier)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) colors.elevated else colors.surface)
                    .border(
                        width = if (isSelected) 1.dp else 0.5.dp,
                        color = if (isSelected) colors.accentInk else colors.border,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(idx)
                    }
                    .padding(horizontal = if (scrollable) 12.dp else 6.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Text(
                        text = label,
                        color = if (isSelected) colors.accentInk else colors.textSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                    if (isActive && !isSelected) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(colors.accentInk)
                        )
                    }
                }
            }
        }
    }
}

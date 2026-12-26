package app.xrtm8.athar.ui.panels

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import app.xrtm8.athar.model.ArabicFontFamily
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.CustomFont
import app.xrtm8.athar.model.KashidaMode
import app.xrtm8.athar.model.ShapeLayerConfig
import app.xrtm8.athar.model.TextAlignOption
import app.xrtm8.athar.typography.AtharFontManager
import app.xrtm8.athar.ui.panels.effects.ShapePropertiesPanel
import app.xrtm8.athar.ui.panels.typography.*
import app.xrtm8.athar.ui.theme.*

/**
 * Organized Typography Panel using Progressive Disclosure (4 crisp sub-tabs):
 * - أساسي: Edit Text + Fonts + Formatting + Size/Box Width
 * - كشيدة: Smart Kashida & Stretch controls
 * - تباعد: Line/Letter spacing + Opacity + Curved Text
 * - متقدم: OpenType Stylistic Sets, Swash, Ligatures, Word Spacing
 * Eliminates the endless 7-section vertical scroll wall while preserving 100% of features.
 */
@Composable
fun TypographyPanel(
    state: CanvasState,
    onOpenTextEditor: () -> Unit,
    onOpenFontBrowser: () -> Unit,
    onSelectFont: (ArabicFontFamily) -> Unit,
    customFonts: List<CustomFont> = emptyList(),
    onSelectCustomFont: (CustomFont) -> Unit = {},
    onFontWeightChange: (Int) -> Unit = {},
    onFontSizeChange: (Float) -> Unit,
    onJustifyLines: () -> Unit,
    onToggleBold: () -> Unit,
    onToggleItalic: () -> Unit,
    onToggleUnderline: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onLetterSpacingChange: (Float) -> Unit,
    onLineSpacingChange: (Float) -> Unit,
    onTextAlignChange: (TextAlignOption) -> Unit,
    onBoxWidthRatioChange: (Float) -> Unit = {},
    onStretchLevelChange: (Int) -> Unit = {},
    onKashidaModeChange: (KashidaMode) -> Unit = {},
    onTargetIndexChange: (Int) -> Unit = {},
    onToggleCurvedText: (Boolean) -> Unit = {},
    onCurveAngleChange: (Float) -> Unit = {},
    onAutoBalanceBlock: (() -> Unit)? = null,
    onStylisticSetChange: (Int) -> Unit = {},
    onToggleSwash: (Boolean) -> Unit = {},
    onToggleDiscretionaryLigatures: (Boolean) -> Unit = {},
    onWordSpacingChange: (Float) -> Unit = {},
    onUpdateShape: ((ShapeLayerConfig) -> Unit)? = null,
    onImageOverlayCornerRadiusChange: ((Float) -> Unit)? = null,
    onImageOverlayBlendModeChange: ((app.xrtm8.athar.model.LayerBlendMode) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onSliderChangeFinished: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = LocalAtharColors.current

    if (state.activeLayer.isImageOverlay) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(0.5.dp, colors.border, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "خصائص طبقة الصورة / الشعار",
                color = colors.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            app.xrtm8.athar.ui.components.StudioSlider(
                title = "الشفافية",
                value = state.activeLayer.textOpacity.coerceIn(0.1f, 1f),
                onValueChange = onOpacityChange,
                onValueChangeFinished = onSliderChangeFinished,
                valueRange = 0.1f..1.0f,
                step = 0.02f,
                defaultValue = 1.0f,
                valueDisplay = "${(state.activeLayer.textOpacity * 100).toInt()}%"
            )
            if (onImageOverlayCornerRadiusChange != null) {
                app.xrtm8.athar.ui.components.StudioSlider(
                    title = "استدارة الحواف",
                    value = state.activeLayer.imageOverlayCornerRadius.coerceIn(0f, 120f),
                    onValueChange = onImageOverlayCornerRadiusChange,
                    onValueChangeFinished = onSliderChangeFinished,
                    valueRange = 0f..120f,
                    step = 2f,
                    defaultValue = 0f,
                    valueDisplay = "${state.activeLayer.imageOverlayCornerRadius.toInt()}"
                )
            }
            if (onImageOverlayBlendModeChange != null) {
                Text(
                    text = "نمط المزج",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    app.xrtm8.athar.model.LayerBlendMode.entries.take(4).forEach { mode ->
                        val sel = state.activeLayer.blendMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) colors.accentFill else colors.elevated)
                                .border(0.5.dp, if (sel) colors.accentFill else colors.border, RoundedCornerShape(8.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onImageOverlayBlendModeChange(mode)
                                }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.labelAr,
                                color = if (sel) colors.onAccent else colors.textSecondary,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        return
    }

    if (state.activeLayer.shapeConfig.isShape) {
        if (onUpdateShape != null) {
            ShapePropertiesPanel(
                shapeConfig = state.activeLayer.shapeConfig,
                opacity = state.textOpacity,
                onUpdateShape = onUpdateShape,
                onOpacityChange = onOpacityChange,
                onSliderChangeFinished = onSliderChangeFinished,
                modifier = modifier
            )
        } else {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .background(colors.surface, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "الطبقة المحددة هي شكل هندسي. استخدم تبويب «الموضع» أو «الطبقات» لتعديلها.",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }
        }
        return
    }

    val supportedFeatures = remember(state.selectedFont, state.customFontPath) {
        AtharFontManager.getSupportedOpenTypeFeatures(context, state.selectedFont, state.customFontPath)
    }

    var typoSubTab by remember { mutableIntStateOf(0) } // 0: أساسي, 1: كشيدة, 2: تباعد, 3: متقدم
    val hasKashidaActive = state.stretchLevel > 0
    val hasSpacingActive = state.isCurved || kotlin.math.abs(state.letterSpacing) > 0.01f || state.textOpacity < 0.99f
    val hasAdvancedActive = state.stylisticSet > 0 || state.enableSwash || state.enableDiscretionaryLigatures || kotlin.math.abs(state.wordSpacing) > 0.01f

    Column(modifier = modifier.fillMaxWidth()) {
        // Quick Edit Text Trigger always accessible
        TypographyEditorTrigger(
            rawText = state.rawText,
            onOpenTextEditor = onOpenTextEditor
        )

        Spacer(modifier = Modifier.height(8.dp))

        // 4 Clean Sub-Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(colors.surface)
                .border(0.5.dp, colors.border, RoundedCornerShape(11.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf(
                Triple(0, "أساسي", false),
                Triple(1, "كشيدة", hasKashidaActive),
                Triple(2, "تباعد", hasSpacingActive),
                Triple(3, "متقدم", hasAdvancedActive)
            ).forEach { (idx, title, isActive) ->
                val isSelected = typoSubTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) colors.accentFill else Color.Transparent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            typoSubTab = idx
                        }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            color = if (isSelected) colors.onAccent else colors.textSecondary,
                            fontSize = 11.sp,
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

        Spacer(modifier = Modifier.height(10.dp))

        AnimatedContent(
            targetState = typoSubTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "TypographySubTabs"
        ) { tab ->
            when (tab) {
                0 -> Column(modifier = Modifier.fillMaxWidth()) {
                    TypographyFontSection(
                        selectedFont = state.selectedFont,
                        onSelectFont = onSelectFont,
                        onOpenFontBrowser = onOpenFontBrowser,
                        fontWeight = state.activeLayer.fontWeight,
                        isBold = state.isBold,
                        customFontPath = state.customFontPath,
                        customFontName = state.activeLayer.customFontName,
                        customFonts = customFonts,
                        onSelectCustomFont = onSelectCustomFont,
                        onFontWeightChange = onFontWeightChange
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TypographyFormattingRow(
                        isBold = state.isBold,
                        isItalic = state.isItalic,
                        isUnderline = state.isUnderline,
                        textAlign = state.textAlign,
                        hasMultiline = state.rawText.contains("\n") || state.displayText.contains("\n"),
                        onToggleBold = onToggleBold,
                        onToggleItalic = onToggleItalic,
                        onToggleUnderline = onToggleUnderline,
                        onTextAlignChange = onTextAlignChange,
                        onJustifyLines = onJustifyLines,
                        onAutoBalanceBlock = onAutoBalanceBlock,
                        paragraphBalanceMode = state.activeLayer.paragraphBalanceMode
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TypographyMetricsSection(
                        fontSize = state.fontSize,
                        boxWidthRatio = state.boxWidthRatio,
                        onFontSizeChange = onFontSizeChange,
                        onBoxWidthRatioChange = onBoxWidthRatioChange,
                        onSliderChangeFinished = onSliderChangeFinished
                    )
                }

                1 -> TypographyKashidaSection(
                    rawText = state.rawText,
                    stretchLevel = state.stretchLevel,
                    kashidaMode = state.kashidaMode,
                    kashidaTargetIndex = state.kashidaTargetIndex,
                    onStretchLevelChange = onStretchLevelChange,
                    onKashidaModeChange = onKashidaModeChange,
                    onTargetIndexChange = onTargetIndexChange,
                    onSliderChangeFinished = onSliderChangeFinished
                )

                2 -> TypographySpacingSection(
                    lineSpacingMultiplier = state.lineSpacingMultiplier,
                    letterSpacing = state.letterSpacing,
                    textOpacity = state.textOpacity,
                    isCurved = state.isCurved,
                    curveAngle = state.curveAngle,
                    onLineSpacingChange = onLineSpacingChange,
                    onLetterSpacingChange = onLetterSpacingChange,
                    onOpacityChange = onOpacityChange,
                    onToggleCurvedText = onToggleCurvedText,
                    onCurveAngleChange = onCurveAngleChange,
                    onSliderChangeFinished = onSliderChangeFinished
                )

                else -> TypographyOpenTypeSection(
                    stylisticSet = state.stylisticSet,
                    enableSwash = state.enableSwash,
                    enableDiscretionaryLigatures = state.enableDiscretionaryLigatures,
                    wordSpacing = state.wordSpacing,
                    onStylisticSetChange = onStylisticSetChange,
                    onToggleSwash = onToggleSwash,
                    onToggleDiscretionaryLigatures = onToggleDiscretionaryLigatures,
                    onWordSpacingChange = onWordSpacingChange,
                    onSliderChangeFinished = onSliderChangeFinished,
                    supportedFeatures = supportedFeatures
                )
            }
        }
    }
}

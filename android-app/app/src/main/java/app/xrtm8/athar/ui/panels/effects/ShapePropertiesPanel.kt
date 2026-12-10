package app.xrtm8.athar.ui.panels.effects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.ShapeLayerConfig
import app.xrtm8.athar.model.ShapeType
import app.xrtm8.athar.ui.components.StudioSlider
import app.xrtm8.athar.ui.dialogs.CustomColorPickerDialog
import app.xrtm8.athar.ui.theme.LocalAtharColors

/**
 * Dedicated Shape Layer editor panel for rectangles, circles, frames, and dividers.
 */
@Composable
fun ShapePropertiesPanel(
    shapeConfig: ShapeLayerConfig,
    opacity: Float,
    onUpdateShape: (ShapeLayerConfig) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onSliderChangeFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val colors = LocalAtharColors.current
    var pickerTarget by remember { mutableStateOf<String?>(null) }

    val defaultConfig = remember(shapeConfig.type) {
        when (shapeConfig.type) {
            ShapeType.DIVIDER_H -> ShapeLayerConfig(type = ShapeType.DIVIDER_H, widthRatio = 0.55f, heightRatio = 0.02f, strokeWidth = 2f)
            ShapeType.DIVIDER_V -> ShapeLayerConfig(type = ShapeType.DIVIDER_V, widthRatio = 0.02f, heightRatio = 0.45f, strokeWidth = 2f)
            ShapeType.CIRCLE -> ShapeLayerConfig(type = ShapeType.CIRCLE, widthRatio = 0.35f, heightRatio = 0.35f)
            ShapeType.FRAME -> ShapeLayerConfig(type = ShapeType.FRAME, widthRatio = 0.85f, heightRatio = 0.85f, isFilled = false, isStroked = true, strokeWidth = 2f)
            else -> ShapeLayerConfig(type = shapeConfig.type, widthRatio = 0.50f, heightRatio = 0.14f, cornerRadius = 12f)
        }
    }

    val isDivider = shapeConfig.type == ShapeType.DIVIDER_H || shapeConfig.type == ShapeType.DIVIDER_V
    val isFrame = shapeConfig.type == ShapeType.FRAME
    val palette = listOf(0xFFE5C07BL, 0xFFFFFFFFL, 0xFF000000L, 0xFF9E1B42L, 0xFF1E3A5FL, 0xFF1F6F54L)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "خصائص الشكل: ${shapeConfig.type.labelAr}",
            color = colors.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold
        )

        if (shapeConfig.type != ShapeType.DIVIDER_V) {
            StudioSlider(
                title = if (shapeConfig.type == ShapeType.CIRCLE) "حجم الدائرة" else "العرض",
                value = shapeConfig.widthRatio * 100f,
                onValueChange = { onUpdateShape(shapeConfig.copy(widthRatio = (it / 100f).coerceIn(0.05f, 1.0f))) },
                onValueChangeFinished = onSliderChangeFinished,
                valueRange = 5f..100f,
                step = 2f,
                defaultValue = defaultConfig.widthRatio * 100f,
                valueDisplay = "${(shapeConfig.widthRatio * 100f).toInt()}%"
            )
        }

        if (shapeConfig.type != ShapeType.CIRCLE && shapeConfig.type != ShapeType.DIVIDER_H) {
            val minH = if (shapeConfig.type == ShapeType.DIVIDER_V) 5f else 2f
            StudioSlider(
                title = "الارتفاع",
                value = shapeConfig.heightRatio * 100f,
                onValueChange = { onUpdateShape(shapeConfig.copy(heightRatio = (it / 100f).coerceIn(minH / 100f, 1.0f))) },
                onValueChangeFinished = onSliderChangeFinished,
                valueRange = minH..100f,
                step = 2f,
                defaultValue = defaultConfig.heightRatio * 100f,
                valueDisplay = "${(shapeConfig.heightRatio * 100f).toInt()}%"
            )
        }

        if (shapeConfig.type != ShapeType.CIRCLE && !isDivider) {
            StudioSlider(
                title = "استدارة الزوايا",
                value = shapeConfig.cornerRadius,
                onValueChange = { onUpdateShape(shapeConfig.copy(cornerRadius = it.coerceIn(0f, 64f))) },
                onValueChangeFinished = onSliderChangeFinished,
                valueRange = 0f..64f,
                step = 2f,
                defaultValue = defaultConfig.cornerRadius,
                valueDisplay = "${shapeConfig.cornerRadius.toInt()} dp",
                icon = Icons.Default.RoundedCorner
            )
        }

        if (!isFrame && !isDivider) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("تعبئة داخلية (Fill)", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                Switch(
                    checked = shapeConfig.isFilled,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUpdateShape(shapeConfig.copy(isFilled = it))
                        onSliderChangeFinished?.invoke()
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = colors.onAccent, checkedTrackColor = colors.accentFill),
                    modifier = Modifier.height(24.dp)
                )
            }
            if (shapeConfig.isFilled) {
                ShapeColorStrip(
                    selectedColorLong = shapeConfig.fillColorLong,
                    palette = palette,
                    onSelect = {
                        onUpdateShape(shapeConfig.copy(fillColorLong = it))
                        onSliderChangeFinished?.invoke()
                    },
                    onOpenPicker = { pickerTarget = "fill" }
                )
            }
        }

        if (!isFrame && !isDivider) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("إطار خارجي (Stroke)", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                Switch(
                    checked = shapeConfig.isStroked,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUpdateShape(shapeConfig.copy(isStroked = it))
                        onSliderChangeFinished?.invoke()
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = colors.onAccent, checkedTrackColor = colors.accentFill),
                    modifier = Modifier.height(24.dp)
                )
            }
        }

        if (isFrame || isDivider || shapeConfig.isStroked) {
            StudioSlider(
                title = if (isDivider) "سماكة الخط" else "سماكة الإطار",
                value = shapeConfig.strokeWidth,
                onValueChange = { onUpdateShape(shapeConfig.copy(strokeWidth = it.coerceIn(1f, 24f))) },
                onValueChangeFinished = onSliderChangeFinished,
                valueRange = 1f..24f,
                step = 1f,
                defaultValue = defaultConfig.strokeWidth,
                valueDisplay = "${shapeConfig.strokeWidth.toInt()} dp",
                icon = Icons.Default.BorderColor
            )
            if (isFrame || isDivider || shapeConfig.isStroked) {
                val activeStrokeColor = if (isDivider && !shapeConfig.isStroked) shapeConfig.fillColorLong else shapeConfig.strokeColorLong
                ShapeColorStrip(
                    selectedColorLong = activeStrokeColor,
                    palette = palette,
                    onSelect = { col ->
                        val updated = if (isDivider) {
                            shapeConfig.copy(isStroked = true, strokeColorLong = col, fillColorLong = col)
                        } else {
                            shapeConfig.copy(strokeColorLong = col)
                        }
                        onUpdateShape(updated)
                        onSliderChangeFinished?.invoke()
                    },
                    onOpenPicker = { pickerTarget = "stroke" }
                )
            }
        }

        StudioSlider(
            title = "الشفافية",
            value = opacity,
            onValueChange = onOpacityChange,
            onValueChangeFinished = onSliderChangeFinished,
            valueRange = 0.1f..1.0f,
            step = 0.05f,
            defaultValue = 1.0f,
            valueDisplay = "${(opacity * 100).toInt()}%",
            icon = Icons.Default.Opacity
        )
    }

    if (pickerTarget != null) {
        val isFill = pickerTarget == "fill"
        CustomColorPickerDialog(
            initialColorLong = if (isFill) shapeConfig.fillColorLong else shapeConfig.strokeColorLong,
            title = if (isFill) "لون تعبئة الشكل" else "لون إطار الشكل",
            onColorSelected = { chosen ->
                val updated = if (isFill) shapeConfig.copy(fillColorLong = chosen) else shapeConfig.copy(strokeColorLong = chosen)
                onUpdateShape(updated)
                onSliderChangeFinished?.invoke()
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null }
        )
    }
}

@Composable
private fun ShapeColorStrip(
    selectedColorLong: Long,
    palette: List<Long>,
    onSelect: (Long) -> Unit,
    onOpenPicker: () -> Unit
) {
    val colors = LocalAtharColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(colors.accentSoft)
                .border(1.dp, colors.accentFill, CircleShape)
                .clickable(onClick = onOpenPicker),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Add, contentDescription = "لون مخصص", tint = colors.accentInk, modifier = Modifier.size(15.dp))
        }
        palette.forEach { cLong ->
            val isSel = selectedColorLong == cLong
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(cLong))
                    .border(if (isSel) 2.dp else 0.75.dp, if (isSel) colors.accentFill else colors.border, CircleShape)
                    .clickable { onSelect(cLong) }
            )
        }
    }
}

package app.xrtm8.athar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.ui.theme.*

/**
 * Professional 3-Way Color Grading Studio Component:
 * - Lift (Shadows / المناطق المعتمة)
 * - Gamma (Midtones / النغمات المتوسطة)
 * - Gain (Highlights / الإضاءات العالية)
 * Real-time Skia 5x4 ColorMatrix mathematical grading.
 */
@Composable
fun ColorGradingWheelsPanel(
    state: CanvasState,
    onToggleColorGrading: (Boolean) -> Unit,
    onLiftChange: (r: Float, g: Float, b: Float) -> Unit,
    onGammaChange: (r: Float, g: Float, b: Float) -> Unit,
    onGainChange: (r: Float, g: Float, b: Float) -> Unit,
    onResetColorGrading: () -> Unit,
    onSliderChangeFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val colors = LocalAtharColors.current

    Column(modifier = modifier.fillMaxWidth()) {
        // Master Activation Switch & Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = if (state.colorGradingEnabled) colors.accentInk else colors.textMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "التدريج اللوني السينمائي (Lift / Gamma / Gain)",
                    color = if (state.colorGradingEnabled) colors.textPrimary else colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.colorGradingEnabled) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onResetColorGrading()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "إعادة ضبط",
                            tint = colors.textMuted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                Switch(
                    checked = state.colorGradingEnabled,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleColorGrading(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accentFill,
                        uncheckedThumbColor = colors.textMuted,
                        uncheckedTrackColor = colors.surface
                    ),
                    modifier = Modifier.height(24.dp)
                )
            }
        }

        if (state.colorGradingEnabled) {
            Spacer(modifier = Modifier.height(10.dp))

            // 1. Lift (Shadows)
            ColorToneChannelSection(
                title = "🌒 الظلال (Lift / Shadows)",
                red = state.liftRed,
                green = state.liftGreen,
                blue = state.liftBlue,
                onValuesChange = onLiftChange,
                onSliderChangeFinished = onSliderChangeFinished
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 2. Gamma (Midtones)
            ColorToneChannelSection(
                title = "🌓 النغمات الوسطى (Gamma / Midtones)",
                red = state.gammaRed,
                green = state.gammaGreen,
                blue = state.gammaBlue,
                onValuesChange = onGammaChange,
                onSliderChangeFinished = onSliderChangeFinished
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 3. Gain (Highlights)
            ColorToneChannelSection(
                title = "🌔 الإضاءات العالية (Gain / Highlights)",
                red = state.gainRed,
                green = state.gainGreen,
                blue = state.gainBlue,
                onValuesChange = onGainChange,
                onSliderChangeFinished = onSliderChangeFinished
            )
        }
    }
}

@Composable
private fun ColorToneChannelSection(
    title: String,
    red: Float,
    green: Float,
    blue: Float,
    onValuesChange: (r: Float, g: Float, b: Float) -> Unit,
    onSliderChangeFinished: (() -> Unit)?
) {
    val colors = LocalAtharColors.current
    val hasChanges = kotlin.math.abs(red) > 0.005f || kotlin.math.abs(green) > 0.005f || kotlin.math.abs(blue) > 0.005f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasChanges) {
                    Text(
                        text = "إعادة",
                        color = colors.accentInk,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                onValuesChange(0f, 0f, 0f)
                                onSliderChangeFinished?.invoke()
                            }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "R:${(red * 100).toInt()}% G:${(green * 100).toInt()}% B:${(blue * 100).toInt()}%",
                    color = colors.accentInk,
                    fontSize = 9.5.sp
                )
            }
        }

        StudioSlider(
            title = "أحمر",
            value = red,
            onValueChange = { onValuesChange(it, green, blue) },
            onValueChangeFinished = onSliderChangeFinished,
            valueRange = -0.5f..0.5f,
            step = 0.02f,
            defaultValue = 0f,
            accentColor = Color(0xFFFF5252),
            valueDisplay = "${if (red > 0f) "+" else ""}${(red * 100).toInt()}%"
        )

        StudioSlider(
            title = "أخضر",
            value = green,
            onValueChange = { onValuesChange(red, it, blue) },
            onValueChangeFinished = onSliderChangeFinished,
            valueRange = -0.5f..0.5f,
            step = 0.02f,
            defaultValue = 0f,
            accentColor = Color(0xFF69F0AE),
            valueDisplay = "${if (green > 0f) "+" else ""}${(green * 100).toInt()}%"
        )

        StudioSlider(
            title = "أزرق",
            value = blue,
            onValueChange = { onValuesChange(red, green, it) },
            onValueChangeFinished = onSliderChangeFinished,
            valueRange = -0.5f..0.5f,
            step = 0.02f,
            defaultValue = 0f,
            accentColor = Color(0xFF448AFF),
            valueDisplay = "${if (blue > 0f) "+" else ""}${(blue * 100).toInt()}%"
        )
    }
}

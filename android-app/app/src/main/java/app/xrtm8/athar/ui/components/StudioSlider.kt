package app.xrtm8.athar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.ui.theme.LocalAtharColors
import kotlin.math.abs

/**
 * High-precision studio slider with reliable double-tap reset (on thumb/track, badge, or title),
 * default anchor indicator, tap-to-edit numeric input, hold-to-repeat micro buttons, and full theme parity.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioSlider(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    valueDisplay: String = String.format(java.util.Locale.US, "%.2f", value),
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    step: Float = (valueRange.endInclusive - valueRange.start) / 20f,
    steps: Int = 0,
    defaultValue: Float? = null,
    accentColor: Color? = null,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val colors = LocalAtharColors.current
    val accent = accentColor ?: colors.accentFill
    val accentText = accentColor ?: colors.accentInk

    val resolvedDefault = (defaultValue ?: when {
        0f in valueRange -> 0f
        valueRange.start > 0f && 1f in valueRange -> 1f
        else -> (valueRange.start + valueRange.endInclusive) / 2f
    }).coerceIn(valueRange.start, valueRange.endInclusive)

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-5f)
    val isModified = abs(value - resolvedDefault) > (span * 0.008f)

    var showNumericDialog by remember { mutableStateOf(false) }

    val currentVal by rememberUpdatedState(value)
    val currentDefault by rememberUpdatedState(resolvedDefault)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)

    fun triggerReset() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        currentOnChange(currentDefault)
        currentOnFinished?.invoke()
    }

    val interactionSource = remember { MutableInteractionSource() }
    val sliderColors = SliderDefaults.colors(
        thumbColor = accent,
        activeTrackColor = accent,
        inactiveTrackColor = colors.elevated,
        activeTickColor = colors.canvas,
        inactiveTickColor = colors.border
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(6.dp))
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { triggerReset() })
                    }
                    .padding(vertical = 2.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentText,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Value Badge with hold-to-repeat micro buttons + tap-to-edit + double-tap reset
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isModified) colors.accentSoft else colors.surface)
                    .border(0.5.dp, if (isModified) colors.borderActive else colors.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 3.dp, vertical = 1.dp)
            ) {
                MicroStepButton(
                    icon = Icons.Default.Remove,
                    contentDescription = "إنقاص",
                    enabled = value > valueRange.start,
                    activeTint = colors.textSecondary,
                    inactiveTint = colors.textMuted.copy(alpha = 0.4f),
                    onStep = {
                        currentOnChange((currentVal - step).coerceIn(valueRange.start, valueRange.endInclusive))
                    },
                    onStepFinished = { currentOnFinished?.invoke() }
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { showNumericDialog = true },
                                onDoubleTap = { triggerReset() }
                            )
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    if (isModified) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(accentText)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = valueDisplay,
                        color = if (isModified) accentText else colors.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                MicroStepButton(
                    icon = Icons.Default.Add,
                    contentDescription = "زيادة",
                    enabled = value < valueRange.endInclusive,
                    activeTint = colors.textSecondary,
                    inactiveTint = colors.textMuted.copy(alpha = 0.4f),
                    onStep = {
                        currentOnChange((currentVal + step).coerceIn(valueRange.start, valueRange.endInclusive))
                    },
                    onStepFinished = { currentOnFinished?.invoke() }
                )
            }
        }

        // Slider container intercepts double-taps in stable parent coordinates before M3 Slider shifts thumb
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(valueRange) {
                    var lastTapTime = 0L
                    var lastTapX = 0f

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val downTime = System.currentTimeMillis()
                        val downPos = down.position
                        val slop = viewConfiguration.touchSlop
                        val doubleTapWindow = viewConfiguration.doubleTapTimeoutMillis.coerceAtLeast(350L)
                        val isSecondTap = (downTime - lastTapTime) <= doubleTapWindow &&
                            abs(downPos.x - lastTapX) <= 36.dp.toPx()

                        if (isSecondTap) {
                            down.consume()
                        }

                        var movedBeyondSlop = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (abs(change.position.x - downPos.x) > slop ||
                                abs(change.position.y - downPos.y) > slop
                            ) {
                                movedBeyondSlop = true
                            }
                            if (isSecondTap) {
                                change.consume()
                            }
                            if (!change.pressed) break
                        }

                        val upTime = System.currentTimeMillis()
                        val wasQuickTap = !movedBeyondSlop && (upTime - downTime) < 300L
                        if (isSecondTap && wasQuickTap) {
                            lastTapTime = 0L
                            triggerReset()
                        } else if (wasQuickTap && !isSecondTap) {
                            lastTapTime = upTime
                            lastTapX = downPos.x
                        } else {
                            lastTapTime = 0L
                        }
                    }
                }
        ) {
            // Subtle default-value anchor dot on the track
            val defaultNorm = ((resolvedDefault - valueRange.start) / span).coerceIn(0f, 1f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padPx = 10.dp.toPx()
                val usableW = (size.width - 2f * padPx).coerceAtLeast(1f)
                val anchorX = padPx + defaultNorm * usableW
                drawCircle(
                    color = colors.textMuted.copy(alpha = 0.55f),
                    radius = 2.5.dp.toPx(),
                    center = Offset(anchorX, size.height / 2f)
                )
            }

            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = { newVal ->
                    if (steps > 0 && newVal.toInt() != value.toInt()) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onValueChange(newVal)
                },
                onValueChangeFinished = onValueChangeFinished,
                valueRange = valueRange,
                steps = steps,
                interactionSource = interactionSource,
                colors = sliderColors,
                modifier = Modifier.fillMaxWidth().height(34.dp)
            )
        }
    }

    if (showNumericDialog) {
        SliderNumericInputDialog(
            title = title,
            currentValue = value,
            defaultValue = resolvedDefault,
            valueRange = valueRange,
            onConfirm = { newVal ->
                currentOnChange(newVal)
                currentOnFinished?.invoke()
            },
            onDismiss = { showNumericDialog = false }
        )
    }
}

@Composable
fun StudioSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float = (range.endInclusive - range.start) / 20f,
    defaultValue: Float? = null,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null
) = StudioSlider(
    title = title,
    value = value,
    valueRange = range,
    valueDisplay = String.format(java.util.Locale.US, "%.2f", value),
    step = step,
    defaultValue = defaultValue,
    onValueChange = onValueChange,
    onValueChangeFinished = onValueChangeFinished
)

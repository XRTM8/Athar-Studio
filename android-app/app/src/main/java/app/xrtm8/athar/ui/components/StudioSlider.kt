package app.xrtm8.athar.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.ui.theme.*
import kotlin.math.abs

/**
 * High-precision luxury studio slider with numeric badge, micro-increment buttons,
 * double-tap thumb/badge reset to default, and haptic feedback.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
    onValueChangeFinished: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val isAmoledWhite = LocalAmoledWhite.current
    val titleColor = if (isAmoledWhite) DarkText else PureWhite
    val badgeBg = if (isAmoledWhite) WhiteSurfaceElevated else GlassSurface
    val badgeBorder = if (isAmoledWhite) WhiteBorder else GlassBorder
    val activeIconTint = if (isAmoledWhite) DarkTextMuted else MutedWhite
    val inactiveIconTint = if (isAmoledWhite) DarkTextSubtle else SubtleGray
    val inactiveTrack = if (isAmoledWhite) WhiteSurfaceActive else GlassSurface
    val activeTick = if (isAmoledWhite) AmoledWhite else AmoledBlack
    val resolvedDefault = (defaultValue ?: when {
        0f in valueRange -> 0f
        valueRange.start > 0f && 1f in valueRange -> 1f
        else -> (valueRange.start + valueRange.endInclusive) / 2f
    }).coerceIn(valueRange.start, valueRange.endInclusive)
    val interactionSource = remember { MutableInteractionSource() }
    val sliderColors = SliderDefaults.colors(
        thumbColor = CherryAccent,
        activeTrackColor = CherryAccent,
        inactiveTrackColor = inactiveTrack,
        activeTickColor = activeTick,
        inactiveTickColor = badgeBorder
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = CherryAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Value Badge with micro-adjust buttons
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeBg)
                    .border(0.5.dp, badgeBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                // Micro decrement button
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable {
                            val newVal = (value - step).coerceIn(valueRange.start, valueRange.endInclusive)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onValueChange(newVal)
                            onValueChangeFinished?.invoke()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "إنقاص",
                        tint = if (value > valueRange.start) activeIconTint else inactiveIconTint,
                        modifier = Modifier.size(12.dp)
                    )
                }

                Text(
                    text = valueDisplay,
                    color = CherryAccent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .combinedClickable(
                            onClick = {},
                            onDoubleClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onValueChange(resolvedDefault)
                                onValueChangeFinished?.invoke()
                            }
                        )
                        .padding(horizontal = 4.dp)
                )

                // Micro increment button
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable {
                            val newVal = (value + step).coerceIn(valueRange.start, valueRange.endInclusive)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onValueChange(newVal)
                            onValueChangeFinished?.invoke()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "زيادة",
                        tint = if (value < valueRange.endInclusive) activeIconTint else inactiveIconTint,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        Slider(
            value = value,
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
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = interactionSource,
                    colors = sliderColors,
                    modifier = Modifier.pointerInput(resolvedDefault) {
                        var lastTapTime = 0L
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val downTime = System.currentTimeMillis()
                            var movedTooMuch = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val upPos = change.position
                                if (abs(upPos.x - down.position.x) > 14f || abs(upPos.y - down.position.y) > 14f) {
                                    movedTooMuch = true
                                }
                                if (!change.pressed) break
                            }
                            val tapDuration = System.currentTimeMillis() - downTime
                            if (!movedTooMuch && tapDuration < 240L) {
                                val now = System.currentTimeMillis()
                                if (now - lastTapTime < 340L) {
                                    lastTapTime = 0L
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onValueChange(resolvedDefault)
                                    onValueChangeFinished?.invoke()
                                } else {
                                    lastTapTime = now
                                }
                            }
                        }
                    }
                )
            },
            modifier = Modifier.fillMaxWidth().height(32.dp)
        )
    }
}

@Composable
fun StudioSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float = (range.endInclusive - range.start) / 20f,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null
) = StudioSlider(
    title = title,
    value = value,
    valueRange = range,
    valueDisplay = String.format(java.util.Locale.US, "%.2f", value),
    step = step,
    onValueChange = onValueChange,
    onValueChangeFinished = onValueChangeFinished
)

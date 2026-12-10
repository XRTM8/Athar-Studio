package app.xrtm8.athar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.ui.theme.LocalAtharColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Micro-adjustment button with single-tap step and hold-to-repeat acceleration.
 */
@Composable
internal fun MicroStepButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    activeTint: Color,
    inactiveTint: Color,
    onStep: () -> Unit,
    onStepFinished: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnStep by rememberUpdatedState(onStep)
    val currentOnFinished by rememberUpdatedState(onStepFinished)
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    down.consume()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnStep()

                    val repeatJob = scope.launch {
                        delay(380L)
                        while (true) {
                            if (!currentEnabled) break
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnStep()
                            delay(75L)
                        }
                    }

                    try {
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.id == down.id && it.pressed })
                    } finally {
                        repeatJob.cancel()
                        currentOnFinished()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) activeTint else inactiveTint,
            modifier = Modifier.size(13.dp)
        )
    }
}

/**
 * Quick exact numeric input dialog triggered by tapping the slider value badge.
 */
@Composable
internal fun SliderNumericInputDialog(
    title: String,
    currentValue: Float,
    defaultValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAtharColors.current
    val isIntegerLike = (valueRange.endInclusive - valueRange.start) >= 10f
    var text by remember(currentValue) {
        val formatted = if (isIntegerLike && kotlin.math.abs(currentValue - currentValue.toInt()) < 0.01f) {
            currentValue.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", currentValue).trimEnd('0').trimEnd('.')
        }
        mutableStateOf(formatted)
    }

    fun submit() {
        val parsed = text.trim().replace(',', '.').toFloatOrNull()
        if (parsed != null) {
            onConfirm(parsed.coerceIn(valueRange.start, valueRange.endInclusive))
        }
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(18.dp),
        title = {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "النطاق: ${formatRangeEdge(valueRange.start)} .. ${formatRangeEdge(valueRange.endInclusive)}",
                    color = colors.textMuted,
                    fontSize = 11.5.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (valueRange.start < 0f) {
                        OutlinedButton(
                            onClick = {
                                val trimmed = text.trim()
                                text = if (trimmed.startsWith("-")) trimmed.drop(1) else "-$trimmed"
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text("+/-", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentFill,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = {
                        onConfirm(defaultValue)
                        onDismiss()
                    }) {
                        Text("إرجاع للافتراضي", color = colors.accentInk, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { submit() },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentFill),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("تطبيق", color = colors.onAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = colors.textSecondary)
            }
        }
    )
}

private fun formatRangeEdge(v: Float): String {
    return if (kotlin.math.abs(v - v.toInt()) < 0.005f) v.toInt().toString()
    else String.format(Locale.US, "%.2f", v)
}

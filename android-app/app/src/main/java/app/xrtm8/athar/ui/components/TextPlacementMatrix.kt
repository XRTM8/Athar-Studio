package app.xrtm8.athar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.TextAlignOption
import app.xrtm8.athar.ui.theme.LocalAtharColors
import kotlin.math.abs

/**
 * High-precision 9-Point Spatial Canvas Positioning Matrix + 4-Way Micro-Nudge D-Pad.
 */
@Composable
fun TextPlacementMatrix(
    normOffsetX: Float,
    normOffsetY: Float,
    onSnapPosition: (normX: Float, normY: Float, align: TextAlignOption) -> Unit,
    onNudgeOffset: (deltaX: Float, deltaY: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val colors = LocalAtharColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "شبكة المحاذاة الفورية:",
                color = colors.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "X: ${(normOffsetX * 100).toInt()}%  Y: ${(normOffsetY * 100).toInt()}%",
                    color = colors.accentInk,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: 9-Point Matrix Grid (3x3)
            Column(
                modifier = Modifier.weight(1.35f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val rows = listOf(
                    listOf(
                        Triple(0.28f, -0.30f, "أعلى يمين" to TextAlignOption.RIGHT),
                        Triple(0.0f, -0.30f, "أعلى" to TextAlignOption.CENTER),
                        Triple(-0.28f, -0.30f, "أعلى يسار" to TextAlignOption.LEFT)
                    ),
                    listOf(
                        Triple(0.28f, 0.0f, "يمين" to TextAlignOption.RIGHT),
                        Triple(0.0f, 0.0f, "مركز" to TextAlignOption.CENTER),
                        Triple(-0.28f, 0.0f, "يسار" to TextAlignOption.LEFT)
                    ),
                    listOf(
                        Triple(0.28f, 0.30f, "أسفل يمين" to TextAlignOption.RIGHT),
                        Triple(0.0f, 0.30f, "أسفل" to TextAlignOption.CENTER),
                        Triple(-0.28f, 0.30f, "أسفل يسار" to TextAlignOption.LEFT)
                    )
                )

                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        row.forEach { (x, y, meta) ->
                            val (label, align) = meta
                            val isSnapped = abs(normOffsetX - x) < 0.05f &&
                                abs(normOffsetY - y) < 0.05f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSnapped) colors.accentFill else colors.recessed)
                                    .border(0.5.dp, if (isSnapped) colors.accentFill else colors.border, RoundedCornerShape(6.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSnapPosition(x, y, align)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSnapped) colors.onAccent else colors.textPrimary,
                                    fontSize = 9.sp,
                                    fontWeight = if (isSnapped) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Right: 4-Way Micro-Nudge D-Pad
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(0.85f)
            ) {
                NudgeArrowButton(Icons.Default.KeyboardArrowUp, "أعلى") {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNudgeOffset(0f, -0.015f)
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        NudgeArrowButton(Icons.Default.KeyboardArrowLeft, "يسار") {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNudgeOffset(-0.015f, 0f)
                        }

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.recessed)
                                .border(0.5.dp, colors.borderActive, RoundedCornerShape(8.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSnapPosition(0f, 0f, TextAlignOption.CENTER)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✦", color = colors.accentInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        NudgeArrowButton(Icons.Default.KeyboardArrowRight, "يمين") {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNudgeOffset(0.015f, 0f)
                        }
                    }
                }

                NudgeArrowButton(Icons.Default.KeyboardArrowDown, "أسفل") {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNudgeOffset(0f, 0.015f)
                }
            }
        }
    }
}

@Composable
private fun NudgeArrowButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = LocalAtharColors.current
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.recessed)
            .border(0.5.dp, colors.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
    }
}

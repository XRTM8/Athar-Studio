package app.xrtm8.athar.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.ui.theme.CherryAccent
import app.xrtm8.athar.ui.theme.LocalAtharColors
import app.xrtm8.athar.ui.theme.PureWhite

/**
 * Compact floating contextual pill displayed over the canvas instead of a persistent full-width strip.
 * Frees up vertical canvas real estate while keeping common layer actions one tap away.
 */
@Composable
fun FloatingLayerActionPill(
    visible: Boolean,
    state: CanvasState,
    hasCopiedStyle: Boolean,
    onAddTextLayer: () -> Unit,
    onEditActiveLayer: () -> Unit,
    onDuplicateLayer: () -> Unit,
    onDeleteLayer: () -> Unit,
    onPasteStyle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val colors = LocalAtharColors.current
    val active = state.activeLayer
    val isShape = active.shapeConfig.isShape

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(22.dp))
                .background(colors.elevated.copy(alpha = 0.90f))
                .border(0.75.dp, colors.border.copy(alpha = 0.9f), RoundedCornerShape(22.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            // Primary Add Text CTA
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(CherryAccent)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAddTextLayer()
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة نص", tint = PureWhite, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("نص", color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .width(0.5.dp)
                    .height(18.dp)
                    .background(colors.border)
            )

            // Quick Edit Active
            FloatingPillIcon(
                icon = if (isShape) Icons.Default.Tune else Icons.Default.Edit,
                contentDescription = if (isShape) "خصائص الشكل" else "تعديل النص",
                tint = colors.textPrimary,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onEditActiveLayer()
                }
            )

            // Duplicate
            FloatingPillIcon(
                icon = Icons.Default.ContentCopy,
                contentDescription = "تكرار",
                tint = colors.textPrimary,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDuplicateLayer()
                }
            )

            // Paste Style (appears only when user copied a style)
            if (hasCopiedStyle && !isShape) {
                FloatingPillIcon(
                    icon = Icons.Default.ContentPaste,
                    contentDescription = "لصق النمط",
                    tint = colors.accentInk,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPasteStyle()
                    }
                )
            }

            // Delete (only when more than 1 layer exists)
            if (state.layers.size > 1) {
                FloatingPillIcon(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "حذف",
                    tint = colors.danger,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDeleteLayer()
                    }
                )
            }
        }
    }
}

@Composable
private fun FloatingPillIcon(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
    }
}

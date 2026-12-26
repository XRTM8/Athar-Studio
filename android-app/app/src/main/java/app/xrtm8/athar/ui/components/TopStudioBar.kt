package app.xrtm8.athar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import app.xrtm8.athar.ui.theme.*

/**
 * Clean, fixed-layout Studio Top Bar (zero horizontal scrolling, >= 40dp touch targets).
 * Primary always-visible actions: Back | Undo/Redo | Layers (with count) | More (menu) | Export.
 */
@Composable
fun TopStudioBar(
    canUndo: Boolean,
    canRedo: Boolean,
    isLocked: Boolean,
    showGrid: Boolean,
    onOpenProjects: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleLock: () -> Unit,
    onResetTransform: () -> Unit,
    onExportClick: () -> Unit,
    onTogglePreview: () -> Unit,
    onBackToHome: (() -> Unit)? = null,
    onToggleTheme: (() -> Unit)? = null,
    layerCount: Int = 1,
    onOpenLayersManager: (() -> Unit)? = null,
    onSaveProject: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val colors = LocalAtharColors.current
    val strings = LocalAtharStrings.current
    val parentLayoutDirection = LocalLayoutDirection.current
    var showOverflowMenu by remember { mutableStateOf(false) }

    val ctaContainer = if (colors.isLight) DarkText else PureWhite
    val ctaContent = if (colors.isLight) PureWhite else AmoledBlack

    // Keep the top studio chrome strictly LTR (Back left, Undo/Redo, Layers/More/Export right)
    // while preserving the active language's direction for the Dock and content.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 1. Back
        if (onBackToHome != null) {
            TopBarIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = strings.backToHome,
                tint = colors.textPrimary,
                bg = colors.surface,
                border = colors.border,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBackToHome()
                }
            )
        }

        // 2. Undo / Redo Pill (always visible, never scrolled off-screen)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                .padding(horizontal = 2.dp)
        ) {
            IconButton(
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onUndo() },
                enabled = canUndo,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = strings.undo,
                    tint = if (canUndo) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(0.5.dp)
                    .height(18.dp)
                    .background(colors.border)
            )
            IconButton(
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onRedo() },
                enabled = canRedo,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = strings.redo,
                    tint = if (canRedo) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // 3. Layers Button with Count Badge
        if (onOpenLayersManager != null) {
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenLayersManager()
                    }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = strings.layers,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "$layerCount",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 4. Overflow Menu (Secondary tools neatly organized)
        Box {
            TopBarIconButton(
                icon = Icons.Default.MoreVert,
                contentDescription = strings.more,
                tint = if (showGrid || isLocked) colors.accentInk else colors.textPrimary,
                bg = colors.surface,
                border = if (showGrid || isLocked) colors.borderActive else colors.border,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showOverflowMenu = true
                }
            )

            DropdownMenu(
                expanded = showOverflowMenu,
                onDismissRequest = { showOverflowMenu = false },
                modifier = Modifier
                    .background(colors.elevated)
                    .border(0.75.dp, colors.border, RoundedCornerShape(12.dp))
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides parentLayoutDirection) {
                if (onSaveProject != null) {
                    DropdownMenuItem(
                        text = { Text(strings.saveProject, color = colors.textPrimary, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Save, null, tint = colors.accentInk, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; onSaveProject() }
                    )
                }
                DropdownMenuItem(
                    text = { Text(strings.myProjects, color = colors.textPrimary, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.FolderOpen, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp)) },
                    onClick = { showOverflowMenu = false; onOpenProjects() }
                )
                HorizontalDivider(color = colors.border, thickness = 0.5.dp)
                DropdownMenuItem(
                    text = { Text(strings.fullPreview, color = colors.textPrimary, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Fullscreen, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp)) },
                    onClick = { showOverflowMenu = false; onTogglePreview() }
                )
                DropdownMenuItem(
                    text = { Text(if (showGrid) strings.hideGrid else strings.showGrid, color = colors.textPrimary, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            if (showGrid) Icons.Default.GridOn else Icons.Default.GridOff,
                            null,
                            tint = if (showGrid) colors.accentInk else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = { showOverflowMenu = false; onToggleGrid() }
                )
                DropdownMenuItem(
                    text = { Text(if (isLocked) strings.unlockLayer else strings.lockLayer, color = colors.textPrimary, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                            null,
                            tint = if (isLocked) colors.accentInk else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = { showOverflowMenu = false; onToggleLock() }
                )
                DropdownMenuItem(
                    text = { Text(strings.centerElement, color = colors.textPrimary, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.FilterCenterFocus, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp)) },
                    onClick = { showOverflowMenu = false; onResetTransform() }
                )
                if (onToggleTheme != null) {
                    HorizontalDivider(color = colors.border, thickness = 0.5.dp)
                    DropdownMenuItem(
                        text = { Text(if (colors.isLight) strings.darkMode else strings.lightMode, color = colors.textPrimary, fontSize = 13.sp) },
                        leadingIcon = {
                            Icon(
                                if (colors.isLight) Icons.Default.DarkMode else Icons.Default.LightMode,
                                null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = { showOverflowMenu = false; onToggleTheme() }
                    )
                }
                }
            }
        }

        // 5. Primary Export CTA
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onExportClick()
            },
            colors = ButtonDefaults.buttonColors(containerColor = ctaContainer, contentColor = ctaContent),
            shape = RoundedCornerShape(20.dp),
            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 0.dp),
            modifier = Modifier.height(40.dp)
        ) {
            Icon(Icons.Default.IosShare, contentDescription = null, tint = ctaContent, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(text = strings.export, color = ctaContent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
    }
}

@Composable
private fun TopBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
    bg: androidx.compose.ui.graphics.Color,
    border: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
    }
}

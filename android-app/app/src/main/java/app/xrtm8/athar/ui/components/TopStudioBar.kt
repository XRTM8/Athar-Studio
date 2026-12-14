package app.xrtm8.athar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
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
import app.xrtm8.athar.ui.theme.*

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
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isAmoledWhite = LocalAmoledWhite.current

    val barBackground = if (isAmoledWhite) AmoledWhite else Color(0xFF0A0A0A)
    val barBorder = if (isAmoledWhite) WhiteBorder else Color(0xFF222222)
    val primaryText = if (isAmoledWhite) DarkText else PureWhite
    val secondaryText = if (isAmoledWhite) DarkTextMuted else Color(0xFF8E8E93)
    val subtleIcon = if (isAmoledWhite) DarkTextSubtle else Color(0xFF6E6E73)
    val pillBackground = if (isAmoledWhite) WhiteSurface else Color(0xFF161616)
    val pillBorder = if (isAmoledWhite) WhiteBorder else Color(0xFF222222)
    val ctaContainer = if (isAmoledWhite) DarkText else PureWhite
    val ctaContent = if (isAmoledWhite) PureWhite else AmoledBlack

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(barBackground.copy(alpha = 0.96f))
            .border(width = 1.dp, color = barBorder, shape = RoundedCornerShape(24.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // Start: Back to Home & Project Switcher
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBackToHome != null) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(pillBackground)
                            .border(1.dp, pillBorder, CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBackToHome()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "العودة للرئيسية",
                            tint = primaryText,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenProjects()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = "مشاريعي",
                        tint = primaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Center: Horizontally scrollable quick-controls pill so 360dp screens never squish
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(pillBackground)
                    .border(1.dp, pillBorder, RoundedCornerShape(16.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                IconButton(
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onUndo() },
                    enabled = canUndo,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "تراجع", tint = if (canUndo) primaryText else subtleIcon.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
                }

                IconButton(
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onRedo() },
                    enabled = canRedo,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "إعادة", tint = if (canRedo) primaryText else subtleIcon.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
                }

                IconButton(
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onTogglePreview() },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Fullscreen, contentDescription = "معاينة التصميم", tint = primaryText, modifier = Modifier.size(17.dp))
                }

                IconButton(
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onToggleGrid() },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(if (showGrid) Icons.Default.GridOn else Icons.Default.GridOff, contentDescription = "الشبكة", tint = if (showGrid) BurgundyInkDark else subtleIcon, modifier = Modifier.size(16.dp))
                }

                IconButton(
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onToggleLock() },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription = "قفل", tint = if (isLocked) BurgundyInkDark else subtleIcon, modifier = Modifier.size(16.dp))
                }

                IconButton(
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onResetTransform() },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.FilterCenterFocus, contentDescription = "توسيط", tint = secondaryText, modifier = Modifier.size(16.dp))
                }

                if (onToggleTheme != null) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleTheme()
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = if (isAmoledWhite) Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = "تبديل الثيم",
                            tint = secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // End: High-contrast ZOETX-style monochrome Export CTA
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onExportClick()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ctaContainer, contentColor = ctaContent),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.IosShare, contentDescription = null, tint = ctaContent, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "تصدير", color = ctaContent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

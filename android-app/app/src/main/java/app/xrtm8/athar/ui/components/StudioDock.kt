package app.xrtm8.athar.ui.components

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
import app.xrtm8.athar.ui.theme.*

data class DockTabItem(
    val index: Int,
    val title: String,
    val icon: ImageVector
)

val STUDIO_DOCK_TABS = listOf(
    DockTabItem(0, "النص", Icons.Default.TextFields),
    DockTabItem(1, "المظهر", Icons.Default.AutoAwesome),
    DockTabItem(2, "الصورة", Icons.Default.Tune),
    DockTabItem(3, "الموضع", Icons.Default.OpenWith)
)

/**
 * Contextual Studio Dock with active-effect indicators and generous touch targets.
 * Adapts the first tab automatically when a Shape layer is selected.
 */
@Composable
fun StudioDock(
    selectedTab: Int,
    isPanelExpanded: Boolean,
    onTabSelected: (Int) -> Unit,
    isShapeSelected: Boolean = false,
    hasActivePhotoEffects: Boolean = false,
    hasActiveLayerEffects: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val colors = LocalAtharColors.current
    val strings = LocalAtharStrings.current
    val dockBg = if (colors.isLight) GlassBackgroundWhite else GlassBackground
    val dockBorder = if (colors.isLight) WhiteBorder else GlassBorder

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(dockBg)
            .border(width = 0.75.dp, color = dockBorder, shape = RoundedCornerShape(20.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        STUDIO_DOCK_TABS.forEach { tab ->
            val isSelected = selectedTab == tab.index && isPanelExpanded
            val displayTitle = when (tab.index) {
                0 -> if (isShapeSelected) strings.tabShape else strings.tabText
                1 -> strings.tabStyle
                2 -> strings.tabPhoto
                else -> strings.tabPosition
            }
            val displayIcon = if (tab.index == 0 && isShapeSelected) Icons.Default.CropSquare else tab.icon
            val showActiveDot = (tab.index == 2 && hasActivePhotoEffects) || (tab.index == 1 && hasActiveLayerEffects)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isSelected) colors.textPrimary.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTabSelected(tab.index)
                    }
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = displayIcon,
                        contentDescription = displayTitle,
                        tint = if (isSelected) colors.textPrimary else colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    if (showActiveDot) {
                        Box(
                            modifier = Modifier
                                .offset(x = 4.dp, y = (-2).dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(colors.accentInk)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = displayTitle,
                    color = if (isSelected) colors.textPrimary else colors.textSecondary,
                    fontSize = 10.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

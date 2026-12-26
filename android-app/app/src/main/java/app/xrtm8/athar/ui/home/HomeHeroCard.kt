package app.xrtm8.athar.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.CanvasAspectRatio
import app.xrtm8.athar.ui.theme.*

@Composable
fun HomeHeroCard(
    isAmoledWhite: Boolean,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    subtleTextColor: Color,
    cardBorder: Color,
    selectedAspectRatio: CanvasAspectRatio,
    onSelectAspectRatio: (CanvasAspectRatio) -> Unit,
    onStartDesign: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val strings = LocalAtharStrings.current

    val heroBg = if (isAmoledWhite) WhiteSurface else StudioSurface
    val heroBorderColor = cardBorder
    val ctaContainer = if (isAmoledWhite) DarkText else PureWhite
    val ctaContent = if (isAmoledWhite) PureWhite else AmoledBlack

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(heroBg)
            .border(
                width = 1.dp,
                color = heroBorderColor,
                shape = RoundedCornerShape(22.dp)
            )
            .padding(18.dp)
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (isAmoledWhite) WhiteSurfaceElevated else StudioSurfaceElevated)
                            .border(0.75.dp, heroBorderColor, CircleShape)
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = primaryTextColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = strings.newProject,
                            color = primaryTextColor,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.newProjectSubtitle,
                            color = subtleTextColor,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = strings.chooseAspectRatio,
                color = secondaryTextColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CanvasAspectRatio.entries.forEach { ratio ->
                    val isSelected = selectedAspectRatio == ratio
                    val ratioLabel = if (strings.isEnglish) {
                        when (ratio) {
                            CanvasAspectRatio.STORY_9_16 -> "Story 9:16"
                            CanvasAspectRatio.SQUARE_1_1 -> "Square 1:1"
                            CanvasAspectRatio.PORTRAIT_4_5 -> "Portrait 4:5"
                            CanvasAspectRatio.LANDSCAPE_16_9 -> "Wide 16:9"
                            CanvasAspectRatio.WALLPAPER_9_19_5 -> "Wallpaper"
                            CanvasAspectRatio.PRINT_A4 -> "Print A4"
                            CanvasAspectRatio.FREE -> "Free"
                        }
                    } else ratio.label
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) if (isAmoledWhite) WhiteSurfaceActive else StudioSurfaceActive else if (isAmoledWhite) WhiteSurfaceElevated else StudioSurfaceElevated.copy(alpha = 0.6f))
                            .border(
                                if (isSelected) 1.dp else 0.5.dp,
                                if (isSelected) primaryTextColor.copy(alpha = 0.7f) else heroBorderColor,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectAspectRatio(ratio)
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = ratioLabel,
                            color = if (isSelected) primaryTextColor else secondaryTextColor,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = onStartDesign,
                colors = ButtonDefaults.buttonColors(containerColor = ctaContainer, contentColor = ctaContent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = strings.startDesign,
                        color = ctaContent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = ctaContent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

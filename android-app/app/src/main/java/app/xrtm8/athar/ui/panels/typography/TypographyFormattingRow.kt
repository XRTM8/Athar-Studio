package app.xrtm8.athar.ui.panels.typography

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.ParagraphBalanceMode
import app.xrtm8.athar.model.TextAlignOption
import app.xrtm8.athar.ui.theme.*

@Composable
fun TypographyFormattingRow(
    isBold: Boolean,
    isItalic: Boolean,
    isUnderline: Boolean,
    textAlign: TextAlignOption,
    hasMultiline: Boolean,
    onToggleBold: () -> Unit,
    onToggleItalic: () -> Unit,
    onToggleUnderline: () -> Unit,
    onTextAlignChange: (TextAlignOption) -> Unit,
    onJustifyLines: () -> Unit,
    onAutoBalanceBlock: (() -> Unit)? = null,
    paragraphBalanceMode: ParagraphBalanceMode = ParagraphBalanceMode.NONE,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isAmoledWhite = LocalAmoledWhite.current
    val chipBg = if (isAmoledWhite) WhiteSurfaceElevated else GlassSurface
    val chipBorder = if (isAmoledWhite) WhiteBorder else GlassBorder
    val primaryText = if (isAmoledWhite) DarkText else PureWhite
    val mutedIcon = if (isAmoledWhite) DarkTextMuted else MutedWhite
    val subtleIcon = if (isAmoledWhite) DarkTextSubtle else SubtleGray

    Column(modifier = modifier.fillMaxWidth()) {
        // Equal-Width Arabic Paragraph Justification Button (always visible)
        val isJustifyActive = hasMultiline && paragraphBalanceMode == ParagraphBalanceMode.JUSTIFY
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (hasMultiline) {
                    onJustifyLines()
                } else {
                    Toast.makeText(context, "أضف سطراً جديداً (Enter) لتفعيل موازنة أطوال الأسطر", Toast.LENGTH_SHORT).show()
                }
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isJustifyActive) CherryAccent else chipBg
            ),
            shape = RoundedCornerShape(10.dp),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (isJustifyActive) CherryAccent else CherryAccent.copy(alpha = 0.5f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .alpha(if (hasMultiline) 1f else 0.55f)
        ) {
            Icon(
                imageVector = Icons.Default.FormatAlignJustify,
                contentDescription = null,
                tint = if (isJustifyActive) PureWhite else CherryAccent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "موازنة أطوال الأسطر بالتساوي (كشيدة متزنة)",
                color = if (isJustifyActive) PureWhite else primaryText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Styling Chips: Bold, Italic, Underline + Paragraph Flow (Right/Center/Left)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Text Styling
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isBold) CherryAccent else chipBg)
                        .border(0.5.dp, if (isBold) CherryAccent else chipBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleBold()
                        }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.FormatBold,
                        contentDescription = "عريض",
                        tint = if (isBold) PureWhite else mutedIcon,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isItalic) CherryAccent else chipBg)
                        .border(0.5.dp, if (isItalic) CherryAccent else chipBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleItalic()
                        }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.FormatItalic,
                        contentDescription = "مائل",
                        tint = if (isItalic) PureWhite else mutedIcon,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isUnderline) CherryAccent else chipBg)
                        .border(0.5.dp, if (isUnderline) CherryAccent else chipBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleUnderline()
                        }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.FormatUnderlined,
                        contentDescription = "تسطير",
                        tint = if (isUnderline) PureWhite else mutedIcon,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Text Flow / RTL Alignment Options
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(chipBg)
                    .border(0.5.dp, chipBorder, RoundedCornerShape(10.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf(
                    TextAlignOption.RIGHT to Icons.AutoMirrored.Filled.FormatAlignRight,
                    TextAlignOption.CENTER to Icons.Default.FormatAlignCenter,
                    TextAlignOption.LEFT to Icons.AutoMirrored.Filled.FormatAlignLeft
                ).forEach { (align, icon) ->
                    val isSelected = textAlign == align
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) CherryAccent else Color.Transparent)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTextAlignChange(align)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            icon,
                            contentDescription = align.label,
                            tint = if (isSelected) PureWhite else subtleIcon,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (onAutoBalanceBlock != null) {
            val isBalanceActive = hasMultiline && paragraphBalanceMode == ParagraphBalanceMode.BALANCE
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (hasMultiline) 1f else 0.55f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isBalanceActive) CherryAccent else chipBg)
                    .border(
                        0.5.dp,
                        if (isBalanceActive) CherryAccent else CherryAccent.copy(alpha = 0.5f),
                        RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (hasMultiline) {
                            onAutoBalanceBlock()
                        } else {
                            Toast.makeText(context, "أضف سطراً جديداً (Enter) لتفعيل محاذاة الأسطر بالمد", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FormatAlignJustify,
                        contentDescription = "محاذاة الأسطر بالمد",
                        tint = if (isBalanceActive) PureWhite else CherryAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "محاذاة الأسطر بالمد (ميزان الفقرة)",
                        color = if (isBalanceActive) PureWhite else CherryAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

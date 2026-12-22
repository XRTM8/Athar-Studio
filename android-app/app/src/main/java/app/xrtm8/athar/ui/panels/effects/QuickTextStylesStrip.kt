package app.xrtm8.athar.ui.panels.effects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import app.xrtm8.athar.ui.theme.LocalAtharColors

data class TextStyleCombo(
    val id: String,
    val label: String,
    val previewColor: Long,
    val previewBg: Long,
    val textColorLong: Long,
    val strokeWidth: Float = 0f,
    val strokeColorLong: Long = 0xFF000000L,
    val shadowRadius: Float = 12f,
    val shadowColorLong: Long = 0xAA000000L,
    val outerGlowRadius: Float = 0f,
    val outerGlowColorLong: Long = 0xFFE5C07BL,
    val isHollow: Boolean = false,
    val enableGlass: Boolean = false,
    val glassSolid: Boolean = false,
    val glassColorLong: Long = 0xFF0D0F14L,
    val glassOpacity: Float = 0.72f
)

val BUILTIN_TEXT_STYLE_COMBOS = listOf(
    TextStyleCombo(
        id = "clean_white",
        label = "أبيض ناعم",
        previewColor = 0xFFFFFFFFL,
        previewBg = 0xFF2C2C30L,
        textColorLong = 0xFFFFFFFFL,
        shadowRadius = 14f,
        shadowColorLong = 0x99000000L
    ),
    TextStyleCombo(
        id = "gold_luxe",
        label = "ذهبي دافئ",
        previewColor = 0xFFE5C07BL,
        previewBg = 0xFF1F1B14L,
        textColorLong = 0xFFE5C07BL,
        shadowRadius = 18f,
        shadowColorLong = 0xCC000000L,
        outerGlowRadius = 10f,
        outerGlowColorLong = 0xFFE5C07BL
    ),
    TextStyleCombo(
        id = "dark_label",
        label = "شريط داكن",
        previewColor = 0xFFFFFFFFL,
        previewBg = 0xFF111113L,
        textColorLong = 0xFFFFFFFFL,
        shadowRadius = 0f,
        enableGlass = true,
        glassSolid = true,
        glassColorLong = 0xFF111113L,
        glassOpacity = 0.88f
    ),
    TextStyleCombo(
        id = "light_label",
        label = "شريط فاتح",
        previewColor = 0xFF111113L,
        previewBg = 0xFFF5F5F5L,
        textColorLong = 0xFF111113L,
        shadowRadius = 0f,
        enableGlass = true,
        glassSolid = true,
        glassColorLong = 0xFFF5F5F5L,
        glassOpacity = 0.94f
    ),
    TextStyleCombo(
        id = "glass_soft",
        label = "زجاجي",
        previewColor = 0xFFFFFFFFL,
        previewBg = 0xFF2A2D34L,
        textColorLong = 0xFFFFFFFFL,
        shadowRadius = 8f,
        enableGlass = true,
        glassSolid = false,
        glassColorLong = 0xFF181A20L,
        glassOpacity = 0.58f
    ),
    TextStyleCombo(
        id = "outline_bold",
        label = "مفرّغ",
        previewColor = 0xFFFFFFFFL,
        previewBg = 0xFF1C1C1EL,
        textColorLong = 0xFFFFFFFFL,
        strokeWidth = 3f,
        strokeColorLong = 0xFFFFFFFFL,
        shadowRadius = 0f,
        isHollow = true
    ),
    TextStyleCombo(
        id = "ink_stroke",
        label = "محدّد",
        previewColor = 0xFFFFFFFFL,
        previewBg = 0xFF252528L,
        textColorLong = 0xFFFFFFFFL,
        strokeWidth = 4f,
        strokeColorLong = 0xFF111113L,
        shadowRadius = 10f
    ),
    TextStyleCombo(
        id = "neon_cyan",
        label = "توهج بارد",
        previewColor = 0xFF7DD3FCL,
        previewBg = 0xFF0E1B24L,
        textColorLong = 0xFFE0F2FEL,
        shadowRadius = 8f,
        outerGlowRadius = 22f,
        outerGlowColorLong = 0xFF38BDF8L
    )
)

/**
 * Compact 1-tap text style preset strip (Canva/Over style) for instant beginner results
 * while still leaving every granular control editable underneath.
 */
@Composable
fun QuickTextStylesStrip(
    onApplyStyle: (TextStyleCombo) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val colors = LocalAtharColors.current

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "أنماط سريعة",
            color = colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BUILTIN_TEXT_STYLE_COMBOS.forEach { combo ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface)
                        .border(0.75.dp, colors.border, RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onApplyStyle(combo)
                        }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(combo.previewBg))
                            .border(
                                width = if (combo.isHollow) 1.dp else 0.dp,
                                color = if (combo.isHollow) Color(combo.previewColor).copy(alpha = 0.7f) else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "أثر",
                            color = Color(combo.previewColor),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = combo.label,
                        color = colors.textSecondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

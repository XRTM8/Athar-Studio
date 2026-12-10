package app.xrtm8.athar.ui.dialogs.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.ArabicFontFamily
import app.xrtm8.athar.model.CustomFont
import app.xrtm8.athar.model.TextSpanStyle
import app.xrtm8.athar.typography.AtharFontManager
import app.xrtm8.athar.typography.RichTextSpanMapper
import app.xrtm8.athar.ui.components.StudioSlider
import app.xrtm8.athar.ui.dialogs.CustomColorPickerDialog
import app.xrtm8.athar.ui.theme.BurgundyAccent
import app.xrtm8.athar.ui.theme.CherryAccent
import app.xrtm8.athar.ui.theme.PureWhite

/**
 * Per-word rich text styling panel (Font/Scale, Highlight Pill, Text Color)
 * using LazyRow virtualization for the 39+ font picker.
 */
@Composable
fun SpanStylingControls(
    text: String,
    selMin: Int,
    selMax: Int,
    spans: List<TextSpanStyle>,
    customFonts: List<CustomFont>,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    cardBg: Color,
    cardBorder: Color,
    onUpdateSpans: (List<TextSpanStyle>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeSpanTab by remember { mutableIntStateOf(0) }
    var colorPickerTarget by remember { mutableStateOf<String?>(null) }

    val targetRange = RichTextSpanMapper.expandToWordBounds(text, selMin, selMax)
    val activeSpan = spans.find { it.start == targetRange.first && it.end == targetRange.last }
        ?: TextSpanStyle(start = targetRange.first, end = targetRange.last)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(0.5.dp, cardBorder, RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("الخط والحجم", "خلفية الكلمة", "لون النص").forEachIndexed { idx, title ->
                val selected = activeSpanTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) BurgundyAccent else Color.Transparent)
                        .border(0.5.dp, if (selected) BurgundyAccent else cardBorder, RoundedCornerShape(8.dp))
                        .clickable { activeSpanTab = idx }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (selected) PureWhite else secondaryTextColor,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (activeSpanTab) {
            0 -> SpanFontTab(
                activeSpan = activeSpan,
                customFonts = customFonts,
                spans = spans,
                primaryTextColor = primaryTextColor,
                cardBorder = cardBorder,
                context = context,
                onUpdateSpans = onUpdateSpans
            )

            1 -> SpanHighlightTab(
                activeSpan = activeSpan,
                spans = spans,
                secondaryTextColor = secondaryTextColor,
                cardBg = cardBg,
                cardBorder = cardBorder,
                onUpdateSpans = onUpdateSpans,
                onPickColor = { colorPickerTarget = it }
            )

            else -> SpanTextColorTab(
                activeSpan = activeSpan,
                spans = spans,
                secondaryTextColor = secondaryTextColor,
                cardBg = cardBg,
                cardBorder = cardBorder,
                onUpdateSpans = onUpdateSpans,
                onPickCustom = { colorPickerTarget = "text" }
            )
        }
    }

    if (colorPickerTarget != null) {
        val initColor = when (colorPickerTarget) {
            "highlight" -> activeSpan.highlightColorLong ?: 0xFFE5C07BL
            "border" -> activeSpan.highlightBorderColorLong ?: 0xFFFFFFFFL
            else -> activeSpan.textColorLong ?: 0xFFFFFFFFL
        }
        val title = when (colorPickerTarget) {
            "highlight" -> "لون خلفية الكلمة"
            "border" -> "لون إطار الخلفية"
            else -> "لون نص التحديد"
        }
        CustomColorPickerDialog(
            initialColorLong = initColor,
            title = title,
            onColorSelected = { chosen ->
                val updated = when (colorPickerTarget) {
                    "highlight" -> activeSpan.copy(highlightColorLong = chosen)
                    "border" -> activeSpan.copy(highlightBorderColorLong = chosen)
                    else -> activeSpan.copy(textColorLong = chosen)
                }
                onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, updated))
                colorPickerTarget = null
            },
            onDismiss = { colorPickerTarget = null }
        )
    }
}

@Composable
private fun SpanFontTab(
    activeSpan: TextSpanStyle,
    customFonts: List<CustomFont>,
    spans: List<TextSpanStyle>,
    primaryTextColor: Color,
    cardBorder: Color,
    context: android.content.Context,
    onUpdateSpans: (List<TextSpanStyle>) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "default") {
            val isDefaultFont = activeSpan.fontFamily == null && activeSpan.customFontPath.isNullOrBlank()
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isDefaultFont) CherryAccent.copy(alpha = 0.2f) else Color.Transparent)
                    .border(0.5.dp, if (isDefaultFont) CherryAccent else cardBorder, RoundedCornerShape(8.dp))
                    .clickable {
                        onUpdateSpans(
                            RichTextSpanMapper.upsertSpan(
                                spans,
                                activeSpan.copy(fontFamily = null, customFontPath = null, customFontName = null)
                            )
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text("افتراضي", color = primaryTextColor, fontSize = 11.sp)
            }
        }
        items(customFonts, key = { "cf_${it.id}" }) { cf ->
            val isSel = activeSpan.customFontPath == cf.filePath
            val cfFamily = remember(cf.filePath) {
                AtharFontManager.getComposeFontFamily(context, cf, cf.weightClass)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSel) CherryAccent.copy(alpha = 0.25f) else Color.Transparent)
                    .border(0.5.dp, if (isSel) CherryAccent else cardBorder, RoundedCornerShape(8.dp))
                    .clickable {
                        onUpdateSpans(
                            RichTextSpanMapper.upsertSpan(
                                spans,
                                activeSpan.copy(fontFamily = null, customFontPath = cf.filePath, customFontName = cf.name)
                            )
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(cf.name, fontFamily = cfFamily, color = primaryTextColor, fontSize = 11.sp)
            }
        }
        items(ArabicFontFamily.entries, key = { "bf_${it.name}" }) { font ->
            val isSel = activeSpan.fontFamily == font && activeSpan.customFontPath.isNullOrBlank()
            val composeFont = remember(font) {
                AtharFontManager.getComposeFontFamily(context, font, font.defaultWeight)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSel) CherryAccent.copy(alpha = 0.25f) else Color.Transparent)
                    .border(0.5.dp, if (isSel) CherryAccent else cardBorder, RoundedCornerShape(8.dp))
                    .clickable {
                        onUpdateSpans(
                            RichTextSpanMapper.upsertSpan(
                                spans,
                                activeSpan.copy(fontFamily = font, customFontPath = null, customFontName = null)
                            )
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(font.fontName, fontFamily = composeFont, color = primaryTextColor, fontSize = 11.sp)
            }
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val boldOn = activeSpan.isBold == true
        val italicOn = activeSpan.isItalic == true
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(if (boldOn) CherryAccent.copy(alpha = 0.25f) else Color.Transparent)
                .border(0.5.dp, if (boldOn) CherryAccent else cardBorder, RoundedCornerShape(8.dp))
                .clickable {
                    onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(isBold = if (boldOn) null else true)))
                }
                .padding(vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) { Text("عريض B", color = primaryTextColor, fontSize = 11.sp, fontWeight = FontWeight.Bold) }

        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(if (italicOn) CherryAccent.copy(alpha = 0.25f) else Color.Transparent)
                .border(0.5.dp, if (italicOn) CherryAccent else cardBorder, RoundedCornerShape(8.dp))
                .clickable {
                    onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(isItalic = if (italicOn) null else true)))
                }
                .padding(vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) { Text("مائل I", color = primaryTextColor, fontSize = 11.sp, fontStyle = FontStyle.Italic) }
    }
    StudioSlider(
        title = "الحجم النسبي",
        value = activeSpan.scaleMultiplier,
        onValueChange = { onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(scaleMultiplier = it))) },
        valueRange = 0.6f..1.8f,
        step = 0.05f,
        defaultValue = 1.0f,
        valueDisplay = "${(activeSpan.scaleMultiplier * 100).toInt()}%"
    )
    StudioSlider(
        title = "إزاحة السطر",
        value = activeSpan.baselineShift,
        onValueChange = { onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(baselineShift = it))) },
        valueRange = -0.25f..0.25f,
        step = 0.02f,
        defaultValue = 0f,
        valueDisplay = "${(activeSpan.baselineShift * 100).toInt()}%"
    )
}

@Composable
private fun SpanHighlightTab(
    activeSpan: TextSpanStyle,
    spans: List<TextSpanStyle>,
    secondaryTextColor: Color,
    cardBg: Color,
    cardBorder: Color,
    onUpdateSpans: (List<TextSpanStyle>) -> Unit,
    onPickColor: (String) -> Unit
) {
    val palette = listOf(
        0xFFE5C07BL, 0xFF9E1B32L, 0xFF1E3A5FL, 0xFF1F6F54L,
        0xFFF5EFE6L, 0xFF141414L, 0xFFD97706L, 0xFF7C3AEDL
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .border(0.5.dp, cardBorder, RoundedCornerShape(8.dp))
                .clickable {
                    onUpdateSpans(
                        RichTextSpanMapper.upsertSpan(
                            spans,
                            activeSpan.copy(
                                highlightColorLong = null,
                                highlightBorderWidth = 0f,
                                highlightBorderColorLong = null
                            )
                        )
                    )
                }
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) { Text("بدون", color = secondaryTextColor, fontSize = 10.sp) }

        palette.forEach { cLong ->
            val isSel = activeSpan.highlightColorLong == cLong
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(cLong))
                    .border(if (isSel) 2.dp else 0.75.dp, if (isSel) PureWhite else cardBorder, CircleShape)
                    .clickable { onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(highlightColorLong = cLong))) }
            )
        }
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(cardBg)
                .border(0.75.dp, CherryAccent, CircleShape)
                .clickable { onPickColor("highlight") },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Colorize, contentDescription = "لون مخصص", tint = CherryAccent, modifier = Modifier.size(14.dp))
        }
    }
    if (activeSpan.highlightColorLong != null) {
        StudioSlider(
            title = "شفافية الخلفية",
            value = activeSpan.highlightAlpha,
            onValueChange = { onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(highlightAlpha = it))) },
            valueRange = 0.1f..1.0f,
            step = 0.05f,
            defaultValue = 0.85f,
            valueDisplay = "${(activeSpan.highlightAlpha * 100).toInt()}%"
        )
        StudioSlider(
            title = "استدارة الزوايا",
            value = activeSpan.highlightCornerRadius,
            onValueChange = { onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(highlightCornerRadius = it))) },
            valueRange = 0f..28f,
            step = 1f,
            defaultValue = 8f,
            valueDisplay = "${activeSpan.highlightCornerRadius.toInt()}"
        )
        StudioSlider(
            title = "الهامش الأفقي",
            value = activeSpan.highlightPaddingH,
            onValueChange = { onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(highlightPaddingH = it))) },
            valueRange = 0f..20f,
            step = 1f,
            defaultValue = 6f,
            valueDisplay = "${activeSpan.highlightPaddingH.toInt()}"
        )
        StudioSlider(
            title = "الهامش العمودي",
            value = activeSpan.highlightPaddingV,
            onValueChange = { onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(highlightPaddingV = it))) },
            valueRange = 0f..14f,
            step = 1f,
            defaultValue = 2f,
            valueDisplay = "${activeSpan.highlightPaddingV.toInt()}"
        )
        StudioSlider(
            title = "سمك الإطار",
            value = activeSpan.highlightBorderWidth,
            onValueChange = {
                val borderColor = activeSpan.highlightBorderColorLong ?: 0xFFFFFFFFL
                onUpdateSpans(
                    RichTextSpanMapper.upsertSpan(
                        spans,
                        activeSpan.copy(highlightBorderWidth = it, highlightBorderColorLong = borderColor)
                    )
                )
            },
            valueRange = 0f..4f,
            step = 0.5f,
            defaultValue = 0f,
            valueDisplay = "${activeSpan.highlightBorderWidth}"
        )
        if (activeSpan.highlightBorderWidth > 0f) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("لون الإطار:", color = secondaryTextColor, fontSize = 10.sp)
                listOf(0xFFFFFFFFL, 0xFFE5C07BL, 0xFF9E1B32L, 0xFF0A0A0AL).forEach { bLong ->
                    val isSel = activeSpan.highlightBorderColorLong == bLong
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(bLong))
                            .border(if (isSel) 2.dp else 0.75.dp, if (isSel) CherryAccent else cardBorder, CircleShape)
                            .clickable {
                                onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(highlightBorderColorLong = bLong)))
                            }
                    )
                }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(cardBg)
                        .border(0.75.dp, CherryAccent, CircleShape)
                        .clickable { onPickColor("border") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Colorize, contentDescription = null, tint = CherryAccent, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}

@Composable
private fun SpanTextColorTab(
    activeSpan: TextSpanStyle,
    spans: List<TextSpanStyle>,
    secondaryTextColor: Color,
    cardBg: Color,
    cardBorder: Color,
    onUpdateSpans: (List<TextSpanStyle>) -> Unit,
    onPickCustom: () -> Unit
) {
    val textColors = listOf(
        0xFFFFFFFFL, 0xFF0A0A0AL, 0xFFE5C07BL, 0xFF9E1B32L,
        0xFFFDF6E3L, 0xFF38BDF8L, 0xFF34D399L, 0xFFF472B6L
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .border(0.5.dp, cardBorder, RoundedCornerShape(8.dp))
                .clickable { onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(textColorLong = null))) }
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) { Text("افتراضي", color = secondaryTextColor, fontSize = 10.sp) }

        textColors.forEach { cLong ->
            val isSel = activeSpan.textColorLong == cLong
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(cLong))
                    .border(if (isSel) 2.dp else 0.75.dp, if (isSel) CherryAccent else cardBorder, CircleShape)
                    .clickable { onUpdateSpans(RichTextSpanMapper.upsertSpan(spans, activeSpan.copy(textColorLong = cLong))) }
            )
        }
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(cardBg)
                .border(0.75.dp, CherryAccent, CircleShape)
                .clickable(onClick = onPickCustom),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Colorize, contentDescription = "لون مخصص", tint = CherryAccent, modifier = Modifier.size(14.dp))
        }
    }
}

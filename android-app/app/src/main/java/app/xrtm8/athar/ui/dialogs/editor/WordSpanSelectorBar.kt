package app.xrtm8.athar.ui.dialogs.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.CustomFont
import app.xrtm8.athar.model.TextSpanStyle
import app.xrtm8.athar.typography.AtharFontManager
import app.xrtm8.athar.ui.theme.BurgundyAccent
import app.xrtm8.athar.ui.theme.CherryAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.withContext

/**
 * Virtualized (LazyRow) & debounced word selector + rich-text preview bar.
 * Tokenizes long texts off the UI thread after a short typing pause so typing remains 60/120Hz.
 */
@OptIn(FlowPreview::class)
@Composable
fun WordSpanSelectorBar(
    text: String,
    selection: TextRange,
    spans: List<TextSpanStyle>,
    customFonts: List<CustomFont>,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    subtleTextColor: Color,
    cardBg: Color,
    cardBorder: Color,
    onSelectRange: (TextRange) -> Unit,
    onClearSpans: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (text.isBlank()) return
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val selMin = selection.min.coerceIn(0, text.length)
    val selMax = selection.max.coerceIn(selMin, text.length)
    val hasSelection = selMax > selMin

    val latestText by rememberUpdatedState(text)
    var wordRanges by remember {
        mutableStateOf(
            if (text.isBlank()) emptyList()
            else Regex("\\S+").findAll(text).map { it.range.first..(it.range.last + 1) }.toList()
        )
    }

    LaunchedEffect(Unit) {
        snapshotFlow { latestText }
            .debounce(80L)
            .collectLatest { cur ->
                val computed = withContext(Dispatchers.Default) {
                    if (cur.isBlank()) emptyList()
                    else Regex("\\S+").findAll(cur).map { it.range.first..(it.range.last + 1) }.toList()
                }
                wordRanges = computed
            }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Live multi-word Rich Text Preview (only when styled spans exist; height-capped)
        if (spans.any { it.hasAnyStyle }) {
            val previewAnnotated = remember(text, spans, customFonts) {
                buildAnnotatedString {
                    append(text)
                    spans.forEach { sp ->
                        val s = sp.start.coerceIn(0, text.length)
                        val e = sp.end.coerceIn(s, text.length)
                        if (e > s) {
                            addStyle(
                                SpanStyle(
                                    color = sp.textColorLong?.let { Color(it) } ?: primaryTextColor,
                                    background = sp.highlightColorLong?.let { Color(it).copy(alpha = sp.highlightAlpha) }
                                        ?: Color.Unspecified,
                                    fontFamily = when {
                                        !sp.customFontPath.isNullOrBlank() -> customFonts.find { it.filePath == sp.customFontPath }?.let {
                                            AtharFontManager.getComposeFontFamily(context, it, it.weightClass)
                                        }
                                        sp.fontFamily != null -> AtharFontManager.getComposeFontFamily(context, sp.fontFamily)
                                        else -> null
                                    },
                                    fontWeight = if (sp.isBold == true) FontWeight.Bold else null,
                                    fontStyle = if (sp.isItalic == true) FontStyle.Italic else null
                                ),
                                s,
                                e
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 96.dp)
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(cardBg)
                    .border(0.5.dp, cardBorder, RoundedCornerShape(10.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = previewAnnotated,
                    color = primaryTextColor,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (hasSelection) "تخصيص التحديد (${text.substring(selMin, selMax).take(16)})" else "اضغط كلمة أو ظلّل جزءاً لتخصيصه:",
                color = if (hasSelection) CherryAccent else secondaryTextColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasSelection && selMax < text.length) {
                    Text(
                        text = "+ التالية",
                        color = CherryAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(CherryAccent.copy(alpha = 0.14f))
                            .clickable {
                                var nextEnd = selMax
                                while (nextEnd < text.length && text[nextEnd].isWhitespace()) nextEnd++
                                while (nextEnd < text.length && !text[nextEnd].isWhitespace()) nextEnd++
                                onSelectRange(TextRange(selMin, nextEnd))
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (spans.isNotEmpty()) {
                    Text(
                        text = "مسح التنسيقات",
                        color = subtleTextColor,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onClearSpans)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (wordRanges.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                items(
                    items = wordRanges,
                    key = { "${it.first}_${it.last}" }
                ) { range ->
                    if (range.first >= 0 && range.last <= text.length && range.first < range.last) {
                        val isSelected = selMin <= range.first && selMax >= range.last
                        val wordText = text.substring(range.first, range.last)
                        val matchingSpan = spans.find { it.start < range.last && it.end > range.first }
                        val hasSpan = matchingSpan != null
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) CherryAccent.copy(alpha = 0.25f) else cardBg)
                                .border(
                                    0.75.dp,
                                    when {
                                        isSelected -> CherryAccent
                                        hasSpan -> BurgundyAccent
                                        else -> cardBorder
                                    },
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectRange(TextRange(range.first, range.last))
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            if (matchingSpan?.highlightColorLong != null) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(matchingSpan.highlightColorLong))
                                )
                            }
                            Text(
                                text = wordText,
                                color = primaryTextColor,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected || hasSpan) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}

package app.xrtm8.athar.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.CustomFont
import app.xrtm8.athar.model.TextSpanStyle
import app.xrtm8.athar.typography.RichTextSpanMapper
import app.xrtm8.athar.ui.dialogs.editor.SpanStylingControls
import app.xrtm8.athar.ui.dialogs.editor.TextEditorInputSection
import app.xrtm8.athar.ui.dialogs.editor.WordSpanSelectorBar
import app.xrtm8.athar.ui.theme.AmoledBlack
import app.xrtm8.athar.ui.theme.AmoledWhite
import app.xrtm8.athar.ui.theme.BurgundyAccent
import app.xrtm8.athar.ui.theme.DarkText
import app.xrtm8.athar.ui.theme.DarkTextMuted
import app.xrtm8.athar.ui.theme.DarkTextSubtle
import app.xrtm8.athar.ui.theme.GlassBorder
import app.xrtm8.athar.ui.theme.GlassSurface
import app.xrtm8.athar.ui.theme.LocalAmoledWhite
import app.xrtm8.athar.ui.theme.MutedWhite
import app.xrtm8.athar.ui.theme.PureWhite
import app.xrtm8.athar.ui.theme.SubtleGray
import app.xrtm8.athar.ui.theme.WhiteBorder
import app.xrtm8.athar.ui.theme.WhiteSurface

/**
 * Strips Arabic diacritics (Harakat / Tashkeel) from string while keeping Tatweel and base letters intact.
 */
fun stripArabicDiacritics(text: String): String {
    return text.replace(Regex("[\u0611-\u0613\u064B-\u065F\u0670\u06D6-\u06ED]"), "")
}

private data class EditorSnapshot(val text: String, val spans: List<TextSpanStyle>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArabicTextEditorDialog(
    initialText: String,
    initialSpans: List<TextSpanStyle> = emptyList(),
    customFonts: List<CustomFont> = emptyList(),
    onDismiss: () -> Unit,
    onApplyText: (String) -> Unit,
    onApplyTextWithSpans: ((String, List<TextSpanStyle>) -> Unit)? = null
) {
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = initialText, selection = TextRange(initialText.length)))
    }
    var spans by remember { mutableStateOf(initialSpans) }
    val undoSnapshots = remember { mutableStateListOf<EditorSnapshot>() }
    val haptic = LocalHapticFeedback.current

    fun recordUndo(prevText: String, prevSpans: List<TextSpanStyle>) {
        if (undoSnapshots.lastOrNull()?.text != prevText || undoSnapshots.lastOrNull()?.spans != prevSpans) {
            undoSnapshots.add(EditorSnapshot(prevText, prevSpans))
            if (undoSnapshots.size > 30) undoSnapshots.removeAt(0)
        }
    }

    fun applyAndClose() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (onApplyTextWithSpans != null) {
            onApplyTextWithSpans(textFieldValue.text, spans)
        } else {
            onApplyText(textFieldValue.text)
        }
        onDismiss()
    }

    val isAmoledWhite = LocalAmoledWhite.current
    val primaryTextColor = if (isAmoledWhite) DarkText else PureWhite
    val secondaryTextColor = if (isAmoledWhite) DarkTextMuted else MutedWhite
    val subtleTextColor = if (isAmoledWhite) DarkTextSubtle else SubtleGray
    val cardBg = if (isAmoledWhite) WhiteSurface else GlassSurface
    val cardBorder = if (isAmoledWhite) WhiteBorder else GlassBorder

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (isAmoledWhite) AmoledWhite else AmoledBlack,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(cardBorder)
            )
        }
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                // Sticky Header Bar (stays visible even for very long texts)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "تحرير النص",
                        color = primaryTextColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (undoSnapshots.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val snap = undoSnapshots.removeAt(undoSnapshots.lastIndex)
                                    spans = snap.spans
                                    textFieldValue = TextFieldValue(snap.text, TextRange(snap.text.length))
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "تراجع", tint = secondaryTextColor, modifier = Modifier.size(16.dp))
                            }
                        }

                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val stripped = stripArabicDiacritics(textFieldValue.text)
                                if (stripped != textFieldValue.text) {
                                    recordUndo(textFieldValue.text, spans)
                                    spans = if (spans.isEmpty()) spans else RichTextSpanMapper.adjustSpansOnTextEdit(textFieldValue.text, stripped, spans)
                                    textFieldValue = TextFieldValue(text = stripped, selection = TextRange(stripped.length))
                                }
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = subtleTextColor),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.FormatClear, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("تجريد", fontSize = 11.sp)
                        }

                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (textFieldValue.text.isNotEmpty()) {
                                    recordUndo(textFieldValue.text, spans)
                                    spans = emptyList()
                                    textFieldValue = TextFieldValue(text = "", selection = TextRange.Zero)
                                }
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = subtleTextColor),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("مسح", fontSize = 11.sp)
                        }

                        Button(
                            onClick = ::applyAndClose,
                            colors = ButtonDefaults.buttonColors(containerColor = BurgundyAccent),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = PureWhite, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تطبيق", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Height-bounded, internally scrollable text field (isolated from outer scroll)
                TextEditorInputSection(
                    value = textFieldValue,
                    onValueChange = { next ->
                        if (next.text != textFieldValue.text) {
                            val lastSnap = undoSnapshots.lastOrNull()
                            val lengthDelta = if (lastSnap == null) Int.MAX_VALUE else kotlin.math.abs(next.text.length - lastSnap.text.length)
                            val endedWord = next.text.length > textFieldValue.text.length &&
                                (next.text.endsWith(" ") || next.text.endsWith("\n"))
                            if (undoSnapshots.isEmpty() || lengthDelta >= 4 || endedWord) {
                                recordUndo(textFieldValue.text, spans)
                            }
                            if (spans.isNotEmpty()) {
                                spans = RichTextSpanMapper.adjustSpansOnTextEdit(textFieldValue.text, next.text, spans)
                            }
                        }
                        textFieldValue = next
                    },
                    primaryTextColor = primaryTextColor,
                    subtleTextColor = subtleTextColor,
                    cardBg = cardBg
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    Spacer(modifier = Modifier.height(8.dp))

                    val curText = textFieldValue.text
                    val selMin = textFieldValue.selection.min.coerceIn(0, curText.length)
                    val selMax = textFieldValue.selection.max.coerceIn(selMin, curText.length)

                    WordSpanSelectorBar(
                        text = curText,
                        selection = textFieldValue.selection,
                        spans = spans,
                        customFonts = customFonts,
                        primaryTextColor = primaryTextColor,
                        secondaryTextColor = secondaryTextColor,
                        subtleTextColor = subtleTextColor,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        onSelectRange = { range -> textFieldValue = textFieldValue.copy(selection = range) },
                        onClearSpans = {
                            if (spans.isNotEmpty()) {
                                recordUndo(textFieldValue.text, spans)
                                spans = emptyList()
                            }
                        }
                    )

                    if (curText.isNotBlank() && selMax > selMin) {
                        Spacer(modifier = Modifier.height(8.dp))
                        SpanStylingControls(
                            text = curText,
                            selMin = selMin,
                            selMax = selMax,
                            spans = spans,
                            customFonts = customFonts,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onUpdateSpans = { newSpans ->
                                if (newSpans != spans) {
                                    recordUndo(textFieldValue.text, spans)
                                    spans = newSpans
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "التشكيل المتقدم وعلامات المصحف والزخارف:",
                        color = secondaryTextColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    ArabicDiacriticsPalette(
                        onInsertGlyph = { insertChar ->
                            val currentText = textFieldValue.text
                            val sel = textFieldValue.selection
                            val start = sel.min.coerceIn(0, currentText.length)
                            val end = sel.max.coerceIn(0, currentText.length)
                            recordUndo(currentText, spans)
                            val newText = currentText.replaceRange(start, end, insertChar)
                            if (spans.isNotEmpty()) {
                                spans = RichTextSpanMapper.adjustSpansOnTextEdit(currentText, newText, spans)
                            }
                            textFieldValue = TextFieldValue(
                                text = newText,
                                selection = TextRange(start + insertChar.length)
                            )
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "نصوص سريعة:",
                        color = secondaryTextColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val suggestions = remember {
                        listOf(
                            "أَثَــر",
                            "كُنْ ذَا أَثَـر",
                            "وَيَبْقَى الأَثَـر",
                            "أَثَـرٌ جَمِيل",
                            "مَجْد",
                            "سَلامٌ عَلَيْكُم",
                            "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
                            "لَا إِلَٰهَ إِلَّا ٱللَّٰهُ"
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestions.forEach { suggestion ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(cardBg)
                                    .border(0.5.dp, cardBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        recordUndo(textFieldValue.text, spans)
                                        spans = emptyList()
                                        textFieldValue = TextFieldValue(text = suggestion, selection = TextRange(suggestion.length))
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = suggestion,
                                    color = primaryTextColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = ::applyAndClose,
                            colors = ButtonDefaults.buttonColors(containerColor = BurgundyAccent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("تطبيق النص", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        }

                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("إلغاء", color = primaryTextColor, fontSize = 13.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }
    }
}

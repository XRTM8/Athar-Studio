package app.xrtm8.athar.ui.dialogs.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.ui.theme.BurgundyAccent
import app.xrtm8.athar.ui.theme.GlassBorderActive
import app.xrtm8.athar.ui.theme.LocalAmoledWhite
import app.xrtm8.athar.ui.theme.SubtleGray
import app.xrtm8.athar.ui.theme.WhiteBorder

/**
 * Isolated, height-bounded multi-line text input section.
 * Keeps long-text editing responsive by bounding height (enabling native internal scroll)
 * and using ImeAction.Default so Enter creates newlines instead of dismissing the dialog.
 */
@Composable
fun TextEditorInputSection(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    primaryTextColor: Color,
    subtleTextColor: Color,
    cardBg: Color,
    modifier: Modifier = Modifier
) {
    val isAmoledWhite = LocalAmoledWhite.current
    val text = value.text
    val charCount = text.length
    val wordCount = remember(charCount, text.hashCode()) {
        if (text.isBlank()) 0 else {
            var count = 0
            var inWord = false
            for (i in text.indices) {
                if (text[i].isWhitespace()) {
                    inWord = false
                } else if (!inWord) {
                    inWord = true
                    count++
                }
            }
            count
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Default,
                capitalization = KeyboardCapitalization.None
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 104.dp, max = 210.dp),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BurgundyAccent,
                unfocusedBorderColor = if (isAmoledWhite) WhiteBorder else GlassBorderActive,
                focusedTextColor = primaryTextColor,
                unfocusedTextColor = primaryTextColor,
                focusedContainerColor = cardBg,
                unfocusedContainerColor = cardBg,
                cursorColor = BurgundyAccent
            ),
            textStyle = TextStyle(
                fontSize = if (charCount > 180) 17.sp else 21.sp,
                fontWeight = FontWeight.Bold,
                textAlign = if (charCount > 80 || text.contains('\n')) TextAlign.Start else TextAlign.Center,
                textDirection = TextDirection.Rtl,
                lineHeight = if (charCount > 180) 26.sp else 31.sp
            ),
            placeholder = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("اكتب النص أو العبارة هنا...", color = SubtleGray, fontSize = 16.sp)
                }
            }
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = "$wordCount كلمة • $charCount حرف",
                color = subtleTextColor,
                fontSize = 10.sp
            )
        }
    }
}

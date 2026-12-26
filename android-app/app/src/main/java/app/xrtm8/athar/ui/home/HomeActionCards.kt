package app.xrtm8.athar.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.ui.theme.CherryAccent

@Composable
fun HomeActionCards(
    cardBackground: Color,
    cardBorder: Color,
    primaryTextColor: Color,
    subtleTextColor: Color,
    onDesignOnPhotoClick: () -> Unit,
    onImportProjectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = app.xrtm8.athar.ui.theme.LocalAtharStrings.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Design on Photo Card
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(cardBackground)
                .border(0.5.dp, cardBorder, RoundedCornerShape(16.dp))
                .clickable(onClick = onDesignOnPhotoClick)
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.SpaceBetween) {
                Icon(
                    imageVector = Icons.Default.AddPhotoAlternate,
                    contentDescription = null,
                    tint = primaryTextColor,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = strings.designOnPhoto,
                    color = primaryTextColor,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = strings.designOnPhotoSubtitle,
                    color = subtleTextColor,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2
                )
            }
        }

        // Import .athar Project Card
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(cardBackground)
                .border(0.5.dp, cardBorder, RoundedCornerShape(16.dp))
                .clickable(onClick = onImportProjectClick)
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.SpaceBetween) {
                Icon(
                    imageVector = Icons.Default.FolderZip,
                    contentDescription = null,
                    tint = primaryTextColor,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = strings.importProject,
                    color = primaryTextColor,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = strings.importProjectSubtitle,
                    color = subtleTextColor,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2
                )
            }
        }
    }
}

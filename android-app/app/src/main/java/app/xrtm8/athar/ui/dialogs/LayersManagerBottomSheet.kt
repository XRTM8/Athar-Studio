package app.xrtm8.athar.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersManagerBottomSheet(
    state: CanvasState,
    onDismiss: () -> Unit,
    onSelectLayer: (String) -> Unit,
    onAddLayer: () -> Unit,
    onAddImageLayer: (() -> Unit)? = null,
    onAddShape: ((app.xrtm8.athar.model.ShapeType) -> Unit)? = null,
    onDuplicateLayer: () -> Unit,
    onDeleteLayer: () -> Unit,
    onMoveLayerUp: () -> Unit,
    onMoveLayerDown: () -> Unit,
    onToggleVisibility: (String) -> Unit,
    onRenameLayer: (String, String) -> Unit
) {
    val isAmoledWhite = LocalAmoledWhite.current
    val colors = LocalAtharColors.current
    val strings = LocalAtharStrings.current
    val primaryText = if (isAmoledWhite) DarkText else PureWhite
    val secondaryText = if (isAmoledWhite) DarkTextMuted else MutedWhite
    val cardBg = if (isAmoledWhite) WhiteSurface else GlassSurface
    val cardBorder = if (isAmoledWhite) WhiteBorder else GlassBorder

    var renamingLayerId by remember { mutableStateOf<String?>(null) }
    var renameInput by remember { mutableStateOf("") }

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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${strings.layersManager} (${state.layers.size})", color = primaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Button(
                    onClick = onAddLayer,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentFill, contentColor = colors.onAccent),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.newLayer, color = colors.onAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onAddImageLayer != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.accentSoft)
                            .border(0.75.dp, colors.borderActive, RoundedCornerShape(8.dp))
                            .clickable { onAddImageLayer() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(strings.addImageLayer, color = colors.accentInk, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                app.xrtm8.athar.model.ShapeType.entries.filter { it != app.xrtm8.athar.model.ShapeType.NONE }.forEach { st ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(cardBg)
                            .border(0.5.dp, cardBorder, RoundedCornerShape(8.dp))
                            .clickable { onAddShape?.invoke(st) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("+ ${st.labelAr}", color = colors.textPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(state.layers.reversed(), key = { _, l -> l.id }) { revIdx, layer ->
                    val realIdx = state.layers.lastIndex - revIdx
                    val isActive = layer.id == state.activeLayer.id
                    val layerColors = LocalAtharColors.current
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isActive) layerColors.accentSoft else cardBg)
                            .border(if (isActive) 1.dp else 0.5.dp, if (isActive) layerColors.accentFill else cardBorder, RoundedCornerShape(12.dp))
                            .clickable { onSelectLayer(layer.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = layer.name.ifBlank { "نص ${realIdx + 1}" },
                                    color = if (isActive) layerColors.accentInk else primaryText,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (layer.isImageOverlay) strings.imageLayerType else if (layer.shapeConfig.isShape) layer.shapeConfig.type.labelAr else layer.rawText.ifBlank { strings.emptyLayer },
                                    color = secondaryText,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (layer.isImageOverlay) strings.imageLayerType else if (layer.shapeConfig.isShape) strings.shapeLayerType else layer.selectedFont.fontName,
                                    color = secondaryText.copy(alpha = 0.7f),
                                    fontSize = 9.5.sp,
                                    maxLines = 1
                                )
                            }

                            IconButton(onClick = { onToggleVisibility(layer.id) }, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    if (layer.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "رؤية",
                                    tint = if (layer.isVisible) layerColors.accentInk else secondaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    renamingLayerId = layer.id
                                    renameInput = layer.name
                                },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "تسمية", tint = secondaryText, modifier = Modifier.size(18.dp))
                            }
                        }

                        if (isActive) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (state.layers.size > 1 && realIdx < state.layers.lastIndex) {
                                    IconButton(onClick = onMoveLayerUp, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "للأمام", tint = primaryText, modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (state.layers.size > 1 && realIdx > 0) {
                                    IconButton(onClick = onMoveLayerDown, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "للخلف", tint = primaryText, modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = onDuplicateLayer, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "تكرار", tint = layerColors.accentInk, modifier = Modifier.size(17.dp))
                                }
                                if (state.layers.size > 1) {
                                    IconButton(onClick = onDeleteLayer, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "حذف", tint = layerColors.danger, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    if (renamingLayerId != null) {
        AlertDialog(
            onDismissRequest = { renamingLayerId = null },
            containerColor = if (isAmoledWhite) AmoledWhite else AmoledBlack,
            title = { Text(strings.renameLayerTitle, color = primaryText, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = primaryText,
                        unfocusedTextColor = primaryText,
                        focusedBorderColor = colors.accentInk,
                        unfocusedBorderColor = cardBorder
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = renamingLayerId
                    if (id != null && renameInput.isNotBlank()) {
                        onRenameLayer(id, renameInput.trim())
                    }
                    renamingLayerId = null
                }) { Text(strings.save, color = colors.accentInk, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { renamingLayerId = null }) { Text(strings.cancel, color = secondaryText) }
            }
        )
    }
}

package app.xrtm8.athar.ui.dialogs

import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import app.xrtm8.athar.core.AtharImageProcessor
import app.xrtm8.athar.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("حر", null),
    SQUARE("1:1", 1.0f),
    STORY("9:16", 9f / 16f),
    PORTRAIT("4:5", 4f / 5f),
    LANDSCAPE("16:9", 16f / 9f)
}

@Composable
fun ImageCropDialog(
    sourceUri: Uri,
    onCropSuccess: (Uri) -> Unit,
    onSkipCrop: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isAmoledWhite = LocalAmoledWhite.current
    val coroutineScope = rememberCoroutineScope()

    var rawBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rotationAngle by remember { mutableIntStateOf(0) }
    var selectedAspect by remember { mutableStateOf(CropAspect.FREE) }
    var isCropping by remember { mutableStateOf(false) }

    var cropLeft by remember { mutableFloatStateOf(0.05f) }
    var cropTop by remember { mutableFloatStateOf(0.05f) }
    var cropRight by remember { mutableFloatStateOf(0.95f) }
    var cropBottom by remember { mutableFloatStateOf(0.95f) }

    fun applyAspectConstraint(aspect: CropAspect, bmOverride: Bitmap? = loadedBitmap) {
        val targetRatio = aspect.ratio ?: return
        val bm = bmOverride ?: return
        val imgW = bm.width.toFloat()
        val imgH = bm.height.toFloat()
        val normRatio = targetRatio * (imgH / imgW)

        if (normRatio <= 1.0f) {
            val targetH = 0.82f
            val targetW = (targetH * normRatio).coerceIn(0.15f, 0.98f)
            cropLeft = (0.5f - targetW / 2f).coerceIn(0f, 1f - targetW)
            cropRight = cropLeft + targetW
            cropTop = (0.5f - targetH / 2f).coerceIn(0f, 1f - targetH)
            cropBottom = cropTop + targetH
        } else {
            val targetW = 0.85f
            val targetH = (targetW / normRatio).coerceIn(0.15f, 0.98f)
            cropLeft = (0.5f - targetW / 2f).coerceIn(0f, 1f - targetW)
            cropRight = cropLeft + targetW
            cropTop = (0.5f - targetH / 2f).coerceIn(0f, 1f - targetH)
            cropBottom = cropTop + targetH
        }
    }

    LaunchedEffect(sourceUri) {
        rawBitmap = withContext(Dispatchers.IO) {
            runCatching { AtharImageProcessor.decodeSampledBitmap(context, sourceUri, 4096, 4096) }.getOrNull()
        }
    }

    LaunchedEffect(rawBitmap, rotationAngle) {
        val raw = rawBitmap ?: return@LaunchedEffect
        val next = if (rotationAngle != 0) {
            withContext(Dispatchers.Default) {
                val matrix = Matrix().apply { postRotate(rotationAngle.toFloat()) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            }
        } else {
            raw
        }
        loadedBitmap = next
        applyAspectConstraint(selectedAspect, next)
    }

    val dialogBg = if (isAmoledWhite) AmoledWhite else AmoledBlack
    val primaryText = if (isAmoledWhite) DarkText else PureWhite
    val primaryBtnBg = if (isAmoledWhite) DarkText else PureWhite
    val primaryBtnFg = if (isAmoledWhite) PureWhite else AmoledBlack
    val surfaceBg = if (isAmoledWhite) WhiteSurfaceElevated else GlassSurface
    val borderCol = if (isAmoledWhite) WhiteBorder else GlassBorder
    val strings = LocalAtharStrings.current
    // Capture host Activity system bar insets before entering Dialog window (guards against OEM Dialog inset bugs)
    val hostSystemInsets = WindowInsets.systemBars.asPaddingValues()
    val hostTopInset = hostSystemInsets.calculateTopPadding()
    val hostBottomInset = hostSystemInsets.calculateBottomPadding()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                window.setLayout(
                    android.view.WindowManager.LayoutParams.MATCH_PARENT,
                    android.view.WindowManager.LayoutParams.MATCH_PARENT
                )
                WindowCompat.setDecorFitsSystemWindows(window, false)
                val controller = WindowCompat.getInsetsController(window, dialogView)
                controller.isAppearanceLightStatusBars = isAmoledWhite
                controller.isAppearanceLightNavigationBars = isAmoledWhite
            }
        }

        val dialogSystemInsets = WindowInsets.safeDrawing.asPaddingValues()
        val effectiveTopInset = maxOf(hostTopInset, dialogSystemInsets.calculateTopPadding())
        val effectiveBottomInset = maxOf(hostBottomInset, dialogSystemInsets.calculateBottomPadding())

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(dialogBg)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = effectiveTopInset + 8.dp,
                    bottom = effectiveBottomInset + 16.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = strings.cancel, tint = primaryText) }
                    Text(text = strings.cropTitle, color = primaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        rotationAngle = (rotationAngle + 90) % 360
                    }) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = strings.rotate, tint = primaryText)
                    }
                }

                // Aspect Ratio Selector Chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CropAspect.values().forEach { aspect ->
                        val isSelected = (selectedAspect == aspect)
                        val label = if (aspect == CropAspect.FREE) strings.cropFree else aspect.label
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) primaryBtnBg else surfaceBg)
                                .border(0.75.dp, if (isSelected) primaryBtnBg else borderCol, RoundedCornerShape(10.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedAspect = aspect
                                    applyAspectConstraint(aspect)
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(text = label, color = if (isSelected) primaryBtnFg else primaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Interactive Crop Canvas Area
                ImageCropCanvas(
                    bitmap = loadedBitmap,
                    isAmoledWhite = isAmoledWhite,
                    cropLeft = cropLeft,
                    cropTop = cropTop,
                    cropRight = cropRight,
                    cropBottom = cropBottom,
                    targetRatio = selectedAspect.ratio,
                    onCropChange = { l, t, r, b ->
                        cropLeft = l
                        cropTop = t
                        cropRight = r
                        cropBottom = b
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Action Buttons (Monochrome, safe-area inset aware, generous Arabic text padding)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onSkipCrop,
                        border = androidx.compose.foundation.BorderStroke(1.dp, borderCol),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = strings.useFullImage,
                            color = primaryText,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            val bm = loadedBitmap
                            if (bm != null && !isCropping) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isCropping = true
                                coroutineScope.launch {
                                    val resultUri = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val bx = (cropLeft * bm.width).toInt().coerceIn(0, bm.width - 2)
                                            val by = (cropTop * bm.height).toInt().coerceIn(0, bm.height - 2)
                                            val bw = ((cropRight - cropLeft) * bm.width).toInt().coerceIn(2, bm.width - bx)
                                            val bh = ((cropBottom - cropTop) * bm.height).toInt().coerceIn(2, bm.height - by)
                                            val cropped = Bitmap.createBitmap(bm, bx, by, bw, bh)
                                            val cropFile = app.xrtm8.athar.project.AtharMediaStaging.createCropOutputFile(context)
                                            FileOutputStream(cropFile).use { out -> cropped.compress(Bitmap.CompressFormat.PNG, 95, out) }
                                            if (cropped !== bm && !cropped.isRecycled) cropped.recycle()
                                            Uri.fromFile(cropFile)
                                        }.getOrNull()
                                    }
                                    isCropping = false
                                    if (resultUri != null) onCropSuccess(resultUri) else onSkipCrop()
                                }
                            } else if (bm == null) {
                                onSkipCrop()
                            }
                        },
                        enabled = loadedBitmap != null && !isCropping,
                        colors = ButtonDefaults.buttonColors(containerColor = primaryBtnBg, contentColor = primaryBtnFg),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isCropping) {
                            CircularProgressIndicator(color = primaryBtnFg, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        } else {
                            Icon(Icons.Default.Check, contentDescription = null, tint = primaryBtnFg, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.confirmCrop,
                                color = primaryBtnFg,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

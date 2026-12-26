package app.xrtm8.athar.ui.dialogs

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.BuildConfig
import app.xrtm8.athar.project.AtharAppSettings
import app.xrtm8.athar.project.AtharProjectManager
import app.xrtm8.athar.project.ExportImageFormat
import app.xrtm8.athar.ui.theme.*
import app.xrtm8.athar.updater.AtharUpdateManager
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Clean, spacious iOS/Linear-style Settings ModalBottomSheet.
 * Uses crisp high-contrast monochrome active states instead of muddy low-contrast burgundy,
 * borderless tonal groups, and generous breathing room.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtharSettingsDialog(
    updateManager: AtharUpdateManager? = null,
    onPreferencesChanged: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = LocalAtharColors.current
    val strings = LocalAtharStrings.current
    val coroutineScope = rememberCoroutineScope()

    var cacheSizeBytes by remember { mutableLongStateOf(0L) }
    var isClearingCache by remember { mutableStateOf(false) }
    var cacheMessage by remember { mutableStateOf<String?>(null) }

    val activeUpdateManager = remember(updateManager) { updateManager ?: AtharUpdateManager(context) }
    val downloadProgress by activeUpdateManager.downloadProgress.collectAsState()
    val updateError by activeUpdateManager.updateError.collectAsState()
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var foundUpdate by remember { mutableStateOf<app.xrtm8.athar.model.UpdateInfo?>(null) }
    var appPrefs by remember { mutableStateOf(AtharAppSettings.load(context)) }
    var showLicenses by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        cacheSizeBytes = AtharProjectManager.getCacheSizeBytes(context)
    }

    val sheetBg = if (colors.isLight) Color(0xFFF6F6F7) else Color(0xFF141416)
    val groupBg = if (colors.isLight) Color(0xFFFFFFFF) else Color(0xFF1E1E22)
    val segmentedBg = if (colors.isLight) Color(0xFFECECEE) else Color(0xFF121214)
    val dividerCol = if (colors.isLight) Color(0x14000000) else Color(0x14FFFFFF)
    val primaryBtnBg = if (colors.isLight) Color(0xFF111113) else Color(0xFFF4F4F5)
    val primaryBtnFg = if (colors.isLight) Color(0xFFFFFFFF) else Color(0xFF111113)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(if (colors.isLight) Color(0x26000000) else Color(0x33FFFFFF))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Crisp Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.settings,
                    color = colors.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(groupBg)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = strings.close,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Group 0: Language
                Column {
                    SettingsSectionLabel(strings.language, colors.textMuted)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(groupBg)
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            val sel = AppLanguage.fromCode(appPrefs.appLanguage) == lang
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (sel) primaryBtnBg else segmentedBg)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val next = appPrefs.copy(appLanguage = lang.code)
                                        appPrefs = next
                                        AtharAppSettings.save(context, next)
                                        onPreferencesChanged()
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lang.label,
                                    color = if (sel) primaryBtnFg else colors.textSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Group 1: Preferences
                Column {
                    SettingsSectionLabel(strings.studioAndExport, colors.textMuted)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(groupBg)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = strings.defaultExportFormat,
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(segmentedBg)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ExportImageFormat.entries.forEach { fmt ->
                                    val sel = appPrefs.defaultFormat == fmt
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (sel) primaryBtnBg else Color.Transparent)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val next = appPrefs.copy(defaultFormat = fmt)
                                                appPrefs = next
                                                AtharAppSettings.save(context, next)
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = fmt.label,
                                            color = if (sel) primaryBtnFg else colors.textSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = dividerCol, thickness = 0.5.dp)

                        SettingsToggleRow(
                            title = strings.autoGridTitle,
                            subtitle = strings.autoGridSubtitle,
                            checked = appPrefs.autoGridGuides,
                            primaryBtnBg = primaryBtnBg,
                            primaryBtnFg = primaryBtnFg,
                            onCheckedChange = {
                                val next = appPrefs.copy(autoGridGuides = it)
                                appPrefs = next
                                AtharAppSettings.save(context, next)
                            }
                        )

                        HorizontalDivider(color = dividerCol, thickness = 0.5.dp)

                        SettingsToggleRow(
                            title = strings.autoSaveTitle,
                            subtitle = strings.autoSaveSubtitle,
                            checked = appPrefs.autoSaveDrafts,
                            primaryBtnBg = primaryBtnBg,
                            primaryBtnFg = primaryBtnFg,
                            onCheckedChange = {
                                val next = appPrefs.copy(autoSaveDrafts = it)
                                appPrefs = next
                                AtharAppSettings.save(context, next)
                            }
                        )
                    }
                }

                // Group 2: Storage
                Column {
                    SettingsSectionLabel(strings.storage, colors.textMuted)
                    val mb = cacheSizeBytes / (1024f * 1024f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(groupBg)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Default.CleaningServices,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                                Column {
                                    Text(
                                        text = strings.cacheTitle,
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = strings.cacheSubtitle,
                                        color = colors.textMuted,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                            Text(
                                text = "\u202A${String.format(Locale.US, "%.1f MB", mb)}\u202C",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (cacheMessage != null) {
                            Text(
                                text = cacheMessage ?: "",
                                color = colors.success,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Button(
                            onClick = {
                                if (!isClearingCache) {
                                    coroutineScope.launch {
                                        isClearingCache = true
                                        val freed = AtharProjectManager.clearAppCache(context)
                                        cacheSizeBytes = AtharProjectManager.getCacheSizeBytes(context)
                                        val freedMb = freed / (1024f * 1024f)
                                        cacheMessage = "تم تحرير ${String.format(Locale.US, "%.1f", freedMb)} ميجابايت"
                                        isClearingCache = false
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            enabled = !isClearingCache,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = segmentedBg,
                                contentColor = colors.textPrimary
                            ),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp)
                        ) {
                            Text(
                                text = if (isClearingCache) strings.clearingCache else strings.clearCache,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Group 3: About, Updates & Legal
                Column {
                    SettingsSectionLabel(strings.aboutApp, colors.textMuted)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(groupBg)
                    ) {
                        // Version row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Info, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
                                Text("أثر — Athar Studio", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                text = "\u202Av${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\u202C",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        HorizontalDivider(color = dividerCol, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))

                        // Check update row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isCheckingUpdate && downloadProgress == null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isCheckingUpdate = true
                                    updateStatusText = null
                                    coroutineScope.launch {
                                        val info = activeUpdateManager.checkForUpdates(showNotificationOnFound = false)
                                        foundUpdate = info
                                        updateStatusText = when {
                                            info == null -> strings.updateCheckFailed
                                            info.hasUpdate -> if (strings.isEnglish) "New update available: v${info.latestVersionName}" else "يتوفر تحديث جديد: v${info.latestVersionName}"
                                            else -> strings.upToDate
                                        }
                                        isCheckingUpdate = false
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.SystemUpdate, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
                                Text(
                                    text = if (isCheckingUpdate) strings.checkingUpdates else strings.checkForUpdates,
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.textPrimary
                                )
                            }
                        }

                        if (updateStatusText != null || !updateError.isNullOrBlank()) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                updateStatusText?.let {
                                    Text(
                                        text = it,
                                        color = if (foundUpdate?.hasUpdate == true) colors.success else colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                updateError?.takeIf { it.isNotBlank() }?.let {
                                    Text(text = it, color = colors.danger, fontSize = 12.sp)
                                }
                                val pendingUpdate = foundUpdate
                                if (pendingUpdate != null && pendingUpdate.hasUpdate) {
                                    Button(
                                        onClick = {
                                            coroutineScope.launch {
                                                activeUpdateManager.downloadAndInstallApk(pendingUpdate.downloadUrl)
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().height(42.dp).padding(bottom = 6.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        enabled = downloadProgress == null,
                                        colors = ButtonDefaults.buttonColors(containerColor = primaryBtnBg, contentColor = primaryBtnFg)
                                    ) {
                                        val pct = ((downloadProgress ?: 0f) * 100).toInt()
                                        Text(
                                            text = if (downloadProgress != null) "جارٍ التحميل $pct%" else "تنزيل وتثبيت v${pendingUpdate.latestVersionName}",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = dividerCol, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))

                        // Font Licenses expandable row
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showLicenses = !showLicenses }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.TextSnippet, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
                                    Text(
                                        text = strings.fontLicenses,
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                                Icon(
                                    imageVector = if (showLicenses) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            AnimatedVisibility(visible = showLicenses) {
                                Text(
                                    text = strings.fontLicensesBody,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    modifier = Modifier.padding(top = 10.dp)
                                )
                            }
                        }
                    }
                }

                // Crisp Monochrome Primary Action
                Button(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Athar Studio")
                            putExtra(Intent.EXTRA_TEXT, "Athar Studio — Typography & Photo Design\n${AtharUpdateManager.REPO_URL}")
                        }
                        context.startActivity(Intent.createChooser(sendIntent, strings.shareApp))
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primaryBtnBg,
                        contentColor = primaryBtnFg
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp)
                ) {
                    Icon(Icons.Default.IosShare, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.shareApp, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    primaryBtnBg: Color,
    primaryBtnFg: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalAtharColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = colors.textMuted, fontSize = 11.5.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = primaryBtnFg,
                checkedTrackColor = primaryBtnBg,
                uncheckedThumbColor = colors.textMuted,
                uncheckedTrackColor = Color.Transparent,
                uncheckedBorderColor = colors.border
            )
        )
    }
}

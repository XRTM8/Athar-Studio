package app.xrtm8.athar.ui

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xrtm8.athar.model.CanvasAspectRatio
import app.xrtm8.athar.project.AtharProjectMeta
import app.xrtm8.athar.ui.components.GentleUpdateBanner
import app.xrtm8.athar.ui.home.*
import app.xrtm8.athar.ui.theme.*
import app.xrtm8.athar.updater.AtharUpdateManager
import kotlinx.coroutines.launch

/**
 * Athar Home Screen (Clean Orchestrator).
 * Decomposed into small, focused UI units in app.xrtm8.athar.ui.home.*:
 * - HomeHeader
 * - HomeHeroCard
 * - HomeActionCards
 * - homeRecentProjectsSection
 */
@Composable
fun AtharHomeScreen(
    viewModel: AtharStudioViewModel,
    updateManager: AtharUpdateManager,
    onNavigateToStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val projectsList by viewModel.projectsList.collectAsState()
    val hasRecoveryDraft by viewModel.hasRecoveryDraft.collectAsState()
    val exportMessage by viewModel.exportMessage.collectAsState()
    val updateInfo by updateManager.updateState.collectAsState()
    val downloadProgress by updateManager.downloadProgress.collectAsState()
    val updateError by updateManager.updateError.collectAsState()

    LaunchedEffect(exportMessage) {
        exportMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearExportMessage()
        }
    }
    LaunchedEffect(updateError) {
        updateError?.let { err ->
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            updateManager.clearUpdateError()
        }
    }

    var lastBackPressTime by remember { mutableLongStateOf(0L) }
    BackHandler {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastBackPressTime < 2000L) {
            (context as? Activity)?.finish()
        } else {
            lastBackPressTime = currentTime
            Toast.makeText(context, "اضغط مرة أخرى للخروج من أثر", Toast.LENGTH_SHORT).show()
        }
    }

    var selectedAspectRatio by remember { mutableStateOf(CanvasAspectRatio.STORY_9_16) }
    var projectToDelete by remember { mutableStateOf<AtharProjectMeta?>(null) }
    var projectToRename by remember { mutableStateOf<AtharProjectMeta?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var pendingCropImageUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadProjectsList(context)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingCropImageUri = uri
        }
    }

    val projectImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.openProjectFromUri(context, uri)
            onNavigateToStudio()
        }
    }

    val isAmoledWhite = LocalAmoledWhite.current
    val primaryTextColor = if (isAmoledWhite) DarkText else PureWhite
    val secondaryTextColor = if (isAmoledWhite) DarkTextMuted else MutedWhite
    val subtleTextColor = if (isAmoledWhite) DarkTextSubtle else SubtleGray
    val cardBackground = if (isAmoledWhite) WhiteSurface else StudioSurface
    val cardBorder = if (isAmoledWhite) WhiteBorder else StudioBorder

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = if (isAmoledWhite) AmoledWhite else AmoledBlack
    ) { innerPadding ->
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. In-App Update Banner
            item {
                GentleUpdateBanner(
                    updateInfo = updateInfo,
                    downloadProgress = downloadProgress,
                    onUpdateClick = { url ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        coroutineScope.launch {
                            updateManager.downloadAndInstallApk(url)
                        }
                    },
                    onDismissClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        updateManager.dismissUpdate()
                    }
                )
            }

            if (hasRecoveryDraft) {
                item {
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        color = cardBackground,
                        border = androidx.compose.foundation.BorderStroke(1.dp, CherryAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                androidx.compose.material3.Text(
                                    text = "توجد جلسة عمل غير محفوظة",
                                    color = primaryTextColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                androidx.compose.material3.Text(
                                    text = "استعد آخر تعديلاتك قبل إغلاق التطبيق",
                                    color = subtleTextColor,
                                    fontSize = 11.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                androidx.compose.material3.TextButton(
                                    onClick = { viewModel.dismissRecoveryDraft(context) }
                                ) {
                                    androidx.compose.material3.Text("تجاهل", color = subtleTextColor, fontSize = 11.5.sp)
                                }
                                androidx.compose.material3.Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.restoreRecoveryDraft(context) { onNavigateToStudio() }
                                    },
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = CherryAccent),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    androidx.compose.material3.Text("استعادة", color = PureWhite, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Header & Theme Switcher
            item {
                HomeHeader(
                    isAmoledWhite = isAmoledWhite,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    cardBorder = cardBorder,
                    onToggleTheme = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleAmoledWhite(context)
                    },
                    onOpenSettings = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showSettingsDialog = true
                    }
                )
            }

            // 3. Hero Card: Create Blank New Project
            item {
                HomeHeroCard(
                    isAmoledWhite = isAmoledWhite,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    subtleTextColor = subtleTextColor,
                    cardBorder = cardBorder,
                    selectedAspectRatio = selectedAspectRatio,
                    onSelectAspectRatio = { selectedAspectRatio = it },
                    onStartDesign = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.createNewProject(selectedAspectRatio, initialText = "")
                        onNavigateToStudio()
                    }
                )
            }

            // 4. Action Cards: Design on Photo & Import Project
            item {
                HomeActionCards(
                    cardBackground = cardBackground,
                    cardBorder = cardBorder,
                    primaryTextColor = primaryTextColor,
                    subtleTextColor = subtleTextColor,
                    onDesignOnPhotoClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onImportProjectClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        projectImportLauncher.launch("*/*")
                    }
                )
            }

            // 4.5 Collage 2.0 Quick Studio Card
            item {
                HomeCollageCard(
                    cardBackground = cardBackground,
                    cardBorder = cardBorder,
                    primaryTextColor = primaryTextColor,
                    subtleTextColor = subtleTextColor,
                    onStartCollage = { layout ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.createNewCollageProject(selectedAspectRatio, layout)
                        onNavigateToStudio()
                    }
                )
            }

            // 5. Recent Projects Section
            homeRecentProjectsSection(
                projectsList = projectsList,
                cardBackground = cardBackground,
                cardBorder = cardBorder,
                primaryTextColor = primaryTextColor,
                secondaryTextColor = secondaryTextColor,
                subtleTextColor = subtleTextColor,
                onProjectClick = { proj ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.openProjectById(context, proj.id)
                    onNavigateToStudio()
                },
                onProjectShare = { proj ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.shareProjectById(context, proj.id)
                },
                onProjectRename = { proj ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    projectToRename = proj
                },
                onProjectDelete = { proj ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    projectToDelete = proj
                }
            )

            item {
                Spacer(modifier = Modifier.height(20.dp))
            }
        }

        // ZOETX-inspired Floating Bottom Navigation Pill
        androidx.compose.material3.Surface(
            color = (if (isAmoledWhite) AmoledWhite else androidx.compose.ui.graphics.Color(0xFF0A0A0A)).copy(alpha = 0.96f),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(30.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, if (isAmoledWhite) WhiteBorder else androidx.compose.ui.graphics.Color(0xFF222222)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                androidx.compose.material3.TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.createNewProject(selectedAspectRatio)
                        onNavigateToStudio()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    androidx.compose.material3.Text(
                        text = "تصميم جديد",
                        color = primaryTextColor,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                androidx.compose.material3.TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        coroutineScope.launch { listState.animateScrollToItem(4) }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    androidx.compose.material3.Text(
                        text = "مشاريعي",
                        color = secondaryTextColor,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                androidx.compose.material3.TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showSettingsDialog = true
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    androidx.compose.material3.Text(
                        text = "الإعدادات",
                        color = secondaryTextColor,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        }

        HomeModals(
            context = context, viewModel = viewModel, updateManager = updateManager, haptic = haptic,
            selectedAspectRatio = selectedAspectRatio,
            projectToDelete = projectToDelete, onDismissDelete = { projectToDelete = null },
            projectToRename = projectToRename, onDismissRename = { projectToRename = null },
            showSettingsDialog = showSettingsDialog, onDismissSettings = { showSettingsDialog = false },
            pendingCropImageUri = pendingCropImageUri, onClearCrop = { pendingCropImageUri = null },
            onNavigateToStudio = onNavigateToStudio
        )
    }
}

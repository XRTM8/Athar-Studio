package app.xrtm8.athar.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.*
import androidx.activity.result.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.xrtm8.athar.ui.components.*
import app.xrtm8.athar.ui.dialogs.AtharStudioModals
import app.xrtm8.athar.ui.theme.*
import app.xrtm8.athar.updater.AtharUpdateManager
import kotlinx.coroutines.launch

@Composable
fun AtharStudioScreen(
    updateManager: AtharUpdateManager,
    viewModel: AtharStudioViewModel = remember { AtharStudioViewModel() },
    onNavigateBackToHome: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val canvasState by viewModel.canvasState.collectAsState()
    val canUndo by viewModel.canUndo.collectAsState()
    val canRedo by viewModel.canRedo.collectAsState()
    val isExporting by viewModel.isExporting.collectAsState()
    val isLoadingProject by viewModel.isLoadingProject.collectAsState()
    val projectsList by viewModel.projectsList.collectAsState()
    val exportMessage by viewModel.exportMessage.collectAsState()
    val customFonts by viewModel.customFonts.collectAsState()
    val hasCopiedStyle by viewModel.hasCopiedStyle.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var isPanelExpanded by remember { mutableStateOf(false) }
    var isPreviewMode by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showFontBrowser by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showProjectsSheet by remember { mutableStateOf(false) }
    var showLayersManager by remember { mutableStateOf(false) }
    var pendingCropImageUri by remember { mutableStateOf<Uri?>(null) }
    var lastLockToastTime by remember { mutableLongStateOf(0L) }

    val appPrefs by viewModel.appPrefs.collectAsState()
    val currentAutoSave by rememberUpdatedState(appPrefs.autoSaveDrafts)
    val currentCanvasState by rememberUpdatedState(canvasState)

    val hasSaveableContent: () -> Boolean = {
        val st = currentCanvasState
        st.layers.any { it.displayText.isNotBlank() || it.shapeConfig.isShape } ||
            st.backgroundImageUri != null ||
            st.collageState.cells.any { it.imageUri != null }
    }

    val handleBackNavigation: () -> Unit = {
        when {
            isPreviewMode -> isPreviewMode = false
            showTextDialog -> showTextDialog = false
            showFontBrowser -> showFontBrowser = false
            showExportSheet -> showExportSheet = false
            showProjectsSheet -> showProjectsSheet = false
            showLayersManager -> showLayersManager = false
            isPanelExpanded -> isPanelExpanded = false
            else -> {
                if (!isLoadingProject && hasSaveableContent() && viewModel.hasUnsavedChanges()) {
                    if (appPrefs.autoSaveDrafts) {
                        viewModel.saveCurrentProject(context, silent = true)
                    } else {
                        viewModel.persistRecoveryDraft(context)
                    }
                }
                onNavigateBackToHome?.invoke()
            }
        }
    }

    BackHandler(enabled = onNavigateBackToHome != null) { handleBackNavigation() }

    val currentIsLoading by rememberUpdatedState(isLoadingProject)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !currentIsLoading && hasSaveableContent() && viewModel.hasUnsavedChanges()) {
                if (currentAutoSave) {
                    viewModel.saveCurrentProject(context, silent = true)
                } else {
                    viewModel.persistRecoveryDraft(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(exportMessage) {
        exportMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearExportMessage()
        }
    }
    LaunchedEffect(Unit) { viewModel.loadCustomFonts(context) }

    var pendingCollageCellId by remember { mutableStateOf<String?>(null) }
    var isPickingCustomMask by remember { mutableStateOf(false) }
    var isPickingOverlayImage by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val cellId = pendingCollageCellId
            if (isPickingOverlayImage) {
                viewModel.addImageOverlayLayer(uri, context)
            } else if (isPickingCustomMask) {
                viewModel.setCustomMaskUri(uri, context)
            } else if (cellId != null) {
                viewModel.setCollageCellPhoto(cellId, uri, context)
            } else {
                pendingCropImageUri = uri
            }
        }
        pendingCollageCellId = null
        isPickingCustomMask = false
        isPickingOverlayImage = false
    }

    val launchImagePicker: (String?, Boolean) -> Unit = { cellId, customMask ->
        isPickingCustomMask = customMask; pendingCollageCellId = cellId
        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val pickCollagePhoto: (String) -> Unit = { cellId -> launchImagePicker(cellId, false) }

    val projectImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.openProjectFromUri(context, uri)
            showProjectsSheet = false
        }
    }

    val isAmoledWhite = LocalAmoledWhite.current
    val updateInfo by updateManager.updateState.collectAsState()
    val downloadProgress by updateManager.downloadProgress.collectAsState()
    val updateError by updateManager.updateError.collectAsState()
    LaunchedEffect(updateError) {
        updateError?.let { err ->
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            updateManager.clearUpdateError()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = if (isAmoledWhite) AmoledWhite else AmoledBlack
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || showTextDialog || showFontBrowser || showExportSheet || showProjectsSheet || showLayersManager) {
                        return@onPreviewKeyEvent false
                    }
                    when {
                        event.isCtrlPressed && event.isShiftPressed && event.key == Key.Z -> {
                            viewModel.redo(); true
                        }
                        event.isCtrlPressed && event.key == Key.Z -> {
                            viewModel.undo(); true
                        }
                        event.isCtrlPressed && event.key == Key.Y -> {
                            viewModel.redo(); true
                        }
                        event.isCtrlPressed && event.key == Key.S -> {
                            if (hasSaveableContent()) viewModel.saveCurrentProject(context, silent = false); true
                        }
                        event.isCtrlPressed && event.key == Key.E -> {
                            showExportSheet = true; true
                        }
                        event.key == Key.DirectionLeft -> {
                            val step = if (event.isShiftPressed) -0.02f else -0.005f
                            viewModel.nudgeOffset(step, 0f); true
                        }
                        event.key == Key.DirectionRight -> {
                            val step = if (event.isShiftPressed) 0.02f else 0.005f
                            viewModel.nudgeOffset(step, 0f); true
                        }
                        event.key == Key.DirectionUp -> {
                            val step = if (event.isShiftPressed) -0.02f else -0.005f
                            viewModel.nudgeOffset(0f, step); true
                        }
                        event.key == Key.DirectionDown -> {
                            val step = if (event.isShiftPressed) 0.02f else 0.005f
                            viewModel.nudgeOffset(0f, step); true
                        }
                        event.key == Key.Escape -> {
                            handleBackNavigation(); true
                        }
                        else -> false
                    }
                }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(visible = !isPreviewMode, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    GentleUpdateBanner(
                        updateInfo = updateInfo,
                        downloadProgress = downloadProgress,
                        onUpdateClick = { url -> coroutineScope.launch { updateManager.downloadAndInstallApk(url) } },
                        onDismissClick = { updateManager.dismissUpdate() }
                    )
                }

                // 1. Fixed, Clean Top Studio Bar (zero horizontal scroll)
                AnimatedVisibility(visible = !isPreviewMode, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    TopStudioBar(
                        canUndo = canUndo,
                        canRedo = canRedo,
                        isLocked = canvasState.isLocked,
                        showGrid = canvasState.showGridGuides,
                        layerCount = canvasState.layers.size,
                        onOpenLayersManager = { showLayersManager = true },
                        onSaveProject = if (hasSaveableContent()) {
                            { viewModel.saveCurrentProject(context, silent = false) }
                        } else null,
                        onOpenProjects = { viewModel.loadProjectsList(context); showProjectsSheet = true },
                        onUndo = { viewModel.undo() },
                        onRedo = { viewModel.redo() },
                        onToggleGrid = { viewModel.toggleGridGuides() },
                        onToggleLock = { viewModel.toggleLock() },
                        onResetTransform = { viewModel.resetCanvasTransform() },
                        onExportClick = { showExportSheet = true },
                        onTogglePreview = { isPreviewMode = true },
                        onBackToHome = handleBackNavigation,
                        onToggleTheme = { viewModel.toggleAmoledWhite(context) }
                    )
                }

                // 2. Interactive Canvas Viewport (maximized vertical space)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = if (isPreviewMode) 4.dp else 12.dp, vertical = 2.dp)
                        .clipToBounds()
                ) {
                    CanvasView(
                        state = canvasState,
                        modifier = Modifier.fillMaxSize(),
                        onTransformFinished = { x, y, scale, rot -> viewModel.commitTransform(x, y, scale, rot) },
                        onPhotoFramingFinished = { px, py, pScale -> viewModel.commitPhotoFraming(px, py, pScale) },
                        onCollageCellFramingFinished = { id, x, y, s -> viewModel.commitCollageCellFraming(id, x, y, s) },
                        onSelectLayer = { layerId -> viewModel.selectLayer(layerId) },
                        onSelectCollageCell = { cellId -> viewModel.selectCollageCell(cellId) },
                        onDoubleTap = { showTextDialog = true },
                        onDoubleTapShape = { selectedTab = 0; isPanelExpanded = true },
                        onLockedInteraction = {
                            val now = System.currentTimeMillis()
                            if (now - lastLockToastTime > 1800L) {
                                lastLockToastTime = now
                                Toast.makeText(context, "الطبقة مقفلة — افتح القفل من قائمة المزيد", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onPickCollageCellPhoto = pickCollagePhoto,
                        onToggleFramingMode = { viewModel.toggleFramingMode(it) },
                        onResetCollageCellFraming = { viewModel.resetCollageCellFraming(it) }
                    )

                    // Floating contextual action pill (replaces permanent full-width TextLayerStrip)
                    FloatingLayerActionPill(
                        visible = !isPreviewMode && !isPanelExpanded && !canvasState.isFramingMode,
                        state = canvasState,
                        hasCopiedStyle = hasCopiedStyle,
                        onAddTextLayer = { viewModel.addTextLayer() },
                        onEditActiveLayer = {
                            if (canvasState.activeLayer.shapeConfig.isShape) {
                                selectedTab = 0
                                isPanelExpanded = true
                            } else {
                                showTextDialog = true
                            }
                        },
                        onDuplicateLayer = { viewModel.duplicateActiveLayer() },
                        onDeleteLayer = { viewModel.removeActiveLayer() },
                        onPasteStyle = { viewModel.pasteStyleToActiveLayer(context) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                    )
                }

                // 4. Ergonomic Bottom Control Console
                AnimatedVisibility(visible = !isPreviewMode, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
                        StudioConsoleDrawer(
                            selectedTab = selectedTab,
                            isPanelExpanded = isPanelExpanded,
                            canvasState = canvasState,
                            viewModel = viewModel,
                            onClosePanel = { isPanelExpanded = false },
                            onOpenTextEditor = { showTextDialog = true },
                            onOpenFontBrowser = { showFontBrowser = true },
                            onPickImage = { launchImagePicker(null, false) },
                            onRemoveImage = { viewModel.setBackgroundImageUri(null); Toast.makeText(context, "تمت إزالة صورة الخلفية", Toast.LENGTH_SHORT).show() },
                            onPickCollagePhoto = pickCollagePhoto,
                            onPickCustomMask = { launchImagePicker(null, true) }
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        val hasActivePhotoEffects = remember(canvasState) {
                            canvasState.filmPreset != app.xrtm8.athar.model.FilmPreset.NONE ||
                                canvasState.opticalLensState.isEnabled ||
                                canvasState.colorGradingEnabled ||
                                canvasState.toneCurveState.isEnabled ||
                                canvasState.cinematicGlowState.isEnabled ||
                                canvasState.filmGrainState.isEnabled ||
                                canvasState.glitchEffectState.isEnabled ||
                                canvasState.backgroundBlur > 0.5f ||
                                canvasState.flutedGlassState.isEnabled ||
                                canvasState.detailEnhancerState.isEnabled ||
                                kotlin.math.abs(canvasState.backgroundBrightness) > 0.01f ||
                                kotlin.math.abs(canvasState.backgroundContrast - 1f) > 0.01f ||
                                kotlin.math.abs(canvasState.backgroundSaturation - 1f) > 0.01f
                        }
                        val hasActiveLayerEffects = remember(canvasState.activeLayer) {
                            val l = canvasState.activeLayer
                            l.strokeWidth > 0.1f || l.outerGlowRadius > 0.1f || l.enableGlassBackdrop ||
                                l.gradientPreset != app.xrtm8.athar.model.LuxuryGradientPreset.NONE ||
                                l.customGradient.isEnabled || l.isHollowText
                        }

                        StudioDock(
                            selectedTab = selectedTab,
                            isPanelExpanded = isPanelExpanded,
                            isShapeSelected = canvasState.activeLayer.shapeConfig.isShape,
                            hasActivePhotoEffects = hasActivePhotoEffects,
                            hasActiveLayerEffects = hasActiveLayerEffects,
                            onTabSelected = { index ->
                                if (selectedTab == index) isPanelExpanded = !isPanelExpanded else { selectedTab = index; isPanelExpanded = true }
                            }
                        )
                    }
                }
            }

            // Floating "إرجاع الأدوات" Button in Clean Preview Mode (Requirement 4)
            PreviewReturnButton(
                visible = isPreviewMode,
                onClick = { isPreviewMode = false }
            )

            // Non-blocking Export / Project Loading Overlay
            AnimatedVisibility(
                visible = isExporting || isLoadingProject,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background((if (isAmoledWhite) AmoledWhite else AmoledBlack).copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isAmoledWhite) WhiteSurface else StudioSurface,
                        tonalElevation = 6.dp
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp)
                        ) {
                            CircularProgressIndicator(color = CherryAccent, modifier = Modifier.size(34.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (isLoadingProject) "جارٍ فتح المشروع..." else "جارٍ تصدير التصميم...",
                                color = if (isAmoledWhite) DarkText else PureWhite,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Modals & BottomSheets Helper
        if (showLayersManager) {
            app.xrtm8.athar.ui.dialogs.LayersManagerBottomSheet(
                state = canvasState,
                onDismiss = { showLayersManager = false },
                onSelectLayer = { viewModel.selectLayer(it) },
                onAddLayer = { viewModel.addTextLayer() },
                onAddImageLayer = {
                    isPickingOverlayImage = true
                    isPickingCustomMask = false
                    pendingCollageCellId = null
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onAddShape = { viewModel.addShapeLayer(it) },
                onDuplicateLayer = { viewModel.duplicateActiveLayer() },
                onDeleteLayer = { viewModel.removeActiveLayer() },
                onMoveLayerUp = { viewModel.moveActiveLayerUp() },
                onMoveLayerDown = { viewModel.moveActiveLayerDown() },
                onToggleVisibility = { viewModel.toggleLayerVisibility(it) },
                onRenameLayer = { id, name -> viewModel.renameLayer(id, name) }
            )
        }

        AtharStudioModals(
            context = context, canvasState = canvasState, viewModel = viewModel,
            customFonts = customFonts, projectsList = projectsList, isExporting = isExporting,
            showTextDialog = showTextDialog, onDismissTextDialog = { showTextDialog = false },
            showFontBrowser = showFontBrowser, onDismissFontBrowser = { showFontBrowser = false },
            showExportSheet = showExportSheet, onDismissExportSheet = { showExportSheet = false },
            showProjectsSheet = showProjectsSheet, onDismissProjectsSheet = { showProjectsSheet = false },
            onImportProjectRequest = { projectImportLauncher.launch("*/*") },
            pendingCropImageUri = pendingCropImageUri, onClearCrop = { pendingCropImageUri = null }
        )
    }
}

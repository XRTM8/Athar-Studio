package app.xrtm8.athar

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import app.xrtm8.athar.typography.AtharFontManager
import app.xrtm8.athar.ui.AtharHomeScreen
import app.xrtm8.athar.ui.AtharStudioScreen
import app.xrtm8.athar.ui.AtharStudioViewModel
import app.xrtm8.athar.ui.theme.AmoledBlack
import app.xrtm8.athar.ui.theme.AmoledWhite
import app.xrtm8.athar.ui.theme.AtharTheme
import app.xrtm8.athar.ui.viewmodel.StudioUiEvent
import app.xrtm8.athar.updater.AtharUpdateManager
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch

private object NoOpHapticFeedback : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {}
}

enum class AtharScreen {
    HOME,
    STUDIO
}

class MainActivity : ComponentActivity() {

    private lateinit var updateManager: AtharUpdateManager
    private val studioViewModel: AtharStudioViewModel by viewModels()

    private val deepLinkProjectUri = androidx.compose.runtime.mutableStateOf<android.net.Uri?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val uri = if (intent.action == Intent.ACTION_VIEW) intent.data else null
        if (uri != null) {
            deepLinkProjectUri.value = uri
            studioViewModel.openInitialProject(this, uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Enable Full-Screen Immersive Edge-to-Edge System Bar Integration
        enableEdgeToEdge()

        updateManager = AtharUpdateManager(applicationContext)
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { app.xrtm8.athar.project.AtharProjectManager.pruneOldCache(applicationContext) }
        }

        // Silent non-blocking update check in background upon launch (GitHub flavor only)
        if (BuildConfig.ENABLE_SELF_UPDATE) {
            val fromUpdateNotification = intent?.getBooleanExtra("SHOW_UPDATE_DIALOG", false) == true
            lifecycleScope.launch {
                val currentVersion = try {
                    packageManager.getPackageInfo(packageName, 0).versionName ?: BuildConfig.VERSION_NAME
                } catch (e: Exception) {
                    BuildConfig.VERSION_NAME
                }
                updateManager.checkForUpdates(
                    currentVersionName = currentVersion,
                    showNotificationOnFound = !fromUpdateNotification
                )
            }
        }

        // Preload Arabic typefaces asynchronously so cold-start UI renders immediately
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { AtharFontManager.preload(applicationContext) }
        }
        studioViewModel.initTheme(this)

        val initialProjectUri = if (intent?.action == Intent.ACTION_VIEW) intent.data else null

        if (initialProjectUri != null) {
            deepLinkProjectUri.value = initialProjectUri
            studioViewModel.openInitialProject(this, initialProjectUri)
        } else {
            studioViewModel.checkRecoveryDraft(this)
        }

        setContent {
            LaunchedEffect(studioViewModel) {
                studioViewModel.uiEvents.collect { event ->
                    when (event) {
                        is StudioUiEvent.ShareFile -> {
                            runCatching {
                                val uri = FileProvider.getUriForFile(
                                    this@MainActivity,
                                    "${packageName}.fileprovider",
                                    event.file
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = event.mimeType
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                                }
                                startActivity(Intent.createChooser(shareIntent, event.chooserTitle))
                            }.onFailure {
                                android.widget.Toast.makeText(
                                    this@MainActivity,
                                    "تعذر فتح نافذة المشاركة",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        is StudioUiEvent.SendToUpscale -> {
                            runCatching {
                                val uri = FileProvider.getUriForFile(
                                    this@MainActivity,
                                    "${packageName}.fileprovider",
                                    event.file
                                )
                                val upscaleIntent = Intent(Intent.ACTION_SEND).apply {
                                    setPackage("com.xrtm8.upscale")
                                    type = "application/octet-stream"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                if (upscaleIntent.resolveActivity(packageManager) != null) {
                                    startActivity(upscaleIntent)
                                } else {
                                    val fallback = Intent(
                                        Intent.ACTION_VIEW,
                                        android.net.Uri.parse("https://github.com/XRTM8/Athar-Motion/releases/latest")
                                    )
                                    startActivity(fallback)
                                }
                            }.onFailure {
                                android.widget.Toast.makeText(
                                    this@MainActivity,
                                    "تعذر فتح التطبيق أو المتصفح",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }
            }

            val isAmoledWhite by studioViewModel.isAmoledWhite.collectAsState()
            val appPrefs by studioViewModel.appPrefs.collectAsState()
            val defaultHaptic = LocalHapticFeedback.current
            val activeHaptic = remember(appPrefs.hapticEnabled, defaultHaptic) {
                if (appPrefs.hapticEnabled) defaultHaptic else NoOpHapticFeedback
            }

            // 2. Synchronize Status Bar & Navigation Bar light/dark appearance dynamically with AMOLED Theme
            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as? Activity)?.window ?: return@SideEffect
                    val insetsController = WindowCompat.getInsetsController(window, view)
                    insetsController.isAppearanceLightStatusBars = isAmoledWhite
                    insetsController.isAppearanceLightNavigationBars = isAmoledWhite
                }
            }

            val atharStrings = remember(appPrefs.appLanguage) {
                app.xrtm8.athar.ui.theme.AtharStrings.forCode(appPrefs.appLanguage)
            }
            val activeLayoutDirection = if (atharStrings.isEnglish) {
                LayoutDirection.Ltr
            } else {
                LayoutDirection.Rtl
            }
            AtharTheme(isAmoledWhite = isAmoledWhite) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides activeLayoutDirection,
                    app.xrtm8.athar.ui.theme.LocalAtharStrings provides atharStrings,
                    LocalHapticFeedback provides activeHaptic
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = if (isAmoledWhite) AmoledWhite else AmoledBlack
                    ) {
                        var currentScreen by androidx.compose.runtime.saveable.rememberSaveable {
                            mutableStateOf(
                                if (initialProjectUri != null) AtharScreen.STUDIO else AtharScreen.HOME
                            )
                        }
                        val pendingUri = deepLinkProjectUri.value
                        LaunchedEffect(pendingUri) {
                            if (pendingUri != null) {
                                currentScreen = AtharScreen.STUDIO
                            }
                        }

                        Crossfade(
                            targetState = currentScreen,
                            label = "ScreenCrossfade"
                        ) { screen ->
                            when (screen) {
                                AtharScreen.HOME -> {
                                    AtharHomeScreen(
                                        viewModel = studioViewModel,
                                        updateManager = updateManager,
                                        onNavigateToStudio = { currentScreen = AtharScreen.STUDIO }
                                    )
                                }
                                AtharScreen.STUDIO -> {
                                    AtharStudioScreen(
                                        updateManager = updateManager,
                                        viewModel = studioViewModel,
                                        onNavigateBackToHome = { currentScreen = AtharScreen.HOME }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

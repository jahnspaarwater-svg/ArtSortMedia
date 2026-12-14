package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ExplorerFloatingPreset
import com.example.data.MediaType
import com.example.data.SettingsAnchor
import com.example.ui.components.AppFunctionsDashboardOverlay
import com.example.ui.components.BatchRenameFilesDialog
import com.example.ui.components.CreateTextFileDialog
import com.example.ui.components.FileContextDropdownOverlay
import com.example.ui.components.FileMetadataTagsDialog
import com.example.ui.components.FilePreviewDialog
import com.example.ui.components.FloatingButtonDesignerDialog
import com.example.ui.components.FloatingDashboardTriggerButton
import com.example.ui.components.MediaTopBar
import com.example.ui.components.MusicPlayerBar
import com.example.ui.components.QuickRenameAndAssignDialog
import com.example.ui.components.RightEdgeFloatingStackHost
import com.example.ui.components.SourceRecoveryReportDialog
import com.example.ui.components.StorageAndDuplicatesDialog
import com.example.ui.components.SwipeBindingConfigDialog
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.ViewInAr
import com.example.ui.components.VoiceMemoRecordingPill
import com.example.ui.components.threeFingerCommandPalette
import com.example.ui.components.twoFingerContextMenu
import com.example.ui.screens.ConfirmDeleteCopyDialog
import com.example.ui.screens.FileManagerPanel
import com.example.ui.screens.FirstAssignActionDialog
import com.example.ui.screens.FloatingPlaylistDropdownOverlay
import com.example.media.AppMemoryModule
import com.example.ui.screens.AudioToolboxScreen
import com.example.ui.screens.BasicCadStudioScreen
import com.example.ui.screens.EverydayToolsScreen
import com.example.ui.screens.InfinityCanvasScreen
import com.example.ui.screens.QrColorStudioScreen
import com.example.ui.screens.GlobalTimerAndAlertOverlay
import com.example.ui.screens.ImageEditPanel
import com.example.ui.screens.ImageStageViewer
import com.example.ui.screens.KitchenRecipeAndTimerScreen
import com.example.ui.screens.KitchenStudioTab
import com.example.ui.screens.MarkdownWorkspaceScreen
import com.example.ui.screens.MediaListPanel
import com.example.ui.screens.MultiTrackStudioScreen
import com.example.ui.screens.NowPlayingStage
import com.example.ui.screens.OfflineWebBrowserScreen
import com.example.ui.screens.PlaylistManagerPanel
import com.example.ui.screens.PrecisionTrimEditorPanel
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SwipeDeckScreen
import com.example.ui.screens.TextEdgeStrip
import com.example.ui.screens.TrackListPanel
import com.example.ui.screens.TransparentTextOverlay
import com.example.ui.screens.VideoStageViewer
import com.example.ui.screens.WebCanvasStudioScreen
import com.example.ui.theme.SwipeDeckTheme
import com.example.viewmodel.HybridContext
import com.example.viewmodel.SwipeDeckViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

private data class IncomingSharePayload(
    val uris: List<Uri>,
    val text: String?,
    val subject: String?,
    val nonce: Long = System.nanoTime()
)

private data class IncomingQuickCaptureAction(
    val action: String,
    val returnToPrevApp: Boolean,
    val nonce: Long = System.nanoTime()
)

open class MainActivity : ComponentActivity() {
    private val pendingShareFlow = MutableStateFlow<IncomingSharePayload?>(null)
    private val pendingQuickCaptureFlow = MutableStateFlow<IncomingQuickCaptureAction?>(null)
    private val pendingStartRouteFlow = MutableStateFlow<Pair<String, Long>?>(null)
    private val trimMemoryEventFlow = MutableStateFlow<Pair<Int, Long>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.data.MiniAppHostRegistry.init(applicationContext)
        com.example.data.UniversalDropAndCrossLinkEngine.init(applicationContext)
        enableEdgeToEdge()
        extractSharePayload(intent)?.let { pendingShareFlow.value = it }
        extractQuickCaptureAction(intent)?.let { pendingQuickCaptureFlow.value = it }
        extractMiniAppStartRoute(intent)?.let { pendingStartRouteFlow.value = it to System.nanoTime() }
        setContent {
            val vm: SwipeDeckViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val incomingShare by pendingShareFlow.collectAsStateWithLifecycle()
            val incomingQuickCapture by pendingQuickCaptureFlow.collectAsStateWithLifecycle()
            val incomingStartRoute by pendingStartRouteFlow.collectAsStateWithLifecycle()
            val trimEvent by trimMemoryEventFlow.collectAsStateWithLifecycle()

            LaunchedEffect(incomingStartRoute) {
                val (route, _) = incomingStartRoute ?: return@LaunchedEffect
                pendingStartRouteFlow.value = null
                vm.switchToMode(route)
            }

            LaunchedEffect(trimEvent) {
                val (level, _) = trimEvent ?: return@LaunchedEffect
                trimMemoryEventFlow.value = null
                vm.onSystemTrimMemory(level)
            }

            LaunchedEffect(incomingShare?.nonce) {
                val payload = incomingShare ?: return@LaunchedEffect
                pendingShareFlow.value = null
                vm.handleSharedFromOtherApp(
                    uris = payload.uris,
                    sharedText = payload.text,
                    sharedSubject = payload.subject
                )
            }

            // Keep screen on when requested in settings
            DisposableEffect(settings.keepScreenOn) {
                if (settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            SwipeDeckTheme(
                accentColorHex = settings.accentColorHex,
                cornerRadiusDp = settings.cornerRadiusDp,
                oledBlack = settings.themeOledBlack
            ) {
                val runtimeConfig = remember(settings) {
                    com.example.ui.components.StudioRuntimeConfig.fromSettings(settings)
                }
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalStudioRuntimeConfig provides runtimeConfig
                ) {
                    HybridStudioRoot(
                        viewModel = vm,
                        incomingQuickCapture = incomingQuickCapture,
                        onConsumeQuickCapture = { pendingQuickCaptureFlow.value = null }
                    )
                }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.example.media.MemoryPressureGuard.onTrimMemory(level)
        trimMemoryEventFlow.value = level to System.nanoTime()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharePayload(intent)?.let { pendingShareFlow.value = it }
        extractQuickCaptureAction(intent)?.let { pendingQuickCaptureFlow.value = it }
        extractMiniAppStartRoute(intent)?.let { pendingStartRouteFlow.value = it to System.nanoTime() }
    }

    private fun extractMiniAppStartRoute(intent: Intent?): String? {
        val explicit = intent?.getStringExtra(com.example.data.MiniAppHostRegistry.EXTRA_MINI_APP_ROUTE)
        if (!explicit.isNullOrBlank()) return explicit
        val data = intent?.data
        if (data?.scheme == "swipedeck" && data.host == "miniapp") {
            return data.lastPathSegment?.uppercase()
        }
        return null
    }

    private fun extractQuickCaptureAction(intent: Intent?): IncomingQuickCaptureAction? {
        val action = intent?.action ?: return null
        val isQuick = action == com.example.media.SystemWideCaptureActions.ACTION_QUICK_SCREEN_RECORD ||
            action == com.example.media.SystemWideCaptureActions.ACTION_QUICK_INTERNAL_AUDIO ||
            action == com.example.media.SystemWideCaptureActions.ACTION_QUICK_MIC_TOGGLE
        if (!isQuick) return null
        val ret = intent.getBooleanExtra(com.example.media.SystemWideCaptureActions.EXTRA_RETURN_TO_PREV_APP, false)
        return IncomingQuickCaptureAction(action = action, returnToPrevApp = ret)
    }

    @Suppress("DEPRECATION")
    private fun extractSharePayload(intent: Intent?): IncomingSharePayload? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return null
        val uris = mutableListOf<Uri>()
        if (action == Intent.ACTION_SEND) {
            val single = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }
            if (single != null) uris.add(single)
        } else {
            val multiple = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            }
            if (!multiple.isNullOrEmpty()) uris.addAll(multiple)
        }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
        if (uris.isEmpty() && text.isNullOrBlank()) return null
        return IncomingSharePayload(uris = uris, text = text, subject = subject)
    }
}

@Composable
private fun HybridStudioRoot(
    viewModel: SwipeDeckViewModel,
    incomingQuickCapture: IncomingQuickCaptureAction?,
    onConsumeQuickCapture: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val fmState by viewModel.fmState.collectAsStateWithLifecycle()
    val studioProject by viewModel.studioProject.collectAsStateWithLifecycle()
    val studioHistoryFlags by viewModel.studioHistoryFlags.collectAsStateWithLifecycle()
    val studioExporting by viewModel.studioExporting.collectAsStateWithLifecycle()
    val studioSavedProjectFiles by viewModel.studioSavedProjectFiles.collectAsStateWithLifecycle()
    val recoveryReport by viewModel.recoveryReport.collectAsStateWithLifecycle()
    val mdOpenTabIds by viewModel.mdOpenTabIds.collectAsStateWithLifecycle()
    val mdActiveTabId by viewModel.mdActiveTabId.collectAsStateWithLifecycle()
    val toolsDialogOpen by viewModel.toolsDialogOpen.collectAsStateWithLifecycle()
    val toolsLoading by viewModel.toolsLoading.collectAsStateWithLifecycle()
    val storageBreakdown by viewModel.storageBreakdown.collectAsStateWithLifecycle()
    val duplicateGroups by viewModel.duplicateGroups.collectAsStateWithLifecycle()
    val contextMenuRequest by viewModel.contextMenuRequest.collectAsStateWithLifecycle()
    val quickRenameTarget by viewModel.quickRenameTarget.collectAsStateWithLifecycle()
    val batchRenameTargets by viewModel.batchRenameTargets.collectAsStateWithLifecycle()
    val metadataDialogTargets by viewModel.metadataDialogTargets.collectAsStateWithLifecycle()
    val allLibraryHashtags by viewModel.allLibraryHashtags.collectAsStateWithLifecycle()
    val recentRenamePrefixes by viewModel.recentRenamePrefixes.collectAsStateWithLifecycle()
    val voiceMemoState by viewModel.voiceMemoState.collectAsStateWithLifecycle()
    val heldFloatingPlaylist by viewModel.heldFloatingPlaylist.collectAsStateWithLifecycle()
    val activeWebCanvas by viewModel.activeWebCanvas.collectAsStateWithLifecycle()
    val offlineBrowserFile by viewModel.offlineBrowserFile.collectAsStateWithLifecycle()
    val savedOfflineWebFiles by viewModel.savedOfflineWebFiles.collectAsStateWithLifecycle()
    val webCanvasReturnSession by viewModel.webCanvasReturnSession.collectAsStateWithLifecycle()
    val kitchenStudioOpen by viewModel.kitchenStudioOpen.collectAsStateWithLifecycle()
    val everydayHubOpen by viewModel.everydayHubOpen.collectAsStateWithLifecycle()
    val cadStudioOpen by viewModel.cadStudioOpen.collectAsStateWithLifecycle()
    val audioToolboxOpen by viewModel.audioToolboxOpen.collectAsStateWithLifecycle()
    val infinityCanvasOpen by viewModel.infinityCanvasOpen.collectAsStateWithLifecycle()
    val qrColorStudioOpen by viewModel.qrColorStudioOpen.collectAsStateWithLifecycle()
    val kitchenStudioInitialTab by viewModel.kitchenStudioInitialTab.collectAsStateWithLifecycle()
    val activeRecipe by viewModel.activeRecipe.collectAsStateWithLifecycle()
    val savedRecipes by viewModel.savedRecipes.collectAsStateWithLifecycle()
    val weeklyFoodPrepPlan by viewModel.weeklyFoodPrepPlan.collectAsStateWithLifecycle()
    val timerAlarmState by viewModel.timerAlarmState.collectAsStateWithLifecycle()
    val ramTelemetry by viewModel.ramTelemetry.collectAsStateWithLifecycle()
    val projectionCaptureState by com.example.media.MediaCaptureHub.state.collectAsStateWithLifecycle()
    val clipboardManager = LocalClipboardManager.current
    val st = state.stage

    // Permission status refresh key & pending capture action states
    var permissionRefreshKey by remember { mutableIntStateOf(0) }
    var pendingPhotoFile by remember { mutableStateOf<File?>(null) }
    var pendingVideoFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraAction by remember { mutableStateOf<String?>(null) }
    var startMicAfterGrant by remember { mutableStateOf(false) }
    var startInternalAudioAfterMicGrant by remember { mutableStateOf(false) }
    var pendingProjectionMode by remember { mutableStateOf(com.example.media.ActiveCaptureMode.NONE) }
    var returnToPrevAppAfterCapture by remember { mutableStateOf(false) }
    var isTakingScreenshot by remember { mutableStateOf(false) }
    var isStartingScreenRecord by remember { mutableStateOf(false) }
    var activeCapturePreset by remember { mutableStateOf<com.example.data.CaptureButtonPreset?>(null) }
    var pendingScreenshotPreset by remember { mutableStateOf<com.example.data.CaptureButtonPreset?>(null) }

    val capturePresets = remember(settings.capturePresetsJson) {
        com.example.data.CapturePresetCodec.decode(settings.capturePresetsJson)
    }

    // Keep system-wide notification quick bar synced with Settings & recording state
    LaunchedEffect(settings.showSystemWideCaptureBar, projectionCaptureState.isRecording, permissionRefreshKey) {
        com.example.media.SystemWideCaptureBarController.syncBar(
            context = context,
            enabled = settings.showSystemWideCaptureBar,
            isProjectionRecording = projectionCaptureState.isRecording
        )
    }

    // Clear brief pre-recording flag once MediaCaptureForegroundService updates or times out
    LaunchedEffect(isStartingScreenRecord, projectionCaptureState.isRecording) {
        if (isStartingScreenRecord && projectionCaptureState.isRecording) {
            isStartingScreenRecord = false
        } else if (isStartingScreenRecord) {
            delay(2500L)
            isStartingScreenRecord = false
        }
    }

    // Frame-synced clean screenshot capture: hides Capture Button, Preset Buttons & toast BEFORE grabbing the frame
    LaunchedEffect(isTakingScreenshot) {
        if (!isTakingScreenshot) return@LaunchedEffect
        val shotPreset = pendingScreenshotPreset
        pendingScreenshotPreset = null
        // Wait 2 rendered frames + brief surface flush so all floating buttons are 100% gone from Window surface
        withFrameNanos { }
        withFrameNanos { }
        delay(90L)
        val act = context as? Activity
        if (act == null) {
            isTakingScreenshot = false
            viewModel.showStatus("Screenshot nicht verfügbar")
        } else {
            com.example.media.InstantScreenshotHelper.captureActivityScreenshot(
                activity = act,
                destDir = viewModel.getCaptureSubfolder(shotPreset?.folderName ?: "Bilder"),
                filePrefix = shotPreset?.filePrefix ?: "Screenshot"
            ) { res ->
                isTakingScreenshot = false
                res.onSuccess { file -> viewModel.onScreenshotCaptured(file) }
                    .onFailure { err -> viewModel.showStatus("Screenshot fehlgeschlagen: ${err.message}") }
            }
        }
    }

    DisposableEffect(Unit) {
        com.example.media.MediaCaptureHub.onRecordingSaved = { file, mode ->
            viewModel.onMediaCaptureSaved(file, mode)
        }
        com.example.media.MediaCaptureHub.onRecordingError = { msg ->
            isStartingScreenRecord = false
            viewModel.showStatus(msg)
        }
        onDispose {
            com.example.media.MediaCaptureHub.onRecordingSaved = null
            com.example.media.MediaCaptureHub.onRecordingError = null
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val mode = pendingProjectionMode
        val shouldReturn = returnToPrevAppAfterCapture
        val preset = activeCapturePreset
        pendingProjectionMode = com.example.media.ActiveCaptureMode.NONE
        returnToPrevAppAfterCapture = false
        activeCapturePreset = null
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            when (mode) {
                com.example.media.ActiveCaptureMode.SCREEN_VIDEO -> {
                    if (settings.hideCaptureButtonInRecording) {
                        isStartingScreenRecord = true
                    }
                    val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    val wantMic = preset?.withMicAudio ?: true
                    com.example.media.MediaCaptureHub.startScreenRecording(
                        context = context,
                        resultCode = result.resultCode,
                        resultData = data,
                        outputDir = viewModel.getCaptureSubfolder(preset?.folderName ?: "Videos"),
                        withMicAudio = hasMic && wantMic,
                        highQuality = preset?.highQuality ?: true,
                        filePrefix = preset?.filePrefix ?: "Bildschirm"
                    )
                    if (!settings.hideCaptureButtonInRecording) {
                        viewModel.showStatus("Bildschirmaufnahme gestartet")
                    }
                    if (shouldReturn) {
                        (context as? Activity)?.moveTaskToBack(true)
                    }
                }
                com.example.media.ActiveCaptureMode.INTERNAL_AUDIO -> {
                    com.example.media.MediaCaptureHub.startInternalAudioRecording(
                        context = context,
                        resultCode = result.resultCode,
                        resultData = data,
                        outputDir = viewModel.getCaptureSubfolder(preset?.folderName ?: "Audio"),
                        filePrefix = preset?.filePrefix ?: "Intern_Audio"
                    )
                    viewModel.showStatus("Interne Audio-Aufnahme gestartet")
                    if (shouldReturn) {
                        (context as? Activity)?.moveTaskToBack(true)
                    }
                }
                else -> Unit
            }
        } else {
            isStartingScreenRecord = false
            viewModel.showStatus("Aufnahme abgebrochen")
        }
    }

    fun launchMediaProjectionConsent(mode: com.example.media.ActiveCaptureMode) {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mpm == null) {
            viewModel.showStatus("Bildschirmaufnahme wird auf diesem Gerät nicht unterstützt")
            return
        }
        pendingProjectionMode = mode
        runCatching {
            mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
        }.onFailure {
            pendingProjectionMode = com.example.media.ActiveCaptureMode.NONE
            viewModel.showStatus("Freigabe-Dialog konnte nicht geöffnet werden")
        }
    }

    // Zero-permission Photo Picker & SAF Launchers
    val pickVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importMediaUris(uris, "Gerät/Galerie")
    }
    val openDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importMediaUris(uris, "Gerät/Dokumente")
    }
    val openFolderTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        viewModel.importFolderTree(uri)
    }
    val exportProfileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportProfileJsonToUri(uri)
    }
    val importProfileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importProfileJsonFromUri(uri)
    }

    // Quick Camera Photo & Video Capture Launchers (FileProvider)
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingPhotoFile
        pendingPhotoFile = null
        if (success && file != null) {
            viewModel.onQuickCameraCaptured(file, isVideo = false)
        } else {
            runCatching { file?.delete() }
        }
    }
    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val file = pendingVideoFile
        pendingVideoFile = null
        if (success && file != null) {
            viewModel.onQuickCameraCaptured(file, isVideo = true)
        } else {
            runCatching { file?.delete() }
        }
    }

    fun launchQuickPhotoNow(folderName: String = "Bilder", filePrefix: String = "Foto") {
        runCatching {
            val (file, uri) = viewModel.createQuickPhotoCaptureTarget(folderName, filePrefix)
            pendingPhotoFile = file
            takePictureLauncher.launch(uri)
        }.onFailure {
            viewModel.showStatus("Kamera konnte nicht gestartet werden")
        }
    }

    fun launchQuickVideoNow(folderName: String = "Videos", filePrefix: String = "Video") {
        runCatching {
            val (file, uri) = viewModel.createQuickVideoCaptureTarget(folderName, filePrefix)
            pendingVideoFile = file
            captureVideoLauncher.launch(uri)
        }.onFailure {
            viewModel.showStatus("Video-Kamera konnte nicht gestartet werden")
        }
    }

    // Compliant Runtime Permission Launchers (Mikrofon, Kamera, Benachrichtigungen)
    val requestMicPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRefreshKey++
        if (granted) {
            when {
                startInternalAudioAfterMicGrant -> {
                    startInternalAudioAfterMicGrant = false
                    launchMediaProjectionConsent(com.example.media.ActiveCaptureMode.INTERNAL_AUDIO)
                }
                startMicAfterGrant -> {
                    startMicAfterGrant = false
                    val preset = activeCapturePreset
                    activeCapturePreset = null
                    viewModel.startVoiceMemoRecording(
                        folderName = preset?.folderName ?: "Audio",
                        filePrefix = preset?.filePrefix ?: "Sprachmemo"
                    )
                }
                else -> viewModel.showStatus("Mikrofon-Berechtigung aktiviert")
            }
        } else {
            startMicAfterGrant = false
            startInternalAudioAfterMicGrant = false
            activeCapturePreset = null
            viewModel.showStatus("Mikrofon-Zugriff nicht erteilt")
        }
    }

    val requestCameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRefreshKey++
        val action = pendingCameraAction
        pendingCameraAction = null
        val preset = activeCapturePreset
        activeCapturePreset = null
        if (granted) {
            when (action) {
                "PHOTO" -> launchQuickPhotoNow(
                    folderName = preset?.folderName ?: "Bilder",
                    filePrefix = preset?.filePrefix ?: "Foto"
                )
                "VIDEO" -> launchQuickVideoNow(
                    folderName = preset?.folderName ?: "Videos",
                    filePrefix = preset?.filePrefix ?: "Video"
                )
                else -> viewModel.showStatus("Kamera-Berechtigung aktiviert")
            }
        } else {
            viewModel.showStatus("Kamera-Zugriff nicht erteilt")
        }
    }

    val requestNotifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRefreshKey++
        if (granted) {
            viewModel.refreshPlaybackNotificationNow()
            viewModel.showStatus("Sperrbildschirm-Benachrichtigungen aktiviert")
        } else {
            viewModel.showStatus("Benachrichtigungen nicht erteilt")
        }
    }

    val requestAllPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permissionRefreshKey++
        val grantedCount = results.values.count { it }
        if (results[Manifest.permission.POST_NOTIFICATIONS] == true) {
            viewModel.refreshPlaybackNotificationNow()
        }
        viewModel.showStatus(
            if (grantedCount == results.size && results.isNotEmpty()) {
                "Alle Berechtigungen aktiviert"
            } else {
                "$grantedCount von ${results.size} Berechtigungen aktiv"
            }
        )
    }

    val onTriggerQuickPhoto: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchQuickPhotoNow()
        } else {
            pendingCameraAction = "PHOTO"
            requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val onTriggerQuickVideo: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchQuickVideoNow()
        } else {
            pendingCameraAction = "VIDEO"
            requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val onTriggerVoiceMemoToggle: () -> Unit = {
        if (voiceMemoState.isRecording) {
            viewModel.stopAndSaveVoiceMemo()
        } else {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startVoiceMemoRecording()
            } else {
                startMicAfterGrant = true
                requestMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // Handle system-wide quick capture triggers from Quick Settings Tile or Status-Bar Capture Hub
    LaunchedEffect(incomingQuickCapture?.nonce) {
        val req = incomingQuickCapture ?: return@LaunchedEffect
        onConsumeQuickCapture()
        when (req.action) {
            com.example.media.SystemWideCaptureActions.ACTION_QUICK_SCREEN_RECORD -> {
                if (voiceMemoState.isRecording) viewModel.stopAndSaveVoiceMemo()
                returnToPrevAppAfterCapture = req.returnToPrevApp
                launchMediaProjectionConsent(com.example.media.ActiveCaptureMode.SCREEN_VIDEO)
            }
            com.example.media.SystemWideCaptureActions.ACTION_QUICK_INTERNAL_AUDIO -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    viewModel.showStatus("Internes Audio benötigt mindestens Android 10")
                } else {
                    if (voiceMemoState.isRecording) viewModel.stopAndSaveVoiceMemo()
                    returnToPrevAppAfterCapture = req.returnToPrevApp
                    val hasAudioPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (hasAudioPerm) {
                        launchMediaProjectionConsent(com.example.media.ActiveCaptureMode.INTERNAL_AUDIO)
                    } else {
                        startInternalAudioAfterMicGrant = true
                        requestMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            }
            com.example.media.SystemWideCaptureActions.ACTION_QUICK_MIC_TOGGLE -> {
                val wasRecording = voiceMemoState.isRecording
                onTriggerVoiceMemoToggle()
                if (!wasRecording && req.returnToPrevApp &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                ) {
                    (context as? Activity)?.moveTaskToBack(true)
                }
            }
        }
    }

    val onTriggerRequestAllPermissions: () -> Unit = {
        val toRequest = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            toRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = toRequest.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            viewModel.showStatus("Alle Berechtigungen sind bereits aktiv")
        } else {
            requestAllPermissionsLauncher.launch(missing.toTypedArray())
        }
    }

    // Back gesture hierarchy (with optional Double-Back to exit protection)
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    BackHandler(enabled = true) {
        val handled = viewModel.handleSystemBack()
        if (!handled) {
            if (settings.confirmBeforeExit) {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs < 2000L) {
                    (context as? ComponentActivity)?.finish()
                } else {
                    lastBackPressMs = now
                    viewModel.showStatus("Nochmals Zurück zum Beenden drücken")
                }
            } else {
                (context as? ComponentActivity)?.finish()
            }
        }
    }

    // Granular Auto-Hide timer for Level 0 (respects autoHideEnabled + 2..30s delay!)
    LaunchedEffect(
        settings.autoHideEnabled,
        st.barsVisible,
        st.interactionNonce,
        st.level,
        st.context,
        st.textOverlayOpen,
        settings.autoHideSeconds
    ) {
        if (!settings.autoHideEnabled) {
            if (!st.barsVisible) viewModel.notifyUserInteraction()
            return@LaunchedEffect
        }
        if (st.barsVisible && st.level == 0 && !st.textOverlayOpen && !st.settingsOpen && !st.playlistManagerOpen && st.context != HybridContext.DECK) {
            delay(settings.autoHideSeconds * 1000L)
            viewModel.hideBarsByAutoHide()
        }
    }

    // Diashow timer when running on Bild Level 0
    LaunchedEffect(st.slideshowRunning, st.context, st.level, settings.slideshowIntervalSeconds) {
        if (st.slideshowRunning && st.context == HybridContext.IMAGE && st.level == 0) {
            while (true) {
                delay(settings.slideshowIntervalSeconds * 1000L)
                viewModel.nextImage()
            }
        }
    }

    // Auto-dismiss visible Toast feedback pill
    LaunchedEffect(state.statusMessage) {
        if (state.statusMessage != null) {
            delay(2600L)
            viewModel.consumeStatusMessage()
        }
    }

    val isEditingText = st.textEditorOpen
    val isInStudio = st.context == HybridContext.STUDIO
    val isInWebOverlay = activeWebCanvas != null || offlineBrowserFile != null
    val isInSpecialOverlay = st.settingsOpen || st.playlistManagerOpen || st.audioEditorOpen || isEditingText || isInStudio || isInWebOverlay || kitchenStudioOpen || everydayHubOpen || cadStudioOpen || audioToolboxOpen || infinityCanvasOpen || qrColorStudioOpen ||
        ((st.context == HybridContext.IMAGE || st.context == HybridContext.VIDEO) && st.level == 2)

    // Automatically free RAM of unused modules whenever the user switches functional areas!
    val currentMemoryModule = when {
        qrColorStudioOpen -> AppMemoryModule.QR_COLOR_STUDIO
        infinityCanvasOpen -> AppMemoryModule.INFINITY_CANVAS
        audioToolboxOpen -> AppMemoryModule.AUDIO_TOOLBOX
        cadStudioOpen -> AppMemoryModule.CAD_STUDIO
        everydayHubOpen -> AppMemoryModule.EVERYDAY_TOOLS
        kitchenStudioOpen -> AppMemoryModule.KITCHEN_RECIPES
        offlineBrowserFile != null -> AppMemoryModule.OFFLINE_BROWSER
        activeWebCanvas != null -> AppMemoryModule.WEB_CANVAS
        st.settingsOpen || st.playlistManagerOpen -> AppMemoryModule.SETTINGS
        st.textEditorOpen -> AppMemoryModule.MARKDOWN
        st.context == HybridContext.STUDIO -> AppMemoryModule.VIDEO_STUDIO
        st.context == HybridContext.AUDIO && st.level == 2 -> AppMemoryModule.FILE_EXPLORER
        st.context == HybridContext.AUDIO -> AppMemoryModule.AUDIO_PLAYER
        st.context == HybridContext.VIDEO -> AppMemoryModule.VIDEO_VIEWER
        st.context == HybridContext.DECK -> AppMemoryModule.DECK_4X
        else -> AppMemoryModule.IMAGE_VIEWER
    }
    LaunchedEffect(currentMemoryModule) {
        viewModel.notifyActiveMemoryModule(currentMemoryModule)
        val miniApp = when (currentMemoryModule) {
            AppMemoryModule.CAD_STUDIO -> com.example.data.MiniAppId.CAD
            AppMemoryModule.VIDEO_STUDIO -> com.example.data.MiniAppId.STUDIO
            AppMemoryModule.FILE_EXPLORER -> com.example.data.MiniAppId.FILES
            AppMemoryModule.DECK_4X -> com.example.data.MiniAppId.DECK
            AppMemoryModule.MARKDOWN -> com.example.data.MiniAppId.MD
            AppMemoryModule.INFINITY_CANVAS -> com.example.data.MiniAppId.INFINITY_CANVAS
            AppMemoryModule.AUDIO_TOOLBOX -> com.example.data.MiniAppId.AUDIO_TOOLBOX
            AppMemoryModule.QR_COLOR_STUDIO -> com.example.data.MiniAppId.QR_COLOR
            AppMemoryModule.EVERYDAY_TOOLS -> com.example.data.MiniAppId.TOOLS
            AppMemoryModule.KITCHEN_RECIPES -> com.example.data.MiniAppId.KITCHEN
            AppMemoryModule.WEB_CANVAS, AppMemoryModule.OFFLINE_BROWSER -> com.example.data.MiniAppId.WEB
            AppMemoryModule.VIDEO_VIEWER -> com.example.data.MiniAppId.VIDEO
            AppMemoryModule.AUDIO_PLAYER -> com.example.data.MiniAppId.AUDIO
            else -> com.example.data.MiniAppId.IMAGE
        }
        com.example.data.MiniAppHostRegistry.onMiniAppEntered(miniApp)
    }

    val listSideMarginDp = (settings.trackListMarginCm * 48f).coerceAtLeast(8f).dp
    var commandPaletteOpen by remember { mutableStateOf(false) }
    var miniAppSwitcherOpen by remember { mutableStateOf(false) }
    var dropBridgeOpen by remember { mutableStateOf(false) }
    var crossLinkDialogOpen by remember { mutableStateOf(false) }
    var resourceVaultDialogOpen by remember { mutableStateOf(false) }

    val pieMacroExecutor: (com.example.ui.components.PieMenuMacro) -> Unit = remember(viewModel, settings) {
        { macro ->
            when (macro) {
                com.example.ui.components.PieMenuMacro.OPEN_COMMAND_PALETTE -> commandPaletteOpen = true
                com.example.ui.components.PieMenuMacro.TOGGLE_ECO_MODE -> {
                    val nextEco = !settings.perfEcoRenderMode
                    viewModel.updateSettings { it.copy(perfEcoRenderMode = nextEco) }
                    viewModel.showStatus(if (nextEco) "Eco-Render-Modus aktiviert (Akku & GPU sparen)" else "Pro-Render-Modus aktiviert")
                }
                com.example.ui.components.PieMenuMacro.OPEN_CONVERTER -> {
                    val samples = fmState.entries.filter { !it.isDir }.take(12).map {
                        com.example.data.CompressionSourceItem(
                            id = it.file.absolutePath,
                            name = it.file.name,
                            uriString = Uri.fromFile(it.file).toString(),
                            sizeBytes = it.sizeBytes,
                            localFile = it.file,
                            isImage = it.mediaType == MediaType.IMAGE
                        )
                    }
                    if (samples.isNotEmpty()) {
                        viewModel.openUniversalConverter(samples)
                    } else {
                        viewModel.switchToMode("FILES")
                        viewModel.showStatus("Wähle Dateien im Explorer für den Konverter.")
                    }
                }
                com.example.ui.components.PieMenuMacro.OPEN_CAD_STUDIO -> viewModel.openCadStudio()
                com.example.ui.components.PieMenuMacro.OPEN_INFINITY_CANVAS -> viewModel.openInfinityCanvas()
                com.example.ui.components.PieMenuMacro.RUN_RAM_OPTIMIZE -> {
                    com.example.media.SwipeDeckPreDecoder.clear()
                    com.example.media.MediaTimelineDiskCache.trimRamCache(aggressive = true)
                    viewModel.optimizeRamNow()
                }
                com.example.ui.components.PieMenuMacro.TOGGLE_PERF_HUD -> {
                    val nextHud = !settings.perfShowHud
                    viewModel.updateSettings { it.copy(perfShowHud = nextHud) }
                    viewModel.showStatus(if (nextHud) "Live Performance-HUD eingeblendet" else "Performance-HUD ausgeblendet")
                }
                com.example.ui.components.PieMenuMacro.OPEN_EXPLORER -> viewModel.switchToMode("FILES")
                com.example.ui.components.PieMenuMacro.OPEN_VIDEO_STUDIO -> viewModel.switchToMode("STUDIO")
                com.example.ui.components.PieMenuMacro.OPEN_MARKDOWN -> viewModel.openMarkdownWorkspace()
            }
        }
    }

    val mediaDragController = com.example.ui.components.rememberMediaDragToFloatingController()
    var edgeFloatingRevealed by remember { mutableStateOf(false) }
    var edgeFloatingNonce by remember { mutableLongStateOf(0L) }
    var bottomEdgePlayerRevealed by remember { mutableStateOf(false) }
    var bottomEdgePlayerNonce by remember { mutableLongStateOf(0L) }
    var abovePlayerStripRevealed by remember { mutableStateOf(false) }
    var abovePlayerStripNonce by remember { mutableLongStateOf(0L) }
    var postDropFloatingHold by remember { mutableStateOf(false) }
    var textCenterSwipeFocused by remember { mutableStateOf(true) }
    val curTextOverlayOpen by rememberUpdatedState(st.textOverlayOpen)

    LaunchedEffect(st.textOverlayOpen) {
        if (st.textOverlayOpen) {
            // Entering Text Mode always hides Floating Buttons (they only appear on 0.5s Drag-and-Drop!)
            edgeFloatingRevealed = false
        }
    }

    LaunchedEffect(mediaDragController.dropSuccessNonce) {
        if (mediaDragController.dropSuccessNonce > 0L) {
            postDropFloatingHold = true
            kotlinx.coroutines.delay(520L)
            postDropFloatingHold = false
        }
    }

    LaunchedEffect(edgeFloatingRevealed, edgeFloatingNonce, mediaDragController.isStageDropHighlightActive) {
        if (edgeFloatingRevealed && !mediaDragController.isStageDropHighlightActive) {
            val timeoutMs = (settings.autoHideSeconds.coerceIn(3, 12) * 1000L)
            kotlinx.coroutines.delay(timeoutMs)
            edgeFloatingRevealed = false
        }
    }

    LaunchedEffect(bottomEdgePlayerRevealed, bottomEdgePlayerNonce, mediaDragController.dragSourceIsPlayerStrip, mediaDragController.isStageDropHighlightActive) {
        if (bottomEdgePlayerRevealed && !(mediaDragController.dragSourceIsPlayerStrip && mediaDragController.isStageDropHighlightActive)) {
            val timeoutMs = (settings.autoHideSeconds.coerceIn(3, 12) * 1000L)
            kotlinx.coroutines.delay(timeoutMs)
            bottomEdgePlayerRevealed = false
        }
    }

    LaunchedEffect(abovePlayerStripRevealed, abovePlayerStripNonce, mediaDragController.dragSourceIsPlayerStrip, mediaDragController.isStageDropHighlightActive) {
        if (abovePlayerStripRevealed && !(mediaDragController.dragSourceIsPlayerStrip && mediaDragController.isStageDropHighlightActive)) {
            val timeoutMs = (settings.autoHideSeconds.coerceIn(3, 12) * 1000L)
            kotlinx.coroutines.delay(timeoutMs)
            abovePlayerStripRevealed = false
        }
    }

    val bumpFloatingReveal: () -> Unit = {
        edgeFloatingRevealed = true
        edgeFloatingNonce = System.nanoTime()
        viewModel.notifyUserInteraction()
    }
    val bumpPlayerOnlyReveal: () -> Unit = {
        bottomEdgePlayerRevealed = true
        bottomEdgePlayerNonce = System.nanoTime()
        edgeFloatingRevealed = false
    }
    val bumpAbovePlayerStripReveal: () -> Unit = {
        abovePlayerStripRevealed = true
        abovePlayerStripNonce = System.nanoTime()
        // Keep Floating Buttons hidden on plain touch; they reveal only on 0.5s Drag-and-Drop!
        if (!mediaDragController.isStageDropHighlightActive) {
            edgeFloatingRevealed = false
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        com.example.ui.components.LocalPieMacroExecutor provides pieMacroExecutor
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                val sideEdgePx = 36.dp.toPx()
                val bottomEdgePx = 56.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )
                    val pos = down.position
                    val isBottomEdge = pos.y >= size.height - bottomEdgePx
                    val isLeftEdge = pos.x <= sideEdgePx
                    val isRightEdge = pos.x >= size.width - sideEdgePx
                    val isSideEdge = (isLeftEdge || isRightEdge) && !isBottomEdge
                    when {
                        isBottomEdge -> {
                            // Bottom edge touched -> reveal ONLY the Player, keep ALL Floating Buttons hidden!
                            bottomEdgePlayerRevealed = true
                            bottomEdgePlayerNonce = System.nanoTime()
                            edgeFloatingRevealed = false
                        }
                        isSideEdge -> {
                            // Side edge touched -> wait to confirm it is NOT a vertical ↑/↓ Text Swipe!
                            var totalDx = 0f
                            var totalDy = 0f
                            var isVerticalEdgeSwipe = false
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                if (ev.changes.none { it.pressed }) break
                                val ch = ev.changes.firstOrNull() ?: continue
                                val d = ch.position - ch.previousPosition
                                totalDx += d.x
                                totalDy += d.y
                                if (kotlin.math.abs(totalDy) > 16f &&
                                    kotlin.math.abs(totalDy) >= kotlin.math.abs(totalDx)
                                ) {
                                    // Vertical swipe on side edge -> Text Swipe Mode! Keep Floating Buttons hidden!
                                    isVerticalEdgeSwipe = true
                                    edgeFloatingRevealed = false
                                }
                            }
                            if (!isVerticalEdgeSwipe && !curTextOverlayOpen) {
                                val dist = kotlin.math.hypot(totalDx, totalDy)
                                val inward = if (isRightEdge) -totalDx else totalDx
                                if (dist < 22f || (inward > 22f && kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy) * 1.35f)) {
                                    edgeFloatingRevealed = true
                                    edgeFloatingNonce = System.nanoTime()
                                }
                            }
                        }
                    }
                }
            }
            .threeFingerCommandPalette(
                enabled = settings.threeFingerCommandPaletteEnabled,
                onTrigger = { commandPaletteOpen = true }
            )
            .twoFingerContextMenu(
                enabled = settings.twoFingerContextMenuEnabled && !st.settingsOpen && !st.playlistManagerOpen,
                onTrigger = viewModel::onTwoFingerTapAt
            )
    ) {
        // =====================================================================
        // 1. PRIMARY STAGE LAYER (Bild / Video / Audio / 4x Sortier-Deck)
        // =====================================================================
        when (st.context) {
            HybridContext.IMAGE -> {
                when (st.level) {
                    0 -> {
                        val img = state.currentImage
                        val counter = if (state.images.isNotEmpty()) "${st.imageIndex + 1}/${state.images.size}" else "0/0"
                        LaunchedEffect(st.imageIndex, state.images.size) {
                            if (state.images.isNotEmpty()) {
                                com.example.media.SwipeDeckPreDecoder.preloadNeighbors(
                                    context = context,
                                    items = state.images,
                                    currentIndex = st.imageIndex
                                )
                            }
                        }
                        ImageStageViewer(
                            image = img,
                            indexText = counter,
                            settings = settings,
                            onNext = viewModel::nextImage,
                            onPrev = viewModel::prevImage,
                            onSwipeUpToVideo = { viewModel.switchToMode("VIDEO") },
                            onTapToggleBars = viewModel::toggleBarsVisibility,
                            onHoldForEditor = viewModel::openEditorForCurrent,
                            onZoomChanged = viewModel::setZoomed,
                            dragController = mediaDragController,
                            onDragDropAssign = viewModel::assignMediumByDragDrop
                        )
                    }
                    1 -> {
                        MediaListPanel(
                            mediaType = MediaType.IMAGE,
                            items = state.images,
                            activeIndex = st.imageIndex,
                            collectionsByFileId = state.membershipsByFileId,
                            selectedIds = st.listSelectedIds,
                            sideMargin = listSideMarginDp,
                            topBarClearance = 94.dp,
                            onSelectItem = viewModel::selectImageAt,
                            onToggleSelect = viewModel::toggleListSelection,
                            onSelectAll = { viewModel.selectAllInList(state.images.map { it.id }) },
                            onSelectRange = { viewModel.selectRangeInList(state.images.map { it.id }) },
                            onClearSelection = viewModel::clearListSelection,
                            onOpenEditor = viewModel::onTopBarSwipeDown,
                            onBack = { viewModel.onTopBarSwipeUp() }
                        )
                    }
                    else -> {
                        val img = state.currentImage
                        if (img != null) {
                            ImageEditPanel(
                                image = img,
                                isSaving = st.isEditorSaving,
                                onSaveCopy = viewModel::saveEditedImageCopy,
                                onClose = { viewModel.onTopBarSwipeUp() }
                            )
                        }
                    }
                }
            }

            HybridContext.VIDEO -> {
                when (st.level) {
                    0 -> {
                        VideoStageViewer(
                            video = state.currentVideo,
                            isPlaying = st.videoPlaying,
                            isMuted = st.videoMuted,
                            isLooping = st.videoLooping,
                            seekRequestMs = st.videoSeekRequestMs,
                            settings = settings,
                            onProgressUpdate = viewModel::updateVideoProgress,
                            onSeekConsumed = viewModel::consumeVideoSeekRequest,
                            onVideoCompleted = { if (!st.videoLooping) viewModel.nextVideo() },
                            onNext = viewModel::nextVideo,
                            onPrev = viewModel::prevVideo,
                            onSwipeLeftToImage = { viewModel.switchToMode("IMAGE") },
                            onTapToggleBars = viewModel::toggleBarsVisibility,
                            onHoldForEditor = viewModel::openEditorForCurrent,
                            onZoomChanged = viewModel::setZoomed,
                            dragController = mediaDragController,
                            onDragDropAssign = viewModel::assignMediumByDragDrop
                        )
                    }
                    1 -> {
                        MediaListPanel(
                            mediaType = MediaType.VIDEO,
                            items = state.videos,
                            activeIndex = st.videoIndex,
                            collectionsByFileId = state.membershipsByFileId,
                            selectedIds = st.listSelectedIds,
                            sideMargin = listSideMarginDp,
                            topBarClearance = 122.dp,
                            onSelectItem = viewModel::selectVideoAt,
                            onToggleSelect = viewModel::toggleListSelection,
                            onSelectAll = { viewModel.selectAllInList(state.videos.map { it.id }) },
                            onSelectRange = { viewModel.selectRangeInList(state.videos.map { it.id }) },
                            onClearSelection = viewModel::clearListSelection,
                            onOpenEditor = viewModel::onTopBarSwipeDown,
                            onBack = { viewModel.onTopBarSwipeUp() }
                        )
                    }
                    else -> {
                        val vid = state.currentVideo
                        if (vid != null) {
                            PrecisionTrimEditorPanel(
                                media = vid,
                                audioState = state.audioState,
                                isSaving = st.isEditorSaving,
                                onAudioTogglePlay = viewModel::toggleAudioPlayPause,
                                onAudioSeek = viewModel::seekAudioGlobal,
                                onSaveAudioTrim = viewModel::saveTrimmedAudioCopy,
                                onSaveVideoTrim = viewModel::saveTrimmedVideoCopy,
                                onSplitAtPlayhead = { splitMs -> viewModel.splitCurrentMediaAtPlayhead(isAudio = false, splitMs = splitMs) },
                                onExtractVideoSnapshot = viewModel::extractCurrentVideoSnapshot,
                                onExtractVideoAudio = viewModel::extractCurrentVideoAudio,
                                onClose = { viewModel.onTopBarSwipeUp() }
                            )
                        }
                    }
                }
            }

            HybridContext.AUDIO -> {
                when (st.level) {
                    0 -> {
                        NowPlayingStage(
                            track = state.currentAudio,
                            audioState = state.audioState,
                            settings = settings,
                            onPrevTrack = viewModel::prevAudioTrack,
                            onNextTrack = viewModel::nextAudioTrack,
                            onBackToList = viewModel::returnFromNowPlaying,
                            onOpenAudioEditor = viewModel::openAudioEditor,
                            onSwapThumbnail = viewModel::swapCurrentAudioThumbnail,
                            onTapToggleBars = viewModel::toggleBarsVisibility,
                            dragController = mediaDragController,
                            onDragDropAssign = viewModel::assignMediumByDragDrop
                        )
                    }
                    1 -> {
                        TrackListPanel(
                            tracks = state.audios,
                            audioState = state.audioState,
                            collectionsByFileId = state.membershipsByFileId,
                            selectedIds = st.listSelectedIds,
                            sideMargin = listSideMarginDp,
                            onPlayTrack = viewModel::playAudioTrackAt,
                            onOpenNowPlaying = viewModel::openNowPlayingForTrack,
                            onToggleSelect = viewModel::toggleListSelection,
                            onSelectAll = { viewModel.selectAllInList(state.audios.map { it.id }) },
                            onSelectRange = { viewModel.selectRangeInList(state.audios.map { it.id }) },
                            onClearSelection = viewModel::clearListSelection,
                            onOpenFileManager = viewModel::openFileManager,
                            onBack = viewModel::returnFromAudioTrackList
                        )
                    }
                    else -> {
                        FileManagerPanel(
                            state = fmState,
                            settings = settings,
                            libraryFiles = state.allFiles,
                            onSetLibraryView = viewModel::fmSetLibraryView,
                            onSelectLibraryAlbum = viewModel::fmSelectLibraryAlbum,
                            onOpenLibraryMediaFile = viewModel::fmOpenLibraryMediaFile,
                            onToggleLibrarySelectId = viewModel::fmToggleLibrarySelectId,
                            onLongPressLibrarySelectId = viewModel::fmLongPressLibrarySelectId,
                            onClearLibrarySelection = viewModel::fmClearLibrarySelection,
                            onResyncDeviceFolders = viewModel::fmResyncDeviceFolders,
                            onNavigateToDir = viewModel::fmNavigateTo,
                            onNavigateUp = viewModel::fmNavigateUp,
                            onOpenFile = viewModel::fmOpenFile,
                            onLoadCurrentFolderIntoPlayer = viewModel::fmLoadCurrentFolderIntoPlayer,
                            onCreateWebCanvasFromCurrentFolder = viewModel::openCurrentFolderInWebCanvas,
                            onOpen3DLibrary = { viewModel.open3DLibrary(fromCad = false) },
                            onOpenUniversalConverter = viewModel::openUniversalConverter,
                            onSearchChange = viewModel::fmSetSearch,
                            onTypeFilterChange = viewModel::fmSetTypeFilter,
                            onToggleGridView = { viewModel.updateSettings { it.copy(fmGridView = !it.fmGridView) } },
                            onUpdateSettings = viewModel::updateSettings,
                            onUpdateSort = { mode, desc, hidden ->
                                viewModel.updateSettings { it.copy(fmSortMode = mode, fmSortDescending = desc, fmShowHidden = hidden) }
                            },
                            onToggleBookmarkCurrentDir = viewModel::fmToggleBookmarkCurrentDir,
                            onToggleSelect = viewModel::fmToggleSelect,
                            onSelectAll = viewModel::fmSelectAll,
                            onSelectRange = viewModel::fmSelectRange,
                            onInvertSelection = viewModel::fmInvertSelection,
                            onSelectSameType = viewModel::fmSelectSameType,
                            onToggleDragSelect = viewModel::fmToggleDragSelect,
                            onLongPressRangeInPane = viewModel::fmLongPressRangeTo,
                            onSetPathSelectedInPane = viewModel::fmSetPathSelectedInPane,
                            onClearSelection = viewModel::fmClearSelection,
                            onHistoryBack = viewModel::fmHistoryBack,
                            onHistoryForward = viewModel::fmHistoryForward,
                            onNewTab = { viewModel.fmNewTab(openDashboard = true) },
                            onSelectTab = viewModel::fmSelectTab,
                            onCloseTab = viewModel::fmCloseTab,
                            onToggleDashboard = viewModel::fmToggleDashboard,
                            onOpenDashboardCategory = viewModel::fmOpenDashboardCategory,
                            onToggleDeepSearch = viewModel::fmToggleDeepSearch,
                            onSetMinSizeBytes = viewModel::fmSetMinSizeBytes,
                            onSetMaxAgeDays = viewModel::fmSetMaxAgeDays,
                            onResetSearchFilters = viewModel::fmResetSearchFilters,
                            onResolveConflict = viewModel::fmResolveConflict,
                            onCancelConflict = viewModel::fmCancelConflict,
                            onOpenZipBrowser = viewModel::fmOpenZipBrowser,
                            onZipBrowserNavigate = viewModel::fmZipBrowserNavigate,
                            onZipBrowserToggleSelect = viewModel::fmZipBrowserToggleSelect,
                            onZipBrowserSelectAllVisible = viewModel::fmZipBrowserSelectAllInPrefix,
                            onZipBrowserExtractSelected = viewModel::fmZipBrowserExtractSelected,
                            onZipBrowserExtractAll = viewModel::fmZipBrowserExtractAll,
                            onCloseZipBrowser = viewModel::fmCloseZipBrowser,
                            onOpenPropertiesInspector = { viewModel.fmOpenPropertiesInspector() },
                            onComputeInspectorChecksums = viewModel::fmComputeInspectorChecksums,
                            onClosePropertiesInspector = viewModel::fmClosePropertiesInspector,
                            onCopyStatus = viewModel::showStatus,
                            onCopySelected = viewModel::fmCopySelected,
                            onCutSelected = viewModel::fmCutSelected,
                            onPasteHere = viewModel::fmPasteHere,
                            onClearClipboard = viewModel::fmClearClipboard,
                            onDeleteSelected = viewModel::fmDeleteSelected,
                            onRestoreSelectedFromTrash = viewModel::fmRestoreSelectedFromTrash,
                            onEmptyTrash = viewModel::fmEmptyTrash,
                            onRenameSelected = viewModel::fmRename,
                            onBatchRenameSelected = viewModel::fmBatchRenameSelected,
                            onCreateFolder = viewModel::fmCreateFolder,
                            onCreateNewFile = viewModel::fmCreateNewFile,
                            onConvertM3uToCopies = viewModel::fmConvertM3uToCopies,
                            onRepairM3uFile = viewModel::fmRepairM3uFile,
                            onRunGlobalAutoRepair = viewModel::runGlobalAutoSourceRepair,
                            onZipSelected = viewModel::fmZipSelected,
                            onUnzipFile = viewModel::fmUnzipFile,
                            onOpenStorageAndDuplicates = viewModel::openStorageAndDuplicatesTool,
                            onOpenInMdEditor = viewModel::openDiskFileInMdWorkspace,
                            onSetActivePane = viewModel::fmSetActivePane,
                            onNavigateToDirInPane = { pane, dir -> viewModel.fmNavigateToInPane(pane, dir) },
                            onNavigateUpInPane = viewModel::fmNavigateUpInPane,
                            onToggleSelectInPane = viewModel::fmToggleSelectInPane,
                            onCopyAcrossPanes = viewModel::fmCopyAcrossPanes,
                            onMoveAcrossPanes = viewModel::fmMoveAcrossPanes,
                            onSwapPanes = viewModel::fmSwapPanes,
                            onSyncOtherPane = viewModel::fmSyncOtherPane,
                            onShareFile = { file ->
                                viewModel.buildShareIntent(file)?.let { intent ->
                                    runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Teilen")) }
                                }
                            },
                            onImportPhotoVideo = {
                                pickVisualMediaLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            onImportDocuments = {
                                openDocumentsLauncher.launch(arrayOf("audio/*", "video/*", "image/*", "text/*", "application/json"))
                            },
                            onImportFolderTree = { openFolderTreeLauncher.launch(null) },
                            isRecordingVoiceMemo = voiceMemoState.isRecording,
                            onCaptureQuickPhoto = onTriggerQuickPhoto,
                            onCaptureQuickVideo = onTriggerQuickVideo,
                            onToggleVoiceMemo = onTriggerVoiceMemoToggle,
                            onOpenPermissionsCenter = { viewModel.openSettings(SettingsAnchor.PERMISSIONS) },
                            onCompressImages = viewModel::compressImagesToWorkspace,
                            onCompressSourcesToZip = viewModel::compressSourcesToZip,
                            onCreatePdfFromImages = viewModel::createPdfFromImages,
                            onStripExifAndGps = viewModel::stripExifAndGpsFromImages,
                            onMergePdfs = viewModel::mergePdfFiles,
                            onExtractPdfPages = viewModel::extractPdfPagesToNewPdf,
                            onExportPdfPagesAsImages = viewModel::exportPdfPagesAsImages,
                            onBack = viewModel::openAudioTrackList
                        )
                    }
                }
            }

            HybridContext.DECK -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(bottom = 116.dp)
                ) {
                    SwipeDeckScreen(
                        state = state,
                        onSetDeckMode = viewModel::setDeckViewMode,
                        onSetFocusFilter = viewModel::setFocusMediaFilter,
                        onOpenFocusForType = viewModel::openFocusForType,
                        onDirectionalSwipe = viewModel::performDirectionalSwipe,
                        onAssignFilesToCollection = viewModel::assignFilesToFloatingCollection,
                        onToggleParallelSelection = viewModel::toggleParallelSelection,
                        onSelectAllTopParallel = viewModel::selectAllTopParallelCards,
                        onUndo = viewModel::undoLastSwipe,
                        onResetDeck = viewModel::resetDeckForResorting,
                        onOpenPreview = viewModel::openPreview,
                        onOpenSwipeConfig = { viewModel.setSwipeBindingDialogVisible(true) },
                        onOpenCreateCollection = { viewModel.setCreateCollectionDialogVisible(true) },
                        onImportFilesClick = {
                            openDocumentsLauncher.launch(arrayOf("audio/*", "video/*", "image/*", "text/*", "application/json"))
                        },
                        onToggleAudio = viewModel::toggleAudioPlayback,
                        onSeekAudio = viewModel::seekAudio
                    )
                }
            }

            HybridContext.STUDIO -> {
                MultiTrackStudioScreen(
                    project = studioProject,
                    canUndo = studioHistoryFlags.first,
                    canRedo = studioHistoryFlags.second,
                    isExporting = studioExporting,
                    allFiles = state.allFiles,
                    collections = state.collections,
                    filesByCollectionId = state.filesByCollectionId,
                    savedProjectFiles = studioSavedProjectFiles,
                    onInsertFile = viewModel::studioInsertFile,
                    onInsertQuickText = viewModel::studioInsertQuickText,
                    onAddTrack = viewModel::studioAddTrack,
                    onRemoveTrack = viewModel::studioRemoveTrack,
                    onToggleTrackMute = viewModel::studioToggleTrackMute,
                    onToggleTrackHidden = viewModel::studioToggleTrackHidden,
                    onToggleTrackLock = viewModel::studioToggleTrackLock,
                    onToggleTrackSolo = viewModel::studioToggleTrackSolo,
                    onApplyAutoDucking = viewModel::studioApplyAutoDucking,
                    onSplitClip = viewModel::studioSplitClip,
                    onDuplicateClip = viewModel::studioDuplicateClip,
                    onDeleteClip = viewModel::studioDeleteClip,
                    onMoveClip = viewModel::studioMoveClip,
                    onMoveClipWithSnap = viewModel::studioMoveClipWithSnap,
                    onTrimClip = viewModel::studioTrimClip,
                    onUpdateClip = viewModel::studioUpdateClip,
                    onRenameProject = viewModel::studioRenameProject,
                    onUndo = viewModel::studioUndo,
                    onRedo = viewModel::studioRedo,
                    onSaveProject = viewModel::studioSaveProject,
                    onLoadProjectFile = viewModel::studioLoadProjectFile,
                    onNewProject = viewModel::studioCreateNewProject,
                    onExportAudioMix = viewModel::studioExportAudioMix,
                    onExportCompositeFrame = viewModel::studioExportCompositeFrame,
                    onImportFiles = {
                        openDocumentsLauncher.launch(arrayOf("audio/*", "video/*", "image/*", "text/*", "application/json"))
                    },
                    onBack = { viewModel.switchToMode("IMAGE") }
                )
            }
        }

        // =====================================================================
        // 2. TRANSPARENT TEXT OVERLAY (Einheit B — over running Image / Video!)
        // =====================================================================
        if (st.textOverlayOpen && !isInSpecialOverlay) {
            if (st.textListOpen) {
                MediaListPanel(
                    mediaType = MediaType.TEXT,
                    items = state.texts,
                    activeIndex = st.textIndex,
                    collectionsByFileId = state.membershipsByFileId,
                    selectedIds = st.listSelectedIds,
                    sideMargin = listSideMarginDp,
                    topBarClearance = 94.dp,
                    onSelectItem = viewModel::selectTextAt,
                    onToggleSelect = viewModel::toggleListSelection,
                    onSelectAll = { viewModel.selectAllInList(state.texts.map { it.id }) },
                    onSelectRange = { viewModel.selectRangeInList(state.texts.map { it.id }) },
                    onClearSelection = viewModel::clearListSelection,
                    onCreateNewNote = { viewModel.setCreateTextDialogVisible(true) },
                    onOpenEditor = viewModel::onTopBarSwipeDown,
                    onBack = { viewModel.onTopBarSwipeUp() }
                )
            } else {
                val txtCounter = if (state.texts.isNotEmpty()) "${st.textIndex + 1}/${state.texts.size}" else "0/0"
                TransparentTextOverlay(
                    textFile = state.currentText,
                    indexLabel = txtCounter,
                    settings = settings,
                    centerSwipeFocused = textCenterSwipeFocused,
                    onToggleCenterSwipeFocus = {
                        textCenterSwipeFocused = !textCenterSwipeFocused
                        viewModel.showStatus(
                            if (textCenterSwipeFocused) "Text-Swipe auf Mitte fokussiert (↑↓ blättern)"
                            else "Scroll-Modus aktiv (Rand ↑↓ blättern)"
                        )
                    },
                    onNextText = viewModel::nextText,
                    onPrevText = viewModel::prevText,
                    onSaveInlineText = viewModel::saveTextDocument,
                    onUpdateSettings = viewModel::updateSettings,
                    onEditClick = viewModel::openTextEditor,
                    onOpenTextList = viewModel::openTextList,
                    onCloseOverlay = viewModel::closeTextOverlay,
                    dragController = mediaDragController,
                    onDragDropAssign = viewModel::assignMediumByDragDrop
                )
            }
        }

        // =====================================================================
        // 3. GLOBAL VERTICAL TEXT EDGE STRIPS (Left & Right Middle — NOT Corners)
        // =====================================================================
        if (!isInSpecialOverlay && !st.isZoomed && st.context != HybridContext.DECK) {
            TextEdgeStrip(
                isRightEdge = false,
                textOverlayOpen = st.textOverlayOpen,
                twoFingerEnabled = settings.textTwoFingerListGesture,
                excludeSystemGesture = settings.blockSystemBackEdge,
                swipeThresholdPx = settings.swipeThresholdPx.toFloat(),
                onVerticalSwipeUp = {
                    edgeFloatingRevealed = false
                    viewModel.onEdgeSwipeUp()
                },
                onVerticalSwipeDown = {
                    edgeFloatingRevealed = false
                    viewModel.onEdgeSwipeDown()
                },
                onTwoFingerList = viewModel::openTextList,
                onEdgeInward = viewModel::onEdgeInwardStep,
                onEdgeBackClose = viewModel::closeTextOverlay,
                onFocusTextCenterSwipe = {
                    edgeFloatingRevealed = false
                    textCenterSwipeFocused = true
                    viewModel.showStatus("Text-Swipe auf Mitte fokussiert")
                },
                modifier = Modifier.align(Alignment.CenterStart)
            )
            TextEdgeStrip(
                isRightEdge = true,
                textOverlayOpen = st.textOverlayOpen,
                twoFingerEnabled = settings.textTwoFingerListGesture,
                excludeSystemGesture = settings.blockSystemBackEdge,
                swipeThresholdPx = settings.swipeThresholdPx.toFloat(),
                onVerticalSwipeUp = {
                    edgeFloatingRevealed = false
                    viewModel.onEdgeSwipeUp()
                },
                onVerticalSwipeDown = {
                    edgeFloatingRevealed = false
                    viewModel.onEdgeSwipeDown()
                },
                onTwoFingerList = viewModel::openTextList,
                onEdgeInward = viewModel::onEdgeInwardStep,
                onEdgeBackClose = viewModel::closeTextOverlay,
                onFocusTextCenterSwipe = {
                    edgeFloatingRevealed = false
                    textCenterSwipeFocused = true
                    viewModel.showStatus("Text-Swipe auf Mitte fokussiert")
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        // =====================================================================
        // GRANULAR AUTO-HIDE STATE (Per-Target Visibility + Smooth Idle Opacity)
        // =====================================================================
        val isIdleLevel0 = settings.autoHideEnabled && !st.barsVisible &&
            st.level == 0 && !st.textOverlayOpen && st.context != HybridContext.DECK
        val idleVanish = settings.autoHideIdleOpacity <= 0.02f

        val playerBarsIdle = isIdleLevel0 && settings.autoHidePlayerBars
        val floatingIdle = isIdleLevel0 && settings.autoHideFloatingButtons
        val switcherIdle = isIdleLevel0 && settings.autoHideModeSwitcher

        val playerBarsAlpha by animateFloatAsState(
            targetValue = if (playerBarsIdle) settings.autoHideIdleOpacity else 1f,
            animationSpec = tween(260),
            label = "bars_idle_alpha"
        )
        val floatingAlpha by animateFloatAsState(
            targetValue = if (floatingIdle) settings.autoHideIdleOpacity else 1f,
            animationSpec = tween(260),
            label = "floating_idle_alpha"
        )
        val switcherAlpha by animateFloatAsState(
            targetValue = if (switcherIdle) settings.autoHideIdleOpacity else 1f,
            animationSpec = tween(260),
            label = "switcher_idle_alpha"
        )

        // =====================================================================
        // 4. TOP CONTEXT BAR (Bild / Video / Text — respects autoHidePlayerBars)
        // =====================================================================
        val isAtTopListLevel = ((st.context == HybridContext.IMAGE || st.context == HybridContext.VIDEO) && st.level == 1) ||
            (st.textOverlayOpen && st.textListOpen)
        val showTopBar = !isInSpecialOverlay && !st.isZoomed &&
            (!playerBarsIdle || !idleVanish || isAtTopListLevel) &&
            ((st.context == HybridContext.IMAGE || st.context == HybridContext.VIDEO) && st.level in 0..1 ||
                st.textOverlayOpen)

        AnimatedVisibility(
            visible = showTopBar,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .alpha(if (isAtTopListLevel) 1f else playerBarsAlpha)
        ) {
            val activeTopType = when {
                st.textOverlayOpen -> MediaType.TEXT
                st.context == HybridContext.VIDEO -> MediaType.VIDEO
                else -> MediaType.IMAGE
            }
            val topTitle = when (activeTopType) {
                MediaType.TEXT -> state.currentText?.name ?: "Text"
                MediaType.VIDEO -> state.currentVideo?.name ?: "Video"
                else -> state.currentImage?.name ?: "Bild"
            }
            val topCounter = when (activeTopType) {
                MediaType.TEXT -> if (state.texts.isNotEmpty()) "${st.textIndex + 1}/${state.texts.size}" else "0/0"
                MediaType.VIDEO -> if (state.videos.isNotEmpty()) "${st.videoIndex + 1}/${state.videos.size}" else "0/0"
                else -> if (state.images.isNotEmpty()) "${st.imageIndex + 1}/${state.images.size}" else "0/0"
            }
            MediaTopBar(
                mediaType = activeTopType,
                title = topTitle,
                counterLabel = topCounter,
                settings = settings,
                slideshowRunning = st.slideshowRunning,
                onToggleSlideshow = viewModel::toggleSlideshow,
                videoPlaying = st.videoPlaying,
                videoMuted = st.videoMuted,
                videoLooping = st.videoLooping,
                videoPosMs = st.videoPosMs,
                videoDurMs = st.videoDurMs,
                onToggleVideoPlay = viewModel::toggleVideoPlay,
                onToggleVideoMute = viewModel::toggleVideoMute,
                onToggleVideoLoop = viewModel::toggleVideoLoop,
                onSeekVideo = viewModel::requestVideoSeek,
                onPrev = {
                    when (activeTopType) {
                        MediaType.TEXT -> viewModel.prevText()
                        MediaType.VIDEO -> viewModel.prevVideo()
                        else -> viewModel.prevImage()
                    }
                },
                onNext = {
                    when (activeTopType) {
                        MediaType.TEXT -> viewModel.nextText()
                        MediaType.VIDEO -> viewModel.nextVideo()
                        else -> viewModel.nextImage()
                    }
                },
                onOpenList = viewModel::openMediaListForCurrent,
                onOpenEditor = viewModel::openEditorForCurrent,
                onCloseTextOverlay = viewModel::closeTextOverlay,
                onSwipeDown = viewModel::onTopBarSwipeDown,
                onSwipeUp = viewModel::onTopBarSwipeUp,
                onHoldSettings = { viewModel.openSettings(SettingsAnchor.PLAYER_BARS) },
                onUserInteraction = viewModel::notifyUserInteraction,
                onTapTitleRename = viewModel::openQuickRenameForCurrent,
                onOpenContextMenu = { viewModel.openContextMenuForCurrent() },
                isListLevel = isAtTopListLevel
            )
        }

        // =====================================================================
        // 5. TIKTOK-STYLE FLOATING PLAYLIST BUTTONS STACK (Edge-Reveal OR 0.5s Drag Active!)
        // In Text Mode (`st.textOverlayOpen`): ONLY shown during active 0.5s Drag-and-Drop!
        // =====================================================================
        val allowEdgeFloatingNow = edgeFloatingRevealed && !st.textOverlayOpen
        val floatingPlaylistsRevealedByDrag = mediaDragController.isStageDropHighlightActive || postDropFloatingHold
        val showFloatingPlaylists = !isInSpecialOverlay && !st.isZoomed && st.context != HybridContext.DECK &&
            (allowEdgeFloatingNow || floatingPlaylistsRevealedByDrag)

        val activeMediumCols = state.activeMediumForFloating?.let { m ->
            state.membershipsByFileId[m.id].orEmpty().map { it.id }.toSet()
        }.orEmpty()

        AnimatedVisibility(
            visible = showFloatingPlaylists,
            enter = slideInHorizontally(tween(180)) { it / 2 } + fadeIn(tween(160)),
            exit = slideOutHorizontally(tween(210)) { it / 2 } + fadeOut(tween(190)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp)
                .alpha(if (floatingPlaylistsRevealedByDrag || allowEdgeFloatingNow) 1f else floatingAlpha)
        ) {
            val isInFileExplorer = st.context == HybridContext.AUDIO && st.level == 2
            val fmLibrarySelectionActive = isInFileExplorer &&
                fmState.libraryViewActive &&
                !settings.fmSplitScreen &&
                !fmState.showDashboard &&
                fmState.librarySelectedIds.isNotEmpty()
            val explorerSelectedCount = if (fmState.libraryViewActive && !settings.fmSplitScreen) {
                fmState.librarySelectedIds.size
            } else {
                fmState.selectedPaths.size
            }
            RightEdgeFloatingStackHost(
                isInFileExplorer = isInFileExplorer,
                explorerSelectedCount = explorerSelectedCount,
                explorerLibraryViewActive = fmState.libraryViewActive,
                playlists = state.collections,
                activeMediumCollectionIds = activeMediumCols,
                playlistSelectedCount = when {
                    fmLibrarySelectionActive -> fmState.librarySelectedIds.size
                    st.level >= 1 || st.textListOpen -> st.listSelectedIds.size
                    else -> 0
                },
                settings = settings,
                onPlaylistTap = { col ->
                    bumpFloatingReveal()
                    viewModel.onFloatingPlaylistTapped(col)
                },
                onAddFloatingButton = {
                    bumpFloatingReveal()
                    viewModel.setCreateCollectionDialogVisible(true)
                },
                onHoldPlaylistForSettings = { col ->
                    bumpFloatingReveal()
                    viewModel.openFloatingPlaylistDropdown(col)
                },
                onPlaylistOffsetSaved = viewModel::saveFloatingPlaylistOffset,
                onTriggerExplorerPreset = { preset ->
                    bumpFloatingReveal()
                    when (preset) {
                        ExplorerFloatingPreset.ASPECT_PROFILE -> {
                            val nextMode = if (settings.fmGridAspectMode == 3) 0 else 3
                            viewModel.updateSettings { it.copy(fmGridAspectMode = nextMode, fmGridView = true) }
                            viewModel.showStatus(
                                if (nextMode == 3) "Original-Profil (Hochkant/Quer) aktiv"
                                else "1:1 Quadrat-Raster aktiv"
                            )
                        }
                        ExplorerFloatingPreset.VIEW_MODE -> {
                            if (fmState.libraryViewActive) {
                                viewModel.fmSetLibraryView(false)
                                viewModel.showStatus("Ordner-Ansicht aktiv")
                            } else {
                                val nextGrid = !settings.fmGridView
                                viewModel.updateSettings { it.copy(fmGridView = nextGrid) }
                                viewModel.showStatus(if (nextGrid) "Rasteransicht aktiv" else "Listenansicht aktiv")
                            }
                        }
                        ExplorerFloatingPreset.SELECT_ALL -> {
                            if (fmState.libraryViewActive && !settings.fmSplitScreen) {
                                if (fmState.librarySelectedIds.isNotEmpty()) {
                                    viewModel.fmClearLibrarySelection()
                                } else {
                                    state.allFiles.take(120).forEach { f -> viewModel.fmToggleLibrarySelectId(f.id) }
                                }
                            } else {
                                if (fmState.selectedPaths.isNotEmpty()) viewModel.fmClearSelection()
                                else viewModel.fmSelectAll()
                            }
                        }
                        ExplorerFloatingPreset.NEW_FOLDER -> Unit
                        ExplorerFloatingPreset.WEB_CANVAS -> viewModel.openCurrentFolderInWebCanvas()
                        ExplorerFloatingPreset.STORAGE_TOOLS -> viewModel.openStorageAndDuplicatesTool()
                        ExplorerFloatingPreset.QUICK_IMPORT -> {
                            pickVisualMediaLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }
                        ExplorerFloatingPreset.SPLIT_SCREEN -> {
                            val nextSplit = !settings.fmSplitScreen
                            viewModel.updateSettings { it.copy(fmSplitScreen = nextSplit) }
                            viewModel.showStatus(if (nextSplit) "Split-Screen (2 Ordner) aktiv" else "Einzelansicht aktiv")
                        }
                    }
                },
                onCreateExplorerFolder = viewModel::fmCreateFolder,
                onOpenExplorerPresetSettings = { viewModel.openSettings(SettingsAnchor.FILE_MANAGER) },
                onExplorerOffsetSaved = { ox, oy ->
                    viewModel.updateSettings { it.copy(explorerFloatingOffsetX = ox, explorerFloatingOffsetY = oy) }
                },
                onUserInteraction = bumpFloatingReveal,
                dragController = mediaDragController
            )
        }

        // (MediaDragToFloatingOverlay rendered right after Layer 7 so dragged media always floats above bottom bars!)

        // =====================================================================
        // 6. OPTIONAL FLOATING MODE SWITCHER (Left Edge — ONLY shown on Side-Edge Tap, NEVER in Text Mode!)
        // =====================================================================
        val showSwitcher = settings.showMediaSwitcherBar && !isInSpecialOverlay && !st.isZoomed &&
            allowEdgeFloatingNow && !floatingPlaylistsRevealedByDrag

        val switcherActiveKey = when {
            qrColorStudioOpen -> "QR_COLOR"
            infinityCanvasOpen -> "INFINITY_CANVAS"
            audioToolboxOpen -> "AUDIO_TOOLBOX"
            cadStudioOpen -> "CAD"
            everydayHubOpen -> "TOOLS"
            kitchenStudioOpen -> "KITCHEN"
            isInWebOverlay -> "WEB"
            st.settingsOpen -> "SETTINGS"
            st.textEditorOpen -> "MD"
            st.context == HybridContext.STUDIO -> "STUDIO"
            st.context == HybridContext.AUDIO && st.level == 2 -> "FILES"
            st.textOverlayOpen -> "TEXT"
            st.context == HybridContext.VIDEO -> "VIDEO"
            st.context == HybridContext.AUDIO -> "AUDIO"
            st.context == HybridContext.DECK -> "DECK"
            else -> "IMAGE"
        }

        AnimatedVisibility(
            visible = showSwitcher,
            enter = slideInHorizontally(tween(180)) { -it / 2 } + fadeIn(tween(160)),
            exit = slideOutHorizontally(tween(210)) { -it / 2 } + fadeOut(tween(190)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 10.dp)
                .alpha(if (allowEdgeFloatingNow) 1f else switcherAlpha)
        ) {
            FloatingDashboardTriggerButton(
                activeMode = switcherActiveKey,
                runningTimerCount = timerAlarmState.runningTimerCount,
                savedOffsetX = settings.switcherOffsetX,
                savedOffsetY = settings.switcherOffsetY,
                iconSizeDp = settings.iconSizeDp,
                showLabel = settings.iconShowLabel,
                locked = settings.floatingButtonsLocked,
                snapToGrid = settings.floatingSnapToGrid,
                showDragNameBadge = settings.showDragNameBadge,
                hapticEnabled = settings.hapticFeedbackEnabled,
                onOpenDashboard = {
                    bumpFloatingReveal()
                    viewModel.openAppDashboard()
                },
                onHoldSettings = {
                    bumpFloatingReveal()
                    viewModel.openSettings(SettingsAnchor.PLAYLISTS)
                },
                onOffsetSaved = viewModel::saveSwitcherOffset,
                onUserInteraction = bumpFloatingReveal
            )
        }

        // =====================================================================
        // 7. BOTTOM MUSIC PLAYER BAR + TRANSPARENT ABOVE-PLAYER SONG-INFO DRAG STRIP
        //    - Touching bottom edge reveals ONLY the Player (no Floating Buttons).
        //    - Touching directly above the Player reveals the transparent Song-Info border.
        //    - Holding 0.5s directly above the Player enters Drag-and-Drop to assign/move
        //      the active song straight into any Floating Button!
        // =====================================================================
        val draggingFromPlayerStrip = mediaDragController.dragSourceIsPlayerStrip &&
            (mediaDragController.isStageDropHighlightActive || mediaDragController.isDragInteractionVisible)
        val showMusicBar = !isInSpecialOverlay && !st.isZoomed &&
            (!mediaDragController.isDragInteractionVisible || draggingFromPlayerStrip) &&
            (bottomEdgePlayerRevealed || (!playerBarsIdle || !idleVanish))

        if (!isInSpecialOverlay && !st.isZoomed) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                com.example.ui.components.AbovePlayerSongInfoStrip(
                    audioState = state.audioState,
                    settings = settings,
                    visible = abovePlayerStripRevealed,
                    dragController = mediaDragController,
                    onRevealStrip = bumpAbovePlayerStripReveal,
                    onDragDropAssign = viewModel::assignMediumByDragDrop,
                    onDoubleTapOpenThumbnail = viewModel::openNowPlayingThumbnailMode
                )

                if (!showMusicBar && !mediaDragController.isDragInteractionVisible) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(bottom = 4.dp)
                                .width(44.dp)
                                .height(3.dp)
                                .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(99.dp))
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showMusicBar,
                    enter = fadeIn(tween(160)) + slideInVertically(tween(180)) { it },
                    exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it },
                    modifier = Modifier.alpha(if (bottomEdgePlayerRevealed || draggingFromPlayerStrip) 1f else playerBarsAlpha)
                ) {
                    MusicPlayerBar(
                        audioState = state.audioState,
                        settings = settings,
                        onTogglePlay = {
                            bumpPlayerOnlyReveal()
                            viewModel.toggleAudioPlayPause()
                        },
                        onPrevTrack = {
                            bumpPlayerOnlyReveal()
                            viewModel.prevAudioTrack()
                        },
                        onNextTrack = {
                            bumpPlayerOnlyReveal()
                            viewModel.nextAudioTrack()
                        },
                        onSeek = { pos ->
                            bumpPlayerOnlyReveal()
                            viewModel.seekAudioGlobal(pos)
                        },
                        onToggleShuffle = {
                            bumpPlayerOnlyReveal()
                            viewModel.toggleAudioShuffle()
                        },
                        onToggleRepeatOne = {
                            bumpPlayerOnlyReveal()
                            viewModel.toggleAudioRepeatOne()
                        },
                        onVolumeChange = { vol ->
                            bumpPlayerOnlyReveal()
                            viewModel.setAudioVolume(vol)
                        },
                        onSwipeUp = {
                            bumpPlayerOnlyReveal()
                            viewModel.onMusicBarSwipeUp()
                        },
                        onSwipeDown = {
                            bottomEdgePlayerRevealed = false
                            viewModel.onMusicBarSwipeDown()
                        },
                        onHoldSettings = { viewModel.openSettings(SettingsAnchor.PLAYER_BARS) },
                        onUserInteraction = bumpPlayerOnlyReveal,
                        onOpenSettingsClick = if (st.context == HybridContext.AUDIO && st.level == 2) {
                            { viewModel.openSettings(SettingsAnchor.TOP) }
                        } else null,
                        showEmbeddedTitleStrip = false,
                        applyNavigationBarsPadding = false
                    )
                }
            }
        }

        // =====================================================================
        // 7b. 0.5s MEDIA DRAG-TO-FLOATING OVERLAY (Always above Stage, Floating Buttons & Player)
        // =====================================================================
        com.example.ui.components.MediaDragToFloatingOverlay(
            controller = mediaDragController,
            modifier = Modifier.fillMaxSize()
        )

        // =====================================================================
        // 8. FULLSCREEN OVERLAYS: AUDIO EDITOR / TEXT EDITOR / SETTINGS / PLAYLISTS
        // =====================================================================
        if (st.audioEditorOpen) {
            state.currentAudio?.let { track ->
                PrecisionTrimEditorPanel(
                    media = track,
                    audioState = state.audioState,
                    isSaving = st.isEditorSaving,
                    onAudioTogglePlay = viewModel::toggleAudioPlayPause,
                    onAudioSeek = viewModel::seekAudioGlobal,
                    onSaveAudioTrim = viewModel::saveTrimmedAudioCopy,
                    onSaveVideoTrim = viewModel::saveTrimmedVideoCopy,
                    onSplitAtPlayhead = { splitMs -> viewModel.splitCurrentMediaAtPlayhead(isAudio = true, splitMs = splitMs) },
                    onClose = viewModel::closeAudioEditor
                )
            }
        }

        if (st.textEditorOpen) {
            val openTabs = mdOpenTabIds.mapNotNull { tabId ->
                state.texts.firstOrNull { it.id == tabId }
            }
            MarkdownWorkspaceScreen(
                openTabs = openTabs,
                activeTabId = mdActiveTabId,
                allTextFiles = state.texts,
                onSelectTab = viewModel::selectMdTab,
                onCloseTab = viewModel::closeMdTab,
                onOpenExistingFile = viewModel::openFileInMdWorkspace,
                onCreateNewNote = viewModel::createMdNoteInWorkspace,
                onSaveTab = viewModel::saveMdTabContent,
                onOpenOrCreateWikiLink = viewModel::openOrCreateWikiLink,
                onOpenExplorer = {
                    viewModel.closeTextEditor()
                    viewModel.openFileManager()
                },
                onClose = viewModel::closeTextEditor
            )
        }

        if (st.settingsOpen && !st.playlistManagerOpen) {
            SettingsScreen(
                settings = settings,
                anchor = st.settingsAnchor,
                linkedDeviceFolderCount = fmState.linkedDeviceFolders.size,
                permissionRefreshKey = permissionRefreshKey,
                onUpdateSettings = viewModel::updateSettings,
                onOpenPlaylistManager = viewModel::openPlaylistManager,
                onResetFloatingPositions = viewModel::resetAllFloatingButtonPositions,
                onRunGlobalAutoRepair = viewModel::runGlobalAutoSourceRepair,
                onExportProfileJson = { exportProfileLauncher.launch("swipedeck_profil.json") },
                onImportProfileJson = { importProfileLauncher.launch(arrayOf("application/json", "text/plain")) },
                onLinkDeviceFolder = { openFolderTreeLauncher.launch(null) },
                onRequestMicPermission = {
                    startMicAfterGrant = false
                    requestMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onRequestCameraPermission = {
                    pendingCameraAction = null
                    requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                },
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        requestNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.refreshPlaybackNotificationNow()
                        viewModel.showStatus("Benachrichtigungen sind auf diesem Gerät aktiv")
                    }
                },
                onRequestAllPermissions = onTriggerRequestAllPermissions,
                onBack = viewModel::closeSettings
            )
        }

        if (st.playlistManagerOpen) {
            PlaylistManagerPanel(
                playlists = state.collections,
                mediaThumbnails = state.images + state.videos,
                settings = settings,
                onSaveButtonDraft = viewModel::saveFloatingButtonDraft,
                onToggleFloating = viewModel::togglePlaylistFloating,
                onChangeAction = viewModel::updatePlaylistAction,
                onUpdateFolder = viewModel::updatePlaylistFolder,
                onUpdateColor = viewModel::updatePlaylistColor,
                onConvertPlaylistToCopies = viewModel::convertPlaylistCollectionToCopies,
                onRunGlobalAutoRepair = viewModel::runGlobalAutoSourceRepair,
                onDeletePlaylist = viewModel::deletePlaylistById,
                onBack = viewModel::closePlaylistManager
            )
        }

        // =====================================================================
        // 8b. TWO-FINGER / RIGHT-CLICK CONTEXT MENU OVERLAY
        // =====================================================================
        val ctxAssignedIds = contextMenuRequest?.file?.let { f ->
            state.membershipsByFileId[f.id].orEmpty().map { it.id }.toSet()
        }.orEmpty()

        FileContextDropdownOverlay(
            request = contextMenuRequest,
            settings = settings,
            collections = state.collections,
            assignedCollectionIds = ctxAssignedIds,
            onDismiss = viewModel::dismissContextMenu,
            onRenameFiles = viewModel::openRenameForFiles,
            onEditMetadataTags = viewModel::openMetadataDialogForFiles,
            onConfigureContextMenu = { viewModel.openSettings(SettingsAnchor.CONTEXT_MENU) },
            onAssignCollection = viewModel::contextAssignFilesToCollection,
            onJumpToFolder = viewModel::jumpToFileFolderInExplorer,
            onOpenInEditor = viewModel::openFileInMatchingEditor,
            onOpenLinkedNote = viewModel::openOrCreateLinkedNoteForMedia,
            onInsertIntoStudio = viewModel::insertFileIntoStudioAndOpen,
            onDuplicateFile = viewModel::duplicateFileInLibrary,
            onToggleStar = { file ->
                if (file.id > 0L) {
                    viewModel.toggleStar(file)
                    viewModel.showStatus(if (file.isStarred) "Favorit entfernt" else "Als Favorit markiert ★")
                }
            },
            onCopyNameOrPath = { file, copyPath ->
                val text = if (copyPath) file.folderPath.ifBlank { file.uriString } else file.name
                clipboardManager.setText(AnnotatedString(text))
                viewModel.showStatus(if (copyPath) "Pfad kopiert" else "Dateiname kopiert: ${file.name}")
            },
            onShareFile = { file ->
                val shareIntent = viewModel.buildShareIntentForMedia(file)
                if (shareIntent != null) {
                    runCatching {
                        context.startActivity(Intent.createChooser(shareIntent, "Teilen: ${file.name}"))
                    }.onFailure {
                        viewModel.showStatus("Teilen fehlgeschlagen")
                    }
                } else {
                    viewModel.showStatus("Datei liegt nicht lokal zum Teilen vor")
                }
            },
            onShowProperties = viewModel::openPropertiesForMediaFile,
            onDeleteOrTrash = viewModel::trashOrDeleteMediaFiles,
            onConvertFiles = viewModel::openUniversalConverterForMedia
        )

        // =====================================================================
        // 8c. LIVE VOICE MEMO RECORDING FLOATING PILL
        // =====================================================================
        AnimatedVisibility(
            visible = voiceMemoState.isRecording,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp)
        ) {
            VoiceMemoRecordingPill(
                elapsedMs = voiceMemoState.elapsedMs,
                amplitude = voiceMemoState.amplitude,
                onStopAndSave = viewModel::stopAndSaveVoiceMemo,
                onCancel = viewModel::cancelVoiceMemoRecording
            )
        }

        // =====================================================================
        // 8d. EXTRA DRAGGABLE FLOATING CAPTURE HUB (Screen, Screenshot, Internal & External Audio)
        // Automatically hidden during Screenshots & Screen Video Recordings so it is NEVER recorded!
        // =====================================================================
        val isEditorOverlayOpen = st.settingsOpen ||
            st.playlistManagerOpen ||
            st.audioEditorOpen ||
            st.textEditorOpen ||
            isInWebOverlay ||
            kitchenStudioOpen ||
            everydayHubOpen ||
            cadStudioOpen ||
            audioToolboxOpen ||
            infinityCanvasOpen ||
            qrColorStudioOpen ||
            (st.context == HybridContext.IMAGE && st.level >= 2) ||
            (st.context == HybridContext.VIDEO && st.level >= 2)

        val isVisualScreenRecording = projectionCaptureState.isRecording &&
            projectionCaptureState.mode == com.example.media.ActiveCaptureMode.SCREEN_VIDEO
        val hideCaptureForCleanVisual = isTakingScreenshot ||
            (settings.hideCaptureButtonInRecording && (isVisualScreenRecording || isStartingScreenRecord))

        val showCaptureOverlay = !hideCaptureForCleanVisual &&
            ((settings.showCaptureFloatingButton && !isEditorOverlayOpen && allowEdgeFloatingNow) || projectionCaptureState.isRecording)

        val triggerCapturePreset: (com.example.data.CaptureButtonPreset) -> Unit = { preset ->
            when (preset.action) {
                com.example.data.CapturePresetAction.SCREEN_VIDEO -> {
                    if (projectionCaptureState.isRecording && projectionCaptureState.mode == com.example.media.ActiveCaptureMode.SCREEN_VIDEO) {
                        com.example.media.MediaCaptureHub.stopActiveCapture(context)
                    } else {
                        if (voiceMemoState.isRecording) viewModel.stopAndSaveVoiceMemo()
                        activeCapturePreset = preset
                        returnToPrevAppAfterCapture = false
                        launchMediaProjectionConsent(com.example.media.ActiveCaptureMode.SCREEN_VIDEO)
                    }
                }
                com.example.data.CapturePresetAction.SCREENSHOT -> {
                    pendingScreenshotPreset = preset
                    isTakingScreenshot = true
                }
                com.example.data.CapturePresetAction.INTERNAL_AUDIO -> {
                    if (projectionCaptureState.isRecording && projectionCaptureState.mode == com.example.media.ActiveCaptureMode.INTERNAL_AUDIO) {
                        com.example.media.MediaCaptureHub.stopActiveCapture(context)
                    } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                        viewModel.showStatus("Internes Audio benötigt mindestens Android 10")
                    } else {
                        if (voiceMemoState.isRecording) viewModel.stopAndSaveVoiceMemo()
                        activeCapturePreset = preset
                        returnToPrevAppAfterCapture = false
                        val hasAudioPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (hasAudioPerm) {
                            launchMediaProjectionConsent(com.example.media.ActiveCaptureMode.INTERNAL_AUDIO)
                        } else {
                            startInternalAudioAfterMicGrant = true
                            requestMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }
                com.example.data.CapturePresetAction.EXTERNAL_MIC -> {
                    if (voiceMemoState.isRecording) {
                        viewModel.stopAndSaveVoiceMemo()
                    } else {
                        val hasAudioPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (hasAudioPerm) {
                            viewModel.startVoiceMemoRecording(preset.folderName, preset.filePrefix)
                        } else {
                            activeCapturePreset = preset
                            startMicAfterGrant = true
                            requestMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }
                com.example.data.CapturePresetAction.CAMERA_PHOTO -> {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        launchQuickPhotoNow(preset.folderName, preset.filePrefix)
                    } else {
                        activeCapturePreset = preset
                        pendingCameraAction = "PHOTO"
                        requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
                com.example.data.CapturePresetAction.CAMERA_VIDEO -> {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        launchQuickVideoNow(preset.folderName, preset.filePrefix)
                    } else {
                        activeCapturePreset = preset
                        pendingCameraAction = "VIDEO"
                        requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
            }
        }

        if (showCaptureOverlay) {
            val mainPreset = capturePresets.firstOrNull { it.action == settings.mainCaptureButtonAction }
                ?: com.example.data.CaptureButtonPreset(
                    id = "main_quick",
                    name = settings.mainCaptureButtonAction.label,
                    action = settings.mainCaptureButtonAction
                )
            com.example.ui.components.FloatingCaptureHubOverlay(
                projectionState = projectionCaptureState,
                micState = voiceMemoState,
                mainAction = settings.mainCaptureButtonAction,
                savedOffsetX = settings.captureHubOffsetX,
                savedOffsetY = settings.captureHubOffsetY,
                buttonAlpha = settings.captureButtonAlpha,
                locked = settings.floatingButtonsLocked,
                snapToGrid = settings.floatingSnapToGrid,
                holdDurationMs = settings.holdMarkMs.toLong(),
                onInstantCaptureTap = { triggerCapturePreset(mainPreset) },
                onStopActiveCapture = {
                    if (projectionCaptureState.isRecording) {
                        com.example.media.MediaCaptureHub.stopActiveCapture(context)
                    }
                    if (voiceMemoState.isRecording) {
                        viewModel.stopAndSaveVoiceMemo()
                    }
                },
                onHoldOpenCaptureSettings = {
                    viewModel.openSettings(SettingsAnchor.CAPTURE_HUB)
                },
                onOffsetSaved = viewModel::saveCaptureHubOffset
            )
        }

        // =====================================================================
        // 8e. INDIVIDUAL CAPTURE PRESET & UNIVERSAL FLOATING BUTTONS
        // Only revealed on Side-Edge Touch (or while a capture recording is active)!
        // =====================================================================
        if (!hideCaptureForCleanVisual && !isEditorOverlayOpen && (allowEdgeFloatingNow || projectionCaptureState.isRecording || voiceMemoState.isRecording)) {
            com.example.ui.components.FloatingCapturePresetButtonsLayer(
                presets = capturePresets,
                projectionState = projectionCaptureState,
                micState = voiceMemoState,
                buttonAlpha = settings.captureButtonAlpha,
                iconSizeDp = settings.iconSizeDp,
                showLabel = settings.iconShowLabel,
                showDragNameBadge = settings.showDragNameBadge,
                locked = settings.floatingButtonsLocked,
                snapToGrid = settings.floatingSnapToGrid,
                holdDurationMs = settings.holdMarkMs.toLong(),
                onTriggerPreset = triggerCapturePreset,
                onHoldOpenCaptureSettings = {
                    bumpFloatingReveal()
                    viewModel.openSettings(SettingsAnchor.CAPTURE_HUB)
                },
                onSaveOffset = viewModel::saveCapturePresetOffset
            )

            val universalFloatingShortcuts = remember(settings.universalFloatingButtonsJson) {
                com.example.ui.components.UniversalFloatingShortcut.parseJson(settings.universalFloatingButtonsJson)
            }
            if (universalFloatingShortcuts.isNotEmpty() && allowEdgeFloatingNow) {
                com.example.ui.components.UniversalActionFloatingLayer(
                    shortcuts = universalFloatingShortcuts,
                    activeModeKey = switcherActiveKey,
                    runningTimerCount = timerAlarmState.runningTimerCount,
                    iconSizeDp = settings.iconSizeDp,
                    showLabel = settings.iconShowLabel,
                    showDragNameBadge = settings.showDragNameBadge,
                    locked = settings.floatingButtonsLocked,
                    snapToGrid = settings.floatingSnapToGrid,
                    hapticEnabled = settings.hapticFeedbackEnabled,
                    buttonAlpha = if (allowEdgeFloatingNow) 1f else switcherAlpha.coerceAtLeast(0.25f),
                    radialGroupEnabled = settings.floatingRadialGroupEnabled,
                    onTriggerRoute = { route ->
                        bumpFloatingReveal()
                        viewModel.switchToMode(route)
                    },
                    onHoldManageButtons = {
                        bumpFloatingReveal()
                        viewModel.openAppDashboard()
                    },
                    onSaveOffset = viewModel::saveUniversalFloatingOffset,
                    onUserInteraction = bumpFloatingReveal
                )
            }
        }

        // =====================================================================
        // 8f. WEB-CANVAS, OFFLINE BROWSER, KITCHEN/TIMER STUDIO & DROPDOWN
        // =====================================================================
        WebKitchenAndDropdownOverlays(
            viewModel = viewModel,
            state = state,
            hideCaptureForCleanVisual = hideCaptureForCleanVisual,
            onOpenMiniAppSwitcher = {
                viewModel.closeAppDashboard()
                miniAppSwitcherOpen = true
            },
            onOpenDropBridge = {
                viewModel.closeAppDashboard()
                dropBridgeOpen = true
            },
            onOpenCrossLinks = {
                viewModel.closeAppDashboard()
                crossLinkDialogOpen = true
            },
            onOpenResourceAndVault = {
                viewModel.closeAppDashboard()
                resourceVaultDialogOpen = true
            },
            modifier = Modifier.fillMaxSize()
        )

        // =====================================================================
        // 8g. COLLAPSIBLE MINI-APP EDGE TASKBAR (ONLY shown when Side-Edge is tapped, NEVER in Text Mode!)
        // =====================================================================
        val dropItemsCount by com.example.data.UniversalDropAndCrossLinkEngine.dropItems.collectAsStateWithLifecycle()
        val dashboardOpenForTaskbar by viewModel.appDashboardOpen.collectAsStateWithLifecycle()
        if (!hideCaptureForCleanVisual && !isEditingText && !dashboardOpenForTaskbar && allowEdgeFloatingNow) {
            com.example.ui.components.MiniAppCollapsibleTaskbar(
                dropItemCount = dropItemsCount.size,
                onSwitchToMiniApp = { app ->
                    bumpFloatingReveal()
                    viewModel.switchToMode(app.routeKey)
                },
                onOpenSwitcher = {
                    bumpFloatingReveal()
                    miniAppSwitcherOpen = true
                },
                onOpenDropBridge = {
                    bumpFloatingReveal()
                    dropBridgeOpen = true
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 8.dp, bottom = 8.dp)
            )
        }

        // =====================================================================
        // 9. VISIBLE TOAST / STATUS PILL & ANIMATED DRAG-DROP UNDO BANNER
        // =====================================================================
        val pendingUndo by viewModel.pendingDragDropUndo.collectAsStateWithLifecycle()
        LaunchedEffect(pendingUndo?.id) {
            if (pendingUndo != null) {
                kotlinx.coroutines.delay(4800L)
                viewModel.dismissDragDropUndo()
            }
        }

        AnimatedVisibility(
            visible = state.statusMessage != null && pendingUndo == null && !hideCaptureForCleanVisual,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color(0xFF0E1526).copy(alpha = 0.96f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)),
                shadowElevation = 10.dp
            ) {
                Text(
                    text = state.statusMessage.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = pendingUndo != null && !hideCaptureForCleanVisual,
            enter = fadeIn(tween(200)) + slideInVertically(tween(240)) { -it },
            exit = fadeOut(tween(170)) + slideOutVertically(tween(200)) { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val undoAction = pendingUndo
            if (undoAction != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0E1629).copy(alpha = 0.97f),
                    border = BorderStroke(1.1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.52f)),
                    shadowElevation = 14.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = undoAction.summary,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = viewModel::undoLastDragDropAction,
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Undo,
                                    contentDescription = "Rückgängig",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Rückgängig",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // =========================================================================
    // 10. DIALOGS HOST & GLOBAL COMMAND PALETTE
    // =========================================================================
    HybridStudioDialogsHost(viewModel = viewModel, state = state)

    val pipelineScope = androidx.compose.runtime.rememberCoroutineScope()
    val hostStateSnapshot by com.example.data.MiniAppHostRegistry.state.collectAsStateWithLifecycle()
    val ramTelemetryForHost by viewModel.ramTelemetry.collectAsStateWithLifecycle()

    if (miniAppSwitcherOpen) {
        com.example.ui.components.MiniAppSwitcherDialog(
            ramTelemetry = ramTelemetryForHost,
            onSwitchToMiniApp = { app -> viewModel.switchToMode(app.routeKey) },
            onCloseMiniApp = { app ->
                val fallback = com.example.data.MiniAppHostRegistry.closeMiniAppAndFreeRam(app)
                viewModel.switchToMode(fallback.routeKey)
                viewModel.showStatus("${app.shortLabel} geschlossen · RAM freigegeben")
            },
            onOptimizeRamNow = viewModel::optimizeRamNow,
            onOpenDropBridge = { dropBridgeOpen = true },
            onOpenCrossLinks = { crossLinkDialogOpen = true },
            onOpenResourceAndVault = { resourceVaultDialogOpen = true },
            onDismiss = { miniAppSwitcherOpen = false }
        )
    }

    if (dropBridgeOpen) {
        val activeCadForDrop by viewModel.activeCadProject.collectAsStateWithLifecycle()
        val activeRecForDrop by viewModel.activeRecipe.collectAsStateWithLifecycle()
        val (ctxLabel, ctxPayload, ctxKind) = when (hostStateSnapshot.activeApp) {
            com.example.data.MiniAppId.CAD -> Triple(activeCadForDrop.name, activeCadForDrop.id, com.example.data.DropItemKind.CAD_REF)
            com.example.data.MiniAppId.KITCHEN -> Triple(activeRecForDrop.title, activeRecForDrop.title, com.example.data.DropItemKind.RECIPE_REF)
            com.example.data.MiniAppId.FILES -> Triple(fmState.currentDir.name, fmState.currentDir.absolutePath, com.example.data.DropItemKind.FILE)
            else -> Triple(hostStateSnapshot.activeApp.title, hostStateSnapshot.activeApp.routeKey, com.example.data.DropItemKind.TEXT)
        }
        com.example.ui.components.UniversalDropBridgeDialog(
            activeMiniApp = hostStateSnapshot.activeApp,
            activeContextLabel = ctxLabel,
            activeContextPayload = ctxPayload,
            activeContextKind = ctxKind,
            onUseItemInTarget = { item, targetApp ->
                if (targetApp == com.example.data.MiniAppId.FILES && item.kind == com.example.data.DropItemKind.FILE) {
                    val f = java.io.File(item.payload)
                    if (f.exists()) {
                        if (f.isDirectory) viewModel.fmNavigateTo(f) else viewModel.fmOpenFile(f)
                    }
                }
                viewModel.switchToMode(targetApp.routeKey)
                viewModel.showStatus("„${item.title}“ in ${targetApp.shortLabel} geöffnet")
            },
            onApplyColorHex = { hex ->
                viewModel.applyAppAccentColor(hex)
                viewModel.showStatus("Akzentfarbe aus Drop-Ablage übernommen")
            },
            onDismiss = { dropBridgeOpen = false }
        )
    }

    if (crossLinkDialogOpen) {
        val activeCadForLink by viewModel.activeCadProject.collectAsStateWithLifecycle()
        val savedCadForLink by viewModel.savedCadProjects.collectAsStateWithLifecycle()
        val activeRecForLink by viewModel.activeRecipe.collectAsStateWithLifecycle()
        val savedRecsForLink by viewModel.savedRecipes.collectAsStateWithLifecycle()
        val activeItemTitle = when (hostStateSnapshot.activeApp) {
            com.example.data.MiniAppId.CAD -> activeCadForLink.name
            com.example.data.MiniAppId.KITCHEN -> activeRecForLink.title
            com.example.data.MiniAppId.FILES -> fmState.currentDir.name
            else -> hostStateSnapshot.activeApp.title
        }
        val availableNodes = remember(savedCadForLink, savedRecsForLink, fmState.currentDir, fmState.entries) {
            buildList {
                add(com.example.data.CrossLinkNode("CAD", activeCadForLink.id, activeCadForLink.name))
                savedCadForLink.take(4).forEach { add(com.example.data.CrossLinkNode("CAD", it.id, it.name)) }
                add(com.example.data.CrossLinkNode("KITCHEN_RECIPE", activeRecForLink.id, activeRecForLink.title))
                savedRecsForLink.take(3).forEach { add(com.example.data.CrossLinkNode("KITCHEN_RECIPE", it.id, it.title)) }
                add(com.example.data.CrossLinkNode("FILES", fmState.currentDir.absolutePath, "Ordner: ${fmState.currentDir.name}"))
                add(com.example.data.CrossLinkNode("MD", "notes", "Markdown-Notizen"))
                add(com.example.data.CrossLinkNode("STUDIO", "studio", "Multi-Track Studio"))
                add(com.example.data.CrossLinkNode("TOOLS_SHOPPING", "shopping", "Einkauf & Budget"))
                add(com.example.data.CrossLinkNode("INFINITY_CANVAS", "canvas", "Infinity Canvas"))
                fmState.entries.filter { !it.isDir }.take(4).forEach {
                    add(com.example.data.CrossLinkNode("FILES", it.file.absolutePath, it.file.name))
                }
            }.distinctBy { "${it.routeKey}:${it.title}" }
        }
        com.example.ui.components.CrossLinkGraphDialog(
            activeMiniApp = hostStateSnapshot.activeApp,
            activeItemTitle = activeItemTitle,
            availableNodes = availableNodes,
            onJumpToNode = { node ->
                if (node.routeKey == "FILES") {
                    val f = java.io.File(node.itemId)
                    if (f.exists()) {
                        if (f.isDirectory) viewModel.fmNavigateTo(f) else viewModel.fmOpenFile(f)
                    }
                }
                viewModel.switchToMode(node.routeKey)
                viewModel.showStatus("Sprung zu ${node.title}")
            },
            onDismiss = { crossLinkDialogOpen = false }
        )
    }

    if (resourceVaultDialogOpen) {
        com.example.ui.components.ResourceVaultAndBackupDialog(
            workspaceRoot = viewModel.workspaceRootDir,
            ramTelemetry = ramTelemetryForHost,
            onOptimizeRamNow = viewModel::optimizeRamNow,
            onDismiss = { resourceVaultDialogOpen = false }
        )
    }

    if (commandPaletteOpen) {
        val cmdEntries = remember(settings, fmState.entries, state.allFiles) {
            buildList {
                add(
                    com.example.ui.components.CommandPaletteEntry(
                        id = "miniapp_host_switcher",
                        title = "Mini-App Host, Fenster & Homescreen-Icons",
                        subtitle = "Apps wechseln, als eigenes Android-Fenster abdocken oder auf Homescreen pinnen",
                        category = com.example.ui.components.CommandItemCategory.ACTION,
                        keywords = "miniapp fenster multitask webapp splitscreen tab abdocken homescreen shortcut icon host ram",
                        badge = "HOST",
                        accentHex = 0xFF38BDF8L,
                        icon = Icons.Default.Collections
                    ) {
                        miniAppSwitcherOpen = true
                    }
                )
                add(
                    com.example.ui.components.CommandPaletteEntry(
                        id = "universal_drop_bridge",
                        title = "Multitool Drop-Ablage (Universal Clipboard)",
                        subtitle = "Dateien, Farben, Notizen & CAD-Teile zwischen offenen Fenstern austauschen",
                        category = com.example.ui.components.CommandItemCategory.ACTION,
                        keywords = "drop ablage clipboard zwischenablage teilen bridge fenster farbe",
                        badge = "DROP",
                        accentHex = 0xFFC084FCL,
                        icon = Icons.Default.Transform
                    ) {
                        dropBridgeOpen = true
                    }
                )
                add(
                    com.example.ui.components.CommandPaletteEntry(
                        id = "cross_link_graph",
                        title = "Projekt- & Datei-Verlinkung (Graph)",
                        subtitle = "CAD, Notizen, Rezepte, Studio & Ordner direkt miteinander verknüpfen",
                        category = com.example.ui.components.CommandItemCategory.ACTION,
                        keywords = "verlinkung link graph projekt querverweis verbinden notiz cad rezept",
                        badge = "LINK",
                        accentHex = 0xFF38BDF8L,
                        icon = Icons.Default.AutoAwesome
                    ) {
                        crossLinkDialogOpen = true
                    }
                )
                add(
                    com.example.ui.components.CommandPaletteEntry(
                        id = "resource_vault_delta",
                        title = "RAM-Profiler, Delta-Backup & Privat-Tresor",
                        subtitle = "Speicher pro Modul, Cache leeren, Turbo-Delta-ZIP & PIN-Tresor",
                        category = com.example.ui.components.CommandItemCategory.ACTION,
                        keywords = "ram speicher cache backup delta zip tresor vault pin privat sicherheit",
                        badge = "SYS",
                        accentHex = 0xFF34D399L,
                        icon = Icons.Default.Settings
                    ) {
                        resourceVaultDialogOpen = true
                    }
                )
                // Studios
                add(com.example.ui.components.CommandPaletteEntry("st_files", "Datei-Explorer", "Ordner, Duplikate, Autopilot & Batch-Tools", com.example.ui.components.CommandItemCategory.STUDIO, "explorer ordner dateien", "FILES", 0xFF38BDF8L, Icons.Default.FolderOpen) { viewModel.switchToMode("FILES") })
                add(com.example.ui.components.CommandPaletteEntry("st_cad", "3D-CAD Studio (Plasticity & 0,01mm)", "Skizzenebenen, Sweep/Cut an Kanten, Loft, Revolve, Shell & STL/STEP", com.example.ui.components.CommandItemCategory.STUDIO, "cad 3d stl step extrude plasticity skizzenebene ebene sweep cut kante loft revolve shell taper twist bend", "CAD", 0xFF2DD4BFL, Icons.Default.ViewInAr) { viewModel.openCadStudio() })
                add(com.example.ui.components.CommandPaletteEntry("st_inf", "Infinity Canvas", "Unendliche Zoom-Ebenen & 3D-CAD Extrusion", com.example.ui.components.CommandItemCategory.STUDIO, "zeichnen skizze canvas malen", "∞", 0xFFC084FCL, Icons.Default.AutoAwesome) { viewModel.openInfinityCanvas() })
                add(com.example.ui.components.CommandPaletteEntry("st_qr", "QR & Farben Studio", "QR-Code PNG, Druck-Karte & 3D-STL Relief", com.example.ui.components.CommandItemCategory.STUDIO, "qr code farbe palette 3d relief", "QR", 0xFF34D399L, Icons.Default.QrCode2) { viewModel.openQrColorStudio() })
                add(com.example.ui.components.CommandPaletteEntry("st_deck", "SwipeDeck 4× Sortierer", "Fotos, Videos, Audio & Texte schnell sortieren", com.example.ui.components.CommandItemCategory.STUDIO, "swipe deck sortieren fotos", "DECK", 0xFFEC4899L, Icons.Default.Collections) { viewModel.switchToMode("DECK") })
                add(com.example.ui.components.CommandPaletteEntry("st_video", "Multi-Spur Video-Studio", "Schnitt, Spuren, Filter & Export", com.example.ui.components.CommandItemCategory.STUDIO, "video schnitt studio timeline", "VIDEO", 0xFFF59E0BL, Icons.Default.Movie) { viewModel.switchToMode("STUDIO") })
                add(com.example.ui.components.CommandPaletteEntry("st_audio", "Audio-Toolbox & Spatial", "3D-Audio, Spektrum-Video & WAV-Tools", com.example.ui.components.CommandItemCategory.STUDIO, "audio musik wav spatial", "AUDIO", 0xFFA78BFAL, Icons.Default.GraphicEq) { viewModel.openAudioToolbox() })
                add(com.example.ui.components.CommandPaletteEntry("st_md", "Markdown & Wiki-Notizen", "Vernetzte Notizen, Tabellen & Vorschau", com.example.ui.components.CommandItemCategory.STUDIO, "markdown notizen text wiki md", "MD", 0xFF60A5FAL, Icons.Default.Description) { viewModel.openMarkdownWorkspace() })
                add(com.example.ui.components.CommandPaletteEntry("st_kitchen", "Rezepte, Nährwerte & Timer", "Wochenplan, Koch-Timer & Makros", com.example.ui.components.CommandItemCategory.STUDIO, "rezept kochen küche timer nährwerte", "KÜCHE", 0xFFFB923CL, Icons.Default.AutoAwesome) { viewModel.openKitchenStudio() })
                add(com.example.ui.components.CommandPaletteEntry("st_everyday", "Alltags-Tools & Einkaufsliste", "To-Do, Einkauf, Rechner & Helfer", com.example.ui.components.CommandItemCategory.STUDIO, "alltag todo einkauf rechner", "TOOLS", 0xFF22D3EEL, Icons.Default.Bolt) { viewModel.openEverydayHub() })
                add(com.example.ui.components.CommandPaletteEntry("st_web", "Web-Canvas & Offline-Browser", "Ordner & Playlists als interaktive Seite", com.example.ui.components.CommandItemCategory.STUDIO, "web canvas browser html offline", "WEB", 0xFF38BDF8L, Icons.Default.FolderOpen) { viewModel.openWebCanvasOrBrowserQuick() })
                add(com.example.ui.components.CommandPaletteEntry("st_dash", "App-Dashboard & Schnellstart", "Alle Studios & letzte Projekte im Überblick", com.example.ui.components.CommandItemCategory.STUDIO, "dashboard start übersicht", "HOME", 0xFF818CF8L, Icons.Default.Collections) { viewModel.openAppDashboard() })
                add(com.example.ui.components.CommandPaletteEntry("st_playlists", "Playlist- & Sammlungs-Manager", "Playlists, M3U-Export & Floating-Buttons", com.example.ui.components.CommandItemCategory.STUDIO, "playlist sammlung m3u floating", "LIST", 0xFFF472B6L, Icons.Default.Collections) { viewModel.openPlaylistManager() })
                add(com.example.ui.components.CommandPaletteEntry("st_settings", "Einstellungen & Profile", "Gesten, Pi-Menü, CAD, Konverter & Leistung", com.example.ui.components.CommandItemCategory.STUDIO, "settings optionen profil eco", "SETUP", 0xFF94A3B8L, Icons.Default.Settings) { viewModel.openSettings(SettingsAnchor.TOP) })

                // Smart Actions, Macros & Settings Deep Links
                add(com.example.ui.components.CommandPaletteEntry("act_hud", if (settings.perfShowHud) "Performance-HUD ausblenden" else "Live Performance-HUD einblenden", "Zeigt Echtzeit FPS, Frame-Time, RAM, Disk-Cache & Index", com.example.ui.components.CommandItemCategory.ACTION, "hud fps performance monitor debug", "HUD", 0xFF22D3EEL, Icons.Default.Bolt) {
                    pieMacroExecutor(com.example.ui.components.PieMenuMacro.TOGGLE_PERF_HUD)
                })
                add(com.example.ui.components.CommandPaletteEntry("act_eco", if (settings.perfEcoRenderMode) "Pro-Render-Modus aktivieren" else "Eco-Render-Modus aktivieren", "Schaltet Akku-/GPU-Optimierung & Worker-Anzahl sofort um", com.example.ui.components.CommandItemCategory.ACTION, "eco akku leistung gpu performance", if (settings.perfEcoRenderMode) "PRO" else "ECO", 0xFF34D399L, Icons.Default.Bolt) {
                    pieMacroExecutor(com.example.ui.components.PieMenuMacro.TOGGLE_ECO_MODE)
                })
                add(com.example.ui.components.CommandPaletteEntry("act_conv", "Universal-Konverter starten", "Bilder, PDFs, Videos, Audio & 3D parallel umwandeln", com.example.ui.components.CommandItemCategory.ACTION, "konverter pdf webp mp3 gif zip", "QUEUE", 0xFFF59E0BL, Icons.Default.Transform) {
                    pieMacroExecutor(com.example.ui.components.PieMenuMacro.OPEN_CONVERTER)
                })
                add(com.example.ui.components.CommandPaletteEntry("act_storage", "Speicher- & Duplikat-Analyse", "Findet große Dateien, doppelte Medien & Altlasten", com.example.ui.components.CommandItemCategory.ACTION, "speicher duplikate aufräumen platz", "CLEAN", 0xFFF97316L, Icons.Default.FolderOpen) {
                    viewModel.openStorageAndDuplicatesTool()
                })
                add(com.example.ui.components.CommandPaletteEntry("act_ram", "RAM & Thumbnail-Cache optimieren", "Gibt Speicher frei & leert Pre-Decode-Puffer", com.example.ui.components.CommandItemCategory.ACTION, "ram speicher cache leeren", "RAM", 0xFFEC4899L, Icons.Default.Bolt) {
                    pieMacroExecutor(com.example.ui.components.PieMenuMacro.RUN_RAM_OPTIMIZE)
                })
                add(com.example.ui.components.CommandPaletteEntry("act_lib3d", "3D-Modell Bibliothek", "STL, OBJ & STEP Vorschauen verwalten", com.example.ui.components.CommandItemCategory.ACTION, "3d modell bibliothek stl obj", "3D", 0xFF2DD4BFL, Icons.Default.ViewInAr) {
                    viewModel.open3DLibrary(fromCad = false)
                })
                add(com.example.ui.components.CommandPaletteEntry("set_gestures", "Einstellungen → Gesten & Pi-Menü", "Pi-Menü Favoriten, 2-Finger & 3-Finger konfigurieren", com.example.ui.components.CommandItemCategory.ACTION, "gesten pi menü favoriten makros", "SETUP", 0xFF38BDF8L, Icons.Default.Settings) {
                    viewModel.openSettings(SettingsAnchor.GESTURES)
                })
                add(com.example.ui.components.CommandPaletteEntry("set_cad", "Einstellungen → CAD & Konverter", "Winkel-Snap (45/22,5/0,5°), Raster, Material & WebP", com.example.ui.components.CommandItemCategory.ACTION, "cad snap winkel konverter qualität", "SETUP", 0xFF2DD4BFL, Icons.Default.Settings) {
                    viewModel.openSettings(SettingsAnchor.CONVERTER_CAD)
                })
                add(com.example.ui.components.CommandPaletteEntry("set_perf", "Einstellungen → Leistung & Caches", "3D-LOD, Backface-Culling, HUD & Disk-Caches", com.example.ui.components.CommandItemCategory.ACTION, "leistung performance cache lod", "SETUP", 0xFF34D399L, Icons.Default.Settings) {
                    viewModel.openSettings(SettingsAnchor.PERFORMANCE)
                })

                // 1-Tap Workspace Profiles
                com.example.data.WorkspaceSettingsPreset.entries.forEach { preset ->
                    add(
                        com.example.ui.components.CommandPaletteEntry(
                            id = "prof_${preset.id.lowercase()}",
                            title = "Profil: ${preset.label}",
                            subtitle = preset.subtitle,
                            category = com.example.ui.components.CommandItemCategory.PROFILE,
                            keywords = "profil workspace preset ${preset.label}",
                            badge = "PROFIL",
                            accentHex = preset.accentHex,
                            icon = Icons.Default.AutoAwesome
                        ) {
                            viewModel.updateSettings { preset.applyTo(it) }
                            viewModel.showStatus("Workspace-Profil „${preset.label}“ aktiviert")
                        }
                    )
                }

                // Custom User Pipelines (1-Tap Execution from 3-Finger Command Palette!)
                val customPipes = com.example.data.CustomPipelineEngine.decode(settings.customPipelinesJson)
                val savedLooks = com.example.data.ImageLookPresetEngine.decodePresets(settings.imageLookPresetsJson)
                customPipes.forEach { pipe ->
                    add(
                        com.example.ui.components.CommandPaletteEntry(
                            id = "pipe_${pipe.id}",
                            title = "Pipeline: ${pipe.name}",
                            subtitle = pipe.steps.joinToString(" → ") { it.shortBadge },
                            category = com.example.ui.components.CommandItemCategory.ACTION,
                            keywords = "pipeline makro automatik ${pipe.name}",
                            badge = "PIPE",
                            accentHex = 0xFFFBBF24L,
                            icon = Icons.Default.Bolt
                        ) {
                            pipelineScope.launch {
                                viewModel.showStatus("Starte Pipeline „${pipe.name}“…")
                                val rep = com.example.data.CustomPipelineEngine.executePipeline(
                                    context = context,
                                    pipeline = pipe,
                                    targetDir = fmState.currentDir,
                                    availableLooks = savedLooks
                                )
                                viewModel.showStatus("Pipeline „${rep.pipelineName}“ fertig (${rep.outputFiles.size} Dateien)")
                                viewModel.fmNavigateTo(fmState.currentDir)
                            }
                        }
                    )
                }

                // Direct Media Content Hits (Songs, Images, Videos, Notes — 1-Tap Jump!)
                state.audios.take(24).forEachIndexed { idx, track ->
                    add(
                        com.example.ui.components.CommandPaletteEntry(
                            id = "media_audio_${track.id}",
                            title = track.name.substringBeforeLast('.'),
                            subtitle = "Audio-Track · Direkt abspielen",
                            category = com.example.ui.components.CommandItemCategory.MEDIA,
                            keywords = "musik song audio mp3 ${track.name}",
                            badge = "AUDIO",
                            accentHex = 0xFF34D399L,
                            icon = Icons.Default.AudioFile
                        ) {
                            viewModel.playAudioTrackAt(idx)
                        }
                    )
                }
                state.images.take(20).forEachIndexed { idx, img ->
                    add(
                        com.example.ui.components.CommandPaletteEntry(
                            id = "media_img_${img.id}",
                            title = img.name.substringBeforeLast('.'),
                            subtitle = "Bild · In Vollbild öffnen",
                            category = com.example.ui.components.CommandItemCategory.MEDIA,
                            keywords = "bild foto image ${img.name}",
                            badge = "BILD",
                            accentHex = 0xFF38BDF8L,
                            icon = Icons.Default.Image
                        ) {
                            viewModel.switchToMode("IMAGE")
                            viewModel.selectImageAt(idx)
                        }
                    )
                }
                state.videos.take(16).forEachIndexed { idx, vid ->
                    add(
                        com.example.ui.components.CommandPaletteEntry(
                            id = "media_vid_${vid.id}",
                            title = vid.name.substringBeforeLast('.'),
                            subtitle = "Video · Im Video-Player öffnen",
                            category = com.example.ui.components.CommandItemCategory.MEDIA,
                            keywords = "video clip film ${vid.name}",
                            badge = "VIDEO",
                            accentHex = 0xFFA855F7L,
                            icon = Icons.Default.Videocam
                        ) {
                            viewModel.switchToMode("VIDEO")
                            viewModel.selectVideoAt(idx)
                        }
                    )
                }
                state.texts.take(16).forEachIndexed { idx, txt ->
                    add(
                        com.example.ui.components.CommandPaletteEntry(
                            id = "media_txt_${txt.id}",
                            title = txt.name.substringBeforeLast('.'),
                            subtitle = "Text / Notiz · Im Text-Modus öffnen",
                            category = com.example.ui.components.CommandItemCategory.MEDIA,
                            keywords = "text notiz markdown ${txt.name}",
                            badge = "TEXT",
                            accentHex = 0xFF60A5FAL,
                            icon = Icons.Default.Description
                        ) {
                            viewModel.switchToMode("TEXT")
                            viewModel.selectTextAt(idx)
                        }
                    )
                }

                // Direct Media Content Hits (Songs, Images, Videos, Notes — 1-Tap Jump!)
                state.audios.take(24).forEachIndexed { idx, track ->
                    add(
                        com.example.ui.components.CommandPaletteEntry(
                            id = "media_audio_${track.id}",
                            title = track.name.substringBeforeLast('.'),
                            subtitle = "Audio-Track · Direkt abspielen",
                            category = com.example.ui.components.CommandItemCategory.MEDIA,
                            keywords = "musik song audio mp3 ${track.name}",
                            badge = "AUDIO",
                            accentHex = 0xFF34D399L,
                            icon = Icons.Default.AudioFile
                        ) {
                            viewModel.playAudioTrackAt(idx)
                        }
                    )
                }
                state.images.take(20).forEachIndexed { idx, img ->
                    add(
                        com.example.ui.components.CommandPaletteEntry(
                            id = "media_img_${img.id}",
                            title = img.name.substringBeforeLast('.'),
                            subtitle = "Bild · In Vollbild öffnen",
                            category = com.example.ui.components.CommandItemCategory.MEDIA,
                            keywords = "bild foto image ${img.name}",
                            badge = "BILD",
                            accentHex = 0xFF38BDF8L,
                            icon = Icons.Default.Image
                        ) {
                            viewModel.switchToMode("IMAGE")
                            viewModel.selectImageAt(idx)
                        }
                    )
                }
                state.videos.take(16).forEachIndexed { idx, vid ->
                    add(
                        com.example.ui.components.CommandPaletteEntry(
                            id = "media_vid_${vid.id}",
                            title = vid.name.substringBeforeLast('.'),
                            subtitle = "Video · Im Video-Player öffnen",
                            category = com.example.ui.components.CommandItemCategory.MEDIA,
                            keywords = "video clip film ${vid.name}",
                            badge = "VIDEO",
                            accentHex = 0xFFA855F7L,
                            icon = Icons.Default.Videocam
                        ) {
                            viewModel.switchToMode("VIDEO")
                            viewModel.selectVideoAt(idx)
                        }
                    )
                }
                state.texts.take(16).forEachIndexed { idx, txt ->
                    add(
                        com.example.ui.components.CommandPaletteEntry(
                            id = "media_txt_${txt.id}",
                            title = txt.name.substringBeforeLast('.'),
                            subtitle = "Text / Notiz · Im Text-Modus öffnen",
                            category = com.example.ui.components.CommandItemCategory.MEDIA,
                            keywords = "text notiz markdown ${txt.name}",
                            badge = "TEXT",
                            accentHex = 0xFF60A5FAL,
                            icon = Icons.Default.Description
                        ) {
                            viewModel.switchToMode("TEXT")
                            viewModel.selectTextAt(idx)
                        }
                    )
                }

                // Instant Search Index across entire Workspace (Files, CAD, Notes, Boards, Recipes <10ms)
                val indexedRecords = com.example.media.InstantSearchIndexEngine.query("", limit = 36)
                if (indexedRecords.isNotEmpty()) {
                    indexedRecords.forEach { rec ->
                        add(
                            com.example.ui.components.CommandPaletteEntry(
                                id = rec.id,
                                title = rec.title,
                                subtitle = rec.subtitle,
                                category = com.example.ui.components.CommandItemCategory.FILE,
                                keywords = rec.searchHaystack,
                                badge = rec.kind.badge.uppercase().take(5),
                                accentHex = 0xFF38BDF8L,
                                icon = Icons.Default.FolderOpen
                            ) {
                                val f = java.io.File(rec.path)
                                if (f.exists()) viewModel.fmOpenFile(f)
                            }
                        )
                    }
                } else {
                    fmState.entries.filter { !it.isDir }.take(18).forEach { entry ->
                        add(
                            com.example.ui.components.CommandPaletteEntry(
                                id = "file_${entry.file.absolutePath.hashCode()}",
                                title = entry.file.name,
                                subtitle = entry.file.parentFile?.name ?: "Arbeitsordner",
                                category = com.example.ui.components.CommandItemCategory.FILE,
                                keywords = "${entry.file.name} ${entry.file.extension}",
                                badge = entry.file.extension.uppercase().take(4),
                                accentHex = 0xFF38BDF8L,
                                icon = Icons.Default.FolderOpen
                            ) {
                                viewModel.fmOpenFile(entry.file)
                            }
                        )
                    }
                }
            }
        }
        com.example.ui.components.GlobalCommandPaletteOverlay(
            entries = cmdEntries,
            onDismiss = { commandPaletteOpen = false }
        )
    }

    LaunchedEffect(fmState.rootDir, fmState.currentDir) {
        com.example.media.InstantSearchIndexEngine.ensureIndexed(fmState.rootDir, fmState.currentDir)
    }

    if (settings.perfShowHud) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 6.dp, end = 8.dp),
            contentAlignment = Alignment.TopEnd
        ) {
            com.example.media.PerformanceHudOverlay(
                isLodActive = settings.perfLodDuringDrag
            )
        }
    }
    }
}

@Composable
private fun WebKitchenAndDropdownOverlays(
    viewModel: SwipeDeckViewModel,
    state: com.example.viewmodel.SwipeDeckUiState,
    hideCaptureForCleanVisual: Boolean,
    onOpenMiniAppSwitcher: () -> Unit = {},
    onOpenDropBridge: () -> Unit = {},
    onOpenCrossLinks: () -> Unit = {},
    onOpenResourceAndVault: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val heldFloatingPlaylist by viewModel.heldFloatingPlaylist.collectAsStateWithLifecycle()
    val activeWebCanvas by viewModel.activeWebCanvas.collectAsStateWithLifecycle()
    val offlineBrowserFile by viewModel.offlineBrowserFile.collectAsStateWithLifecycle()
    val savedOfflineWebFiles by viewModel.savedOfflineWebFiles.collectAsStateWithLifecycle()
    val webCanvasReturnSession by viewModel.webCanvasReturnSession.collectAsStateWithLifecycle()
    val kitchenStudioOpen by viewModel.kitchenStudioOpen.collectAsStateWithLifecycle()
    val kitchenStudioInitialTab by viewModel.kitchenStudioInitialTab.collectAsStateWithLifecycle()
    val activeRecipe by viewModel.activeRecipe.collectAsStateWithLifecycle()
    val savedRecipes by viewModel.savedRecipes.collectAsStateWithLifecycle()
    val weeklyFoodPrepPlan by viewModel.weeklyFoodPrepPlan.collectAsStateWithLifecycle()
    val timerAlarmState by viewModel.timerAlarmState.collectAsStateWithLifecycle()
    val ramTelemetry by viewModel.ramTelemetry.collectAsStateWithLifecycle()
    val everydayHubOpen by viewModel.everydayHubOpen.collectAsStateWithLifecycle()
    val everydayHubInitialTab by viewModel.everydayHubInitialTab.collectAsStateWithLifecycle()
    val everydayToolsState by viewModel.everydayToolsState.collectAsStateWithLifecycle()
    val cadStudioOpen by viewModel.cadStudioOpen.collectAsStateWithLifecycle()
    val activeCadProject by viewModel.activeCadProject.collectAsStateWithLifecycle()
    val savedCadProjects by viewModel.savedCadProjects.collectAsStateWithLifecycle()
    val audioToolboxOpen by viewModel.audioToolboxOpen.collectAsStateWithLifecycle()
    val infinityCanvasOpen by viewModel.infinityCanvasOpen.collectAsStateWithLifecycle()
    val activeInfinityProject by viewModel.activeInfinityProject.collectAsStateWithLifecycle()
    val savedInfinityProjects by viewModel.savedInfinityProjects.collectAsStateWithLifecycle()
    val qrColorStudioOpen by viewModel.qrColorStudioOpen.collectAsStateWithLifecycle()
    val qrHistory by viewModel.qrHistory.collectAsStateWithLifecycle()
    val appDashboardOpen by viewModel.appDashboardOpen.collectAsStateWithLifecycle()
    val recentDashboardItems by viewModel.recentDashboardItems.collectAsStateWithLifecycle()
    val allDashboardSearchItems by viewModel.allDashboardSearchItems.collectAsStateWithLifecycle()
    val active3DViewerFile by viewModel.active3DViewerFile.collectAsStateWithLifecycle()
    val library3DOpen by viewModel.library3DOpen.collectAsStateWithLifecycle()
    val library3DLaunchedFromCad by viewModel.library3DLaunchedFromCad.collectAsStateWithLifecycle()
    val library3DItems by viewModel.library3DItems.collectAsStateWithLifecycle()
    val universalConverterSources by viewModel.universalConverterSources.collectAsStateWithLifecycle()
    val fmStateForConverter by viewModel.fmState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val pinnedDashboardRoutes = remember(settings.pinnedDashboardRoutesCsv) {
        settings.pinnedDashboardRoutesCsv
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    val dashboardActiveKey = when {
        qrColorStudioOpen -> "QR_COLOR"
        infinityCanvasOpen -> "INFINITY_CANVAS"
        audioToolboxOpen -> "AUDIO_TOOLBOX"
        cadStudioOpen -> "CAD"
        everydayHubOpen -> "TOOLS"
        kitchenStudioOpen -> "KITCHEN"
        activeWebCanvas != null -> "WEB"
        offlineBrowserFile != null -> "WEB_BROWSER"
        state.stage.settingsOpen -> "SETTINGS"
        state.stage.textEditorOpen -> "MD"
        state.stage.context == HybridContext.STUDIO -> "STUDIO"
        state.stage.context == HybridContext.AUDIO && state.stage.level == 2 -> "FILES"
        state.stage.textOverlayOpen -> "TEXT"
        state.stage.context == HybridContext.VIDEO -> "VIDEO"
        state.stage.context == HybridContext.AUDIO -> "AUDIO"
        state.stage.context == HybridContext.DECK -> "DECK"
        else -> "IMAGE"
    }

    Box(modifier = modifier) {
        if (webCanvasReturnSession != null && activeWebCanvas == null && offlineBrowserFile == null) {
            Surface(
                onClick = viewModel::returnFromStudioToWebCanvas,
                shape = RoundedCornerShape(99.dp),
                color = Color(0xFF0E1B2E).copy(alpha = 0.95f),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp)
            ) {
                Text(
                    text = "← Zurück zum Web-Canvas (Speichern/Export fügt automatisch hinzu)",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF38BDF8),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
        }

        activeWebCanvas?.let { canvasDoc ->
            WebCanvasStudioScreen(
                document = canvasDoc,
                allLibraryFiles = state.allFiles,
                onUpdateDocument = viewModel::updateActiveWebCanvas,
                onSaveHtml = viewModel::saveActiveWebCanvas,
                onPreviewInBrowser = viewModel::previewActiveWebCanvasInBrowser,
                onAddLibraryFile = viewModel::addLibraryFileToActiveWebCanvas,
                onEditBlockInAppEditor = viewModel::editWebCanvasBlockInAppEditor,
                onSendToVideoStudio = viewModel::sendWebCanvasBlocksToVideoStudio,
                onOpenRecipeCalculator = { viewModel.openKitchenStudio(KitchenStudioTab.RECIPE) },
                onOpenTimerAlarm = { viewModel.openKitchenStudio(KitchenStudioTab.TIMERS) },
                onClose = viewModel::closeWebCanvas
            )
        }

        offlineBrowserFile?.let { webFile ->
            OfflineWebBrowserScreen(
                file = webFile,
                workspaceRoot = viewModel.workspaceRootDir,
                savedWebFiles = savedOfflineWebFiles,
                onEditInWebCanvas = viewModel::editHtmlFileInWebCanvas,
                onCreateEmptyCanvas = { viewModel.openEmptyWebCanvas() },
                onOpenOtherWebFile = viewModel::openHtmlInOfflineBrowser,
                onOpenTimerAlarm = { viewModel.openKitchenStudio(KitchenStudioTab.TIMERS) },
                onClose = viewModel::closeOfflineBrowser
            )
        }

        val studioEnter = fadeIn(tween(210)) + slideInVertically(tween(230)) { it / 22 }
        val studioExit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 24 }

        AnimatedVisibility(visible = kitchenStudioOpen, enter = studioEnter, exit = studioExit) {
            KitchenRecipeAndTimerScreen(
                initialTab = kitchenStudioInitialTab,
                activeRecipe = activeRecipe,
                savedRecipes = savedRecipes,
                weeklyPlan = weeklyFoodPrepPlan,
                timerState = timerAlarmState,
                ramTelemetry = ramTelemetry,
                libraryImages = state.images,
                onUpdateRecipe = viewModel::updateActiveRecipe,
                onSelectSavedRecipe = viewModel::selectSavedRecipe,
                onCreateNewRecipe = viewModel::createNewRecipe,
                onSaveRecipeMarkdown = viewModel::saveActiveRecipeAsMarkdown,
                onSendRecipeToWebCanvas = viewModel::sendActiveRecipeToWebCanvas,
                onUpdateWeeklyPlan = viewModel::updateWeeklyFoodPrepPlan,
                onExportWeeklyShoppingMarkdown = viewModel::exportWeeklyShoppingMarkdown,
                onAddTimer = viewModel::addParallelTimer,
                onToggleTimer = viewModel::toggleParallelTimer,
                onExtendTimer = viewModel::extendParallelTimer,
                onResetTimer = viewModel::resetParallelTimer,
                onRemoveTimer = viewModel::removeParallelTimer,
                onAddAlarm = viewModel::addKitchenAlarm,
                onToggleAlarm = viewModel::toggleKitchenAlarm,
                onRemoveAlarm = viewModel::removeKitchenAlarm,
                onStopAlert = viewModel::stopActiveTimerOrAlarm,
                onSnoozeAlert = viewModel::snoozeActiveTimerOrAlarm,
                onOptimizeRamNow = viewModel::optimizeRamNow,
                onClose = viewModel::closeKitchenStudio
            )
        }

        AnimatedVisibility(visible = everydayHubOpen, enter = studioEnter, exit = studioExit) {
            EverydayToolsScreen(
                initialTab = everydayHubInitialTab,
                state = everydayToolsState,
                workspaceRoot = viewModel.workspaceRootDir,
                ramTelemetry = ramTelemetry,
                onUpdateState = viewModel::updateEverydayToolsState,
                onImportActiveRecipeToShopping = viewModel::importActiveRecipeToShoppingList,
                onExportBudgetMarkdown = viewModel::exportEverydayBudgetMarkdown,
                onOptimizeRamNow = viewModel::optimizeRamNow,
                onClose = viewModel::closeEverydayHub
            )
        }

        AnimatedVisibility(visible = cadStudioOpen, enter = studioEnter, exit = studioExit) {
            BasicCadStudioScreen(
                project = activeCadProject,
                savedProjects = savedCadProjects,
                ramTelemetry = ramTelemetry,
                onUpdateProject = viewModel::updateCadProject,
                onSelectSavedProject = viewModel::selectSavedCadProject,
                onSaveProject = viewModel::saveActiveCadProject,
                onExportSvg = viewModel::exportActiveCadToSvg,
                onExportStl = viewModel::exportActiveCadToStl,
                onExportStep = viewModel::exportActiveCadToStep,
                onExportObj = viewModel::exportActiveCadToObj,
                onOpen3DLibrary = { viewModel.open3DLibrary(fromCad = true) },
                onExportBackToLibraryWithGif = viewModel::exportActiveCadBackToLibrary,
                onExport360Mp4 = viewModel::exportActiveCad360Mp4,
                onShareActiveCadStl = viewModel::shareActiveCadStl,
                onExportBom = viewModel::exportActiveCadBom,
                onSendToWebCanvas = viewModel::sendActiveCadToWebCanvas,
                onClose = viewModel::closeCadStudio
            )
        }

        AnimatedVisibility(visible = audioToolboxOpen, enter = studioEnter, exit = studioExit) {
            AudioToolboxScreen(
                audioTracks = state.audios,
                ramTelemetry = ramTelemetry,
                onExportSpatialWav = viewModel::exportSpatialAudioWav,
                onSendSpatialToVideoStudio = viewModel::sendSpatialWavToVideoStudio,
                onExportSpectrumMp4 = viewModel::exportAudioSpectrumMp4,
                onClose = viewModel::closeAudioToolbox
            )
        }

        AnimatedVisibility(visible = infinityCanvasOpen, enter = studioEnter, exit = studioExit) {
            InfinityCanvasScreen(
                project = activeInfinityProject,
                savedProjects = savedInfinityProjects,
                ramTelemetry = ramTelemetry,
                onUpdateProject = viewModel::updateInfinityProject,
                onSelectSavedProject = viewModel::selectSavedInfinityProject,
                onCreateNewProject = viewModel::createNewInfinityProject,
                onSaveProject = viewModel::saveActiveInfinityProject,
                onExportPng = viewModel::exportActiveInfinityPng,
                onExportVideoMp4 = viewModel::exportInfinityAutoDiveVideo,
                onExportTimelapseMp4 = viewModel::exportInfinityTimelapseVideo,
                onSendToWebCanvas = viewModel::sendActiveInfinityToWebCanvas,
                onSendToCad3D = viewModel::sendInfinityNodeToCad3D,
                onClose = viewModel::closeInfinityCanvas
            )
        }

        AnimatedVisibility(visible = qrColorStudioOpen, enter = studioEnter, exit = studioExit) {
            QrColorStudioScreen(
                ramTelemetry = ramTelemetry,
                qrHistory = qrHistory,
                onExportQrPng = viewModel::exportQrPng,
                onExportQrCardPng = viewModel::exportQrCardPng,
                onExportQr3DReliefStl = viewModel::exportQr3DReliefStl,
                onSendQrToWebCanvas = viewModel::sendQrToWebCanvas,
                onApplyAppAccentColor = viewModel::applyAppAccentColor,
                onShowMessage = viewModel::showStatus,
                onClose = viewModel::closeQrColorStudio
            )
        }

        AnimatedVisibility(
            visible = appDashboardOpen,
            enter = fadeIn(tween(200)) + slideInVertically(tween(230)) { it / 18 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 20 }
        ) {
            val floatingRouteKeys = remember(settings.universalFloatingButtonsJson) {
                com.example.ui.components.UniversalFloatingShortcut
                    .parseJson(settings.universalFloatingButtonsJson)
                    .map { it.routeKey }
                    .toSet()
            }
            AppFunctionsDashboardOverlay(
                activeMode = dashboardActiveKey,
                runningTimerCount = timerAlarmState.runningTimerCount,
                ramTelemetry = ramTelemetry,
                pinnedRoutes = pinnedDashboardRoutes,
                floatingRoutes = floatingRouteKeys,
                radialGroupEnabled = settings.floatingRadialGroupEnabled,
                recentItems = recentDashboardItems,
                allSearchableItems = allDashboardSearchItems,
                onTogglePinRoute = viewModel::toggleDashboardPinnedRoute,
                onToggleFloatingRoute = viewModel::toggleUniversalFloatingRoute,
                onToggleRadialGroup = viewModel::toggleFloatingRadialGroup,
                onApplyFloatingProfile = viewModel::applyFloatingProfilePreset,
                onSelectRecentItem = viewModel::openRecentDashboardItem,
                onExportWorkspaceZip = viewModel::exportWorkspaceBackupZip,
                onRestoreWorkspaceZip = viewModel::restoreWorkspaceBackupZip,
                onSelectRoute = viewModel::switchToMode,
                onOptimizeRamNow = viewModel::optimizeRamNow,
                onOpenMiniAppSwitcher = onOpenMiniAppSwitcher,
                onOpenDropBridge = onOpenDropBridge,
                onOpenCrossLinks = onOpenCrossLinks,
                onOpenResourceAndVault = onOpenResourceAndVault,
                onDismiss = viewModel::closeAppDashboard
            )
        }

        if (library3DOpen) {
            com.example.ui.components.Model3DLibraryOverlay(
                items = library3DItems,
                launchedFromCad = library3DLaunchedFromCad,
                onRefresh = viewModel::refresh3DLibrary,
                onInspect3DFile = viewModel::open3DModelViewer,
                onInsertIntoCad = viewModel::insert3DFileIntoCad,
                onGeneratePreviewGif = viewModel::export3DFilePreviewGif,
                onExportActiveCadBackToLibrary = {
                    viewModel.exportActiveCadBackToLibrary(activeCadProject.shapes, "")
                },
                onDismiss = viewModel::close3DLibrary
            )
        }

        active3DViewerFile?.let { modelFile ->
            com.example.ui.components.Model3DViewerDialog(
                file = modelFile,
                onInsertIntoCad = viewModel::insert3DFileIntoCad,
                onExportPreviewGif = viewModel::export3DFilePreviewGif,
                onExportTurntableMp4 = viewModel::export3DFileTurntableMp4,
                onShareFile = viewModel::shareWorkspaceFile,
                onDismiss = viewModel::close3DModelViewer
            )
        }

        universalConverterSources?.let { initialConvSources ->
            val candidates = remember(fmStateForConverter.entries, state.allFiles) {
                val localItems = fmStateForConverter.entries
                    .filter { !it.isDir && it.file.isFile }
                    .take(20)
                    .map { com.example.data.MediaCompressionAndPdfEngine.fromLocalFile(it.file) }
                val libItems = state.allFiles
                    .take(25)
                    .map { com.example.data.MediaCompressionAndPdfEngine.fromMediaEntity(it) }
                (localItems + libItems).distinctBy { it.localFile?.absolutePath ?: it.uriString }
            }
            val converterConfig = remember(
                settings.converterImageQuality,
                settings.converterMaxEdgePx,
                settings.converterAutoStripExif,
                settings.converterGifFrames,
                settings.converterGifSizePx,
                settings.converterUseExportsSubfolder,
                settings.perfEcoRenderMode,
                settings.perfSmartImageCacheMb
            ) {
                com.example.data.ConverterRunConfig(
                    imageQuality = settings.converterImageQuality,
                    maxEdgePx = settings.converterMaxEdgePx,
                    autoStripExif = settings.converterAutoStripExif,
                    gifFrames = settings.converterGifFrames,
                    gifSizePx = settings.converterGifSizePx,
                    useExportsSubfolder = settings.converterUseExportsSubfolder,
                    maxParallelWorkers = if (settings.perfEcoRenderMode || settings.perfSmartImageCacheMb <= 64) 2 else 3
                )
            }
            com.example.ui.components.UniversalFileConverterDialog(
                initialSources = initialConvSources,
                availableCandidates = candidates,
                destDir = fmStateForConverter.currentDir,
                config = converterConfig,
                onCompleted = viewModel::onUniversalConversionCompleted,
                onDismiss = viewModel::closeUniversalConverter
            )
        }

        if (!hideCaptureForCleanVisual && (!kitchenStudioOpen || timerAlarmState.activeAlert != null)) {
            GlobalTimerAndAlertOverlay(
                timerState = timerAlarmState,
                onStopAlert = viewModel::stopActiveTimerOrAlarm,
                onSnoozeAlert = viewModel::snoozeActiveTimerOrAlarm,
                onOpenTimerStudio = { viewModel.openKitchenStudio(KitchenStudioTab.TIMERS) },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        heldFloatingPlaylist?.let { heldCol ->
            val heldFiles = state.filesByCollectionId[heldCol.id].orEmpty()
            val hasSaved = remember(heldCol.id, savedOfflineWebFiles.size) {
                viewModel.hasSavedCanvasForPlaylist(heldCol)
            }
            FloatingPlaylistDropdownOverlay(
                collection = heldCol,
                files = heldFiles,
                hasSavedCanvas = hasSaved,
                onOpenInWebCanvas = { viewModel.openPlaylistInWebCanvas(heldCol) },
                onOpenInOfflineBrowser = { viewModel.openPlaylistInOfflineBrowser(heldCol) },
                onOpenInVideoStudio = { viewModel.openPlaylistInVideoStudio(heldCol) },
                onOpenPlaylistSettings = {
                    viewModel.dismissFloatingPlaylistDropdown()
                    viewModel.openSettings(SettingsAnchor.PLAYLISTS)
                },
                onDismiss = viewModel::dismissFloatingPlaylistDropdown
            )
        }
    }
}

@Composable
private fun HybridStudioDialogsHost(
    viewModel: SwipeDeckViewModel,
    state: com.example.viewmodel.SwipeDeckUiState
) {
    val st = state.stage
    val recoveryReport by viewModel.recoveryReport.collectAsStateWithLifecycle()
    val toolsDialogOpen by viewModel.toolsDialogOpen.collectAsStateWithLifecycle()
    val toolsLoading by viewModel.toolsLoading.collectAsStateWithLifecycle()
    val storageBreakdown by viewModel.storageBreakdown.collectAsStateWithLifecycle()
    val duplicateGroups by viewModel.duplicateGroups.collectAsStateWithLifecycle()
    val quickRenameTarget by viewModel.quickRenameTarget.collectAsStateWithLifecycle()
    val batchRenameTargets by viewModel.batchRenameTargets.collectAsStateWithLifecycle()
    val metadataDialogTargets by viewModel.metadataDialogTargets.collectAsStateWithLifecycle()
    val allLibraryHashtags by viewModel.allLibraryHashtags.collectAsStateWithLifecycle()
    val recentRenamePrefixes by viewModel.recentRenamePrefixes.collectAsStateWithLifecycle()

    st.pendingFirstAssign?.let { pending ->
        FirstAssignActionDialog(
            playlist = pending.playlist,
            itemCount = pending.fileIds.size,
            onSelectAction = viewModel::confirmFirstAssignAction,
            onDismiss = viewModel::dismissFirstAssignDialog
        )
    }

    st.pendingDeleteCopy?.let { pending ->
        ConfirmDeleteCopyDialog(
            fileName = pending.file.name,
            playlistName = pending.playlist.name,
            onKeepCopy = { viewModel.confirmUnassignDeleteCopy(deleteCopy = false) },
            onDeleteCopy = { viewModel.confirmUnassignDeleteCopy(deleteCopy = true) },
            onDismiss = viewModel::dismissDeleteCopyDialog
        )
    }

    if (state.showCreateCollectionDialog) {
        FloatingButtonDesignerDialog(
            initialCollection = null,
            mediaThumbnails = state.images + state.videos,
            onDismiss = { viewModel.setCreateCollectionDialogVisible(false) },
            onConfirm = { draft ->
                viewModel.saveFloatingButtonDraft(draft)
                viewModel.setCreateCollectionDialogVisible(false)
            }
        )
    }

    if (state.showSwipeBindingDialog) {
        SwipeBindingConfigDialog(
            bindings = state.swipeBindings,
            collections = state.collections,
            onUpdateBinding = viewModel::updateSwipeBinding,
            onDismiss = { viewModel.setSwipeBindingDialogVisible(false) }
        )
    }

    if (state.showCreateTextDialog) {
        CreateTextFileDialog(
            onDismiss = { viewModel.setCreateTextDialogVisible(false) },
            onCreate = viewModel::createTextNote
        )
    }

    state.previewFile?.let { file ->
        FilePreviewDialog(
            file = file,
            allCollections = state.collections,
            assignedCollections = state.membershipsByFileId[file.id].orEmpty(),
            audioState = state.audioState,
            onDismiss = { viewModel.openPreview(null) },
            onToggleAudio = { viewModel.toggleAudioPlayback(file) },
            onSeekAudio = { pos -> viewModel.seekAudio(file.id, pos) },
            onAssignToCollection = { col -> viewModel.assignFilesToFloatingCollection(listOf(file.id), col) },
            onRemoveFromCollection = { colId -> viewModel.removeFileFromCollection(colId, file.id) },
            onToggleStar = { viewModel.toggleStar(file) },
            onSaveText = { updated -> viewModel.saveTextDocument(file, updated) },
            onRenameFile = { newName -> viewModel.renameFile(file, newName) },
            onDeleteFile = { viewModel.deleteFile(file) }
        )
    }

    recoveryReport?.let { report ->
        SourceRecoveryReportDialog(
            report = report,
            onOpenOutputFolder = { dir -> viewModel.openFolderInExplorer(dir) },
            onDismiss = viewModel::dismissRecoveryReport
        )
    }

    if (toolsDialogOpen) {
        StorageAndDuplicatesDialog(
            breakdown = storageBreakdown,
            duplicates = duplicateGroups,
            isLoading = toolsLoading,
            onRefresh = viewModel::refreshStorageAndDuplicatesTool,
            onMoveDuplicatesToTrash = viewModel::fmMoveDuplicatesToTrash,
            onOpenFile = { file -> viewModel.fmOpenFile(file) },
            onDismiss = viewModel::closeStorageAndDuplicatesTool
        )
    }

    quickRenameTarget?.let { targetFile ->
        QuickRenameAndAssignDialog(
            file = targetFile,
            collections = state.collections,
            recentPrefixes = recentRenamePrefixes,
            onConfirmRenameOnly = { newName ->
                viewModel.confirmQuickRename(targetFile, newName, assignTarget = null)
            },
            onConfirmRenameAndAssign = { newName, collection ->
                viewModel.confirmQuickRename(targetFile, newName, assignTarget = collection)
            },
            onDismiss = viewModel::dismissQuickRename
        )
    }

    if (batchRenameTargets.isNotEmpty()) {
        BatchRenameFilesDialog(
            files = batchRenameTargets,
            onConfirm = { prefix, suffix, findText, replaceText, addCounter ->
                viewModel.confirmBatchRename(
                    files = batchRenameTargets,
                    prefix = prefix,
                    suffix = suffix,
                    findText = findText,
                    replaceText = replaceText,
                    addCounter = addCounter
                )
            },
            onDismiss = viewModel::dismissBatchRename
        )
    }

    if (metadataDialogTargets.isNotEmpty()) {
        FileMetadataTagsDialog(
            files = metadataDialogTargets,
            librarySuggestions = allLibraryHashtags,
            onConfirm = { tags, tagMode, noteText, noteMode, ratingOverride, writeIntoDiskFiles ->
                viewModel.applyMetadataToFiles(
                    files = metadataDialogTargets,
                    tags = tags,
                    tagMode = tagMode,
                    noteText = noteText,
                    noteMode = noteMode,
                    ratingOverride = ratingOverride,
                    writeIntoDiskFiles = writeIntoDiskFiles
                )
            },
            onDismiss = viewModel::dismissMetadataDialog
        )
    }
}

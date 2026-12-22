package com.thewayyer.moreframex.ui

import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thewayyer.moreframex.R
import com.thewayyer.moreframex.data.storage.MoreFrameXStorage
import com.thewayyer.moreframex.domain.FilterParams
import com.thewayyer.moreframex.domain.VideoMetadata
import com.thewayyer.moreframex.domain.XEngineStatus
import com.thewayyer.moreframex.engine.video.VideoMetadataReader
import com.thewayyer.moreframex.engine.xengine.XCore
import com.thewayyer.moreframex.engine.xengine.XLive
import com.thewayyer.moreframex.ui.components.ChipButton
import com.thewayyer.moreframex.ui.components.NavVectorIcon
import com.thewayyer.moreframex.ui.screens.AdvancedEnhancementStudioScreen
import com.thewayyer.moreframex.ui.screens.ApplicationDiagnosticsScreen
import com.thewayyer.moreframex.ui.screens.BenchmarkScreen
import com.thewayyer.moreframex.ui.screens.ColorGradingStudioScreen
import com.thewayyer.moreframex.ui.screens.DashboardScreen
import com.thewayyer.moreframex.ui.screens.DetailedPerformanceMonitorScreen
import com.thewayyer.moreframex.ui.screens.ExportConfigurationScreen
import com.thewayyer.moreframex.ui.screens.FrameInterpolationLabScreen
import com.thewayyer.moreframex.ui.screens.FrameInterpolationScreen
import com.thewayyer.moreframex.ui.screens.HardwareMonitorScreen
import com.thewayyer.moreframex.ui.screens.LiveProcessingScreen
import com.thewayyer.moreframex.ui.screens.NoiseReductionStudioScreen
import com.thewayyer.moreframex.ui.screens.OnboardingScreen
import com.thewayyer.moreframex.ui.screens.PresetManagerScreen
import com.thewayyer.moreframex.ui.screens.ProcessingErrorViewerScreen
import com.thewayyer.moreframex.ui.screens.ProcessingHistoryScreen
import com.thewayyer.moreframex.ui.screens.ProcessingQueueScreen
import com.thewayyer.moreframex.ui.screens.SettingsScreen
import com.thewayyer.moreframex.ui.screens.SplashScreen
import com.thewayyer.moreframex.ui.screens.VideoEnhancementScreen
import com.thewayyer.moreframex.ui.screens.VideoProcessingScreen
import com.thewayyer.moreframex.ui.screens.XEngineControlCenterScreen
import com.thewayyer.moreframex.ui.screens.openProcessedOutput
import com.thewayyer.moreframex.ui.theme.StatusBadge
import com.thewayyer.moreframex.ui.theme.XColors
import com.thewayyer.moreframex.ui.theme.XEngineTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class AppTab(val label: String, val iconRes: Int) {
    HOME("Home", R.drawable.ic_nav_home),
    PROCESS("Process", R.drawable.ic_nav_process),
    LIVE("Live", R.drawable.ic_nav_live),
    ENGINE("Engine", R.drawable.ic_nav_engine),
    SETTINGS("Settings", R.drawable.ic_nav_settings)
}

/**
 * Root Compose shell with hardened navigation:
 * - rememberSaveable preserves current tab, sub-tab, splash state, and route history across
 *   Activity recreation, orientation changes, and background->foreground transitions.
 * - Proper BackHandler pops one entry at a time with 280ms debounce to prevent double-back triggers.
 * - Confirmation dialog guards active processing without disabling Android's normal back button.
 */
@Composable
fun MoreFrameXApp(
    storage: MoreFrameXStorage,
    xCore: XCore,
    selectedVideoUri: Uri?,
    batchPickedUris: List<Uri> = emptyList(),
    onConsumeBatchUris: () -> Unit = {},
    captureStatusMessage: String?,
    onPickVideo: () -> Unit,
    onPickBatchVideos: () -> Unit = onPickVideo,
    onStartCapture: (width: Int, height: Int) -> Unit,
    onPauseCapture: () -> Unit,
    onResumeCapture: () -> Unit,
    onStopCapture: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Saved across background/foreground transitions & configuration changes (fixes splash/home reset!)
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var onboardingDone by rememberSaveable { mutableStateOf(storage.onboardingComplete) }
    var reducedAnimations by rememberSaveable { mutableStateOf(storage.reducedAnimations) }
    var tabIndex by rememberSaveable { mutableIntStateOf(AppTab.HOME.ordinal) }
    var processSubTab by rememberSaveable { mutableIntStateOf(0) } // 0=Video,1=Interp,2=Enhance,3=AdvEnh,4=Color,5=NR,6=Lab,7=Queue,8=Export,9=Presets,10=History
    var engineSubTab by rememberSaveable { mutableIntStateOf(0) }  // 0=Modules,1=Hardware,2=Perf,3=Benchmark,4=Errors,5=Diag

    // Explicit serialized back stack ("tab:subTab" strings) for rememberSaveable safety
    var backStackCsv by rememberSaveable { mutableStateOf("") }
    var showLeaveProcessingDialog by rememberSaveable { mutableStateOf(false) }
    var lastBackMs by remember { mutableLongStateOf(0L) }

    val tab = AppTab.entries.getOrElse(tabIndex) { AppTab.HOME }

    fun navigateTo(nextTab: AppTab, nextSub: Int = 0) {
        val currentSub = when (tab) {
            AppTab.PROCESS -> processSubTab
            AppTab.ENGINE -> engineSubTab
            else -> 0
        }
        val currentKey = "${tab.ordinal}:$currentSub"
        val nextKey = "${nextTab.ordinal}:$nextSub"
        if (currentKey == nextKey) return
        val stack = if (backStackCsv.isBlank()) mutableListOf() else backStackCsv.split(",").toMutableList()
        stack.add(currentKey)
        backStackCsv = stack.takeLast(16).joinToString(",")
        tabIndex = nextTab.ordinal
        if (nextTab == AppTab.PROCESS) processSubTab = nextSub
        if (nextTab == AppTab.ENGINE) engineSubTab = nextSub
    }

    fun popBack(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBackMs < 280L) return true // Debounce duplicate gesture/key back events
        lastBackMs = now

        val stack = if (backStackCsv.isBlank()) mutableListOf() else backStackCsv.split(",").toMutableList()
        if (stack.isNotEmpty()) {
            val prev = stack.removeAt(stack.lastIndex)
            backStackCsv = stack.joinToString(",")
            val parts = prev.split(":")
            val pTab = parts.getOrNull(0)?.toIntOrNull() ?: AppTab.HOME.ordinal
            val pSub = parts.getOrNull(1)?.toIntOrNull() ?: 0
            tabIndex = pTab.coerceIn(0, AppTab.entries.lastIndex)
            if (tabIndex == AppTab.PROCESS.ordinal) processSubTab = pSub
            if (tabIndex == AppTab.ENGINE.ordinal) engineSubTab = pSub
            return true
        }
        if (tab != AppTab.HOME) {
            tabIndex = AppTab.HOME.ordinal
            return true
        }
        return false // Let Android handle normal exit when on root Home screen
    }

    var preferredBackend by remember { mutableStateOf(storage.preferredBackend) }
    val profiles = remember { storage.loadProfiles() }
    var activeProfileId by rememberSaveable { mutableStateOf(storage.activeProfileId) }
    var activeConfig by remember {
        val base = profiles.firstOrNull { it.id == storage.activeProfileId }?.config
            ?: profiles.first().config
        mutableStateOf(
            base.copy(
                resolutionCap = storage.defaultResolutionCap,
                fpsMultiplier = storage.defaultMultiplier,
                codec = storage.defaultCodec,
                preferredBackend = storage.preferredBackend
            )
        )
    }

    var videoMeta by remember { mutableStateOf<VideoMetadata?>(null) }
    var videoError by remember { mutableStateOf<String?>(null) }

    val coreState by xCore.state.collectAsState()
    val liveTelemetry by XLive.telemetry.collectAsState()
    val isProcessingActive = coreState.status == XEngineStatus.PROCESSING ||
        coreState.status == XEngineStatus.THROTTLED ||
        coreState.status == XEngineStatus.PAUSED

    // Handle Android system Back button & gesture safely — NEVER disables exit at root Home
    BackHandler(
        enabled = showLeaveProcessingDialog || showSplash || !onboardingDone || tab != AppTab.HOME || backStackCsv.isNotBlank() || isProcessingActive
    ) {
        when {
            showLeaveProcessingDialog -> {
                // Dialog dismissal MUST ONLY close dialog, never pop navigation stack
                showLeaveProcessingDialog = false
            }
            isProcessingActive && tab == AppTab.PROCESS && processSubTab == 0 -> {
                showLeaveProcessingDialog = true
            }
            showSplash -> {
                showSplash = false
            }
            else -> {
                popBack()
            }
        }
    }

    LaunchedEffect(Unit) {
        xCore.refreshHardware(context, scope, preferredBackend)
        if (showSplash) {
            delay(if (reducedAnimations) 500L else 1250L)
            showSplash = false
        }
    }

    LaunchedEffect(batchPickedUris) {
        if (batchPickedUris.isNotEmpty()) {
            val activeName = profiles.firstOrNull { it.id == activeProfileId }?.name ?: "Custom"
            val names = batchPickedUris.map { uri -> uri.lastPathSegment ?: "video.mp4" }
            xCore.enqueueBatch(batchPickedUris, names, activeName, activeConfig)
            onConsumeBatchUris()
            navigateTo(AppTab.PROCESS, 7) // Jump to Queue
        }
    }

    LaunchedEffect(selectedVideoUri) {
        if (selectedVideoUri == null) {
            videoMeta = null
            videoError = null
        } else {
            VideoMetadataReader.read(context, selectedVideoUri)
                .onSuccess { meta ->
                    videoMeta = meta
                    videoError = null
                }.onFailure { err ->
                    videoMeta = null
                    videoError = err.message ?: "Unable to read video metadata."
                }
        }
    }

    fun showNotice(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun launchExport() {
        val uri = selectedVideoUri
        if (uri == null) {
            showNotice("Select a local video first.")
            navigateTo(AppTab.PROCESS, 0)
            return
        }
        val name = videoMeta?.displayName ?: uri.lastPathSegment ?: "video.mp4"
        xCore.startExport(context, scope, uri, name, activeConfig.copy(preferredBackend = preferredBackend))
        navigateTo(AppTab.PROCESS, 0)
    }

    XEngineTheme(reducedAnimations = reducedAnimations) {
        if (showLeaveProcessingDialog) {
            AlertDialog(
                onDismissRequest = { showLeaveProcessingDialog = false },
                containerColor = XColors.SurfaceElevated,
                title = { Text("Active Processing Running", color = XColors.TextPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "X-Engine is currently processing a video. Keep running in the background or cancel and release buffers?",
                        color = XColors.TextSecondary,
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showLeaveProcessingDialog = false
                        popBack()
                    }) {
                        Text("Keep Running", color = XColors.AccentCyan, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        xCore.cancelExport()
                        showLeaveProcessingDialog = false
                    }) {
                        Text("Cancel Export", color = XColors.StatusRed, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        when {
            showSplash -> SplashScreen()
            !onboardingDone -> OnboardingScreen(
                onComplete = {
                    storage.onboardingComplete = true
                    onboardingDone = true
                }
            )
            else -> {
                val activeProfileName = profiles.firstOrNull { it.id == activeProfileId }?.name ?: "Custom"
                val modules = xCore.moduleRoster(liveTelemetry.running)

                Scaffold(
                    containerColor = XColors.GraphiteBg,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(XColors.NavBarBg)
                                .border(0.5.dp, XColors.BorderGlass.copy(alpha = 0.5f))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.xengine_logo_3d),
                                    contentDescription = "More FrameX",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Column {
                                    Text("MORE FRAMEX", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                                    Text("by Thewayyer", color = XColors.TextMuted, fontSize = 9.sp)
                                }
                            }
                            StatusBadge(
                                text = when {
                                    liveTelemetry.running -> "LIVE ${XLive.liveMultiplier}×"
                                    isProcessingActive -> "${coreState.exportProgress?.percent ?: 0}%"
                                    else -> "SUKHMAN"
                                },
                                accent = when {
                                    liveTelemetry.running -> XColors.StatusGreen
                                    isProcessingActive -> XColors.AccentCyan
                                    else -> XColors.ElectricBlue
                                }
                            )
                        }
                    },
                    bottomBar = {
                        NavigationBar(
                            containerColor = XColors.NavBarBg,
                            tonalElevation = 0.dp,
                            modifier = Modifier.border(0.5.dp, XColors.BorderGlass.copy(alpha = 0.6f))
                        ) {
                            AppTab.entries.forEach { item ->
                                val selected = tab == item
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(item, if (item == AppTab.PROCESS) processSubTab else if (item == AppTab.ENGINE) engineSubTab else 0) },
                                    icon = { NavVectorIcon(item.iconRes, item.label, selected) },
                                    label = { Text(item.label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedTextColor = XColors.AccentCyan,
                                        unselectedTextColor = XColors.TextMuted,
                                        indicatorColor = Color.Transparent
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .background(XColors.GraphiteBg)
                    ) {
                        Crossfade(
                            targetState = tab,
                            animationSpec = tween(durationMillis = if (reducedAnimations) 0 else 180),
                            label = "main_tab_transition"
                        ) { currentTab ->
                            when (currentTab) {
                                AppTab.HOME -> DashboardScreen(
                                    state = coreState,
                                    liveRunning = liveTelemetry.running,
                                    activeProfileName = activeProfileName,
                                    onOpenProcess = { navigateTo(AppTab.PROCESS, 0) },
                                    onOpenInterpolation = { navigateTo(AppTab.PROCESS, 1) },
                                    onOpenEnhancement = { navigateTo(AppTab.PROCESS, 2) },
                                    onOpenLive = { navigateTo(AppTab.LIVE, 0) },
                                    onOpenEngine = { navigateTo(AppTab.ENGINE, 0) },
                                    onOpenMonitor = { navigateTo(AppTab.ENGINE, 1) },
                                    onOpenHistory = { navigateTo(AppTab.PROCESS, 10) },
                                    onOpenBenchmark = { navigateTo(AppTab.ENGINE, 3) },
                                    onOpenOutput = { entry -> openProcessedOutput(context, entry)?.let { showNotice(it) } }
                                )

                                AppTab.PROCESS -> Column(modifier = Modifier.fillMaxSize()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(
                                            0 to "Studio",
                                            1 to "Interpolation",
                                            2 to "Enhance",
                                            3 to "Adv Quality",
                                            4 to "Color Grade",
                                            5 to "Noise NR",
                                            6 to "Interp Lab",
                                            7 to "Queue",
                                            8 to "Export Cfg",
                                            9 to "Presets",
                                            10 to "History"
                                        ).forEach { (idx, label) ->
                                            ChipButton(label, processSubTab == idx, { navigateTo(AppTab.PROCESS, idx) }, XColors.AccentCyan)
                                        }
                                    }
                                    when (processSubTab) {
                                        0 -> VideoProcessingScreen(
                                            state = coreState,
                                            selectedUri = selectedVideoUri,
                                            videoMeta = videoMeta,
                                            videoError = videoError,
                                            profiles = profiles,
                                            activeProfileId = activeProfileId,
                                            config = activeConfig,
                                            onSelectProfile = { p ->
                                                activeProfileId = p.id
                                                storage.activeProfileId = p.id
                                                activeConfig = p.config.copy(preferredBackend = preferredBackend)
                                            },
                                            onUpdateConfig = { activeConfig = it },
                                            onPickVideo = onPickVideo,
                                            onStartExport = { launchExport() },
                                            onCancelExport = { xCore.cancelExport() },
                                            onOpenEnhancement = { navigateTo(AppTab.PROCESS, 3) }
                                        )
                                        1 -> FrameInterpolationScreen(coreState, videoMeta, activeConfig, { activeConfig = it }, { launchExport() }, selectedVideoUri != null)
                                        2 -> VideoEnhancementScreen(
                                            state = coreState,
                                            filters = activeConfig.filters,
                                            onUpdateFilters = { activeConfig = activeConfig.copy(filters = it) },
                                            onReset = { activeConfig = activeConfig.copy(filters = FilterParams()); showNotice("Filters reset.") },
                                            onApplyToExport = { navigateTo(AppTab.PROCESS, 0) }
                                        )
                                        3 -> AdvancedEnhancementStudioScreen(
                                            filters = activeConfig.filters,
                                            onUpdateFilters = { activeConfig = activeConfig.copy(filters = it) },
                                            onResetAll = { activeConfig = activeConfig.copy(filters = FilterParams()); showNotice("All enhancement controls reset.") },
                                            onOpenColorGrading = { navigateTo(AppTab.PROCESS, 4) },
                                            onOpenNoiseReduction = { navigateTo(AppTab.PROCESS, 5) }
                                        )
                                        4 -> ColorGradingStudioScreen(
                                            filters = activeConfig.filters,
                                            onUpdateFilters = { activeConfig = activeConfig.copy(filters = it) },
                                            onResetAll = { activeConfig = activeConfig.copy(filters = FilterParams()); showNotice("Color grading reset.") }
                                        )
                                        5 -> NoiseReductionStudioScreen(activeConfig.filters) { activeConfig = activeConfig.copy(filters = it) }
                                        6 -> FrameInterpolationLabScreen(activeConfig) { activeConfig = it }
                                        7 -> ProcessingQueueScreen(
                                            state = coreState,
                                            onAddBatch = onPickBatchVideos,
                                            onStartQueue = { xCore.startQueue(context, scope) },
                                            onPause = { xCore.pauseProcessing() },
                                            onResume = { xCore.resumeProcessing() },
                                            onCancel = { xCore.cancelExport() },
                                            onRemove = { xCore.removeQueueItem(it) },
                                            onClearCompleted = { xCore.clearCompletedQueue() }
                                        )
                                        8 -> ExportConfigurationScreen(activeConfig) { activeConfig = it }
                                        9 -> PresetManagerScreen(
                                            profiles = profiles,
                                            activeProfileId = activeProfileId,
                                            optimizationMode = coreState.optimizationMode,
                                            onSelectProfile = { p ->
                                                activeProfileId = p.id
                                                storage.activeProfileId = p.id
                                                activeConfig = p.config.copy(preferredBackend = preferredBackend)
                                                showNotice("Applied preset: ${p.name}")
                                            },
                                            onSelectOptimization = { m ->
                                                xCore.setOptimizationMode(m)
                                                showNotice("Optimization mode: ${m.label}")
                                            }
                                        )
                                        else -> ProcessingHistoryScreen(
                                            entries = coreState.history,
                                            onOpenOutput = { entry -> openProcessedOutput(context, entry)?.let { showNotice(it) } },
                                            onDeleteEntry = { id -> xCore.deleteHistoryEntry(id, false); showNotice("Entry deleted.") },
                                            onClearAll = { xCore.clearHistory(); showNotice("History cleared.") }
                                        )
                                    }
                                }

                                AppTab.LIVE -> LiveProcessingScreen(
                                    telemetry = liveTelemetry,
                                    captureStatusMessage = captureStatusMessage,
                                    onStartCapture = onStartCapture,
                                    onPauseCapture = onPauseCapture,
                                    onResumeCapture = onResumeCapture,
                                    onStopCapture = onStopCapture
                                )

                                AppTab.ENGINE -> Column(modifier = Modifier.fillMaxSize()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(
                                            0 to "X-Engine",
                                            1 to "Hardware",
                                            2 to "Perf Monitor",
                                            3 to "Benchmark",
                                            4 to "Errors",
                                            5 to "Diagnostics"
                                        ).forEach { (idx, label) ->
                                            ChipButton(label, engineSubTab == idx, { navigateTo(AppTab.ENGINE, idx) }, XColors.AccentViolet)
                                        }
                                    }
                                    when (engineSubTab) {
                                        0 -> XEngineControlCenterScreen(
                                            state = coreState,
                                            modules = modules,
                                            onRefreshHardware = { xCore.refreshHardware(context, scope, preferredBackend); showNotice("Re-probing hardware...") },
                                            onTrimMemory = { xCore.trimMemory(); showNotice("X-Memory pool trimmed.") }
                                        )
                                        1 -> HardwareMonitorScreen(coreState) { xCore.refreshHardware(context, scope, preferredBackend) }
                                        2 -> DetailedPerformanceMonitorScreen(coreState) { xCore.trimMemory(); showNotice("Buffers trimmed.") }
                                        3 -> BenchmarkScreen(
                                            state = coreState,
                                            onRunBenchmark = { xCore.runBenchmark(context, scope, activeConfig.blockSize, activeConfig.searchRadius, activeProfileName) },
                                            onRunStabilityTest = { xCore.runStabilityTest(context, scope) },
                                            onClearBenchmarkHistory = { xCore.clearBenchmarkHistory(); showNotice("Benchmark history cleared.") }
                                        )
                                        4 -> ProcessingErrorViewerScreen(coreState) { xCore.clearCrashLogs(); showNotice("Error logs cleared.") }
                                        else -> ApplicationDiagnosticsScreen(coreState) { xCore.refreshHardware(context, scope, preferredBackend) }
                                    }
                                }

                                AppTab.SETTINGS -> SettingsScreen(
                                    storage = storage,
                                    state = coreState,
                                    scope = scope,
                                    preferredBackend = preferredBackend,
                                    reducedAnimations = reducedAnimations,
                                    onBackendChange = { backend ->
                                        preferredBackend = backend
                                        storage.preferredBackend = backend
                                        activeConfig = activeConfig.copy(preferredBackend = backend)
                                        xCore.refreshHardware(context, scope, backend)
                                    },
                                    onReducedAnimationsChange = { reducedAnimations = it },
                                    onCalculateStorage = { xCore.calculateExportedStorageBytes(context) },
                                    onClearCache = { xCore.clearExportedCache(context) },
                                    onClearCrashLogs = { xCore.clearCrashLogs() },
                                    onReplayOnboarding = { onboardingDone = false }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.geostep.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.geostep.app.sim.SimController
import com.geostep.app.BuildConfig
import com.geostep.app.ui.map.MapControllerFactory
import com.geostep.app.ui.map.RouteMapEdit
import com.geostep.app.ui.theme.GeostepTheme
import com.geostep.core.model.EngineState
import com.geostep.core.model.HistorySource
import com.geostep.core.model.LatLng
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

internal enum class HomePanel(val title: String) {
    SEARCH("搜索位置"), FAVORITES("我的收藏"), HISTORY("历史记录"),
    ROUTE("路线模拟"), PARAMS("模拟参数"), TOOLS("工具箱"),
}

@Composable
fun HomeScreen(vm: HomeViewModel = koinInject()) {
    val settings by vm.settings.collectAsState()
    val settingsReady by vm.settingsReady.collectAsState()
    GeostepTheme(theme = settings.theme) {
        if (settingsReady) MapHome(vm)
        else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapHome(vm: HomeViewModel) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val sim by vm.sim.collectAsState()
    val selected by vm.selected.collectAsState()
    val selectedName by vm.selectedName.collectAsState()
    val settings by vm.settings.collectAsState()
    val checks by vm.checks.collectAsState()
    val message by vm.message.collectAsState()
    val draft by vm.routeDraft.collectAsState()
    val routeControls by vm.routeControls.collectAsState()
    var panel by rememberSaveable { mutableStateOf<HomePanel?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var diagnosticsOpen by rememberSaveable { mutableStateOf(false) }
    var coordinatesOpen by rememberSaveable { mutableStateOf(false) }
    var favoriteOpen by rememberSaveable { mutableStateOf(false) }
    var mapOptionsOpen by rememberSaveable { mutableStateOf(false) }
    var amapConsentOpen by rememberSaveable { mutableStateOf(false) }
    var positionMenuOpen by remember { mutableStateOf(false) }
    var editingRoutePoint by remember { mutableStateOf<Int?>(null) }
    var routeEditing by rememberSaveable { mutableStateOf(false) }
    var follow by rememberSaveable { mutableStateOf(true) }
    var pendingMapSelection by remember { mutableStateOf<LatLng?>(null) }
    var standbyMode by rememberSaveable { mutableStateOf(SimController.Mode.FIXED) }
    var hintDismissed by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val customAmapKey by com.geostep.app.geo.AmapKeyStore.customKeyFlow(context).collectAsState()
    val hasAmapKey = !customAmapKey.isNullOrBlank() || BuildConfig.AMAP_API_KEY.isNotBlank()
    val effectiveProvider = if (settings.mapProvider == "amap" && settings.amapConsent && hasAmapKey) "amap" else "osm"
    val map = remember(effectiveProvider, customAmapKey) { MapControllerFactory.create(context, effectiveProvider) }
    val mapStatus by map.status.collectAsState()
    var slowMap by remember(map) { mutableStateOf(false) }
    var retryCount by remember(map) { mutableIntStateOf(0) }
    val darkMap = MaterialTheme.colorScheme.background.luminance() < .5f
    SideEffect {
        var ctx = context
        while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) {
            ctx = ctx.baseContext
        }
        (ctx as? android.app.Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, hostView).apply {
                isAppearanceLightStatusBars = !darkMap
                isAppearanceLightNavigationBars = !darkMap
            }
        }
    }
    val running = sim.engineState is EngineState.Running
    val openCheck = rememberPermissionAction(vm)
    val injectionChecks by vm.injectionChecks.collectAsState()
    val verifyingInjection by vm.verifyingInjection.collectAsState()

    DisposableEffect(hostView, settings.screenKeepOn, running) {
        val lifecycle = (context as? LifecycleOwner)?.lifecycle
        fun updateKeepScreenOn() {
            hostView.keepScreenOn = settings.screenKeepOn && running &&
                (lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) ?: true)
        }
        val observer = LifecycleEventObserver { _, _ -> updateKeepScreenOn() }
        lifecycle?.addObserver(observer)
        updateKeepScreenOn()
        onDispose {
            lifecycle?.removeObserver(observer)
            hostView.keepScreenOn = false
        }
    }

    DisposableEffect(map) {
        val lifecycle = (context as? LifecycleOwner)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> { map.onResume(); vm.refreshChecks() }
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> Unit
            }
        }
        lifecycle?.addObserver(observer)
        map.onResume()
        onDispose { lifecycle?.removeObserver(observer); map.onPause(); map.dispose() }
    }
    LaunchedEffect(map) {
        map.setMarker(selected)
        launch { map.gestureEvents.collect { follow = false } }
        launch {
            map.routeEdits.collect { edit ->
                if (routeEditing) {
                    follow = false
                    when (edit) {
                        is RouteMapEdit.Move -> vm.moveRoutePoint(edit.index, edit.position)
                        is RouteMapEdit.Select -> editingRoutePoint = edit.index
                    }
                }
            }
        }
        launch {
            map.tapEvents.collect { position ->
                pendingMapSelection = position
                follow = false; vm.select(position)
                if (routeEditing) vm.addRoutePoint(position)
            }
        }
        launch {
            map.longPressEvents.collect { position ->
                pendingMapSelection = position
                follow = false; vm.select(position); vm.addHistory(position, HistorySource.MAP_TAP)
                if (routeEditing) vm.addRoutePoint(position)
            }
        }
    }
    LaunchedEffect(map, selected) {
        val selectedOnMap = selected != null && selected == pendingMapSelection
        pendingMapSelection = null
        map.setMarker(selected)
        if (!selectedOnMap) selected?.let { map.moveTo(it) }
    }
    LaunchedEffect(map, sim.currentPosition, follow, running) {
        map.setFollowMode(running && follow)
        if (running && follow) sim.currentPosition?.let { map.moveTo(it) }
        map.setMarker(if (running) sim.currentPosition else null, "simulation")
    }
    LaunchedEffect(map, draft, routeControls, sim.routePoints, running, routeEditing) {
        map.clearRouteOverlays()
        map.addRouteOverlay(if (running && sim.mode == SimController.Mode.ROUTE && !routeEditing) sim.routePoints else draft)
        map.setRouteHandles(routeControls, routeEditing)
    }
    LaunchedEffect(map, settings.mapSatellite, darkMap) { map.setStyle(settings.mapSatellite && effectiveProvider == "amap", darkMap) }
    LaunchedEffect(map, mapStatus.loading, retryCount) {
        slowMap = false
        if (mapStatus.loading) { delay(8000); slowMap = true }
    }
    LaunchedEffect(settings.mapProvider, settings.amapConsent, hasAmapKey) {
        if (settings.mapProvider == "amap" && !settings.amapConsent && hasAmapKey) {
            delay(200)
            amapConsentOpen = true
        } else amapConsentOpen = false
    }
    LaunchedEffect(settings.engineId) { vm.refreshChecks() }
    LaunchedEffect(message, panel, settingsOpen, diagnosticsOpen) {
        if (panel == null && !settingsOpen && !diagnosticsOpen) message?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }
    BackHandler(enabled = routeEditing && panel == null) { routeEditing = false }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        key(map) { AndroidView(factory = { map.view }, modifier = Modifier.fillMaxSize()) }
        Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp)) {
            val failedChecks = checks.filter { !it.ok && it.actionKey in listOf("PERMISSION", "DEV_OPTIONS", "NONE") }
            TopSearchAndStatusBar(
                running = running,
                paused = sim.paused,
                settings = settings,
                mapProviderId = map.providerId,
                failedCount = failedChecks.size,
                onOpenTools = { panel = HomePanel.TOOLS },
                onOpenSearch = { panel = HomePanel.SEARCH },
                onOpenCoordinates = { coordinatesOpen = true },
                onOpenSettings = { settingsOpen = true },
                onOpenDiagnostics = { diagnosticsOpen = true },
                onOpenMapOptions = { mapOptionsOpen = true },
            )
            if (settings.onboardingCompleted && !hintDismissed && !running && selected == null && !routeEditing) {
                Spacer(Modifier.height(8.dp))
                MapFirstHintPill(onDismiss = { hintDismissed = true })
            }
            if (running) {
                Spacer(Modifier.height(8.dp))
                VerificationBanner(injectionChecks, verifyingInjection) { vm.verifyInjection() }
            }
            if (slowMap || (!mapStatus.loading && mapStatus.firstFrameMs == null && mapStatus.detail != null)) {
                Spacer(Modifier.height(10.dp))
                MapIssueBanner(onRetry = { map.retry(); retryCount++ }, onChooseMap = { mapOptionsOpen = true })
            }
            if (routeEditing) {
                Spacer(Modifier.height(10.dp))
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Route, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("点选添加，长按拖动 · ${routeControls.size} 点", Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.labelSmall)
                        TextButton(onClick = { routeEditing = false; panel = HomePanel.ROUTE }) { Text("完成") }
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).offset(y = (-25).dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MapButton(Icons.Default.Add, "放大地图") { map.zoomIn() }
            MapButton(Icons.Default.Remove, "缩小地图") { map.zoomOut() }
            MapButton(Icons.Default.MyLocation, "回到真实位置") { vm.locateRealPosition(); follow = false }
            if (running) MapButton(if (follow) Icons.Default.GpsFixed else Icons.Default.GpsNotFixed, "跟随模拟位置") {
                follow = !follow; if (follow) sim.currentPosition?.let { map.moveTo(it) }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 14.dp)) {
            if (map.providerId == "osm") Text("© OpenStreetMap contributors", Modifier.padding(start = 3.dp, bottom = 5.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = .85f), RoundedCornerShape(4.dp)).padding(3.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val failedChecks = checks.filter { !it.ok && it.actionKey in listOf("PERMISSION", "DEV_OPTIONS", "NONE") }
            TelemetryControlCard(
                sim = sim,
                settings = settings,
                selected = selected,
                selectedName = selectedName,
                failedChecks = failedChecks,
                injectionChecks = injectionChecks,
                verifyingInjection = verifyingInjection,
                standbyMode = standbyMode,
                routeDraftCount = draft.size,
                onSelectStandbyMode = { standbyMode = it },
                onCycleSpeedUnit = { vm.cycleSpeedUnit() },
                onNudgeSpeedDirection = { dir -> vm.nudgeRouteSpeedByUnit(dir) },
                onVerifyInjection = { vm.verifyInjection() },
                onOpenDiagnostics = { diagnosticsOpen = true },
                onFixCheck = openCheck,
                onOpenParams = { panel = HomePanel.PARAMS },
                onOpenRoute = { panel = HomePanel.ROUTE },
                onOpenFavorite = { favoriteOpen = true },
                onOpenCoordinates = { coordinatesOpen = true },
                onStartFixed = { vm.startFixed(context) },
                onStartJoystick = {
                    val overlay = checks.firstOrNull { it.actionKey == "OVERLAY" && !it.ok }
                    if (overlay != null) openCheck(overlay) else vm.startJoystick(context)
                },
                onPauseResume = { if (sim.paused) vm.resumeSim() else vm.pauseSim() },
                onStop = { vm.stopSim(context) },
                onCopyMessage = { vm.postMessage(it) },
            )
            BottomNavigationDock { panel = it }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 295.dp))
        if (!settings.onboardingCompleted) {
            OnboardingOverlay(
                vm = vm,
                onActionCheck = openCheck,
                onFinish = { vm.completeOnboarding() },
            )
        }
    }
    if (panel != null) {
        val current = panel!!
        ModalBottomSheet(
            onDismissRequest = { panel = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            scrimColor = Color.Black.copy(alpha = 0.22f),
            tonalElevation = 0.dp,
            dragHandle = { BottomSheetDefaults.DragHandle() },
        ) {
            Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).imePadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(current.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { panel = null }) { Icon(Icons.Default.Close, "关闭面板") }
                }
                message?.let { InlineMessage(it) { vm.consumeMessage() } }
                when (current) {
                    HomePanel.SEARCH -> SearchPanel(vm, onChosen = { panel = null }, onCoordinates = { panel = null; coordinatesOpen = true })
                    HomePanel.FAVORITES -> FavoritesPanel(vm, onChosen = { panel = null }, onAdd = { favoriteOpen = true })
                    HomePanel.HISTORY -> HistoryPanel(vm) { panel = null }
                    HomePanel.ROUTE -> RoutePanel(vm, onEditMap = { panel = null; routeEditing = true; follow = false },
                        onPreview = { points ->
                            panel = null; follow = false
                            if (points.size >= 2) map.fitRoute(points) else points.firstOrNull()?.let { map.moveTo(it, zoom = 14.0) }
                        },
                        onStart = { panel = null; routeEditing = false; follow = true })
                    HomePanel.PARAMS -> ParametersPanel(vm)
                    HomePanel.TOOLS -> ToolsPanel(vm = vm, onPanel = { panel = it },
                        onCoordinates = { panel = null; coordinatesOpen = true }, onSettings = { panel = null; settingsOpen = true },
                        onDiagnostics = { panel = null; diagnosticsOpen = true }, onJoystick = {
                            panel = null
                            val overlay = checks.firstOrNull { it.actionKey == "OVERLAY" && !it.ok }
                            if (overlay != null) openCheck(overlay) else vm.startJoystick(context)
                        })
                }
            }
        }
    }
    if (coordinatesOpen) CoordinateDialog(selected, onDismiss = { coordinatesOpen = false }) {
        vm.select(it); vm.addHistory(it, HistorySource.MANUAL); coordinatesOpen = false; follow = false
    }
    if (favoriteOpen) NameDialog("收藏位置", selectedName.orEmpty(), "位置名称", onDismiss = { favoriteOpen = false }) { name ->
        (if (running) sim.currentPosition else selected)?.let { vm.addFavorite(name, it) }
        favoriteOpen = false
    }
    if (settingsOpen) SettingsDialog(vm) { settingsOpen = false }
    if (diagnosticsOpen) DiagnosticsDialog(vm) { diagnosticsOpen = false }
    if (mapOptionsOpen) MapOptionsDialog(vm) { mapOptionsOpen = false }
    if (amapConsentOpen) AmapConsentDialog(onDecline = { amapConsentOpen = false; vm.setMapProvider("osm") }, onAccept = {
        amapConsentOpen = false; vm.setAmapConsent(true)
    })
    editingRoutePoint?.let { index ->
        routeControls.getOrNull(index)?.let { point ->
            CoordinateDialog(point, onDismiss = { editingRoutePoint = null }, title = "编辑途经点 ${index + 1}", onDelete = {
                vm.removeRoutePoint(index); editingRoutePoint = null
            }) { vm.moveRoutePoint(index, it); editingRoutePoint = null }
        }
    }
}

@Composable
private fun MapButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
            modifier = Modifier.liquidGlassChip(RoundedCornerShape(14.dp)),
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
        Box(
            Modifier.size(44.dp).tapFeedback(scaleDown = 0.9f, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurface) }
    }
}

package com.geostep.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.geostep.core.model.*

@Composable
internal fun SearchPanel(vm: HomeViewModel, onChosen: () -> Unit, onCoordinates: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val results by vm.searchResults.collectAsState()
    val searching by vm.searching.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("城市、地址、地标") },
            leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) { keyboard?.hide(); vm.search(query.trim()) } }),
            trailingIcon = {
                IconButton(onClick = { keyboard?.hide(); vm.search(query.trim()) }, enabled = query.isNotBlank() && !searching) {
                    if (searching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Icon(Icons.Default.ArrowForward, "搜索")
                }
            })
        TextButton(onClick = onCoordinates, contentPadding = PaddingValues(vertical = 10.dp)) {
            Icon(Icons.Default.MyLocation, null, Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)); Text("使用经纬度精确选点")
        }
        if (searching) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.heightIn(min = 170.dp, max = 390.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (results.isEmpty() && !searching) item { EmptyState(Icons.Default.TravelExplore, "从一个地点开始", "搜索目的地，或直接在地图上选点") }
            items(results) { place ->
                ListItem(headlineContent = { Text(place.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(coordinates(place.position), style = MaterialTheme.typography.bodySmall) },
                    leadingContent = { Icon(Icons.Default.Place, null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = { Icon(Icons.Default.ChevronRight, null) },
                    modifier = Modifier.clickable {
                        vm.select(place.position); vm.setSelectedName(place.name.substringBefore(','))
                        vm.addHistory(place.position, HistorySource.SEARCH); keyboard?.hide(); onChosen()
                    })
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
            }
        }
    }
}

@Composable
internal fun FavoritesPanel(vm: HomeViewModel, onChosen: () -> Unit, onAdd: () -> Unit) {
    val favorites by vm.favorites.collectAsState()
    val selected by vm.selected.collectAsState()
    var delete by remember { mutableStateOf<Favorite?>(null) }
    var editing by remember { mutableStateOf<Favorite?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val filtered = remember(favorites, query) { favorites.filter { query.isBlank() || (it.name + " " + coordinates(LatLng(it.lat, it.lng))).contains(query.trim(), ignoreCase = true) } }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
        uri?.let { vm.exportFavorites(it)?.let(vm::postMessage) }
    }
    Column(Modifier.padding(horizontal = 12.dp)) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 10.dp), singleLine = true,
            placeholder = { Text("筛选名称或坐标") }, leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(14.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${filtered.size} 个收藏位置", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton(onClick = { exporter.launch("geostep-favorites.gpx") }, enabled = favorites.isNotEmpty()) { Icon(Icons.Default.FileDownload, "导出收藏") }
            FilledTonalButton(onClick = onAdd, enabled = selected != null, contentPadding = PaddingValues(horizontal = 12.dp)) { Icon(Icons.Default.Add, null, Modifier.size(17.dp)); Text("收藏选点") }
        }
        LazyColumn(Modifier.heightIn(min = 200.dp, max = 460.dp), contentPadding = PaddingValues(bottom = 22.dp)) {
            if (favorites.isEmpty()) item { EmptyState(Icons.Default.BookmarkBorder, "收藏常用的地方", "选中位置后点击星标，下次一键到达") }
            else if (filtered.isEmpty()) item { EmptyState(Icons.Default.SearchOff, "没有匹配的收藏", "试试其他名称或坐标") }
            items(filtered, key = { it.id }) { favorite ->
                var menu by remember { mutableStateOf(false) }
                ListItem(headlineContent = { Text(favorite.name, maxLines = 1, fontWeight = FontWeight.Medium) },
                    supportingContent = { Text(coordinates(LatLng(favorite.lat, favorite.lng)), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Icon(Icons.Default.Star, null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                vm.startFixedAt(context, LatLng(favorite.lat, favorite.lng), favorite.name, HistorySource.FAVORITE)
                                onChosen()
                            }) {
                                Icon(Icons.Default.PlayArrow, "立即模拟 ${favorite.name}", tint = MaterialTheme.colorScheme.primary)
                            }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "管理 ${favorite.name}") }
                                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("编辑收藏") }, leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; editing = favorite })
                                    DropdownMenuItem(text = { Text("复制位置") }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) }, onClick = { menu = false; copyPosition(context, favorite.name, LatLng(favorite.lat, favorite.lng)); vm.postMessage("位置已复制") })
                                    DropdownMenuItem(text = { Text("分享位置") }, leadingIcon = { Icon(Icons.Default.Share, null) }, onClick = { menu = false; sharePosition(context, favorite.name, LatLng(favorite.lat, favorite.lng)) })
                                    DropdownMenuItem(text = { Text("删除") }, leadingIcon = { Icon(Icons.Default.DeleteOutline, null) }, onClick = { menu = false; delete = favorite })
                                }
                            }
                        }
                    },
                    modifier = Modifier.clickable {
                        vm.selectFavorite(favorite); onChosen()
                    })
                HorizontalDivider(Modifier.padding(horizontal = 10.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
            }
        }
    }
    delete?.let { favorite -> ConfirmDialog("删除收藏？", "「${favorite.name}」将从收藏中移除。", "删除", { delete = null }) { vm.removeFavorite(favorite.id); delete = null } }
    editing?.let { favorite -> FavoriteEditDialog(favorite, onDismiss = { editing = null }) { name, position, altitude ->
        vm.updateFavorite(favorite.id, name, position, altitude); editing = null
    } }
}

@Composable
internal fun HistoryPanel(vm: HomeViewModel, onChosen: () -> Unit) {
    val history by vm.history.collectAsState()
    var clear by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var delete by remember { mutableStateOf<HistoryEntry?>(null) }
    var editing by remember { mutableStateOf<HistoryEntry?>(null) }
    val context = LocalContext.current
    val filtered = remember(history, query) { history.filter {
        query.isBlank() || (it.extra.orEmpty() + " " + coordinates(LatLng(it.lat, it.lng)) + " " + sourceLabel(it.source) + " " + historyTime(it.createdAt)).contains(query.trim(), ignoreCase = true)
    } }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
        uri?.let { vm.exportHistory(it)?.let(vm::postMessage) }
    }
    Column(Modifier.padding(horizontal = 12.dp)) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 10.dp), singleLine = true,
            placeholder = { Text("筛选地点、坐标或日期") }, leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(14.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${filtered.size} 条记录", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton(onClick = { exporter.launch("geostep-history.gpx") }, enabled = history.isNotEmpty()) { Icon(Icons.Default.FileDownload, "导出历史") }
            TextButton(onClick = { clear = true }, enabled = history.isNotEmpty()) { Text("清空") }
        }
        LazyColumn(Modifier.heightIn(min = 200.dp, max = 460.dp), contentPadding = PaddingValues(bottom = 22.dp)) {
            if (history.isEmpty()) item { EmptyState(Icons.Default.History, "还没有历史记录", "搜索、手动输入和模拟过的位置会出现在这里") }
            else if (filtered.isEmpty()) item { EmptyState(Icons.Default.SearchOff, "没有匹配的记录", "试试地点名称、坐标或日期") }
            items(filtered, key = { it.id }) { item ->
                val pos = LatLng(item.lat, item.lng)
                var menu by remember { mutableStateOf(false) }
                ListItem(headlineContent = { Text(item.extra?.takeIf { it.isNotBlank() } ?: coordinates(pos), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Column {
                        if (!item.extra.isNullOrBlank()) Text(coordinates(pos), maxLines = 1, style = MaterialTheme.typography.bodySmall)
                        Text("${sourceLabel(item.source)} · ${historyTime(item.createdAt)}", style = MaterialTheme.typography.bodySmall)
                    } },
                    leadingContent = { Icon(Icons.Default.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                vm.startFixedAt(context, pos, item.extra, item.source)
                                onChosen()
                            }) {
                                Icon(Icons.Default.PlayArrow, "立即模拟历史位置", tint = MaterialTheme.colorScheme.primary)
                            }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "管理历史位置") }
                                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("编辑后选用") }, leadingIcon = { Icon(Icons.Default.EditLocationAlt, null) }, onClick = { menu = false; editing = item })
                                    DropdownMenuItem(text = { Text("复制位置") }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) }, onClick = { menu = false; copyPosition(context, item.extra, pos); vm.postMessage("位置已复制") })
                                    DropdownMenuItem(text = { Text("分享位置") }, leadingIcon = { Icon(Icons.Default.Share, null) }, onClick = { menu = false; sharePosition(context, item.extra, pos) })
                                    DropdownMenuItem(text = { Text("删除此记录") }, leadingIcon = { Icon(Icons.Default.DeleteOutline, null) }, onClick = { menu = false; delete = item })
                                }
                            }
                        }
                    }, modifier = Modifier.clickable { vm.select(pos); item.extra?.let(vm::setSelectedName); onChosen() })
                HorizontalDivider(Modifier.padding(horizontal = 10.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
            }
        }
    }
    if (clear) ConfirmDialog("清空历史记录？", "已收藏的位置和路线会继续保留。", "清空", { clear = false }) { vm.clearHistory(); clear = false }
    delete?.let { item -> ConfirmDialog("删除这条历史记录？", item.extra ?: coordinates(LatLng(item.lat, item.lng)), "删除", { delete = null }) { vm.deleteHistory(item.id); delete = null } }
    editing?.let { item -> CoordinateDialog(LatLng(item.lat, item.lng), onDismiss = { editing = null }, title = "编辑后选用") { position ->
        vm.select(position); item.extra?.let(vm::setSelectedName); vm.addHistory(position, HistorySource.MANUAL); editing = null; onChosen()
    } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoutePanel(vm: HomeViewModel, onEditMap: () -> Unit, onPreview: (List<LatLng>) -> Unit, onStart: () -> Unit) {
    val draft by vm.routeDraft.collectAsState()
    val controls by vm.routeControls.collectAsState()
    val planned by vm.routePlanned.collectAsState()
    val profile by vm.routeProfile.collectAsState()
    val routes by vm.routes.collectAsState()
    val planning by vm.planning.collectAsState()
    val fetchingElevation by vm.fetchingElevation.collectAsState()
    val routeHasElevation by vm.routeHasElevation.collectAsState()
    val routeAscentM by vm.routeAscentM.collectAsState()
    val gpxSpeedPrompt by vm.gpxSpeedPromptVisible.collectAsState()
    val selected by vm.selected.collectAsState()
    val settings by vm.settings.collectAsState()
    val sim by vm.sim.collectAsState()
    val context = LocalContext.current
    var mode by rememberSaveable { mutableStateOf(RouteMode.ONCE) }
    var nameOpen by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<Route?>(null) }
    var delete by remember { mutableStateOf<Route?>(null) }
    var clear by remember { mutableStateOf(false) }
    var editPoint by remember { mutableStateOf<Int?>(null) }
    val distance = remember(draft) { draft.zipWithNext().sumOf { (a, b) -> a.distanceTo(b) } }
    val importedTrack = controls.isEmpty() && draft.isNotEmpty()
    val canStart = sim.engineState == EngineState.Idle
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importGpx(it)?.let(vm::postMessage) } }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri -> uri?.let { vm.exportGpx(it)?.let(vm::postMessage) } }
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 22.dp, end = 22.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Route, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp)); Text(when {
                            draft.isEmpty() -> "创建一条路线"
                            importedTrack -> "导入轨迹 · ${draft.size} 个点"
                            else -> "当前路线 · ${controls.size} 个途经点"
                        }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (draft.isEmpty()) Text("在地图上连接途经点，或导入 GPX 轨迹。", style = MaterialTheme.typography.bodySmall)
                    else {
                        Text("起点  ${coordinates(draft.first())}", style = MaterialTheme.typography.bodySmall)
                        Text("终点  ${coordinates(draft.last())}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 5.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "${distanceLabel(distance)} · 预计 ${formatDuration(distance / settings.routeSpeedMps.coerceAtLeast(0.1))}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(when { importedTrack -> "保留原始轨迹"; planned -> "已沿道路规划"; else -> "按途经点直线连接" }, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                        if (routeHasElevation) {
                            Text(
                                "已含真实海拔 · 累计爬升 %.0f m".format(routeAscentM),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                }
            }
        }
        if (gpxSpeedPrompt) item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Speed, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("检测到 GPX 含录制速度", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "是否按文件里每段的真实配速起伏回放？（否则统一按下方目标速度模拟）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.acceptGpxRecordedSpeed() },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.height(36.dp),
                        ) { Text("按原速回放", style = MaterialTheme.typography.labelMedium) }
                        TextButton(
                            onClick = { vm.dismissGpxSpeedPrompt() },
                            modifier = Modifier.height(36.dp),
                        ) { Text("保持滑杆速度", style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        if (importedTrack) vm.postMessage("请先保存并清空当前轨迹，再创建新的途经点路线") else onEditMap()
                    },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.AddLocationAlt, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("地图选点")
                }
                FilledTonalButton(
                    onClick = { importer.launch(arrayOf("application/gpx+xml", "text/*", "application/octet-stream", "application/xml")) },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.FileUpload, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导入 GPX")
                }
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { selected?.let { vm.addRoutePoint(it) } }, enabled = selected != null && controls.size < 100) { Text("加入当前点") }
                OutlinedButton(onClick = { vm.removeLastRoutePoint() }, enabled = controls.isNotEmpty()) { Icon(Icons.Default.Undo, "撤销末点", Modifier.size(17.dp)) }
                OutlinedButton(onClick = { clear = true }, enabled = draft.isNotEmpty()) { Text("清空") }
                OutlinedButton(onClick = { vm.reverseRouteDraft() }, enabled = draft.size >= 2 && !planning) { Icon(Icons.Default.SwapVert, null, Modifier.size(17.dp)); Spacer(Modifier.width(4.dp)); Text("反向") }
                OutlinedButton(onClick = { vm.planOnline() }, enabled = controls.size >= 2 && !planning) {
                    if (planning) CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp) else Icon(Icons.Default.AltRoute, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp)); Text(if (planning) "规划中" else "沿道路规划")
                }
                OutlinedButton(onClick = { vm.fetchRouteElevations() }, enabled = draft.size >= 2 && !fetchingElevation) {
                    if (fetchingElevation) CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Terrain, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp)); Text(if (fetchingElevation) "获取中" else "获取高程")
                }
                OutlinedButton(onClick = { onPreview(draft) }, enabled = draft.size >= 2) { Icon(Icons.Default.Map, null, Modifier.size(17.dp)); Spacer(Modifier.width(5.dp)); Text("预览") }
            }
            Text(if (importedTrack) "新建途经点路线前，请先保存并清空当前轨迹。" else "地图标记支持拖动；也可编辑下方坐标。最多 100 个途经点。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("walk" to "步行道路", "ride" to "骑行道路", "drive" to "驾车道路").forEach { (id, label) ->
                    FilterChip(selected = profile == id, onClick = { vm.setRouteProfile(id) }, label = { Text(label) })
                }
            }
        }
        if (controls.isNotEmpty()) item { SectionLabel("途经点 · ${controls.size}") }
        if (importedTrack) item {
            Surface(
            modifier = Modifier.liquidGlassChip(RoundedCornerShape(14.dp), veilAlpha = 0.9f),
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
        ) {
                Text("已导入轨迹 ${draft.size} 点，可预览、反向和模拟。", Modifier.fillMaxWidth().padding(14.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
        itemsIndexed(controls) { index, point ->
            Surface(
            modifier = Modifier.liquidGlassChip(RoundedCornerShape(14.dp), veilAlpha = 0.9f),
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
        ) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { editPoint = index }) {
                        Text(when (index) { 0 -> "起点"; controls.lastIndex -> "终点"; else -> "途经点 ${index + 1}" }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(coordinates(point), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { editPoint = index }) { Icon(Icons.Default.EditLocationAlt, "编辑途经点 ${index + 1}", Modifier.size(18.dp)) }
                    IconButton(onClick = { vm.removeRoutePoint(index) }) { Icon(Icons.Default.DeleteOutline, "删除途经点 ${index + 1}", Modifier.size(18.dp)) }
                }
            }
        }
        item {
            val speedUnit = SpeedUnit.parse(settings.speedUnit)
            val speedProfile = SpeedProfile.parse(settings.speedProfile)
            SectionLabel("移动与速度")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RouteMode.entries.forEach { option -> FilterChip(selected = mode == option, onClick = { mode = option }, label = { Text(routeModeLabel(option)) }) }
            }
            SpeedUnitSlider(
                title = "目标速度",
                valueMps = settings.routeSpeedMps,
                unit = speedUnit,
                onValueMps = { vm.setRouteSpeed(it) },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpeedProfile.entries.forEach { option ->
                    FilterChip(
                        selected = speedProfile == option,
                        onClick = { vm.setSpeedProfile(option) },
                        label = { Text(speedProfileLabel(option)) },
                    )
                }
            }
            SwitchRow(
                "优先使用 GPX 录制速度",
                "关闭时始终严格按上方目标速度模拟；开启后读取 GPX 分段速度",
                settings.useRecordedRouteSpeed,
            ) { vm.setUseRecordedRouteSpeed(it) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { nameOpen = true }, enabled = draft.size >= 2 && !planning, modifier = Modifier.weight(1f)) { Icon(Icons.Default.BookmarkAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(5.dp)); Text("保存") }
                Button(onClick = { vm.startRouteSim(context, mode); onStart() }, enabled = draft.size >= 2 && canStart && !planning, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(5.dp)); Text("开始路线")
                }
            }
            if (!canStart) Text("请先停止当前模拟，再启动其他路线。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = { importer.launch(arrayOf("application/gpx+xml", "text/*", "application/octet-stream", "application/xml")) }) { Icon(Icons.Default.FileUpload, null, Modifier.size(17.dp)); Text("导入 GPX") }
                TextButton(onClick = { exporter.launch("geostep-route.gpx") }, enabled = draft.isNotEmpty()) { Icon(Icons.Default.FileDownload, null, Modifier.size(17.dp)); Text("导出 GPX") }
            }
        }
        item { HorizontalDivider(); Spacer(Modifier.height(15.dp)); SectionLabel("已保存路线 · ${routes.size}") }
        if (routes.isEmpty()) item { EmptyState(Icons.Default.Route, "把旅程保存下来", "保存后可反复模拟，也可导出分享") }
        items(routes, key = { it.id }) { route ->
            Surface(
            modifier = Modifier.liquidGlassChip(RoundedCornerShape(17.dp), veilAlpha = 0.9f),
            shape = RoundedCornerShape(17.dp),
            color = Color.Transparent,
        ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { vm.loadRoute(route); mode = route.mode; onPreview(route.points.map { LatLng(it.lat, it.lng) }) }) {
                            Text(route.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("${distanceLabel(route.distanceM)} · ${route.points.size} 点 · ${routeModeLabel(route.mode)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 5.dp))
                        }
                        IconButton(onClick = { rename = route }) { Icon(Icons.Default.Edit, "重命名路线", Modifier.size(19.dp)) }
                        IconButton(onClick = { delete = route }) { Icon(Icons.Default.DeleteOutline, "删除路线", Modifier.size(19.dp)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = { vm.loadRoute(route); mode = route.mode; onPreview(route.points.map { LatLng(it.lat, it.lng) }) }) { Text("加载预览") }
                        TextButton(onClick = { vm.startSavedRoute(context, route); onStart() }, enabled = canStart) { Icon(Icons.Default.PlayArrow, null, Modifier.size(17.dp)); Text("开始") }
                    }
                }
            }
        }
    }
    if (nameOpen) NameDialog("保存路线", "路线 ${routes.size + 1}", "路线名称", { nameOpen = false }) { vm.saveRoute(it, mode); nameOpen = false }
    rename?.let { route -> NameDialog("重命名路线", route.name, "路线名称", { rename = null }) { vm.renameRoute(route, it); rename = null } }
    delete?.let { route -> ConfirmDialog("删除路线？", "「${route.name}」及途经点将被删除。", "删除", { delete = null }) { vm.deleteRoute(route.id); delete = null } }
    if (clear) ConfirmDialog("清空当前路线？", "已保存的路线不受影响。", "清空", { clear = false }) { vm.clearRouteDraft(); clear = false }
    editPoint?.let { index -> controls.getOrNull(index)?.let { point ->
        CoordinateDialog(point, onDismiss = { editPoint = null }, title = "编辑途经点 ${index + 1}", onDelete = { vm.removeRoutePoint(index); editPoint = null }) {
            vm.moveRoutePoint(index, it); editPoint = null
        }
    } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParametersPanel(vm: HomeViewModel) {
    val settings by vm.settings.collectAsState()
    val speedUnit = SpeedUnit.parse(settings.speedUnit)
    val speedProfile = SpeedProfile.parse(settings.speedProfile)
    val fluctMode = SpeedFluctuationMode.parse(settings.speedFluctuationMode)
    val elevProfile = ElevationProfile.parse(settings.elevationProfile)
    val activePreset = MotionPreset.parse(settings.motionPresetId)
    val isDefault = kotlin.math.abs(settings.routeSpeedMps - 1.4) < 0.05 &&
        speedProfile == SpeedProfile.CONSTANT &&
        fluctMode == SpeedFluctuationMode.PERCENT &&
        settings.speedVariabilityPercent == 5 &&
        settings.speedFluctuationPeriodSec == 60 &&
        settings.speedKeepAverage &&
        elevProfile == ElevationProfile.FLAT &&
        !settings.gradeSpeedCoupling &&
        !settings.warmupEnabled &&
        !settings.fatigueEnabled &&
        !settings.cornerSlowdownEnabled &&
        !settings.randomStopsEnabled &&
        !settings.useRecordedRouteSpeed &&
        kotlin.math.abs(settings.gpsAccuracyM - 3.0) < 0.1 &&
        kotlin.math.abs(settings.altitudeM - 0.0) < 0.5 &&
        settings.satellites == 12 &&
        settings.stepCadenceSpm == SimConfig.STEP_CADENCE_AUTO &&
        settings.stepCadenceVariabilityPercent == SimConfig.DEFAULT_STEP_CADENCE_VARIABILITY &&
        settings.stepCadencePeriodSec == SimConfig.DEFAULT_STEP_CADENCE_PERIOD_SEC &&
        settings.simIntervalMs == 1000L &&
        !settings.networkProviderToo &&
        !settings.jitterEnabled

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "轻点场景一键套用；点蓝色数值可按当前单位精确输入。",
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!isDefault) {
                TextButton(onClick = { vm.resetParametersToDefault() }) {
                    Icon(Icons.Default.RestartAlt, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("恢复默认")
                }
            }
        }

        // 运动场景预设：两行自适应网格，避免右侧露半截
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DirectionsRun, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text("运动场景预设", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                MotionPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = activePreset == preset,
                        onClick = { vm.applyMotionPreset(preset) },
                        label = { Text(preset.config.label) },
                    )
                }
            }
            Text(
                activePreset?.config?.summary ?: "当前为自定义参数，点选预设可一键开启真人运动",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // 首屏核心卡片：单位切换 + 目标速度/配速滑杆
        Surface(
            modifier = Modifier.liquidGlassChip(RoundedCornerShape(18.dp), veilAlpha = 0.92f),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Speed, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("速度与配速", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        SpeedUnit.MPS to "m/s",
                        SpeedUnit.KMH to "km/h",
                        SpeedUnit.PACE to "分/千米",
                    ).forEach { (unit, label) ->
                        FilterChip(
                            selected = speedUnit == unit,
                            onClick = { vm.setSpeedUnit(unit) },
                            label = { Text(label) },
                        )
                    }
                }
                SpeedUnitSlider(
                    title = "目标速度",
                    valueMps = settings.routeSpeedMps,
                    unit = speedUnit,
                    onValueMps = { vm.setRouteSpeed(it) },
                )
            }
        }

        // 高级组 1：波动形态与浮动范围（默认折叠 + 实时摘要）
        val curveHint = when (speedProfile) {
            SpeedProfile.CONSTANT -> "精准匀速" + if (settings.useRecordedRouteSpeed) " · GPX原速优先" else ""
            SpeedProfile.SINE -> "起终点缓启停"
            else -> buildString {
                append(speedProfileLabel(speedProfile))
                if (fluctMode == SpeedFluctuationMode.PERCENT) append(" · ±${settings.speedVariabilityPercent}%")
                else append(" · 区间")
                append(" · ${settings.speedFluctuationPeriodSec}s")
            }
        }
        CollapsibleSection(
            title = "波动与曲线",
            hint = curveHint,
            icon = Icons.Default.Timeline,
            initiallyExpanded = false,
        ) {
            Text("波动形态", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpeedProfile.entries.forEach { profile ->
                    FilterChip(
                        selected = speedProfile == profile,
                        onClick = { vm.setSpeedProfile(profile) },
                        label = { Text(speedProfileLabel(profile)) },
                    )
                }
            }
            if (speedProfile == SpeedProfile.NATURAL || speedProfile == SpeedProfile.RANDOM_WALK || speedProfile == SpeedProfile.INTERVAL) {
                Text("浮动范围方式", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SpeedFluctuationMode.entries.forEach { m ->
                        FilterChip(
                            selected = fluctMode == m,
                            onClick = { vm.setSpeedFluctuationMode(m) },
                            label = { Text(fluctuationModeLabel(m)) },
                        )
                    }
                }
                if (fluctMode == SpeedFluctuationMode.PERCENT) {
                    SettingSlider(
                        title = "浮动幅度",
                        display = if (settings.speedVariabilityPercent == 0) "恒定" else "±${settings.speedVariabilityPercent}%",
                        value = settings.speedVariabilityPercent.toFloat(),
                        range = 0f..40f,
                        defaultValue = 5f,
                        unit = "%",
                        presets = listOf("微幅 5%" to 5f, "自然 10%" to 10f, "明显 20%" to 20f, "宽幅 35%" to 35f),
                        onValue = { vm.setSpeedVariabilityPercent(it.toInt()) },
                    )
                } else {
                    SpeedUnitSlider(
                        title = "最低速度 / 最慢配速",
                        valueMps = minOf(settings.speedMinMps, settings.speedMaxMps),
                        unit = speedUnit,
                        showPresets = false,
                        onValueMps = { lo ->
                            val hi = maxOf(lo, settings.speedMaxMps)
                            vm.setSpeedRange(lo, hi)
                        },
                    )
                    SpeedUnitSlider(
                        title = "最高速度 / 最快配速",
                        valueMps = maxOf(settings.speedMinMps, settings.speedMaxMps),
                        unit = speedUnit,
                        showPresets = false,
                        onValueMps = { hi ->
                            val lo = minOf(settings.speedMinMps, hi)
                            vm.setSpeedRange(lo, hi)
                        },
                    )
                }
                SettingSlider(
                    title = "起伏周期",
                    display = "${settings.speedFluctuationPeriodSec} s",
                    value = settings.speedFluctuationPeriodSec.toFloat(),
                    range = 15f..300f,
                    defaultValue = 60f,
                    unit = "s",
                    presets = listOf("快 30s" to 30f, "常规 60s" to 60f, "长 120s" to 120f, "缓 240s" to 240f),
                    onValue = { vm.setSpeedFluctuationPeriodSec(it.toInt()) },
                )
                if (speedProfile != SpeedProfile.INTERVAL) {
                    SwitchRow(
                        "长距均速守恒",
                        "对波动曲线做调和补偿，确保整段路线的平均速度接近目标值",
                        settings.speedKeepAverage,
                    ) { vm.setSpeedKeepAverage(it) }
                }
            }
            SwitchRow(
                "优先使用 GPX 录制速度",
                "默认关闭以保证目标速度绝对一致；开启后沿用 GPX 分段速度",
                settings.useRecordedRouteSpeed,
            ) { vm.setUseRecordedRouteSpeed(it) }
        }

        // 高级组 2：海拔与坡度（默认折叠 + 实时摘要）
        val elevHint = "${elevationProfileLabel(elevProfile)} · %.0fm · %.0f hPa".format(
            settings.altitudeM,
            SensorPhysics.altitudeToPressureHpa(settings.altitudeM),
        ) + if (settings.gradeSpeedCoupling) " · 坡度调速开" else ""
        CollapsibleSection(
            title = "海拔与坡度",
            hint = elevHint,
            icon = Icons.Default.Terrain,
            initiallyExpanded = false,
        ) {
            Text("本地地形起伏（路线无真实高程时生效）", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ElevationProfile.entries.forEach { ep ->
                    FilterChip(
                        selected = elevProfile == ep,
                        onClick = { vm.setElevationProfile(ep) },
                        label = { Text(elevationProfileLabel(ep)) },
                    )
                }
            }
            SettingSlider(
                title = "基准海拔高度",
                display = "%.0f m".format(settings.altitudeM),
                value = settings.altitudeM.toFloat(),
                range = -500f..9000f,
                defaultValue = 0f,
                unit = "m",
                presets = listOf("0m (平原)" to 0f, "50m" to 50f, "200m" to 200f, "500m" to 500f),
                onValue = { vm.setAltitude(it.toDouble()) },
            )
            SwitchRow(
                "坡度联动调速",
                "上坡自动降速、下坡微幅提速，匹配真实跑步/步行体能消耗",
                settings.gradeSpeedCoupling,
            ) { vm.setGradeSpeedCoupling(it) }
            Text(
                "当前基准气压：%.1f hPa（Hook / Root 模式下气压计 TYPE_PRESSURE 与模拟海拔实时同步；可在「路线」面板点击「获取高程」抓取真实地形海拔）。"
                    .format(SensorPhysics.altitudeToPressureHpa(settings.altitudeM)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp),
            )
        }

        val behaviorTags = buildList {
            if (settings.warmupEnabled) add("热身")
            if (settings.fatigueEnabled) add("疲劳")
            if (settings.cornerSlowdownEnabled) add("弯道")
            if (settings.randomStopsEnabled) add("短停")
        }
        CollapsibleSection(
            title = "真人行为模拟",
            hint = if (behaviorTags.isEmpty()) "未开启（点击可启用热身/弯道/短停）" else behaviorTags.joinToString(" · "),
            icon = Icons.Default.SelfImprovement,
            initiallyExpanded = false,
        ) {
            SwitchRow(
                "热身渐进",
                "起步前段（前 8% 路线）从约 78% 速度平滑提至目标配速",
                settings.warmupEnabled,
            ) { vm.setWarmupEnabled(it) }
            SwitchRow(
                "后程微疲劳掉速",
                "长距离后 35% 进度平滑掉速最多 10%，更接近真实体能曲线",
                settings.fatigueEnabled,
            ) { vm.setFatigueEnabled(it) }
            SwitchRow(
                "弯道圆滑与自动降速",
                "将折线急转角贝塞尔圆滑化，并在拐弯窗口内自然减速",
                settings.cornerSlowdownEnabled,
            ) { vm.setCornerSlowdownEnabled(it) }
            SwitchRow(
                "红绿灯 / 补水短停顿",
                "每 3～7 分钟随机短停 8～22 秒（速度与步频归零、原地微漂）",
                settings.randomStopsEnabled,
            ) { vm.setRandomStopsEnabled(it) }
        }

        val cadenceHint = buildString {
            append(if (settings.stepCadenceSpm == SimConfig.STEP_CADENCE_AUTO) "自动" else "${settings.stepCadenceSpm} 步/分")
            append(if (settings.stepCadenceVariabilityPercent == 0) " · 恒定" else " · ±${settings.stepCadenceVariabilityPercent}%")
            if (settings.engineId == "provider") append(" · 需 Hook/Root")
        }
        CollapsibleSection(
            title = "步频与节拍",
            hint = cadenceHint,
            icon = Icons.Default.DirectionsWalk,
            initiallyExpanded = false,
        ) {
            SettingSlider(
                title = "模拟步频 (步/分)",
                display = if (settings.stepCadenceSpm == SimConfig.STEP_CADENCE_AUTO) "自动"
                    else "${settings.stepCadenceSpm} 步/分",
                value = settings.stepCadenceSpm.toFloat(),
                range = 0f..240f,
                defaultValue = 0f,
                unit = "步/分",
                presets = listOf(
                    "自动" to 0f, "慢走 80" to 80f, "常规 110" to 110f, "跑步 160" to 160f, "冲刺 200" to 200f,
                ),
                onValue = { vm.setStepCadence(it.toInt()) },
            )
            SettingSlider(
                title = "步频浮动幅度",
                display = if (settings.stepCadenceVariabilityPercent == 0) "恒定"
                    else "±${settings.stepCadenceVariabilityPercent}%",
                value = settings.stepCadenceVariabilityPercent.toFloat(),
                range = 0f..30f,
                defaultValue = SimConfig.DEFAULT_STEP_CADENCE_VARIABILITY.toFloat(),
                unit = "%",
                presets = listOf("恒定" to 0f, "轻微 5" to 5f, "自然 8" to 8f, "明显 15" to 15f),
                onValue = { vm.setStepCadenceVariability(it.toInt()) },
            )
            SettingSlider(
                title = "浮动周期",
                display = "${settings.stepCadencePeriodSec} s",
                value = settings.stepCadencePeriodSec.toFloat(),
                range = SimConfig.MIN_STEP_CADENCE_PERIOD_SEC.toFloat()..SimConfig.MAX_STEP_CADENCE_PERIOD_SEC.toFloat(),
                defaultValue = SimConfig.DEFAULT_STEP_CADENCE_PERIOD_SEC.toFloat(),
                unit = "s",
                presets = listOf("快 20" to 20f, "常规 45" to 45f, "慢 90" to 90f),
                onValue = { vm.setStepCadencePeriod(it.toInt()) },
            )
            Text(
                buildString {
                    if (settings.engineId == "provider") {
                        append("当前是标准模式：该模式只写系统模拟位置，不注入传感器，步频不会生效。要模拟步频请切到 Root 模式。\n")
                    }
                    append(
                        if (settings.stepCadenceSpm == SimConfig.STEP_CADENCE_AUTO)
                            "自动：按当前速度推算平均步频（步行约 92 步/分，跑步 160+），静止时不产生步数。"
                        else
                            "固定 ${settings.stepCadenceSpm} 步/分：运动时按此步频驱动计步器与计步事件，静止时不产生步数。",
                    )
                    append(
                        if (settings.stepCadenceVariabilityPercent == 0)
                            "步频恒定，适合需要严格节奏的脚本。"
                        else
                            "步频在平均值附近按 ±${settings.stepCadenceVariabilityPercent}% 自然起伏" +
                                "（${settings.stepCadencePeriodSec} 秒一个回合），计步事件间隔随之变化，看起来像真人走路。",
                    )
                    append("第三方运动 App（小米运动健康等）需要授予“身体活动”权限，并在 Root 模式下把载荷注入它的进程；")
                    append("若它们走 Health Connect/系统健康数据而不是传感器，Geostep Pro 无法改写那部分记录。")
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (settings.engineId == "provider") MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp),
            )
        }

        CollapsibleSection(
            title = "定位与信号",
            hint = "精度 %.0fm · ${settings.satellites} 颗 · ${settings.simIntervalMs}ms".format(settings.gpsAccuracyM),
            icon = Icons.Default.SatelliteAlt,
            initiallyExpanded = false,
        ) {
            SettingSlider(
                title = "水平精度",
                display = "%.0f m".format(settings.gpsAccuracyM),
                value = settings.gpsAccuracyM.toFloat(),
                range = 1f..50f,
                defaultValue = 3f,
                unit = "m",
                presets = listOf("高精度 3m" to 3f, "常规 5m" to 5f, "室内 15m" to 15f),
                onValue = { vm.setAccuracy(it.toDouble()) },
            )
            SettingSlider(
                title = "卫星数量 (GPS/北斗信号)",
                display = "${settings.satellites} 颗",
                value = settings.satellites.toFloat(),
                range = 0f..64f,
                defaultValue = 12f,
                unit = "颗",
                presets = listOf("0颗 (无信号)" to 0f, "12颗 (常规)" to 12f, "24颗 (开阔)" to 24f, "36颗 (强)" to 36f),
                onValue = { vm.setSatellites(it.toInt()) },
            )
            SettingSlider(
                title = "更新间隔",
                display = "${settings.simIntervalMs} ms",
                value = settings.simIntervalMs.toFloat(),
                range = 200f..2000f,
                defaultValue = 1000f,
                unit = "ms",
                presets = listOf("200ms (高频)" to 200f, "500ms" to 500f, "1000ms (标准)" to 1000f),
                onValue = { vm.setInterval(it.toLong()) },
            )
            SwitchRow("同时模拟网络定位", "除 GPS 外，同时更新网络位置", settings.networkProviderToo) { vm.setNetworkProviderToo(it) }
        }

        CollapsibleSection(
            title = "GPS 漂移",
            hint = if (settings.jitterEnabled) "开启 · 半径 %.1fm".format(settings.jitterMeters) else "关闭（点击启用防静止死点漂移）",
            icon = Icons.Default.Moving,
            initiallyExpanded = false,
        ) {
            SwitchRow(
                "小范围随机移动",
                "在设定半径内产生微幅 GPS 坐标浮动，防止静止死坐标被风控",
                settings.jitterEnabled,
            ) { vm.setJitter(it, settings.jitterMeters.coerceAtLeast(1.0)) }
            if (settings.jitterEnabled) SettingSlider(
                title = "漂移半径",
                display = "%.1f m".format(settings.jitterMeters),
                value = settings.jitterMeters.toFloat(),
                range = .5f..50f,
                defaultValue = 2f,
                unit = "m",
                presets = listOf("微幅 1.5m" to 1.5f, "自然 3m" to 3f, "明显 8m" to 8f),
                onValue = { vm.setJitter(true, it.toDouble()) },
            )
        }

        if (settings.engineId == "root") {
            var target by rememberSaveable { mutableStateOf("") }
            val inject by vm.rootInject.collectAsState()
            CollapsibleSection(
                title = "Root 传感器注入",
                hint = "把载荷注入目标 App，让它读到模拟步频与步数",
                icon = Icons.Default.Security,
                initiallyExpanded = false,
            ) {
                Text(
                    "Root 直连默认只接管系统定位。要让步道乐跑、小米运动健康这类 App 读到模拟步频与步数，" +
                        "需要把载荷注入它的进程：先打开目标 App，再填包名注入（应用更新或重启后需重新注入，" +
                        "开始模拟时也会自动补注入已记住的应用）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("小米运动健康" to "com.mi.health", "步道乐跑" to "com.lptiyu.tanke").forEach { (label, pkg) ->
                        AssistChip(onClick = { target = pkg }, label = { Text(label) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("目标 App 包名") },
                        placeholder = { Text("例如 com.mi.health") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Button(onClick = { vm.injectRootSensors(target) }, enabled = target.isNotBlank() && !inject.busy) {
                        Text(if (inject.busy) "注入中…" else "注入")
                    }
                }
                if (inject.message.isNotEmpty()) {
                    Text(
                        inject.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (inject.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp),
                    )
                }
                if (settings.rootInjectedPackages.isNotEmpty()) {
                    Text(
                        "已记住 ${settings.rootInjectedPackages.size} 个应用：点一下重新注入，点右侧 × 移除。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        settings.rootInjectedPackages.sorted().forEach { pkg ->
                            AssistChip(
                                onClick = { vm.injectRootSensors(pkg) },
                                label = { Text(pkg, style = MaterialTheme.typography.labelMedium) },
                                leadingIcon = {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "移除 $pkg",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { vm.forgetRootPackage(pkg) },
                                    )
                                },
                            )
                        }
                    }
                }
                Text(
                    "不知道包名：先用 adb shell pm list packages 找关键词，或在系统「应用信息」里查看。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp),
                )
            }
        }
    }
}

@Composable
internal fun ToolsPanel(vm: HomeViewModel, onPanel: (HomePanel) -> Unit, onCoordinates: () -> Unit, onSettings: () -> Unit, onDiagnostics: () -> Unit, onJoystick: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val modeChecks by vm.modeChecks.collectAsState()
    val currentModeChecks = modeChecks[settings.engineId].orEmpty()
    val modeFailures = currentModeChecks.filter { !it.ok }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
        ToolRow(
            Icons.Default.Security,
            "工作模式 · " + vm.modeLabel(settings.engineId),
            when {
                currentModeChecks.isEmpty() -> "标准 / LSPosed / Root 三选一，可一键检测是否真的可用"
                modeFailures.isEmpty() -> "已就绪：位置" + (if (settings.engineId == "provider") "可模拟（不含步频）" else "与步频都可注入")
                else -> "待处理：" + (modeFailures.first().message ?: modeFailures.first().name)
            },
            onSettings,
        )
        ToolRow(Icons.Default.MyLocation, "坐标定位", "输入或粘贴经纬度（支持高德/百度坐标转换）", onCoordinates)
        ToolRow(Icons.Default.Route, "路线模拟", "沿真实道路规划、保存和回放移动轨迹") { onPanel(HomePanel.ROUTE) }
        ToolRow(Icons.Default.Gamepad, "悬浮摇杆", "在其他应用界面上实时控制移动方向与速度", onJoystick)
        ToolRow(Icons.Default.StarBorder, "常用收藏", "保存常去地点，随时一键直达") { onPanel(HomePanel.FAVORITES) }
        ToolRow(Icons.Default.History, "足迹历史", "查看并快速复用最近模拟过的位置") { onPanel(HomePanel.HISTORY) }
        HorizontalDivider(Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
        ToolRow(Icons.Default.Tune, "模拟参数", "调节移动速度、信号强度、海拔与位置浮动") { onPanel(HomePanel.PARAMS) }
        ToolRow(Icons.Default.Settings, "偏好设置", "运行模式、无痕保护、地图密钥与备份", onSettings)
        ToolRow(Icons.Default.VerifiedUser, "运行状态", "查看服务连接状态与权限配置", onDiagnostics)
    }
}

private fun sourceLabel(source: HistorySource): String = when (source) { HistorySource.MAP_TAP -> "地图选点"; HistorySource.SEARCH -> "搜索"; HistorySource.FAVORITE -> "收藏"; HistorySource.GPX -> "GPX"; HistorySource.MANUAL -> "坐标输入"; HistorySource.ROUTE -> "路线" }
private fun historyTime(time: Long): String = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(time))
private fun routeModeLabel(mode: RouteMode): String = when (mode) { RouteMode.ONCE -> "单程"; RouteMode.LOOP -> "循环"; RouteMode.PING_PONG -> "往返" }
private fun durationLabel(seconds: Double): String = if (seconds >= 3600) "%.1f 小时".format(seconds / 3600) else if (seconds >= 60) "%.0f 分钟".format(seconds / 60) else "%.0f 秒".format(seconds)

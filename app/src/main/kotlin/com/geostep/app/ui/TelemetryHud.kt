package com.geostep.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geostep.app.sim.SimController
import com.geostep.app.ui.theme.LocalTelemetryPalette
import com.geostep.core.data.prefs.AppSettings
import com.geostep.core.model.CheckResult
import com.geostep.core.model.EngineState
import androidx.compose.material.icons.filled.Terrain
import com.geostep.core.model.LatLng
import com.geostep.core.model.MotionPhase
import com.geostep.core.model.MotionPreset
import com.geostep.core.model.SpeedUnit

/**
 * 顶部悬浮搜索栏与状态胶囊。
 */
@Composable
internal fun TopSearchAndStatusBar(
    running: Boolean,
    paused: Boolean,
    settings: AppSettings,
    mapProviderId: String,
    failedCount: Int,
    onOpenTools: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCoordinates: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenMapOptions: () -> Unit,
) {
    val palette = LocalTelemetryPalette.current
    val pulse = rememberInfiniteTransition(label = "statusPulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dotAlpha",
    )
    Surface(
        modifier = Modifier.liquidGlass(RoundedCornerShape(22.dp), shadowElevation = 10f),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onOpenTools) { Icon(Icons.Default.Menu, "功能菜单") }
            Row(
                Modifier.weight(1f).fillMaxHeight().clickable(onClick = onOpenSearch),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "搜索地点、地标或地址",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onOpenCoordinates) {
                Icon(Icons.Default.PinDrop, "输入坐标", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, "偏好设置", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Spacer(Modifier.height(9.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val statusColor = when {
            running && paused -> palette.pausedAmber
            running -> palette.activeGreen
            failedCount > 0 -> palette.pausedAmber
            else -> MaterialTheme.colorScheme.primary
        }
        Surface(
            modifier = Modifier.liquidGlassChip(CircleShape),
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Row(
                Modifier.tapFeedback(scaleDown = 0.96f, onClick = onOpenDiagnostics)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .alpha(if (running && !paused) dotAlpha else 1f)
                        .background(statusColor, CircleShape),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    when {
                        running && paused -> "已暂停"
                        running -> "模拟中"
                        failedCount > 0 -> "待配置 ($failedCount)"
                        else -> "已就绪"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val engineLabel = when (settings.engineId) {
                    "provider" -> "标准"
                    "root" -> "Root"
                    else -> "LSPosed"
                }
                Text(" · $engineLabel", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (settings.compatibilityMode && settings.engineId != "provider") {
                    Text(" · 无痕", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Surface(
            modifier = Modifier.liquidGlassChip(CircleShape),
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Row(
                Modifier.tapFeedback(scaleDown = 0.96f, onClick = onOpenMapOptions)
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Layers, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(5.dp))
                Text(
                    if (mapProviderId == "amap") (if (settings.mapSatellite) "高德卫星" else "高德地图") else "开放地图",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/**
 * 底部运动遥测主控卡：运行态突出实测速度/配速/步频/距离，待机态提供清晰选点与模式启动。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TelemetryControlCard(
    sim: SimController.SimUiState,
    settings: AppSettings,
    selected: LatLng?,
    selectedName: String?,
    failedChecks: List<CheckResult>,
    injectionChecks: List<CheckResult>,
    verifyingInjection: Boolean,
    standbyMode: SimController.Mode,
    routeDraftCount: Int,
    onSelectStandbyMode: (SimController.Mode) -> Unit,
    onCycleSpeedUnit: () -> Unit,
    onNudgeSpeedDirection: (Int) -> Unit,
    onVerifyInjection: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onFixCheck: (CheckResult) -> Unit,
    onOpenParams: () -> Unit,
    onOpenRoute: () -> Unit,
    onOpenFavorite: () -> Unit,
    onOpenCoordinates: () -> Unit,
    onStartFixed: () -> Unit,
    onStartJoystick: () -> Unit,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
    onCopyMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val palette = LocalTelemetryPalette.current
    val running = sim.engineState is EngineState.Running
    val busy = sim.engineState is EngineState.Starting || sim.engineState is EngineState.Stopping
    val speedUnit = SpeedUnit.parse(settings.speedUnit)
    var positionMenuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.liquidGlass(RoundedCornerShape(26.dp), shadowElevation = 14f),
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            if (!running && failedChecks.isNotEmpty()) {
                val firstMissing = failedChecks.first()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 11.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(palette.pausedAmberContainer.copy(alpha = 0.78f))
                        .padding(start = 11.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f).clickable(onClick = onOpenDiagnostics).padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Info, null, Modifier.size(16.dp), tint = palette.pausedAmber)
                        Text(
                            if (failedChecks.size == 1) "还差 1 项准备：${firstMissing.name}"
                            else "还差 ${failedChecks.size} 项准备：${firstMissing.name}",
                            Modifier.weight(1f).padding(horizontal = 8.dp),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = palette.pausedAmber,
                        modifier = Modifier.tapFeedback(scaleDown = 0.94f) { onFixCheck(firstMissing) },
                    ) {
                        Text(
                            "去开启",
                            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }

            if (running && sim.mode != SimController.Mode.FIXED) {
                // 运行中运动遥测视图（路线 / 摇杆）
                val modeTitle = when {
                    sim.paused -> "已暂停移动"
                    sim.mode == SimController.Mode.ROUTE -> "路线 · ${sim.motionPhase.label}"
                    else -> "摇杆 · ${sim.motionPhase.label}"
                }
                val injectionFailed = injectionChecks.any { !it.ok }
                val isStopPhase = sim.paused || sim.motionPhase == MotionPhase.STOP
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = if (isStopPhase) palette.pausedAmberContainer else palette.activeGreenContainer,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(7.dp).background(
                                    if (isStopPhase) palette.pausedAmber else palette.activeGreen,
                                    CircleShape,
                                ),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                modeTitle,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        sim.currentPosition?.let(::coordinates) ?: "",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (injectionFailed) palette.stopRedContainer else palette.metricSurface,
                        modifier = Modifier.tapFeedback(scaleDown = 0.94f, onClick = onVerifyInjection),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (injectionFailed) Icons.Default.Warning else Icons.Default.Verified,
                                null,
                                Modifier.size(13.dp),
                                tint = if (injectionFailed) palette.stopRed else palette.activeGreen,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (verifyingInjection) "校验中" else if (injectionFailed) "待校准" else "已校准",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 核心指标区：大字号速度/配速 + 步频 + 里程/时长
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.weight(1.25f).tapFeedback(scaleDown = 0.97f, onClick = onCycleSpeedUnit),
                        shape = RoundedCornerShape(18.dp),
                        color = palette.metricSurface,
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "实测速度",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "切换单位",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    formatSpeedValue(sim.measuredSpeedMps, speedUnit),
                                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 32.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    speedUnitSuffix(speedUnit),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(bottom = 5.dp),
                                )
                            }
                            Text(
                                "目标 ${formatSpeed(sim.targetSpeedMps, speedUnit)} · 均速 ${formatSpeed(sim.averageSpeedMps, speedUnit)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Column(
                        Modifier.weight(0.95f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TelemetryMiniMetric(
                            icon = Icons.Default.DirectionsRun,
                            label = "步频",
                            value = if (settings.engineId == "provider") "仅 Hook" else "${sim.effectiveCadenceSpm} spm",
                            onClick = onOpenParams,
                        )
                        TelemetryMiniMetric(
                            icon = Icons.Default.Terrain,
                            label = "海拔 · 坡度",
                            value = "${formatAltitude(sim.currentAltitudeM)} · ${formatGrade(sim.currentGradePercent)}",
                            onClick = onOpenParams,
                        )
                        TelemetryMiniMetric(
                            icon = Icons.Default.Speed,
                            label = "里程 · 时长",
                            value = "${distanceLabel(sim.sessionMovedMeters)} · ${formatDuration(sim.sessionMovingSeconds)}",
                            onClick = onOpenDiagnostics,
                        )
                    }
                }

                if (sim.mode == SimController.Mode.ROUTE && sim.routeDistanceM > 0.0) {
                    Spacer(Modifier.height(11.dp))
                    val doneM = sim.routeDistanceM * sim.routeProgress
                    val remainingM = (sim.routeDistanceM - doneM).coerceAtLeast(0.0)
                    val etaSec = if (sim.targetSpeedMps > 0.05) remainingM / sim.targetSpeedMps else 0.0
                    LinearProgressIndicator(
                        progress = { sim.routeProgress.toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                        strokeCap = StrokeCap.Round,
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "${distanceLabel(doneM)} / ${distanceLabel(sim.routeDistanceM)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            if (etaSec > 0.0) "预计剩余 ${formatDuration(etaSec)}" else "已到达终点",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Spacer(Modifier.height(11.dp))

                // 快捷调速 + 暂停 + 停止
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.metricSurface,
                        modifier = Modifier.height(44.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onNudgeSpeedDirection(-1) }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Default.Remove, "减速", Modifier.size(18.dp))
                            }
                            Text(
                                formatSpeed(settings.routeSpeedMps, speedUnit),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable(onClick = onOpenParams).padding(horizontal = 4.dp),
                            )
                            IconButton(onClick = { onNudgeSpeedDirection(1) }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Default.Add, "加速", Modifier.size(18.dp))
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = onPauseResume,
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(if (sim.paused) Icons.Default.PlayArrow else Icons.Default.Pause, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (sim.paused) "继续" else "暂停", maxLines = 1)
                    }
                    Button(
                        onClick = onStop,
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.stopRed,
                            contentColor = Color.White,
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(Icons.Default.Stop, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("停止", maxLines = 1)
                    }
                }
            } else {
                // 待机态 / 定点模拟态
                Row(verticalAlignment = Alignment.Top) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (running) palette.activeGreenContainer else MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Icon(
                            if (running) Icons.Default.Verified else Icons.Default.LocationOn,
                            null,
                            Modifier.padding(11.dp).size(22.dp),
                            tint = if (running) palette.activeGreen else MaterialTheme.colorScheme.primary,
                        )
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(
                            when {
                                running -> "定点模拟中"
                                sim.engineState is EngineState.Starting -> "正在启动…"
                                sim.engineState is EngineState.Stopping -> "正在恢复真实定位…"
                                else -> selectedName ?: if (selected == null) "选择你的模拟位置" else "已选定坐标"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            (if (running) sim.currentPosition else selected)?.let(::coordinates)
                                ?: "轻触地图任意点，或使用上方搜索框",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp),
                            maxLines = 1,
                        )
                        if (selected != null || running) {
                            val presetLabel = MotionPreset.parse(settings.motionPresetId)?.config?.label ?: "自定义"
                            val cadenceLabel = when {
                                settings.engineId == "provider" -> "定位模式"
                                settings.stepCadenceSpm == 0 -> "步频自动"
                                else -> "${settings.stepCadenceSpm} spm"
                            }
                            FlowRow(
                                Modifier.padding(top = 7.dp).clickable(onClick = onOpenParams),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                SummaryTagChip(presetLabel, highlight = true)
                                SummaryTagChip(formatSpeed(settings.routeSpeedMps, speedUnit))
                                SummaryTagChip("精度 %.0fm · %s".format(settings.gpsAccuracyM, cadenceLabel))
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenFavorite,
                        enabled = selected != null || sim.currentPosition != null,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(Icons.Default.StarBorder, "收藏当前位置", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box {
                        IconButton(
                            onClick = { positionMenuOpen = true },
                            enabled = selected != null || (running && sim.currentPosition != null),
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Default.MoreVert, "位置操作", Modifier.size(20.dp))
                        }
                        DropdownMenu(expanded = positionMenuOpen, onDismissRequest = { positionMenuOpen = false }) {
                            val position = if (running) sim.currentPosition else selected
                            DropdownMenuItem(
                                text = { Text("复制位置") },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                onClick = {
                                    positionMenuOpen = false
                                    position?.let { copyPosition(context, selectedName, it); onCopyMessage("位置已复制") }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("分享位置") },
                                leadingIcon = { Icon(Icons.Default.Share, null) },
                                onClick = {
                                    positionMenuOpen = false
                                    position?.let { sharePosition(context, selectedName, it) }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("编辑坐标") },
                                leadingIcon = { Icon(Icons.Default.EditLocationAlt, null) },
                                onClick = { positionMenuOpen = false; onOpenCoordinates() },
                            )
                        }
                    }
                }

                if (sim.engineState is EngineState.Failed) {
                    Text(
                        errorLabel(sim.engineState as EngineState.Failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp).clickable(onClick = onOpenDiagnostics),
                        maxLines = 3,
                    )
                }

                if (!running && sim.engineState !is EngineState.Failed) {
                    Spacer(Modifier.height(11.dp))
                    // 三段模式快速切换
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.metricSurface)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ModeChip("定点", Icons.Default.LocationOn, standbyMode == SimController.Mode.FIXED, Modifier.weight(1f)) {
                            onSelectStandbyMode(SimController.Mode.FIXED)
                        }
                        ModeChip("路线", Icons.Default.Route, standbyMode == SimController.Mode.ROUTE, Modifier.weight(1f)) {
                            onSelectStandbyMode(SimController.Mode.ROUTE)
                        }
                        ModeChip("摇杆", Icons.Default.Gamepad, standbyMode == SimController.Mode.JOYSTICK, Modifier.weight(1f)) {
                            onSelectStandbyMode(SimController.Mode.JOYSTICK)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (running) {
                        Button(
                            onClick = onStop,
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(15.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.stopRed, contentColor = Color.White),
                        ) {
                            Icon(Icons.Default.Stop, null, Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("停止模拟")
                        }
                    } else if (sim.engineState is EngineState.Failed) {
                        Button(
                            onClick = onStop,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(15.dp),
                        ) {
                            Icon(Icons.Default.Stop, null, Modifier.size(19.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("停止并恢复定位")
                        }
                        OutlinedButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier.height(46.dp),
                            shape = RoundedCornerShape(15.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                        ) {
                            Text("诊断")
                        }
                    } else {
                        val needsSetup = failedChecks.isNotEmpty()
                        val canStart = when (standbyMode) {
                            SimController.Mode.ROUTE -> routeDraftCount >= 2 || selected != null
                            else -> selected != null
                        }
                        Button(
                            onClick = {
                                if (standbyMode != SimController.Mode.ROUTE && needsSetup) {
                                    onFixCheck(failedChecks.first())
                                } else when (standbyMode) {
                                    SimController.Mode.FIXED -> onStartFixed()
                                    SimController.Mode.ROUTE -> onOpenRoute()
                                    SimController.Mode.JOYSTICK -> onStartJoystick()
                                }
                            },
                            enabled = (canStart || needsSetup && standbyMode != SimController.Mode.ROUTE) && !busy,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(15.dp),
                        ) {
                            if (busy) CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                            else Icon(
                                if (standbyMode != SimController.Mode.ROUTE && needsSetup) Icons.Default.Verified else Icons.Default.PlayArrow,
                                null,
                                Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    busy -> "处理中…"
                                    standbyMode == SimController.Mode.ROUTE ->
                                        if (routeDraftCount >= 2) "规划与启动路线 ($routeDraftCount 点)" else "规划路线"
                                    needsSetup -> "先开启${failedChecks.first().name}"
                                    standbyMode == SimController.Mode.JOYSTICK -> "启动摇杆模拟"
                                    else -> "开始定点模拟"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenParams,
                            modifier = Modifier.height(46.dp),
                            shape = RoundedCornerShape(15.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                        ) {
                            Icon(Icons.Default.Tune, "参数", Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryTagChip(text: String, highlight: Boolean = false) {
    val palette = LocalTelemetryPalette.current
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f) else palette.metricSurface,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun TelemetryMiniMetric(
    icon: ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    val palette = LocalTelemetryPalette.current
    Surface(
        modifier = Modifier.fillMaxWidth().tapFeedback(scaleDown = 0.96f, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = palette.metricSurface,
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        label = "modeChipBg",
    )
    val contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier.clip(RoundedCornerShape(11.dp)).tapFeedback(scaleDown = 0.96f, onClick = onClick),
        shape = RoundedCornerShape(11.dp),
        color = bg,
        shadowElevation = if (selected) 2.dp else 0.dp,
    ) {
        Row(
            Modifier.padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(15.dp), tint = contentColor)
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = contentColor, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
        }
    }
}

/**
 * 底部四键悬浮导航 Dock。
 */
@Composable
internal fun BottomNavigationDock(onSelectPanel: (HomePanel) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DockItem("路线", Icons.Default.Route, Modifier.weight(1f)) { onSelectPanel(HomePanel.ROUTE) }
        DockItem("参数", Icons.Default.Tune, Modifier.weight(1f)) { onSelectPanel(HomePanel.PARAMS) }
        DockItem("收藏", Icons.Default.BookmarkBorder, Modifier.weight(1f)) { onSelectPanel(HomePanel.FAVORITES) }
        DockItem("工具箱", Icons.Default.Build, Modifier.weight(1f)) { onSelectPanel(HomePanel.TOOLS) }
    }
}

@Composable
private fun DockItem(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.liquidGlassChip(RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            Modifier.tapFeedback(scaleDown = 0.94f, onClick = onClick).padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

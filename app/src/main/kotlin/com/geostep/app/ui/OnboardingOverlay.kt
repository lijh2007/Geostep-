package com.geostep.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.geostep.app.ui.theme.LocalTelemetryPalette
import com.geostep.core.model.CheckResult
import com.geostep.core.model.SpeedProfile
import com.geostep.core.model.SpeedUnit

/**
 * 首次启动 4 步轻量新手引导卡片：
 * 1. 核心能力概览
 * 2. 运行模式选择与权限一键自检
 * 3. 地图选点与路线规划说明
 * 4. 默认速度单位与曲线偏好设置
 */
@Composable
internal fun OnboardingOverlay(
    vm: HomeViewModel,
    onActionCheck: (CheckResult) -> Unit,
    onFinish: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val settings by vm.settings.collectAsState()
    val checks by vm.checks.collectAsState()
    val modeChecks by vm.modeChecks.collectAsState()
    val palette = LocalTelemetryPalette.current

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .liquidGlass(RoundedCornerShape(28.dp), shadowElevation = 18f),
            shape = RoundedCornerShape(28.dp),
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(Modifier.padding(22.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(4) { idx ->
                            Box(
                                Modifier
                                    .height(6.dp)
                                    .width(if (idx == step) 22.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (idx == step) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onFinish, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("跳过", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(Modifier.height(10.dp))

                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn(tween200()) togetherWith fadeOut(tween200()) },
                    label = "onboardingStep",
                ) { current ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (current) {
                            0 -> {
                                Text("欢迎使用 Geostep Pro", style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    "面向联调与跑步/步行拟真的高精度位置、配速与步频工具。三步即可上手：",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OnboardingFeatureRow(
                                    Icons.Default.Speed,
                                    "精确速度与配速控制",
                                    "支持 m/s、km/h 与配速显示，运动感知防漂移算法确保目标应用测速准确。",
                                )
                                OnboardingFeatureRow(
                                    Icons.Default.Route,
                                    "定点 · 路线 · 摇杆",
                                    "支持手动选点、在线道路规划、GPX 轨迹导入与悬浮窗实时摇杆控制。",
                                )
                                OnboardingFeatureRow(
                                    Icons.Default.DirectionsRun,
                                    "自然步频同步",
                                    "在 LSPosed 或 Root 模式下，自动或自定义步频与自然起伏同步注入。",
                                )
                            }
                            1 -> {
                                Text("选择运行模式 & 自检", style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    "根据设备权限选择适合的模式，缺少权限时可直接在此授权：",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                listOf(
                                    Triple("provider", "标准模式（免 Root）", "通过系统模拟位置权限注入坐标与速度，适合快速定位验证"),
                                    Triple("xposed", "LSPosed 模式", "系统级 Hook，同时接管定位、GNSS 与 11 类步频传感器"),
                                    Triple("root", "Root 直连模式", "免框架直连 system_server，支持第三方应用进程传感器注入"),
                                ).forEach { (id, title, desc) ->
                                    val selected = settings.engineId == id
                                    val currentChecks = modeChecks[id].orEmpty()
                                    val ready = currentChecks.isNotEmpty() && blockedReasonOf(id, currentChecks) == null
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .border(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else palette.metricBorder,
                                                shape = RoundedCornerShape(16.dp),
                                            )
                                            .clickable { vm.selectMode(id) },
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else palette.metricSurface,
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    if (ready) "就绪" else "待配置",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (ready) palette.activeGreen else palette.pausedAmber,
                                                )
                                            }
                                            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
                                        }
                                    }
                                }
                                val missing = checks.filter { !it.ok && it.actionKey in listOf("PERMISSION", "DEV_OPTIONS", "OVERLAY") }
                                if (missing.isNotEmpty()) {
                                    missing.take(2).forEach { check ->
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(palette.pausedAmberContainer.copy(alpha = 0.65f))
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Default.Warning, null, Modifier.size(16.dp), tint = palette.pausedAmber)
                                            Text(check.name, Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.labelMedium)
                                            TextButton(onClick = { onActionCheck(check) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                                Text("去开启")
                                            }
                                        }
                                    }
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp), tint = palette.activeGreen)
                                        Spacer(Modifier.width(6.dp))
                                        Text("当前模式环境检查已通过", style = MaterialTheme.typography.labelMedium, color = palette.activeGreen)
                                    }
                                }
                            }
                            2 -> {
                                Text("选点与路线规划", style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    "在地图上轻触即可选点，也可以通过顶部搜索栏查找城市、地标或直接输入经纬度。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OnboardingFeatureRow(
                                    Icons.Default.LocationOn,
                                    "自由选点与收藏",
                                    "长按地图选点并记录历史；常用位置可收藏或导出 GPX。",
                                )
                                OnboardingFeatureRow(
                                    Icons.Default.Route,
                                    "路线编辑与 GPX 导入",
                                    "在「路线」面板点选编辑途经点、调用在线规划或导入已有 GPX 轨迹。",
                                )
                                OutlinedButton(
                                    onClick = { vm.locateRealPosition() },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Icon(Icons.Default.MyLocation, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("定位到当前真实位置")
                                }
                            }
                            else -> {
                                Text("速度与配速偏好", style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    "选择你习惯的速度单位与路线速度曲线，后续随时可在主屏或参数面板切换。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text("默认速度单位", style = MaterialTheme.typography.titleSmall)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        SpeedUnit.MPS to "m/s",
                                        SpeedUnit.KMH to "km/h",
                                        SpeedUnit.PACE to "配速 /km",
                                    ).forEach { (unit, label) ->
                                        val selected = SpeedUnit.parse(settings.speedUnit) == unit
                                        Surface(
                                            modifier = Modifier.weight(1f).clickable { vm.setSpeedUnit(unit) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else palette.metricSurface,
                                        ) {
                                            Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                                Text(
                                                    label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                        }
                                    }
                                }
                                Text("默认速度曲线", style = MaterialTheme.typography.titleSmall)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        Triple(SpeedProfile.CONSTANT, "精准匀速（推荐）", "严格保持设定速度，实测与目标误差极小"),
                                        Triple(SpeedProfile.NATURAL, "自然均速起伏", "±5% 拟人微波动，长期平均速度严格守恒"),
                                        Triple(SpeedProfile.SINE, "起终点缓加减速", "起止端平滑过渡，适合短距模拟"),
                                    ).forEach { (profile, title, desc) ->
                                        val selected = SpeedProfile.parse(settings.speedProfile) == profile
                                        Surface(
                                            modifier = Modifier.fillMaxWidth().clickable { vm.setSpeedProfile(profile) },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else palette.metricSurface,
                                        ) {
                                            Column(Modifier.padding(11.dp)) {
                                                Text(title, style = MaterialTheme.typography.labelLarge, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (step > 0) {
                        OutlinedButton(
                            onClick = { step-- },
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) { Text("上一步") }
                    }
                    Button(
                        onClick = { if (step < 3) step++ else onFinish() },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text(if (step < 3) "下一步" else "开始使用") }
                }
            }
        }
    }
}

@Composable
private fun OnboardingFeatureRow(icon: ImageVector, title: String, subtitle: String) {
    val palette = LocalTelemetryPalette.current
    Surface(shape = RoundedCornerShape(15.dp), color = palette.metricSurface) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(11.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(icon, null, Modifier.padding(9.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * 首次选点轻气泡提示：刚完成引导且尚未选点时显示，可一键关闭。
 */
@Composable
internal fun MapFirstHintPill(onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier.liquidGlassChip(RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Tune, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(7.dp))
            Text(
                "轻触地图任意位置选点，或点击下方「开始模拟」",
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
            )
            IconButton(onClick = onDismiss, Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, "关闭提示", Modifier.size(15.dp))
            }
        }
    }
}

private fun <T> tween200() = androidx.compose.animation.core.tween<T>(200)

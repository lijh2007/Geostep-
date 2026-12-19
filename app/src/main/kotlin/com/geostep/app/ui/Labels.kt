package com.geostep.app.ui

import com.geostep.core.model.ElevationProfile
import com.geostep.core.model.EngineState
import com.geostep.core.model.LatLng
import com.geostep.core.model.PaceFormat
import com.geostep.core.model.SimError
import com.geostep.core.model.SpeedFluctuationMode
import com.geostep.core.model.SpeedProfile
import com.geostep.core.model.SpeedUnit
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 界面文案与数值格式化纯函数。
 */
internal fun coordinates(pos: LatLng): String = "%.6f, %.6f".format(Locale.US, pos.lat, pos.lng)

internal fun distanceLabel(meters: Double): String =
    if (meters >= 1000) "%.2f km".format(Locale.US, meters / 1000) else "%.0f m".format(Locale.US, meters)

internal fun errorLabel(failed: EngineState.Failed): String = when (failed.reason) {
    SimError.MOCK_APPOP_DENIED -> "请在开发者选项中将 Geostep Pro 设为模拟位置应用"
    SimError.PERMISSION_DENIED -> "定位权限未开启，点击查看设置"
    SimError.MODULE_UNREACHABLE -> "LSPosed 模块未生效：启用模块、勾选系统框架与目标应用后重启"
    SimError.ACK_TIMEOUT -> "引擎响应超时，请查看诊断后重试"
    else -> failed.detail ?: "模拟启动失败，请查看诊断后重试"
}

/** 仅格式化速度数值（用于大字号遥测 HUD）。 */
internal fun formatSpeedValue(mps: Double, unit: SpeedUnit): String {
    val safe = if (mps.isFinite() && mps > 0.0) mps else 0.0
    return when (unit) {
        SpeedUnit.MPS -> "%.2f".format(Locale.US, safe)
        SpeedUnit.KMH -> "%.1f".format(Locale.US, PaceFormat.mpsToKmh(safe))
        SpeedUnit.PACE -> PaceFormat.mpsToSecPerKm(safe)?.let(PaceFormat::formatSecPerKm) ?: "--'--\""
    }
}

/** 速度单位后缀。 */
internal fun speedUnitSuffix(unit: SpeedUnit): String = when (unit) {
    SpeedUnit.MPS -> "m/s"
    SpeedUnit.KMH -> "km/h"
    SpeedUnit.PACE -> "/km"
}

/** 完整格式化速度文本（含单位）。 */
internal fun formatSpeed(mps: Double, unit: SpeedUnit): String =
    "${formatSpeedValue(mps, unit)} ${speedUnitSuffix(unit)}"

/** 点击循环切换速度显示单位。 */
internal fun nextSpeedUnit(unit: SpeedUnit): SpeedUnit = when (unit) {
    SpeedUnit.MPS -> SpeedUnit.KMH
    SpeedUnit.KMH -> SpeedUnit.PACE
    SpeedUnit.PACE -> SpeedUnit.MPS
}

/** 格式化时长（mm:ss 或 h:mm:ss）。 */
internal fun formatDuration(seconds: Double): String {
    val total = if (seconds.isFinite() && seconds > 0.0) seconds.roundToInt() else 0
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(Locale.US, h, m, s)
    else "%02d:%02d".format(Locale.US, m, s)
}

internal fun speedProfileLabel(profile: SpeedProfile): String = when (profile) {
    SpeedProfile.CONSTANT -> "精准匀速"
    SpeedProfile.NATURAL -> "自然均速"
    SpeedProfile.RANDOM_WALK -> "随机游走"
    SpeedProfile.INTERVAL -> "间歇交替"
    SpeedProfile.SINE -> "缓启停"
}

internal fun elevationProfileLabel(profile: ElevationProfile): String = when (profile) {
    ElevationProfile.FLAT -> "平坦"
    ElevationProfile.GENTLE -> "缓坡"
    ElevationProfile.HILLY -> "丘陵"
}

internal fun fluctuationModeLabel(mode: SpeedFluctuationMode): String = when (mode) {
    SpeedFluctuationMode.PERCENT -> "±百分比"
    SpeedFluctuationMode.RANGE -> "速度区间"
}

internal fun formatAltitude(meters: Double): String =
    if (meters.isFinite()) "%.0f m".format(Locale.US, meters) else "0 m"

internal fun formatGrade(gradePercent: Double): String {
    if (!gradePercent.isFinite() || kotlin.math.abs(gradePercent) < 0.3) return "0.0%"
    val sign = if (gradePercent > 0) "+" else ""
    return "%s%.1f%%".format(Locale.US, sign, gradePercent)
}

/** 按当前单位计算一次快捷加减按钮对应的新速度（m/s）。 */
internal fun stepSpeedByUnit(currentMps: Double, unit: SpeedUnit, direction: Int): Double {
    val dir = if (direction >= 0) 1 else -1
    val next = when (unit) {
        SpeedUnit.MPS -> currentMps + dir * 0.2
        SpeedUnit.KMH -> PaceFormat.kmhToMps(PaceFormat.mpsToKmh(currentMps) + dir * 0.5)
        SpeedUnit.PACE -> {
            val sec = PaceFormat.mpsToSecPerKm(currentMps) ?: 360.0
            // 加速 = 配速秒数减少 10 秒，减速 = 配速秒数增加 10 秒
            PaceFormat.secPerKmToMps((sec - dir * 10.0).coerceIn(PaceFormat.MIN_INPUT_SEC_PER_KM, PaceFormat.MAX_INPUT_SEC_PER_KM))
        }
    }
    return ParameterLimits.routeSpeed(next)
}

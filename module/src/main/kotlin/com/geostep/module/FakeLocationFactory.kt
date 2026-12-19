package com.geostep.module

import android.location.Location
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import com.geostep.core.model.MotionExtrapolator
import com.geostep.core.model.SensorPhysics

/**
 * 假 Location 工厂。字段填法对齐 docs/08 §5 与 HLocation 的实测表（docs/03 §3）：
 * lat/lng/alt/accuracy/speed/bearing 来自配置快照；
 * time=currentTimeMillis、elapsedRealtimeNanos=SystemClock（单调）；
 * extras 写 satellites。
 *
 * Output format is explicit in the session configuration. The default preserves
 * Android's mock flag; optional compatibility testing changes only generated fixes.
 */
object FakeLocationFactory {

    fun create(provider: String, cfg: ModuleConfig): Location {
        val loc = Location(provider)
        fill(loc, cfg)
        return loc
    }

    /** 以真实 Location 为模板（保留 provider 等上下文），覆盖位置字段。 */
    /** 客户端模式（Root 注入 / LSPosed）没有 ModuleConfig，用进程内镜像直接造 Location。 */
    internal fun create(provider: String, state: ScopeState): Location {
        val loc = Location(provider)
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        val nowElapsedMs = nowNanos / 1_000_000L
        val deltaMs = if (state.elapsedMs > 0L) (nowElapsedMs - state.elapsedMs).coerceAtLeast(0L) else 0L
        val (projLat, projLng) = MotionExtrapolator.projectLatLng(
            state.lat, state.lng, state.speed.toDouble(), state.bearing, deltaMs,
            MotionExtrapolator.DEFAULT_MAX_EXTRAPOLATE_MS,
        )
        val dyn = SensorPhysics.dynamicAccuracy(
            baseAccuracyM = 3.5f,
            satellites = state.satellites,
            speedMps = state.speed,
            nowMs = nowElapsedMs,
        )
        loc.latitude = projLat
        loc.longitude = projLng
        loc.altitude = state.altitude
        loc.accuracy = dyn.horizontalM
        loc.speed = state.speed
        loc.bearing = state.bearing
        loc.verticalAccuracyMeters = dyn.verticalM
        loc.speedAccuracyMetersPerSecond = dyn.speedMps
        loc.bearingAccuracyDegrees = dyn.bearingDeg
        loc.time = System.currentTimeMillis()
        loc.elapsedRealtimeNanos = nowNanos
        loc.setExtras(Bundle().apply { putInt("satellites", state.satellites) })
        markMock(loc, !state.hideMock)
        return loc
    }

    fun fromReal(real: Location, cfg: ModuleConfig): Location {
        val loc = Location(real)
        fill(loc, cfg)
        return loc
    }

    private fun fill(loc: Location, cfg: ModuleConfig) {
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        val nowElapsedMs = nowNanos / 1_000_000L
        val deltaMs = if (cfg.fixElapsedMs > 0L) (nowElapsedMs - cfg.fixElapsedMs).coerceAtLeast(0L) else 0L
        val maxDeltaMs = (cfg.reportIntervalMs * 1.5).toLong().coerceIn(600L, MotionExtrapolator.DEFAULT_MAX_EXTRAPOLATE_MS)
        val (projLat, projLng) = MotionExtrapolator.projectLatLng(
            cfg.lat, cfg.lng, cfg.speedMps.toDouble(), cfg.bearingDeg, deltaMs, maxDeltaMs,
        )
        val dyn = SensorPhysics.dynamicAccuracy(
            baseAccuracyM = cfg.accuracyM,
            satellites = cfg.satellites,
            speedMps = cfg.speedMps,
            nowMs = nowElapsedMs,
        )
        loc.latitude = projLat
        loc.longitude = projLng
        loc.altitude = cfg.altitude
        loc.accuracy = dyn.horizontalM
        loc.speed = cfg.speedMps
        loc.bearing = cfg.bearingDeg
        loc.verticalAccuracyMeters = dyn.verticalM
        loc.speedAccuracyMetersPerSecond = dyn.speedMps
        loc.bearingAccuracyDegrees = dyn.bearingDeg
        loc.time = System.currentTimeMillis()
        loc.elapsedRealtimeNanos = nowNanos
        loc.setExtras(Bundle().apply { putInt("satellites", cfg.satellites) })
        markMock(loc, cfg.reportMock)
    }

    /** API 31+ setMock; older systems use their equivalent flag setter. */
    private fun markMock(loc: Location, marked: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                loc.setMock(marked)
            } else {
                val m = Location::class.java.getMethod("setIsFromMockProvider", Boolean::class.javaPrimitiveType)
                m.invoke(loc, marked)
            }
        } catch (t: Throwable) {
            // 标记失败不致命：位置仍然发出（字段本身已完整）
            ModuleLog.w("markMock failed", t)
        }
    }
}

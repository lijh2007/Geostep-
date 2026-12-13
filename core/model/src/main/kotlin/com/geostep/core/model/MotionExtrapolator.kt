package com.geostep.core.model

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 共享运动外推工具。
 *
 * 用于模块侧在两次控制面同步之间根据基准时间锚点与速度/航向进行航位推算，
 * 避免同一坐标被重复盖上新时间戳导致目标应用测速归零或跳变。
 */
object MotionExtrapolator {

    /** 默认最大外推时长（秒），防止控制面断连后坐标无限漂移。 */
    const val DEFAULT_MAX_EXTRAPOLATE_SEC = 2.5

    /** 默认最大外推时长（毫秒）。 */
    const val DEFAULT_MAX_EXTRAPOLATE_MS = 2_500L

    /**
     * 按给定速度、方位角和经过时间从 [origin] 外推目标位置。
     */
    fun project(
        origin: LatLng,
        speedMps: Double,
        bearingDeg: Float,
        deltaSeconds: Double,
        maxDeltaSeconds: Double = DEFAULT_MAX_EXTRAPOLATE_SEC,
    ): LatLng {
        if (!speedMps.isFinite() || !deltaSeconds.isFinite() || !bearingDeg.isFinite()) return origin
        if (speedMps <= 0.01 || deltaSeconds <= 0.0 || maxDeltaSeconds <= 0.0) return origin
        val dt = deltaSeconds.coerceIn(0.0, maxDeltaSeconds)
        return origin.destination(bearingDeg.toDouble(), speedMps * dt)
    }

    /**
     * 轻量经纬度外推，供模块侧在热路径直接计算新坐标。
     */
    fun projectLatLng(
        lat: Double,
        lng: Double,
        speedMps: Double,
        bearingDeg: Float,
        deltaMs: Long,
        maxDeltaMs: Long = DEFAULT_MAX_EXTRAPOLATE_MS,
    ): Pair<Double, Double> {
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return lat to lng
        if (!speedMps.isFinite() || !bearingDeg.isFinite()) return lat to lng
        if (speedMps <= 0.01 || deltaMs <= 0L || maxDeltaMs <= 0L) return lat to lng

        val dtSec = deltaMs.coerceIn(0L, maxDeltaMs) / 1000.0
        val distanceMeters = speedMps * dtSec
        if (distanceMeters <= 0.0) return lat to lng

        val d = distanceMeters / LatLng.EARTH_RADIUS_M
        val br = Math.toRadians(bearingDeg.toDouble())
        val lat1 = Math.toRadians(lat)
        val lng1 = Math.toRadians(lng)
        val lat2 = kotlin.math.asin(
            sin(lat1) * cos(d) + cos(lat1) * sin(d) * cos(br),
        )
        val lng2 = lng1 + atan2(
            sin(br) * sin(d) * cos(lat1),
            cos(d) - sin(lat1) * sin(lat2),
        )
        return LatLng.normalizeLat(Math.toDegrees(lat2)) to LatLng.normalizeLng(Math.toDegrees(lng2))
    }
}

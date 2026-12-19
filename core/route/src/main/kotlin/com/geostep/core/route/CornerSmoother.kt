package com.geostep.core.route

import com.geostep.core.model.LatLng
import com.geostep.core.model.RoutePoint
import kotlin.math.abs

/**
 * 路线弯道圆角平滑与转角降速工具。
 *
 * 将折线急转角用二次贝塞尔短弧过渡，避免 GPS 轨迹出现不真实的 90° 硬折点；
 * 同时在拐角前后窗口内输出自然的降速系数。
 */
object CornerSmoother {

    data class SmoothedRoute(
        val points: List<LatLng>,
        val details: List<RoutePoint>,
    )

    /**
     * 对折线拐角进行圆角平滑。仅在转角 >= 18° 时插值，保留首尾端点与原有海拔/速度。
     */
    fun smooth(
        points: List<LatLng>,
        details: List<RoutePoint> = emptyList(),
        cornerRadiusM: Double = 8.0,
        arcSteps: Int = 3,
    ): SmoothedRoute {
        if (points.size < 3 || cornerRadiusM <= 0.5 || arcSteps < 1) {
            return SmoothedRoute(points, details)
        }
        val hasDetails = details.size == points.size
        val outPts = ArrayList<LatLng>(points.size * 2)
        val outDetails = ArrayList<RoutePoint>(points.size * 2)

        outPts += points.first()
        if (hasDetails) outDetails += details.first()

        for (i in 1 until points.lastIndex) {
            val prev = points[i - 1]
            val curr = points[i]
            val next = points[i + 1]
            val dIn = prev.distanceTo(curr)
            val dOut = curr.distanceTo(next)
            val turnDeg = abs(angleDeltaDeg(prev.bearingTo(curr), curr.bearingTo(next)))

            if (dIn < 4.0 || dOut < 4.0 || turnDeg < 18.0) {
                outPts += curr
                if (hasDetails) outDetails += details[i]
                continue
            }

            // 切线退距不超过相邻任一段的 35%，防止短线段重叠或自交
            val trim = minOf(cornerRadiusM, dIn * 0.35, dOut * 0.35)
            val entryBearing = curr.bearingTo(prev).toDouble()
            val exitBearing = curr.bearingTo(next).toDouble()
            val entry = curr.destination(entryBearing, trim)
            val exit = curr.destination(exitBearing, trim)

            val prevDetail = if (hasDetails) details[i - 1] else null
            val currDetail = if (hasDetails) details[i] else null
            val nextDetail = if (hasDetails) details[i + 1] else null

            for (step in 0..arcSteps) {
                val t = step.toDouble() / arcSteps
                val omt = 1.0 - t
                // 二次贝塞尔曲线：B(t) = (1-t)² entry + 2(1-t)t curr + t² exit
                val lat = omt * omt * entry.lat + 2.0 * omt * t * curr.lat + t * t * exit.lat
                val lng = omt * omt * entry.lng + 2.0 * omt * t * curr.lng + t * t * exit.lng
                outPts += LatLng(LatLng.normalizeLat(lat), LatLng.normalizeLng(lng))
                if (hasDetails && currDetail != null) {
                    val alt = interpolateNullable(
                        if (t < 0.5) prevDetail?.altitude else currDetail.altitude,
                        if (t < 0.5) currDetail.altitude else nextDetail?.altitude,
                        if (t < 0.5) 1.0 - (0.5 - t) * (trim / dIn) else t * (trim / dOut),
                    ) ?: currDetail.altitude
                    outDetails += currDetail.copy(lat = lat, lng = lng, altitude = alt)
                }
            }
        }

        outPts += points.last()
        if (hasDetails) outDetails += details.last()
        return SmoothedRoute(outPts, if (hasDetails) outDetails else emptyList())
    }

    /**
     * 计算指定进度处因前方/当前弯道带来的降速系数（直道 1.0，急转弯最低 0.62）。
     */
    fun slowdownFactor(
        cumulativeDistances: DoubleArray,
        segmentBearings: FloatArray,
        progressMeters: Double,
        windowMeters: Double = 14.0,
    ): Double {
        if (segmentBearings.size < 2 || cumulativeDistances.size < 3) return 1.0
        val total = cumulativeDistances.last()
        if (total <= 1.0) return 1.0
        val p0 = (progressMeters - windowMeters * 0.6).coerceIn(0.0, total)
        val p1 = (progressMeters + windowMeters * 0.8).coerceIn(0.0, total)
        val i0 = segIdx(cumulativeDistances, p0)
        val i1 = segIdx(cumulativeDistances, p1)
        if (i0 == i1) return 1.0

        var maxTurn = 0.0
        for (i in i0 until i1) {
            val turn = abs(angleDeltaDeg(segmentBearings[i], segmentBearings[i + 1]))
            if (turn > maxTurn) maxTurn = turn
        }
        if (maxTurn < 20.0) return 1.0
        val excess = ((maxTurn - 20.0) / 100.0).coerceIn(0.0, 1.0)
        return (1.0 - excess * 0.38).coerceIn(0.62, 1.0)
    }

    /** 归一化方位角差值到 [-180, 180]。 */
    fun angleDeltaDeg(fromDeg: Float, toDeg: Float): Double =
        (((toDeg - fromDeg + 540.0) % 360.0) - 180.0)

    private fun segIdx(cumulative: DoubleArray, progress: Double): Int {
        val found = cumulative.binarySearch(progress)
        return (if (found >= 0) found else -found - 2).coerceIn(0, (cumulative.size - 2).coerceAtLeast(0))
    }

    private fun interpolateNullable(a: Double?, b: Double?, t: Double): Double? = when {
        a != null && b != null -> a + (b - a) * t.coerceIn(0.0, 1.0)
        a != null -> a
        else -> b
    }
}

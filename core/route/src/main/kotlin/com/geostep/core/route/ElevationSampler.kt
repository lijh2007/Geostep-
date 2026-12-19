package com.geostep.core.route

import com.geostep.core.model.ElevationProfile
import com.geostep.core.model.RoutePoint
import com.geostep.core.model.SensorPhysics
import kotlin.math.PI
import kotlin.math.sin

/**
 * 路线海拔采样与坡度调速模型：
 * - 若路线点包含真实海拔（GPX 导入或在线高程 API 获取），优先按距离线性插值；
 * - 若无海拔数据，则根据 [ElevationProfile] 确定性合成自然起伏地形；
 * - 根据局地坡度计算符合跑步/步行生物力学的调速系数（上坡降速、下坡微提速）。
 */
class ElevationSampler(
    private val details: List<RoutePoint>,
    private val cumulativeDistances: DoubleArray,
    private val baseAltitudeM: Double,
    private val profile: ElevationProfile,
) {
    /** 路线是否自带真实高程数据。 */
    val hasExplicitElevation: Boolean =
        details.size >= 2 &&
            details.size == cumulativeDistances.size &&
            details.any { it.altitude != null && it.altitude!!.isFinite() }

    /** 指定进度处的平滑海拔（米），叠加极细微传感器噪声。 */
    fun altitudeAt(progressMeters: Double, nowMs: Long = 0L): Double {
        val raw = rawAltitudeAt(progressMeters)
        return raw + SensorPhysics.altitudeMicroNoise(nowMs)
    }

    /** 指定进度处的几何海拔（米，不含噪声，用于坡度差分）。 */
    fun rawAltitudeAt(progressMeters: Double): Double {
        if (hasExplicitElevation) {
            val i = segmentIndex(progressMeters)
            val a = details.getOrNull(i)?.altitude ?: baseAltitudeM
            val b = details.getOrNull(i + 1)?.altitude ?: a
            val start = cumulativeDistances.getOrElse(i) { 0.0 }
            val end = cumulativeDistances.getOrElse(i + 1) { start }
            val len = end - start
            val t = if (len > 0.0) ((progressMeters - start) / len).coerceIn(0.0, 1.0) else 0.0
            return a + (b - a) * t
        }
        return syntheticAltitudeAt(progressMeters)
    }

    /**
     * 指定进度处的坡度（Δh / Δs，如 +0.05 表示 +5% 上坡，-0.04 表示 -4% 下坡）。
     * 采用 ±6m 中心差分平滑，避免单点高程噪声引起速度抽搐。
     */
    fun gradeAt(progressMeters: Double, windowMeters: Double = 6.0): Double {
        val total = cumulativeDistances.lastOrNull() ?: 0.0
        if (total < 4.0) return 0.0
        val w = windowMeters.coerceIn(2.0, 20.0)
        val p0 = (progressMeters - w).coerceIn(0.0, total)
        val p1 = (progressMeters + w).coerceIn(0.0, total)
        val ds = p1 - p0
        if (ds < 1.0) return 0.0
        return ((rawAltitudeAt(p1) - rawAltitudeAt(p0)) / ds).coerceIn(-0.25, 0.25)
    }

    /** 累计爬升估算（米），采用 0.5m 死区滤除微小抖动。 */
    fun totalAscentMeters(sampleStepM: Double = 10.0): Double {
        val total = cumulativeDistances.lastOrNull() ?: 0.0
        if (total <= 1.0) return 0.0
        val step = sampleStepM.coerceIn(5.0, 50.0)
        var ascent = 0.0
        var lastAlt = rawAltitudeAt(0.0)
        var d = step
        while (d <= total) {
            val cur = rawAltitudeAt(d)
            val diff = cur - lastAlt
            if (diff > 0.5) {
                ascent += diff
                lastAlt = cur
            } else if (diff < -0.5) {
                lastAlt = cur
            }
            d += step
        }
        return ascent
    }

    private fun syntheticAltitudeAt(progressMeters: Double): Double {
        val p = progressMeters.coerceAtLeast(0.0)
        val delta = when (profile) {
            ElevationProfile.FLAT -> 0.45 * sin(2.0 * PI * p / 260.0) + 0.2 * sin(2.0 * PI * p / 113.0 + 0.8)
            ElevationProfile.GENTLE -> 5.5 * sin(2.0 * PI * p / 480.0) +
                2.4 * sin(2.0 * PI * p / 211.0 + 1.2) +
                0.8 * sin(2.0 * PI * p / 89.0 + 0.4)
            ElevationProfile.HILLY -> 16.0 * sin(2.0 * PI * p / 620.0) +
                7.0 * sin(2.0 * PI * p / 257.0 + 0.9) +
                2.8 * sin(2.0 * PI * p / 107.0 + 1.9)
        }
        return (baseAltitudeM + delta).coerceIn(-500.0, 9000.0)
    }

    private fun segmentIndex(progress: Double): Int {
        val found = cumulativeDistances.binarySearch(progress)
        return (if (found >= 0) found else -found - 2)
            .coerceIn(0, (cumulativeDistances.size - 2).coerceAtLeast(0))
    }

    companion object {
        /**
         * 坡度对跑/走速度的影响系数：
         * - 上坡：每 +1% 坡度减速约 3.2%；
         * - 下坡：每 -1% 坡度加速约 1.8%（坡太陡时受膝盖制动控制不再无限加速）。
         */
        fun gradeSpeedFactor(grade: Double): Double {
            if (!grade.isFinite()) return 1.0
            val clamped = grade.coerceIn(-0.18, 0.18)
            val factor = if (clamped >= 0.0) {
                1.0 - clamped * 3.2
            } else {
                1.0 + (-clamped) * 1.8
            }
            return factor.coerceIn(0.62, 1.20)
        }

        /** 根据地形或 GPX 坡度判断上/下坡提示阈值（±2.5%）。 */
        const val GRADE_PHASE_THRESHOLD = 0.025
    }
}

package com.geostep.core.route

import kotlin.math.PI
import kotlin.math.sin

/**
 * 速度曲线（docs/08 §6：匀速 / 均速自然起伏 / 正弦加减速）。
 */
object SpeedCurves {

    /** 匀速。 */
    fun constant(mps: Double): (Double) -> Double = { mps }

    /**
     * 均速自然起伏：在目标均速附近做双谐波平滑波动（默认 ±5%），
     * 并通过一阶谐波补偿因子保证长距离上的时间平均速度严格等于 [targetMps]。
     */
    fun naturalCruise(
        targetMps: Double,
        variabilityRatio: Double = 0.05,
        cycleMeters: Double = 180.0,
    ): (Double) -> Double {
        require(targetMps.isFinite() && targetMps >= 0.0) { "target speed must be finite and >= 0" }
        require(variabilityRatio.isFinite() && variabilityRatio in 0.0..0.3) {
            "variabilityRatio must be in 0.0..0.3"
        }
        require(cycleMeters.isFinite() && cycleMeters > 0.0) { "cycleMeters must be > 0" }
        if (targetMps == 0.0 || variabilityRatio == 0.0) return constant(targetMps)
        // 调和均值补偿：1 / mean(1 / (1 + a*sin)) ≈ 1 + 0.5 * a_eff^2
        val effectiveAmp = variabilityRatio * 0.72
        val compensation = 1.0 + 0.5 * effectiveAmp * effectiveAmp
        return { progress ->
            val phase = 2.0 * PI * (progress / cycleMeters)
            val wave = 0.72 * sin(phase) + 0.28 * sin(2.0 * phase + 0.9)
            (targetMps * compensation * (1.0 + variabilityRatio * wave)).coerceAtLeast(0.05)
        }
    }

    /**
     * 正弦加减速：在路线两端 [rampMeters] 范围内从 0 平滑升到巡航速度。
     * progressMeters 为正向进度。
     */
    fun sine(mps: Double, rampMeters: Double, totalDistance: Double): (Double) -> Double {
        require(mps.isFinite() && mps >= 0.0) { "speed must be finite and >= 0" }
        require(rampMeters.isFinite() && rampMeters >= 0.0) { "ramp must be finite and >= 0" }
        require(totalDistance.isFinite() && totalDistance >= 0.0)
        return { progress ->
            val factor = if (rampMeters == 0.0) {
                1.0
            } else if (totalDistance <= rampMeters * 2) {
                // 路线太短：整体按半正弦走
                val t = if (totalDistance == 0.0) 0.0 else progress / totalDistance
                sin(t * Math.PI).coerceAtLeast(0.0)
            } else {
                val up = (progress / rampMeters).coerceIn(0.0, 1.0)
                val down = ((totalDistance - progress) / rampMeters).coerceIn(0.0, 1.0)
                sin(up * Math.PI / 2) * sin(down * Math.PI / 2)
            }
            // A distance-based curve cannot leave an endpoint at exactly zero speed.
            // Keep a low rolling speed; ONCE completion supplies the final zero.
            mps * factor.coerceIn(0.08, 1.0)
        }
    }
}

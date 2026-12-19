package com.geostep.core.route

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 速度曲线集合（匀速 / 自然起伏 / 随机游走 / 间歇交替 / 正弦加减速）。
 * 支持 ±百分比与直接指定最低～最高区间两种定义方式，以及长距时间均速守恒补偿。
 */
object SpeedCurves {

    /** 匀速。 */
    fun constant(mps: Double): (Double) -> Double = { mps }

    /**
     * 均速自然起伏：在目标均速附近做双谐波平滑波动（支持 0..40%），
     * 可选一阶谐波补偿因子保证长距离上的时间平均速度接近 [targetMps]。
     */
    fun naturalCruise(
        targetMps: Double,
        variabilityRatio: Double = 0.05,
        cycleMeters: Double = 180.0,
        keepAverage: Boolean = true,
    ): (Double) -> Double {
        require(targetMps.isFinite() && targetMps >= 0.0) { "target speed must be finite and >= 0" }
        require(variabilityRatio.isFinite() && variabilityRatio in 0.0..0.4) {
            "variabilityRatio must be in 0.0..0.4"
        }
        require(cycleMeters.isFinite() && cycleMeters > 0.0) { "cycleMeters must be > 0" }
        if (targetMps == 0.0 || variabilityRatio == 0.0) return constant(targetMps)
        val effectiveAmp = variabilityRatio * 0.72
        val compensation = if (keepAverage) 1.0 + 0.5 * effectiveAmp * effectiveAmp else 1.0
        return { progress ->
            val phase = 2.0 * PI * (progress / cycleMeters)
            val wave = 0.72 * sin(phase) + 0.28 * sin(2.0 * phase + 0.9)
            (targetMps * compensation * (1.0 + variabilityRatio * wave)).coerceAtLeast(0.05)
        }
    }

    /** 基于最低～最高区间生成的自然双谐波曲线。 */
    fun naturalRange(
        minMps: Double,
        maxMps: Double,
        cycleMeters: Double = 180.0,
        keepAverage: Boolean = true,
    ): (Double) -> Double {
        val lo = minOf(minMps, maxMps).coerceAtLeast(0.05)
        val hi = maxOf(minMps, maxMps).coerceAtLeast(lo)
        val mid = 0.5 * (lo + hi)
        val half = 0.5 * (hi - lo)
        if (half < 1e-6) return constant(mid)
        val ratio = (half / mid).coerceIn(0.0, 0.4)
        val effectiveAmp = ratio * 0.72
        val compensation = if (keepAverage) 1.0 + 0.5 * effectiveAmp * effectiveAmp else 1.0
        return { progress ->
            val phase = 2.0 * PI * (progress / cycleMeters.coerceAtLeast(10.0))
            val wave = (0.72 * sin(phase) + 0.28 * sin(2.0 * phase + 0.9)).coerceIn(-1.0, 1.0)
            (mid * compensation + half * wave).coerceIn(lo, hi)
        }
    }

    /**
     * 非周期平滑随机游走曲线：用 4 个不可公度频率的正弦叠加模拟真人持续漂移的配速，
     * 既平滑可导（利于 RK2 子步积分），又在几公里内没有明显重复节拍。
     */
    fun randomWalk(
        targetMps: Double,
        variabilityRatio: Double = 0.10,
        cycleMeters: Double = 160.0,
        keepAverage: Boolean = true,
        phaseSeed: Double = 0.37,
    ): (Double) -> Double {
        require(targetMps.isFinite() && targetMps >= 0.0) { "target speed must be finite and >= 0" }
        require(variabilityRatio.isFinite() && variabilityRatio in 0.0..0.4) {
            "variabilityRatio must be in 0.0..0.4"
        }
        require(cycleMeters.isFinite() && cycleMeters > 0.0) { "cycleMeters must be > 0" }
        if (targetMps == 0.0 || variabilityRatio == 0.0) return constant(targetMps)
        val effectiveAmp = variabilityRatio * 0.62
        val compensation = if (keepAverage) 1.0 + 0.5 * effectiveAmp * effectiveAmp else 1.0
        val lo = (targetMps * (1.0 - variabilityRatio)).coerceAtLeast(0.05)
        val hi = (targetMps * (1.0 + variabilityRatio)).coerceAtLeast(lo)
        return { progress ->
            val w = pseudoWalkWave(progress, cycleMeters, phaseSeed)
            (targetMps * compensation * (1.0 + variabilityRatio * w)).coerceIn(lo, hi)
        }
    }

    /** 基于最低～最高区间的非周期随机游走曲线。 */
    fun randomWalkRange(
        minMps: Double,
        maxMps: Double,
        cycleMeters: Double = 160.0,
        keepAverage: Boolean = true,
        phaseSeed: Double = 0.37,
    ): (Double) -> Double {
        val lo = minOf(minMps, maxMps).coerceAtLeast(0.05)
        val hi = maxOf(minMps, maxMps).coerceAtLeast(lo)
        val mid = 0.5 * (lo + hi)
        val half = 0.5 * (hi - lo)
        if (half < 1e-6) return constant(mid)
        val ratio = (half / mid).coerceIn(0.0, 0.4)
        val effectiveAmp = ratio * 0.62
        val compensation = if (keepAverage) 1.0 + 0.5 * effectiveAmp * effectiveAmp else 1.0
        val period = cycleMeters.coerceAtLeast(10.0)
        return { progress ->
            val w = pseudoWalkWave(progress, period, phaseSeed)
            (mid * compensation + half * w).coerceIn(lo, hi)
        }
    }

    /**
     * 平滑间歇跑曲线：在 [lowMps]（恢复）与 [highMps]（冲刺）之间以柔和边缘循环切换。
     */
    fun intervalCruise(
        lowMps: Double,
        highMps: Double,
        cycleMeters: Double = 240.0,
        dutyRatio: Double = 0.38,
    ): (Double) -> Double {
        val lo = minOf(lowMps, highMps).coerceAtLeast(0.05)
        val hi = maxOf(lowMps, highMps).coerceAtLeast(lo)
        if (hi - lo < 1e-6) return constant(hi)
        val period = cycleMeters.coerceAtLeast(30.0)
        val duty = dutyRatio.coerceIn(0.15, 0.75)
        return { progress ->
            val u = ((progress / period) % 1.0 + 1.0) % 1.0
            val edge = 0.08
            val blend = when {
                u < edge -> 0.5 - 0.5 * cos(PI * (u / edge))
                u < duty - edge -> 1.0
                u < duty -> 0.5 + 0.5 * cos(PI * ((u - (duty - edge)) / edge))
                else -> 0.0
            }
            lo + (hi - lo) * blend
        }
    }

    /** 判断间歇跑当前进度是否处于冲刺高强度段。 */
    fun isIntervalSurge(progressMeters: Double, cycleMeters: Double = 240.0, dutyRatio: Double = 0.38): Boolean {
        val period = cycleMeters.coerceAtLeast(30.0)
        val duty = dutyRatio.coerceIn(0.15, 0.75)
        val u = ((progressMeters / period) % 1.0 + 1.0) % 1.0
        return u < duty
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
                val t = if (totalDistance == 0.0) 0.0 else progress / totalDistance
                sin(t * Math.PI).coerceAtLeast(0.0)
            } else {
                val up = (progress / rampMeters).coerceIn(0.0, 1.0)
                val down = ((totalDistance - progress) / rampMeters).coerceIn(0.0, 1.0)
                sin(up * Math.PI / 2) * sin(down * Math.PI / 2)
            }
            mps * factor.coerceIn(0.08, 1.0)
        }
    }

    /** 将波动周期秒数换算为对应的空间波长（米）。 */
    fun cycleMetersFor(targetMps: Double, periodSec: Int): Double =
        (targetMps.coerceAtLeast(0.4) * periodSec.coerceIn(15, 300)).coerceAtLeast(30.0)

    private fun pseudoWalkWave(progress: Double, cycleMeters: Double, seed: Double): Double {
        val x = 2.0 * PI * (progress / cycleMeters)
        val w = 0.42 * sin(x + seed) +
            0.27 * sin(x * 1.73205 + seed * 2.1 + 1.1) +
            0.19 * sin(x * 0.61803 + seed * 3.7 + 2.3) +
            0.12 * sin(x * 2.91421 + 0.5)
        return w.coerceIn(-1.0, 1.0)
    }
}

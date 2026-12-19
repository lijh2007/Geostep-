package com.geostep.core.route

import com.geostep.core.model.MotionPhase
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos

/**
 * 真人运动动态行为模型：
 * - 热身渐进：路线前段从 0.78× 平滑加速至 1.0×；
 * - 后程疲劳：长距离后段（>60% 进度）微幅掉速至 0.90×；
 * - 随机短停顿：模拟红绿灯 / 系鞋带 / 喝水驻留（速度与步频归零，保持原地微漂）。
 */
class MotionBehaviorModel(
    private val warmupEnabled: Boolean = false,
    private val fatigueEnabled: Boolean = false,
    private val randomStopsEnabled: Boolean = false,
    seed: Long = 20261219L,
) {
    private val random = Random(seed)
    private var nextStopAtSec: Double = drawNextStopGap()
    private var elapsedMovingSec: Double = 0.0
    private var stopRemainingSec: Double = 0.0

    /** 重置运行时停顿状态（启动新会话时调用）。 */
    fun reset() {
        elapsedMovingSec = 0.0
        stopRemainingSec = 0.0
        nextStopAtSec = drawNextStopGap()
    }

    /**
     * 推进停顿状态机。返回 `true` 表示当前处于自动短停顿（红绿灯/补水）阶段。
     */
    fun updateStopState(dtSeconds: Double): Boolean {
        if (!randomStopsEnabled) {
            stopRemainingSec = 0.0
            return false
        }
        val dt = dtSeconds.coerceAtLeast(0.0)
        if (stopRemainingSec > 0.0) {
            stopRemainingSec = (stopRemainingSec - dt).coerceAtLeast(0.0)
            if (stopRemainingSec <= 0.0) {
                nextStopAtSec = drawNextStopGap()
                elapsedMovingSec = 0.0
            }
            return stopRemainingSec > 0.0
        }
        elapsedMovingSec += dt
        if (elapsedMovingSec >= nextStopAtSec) {
            stopRemainingSec = 8.0 + random.nextDouble() * 14.0
            return true
        }
        return false
    }

    /** 计算热身倍率（前 8% 或前 40..400m 内从 0.78× 平滑升至 1.0×）。 */
    fun warmupFactor(progressMeters: Double, totalDistanceM: Double): Double {
        if (!warmupEnabled || totalDistanceM <= 10.0) return 1.0
        val warmupLen = (totalDistanceM * 0.08).coerceIn(40.0, 400.0)
        if (progressMeters >= warmupLen) return 1.0
        val t = (progressMeters / warmupLen).coerceIn(0.0, 1.0)
        return 0.78 + 0.22 * (0.5 - 0.5 * cos(PI * t))
    }

    /** 计算后程疲劳倍率（后 35% 进度从 1.0× 平滑微降至 0.90×）。 */
    fun fatigueFactor(progressMeters: Double, totalDistanceM: Double): Double {
        if (!fatigueEnabled || totalDistanceM < 300.0) return 1.0
        val start = totalDistanceM * 0.65
        if (progressMeters <= start) return 1.0
        val t = ((progressMeters - start) / (totalDistanceM - start)).coerceIn(0.0, 1.0)
        return 1.0 - 0.10 * (0.5 - 0.5 * cos(PI * t))
    }

    /** 综合判定当前最显著的运动阶段角标。 */
    fun resolvePhase(
        pausedByUser: Boolean,
        stoppedByEvent: Boolean,
        finished: Boolean,
        warmupFactor: Double,
        fatigueFactor: Double,
        cornerFactor: Double,
        grade: Double,
        isIntervalMode: Boolean,
        isIntervalSurge: Boolean,
    ): MotionPhase = when {
        finished -> MotionPhase.FINISHED
        pausedByUser || stoppedByEvent -> MotionPhase.STOP
        cornerFactor < 0.92 -> MotionPhase.CORNER
        grade >= ElevationSampler.GRADE_PHASE_THRESHOLD -> MotionPhase.UPHILL
        grade <= -ElevationSampler.GRADE_PHASE_THRESHOLD -> MotionPhase.DOWNHILL
        isIntervalMode -> if (isIntervalSurge) MotionPhase.SURGE else MotionPhase.RECOVERY
        warmupFactor < 0.97 -> MotionPhase.WARMUP
        fatigueFactor < 0.97 -> MotionPhase.FATIGUE
        else -> MotionPhase.CRUISE
    }

    private fun drawNextStopGap(): Double = 180.0 + random.nextDouble() * 240.0
}

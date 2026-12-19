package com.geostep.core.model

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * 传感器与定位精度的物理派生纯函数（国际标准大气压与动态精度模型）。
 *
 * 设计约束：所有函数均基于单调时钟 [nowMs] 的确定性连续波形，无随机状态与跨进程协议开销，
 * 使 Location 字段、气压计和传感器在多个钩子/客户端之间保持一致。
 */
object SensorPhysics {
    private const val SEA_LEVEL_HPA = 1013.25
    private const val LAPSE_COEFF = 2.25577e-5
    private const val BARO_EXPONENT = 5.25588

    /** 定位四维动态精度（米 / 米每秒 / 度）。 */
    data class DynamicAccuracy(
        val horizontalM: Float,
        val verticalM: Float,
        val speedMps: Float,
        val bearingDeg: Float,
    )

    /**
     * 按国际标准大气压公式将海拔（米）换算为气压（hPa）。
     * 叠加极其细微的气压传感器热噪声（约 ±0.03 hPa，等价于 ±0.25m）。
     */
    fun altitudeToPressureHpa(altitudeM: Double, nowMs: Long = 0L): Float {
        val safeAlt = if (altitudeM.isFinite()) altitudeM.coerceIn(-500.0, 9000.0) else 0.0
        val base = SEA_LEVEL_HPA * (1.0 - LAPSE_COEFF * safeAlt).coerceAtLeast(0.1).pow(BARO_EXPONENT)
        val drift = if (nowMs > 0L) {
            val t = nowMs / 1000.0
            0.025 * sin(2.0 * PI * t / 19.0) + 0.015 * sin(2.0 * PI * t / 7.3 + 1.1)
        } else 0.0
        return (base + drift).coerceIn(250.0, 1100.0).toFloat()
    }

    /**
     * 基于配置基准精度、卫星数与当前运动速度计算物理合理的动态精度。
     * - 卫星越多，水平/垂直精度越收敛；
     * - 静止时航向误差明显变大（符合真实 GNSS 接收机表现）；
     * - 叠加柔和呼吸式微漂，避免所有帧的精度字段完全相同。
     */
    fun dynamicAccuracy(
        baseAccuracyM: Float,
        satellites: Int,
        speedMps: Float,
        nowMs: Long = 0L,
    ): DynamicAccuracy {
        val baseH = if (baseAccuracyM.isFinite() && baseAccuracyM > 0f) baseAccuracyM else 3f
        val sat = satellites.coerceIn(0, 64)
        val speed = if (speedMps.isFinite() && speedMps >= 0f) speedMps else 0f

        val satFactor = when {
            sat >= 24 -> 0.85
            sat >= 16 -> 0.95
            sat >= 10 -> 1.05
            sat >= 6 -> 1.35
            sat >= 4 -> 1.9
            else -> 3.0
        }
        val wave = if (nowMs > 0L) {
            val t = nowMs / 1000.0
            0.08 * sin(2.0 * PI * t / 23.0) + 0.05 * sin(2.0 * PI * t / 8.7 + 0.6)
        } else 0.0

        val horizontal = (baseH * satFactor * (1.0 + wave)).coerceIn(0.8, 60.0).toFloat()
        // 真实 GNSS 垂直误差通常为水平的 1.4~1.8 倍
        val vertical = (horizontal * (1.55 + 0.1 * wave)).coerceIn(1.2, 90.0).toFloat()
        val speedAcc = when {
            speed < 0.05f -> 0.15 + 0.03 * satFactor
            speed < 2.2f -> 0.20 + 0.04 * speed
            else -> 0.28 + 0.05 * speed
        } * (1.0 + wave * 0.6)
        val bearingAcc = when {
            speed < 0.15f -> 28.0 + 4.0 * wave
            speed < 1.5f -> 10.0 + 1.5 * satFactor
            speed < 4.0f -> 5.5 + 1.0 * satFactor
            else -> 3.2 + 0.6 * satFactor
        } * (1.0 + wave * 0.5)

        return DynamicAccuracy(
            horizontalM = horizontal,
            verticalM = vertical,
            speedMps = speedAcc.coerceIn(0.08, 5.0).toFloat(),
            bearingDeg = bearingAcc.coerceIn(1.0, 90.0).toFloat(),
        )
    }

    /** 基于海拔（米）与当前时间戳推导相对微幅海拔抖动（仅 ±0.15m，不改变整体趋势）。 */
    fun altitudeMicroNoise(nowMs: Long): Double {
        if (nowMs <= 0L) return 0.0
        val t = nowMs / 1000.0
        return 0.09 * sin(2.0 * PI * t / 13.0) + 0.05 * sin(2.0 * PI * t / 4.7 + 2.1)
    }
}

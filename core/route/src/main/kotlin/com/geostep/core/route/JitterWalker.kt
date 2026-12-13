package com.geostep.core.route

import com.geostep.core.model.LatLng
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * 抖动器：半径内的随机游走（不是每帧独立随机，避免"抽搐"观感——docs/08 §6）。
 *
 * 用 Ornstein-Uhlenbeck 式的一阶回归：每帧向随机方向走一步，
 * 但同时被拉回中心，长期均值 = 0，标准差 ≈ radius。
 */
class JitterWalker(
    private val radiusMeters: Double,
    private val seed: Long = System.nanoTime(),
) {
    init {
        require(radiusMeters >= 0.0) { "radius must be >= 0" }
    }

    private val random = java.util.Random(seed)
    private var offsetX = 0.0
    private var offsetY = 0.0

    /** 推进一帧并返回相对中心的偏移（米，x=东向 y=北向）。 */
    fun step(dtSeconds: Double): Offset {
        if (radiusMeters == 0.0) return Offset(0.0, 0.0)
        // OU 过程 Euler 积分稳定性要求 dt < 2/θ（θ=1）；超长间隔按 2s 截断
        // （抖动是观感层，截断不影响坐标正确性）
        val dt = dtSeconds.coerceIn(0.0, 2.0)
        // OU 过程：dx = -θ·x·dt + σ·√dt·N(0,1)，θ=1 使自相关时间 ≈ 1s
        val theta = 1.0
        val sigma = radiusMeters * sqrt2OverPi // 使稳态 std ≈ radius
        val sqrtDt = kotlin.math.sqrt(dt)
        offsetX += -theta * offsetX * dt + sigma * sqrtDt * random.nextGaussian()
        offsetY += -theta * offsetY * dt + sigma * sqrtDt * random.nextGaussian()
        // 硬夹取，保证永不超界
        val m = kotlin.math.sqrt(offsetX * offsetX + offsetY * offsetY)
        if (m > radiusMeters) {
            offsetX = offsetX / m * radiusMeters
            offsetY = offsetY / m * radiusMeters
        }
        return Offset(offsetX, offsetY)
    }

    /** 把米制偏移叠加到经纬度上。 */
    fun apply(base: LatLng, offset: Offset): LatLng {
        if (offset.x == 0.0 && offset.y == 0.0) return base
        val dLat = offset.y / 111_320.0
        val dLng = offset.x / (111_320.0 * cos(Math.toRadians(base.lat)).coerceAtLeast(1e-6))
        return LatLng(LatLng.normalizeLat(base.lat + dLat), LatLng.normalizeLng(base.lng + dLng))
    }

    /**
     * 运动感知抖动：
     * - 静止时限制单步跳变速率，防止产生虚假高速；
     * - 移动时以横向（法向）微偏为主，并将相对上一帧的实际位移钳位在目标速度的 ±12% 内，
     *   避免纵向倒退或单帧超速毛刺破坏测速精度。
     */
    fun applyMotionAware(
        base: LatLng,
        previousEmitted: LatLng?,
        bearingDeg: Float,
        targetSpeedMps: Double,
        dtSeconds: Double,
    ): LatLng {
        if (radiusMeters <= 0.0) return base
        val raw = step(dtSeconds)
        if (targetSpeedMps <= 0.05 || !targetSpeedMps.isFinite()) {
            val candidate = apply(base, raw)
            if (previousEmitted == null || dtSeconds <= 0.0) return candidate
            val maxStationaryStep = 0.3 * dtSeconds
            val dist = previousEmitted.distanceTo(candidate)
            if (dist <= maxStationaryStep || dist <= 1e-6) return candidate
            val brg = previousEmitted.bearingTo(candidate).toDouble()
            return previousEmitted.destination(brg, maxStationaryStep)
        }

        // 将东/北偏移旋转分解为沿航向(along)和垂直航向(cross)
        val brgRad = Math.toRadians(bearingDeg.toDouble())
        val sinB = sin(brgRad)
        val cosB = cos(brgRad)
        val along = (raw.x * sinB + raw.y * cosB) * 0.20
        val maxCross = minOf(radiusMeters, maxOf(1.5, targetSpeedMps * 1.2))
        val cross = (raw.x * cosB - raw.y * sinB).coerceIn(-maxCross, maxCross)

        val east = along * sinB + cross * cosB
        val north = along * cosB - cross * sinB
        val candidate = apply(base, Offset(east, north))

        if (previousEmitted == null || dtSeconds <= 0.0) return candidate
        val expectedDist = targetSpeedMps * dtSeconds
        val actualDist = previousEmitted.distanceTo(candidate)
        val minStep = expectedDist * 0.88
        val maxStep = expectedDist * 1.12
        return when {
            actualDist < 1e-6 -> previousEmitted.destination(bearingDeg.toDouble(), expectedDist)
            actualDist < minStep -> previousEmitted.destination(previousEmitted.bearingTo(candidate).toDouble(), minStep)
            actualDist > maxStep -> previousEmitted.destination(previousEmitted.bearingTo(candidate).toDouble(), maxStep)
            else -> candidate
        }
    }

    data class Offset(val x: Double, val y: Double)

    companion object {
        private val sqrt2OverPi = kotlin.math.sqrt(2.0 / PI)

        /** 供测试构造确定性实例。 */
        fun deterministic(radiusMeters: Double, seed: Long) = JitterWalker(radiusMeters, seed)
    }
}

/** 摇杆推进器：把归一化向量 + 速度换算成逐帧位移。松开后速度渐降。 */
class JoystickMover(
    speedMps: Double,
    /** 松开后的减速时间常数（秒）；0 = 立即停。 */
    private val decaySeconds: Double = 0.5,
) {
    @Volatile
    private var maxSpeedMps: Double = speedMps
    private var currentSpeed = 0.0
    private var lastBearing = 0.0
    private var lastStepAverageSpeed = 0.0

    /** 在不重置当前运动状态的情况下更新摇杆最大速度。 */
    fun updateMaxSpeed(newSpeedMps: Double) {
        require(newSpeedMps.isFinite() && newSpeedMps >= 0.0) { "speed must be finite and >= 0" }
        maxSpeedMps = newSpeedMps
    }

    /**
     * 推进一帧。vector 非空时按其方位角全速（×幅值）移动；
     * 空闲时速度按指数衰减（使用解析积分计算真实位移）。返回新位置。
     * dt 用实际经过时间（不设上限——Doze/后台恢复后的长间隔是真实位移）。
     */
    fun advance(from: LatLng, vector: com.geostep.core.model.JoystickVector, dtSeconds: Double): LatLng {
        val dt = dtSeconds.coerceAtLeast(0.0)
        if (vector.isIdle) {
            if (decaySeconds <= 0.0 || currentSpeed == 0.0) {
                currentSpeed = 0.0
                lastStepAverageSpeed = 0.0
                return from
            }
            val prevSpeed = currentSpeed
            val decayFactor = exp(-dt / decaySeconds)
            val nextSpeed = prevSpeed * decayFactor
            val distance = prevSpeed * decaySeconds * (1.0 - decayFactor)
            currentSpeed = if (nextSpeed < 0.05) 0.0 else nextSpeed
            lastStepAverageSpeed = if (dt > 0.0) distance / dt else currentSpeed
            return if (distance <= 0.0) from else from.destination(lastBearing, distance)
        }
        lastBearing = vector.toBearingDeg().toDouble()
        currentSpeed = maxSpeedMps * vector.magnitude.toDouble()
        lastStepAverageSpeed = currentSpeed
        return from.destination(lastBearing, currentSpeed * dt)
    }

    fun currentBearing(): Float = lastBearing.toFloat()

    fun currentSpeed(): Double = currentSpeed

    /** 上一帧实际位移对应的平均速度（m/s）。 */
    fun lastStepSpeed(): Double = lastStepAverageSpeed
}

package com.geostep.module

import android.hardware.Sensor
import android.hardware.SensorEvent
import com.geostep.core.model.SensorPhysics
import kotlin.math.*

/**
 * 运动传感器物理合成器：
 * - 区分走路与跑步双模态步态波形（含触地冲击、腾空回落与微幅非周期扰动）；
 * - 严格保持 ACCELEROMETER == GRAVITY + LINEAR_ACCELERATION；
 * - 新增气压计（TYPE_PRESSURE）随海拔实时换算 hPa；
 * - 运动时叠加轻柔自然手持摆动微倾角，静止与 `nowMs == 0` 保持纯航向基准。
 */
internal object SensorSynth {
    private const val GRAVITY = 9.80665f

    fun supports(type: Int) = type in setOf(
        Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_ACCELEROMETER_UNCALIBRATED,
        Sensor.TYPE_LINEAR_ACCELERATION, Sensor.TYPE_GRAVITY,
        Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GYROSCOPE_UNCALIBRATED,
        Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GAME_ROTATION_VECTOR,
        Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR,
        Sensor.TYPE_MAGNETIC_FIELD, Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED,
        Sensor.TYPE_PRESSURE,
    )

    fun apply(event: SensorEvent, state: ScopeState, nowMs: Long, turnRate: Float = 0f): Boolean {
        return apply(event.sensor?.type ?: return false, event.values, state, nowMs, turnRate)
    }

    fun apply(type: Int, values: FloatArray, state: ScopeState, nowMs: Long, turnRate: Float = 0f): Boolean {
        if (!supports(type)) return false
        if (type == Sensor.TYPE_PRESSURE) {
            if (values.isEmpty()) return false
            values[0] = SensorPhysics.altitudeToPressureHpa(state.altitude, nowMs)
            return true
        }
        if (values.size < 3) return false

        val speed = if (state.speed.isFinite() && state.speed > 0f) state.speed else 0f
        val meanSpm = StepCadence.effective(speed, state.cadenceSpm)
        val spm = StepCadence.instantSpm(
            meanSpm, nowMs, state.cadenceVariabilityPercent, state.cadencePeriodSec,
        )
        val gaitHz = if (spm > 0) spm / 60.0 else 1.6
        val tSec = nowMs / 1000.0
        val phase = 2.0 * PI * gaitHz * tSec
        // 不可公度的轻微非周期微扰，避免机械正弦特征
        val microJitter = if (nowMs > 0L) {
            0.09 * sin(2.0 * PI * tSec * 3.17 + 0.7) + 0.05 * sin(2.0 * PI * tSec * 7.31 + 1.9)
        } else 0.0

        val linear = if (speed <= 0.05f) {
            // 静止状态仅留极其微弱的手持微颤
            floatArrayOf(0f, 0f, 0f)
        } else if (speed < 2.2f) {
            // 步行模式：双峰足跟触地/蹬离，中低垂直冲击，柔和摆臂
            val walkScale = (speed / 1.4f).coerceIn(0.45f, 1.45f).toDouble()
            val vertical = 1.25 * walkScale * (sin(phase) + 0.34 * sin(2.0 * phase + 0.15) + microJitter)
            val lateral = 0.22 * walkScale * (cos(phase * 0.5) + 0.35 * cos(phase))
            val forward = 0.28 * walkScale * (sin(phase + 0.45) + 0.20 * sin(2.0 * phase))
            floatArrayOf(lateral.toFloat(), forward.toFloat(), vertical.toFloat())
        } else {
            // 跑步模式：平滑过渡到高垂直冲击 + 腾空期尖峰，更明显的前后蹬地/制动
            val runBlend = ((speed - 2.2f) / 1.6f).coerceIn(0f, 1f).toDouble()
            val intensity = (1.6 + (speed - 2.2f) * 0.55).coerceIn(1.5, 3.2)
            // 尖锐触地波（正半周冲击更高，负半周呈腾空失重回落）
            val baseSin = sin(phase)
            val impactPeak = if (baseSin > 0.0) baseSin.pow(1.45) else -(-baseSin).pow(0.75) * 0.72
            val runVert = 2.15 * intensity * (impactPeak + 0.28 * sin(2.0 * phase - 0.35) + microJitter)
            val runLat = 0.42 * intensity * (cos(phase * 0.5) + 0.25 * sin(phase))
            val runFwd = 0.68 * intensity * (sin(phase + 0.6) + 0.30 * cos(2.0 * phase))
            val walkVert = 1.80 * (sin(phase) + 0.34 * sin(2.0 * phase + 0.15) + microJitter)
            val walkLat = 0.32 * (cos(phase * 0.5) + 0.35 * cos(phase))
            val walkFwd = 0.40 * (sin(phase + 0.45) + 0.20 * sin(2.0 * phase))
            floatArrayOf(
                (walkLat + (runLat - walkLat) * runBlend).toFloat(),
                (walkFwd + (runFwd - walkFwd) * runBlend).toFloat(),
                (walkVert + (runVert - walkVert) * runBlend).toFloat(),
            )
        }

        // 重力基准：严格保证 acc == gravity + linear
        val gravityVec = floatArrayOf(0f, 0f, GRAVITY)
        val heading = Math.toRadians(state.bearing.toDouble())
        val swayActive = nowMs > 0L && speed > 0.05f
        val swayAmp = if (speed >= 2.2f) 0.032 else 0.018
        val pitchHalf = if (swayActive) swayAmp * sin(phase) * 0.5 else 0.0
        val rollHalf = if (swayActive) swayAmp * 0.75 * cos(phase * 0.5) * 0.5 else 0.0

        when (type) {
            Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_ACCELEROMETER_UNCALIBRATED -> {
                values[0] = gravityVec[0] + linear[0]
                values[1] = gravityVec[1] + linear[1]
                values[2] = gravityVec[2] + linear[2]
            }
            Sensor.TYPE_LINEAR_ACCELERATION -> linear.copyInto(values)
            Sensor.TYPE_GRAVITY -> gravityVec.copyInto(values)
            Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GYROSCOPE_UNCALIBRATED -> {
                val angularSway = if (swayActive) (2.0 * PI * gaitHz * swayAmp) else 0.0
                values[0] = if (swayActive) (angularSway * cos(phase) * 0.5).toFloat() else 0f
                values[1] = if (swayActive) (-angularSway * sin(phase * 0.5) * 0.25).toFloat() else 0f
                values[2] = -turnRate
            }
            Sensor.TYPE_MAGNETIC_FIELD, Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED -> {
                values[0] = (-22.0 * sin(heading)).toFloat()
                values[1] = (22.0 * cos(heading)).toFloat()
                values[2] = -38f
            }
            else -> {
                // nowMs == 0 或静止时保持纯 Z 轴四元数与磁力计航向严格一致；运动时叠加极微幅俯仰/横滚晃动
                var qx = pitchHalf.toFloat()
                var qy = rollHalf.toFloat()
                var qz = sin(-heading / 2.0).toFloat()
                var qw = cos(-heading / 2.0).toFloat()
                val norm = sqrt(qx * qx + qy * qy + qz * qz + qw * qw).coerceAtLeast(1e-6f)
                qx /= norm; qy /= norm; qz /= norm; qw /= norm
                if (values.size == 3 && qw < 0f) { qx = -qx; qy = -qy; qz = -qz; qw = -qw }
                values[0] = qx
                values[1] = qy
                values[2] = qz
                if (values.size > 3) values[3] = qw
                if (values.size > 4) values[4] = 0.05f
            }
        }
        if (type in setOf(
                Sensor.TYPE_ACCELEROMETER_UNCALIBRATED,
                Sensor.TYPE_GYROSCOPE_UNCALIBRATED,
                Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED,
            )
        ) {
            for (index in 3 until min(values.size, 6)) values[index] = 0f
        }
        return true
    }
}

/** Changes in heading, not arbitrary oscillation, determine angular velocity. */
internal class SensorMotion {
    private var last: ScopeState? = null
    private var rate = 0f
    fun turnRate(state: ScopeState): Float {
        val previous = last
        if (previous == null || state.session != previous.session || state.elapsedMs <= previous.elapsedMs) {
            if (previous == null || state.session != previous.session || state.elapsedMs < previous.elapsedMs) rate = 0f
        } else {
            val delta = ((state.bearing - previous.bearing + 540f) % 360f) - 180f
            rate = (Math.toRadians(delta.toDouble()) * 1000 / (state.elapsedMs - previous.elapsedMs)).toFloat()
        }
        last = state
        return rate
    }
}

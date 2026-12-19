package com.geostep.core.model

import java.util.Locale
import kotlin.math.roundToInt

/**
 * 配速（分/千米）、km/h 与 m/s 之间的统一换算与解析纯函数。
 */
object PaceFormat {
    /** 配速滑杆常规范围：2'30"/km（≈ 6.67 m/s）到 20'00"/km（≈ 0.83 m/s）。 */
    const val MIN_SLIDER_SEC_PER_KM = 150.0
    const val MAX_SLIDER_SEC_PER_KM = 1200.0

    /** 精确输入接受范围（兼容超快冲刺 33s/km ≈ 30 m/s 至极慢步行 10000s/km = 0.1 m/s）。 */
    const val MIN_INPUT_SEC_PER_KM = 1000.0 / 30.0
    const val MAX_INPUT_SEC_PER_KM = 1000.0 / 0.1

    fun mpsToKmh(mps: Double): Double = if (mps.isFinite() && mps > 0.0) mps * 3.6 else 0.0

    fun kmhToMps(kmh: Double): Double = if (kmh.isFinite() && kmh > 0.0) kmh / 3.6 else 0.0

    fun mpsToSecPerKm(mps: Double): Double? {
        if (!mps.isFinite() || mps < 0.05) return null
        return 1000.0 / mps
    }

    fun secPerKmToMps(secPerKm: Double): Double {
        if (!secPerKm.isFinite() || secPerKm <= 0.0) return 0.0
        return (1000.0 / secPerKm).coerceIn(0.1, 30.0)
    }

    /** 格式化配速为 `5'30"`。 */
    fun formatSecPerKm(secPerKm: Double): String {
        if (!secPerKm.isFinite() || secPerKm <= 0.0) return "--'--\""
        val rounded = secPerKm.roundToInt().coerceIn(0, 99 * 60 + 59)
        val min = rounded / 60
        val sec = rounded % 60
        return "%d'%02d\"".format(Locale.US, min, sec)
    }

    /**
     * 解析配速输入文本为 m/s，支持：
     * - `5:30` / `5'30"` / `5'30` / `5’30”` / `5分30秒` / `5分30`
     * - `5.5`（按小数分钟解析为 5'30"/km）
     */
    fun parsePaceToMps(raw: String): Double? {
        val cleaned = raw.trim()
            .replace("/km", "", ignoreCase = true)
            .replace("min", "", ignoreCase = true)
            .replace('：', ':')
            .replace('’', '\'')
            .replace('′', '\'')
            .replace('”', '"')
            .replace('″', '"')
            .replace("秒", "")
            .trim()
        if (cleaned.isEmpty()) return null

        val normalized = cleaned.replace("分", ":")
            .replace('\'', ':')
            .replace("\"", "")
            .trim()

        val secPerKm = if (normalized.contains(':')) {
            val parts = normalized.split(':').filter { it.isNotEmpty() }
            if (parts.size != 2) return null
            val min = parts[0].trim().toIntOrNull() ?: return null
            val sec = parts[1].trim().toDoubleOrNull() ?: return null
            if (min < 0 || sec < 0.0 || sec >= 60.0) return null
            min * 60.0 + sec
        } else {
            val decimalMin = normalized.toDoubleOrNull() ?: return null
            if (!decimalMin.isFinite() || decimalMin <= 0.0) return null
            decimalMin * 60.0
        }

        if (!secPerKm.isFinite() || secPerKm < MIN_INPUT_SEC_PER_KM - 0.5 || secPerKm > MAX_INPUT_SEC_PER_KM + 0.5) {
            return null
        }
        return (1000.0 / secPerKm).coerceIn(0.1, 30.0)
    }
}

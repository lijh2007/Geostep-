package com.geostep.core.model

/**
 * 速度显示单位：米每秒 / 公里每小时 / 配速（分/公里）。
 */
enum class SpeedUnit(val id: String) {
    MPS("mps"),
    KMH("kmh"),
    PACE("pace");

    companion object {
        fun parse(raw: String?): SpeedUnit =
            entries.firstOrNull { it.id == raw } ?: MPS
    }
}

/**
 * 路线速度曲线模式：
 * - CONSTANT：精准匀速（默认，实测速度严格贴合目标值）
 * - NATURAL：均速自然起伏（±5% 平滑波动且积分均速严格守恒）
 * - SINE：经典起终点缓加减速
 */
enum class SpeedProfile(val id: String) {
    CONSTANT("constant"),
    NATURAL("natural"),
    SINE("sine");

    companion object {
        fun parse(raw: String?, legacySine: Boolean = false): SpeedProfile =
            entries.firstOrNull { it.id == raw }
                ?: if (legacySine) SINE else CONSTANT
    }
}

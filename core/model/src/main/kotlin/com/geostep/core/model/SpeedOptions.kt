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
 * - NATURAL：均速自然起伏（平滑双谐波波动，支持自定义幅度与周期）
 * - RANDOM_WALK：非周期平滑随机游走（模拟真人配速漂移）
 * - INTERVAL：间歇快慢交替（模拟间歇跑冲刺与恢复）
 * - SINE：经典起终点缓加减速
 */
enum class SpeedProfile(val id: String) {
    CONSTANT("constant"),
    NATURAL("natural"),
    RANDOM_WALK("random_walk"),
    INTERVAL("interval"),
    SINE("sine");

    companion object {
        fun parse(raw: String?, legacySine: Boolean = false): SpeedProfile =
            entries.firstOrNull { it.id == raw }
                ?: if (legacySine) SINE else CONSTANT
    }
}

/**
 * 速度浮动范围定义方式：
 * - PERCENT：以目标速度为中心按 ±百分比浮动
 * - RANGE：直接设定最低～最高速度区间
 */
enum class SpeedFluctuationMode(val id: String) {
    PERCENT("percent"),
    RANGE("range");

    companion object {
        fun parse(raw: String?): SpeedFluctuationMode =
            entries.firstOrNull { it.id == raw } ?: PERCENT
    }
}

/**
 * 本地合成海拔地形模式（当路线没有 GPX/在线真实高程数据时生效）：
 * - FLAT：平坦（仅保留微幅气压与高程抖动）
 * - GENTLE：缓坡起伏（适合城市公园跑/河堤跑，约 ±8m 起伏）
 * - HILLY：丘陵地形（约 ±24m 起伏，带连续坡段）
 */
enum class ElevationProfile(val id: String) {
    FLAT("flat"),
    GENTLE("gentle"),
    HILLY("hilly");

    companion object {
        fun parse(raw: String?): ElevationProfile =
            entries.firstOrNull { it.id == raw } ?: FLAT
    }
}

/**
 * 实时运动阶段角标（用于主屏遥测 HUD 与悬浮摇杆）。
 */
enum class MotionPhase(val label: String) {
    IDLE("待机"),
    WARMUP("热身"),
    CRUISE("巡航"),
    UPHILL("上坡"),
    DOWNHILL("下坡"),
    CORNER("弯道"),
    STOP("停顿"),
    SURGE("冲刺"),
    RECOVERY("恢复"),
    FATIGUE("疲劳"),
    FINISHED("完成"),
}

/**
 * 真人运动场景预设参数快照。
 */
data class MotionPresetConfig(
    val id: String,
    val label: String,
    val summary: String,
    val speedMps: Double,
    val speedProfile: SpeedProfile,
    val fluctuationMode: SpeedFluctuationMode = SpeedFluctuationMode.PERCENT,
    val variabilityPercent: Int,
    val periodSec: Int,
    val minSpeedMps: Double,
    val maxSpeedMps: Double,
    val keepAverageSpeed: Boolean = true,
    val elevationProfile: ElevationProfile,
    val gradeSpeedCoupling: Boolean,
    val warmupEnabled: Boolean,
    val fatigueEnabled: Boolean,
    val cornerSlowdownEnabled: Boolean,
    val randomStopsEnabled: Boolean,
    val jitterEnabled: Boolean,
    val jitterMeters: Double,
    val cadenceSpm: Int = StepCadence.AUTO,
    val cadenceVariabilityPercent: Int = StepCadence.DEFAULT_VARIABILITY_PERCENT,
)

/**
 * 内置运动场景预设列表。
 */
enum class MotionPreset(val config: MotionPresetConfig) {
    STROLL(
        MotionPresetConfig(
            id = "stroll",
            label = "散步",
            summary = "12'00\"/km · 轻缓波动 + 偶尔停顿",
            speedMps = 1.39,
            speedProfile = SpeedProfile.RANDOM_WALK,
            variabilityPercent = 12,
            periodSec = 90,
            minSpeedMps = 1.22,
            maxSpeedMps = 1.56,
            elevationProfile = ElevationProfile.FLAT,
            gradeSpeedCoupling = true,
            warmupEnabled = false,
            fatigueEnabled = false,
            cornerSlowdownEnabled = true,
            randomStopsEnabled = true,
            jitterEnabled = true,
            jitterMeters = 2.5,
            cadenceVariabilityPercent = 10,
        ),
    ),
    BRISK_WALK(
        MotionPresetConfig(
            id = "brisk_walk",
            label = "健走",
            summary = "9'30\"/km · 稳健节奏 + 缓坡",
            speedMps = 1.75,
            speedProfile = SpeedProfile.NATURAL,
            variabilityPercent = 8,
            periodSec = 75,
            minSpeedMps = 1.61,
            maxSpeedMps = 1.89,
            elevationProfile = ElevationProfile.GENTLE,
            gradeSpeedCoupling = true,
            warmupEnabled = true,
            fatigueEnabled = false,
            cornerSlowdownEnabled = true,
            randomStopsEnabled = true,
            jitterEnabled = true,
            jitterMeters = 2.0,
            cadenceVariabilityPercent = 8,
        ),
    ),
    JOG(
        MotionPresetConfig(
            id = "jog",
            label = "慢跑",
            summary = "6'00\"/km · 热身 + 自然起伏 + 轻疲劳",
            speedMps = 2.78,
            speedProfile = SpeedProfile.RANDOM_WALK,
            variabilityPercent = 10,
            periodSec = 60,
            minSpeedMps = 2.50,
            maxSpeedMps = 3.06,
            elevationProfile = ElevationProfile.GENTLE,
            gradeSpeedCoupling = true,
            warmupEnabled = true,
            fatigueEnabled = true,
            cornerSlowdownEnabled = true,
            randomStopsEnabled = false,
            jitterEnabled = true,
            jitterMeters = 2.0,
            cadenceVariabilityPercent = 8,
        ),
    ),
    TEMPO(
        MotionPresetConfig(
            id = "tempo",
            label = "节奏跑",
            summary = "4'45\"/km · 均速微浮 + 弯道降速",
            speedMps = 3.51,
            speedProfile = SpeedProfile.NATURAL,
            variabilityPercent = 6,
            periodSec = 60,
            minSpeedMps = 3.30,
            maxSpeedMps = 3.72,
            elevationProfile = ElevationProfile.GENTLE,
            gradeSpeedCoupling = true,
            warmupEnabled = true,
            fatigueEnabled = true,
            cornerSlowdownEnabled = true,
            randomStopsEnabled = false,
            jitterEnabled = true,
            jitterMeters = 1.8,
            cadenceVariabilityPercent = 6,
        ),
    ),
    INTERVAL_RUN(
        MotionPresetConfig(
            id = "interval_run",
            label = "间歇跑",
            summary = "3'45\"/km ↔ 5'30\"/km · 快慢交替",
            speedMps = 3.70,
            speedProfile = SpeedProfile.INTERVAL,
            fluctuationMode = SpeedFluctuationMode.RANGE,
            variabilityPercent = 25,
            periodSec = 90,
            minSpeedMps = 3.03,
            maxSpeedMps = 4.44,
            elevationProfile = ElevationProfile.FLAT,
            gradeSpeedCoupling = true,
            warmupEnabled = true,
            fatigueEnabled = false,
            cornerSlowdownEnabled = true,
            randomStopsEnabled = false,
            jitterEnabled = true,
            jitterMeters = 1.8,
            cadenceVariabilityPercent = 12,
        ),
    );

    companion object {
        fun parse(raw: String?): MotionPreset? =
            entries.firstOrNull { it.config.id == raw }
    }
}

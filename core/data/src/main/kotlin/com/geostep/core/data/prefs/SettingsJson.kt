package com.geostep.core.data.prefs

import com.geostep.core.model.ElevationProfile
import com.geostep.core.model.SpeedFluctuationMode
import com.geostep.core.model.SpeedProfile
import com.geostep.core.model.SpeedUnit
import org.json.JSONObject
import org.json.JSONTokener

/** Portable preferences. Runtime engine selection and su executable stay local. */
internal object SettingsJson {
    fun encode(value: AppSettings): String {
        val payload = JSONObject()
            .put("simIntervalMs", value.simIntervalMs)
            .put("gpsAccuracyM", value.gpsAccuracyM)
            .put("jitterEnabled", value.jitterEnabled)
            .put("jitterMeters", value.jitterMeters)
            .put("routeSpeedMps", value.routeSpeedMps)
            .put("stepCadenceSpm", value.stepCadenceSpm)
            .put("stepCadenceVariabilityPercent", value.stepCadenceVariabilityPercent)
            .put("stepCadencePeriodSec", value.stepCadencePeriodSec)
            .put("rootInjectedPackages", value.rootInjectedPackages.sorted().joinToString(","))
            .put("historyLimit", value.historyLimit)
            .put("screenKeepOn", value.screenKeepOn)
        .put("lowPowerMode", value.lowPowerMode)
            .put("theme", value.theme)
            .put("language", value.language)
            .put("networkProviderToo", value.networkProviderToo)
            .put("altitudeM", value.altitudeM)
            .put("satellites", value.satellites)
            .put("sineSpeedCurve", value.sineSpeedCurve)
            .put("speedUnit", value.speedUnit)
            .put("speedProfile", value.speedProfile)
            .put("speedFluctuationMode", value.speedFluctuationMode)
            .put("speedVariabilityPercent", value.speedVariabilityPercent)
            .put("speedFluctuationPeriodSec", value.speedFluctuationPeriodSec)
            .put("speedMinMps", value.speedMinMps)
            .put("speedMaxMps", value.speedMaxMps)
            .put("speedKeepAverage", value.speedKeepAverage)
            .put("elevationProfile", value.elevationProfile)
            .put("gradeSpeedCoupling", value.gradeSpeedCoupling)
            .put("warmupEnabled", value.warmupEnabled)
            .put("fatigueEnabled", value.fatigueEnabled)
            .put("cornerSlowdownEnabled", value.cornerSlowdownEnabled)
            .put("randomStopsEnabled", value.randomStopsEnabled)
            .put("motionPresetId", value.motionPresetId)
            .put("useRecordedRouteSpeed", value.useRecordedRouteSpeed)
        return JSONObject().put("format", "geostep-settings").put("version", 1)
            .put("settings", payload).toString(2)
    }

    fun decode(json: String): AppSettings {
        require(json.length <= 64 * 1024) { "设置文件过大" }
        val tokener = JSONTokener(json)
        val root = tokener.nextValue() as? JSONObject ?: error("设置文件必须为 JSON 对象")
        require(tokener.nextClean() == '\u0000') { "JSON 后存在额外内容" }
        require(root.opt("format") == "geostep-settings") { "不是 Geostep 设置文件" }
        require(integer(root, "version", 1..1) == 1) { "不支持的设置版本" }
        val payload = root.opt("settings") as? JSONObject ?: error("缺少 settings 对象")
        val theme = string(payload, "theme")
        require(theme in listOf("system", "light", "dark")) { "主题应为 system、light 或 dark" }
        val language = string(payload, "language")
        require(language == "system" || language.matches(Regex("[A-Za-z]{2,8}(?:-[A-Za-z0-9]{1,8})*"))) {
            "语言代码无效"
        }
        return AppSettings(
            simIntervalMs = integer(payload, "simIntervalMs", 200..2000).toLong(),
            gpsAccuracyM = number(payload, "gpsAccuracyM", 1.0..50.0),
            jitterEnabled = boolean(payload, "jitterEnabled"),
            jitterMeters = number(payload, "jitterMeters", 0.0..50.0),
            routeSpeedMps = number(payload, "routeSpeedMps", 0.1..30.0),
            stepCadenceSpm = integer(payload, "stepCadenceSpm", 0..300),
            // 浮动是 0.5.1 新增：旧导出文件没有这两个键，缺省回落到默认浮动而不是拒绝导入。
            stepCadenceVariabilityPercent = optionalInteger(
                payload, "stepCadenceVariabilityPercent", 0..30,
                com.geostep.core.model.SimConfig.DEFAULT_STEP_CADENCE_VARIABILITY,
            ),
            stepCadencePeriodSec = optionalInteger(
                payload, "stepCadencePeriodSec", 10..120,
                com.geostep.core.model.SimConfig.DEFAULT_STEP_CADENCE_PERIOD_SEC,
            ),
            rootInjectedPackages = payload.optString("rootInjectedPackages", "")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() && PACKAGE.matches(it) }
                .toSet(),
            historyLimit = integer(payload, "historyLimit", 10..1000),
            screenKeepOn = boolean(payload, "screenKeepOn"),
            theme = theme,
            language = language,
            networkProviderToo = boolean(payload, "networkProviderToo"),
            altitudeM = number(payload, "altitudeM", -500.0..9000.0),
            satellites = integer(payload, "satellites", 0..64),
            sineSpeedCurve = boolean(payload, "sineSpeedCurve"),
            speedUnit = SpeedUnit.parse(payload.optString("speedUnit", "")).id,
            speedProfile = SpeedProfile.parse(
                payload.optString("speedProfile", "").ifEmpty { null },
                legacySine = false,
            ).id,
            speedFluctuationMode = SpeedFluctuationMode.parse(payload.optString("speedFluctuationMode", "")).id,
            speedVariabilityPercent = optionalInteger(payload, "speedVariabilityPercent", 0..40, 5),
            speedFluctuationPeriodSec = optionalInteger(payload, "speedFluctuationPeriodSec", 15..300, 60),
            speedMinMps = optionalNumber(payload, "speedMinMps", 0.1..30.0, 1.2),
            speedMaxMps = optionalNumber(payload, "speedMaxMps", 0.1..30.0, 1.6),
            speedKeepAverage = optionalBoolean(payload, "speedKeepAverage", true),
            elevationProfile = ElevationProfile.parse(payload.optString("elevationProfile", "")).id,
            gradeSpeedCoupling = optionalBoolean(payload, "gradeSpeedCoupling", false),
            warmupEnabled = optionalBoolean(payload, "warmupEnabled", false),
            fatigueEnabled = optionalBoolean(payload, "fatigueEnabled", false),
            cornerSlowdownEnabled = optionalBoolean(payload, "cornerSlowdownEnabled", false),
            randomStopsEnabled = optionalBoolean(payload, "randomStopsEnabled", false),
            motionPresetId = payload.optString("motionPresetId", "custom").ifBlank { "custom" },
            useRecordedRouteSpeed = optionalBoolean(payload, "useRecordedRouteSpeed", false),
        )
    }

    private val PACKAGE = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

    private fun number(json: JSONObject, key: String, range: ClosedFloatingPointRange<Double>): Double {
        val number = (json.opt(key) as? Number)?.toDouble() ?: error("$key 必须为数字")
        require(number.isFinite() && number in range) { "$key 超出允许范围" }
        return number
    }

    private fun integer(json: JSONObject, key: String, range: IntRange): Int {
        val number = number(json, key, range.first.toDouble()..range.last.toDouble())
        require(number == number.toInt().toDouble()) { "$key 必须为整数" }
        return number.toInt()
    }

    private fun boolean(json: JSONObject, key: String): Boolean =
        json.opt(key) as? Boolean ?: error("$key 必须为 true 或 false")

    /** 新增键的兼容读法：缺失时用默认值，存在时仍按范围严格校验。 */
    private fun optionalInteger(json: JSONObject, key: String, range: IntRange, default: Int): Int =
        if (!json.has(key)) default else integer(json, key, range)

    private fun optionalBoolean(json: JSONObject, key: String, default: Boolean): Boolean =
        if (!json.has(key)) default else boolean(json, key)

    private fun optionalNumber(json: JSONObject, key: String, range: ClosedFloatingPointRange<Double>, default: Double): Double =
        if (!json.has(key)) default else number(json, key, range)

    private fun string(json: JSONObject, key: String): String =
        json.opt(key) as? String ?: error("$key 必须为文本")
}

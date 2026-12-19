package com.geostep.core.data.prefs

import android.content.Context
import com.geostep.core.model.ElevationProfile
import com.geostep.core.model.RootSuPath
import com.geostep.core.model.RootSuMode
import com.geostep.core.model.SimConfig
import com.geostep.core.model.SpeedFluctuationMode
import com.geostep.core.model.SpeedProfile
import com.geostep.core.model.SpeedUnit
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * 设置项（docs/08 §8 的 DataStore 键）。默认值与规格一致：
 * interval 1000ms / accuracy 3.0 / route speed 1.4 / history 100。
 */
private val ROOT_PACKAGE = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

private fun parsePackages(raw: String?): Set<String> =
    raw.orEmpty()
        .split(',')
        .map { it.trim() }
        .filter { it.isNotEmpty() && ROOT_PACKAGE.matches(it) }
        .toSet()

data class AppSettings(
    val engineId: String = "provider",
    val simIntervalMs: Long = 1000L,
    val gpsAccuracyM: Double = 3.0,
    val jitterEnabled: Boolean = false,
    val jitterMeters: Double = 0.0,
    val routeSpeedMps: Double = 1.4,
    val stepCadenceSpm: Int = 0,
    /** 步频浮动幅度（百分比）：0 = 节拍器式恒定，默认 8% ≈ 真人。 */
    val stepCadenceVariabilityPercent: Int = SimConfig.DEFAULT_STEP_CADENCE_VARIABILITY,
    /** 步频浮动周期（秒）。 */
    val stepCadencePeriodSec: Int = SimConfig.DEFAULT_STEP_CADENCE_PERIOD_SEC,

    /** Root 直连模式下用过的目标应用包名；开始模拟时会自动对它们重新注入载荷。 */
    val rootInjectedPackages: Set<String> = emptySet(),
    val historyLimit: Int = 100,
    val screenKeepOn: Boolean = false,
    val lowPowerMode: Boolean = false,
    val theme: String = "system",
    val language: String = "system",
    val networkProviderToo: Boolean = false,
    val altitudeM: Double = 0.0,
    val satellites: Int = 12,
    val sineSpeedCurve: Boolean = true,
    val mapProvider: String = "amap",
    val amapConsent: Boolean = false,
    val mapSatellite: Boolean = false,
    val compatibilityMode: Boolean = false,
    val rootSuPath: String = "",
    val rootSuMode: RootSuMode = RootSuMode.AUTO,
    val speedUnit: String = SpeedUnit.MPS.id,
    val speedProfile: String = SpeedProfile.CONSTANT.id,
    val speedFluctuationMode: String = SpeedFluctuationMode.PERCENT.id,
    val speedVariabilityPercent: Int = 5,
    val speedFluctuationPeriodSec: Int = 60,
    val speedMinMps: Double = 1.2,
    val speedMaxMps: Double = 1.6,
    val speedKeepAverage: Boolean = true,
    val elevationProfile: String = ElevationProfile.FLAT.id,
    val gradeSpeedCoupling: Boolean = false,
    val warmupEnabled: Boolean = false,
    val fatigueEnabled: Boolean = false,
    val cornerSlowdownEnabled: Boolean = false,
    val randomStopsEnabled: Boolean = false,
    val motionPresetId: String = "custom",
    val useRecordedRouteSpeed: Boolean = false,
    val onboardingCompleted: Boolean = false,
) {
    companion object {
        val ENGINE_IDS = listOf("provider", "xposed", "root")
    }
}

class SettingsRepository internal constructor(private val store: DataStore<Preferences>) {

    constructor(context: Context) : this(context.dataStore)

    private object Keys {
        val ENGINE = stringPreferencesKey("engine")
        val INTERVAL = longPreferencesKey("sim_interval_ms")
        val ACCURACY = doublePreferencesKey("gps_accuracy_m")
        val JITTER_ON = booleanPreferencesKey("jitter_enabled")
        val JITTER_M = doublePreferencesKey("jitter_m")
        val ROUTE_SPEED = doublePreferencesKey("route_speed_mps")
        val CADENCE = intPreferencesKey("step_cadence_spm")
        val CADENCE_VARIABILITY = intPreferencesKey("step_cadence_variability_pct")
        val CADENCE_PERIOD = intPreferencesKey("step_cadence_period_sec")
        val ROOT_PACKAGES = stringPreferencesKey("root_injected_packages")
        val HISTORY_LIMIT = intPreferencesKey("history_limit")
        val KEEP_ON = booleanPreferencesKey("screen_keep_on")
        val LOW_POWER = booleanPreferencesKey("low_power_mode")
        val THEME = stringPreferencesKey("theme")
        val LANGUAGE = stringPreferencesKey("language")
        val NETWORK_TOO = booleanPreferencesKey("network_provider_too")
        val ALTITUDE = doublePreferencesKey("altitude_m")
        val SATELLITES = intPreferencesKey("satellites")
        val SINE_CURVE = booleanPreferencesKey("sine_speed_curve")
        val MAP_PROVIDER = stringPreferencesKey("map_provider")
        val AMAP_CONSENT = booleanPreferencesKey("amap_consent")
        val MAP_SATELLITE = booleanPreferencesKey("map_satellite")
        val COMPATIBILITY = booleanPreferencesKey("compatibility_format")
        val ROOT_SU_PATH = stringPreferencesKey("root_su_path")
        val ROOT_SU_MODE = stringPreferencesKey("root_su_mode")
        val SPEED_UNIT = stringPreferencesKey("speed_unit")
        val SPEED_PROFILE = stringPreferencesKey("speed_profile")
        val SPEED_FLUCT_MODE = stringPreferencesKey("speed_fluctuation_mode")
        val SPEED_VARIABILITY = intPreferencesKey("speed_variability_pct")
        val SPEED_PERIOD = intPreferencesKey("speed_fluctuation_period_sec")
        val SPEED_MIN = doublePreferencesKey("speed_min_mps")
        val SPEED_MAX = doublePreferencesKey("speed_max_mps")
        val SPEED_KEEP_AVG = booleanPreferencesKey("speed_keep_average")
        val ELEVATION_PROFILE = stringPreferencesKey("elevation_profile")
        val GRADE_COUPLING = booleanPreferencesKey("grade_speed_coupling")
        val WARMUP_ON = booleanPreferencesKey("warmup_enabled")
        val FATIGUE_ON = booleanPreferencesKey("fatigue_enabled")
        val CORNER_SLOW_ON = booleanPreferencesKey("corner_slowdown_enabled")
        val RANDOM_STOPS_ON = booleanPreferencesKey("random_stops_enabled")
        val MOTION_PRESET = stringPreferencesKey("motion_preset_id")
        val USE_RECORDED_ROUTE_SPEED = booleanPreferencesKey("use_recorded_route_speed")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            engineId = p[Keys.ENGINE] ?: "provider",
            simIntervalMs = p[Keys.INTERVAL] ?: 1000L,
            gpsAccuracyM = p[Keys.ACCURACY] ?: 3.0,
            jitterEnabled = p[Keys.JITTER_ON] ?: false,
            jitterMeters = p[Keys.JITTER_M] ?: 0.0,
            routeSpeedMps = p[Keys.ROUTE_SPEED] ?: 1.4,
            stepCadenceSpm = p[Keys.CADENCE] ?: 0,
            stepCadenceVariabilityPercent = p[Keys.CADENCE_VARIABILITY]
                ?: SimConfig.DEFAULT_STEP_CADENCE_VARIABILITY,
            stepCadencePeriodSec = p[Keys.CADENCE_PERIOD] ?: SimConfig.DEFAULT_STEP_CADENCE_PERIOD_SEC,
            rootInjectedPackages = parsePackages(p[Keys.ROOT_PACKAGES]),
            historyLimit = p[Keys.HISTORY_LIMIT] ?: 100,
            screenKeepOn = p[Keys.KEEP_ON] ?: false,
            lowPowerMode = p[Keys.LOW_POWER] ?: false,
            theme = p[Keys.THEME] ?: "system",
            language = p[Keys.LANGUAGE] ?: "system",
            networkProviderToo = p[Keys.NETWORK_TOO] ?: false,
            altitudeM = p[Keys.ALTITUDE] ?: 0.0,
            satellites = p[Keys.SATELLITES] ?: 12,
            sineSpeedCurve = p[Keys.SINE_CURVE] ?: true,
            mapProvider = p[Keys.MAP_PROVIDER] ?: "amap",
            amapConsent = p[Keys.AMAP_CONSENT] ?: false,
            mapSatellite = p[Keys.MAP_SATELLITE] ?: false,
            compatibilityMode = p[Keys.COMPATIBILITY] ?: false,
            rootSuPath = p[Keys.ROOT_SU_PATH] ?: "",
            rootSuMode = RootSuMode.parse(p[Keys.ROOT_SU_MODE]),
            speedUnit = SpeedUnit.parse(p[Keys.SPEED_UNIT]).id,
            speedProfile = SpeedProfile.parse(p[Keys.SPEED_PROFILE], legacySine = false).id,
            speedFluctuationMode = SpeedFluctuationMode.parse(p[Keys.SPEED_FLUCT_MODE]).id,
            speedVariabilityPercent = (p[Keys.SPEED_VARIABILITY] ?: 5).coerceIn(0, 40),
            speedFluctuationPeriodSec = (p[Keys.SPEED_PERIOD] ?: 60).coerceIn(15, 300),
            speedMinMps = (p[Keys.SPEED_MIN] ?: 1.2).coerceIn(0.1, 30.0),
            speedMaxMps = (p[Keys.SPEED_MAX] ?: 1.6).coerceIn(0.1, 30.0),
            speedKeepAverage = p[Keys.SPEED_KEEP_AVG] ?: true,
            elevationProfile = ElevationProfile.parse(p[Keys.ELEVATION_PROFILE]).id,
            gradeSpeedCoupling = p[Keys.GRADE_COUPLING] ?: false,
            warmupEnabled = p[Keys.WARMUP_ON] ?: false,
            fatigueEnabled = p[Keys.FATIGUE_ON] ?: false,
            cornerSlowdownEnabled = p[Keys.CORNER_SLOW_ON] ?: false,
            randomStopsEnabled = p[Keys.RANDOM_STOPS_ON] ?: false,
            motionPresetId = p[Keys.MOTION_PRESET] ?: "custom",
            useRecordedRouteSpeed = p[Keys.USE_RECORDED_ROUTE_SPEED] ?: false,
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
        )
    }

    suspend fun setEngine(id: String) {
        require(id in AppSettings.ENGINE_IDS) { "unknown engine: $id" }
        store.edit { it[Keys.ENGINE] = id }
    }

    suspend fun setInterval(ms: Long) {
        require(ms in 200..2000) { "interval out of range: $ms" }
        store.edit { it[Keys.INTERVAL] = ms }
    }

    suspend fun setAccuracy(m: Double) {
        require(m in 1.0..50.0) { "accuracy out of range: $m" }
        store.edit { it[Keys.ACCURACY] = m }
    }

    suspend fun setJitter(enabled: Boolean, meters: Double) {
        require(meters in 0.0..SimConfigMaxJitter) { "jitter out of range: $meters" }
        store.edit {
            it[Keys.JITTER_ON] = enabled
            it[Keys.JITTER_M] = meters
        }
    }

    suspend fun setRouteSpeed(mps: Double) {
        require(mps in 0.1..30.0) { "speed out of range: $mps" }
        store.edit { it[Keys.ROUTE_SPEED] = mps }
    }

    suspend fun setLowPowerMode(enabled: Boolean) {
        store.edit { it[Keys.LOW_POWER] = enabled }
    }

    suspend fun setHistoryLimit(limit: Int) {
        require(limit in 10..1000) { "history limit out of range: $limit" }
        store.edit { it[Keys.HISTORY_LIMIT] = limit }
    }

    suspend fun setScreenKeepOn(on: Boolean) = store.edit { it[Keys.KEEP_ON] = on }

    suspend fun setTheme(theme: String) {
        require(theme in listOf("system", "light", "dark")) { "未知主题" }
        store.edit { it[Keys.THEME] = theme }
    }

    suspend fun setNetworkProviderToo(too: Boolean) =
        store.edit { it[Keys.NETWORK_TOO] = too }

    suspend fun setAltitude(m: Double) {
        require(m in -500.0..9000.0) { "altitude out of range: $m" }
        store.edit { it[Keys.ALTITUDE] = m }
    }

    suspend fun setSatellites(n: Int) {
        require(n in 0..64) { "satellites out of range: $n" }
        store.edit { it[Keys.SATELLITES] = n }
    }

    /** 步频（步/分）：0 = 按速度自动推算，1..300 = 固定步频。 */
    suspend fun setStepCadence(spm: Int) {
        require(spm in SimConfig.STEP_CADENCE_AUTO..SimConfig.MAX_STEP_CADENCE_SPM) {
            "step cadence out of range: $spm"
        }
        store.edit { it[Keys.CADENCE] = spm }
    }

    /** 步频浮动幅度（百分比）：0..30，0 = 完全恒定。 */
    suspend fun setRootInjectedPackages(packages: Set<String>) {
        store.edit { it[Keys.ROOT_PACKAGES] = packages.sorted().joinToString(",") }
    }

    suspend fun rememberRootInjectedPackage(packageName: String) {
        val trimmed = packageName.trim()
        if (!ROOT_PACKAGE.matches(trimmed)) return
        val current = parsePackages(store.data.first()[Keys.ROOT_PACKAGES])
        if (trimmed in current) return
        store.edit { it[Keys.ROOT_PACKAGES] = (current + trimmed).sorted().joinToString(",") }
    }

    suspend fun setStepCadenceVariability(percent: Int) {
        require(percent in 0..SimConfig.MAX_STEP_CADENCE_VARIABILITY) {
            "step cadence variability out of range: $percent"
        }
        store.edit { it[Keys.CADENCE_VARIABILITY] = percent }
    }

    /** 步频浮动周期（秒）：10..120。 */
    suspend fun setStepCadencePeriod(seconds: Int) {
        require(seconds in SimConfig.MIN_STEP_CADENCE_PERIOD_SEC..SimConfig.MAX_STEP_CADENCE_PERIOD_SEC) {
            "step cadence period out of range: $seconds"
        }
        store.edit { it[Keys.CADENCE_PERIOD] = seconds }
    }

    suspend fun setSineCurve(on: Boolean) = store.edit {
        it[Keys.SINE_CURVE] = on
        it[Keys.SPEED_PROFILE] = if (on) SpeedProfile.SINE.id else SpeedProfile.CONSTANT.id
    }

    suspend fun setSpeedUnit(unit: SpeedUnit) = store.edit {
        it[Keys.SPEED_UNIT] = unit.id
    }

    suspend fun setSpeedProfile(profile: SpeedProfile) = store.edit {
        it[Keys.SPEED_PROFILE] = profile.id
        it[Keys.SINE_CURVE] = (profile == SpeedProfile.SINE)
        it[Keys.MOTION_PRESET] = "custom"
    }

    suspend fun setSpeedFluctuationMode(mode: SpeedFluctuationMode) = store.edit {
        it[Keys.SPEED_FLUCT_MODE] = mode.id
        it[Keys.MOTION_PRESET] = "custom"
    }

    suspend fun setSpeedVariabilityPercent(percent: Int) {
        require(percent in 0..40) { "speed variability out of range: $percent" }
        store.edit {
            it[Keys.SPEED_VARIABILITY] = percent
            it[Keys.MOTION_PRESET] = "custom"
        }
    }

    suspend fun setSpeedFluctuationPeriodSec(seconds: Int) {
        require(seconds in 15..300) { "speed fluctuation period out of range: $seconds" }
        store.edit {
            it[Keys.SPEED_PERIOD] = seconds
            it[Keys.MOTION_PRESET] = "custom"
        }
    }

    suspend fun setSpeedRange(minMps: Double, maxMps: Double) {
        val lo = minOf(minMps, maxMps).coerceIn(0.1, 30.0)
        val hi = maxOf(minMps, maxMps).coerceIn(lo, 30.0)
        store.edit {
            it[Keys.SPEED_MIN] = lo
            it[Keys.SPEED_MAX] = hi
            it[Keys.MOTION_PRESET] = "custom"
        }
    }

    suspend fun setSpeedKeepAverage(keep: Boolean) = store.edit {
        it[Keys.SPEED_KEEP_AVG] = keep
        it[Keys.MOTION_PRESET] = "custom"
    }

    suspend fun setElevationProfile(profile: ElevationProfile) = store.edit {
        it[Keys.ELEVATION_PROFILE] = profile.id
        it[Keys.MOTION_PRESET] = "custom"
    }

    suspend fun setGradeSpeedCoupling(enabled: Boolean) = store.edit {
        it[Keys.GRADE_COUPLING] = enabled
        it[Keys.MOTION_PRESET] = "custom"
    }

    suspend fun setWarmupEnabled(enabled: Boolean) = store.edit {
        it[Keys.WARMUP_ON] = enabled
        it[Keys.MOTION_PRESET] = "custom"
    }

    suspend fun setFatigueEnabled(enabled: Boolean) = store.edit {
        it[Keys.FATIGUE_ON] = enabled
        it[Keys.MOTION_PRESET] = "custom"
    }

    suspend fun setCornerSlowdownEnabled(enabled: Boolean) = store.edit {
        it[Keys.CORNER_SLOW_ON] = enabled
        it[Keys.MOTION_PRESET] = "custom"
    }

    suspend fun setRandomStopsEnabled(enabled: Boolean) = store.edit {
        it[Keys.RANDOM_STOPS_ON] = enabled
        it[Keys.MOTION_PRESET] = "custom"
    }

    /** 原子应用一套运动场景预设（散步/健走/慢跑/节奏跑/间歇跑）。 */
    suspend fun applyMotionPreset(preset: com.geostep.core.model.MotionPreset) = store.edit {
        val c = preset.config
        it[Keys.MOTION_PRESET] = c.id
        it[Keys.ROUTE_SPEED] = c.speedMps.coerceIn(0.1, 30.0)
        it[Keys.SPEED_PROFILE] = c.speedProfile.id
        it[Keys.SINE_CURVE] = (c.speedProfile == SpeedProfile.SINE)
        it[Keys.SPEED_FLUCT_MODE] = c.fluctuationMode.id
        it[Keys.SPEED_VARIABILITY] = c.variabilityPercent.coerceIn(0, 40)
        it[Keys.SPEED_PERIOD] = c.periodSec.coerceIn(15, 300)
        it[Keys.SPEED_MIN] = c.minSpeedMps.coerceIn(0.1, 30.0)
        it[Keys.SPEED_MAX] = c.maxSpeedMps.coerceIn(c.minSpeedMps.coerceIn(0.1, 30.0), 30.0)
        it[Keys.SPEED_KEEP_AVG] = c.keepAverageSpeed
        it[Keys.ELEVATION_PROFILE] = c.elevationProfile.id
        it[Keys.GRADE_COUPLING] = c.gradeSpeedCoupling
        it[Keys.WARMUP_ON] = c.warmupEnabled
        it[Keys.FATIGUE_ON] = c.fatigueEnabled
        it[Keys.CORNER_SLOW_ON] = c.cornerSlowdownEnabled
        it[Keys.RANDOM_STOPS_ON] = c.randomStopsEnabled
        it[Keys.JITTER_ON] = c.jitterEnabled
        it[Keys.JITTER_M] = c.jitterMeters.coerceIn(0.0, SimConfigMaxJitter)
        it[Keys.CADENCE] = c.cadenceSpm.coerceIn(0, SimConfig.MAX_STEP_CADENCE_SPM)
        it[Keys.CADENCE_VARIABILITY] = c.cadenceVariabilityPercent.coerceIn(0, SimConfig.MAX_STEP_CADENCE_VARIABILITY)
    }

    suspend fun setUseRecordedRouteSpeed(use: Boolean) = store.edit {
        it[Keys.USE_RECORDED_ROUTE_SPEED] = use
    }

    suspend fun setOnboardingCompleted(completed: Boolean) = store.edit {
        it[Keys.ONBOARDING_COMPLETED] = completed
    }

    suspend fun setMapProvider(id: String) {
        require(id in listOf("osm", "amap")) { "未知地图服务" }
        store.edit { it[Keys.MAP_PROVIDER] = id }
    }
    suspend fun setAmapConsent(agreed: Boolean) = store.edit {
        it[Keys.AMAP_CONSENT] = agreed
        it[Keys.MAP_PROVIDER] = if (agreed) "amap" else "osm"
    }
    suspend fun setMapSatellite(on: Boolean) = store.edit { it[Keys.MAP_SATELLITE] = on }
    suspend fun setCompatibilityMode(on: Boolean) = store.edit { it[Keys.COMPATIBILITY] = on }

    suspend fun setRootSuPath(path: String, mode: RootSuMode? = null) {
        val normalized = RootSuPath.normalize(path)
        store.edit {
            it[Keys.ROOT_SU_PATH] = normalized
            if (mode != null) it[Keys.ROOT_SU_MODE] = mode.name
        }
    }

    fun exportJson(settings: AppSettings): String = SettingsJson.encode(settings)

    /** Validate the entire document before one atomic edit. Engine selection is never imported. */
    suspend fun importJson(json: String) {
        val value = SettingsJson.decode(json)
        store.edit {
            it[Keys.INTERVAL] = value.simIntervalMs
            it[Keys.ACCURACY] = value.gpsAccuracyM
            it[Keys.JITTER_ON] = value.jitterEnabled
            it[Keys.JITTER_M] = value.jitterMeters
            it[Keys.ROUTE_SPEED] = value.routeSpeedMps
            it[Keys.CADENCE] = value.stepCadenceSpm
            it[Keys.CADENCE_VARIABILITY] = value.stepCadenceVariabilityPercent
            it[Keys.CADENCE_PERIOD] = value.stepCadencePeriodSec
            it[Keys.HISTORY_LIMIT] = value.historyLimit
            it[Keys.KEEP_ON] = value.screenKeepOn
            it[Keys.LOW_POWER] = value.lowPowerMode
            it[Keys.THEME] = value.theme
            it[Keys.LANGUAGE] = value.language
            it[Keys.NETWORK_TOO] = value.networkProviderToo
            it[Keys.ALTITUDE] = value.altitudeM
            it[Keys.SATELLITES] = value.satellites
            it[Keys.SINE_CURVE] = value.sineSpeedCurve
            it[Keys.SPEED_UNIT] = value.speedUnit
            it[Keys.SPEED_PROFILE] = value.speedProfile
            it[Keys.SPEED_FLUCT_MODE] = value.speedFluctuationMode
            it[Keys.SPEED_VARIABILITY] = value.speedVariabilityPercent
            it[Keys.SPEED_PERIOD] = value.speedFluctuationPeriodSec
            it[Keys.SPEED_MIN] = value.speedMinMps
            it[Keys.SPEED_MAX] = value.speedMaxMps
            it[Keys.SPEED_KEEP_AVG] = value.speedKeepAverage
            it[Keys.ELEVATION_PROFILE] = value.elevationProfile
            it[Keys.GRADE_COUPLING] = value.gradeSpeedCoupling
            it[Keys.WARMUP_ON] = value.warmupEnabled
            it[Keys.FATIGUE_ON] = value.fatigueEnabled
            it[Keys.CORNER_SLOW_ON] = value.cornerSlowdownEnabled
            it[Keys.RANDOM_STOPS_ON] = value.randomStopsEnabled
            it[Keys.MOTION_PRESET] = value.motionPresetId
            it[Keys.USE_RECORDED_ROUTE_SPEED] = value.useRecordedRouteSpeed
        }
    }

    companion object {
        const val SimConfigMaxJitter = 50.0
    }
}

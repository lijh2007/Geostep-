package com.geostep.app.sim

import com.geostep.core.data.prefs.AppSettings
import com.geostep.core.engine.Clock
import com.geostep.core.engine.SimLogger
import com.geostep.core.engine.SimulationSession
import com.geostep.core.model.*
import com.geostep.core.route.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Owns movement and serializes mode changes. Pausing keeps a stationary mock fix alive. */
class SimController(
    private val session: SimulationSession,
    private val clock: Clock,
    private val log: SimLogger,
    private val scope: CoroutineScope,
) {
    enum class Mode { FIXED, ROUTE, JOYSTICK }
    data class SimUiState(
        val engineState: EngineState = EngineState.Idle,
        val mode: Mode = Mode.FIXED,
        val currentPosition: LatLng? = null,
        val routeProgress: Double = 0.0,
        val currentSpeedMps: Double = 0.0,
        val joystickActive: Boolean = false,
        val paused: Boolean = false,
        val routeDistanceM: Double = 0.0,
        val routePoints: List<LatLng> = emptyList(),
        val targetSpeedMps: Double = 0.0,
        val measuredSpeedMps: Double = 0.0,
        val averageSpeedMps: Double = 0.0,
        val sessionMovedMeters: Double = 0.0,
        val sessionMovingSeconds: Double = 0.0,
        val effectiveCadenceSpm: Int = 0,
    )
    private val _ui = MutableStateFlow(SimUiState())
    val ui: StateFlow<SimUiState> = _ui
    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val notices: SharedFlow<String> = _notices
    private val commands = Mutex()
    @Volatile private var settings = AppSettings()
    @Volatile var joystick = JoystickVector(0f, 0f)
        private set
    private var routeSim: RouteSimulator? = null
    private var routeDetails: List<RoutePoint> = emptyList()
    private var routeDistances = doubleArrayOf()
    private var fixedPosition: LatLng? = null
    private var joystickMover: JoystickMover? = null
    private var joystickSpeed = 0.0
    private var jitterWalker: JitterWalker? = null
    private var jitterRadius = -1.0
    private var prevEmittedPos: LatLng? = null
    private var sessionMovedMeters = 0.0
    private var sessionMovingSeconds = 0.0
    private var smoothedMeasuredMps = 0.0
    private var tickJob: Job? = null

    init {
        scope.launch {
            session.state.collect { state ->
                _ui.update { it.copy(engineState = state,
                    currentSpeedMps = if (state == EngineState.Idle) 0.0 else it.currentSpeedMps,
                    measuredSpeedMps = if (state == EngineState.Idle) 0.0 else it.measuredSpeedMps,
                    targetSpeedMps = if (state == EngineState.Idle) 0.0 else it.targetSpeedMps,
                    effectiveCadenceSpm = if (state == EngineState.Idle) 0 else it.effectiveCadenceSpm,
                    paused = if (state == EngineState.Idle) false else it.paused,
                    joystickActive = if (state == EngineState.Idle) false else it.joystickActive) }
            }
        }
    }

    fun updateSettings(value: AppSettings) { settings = value }
    fun reportError(message: String) {
        log.log(0, SimLogger.ERROR, "SimController", message)
        _notices.tryEmit(message)
    }
    fun setJoystick(vector: JoystickVector) {
        joystick = vector
        _ui.update { it.copy(joystickActive = !vector.isIdle && !it.paused) }
    }

    private suspend fun prepareMode(): Boolean {
        stopTick()
        val state = session.state.value
        if (state is EngineState.Starting || state is EngineState.Stopping) return false
        if (state != EngineState.Idle) session.requestStop()
        if (session.state.value != EngineState.Idle) {
            reportError("上一次模拟尚未停止，请重试停止后再切换模式")
            return false
        }
        joystick = JoystickVector(0f, 0f)
        return true
    }

    suspend fun startFixed(pos: LatLng) = commands.withLock {
        if (!prepareMode()) return@withLock SimulationSession.RequestOutcome.REJECTED
        fixedPosition = pos
        routeSim = null
        joystickMover = null
        resetTelemetry(pos)
        _ui.update { it.copy(mode = Mode.FIXED, currentPosition = pos, routeProgress = 0.0,
            routeDistanceM = 0.0, routePoints = emptyList(), paused = false, currentSpeedMps = 0.0,
            targetSpeedMps = 0.0, measuredSpeedMps = 0.0, averageSpeedMps = 0.0,
            sessionMovedMeters = 0.0, sessionMovingSeconds = 0.0, effectiveCadenceSpm = 0) }
        val nowNanos = clock.elapsedRealtimeNanos()
        val nowMs = clock.currentTimeMillis()
        start(buildConfig(pos, 0.0, 0f, nowNanos, nowMs))
    }

    suspend fun startRoute(points: List<LatLng>, mode: RouteMode, speedMps: Double,
                           details: List<RoutePoint> = emptyList()) = commands.withLock {
        require(points.size >= 2) { "路线至少需要两个点" }
        val total = points.zipWithNext().sumOf { (a, b) -> a.distanceTo(b) }
        require(total > 0.01) { "路线至少需要两个不同的位置" }
        if (!prepareMode()) return@withLock SimulationSession.RequestOutcome.REJECTED
        settings = settings.copy(routeSpeedMps = speedMps)
        routeDetails = details.takeIf { it.size == points.size } ?: emptyList()
        routeDistances = DoubleArray(points.size)
        for (i in 1 until points.size) routeDistances[i] = routeDistances[i - 1] + points[i - 1].distanceTo(points[i])
        val simulator = RouteSimulator(points, { progress ->
            val speed = if (settings.useRecordedRouteSpeed) {
                val index = segmentIndex(progress)
                val recorded = routeDetails.getOrNull(index + 1)?.speedMps
                recorded?.takeIf { it.isFinite() && it > 0 }?.coerceAtMost(100.0) ?: settings.routeSpeedMps
            } else {
                settings.routeSpeedMps
            }
            when (SpeedProfile.parse(settings.speedProfile)) {
                SpeedProfile.CONSTANT -> speed
                SpeedProfile.NATURAL -> SpeedCurves.naturalCruise(speed)(progress)
                SpeedProfile.SINE -> SpeedCurves.sine(speed, (total * 0.15).coerceIn(5.0, 100.0), total)(progress)
            }
        }, mode)
        routeSim = simulator
        fixedPosition = null
        joystickMover = null
        val startPos = points.first()
        val initialSpeed = simulator.currentSpeed()
        val initialBearing = simulator.bearing()
        resetTelemetry(startPos)
        val initialCadence = StepCadence.effective(initialSpeed.toFloat(), settings.stepCadenceSpm)
        _ui.update { it.copy(mode = Mode.ROUTE, currentPosition = startPos, routeProgress = 0.0,
            routeDistanceM = total, routePoints = points, paused = false, currentSpeedMps = initialSpeed,
            targetSpeedMps = settings.routeSpeedMps, measuredSpeedMps = initialSpeed, averageSpeedMps = 0.0,
            sessionMovedMeters = 0.0, sessionMovingSeconds = 0.0, effectiveCadenceSpm = initialCadence) }
        val nowNanos = clock.elapsedRealtimeNanos()
        val nowMs = clock.currentTimeMillis()
        start(buildConfig(startPos, initialSpeed, initialBearing, nowNanos, nowMs).copy(
            altitude = routeDetails.firstOrNull()?.altitude ?: settings.altitudeM))
    }

    suspend fun startJoystick(origin: LatLng, speedMps: Double) = commands.withLock {
        if (!prepareMode()) return@withLock SimulationSession.RequestOutcome.REJECTED
        settings = settings.copy(routeSpeedMps = speedMps)
        joystickSpeed = speedMps
        joystickMover = JoystickMover(speedMps)
        routeSim = null
        fixedPosition = null
        resetTelemetry(origin)
        _ui.update { it.copy(mode = Mode.JOYSTICK, currentPosition = origin, paused = false,
            routeProgress = 0.0, routePoints = emptyList(), routeDistanceM = 0.0, currentSpeedMps = 0.0,
            targetSpeedMps = speedMps, measuredSpeedMps = 0.0, averageSpeedMps = 0.0,
            sessionMovedMeters = 0.0, sessionMovingSeconds = 0.0, effectiveCadenceSpm = 0) }
        val nowNanos = clock.elapsedRealtimeNanos()
        val nowMs = clock.currentTimeMillis()
        start(buildConfig(origin, 0.0, 0f, nowNanos, nowMs))
    }

    private suspend fun start(cfg: SimConfig): SimulationSession.RequestOutcome {
        val result = session.requestStart(cfg)
        _ui.update { it.copy(engineState = session.state.value) }
        if (session.state.value is EngineState.Running) onRunning()
        return result
    }

    suspend fun pause() = commands.withLock {
        if (session.state.value !is EngineState.Running) return@withLock
        stopTick()
        _ui.update { it.copy(paused = true, currentSpeedMps = 0.0, measuredSpeedMps = 0.0,
            effectiveCadenceSpm = 0, joystickActive = false) }
        joystick = JoystickVector(0f, 0f)
        tickOnce(0.0, clock.elapsedRealtimeNanos(), clock.currentTimeMillis())
        onRunning()
    }

    suspend fun resume() = commands.withLock {
        if (session.state.value !is EngineState.Running) return@withLock
        stopTick()
        _ui.update { it.copy(paused = false) }
        onRunning()
    }

    suspend fun stop() = commands.withLock {
        stopTick()
        joystick = JoystickVector(0f, 0f)
        _ui.update { it.copy(currentSpeedMps = 0.0, measuredSpeedMps = 0.0, effectiveCadenceSpm = 0, joystickActive = false) }
        var result = session.requestStop()
        repeat(35) {
            if (result == SimulationSession.RequestOutcome.IN_PROGRESS) {
                delay(100)
                result = session.requestStop()
            }
        }
        _ui.update { it.copy(engineState = session.state.value) }
        if (session.state.value is EngineState.Running) reportError("停止尚未确认，正在重试；请留意模拟状态")
        result
    }

    @Synchronized fun onRunning() {
        if (tickJob?.isActive == true || session.state.value !is EngineState.Running) return
        tickJob = scope.launch {
            var lastNanos = clock.elapsedRealtimeNanos()
            var nextTickMs = clock.elapsedRealtime()
            while (isActive && session.state.value is EngineState.Running) {
                val intervalMs = com.geostep.app.ui.Perf.tickIntervalMs(settings.simIntervalMs, settings.lowPowerMode)
                nextTickMs += intervalMs
                val sleepMs = nextTickMs - clock.elapsedRealtime()
                if (sleepMs > 0L) delay(sleepMs)
                val nowMs = clock.currentTimeMillis()
                val nowElMs = clock.elapsedRealtime()
                if (nowElMs - nextTickMs > intervalMs * 2L) nextTickMs = nowElMs
                val nowNanos = clock.elapsedRealtimeNanos()
                val dt = (nowNanos - lastNanos) / 1_000_000_000.0
                lastNanos = nowNanos
                if (dt > 0.0 && session.state.value is EngineState.Running) {
                    try { tickOnce(dt, nowNanos, nowMs) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: Exception) {
                        reportError("位置更新失败：${error.message}")
                        session.requestStop()
                        break
                    }
                }
            }
        }
    }

    private suspend fun stopTick() {
        val job = tickJob
        tickJob = null
        job?.cancelAndJoin()
    }

    private suspend fun tickOnce(dt: Double, nowNanos: Long, nowMs: Long) {
        val state = session.state.value as? EngineState.Running ?: return
        val ui = _ui.value
        val cfg = if (ui.paused) {
            buildConfig(ui.currentPosition ?: state.cfg.position, 0.0, state.cfg.bearingDeg, nowNanos, nowMs).copy(
                altitude = if (ui.mode == Mode.ROUTE) routeAltitude(routeSim?.progress ?: 0.0) else settings.altitudeM)
        } else when (ui.mode) {
            Mode.FIXED -> {
                val base = fixedPosition ?: return
                val emitted = jitterMotionAware(base, prevEmittedPos, state.cfg.bearingDeg, 0.0, dt)
                prevEmittedPos = emitted
                buildConfig(emitted, 0.0, state.cfg.bearingDeg, nowNanos, nowMs)
            }
            Mode.ROUTE -> {
                val route = routeSim ?: return
                val step = route.advanceStep(dt)
                val emitted = jitterMotionAware(step.position, prevEmittedPos, step.bearingDeg, step.averageSpeedMps, dt)
                val stepDist = if (dt > 0.0) (prevEmittedPos?.distanceTo(emitted) ?: step.distanceMovedMeters) else 0.0
                val instantMeasured = if (dt > 0.0 && !step.finished) stepDist / dt else 0.0
                if (dt > 0.0 && !step.finished && stepDist > 0.0) {
                    sessionMovedMeters += stepDist
                    sessionMovingSeconds += dt
                    smoothedMeasuredMps = if (smoothedMeasuredMps <= 0.0) instantMeasured
                    else smoothedMeasuredMps * 0.6 + instantMeasured * 0.4
                } else if (step.finished) {
                    smoothedMeasuredMps = 0.0
                }
                prevEmittedPos = emitted
                val reportSpeed = if (step.finished) 0.0 else if (settings.jitterEnabled) instantMeasured else step.averageSpeedMps
                val avgSession = if (sessionMovingSeconds > 0.0) sessionMovedMeters / sessionMovingSeconds else 0.0
                _ui.update {
                    it.copy(
                        routeProgress = (route.progress / route.totalDistance).coerceIn(0.0, 1.0),
                        targetSpeedMps = if (step.finished) 0.0 else settings.routeSpeedMps,
                        measuredSpeedMps = if (step.finished) 0.0 else smoothedMeasuredMps,
                        averageSpeedMps = avgSession,
                        sessionMovedMeters = sessionMovedMeters,
                        sessionMovingSeconds = sessionMovingSeconds,
                    )
                }
                buildConfig(emitted, reportSpeed, step.bearingDeg, nowNanos, nowMs).copy(
                    altitude = routeAltitude(route.progress))
            }
            Mode.JOYSTICK -> {
                val mover = joystickMover ?: return
                if (joystickSpeed != settings.routeSpeedMps) {
                    joystickSpeed = settings.routeSpeedMps
                    mover.updateMaxSpeed(joystickSpeed)
                }
                val basePos = mover.advance(ui.currentPosition ?: return, joystick, dt)
                val stepSpeed = mover.lastStepSpeed()
                val emitted = jitterMotionAware(basePos, prevEmittedPos, mover.currentBearing(), stepSpeed, dt)
                val stepDist = if (dt > 0.0) (prevEmittedPos?.distanceTo(emitted) ?: (stepSpeed * dt)) else 0.0
                val instantMeasured = if (dt > 0.0) stepDist / dt else 0.0
                if (dt > 0.0 && stepDist > 0.0) {
                    sessionMovedMeters += stepDist
                    sessionMovingSeconds += dt
                    smoothedMeasuredMps = if (smoothedMeasuredMps <= 0.0) instantMeasured
                    else smoothedMeasuredMps * 0.6 + instantMeasured * 0.4
                } else if (stepSpeed == 0.0) {
                    smoothedMeasuredMps = 0.0
                }
                prevEmittedPos = emitted
                val reportSpeed = if (settings.jitterEnabled) instantMeasured else stepSpeed
                val avgSession = if (sessionMovingSeconds > 0.0) sessionMovedMeters / sessionMovingSeconds else 0.0
                _ui.update {
                    it.copy(
                        targetSpeedMps = settings.routeSpeedMps,
                        measuredSpeedMps = smoothedMeasuredMps,
                        averageSpeedMps = avgSession,
                        sessionMovedMeters = sessionMovedMeters,
                        sessionMovingSeconds = sessionMovingSeconds,
                    )
                }
                buildConfig(emitted, reportSpeed, mover.currentBearing(), nowNanos, nowMs)
            }
        }
        session.tick(cfg)
        if (session.state.value is EngineState.Running) {
            val effCadence = StepCadence.effective(cfg.speedMps, cfg.stepCadenceSpm)
            _ui.update {
                it.copy(
                    currentPosition = cfg.position,
                    currentSpeedMps = cfg.speedMps.toDouble(),
                    effectiveCadenceSpm = effCadence,
                )
            }
        }
    }

    private fun segmentIndex(progress: Double): Int {
        val found = routeDistances.binarySearch(progress)
        return (if (found >= 0) found else -found - 2).coerceIn(0, (routeDistances.size - 2).coerceAtLeast(0))
    }

    private fun routeAltitude(progress: Double): Double {
        val i = segmentIndex(progress)
        val a = routeDetails.getOrNull(i)?.altitude ?: return settings.altitudeM
        val b = routeDetails.getOrNull(i + 1)?.altitude ?: a
        val length = routeDistances[i + 1] - routeDistances[i]
        val t = if (length > 0) ((progress - routeDistances[i]) / length).coerceIn(0.0, 1.0) else 0.0
        return a + (b - a) * t
    }

    private fun resetTelemetry(origin: LatLng) {
        prevEmittedPos = origin
        sessionMovedMeters = 0.0
        sessionMovingSeconds = 0.0
        smoothedMeasuredMps = 0.0
    }

    private fun jitterMotionAware(
        base: LatLng,
        previousEmitted: LatLng?,
        bearingDeg: Float,
        targetSpeedMps: Double,
        dt: Double,
    ): LatLng {
        val radius = if (settings.jitterEnabled) settings.jitterMeters else 0.0
        if (radius != jitterRadius) { jitterRadius = radius; jitterWalker = JitterWalker(radius) }
        return jitterWalker?.applyMotionAware(base, previousEmitted, bearingDeg, targetSpeedMps, dt) ?: base
    }

    private fun buildConfig(
        pos: LatLng,
        speed: Double,
        bearing: Float,
        fixElapsedNanos: Long = 0L,
        fixTimeMs: Long = 0L,
    ) = SimConfig(
        position = pos, altitude = settings.altitudeM, speedMps = speed.toFloat(), bearingDeg = bearing,
        accuracyM = settings.gpsAccuracyM.toFloat(), satellites = settings.satellites,
        stepCadenceSpm = settings.stepCadenceSpm,
        stepCadenceVariabilityPercent = settings.stepCadenceVariabilityPercent,
        stepCadencePeriodSec = settings.stepCadencePeriodSec,
        jitterEnabled = settings.jitterEnabled, jitterMeters = settings.jitterMeters,
        networkProviderToo = settings.networkProviderToo,
        reportMock = !settings.compatibilityMode,
        reportIntervalMs = com.geostep.app.ui.Perf.tickIntervalMs(settings.simIntervalMs, settings.lowPowerMode),
        fixElapsedRealtimeNanos = fixElapsedNanos,
        fixTimeMs = fixTimeMs,
    )
    fun recentLogs(): List<SimLogger.LogLine> = log.recent()
}

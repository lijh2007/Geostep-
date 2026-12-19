package com.geostep.core.route

import com.geostep.core.model.ElevationProfile
import com.geostep.core.model.LatLng
import com.geostep.core.model.MotionPhase
import com.geostep.core.model.RoutePoint
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class RealismModulesTest {

    @Test fun `naturalCruise supports wider 40 percent range and randomWalk stays bounded`() {
        val nat = SpeedCurves.naturalCruise(3.0, variabilityRatio = 0.35, cycleMeters = 120.0)
        val natSamples = (0..120).map { nat(it.toDouble()) }
        assertThat(natSamples.max() - natSamples.min()).isGreaterThan(1.2)

        val walk = SpeedCurves.randomWalk(2.8, variabilityRatio = 0.15, cycleMeters = 150.0)
        val walkSamples = (0..500 step 5).map { walk(it.toDouble()) }
        assertThat(walkSamples.min()).isAtLeast(2.8 * 0.85 - 0.01)
        assertThat(walkSamples.max()).isAtMost(2.8 * 1.15 + 0.01)
        assertThat(walkSamples.distinct().size).isGreaterThan(20)
    }

    @Test fun `intervalCruise alternates cleanly between surge and recovery`() {
        val curve = SpeedCurves.intervalCruise(lowMps = 2.8, highMps = 4.5, cycleMeters = 200.0, dutyRatio = 0.4)
        assertThat(curve(40.0)).isWithin(0.05).of(4.5)
        assertThat(curve(140.0)).isWithin(0.05).of(2.8)
        assertThat(SpeedCurves.isIntervalSurge(40.0, 200.0, 0.4)).isTrue()
        assertThat(SpeedCurves.isIntervalSurge(140.0, 200.0, 0.4)).isFalse()
    }

    @Test fun `elevation sampler prioritizes explicit altitude and computes grade factor`() {
        val details = listOf(
            RoutePoint(seq = 0, lat = 39.9, lng = 116.4, altitude = 100.0),
            RoutePoint(seq = 1, lat = 39.9, lng = 116.401, altitude = 110.0),
        )
        val sampler = ElevationSampler(details, doubleArrayOf(0.0, 100.0), 0.0, ElevationProfile.HILLY)
        assertThat(sampler.hasExplicitElevation).isTrue()
        assertThat(sampler.rawAltitudeAt(50.0)).isWithin(0.01).of(105.0)
        assertThat(sampler.gradeAt(50.0)).isWithin(0.01).of(0.10)
        assertThat(ElevationSampler.gradeSpeedFactor(0.08)).isLessThan(1.0)
        assertThat(ElevationSampler.gradeSpeedFactor(-0.08)).isGreaterThan(1.0)
        assertThat(sampler.totalAscentMeters()).isGreaterThan(9.0)
    }

    @Test fun `corner smoother rounds sharp 90 degree corner and slows near turn`() {
        val p0 = LatLng(39.9, 116.4)
        val p1 = p0.destination(0.0, 100.0)
        val p2 = p1.destination(90.0, 100.0)
        val smoothed = CornerSmoother.smooth(listOf(p0, p1, p2), cornerRadiusM = 8.0, arcSteps = 3)
        assertThat(smoothed.points.size).isGreaterThan(3)
        assertThat(smoothed.points.first()).isEqualTo(p0)
        assertThat(smoothed.points.last()).isEqualTo(p2)

        val cum = doubleArrayOf(0.0, 100.0, 200.0)
        val brg = floatArrayOf(0f, 90f)
        assertThat(CornerSmoother.slowdownFactor(cum, brg, 20.0)).isEqualTo(1.0)
        assertThat(CornerSmoother.slowdownFactor(cum, brg, 100.0)).isLessThan(0.85)
    }

    @Test fun `motion behavior applies warmup, fatigue, and random stop states`() {
        val model = MotionBehaviorModel(warmupEnabled = true, fatigueEnabled = true, randomStopsEnabled = true, seed = 42L)
        assertThat(model.warmupFactor(0.0, 1000.0)).isWithin(0.01).of(0.78)
        assertThat(model.warmupFactor(500.0, 1000.0)).isEqualTo(1.0)
        assertThat(model.fatigueFactor(500.0, 1000.0)).isEqualTo(1.0)
        assertThat(model.fatigueFactor(1000.0, 1000.0)).isWithin(0.01).of(0.90)

        var sawStop = false
        repeat(600) {
            if (model.updateStopState(1.0)) sawStop = true
        }
        assertThat(sawStop).isTrue()
        assertThat(
            model.resolvePhase(
                pausedByUser = false, stoppedByEvent = true, finished = false,
                warmupFactor = 1.0, fatigueFactor = 1.0, cornerFactor = 1.0,
                grade = 0.0, isIntervalMode = false, isIntervalSurge = false,
            ),
        ).isEqualTo(MotionPhase.STOP)
    }
}

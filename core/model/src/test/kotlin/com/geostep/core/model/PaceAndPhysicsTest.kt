package com.geostep.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class PaceAndPhysicsTest {

    @Test fun `parsePaceToMps accepts common pace formats and rejects invalid values`() {
        assertThat(PaceFormat.parsePaceToMps("5:00")).isWithin(0.01).of(1000.0 / 300.0)
        assertThat(PaceFormat.parsePaceToMps("6'00\"")).isWithin(0.01).of(1000.0 / 360.0)
        assertThat(PaceFormat.parsePaceToMps("4’30”/km")).isWithin(0.01).of(1000.0 / 270.0)
        assertThat(PaceFormat.parsePaceToMps("5分30秒")).isWithin(0.01).of(1000.0 / 330.0)
        assertThat(PaceFormat.parsePaceToMps("5.5")).isWithin(0.01).of(1000.0 / 330.0)
        assertThat(PaceFormat.parsePaceToMps("5:60")).isNull()
        assertThat(PaceFormat.parsePaceToMps("abc")).isNull()
        assertThat(PaceFormat.parsePaceToMps("")).isNull()
    }

    @Test fun `formatSecPerKm rounds cleanly`() {
        assertThat(PaceFormat.formatSecPerKm(360.0)).isEqualTo("6'00\"")
        assertThat(PaceFormat.formatSecPerKm(285.0)).isEqualTo("4'45\"")
        assertThat(PaceFormat.formatSecPerKm(0.0)).isEqualTo("--'--\"")
    }

    @Test fun `pressure decreases monotonically as altitude rises`() {
        val seaLevel = SensorPhysics.altitudeToPressureHpa(0.0, 0L)
        val hill = SensorPhysics.altitudeToPressureHpa(500.0, 0L)
        val mountain = SensorPhysics.altitudeToPressureHpa(3000.0, 0L)
        assertThat(seaLevel).isWithin(0.05f).of(1013.25f)
        assertThat(hill).isLessThan(seaLevel)
        assertThat(mountain).isLessThan(hill)
    }

    @Test fun `dynamic accuracy reacts to satellite count and motion state`() {
        val poor = SensorPhysics.dynamicAccuracy(3f, satellites = 4, speedMps = 3f, nowMs = 1000L)
        val strong = SensorPhysics.dynamicAccuracy(3f, satellites = 24, speedMps = 3f, nowMs = 1000L)
        assertThat(strong.horizontalM).isLessThan(poor.horizontalM)
        assertThat(strong.verticalM).isGreaterThan(strong.horizontalM)

        val stationary = SensorPhysics.dynamicAccuracy(3f, satellites = 12, speedMps = 0f, nowMs = 1000L)
        val moving = SensorPhysics.dynamicAccuracy(3f, satellites = 12, speedMps = 3f, nowMs = 1000L)
        assertThat(stationary.bearingDeg).isGreaterThan(moving.bearingDeg)
    }
}

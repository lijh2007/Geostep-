package com.geostep.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class MotionExtrapolatorTest {

    @Test
    fun `project advances along bearing by speed times dt`() {
        val origin = LatLng(39.9, 116.4)
        val projected = MotionExtrapolator.project(origin, speedMps = 4.0, bearingDeg = 90f, deltaSeconds = 0.5)
        assertThat(origin.distanceTo(projected)).isWithin(0.05).of(2.0)
    }

    @Test
    fun `project clamps deltaSeconds to maxDeltaSeconds`() {
        val origin = LatLng(39.9, 116.4)
        val projected = MotionExtrapolator.project(
            origin,
            speedMps = 5.0,
            bearingDeg = 0f,
            deltaSeconds = 10.0,
            maxDeltaSeconds = 2.0,
        )
        assertThat(origin.distanceTo(projected)).isWithin(0.1).of(10.0)
    }

    @Test
    fun `stationary or non-positive delta returns origin`() {
        val origin = LatLng(39.9, 116.4)
        assertThat(MotionExtrapolator.project(origin, 0.0, 45f, 1.0)).isEqualTo(origin)
        assertThat(MotionExtrapolator.project(origin, 3.0, 45f, 0.0)).isEqualTo(origin)
        assertThat(MotionExtrapolator.project(origin, 3.0, 45f, -0.5)).isEqualTo(origin)
    }

    @Test
    fun `projectLatLng normalizes longitude across antimeridian`() {
        val (lat, lng) = MotionExtrapolator.projectLatLng(0.0, 179.9999, 20.0, 90f, 1000L)
        assertThat(lat).isWithin(1e-4).of(0.0)
        assertThat(lng).isLessThan(0.0)
    }
}

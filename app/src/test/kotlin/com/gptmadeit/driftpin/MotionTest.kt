package com.gptmadeit.driftpin

import com.gptmadeit.driftpin.geo.Geo
import com.gptmadeit.driftpin.geo.LatLng
import com.gptmadeit.driftpin.mock.DriftProfile
import com.gptmadeit.driftpin.mock.Kinematics
import com.gptmadeit.driftpin.mock.RoutePlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {

    private val sf = LatLng(37.7749, -122.4194)

    @Test fun distance_and_bearing_are_sane() {
        val a = LatLng(0.0, 0.0)
        val b = LatLng(0.0, 1.0) // ~111.3 km due east at the equator
        assertEquals(111_195.0, Geo.distance(a, b), 500.0)
        assertEquals(90.0, Geo.bearing(a, b), 0.5)
    }

    @Test fun destination_round_trips_with_distance() {
        val p = Geo.destination(sf, 45.0, 1000.0)
        assertEquals(1000.0, Geo.distance(sf, p), 2.0)
    }

    @Test fun speed_cannot_jump_instantly() {
        val k = Kinematics(sf, DriftProfile.OPEN, seed = 1).apply { accelMps2 = 1.0 }
        k.step(1.0, desiredSpeedMps = 30.0, desiredHeadingDeg = 90.0)
        // One second at 1 m/s^2 can add at most ~1 m/s, never the full 30.
        assertTrue("speed jumped to ${k.speedMps}", k.speedMps <= 1.01)
    }

    @Test fun it_actually_moves_when_told_to() {
        val k = Kinematics(sf, DriftProfile.OPEN, seed = 2)
        repeat(30) { k.step(1.0, desiredSpeedMps = 10.0, desiredHeadingDeg = 0.0) }
        assertTrue("didn't move north", Geo.distance(sf, k.position) > 50.0)
    }

    @Test fun reported_fix_is_noisy_not_identical() {
        val k = Kinematics(sf, DriftProfile.OPEN, seed = 3)
        val a = k.observe(1.0)
        val b = k.observe(1.0)
        assertTrue("two fixes identical — no jitter", a.position != b.position)
        assertTrue("accuracy must be positive", a.accuracyM > 0f)
    }

    @Test fun route_player_tracks_arc_length() {
        val pts = listOf(sf, Geo.destination(sf, 90.0, 100.0), Geo.destination(sf, 90.0, 200.0))
        val player = RoutePlayer(pts)
        assertEquals(200.0, player.totalM, 1.0)
        player.advance(100.0)
        assertEquals(100.0, Geo.distance(sf, player.pointAt(player.traveledM)), 2.0)
        player.advance(200.0)
        assertTrue(player.done)
    }
}

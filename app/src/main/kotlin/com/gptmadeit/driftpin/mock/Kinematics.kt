package com.gptmadeit.driftpin.mock

import com.gptmadeit.driftpin.geo.Geo
import com.gptmadeit.driftpin.geo.LatLng
import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The physics of a believable moving fix, kept apart from the Android plumbing so it can be unit
 * tested on the JVM. One [KinematicsState] is the receiver's true position, heading and speed; it
 * is advanced one tick at a time, and [observe] turns the true state into a noisy fix the way a
 * real GNSS chip would report it.
 *
 * Realism rules enforced here:
 *  - speed changes are bounded by an acceleration limit (no 0 -> 100 km/h in one sample),
 *  - heading turns are rate-limited and the engine slows for sharp turns,
 *  - every reported position carries gaussian noise, accuracy breathes, altitude drifts.
 */
class Kinematics(
    start: LatLng,
    private val profile: DriftProfile,
    private val seed: Long = System.nanoTime(),
) {
    /** True (noise-free) position the engine is steering. */
    var position: LatLng = start
        private set
    /** Current true heading, degrees clockwise from north. */
    var headingDeg: Double = 0.0
        private set
    /** Current true ground speed, m/s. */
    var speedMps: Double = 0.0
        private set

    private val rng = Random(seed)
    private var altPhase = rng.nextDouble() * Math.PI * 2

    /** Max acceleration/deceleration, m/s^2. ~0.9 is a brisk but human start. */
    var accelMps2 = 1.2
    /** Max heading change per second, degrees. */
    var maxTurnRateDps = 45.0

    /**
     * Advance the true state by [dtSec] toward a desired speed and heading. Returns nothing; read
     * [position]/[headingDeg]/[speedMps] after, or call [observe] for a reportable fix.
     */
    fun step(dtSec: Double, desiredSpeedMps: Double, desiredHeadingDeg: Double) {
        // Ease speed toward the target under the acceleration cap.
        val dv = desiredSpeedMps - speedMps
        val maxDv = accelMps2 * dtSec
        speedMps = max(0.0, speedMps + dv.coerceIn(-maxDv, maxDv))

        // Turn toward the desired heading, rate-limited, but only meaningfully when moving.
        if (speedMps > 0.2) {
            val turn = Geo.turn(headingDeg, desiredHeadingDeg)
            val maxTurn = maxTurnRateDps * dtSec
            headingDeg = (headingDeg + turn.coerceIn(-maxTurn, maxTurn) + 360.0) % 360.0
        } else if (desiredSpeedMps > 0.2) {
            // Standing start: adopt the target heading immediately so the first step moves off cleanly.
            headingDeg = desiredHeadingDeg
        }

        val stepM = speedMps * dtSec
        if (stepM > 0.0) position = Geo.destination(position, headingDeg, stepM)
    }

    /** Recommended speed into a turn of [turnDeg] degrees at distance budget — slow for sharp turns. */
    fun speedForTurn(cruiseMps: Double, turnDeg: Double): Double {
        val sharp = min(1.0, abs(turnDeg) / 90.0)
        return cruiseMps * (1.0 - 0.6 * sharp)
    }

    /** Hard-set the true position (a teleport). Resets motion. */
    fun teleport(to: LatLng) {
        position = to
        speedMps = 0.0
    }

    /**
     * A reportable, noisy fix for the current true state. [tickSec] advances the altitude drift
     * phase. Position noise scales down toward [DriftProfile.idleWanderM] when stationary.
     */
    fun observe(tickSec: Double): Fix {
        val moving = speedMps > 0.3
        val sigma = if (moving) profile.positionNoiseM else profile.idleWanderM
        val east = rng.nextGaussian() * sigma
        val north = rng.nextGaussian() * sigma
        val noisy = Geo.offsetMeters(position, east, north)

        val accuracy = max(1.0, profile.accuracyMeanM + rng.nextGaussian() * profile.accuracyJitterM)

        altPhase += tickSec * 0.05
        val altitude = profile.altitudeBaseM +
            Math.sin(altPhase) * profile.altitudeNoiseM +
            rng.nextGaussian() * 0.4

        val sats = profile.satellitesMin +
            rng.nextInt(max(1, profile.satellitesMax - profile.satellitesMin + 1))

        return Fix(
            position = noisy,
            accuracyM = accuracy.toFloat(),
            speedMps = (speedMps + rng.nextGaussian() * 0.15).coerceAtLeast(0.0).toFloat(),
            bearingDeg = headingDeg.toFloat(),
            altitudeM = altitude,
            verticalAccuracyM = (profile.altitudeNoiseM + 1.0).toFloat(),
            speedAccuracyMps = 0.5f,
            bearingAccuracyDeg = if (moving) 12f else 90f,
            satellites = sats,
        )
    }
}

/** One reportable location sample, independent of Android's Location class. */
data class Fix(
    val position: LatLng,
    val accuracyM: Float,
    val speedMps: Float,
    val bearingDeg: Float,
    val altitudeM: Double,
    val verticalAccuracyM: Float,
    val speedAccuracyMps: Float,
    val bearingAccuracyDeg: Float,
    val satellites: Int,
)

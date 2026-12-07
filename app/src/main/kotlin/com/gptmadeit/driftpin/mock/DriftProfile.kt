package com.gptmadeit.driftpin.mock

/**
 * The knobs that make a fix look like it came from a real receiver rather than a constant feed.
 * Defaults are tuned to a phone with a clear sky view in a city: a few metres of accuracy that
 * breathes, a sub-metre-per-second wander when standing still, altitude that drifts a little.
 *
 * None of this hides that the location is mocked — an app that calls isMock() still sees the
 * truth. It only stops a fix from being obviously synthetic (accuracy pinned to 0.0, a track with
 * no noise, speeds that teleport) to anything that merely sanity-checks the numbers.
 */
data class DriftProfile(
    /** Mean reported horizontal accuracy, metres. */
    val accuracyMeanM: Double = 4.0,
    /** How much the reported accuracy breathes around the mean, metres. */
    val accuracyJitterM: Double = 1.6,
    /** Std-dev of the random horizontal wander added to each output fix, metres. */
    val positionNoiseM: Double = 1.4,
    /** Extra wander while standing still, metres (a parked phone still drifts a bit). */
    val idleWanderM: Double = 0.8,
    /** Base altitude, metres above the ellipsoid. */
    val altitudeBaseM: Double = 55.0,
    /** Slow altitude drift amplitude, metres. */
    val altitudeNoiseM: Double = 2.5,
    /** Satellites to report in the fix's extras. */
    val satellitesMin: Int = 9,
    val satellitesMax: Int = 16,
) {
    companion object {
        /** Wide-open sky: tight accuracy, many satellites. */
        val OPEN = DriftProfile()

        /** Urban canyon: looser accuracy, more wander, fewer birds. */
        val URBAN = DriftProfile(
            accuracyMeanM = 9.0,
            accuracyJitterM = 4.0,
            positionNoiseM = 3.2,
            idleWanderM = 1.6,
            satellitesMin = 6,
            satellitesMax = 11,
        )
    }
}

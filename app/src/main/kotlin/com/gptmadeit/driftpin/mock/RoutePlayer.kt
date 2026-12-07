package com.gptmadeit.driftpin.mock

import com.gptmadeit.driftpin.geo.Geo
import com.gptmadeit.driftpin.geo.LatLng

/**
 * Tracks progress along a fixed polyline by arc length, so the engine can move at a controlled
 * speed regardless of how the points are spaced. Interpolates a point at any distance and reports
 * the sharpness of the next turn so the engine can slow for corners.
 */
class RoutePlayer(val points: List<LatLng>, val loop: Boolean = false) {

    private val cum: DoubleArray = DoubleArray(points.size)
    val totalM: Double

    init {
        require(points.size >= 2) { "A route needs at least two points" }
        var sum = 0.0
        for (i in 1 until points.size) {
            sum += Geo.distance(points[i - 1], points[i])
            cum[i] = sum
        }
        totalM = sum
    }

    var traveledM: Double = 0.0
        private set

    val fraction: Float get() = if (totalM <= 0) 1f else (traveledM / totalM).toFloat().coerceIn(0f, 1f)
    val done: Boolean get() = !loop && traveledM >= totalM

    fun advance(distM: Double) {
        traveledM += distM
        if (loop && traveledM > totalM) traveledM %= totalM
        else traveledM = traveledM.coerceAtMost(totalM)
    }

    fun reset() { traveledM = 0.0 }

    /** Position at arc-length [d] from the start. */
    fun pointAt(d: Double): LatLng {
        val dist = d.coerceIn(0.0, totalM)
        var i = 1
        while (i < cum.size && cum[i] < dist) i++
        if (i >= cum.size) return points.last()
        val segLen = cum[i] - cum[i - 1]
        val t = if (segLen <= 0) 0.0 else (dist - cum[i - 1]) / segLen
        return Geo.lerp(points[i - 1], points[i], t)
    }

    /** The point the engine should steer toward: a little ahead of where it is now. */
    fun lookAhead(aheadM: Double): LatLng = pointAt(traveledM + aheadM)

    /** Magnitude of the next heading change ahead, degrees, so the engine can slow for it. */
    fun upcomingTurnDeg(aheadM: Double): Double {
        val a = pointAt(traveledM)
        val b = pointAt(traveledM + aheadM)
        val c = pointAt(traveledM + aheadM * 2)
        if (Geo.distance(a, b) < 1.0 || Geo.distance(b, c) < 1.0) return 0.0
        return Math.abs(Geo.turn(Geo.bearing(a, b), Geo.bearing(b, c)))
    }
}

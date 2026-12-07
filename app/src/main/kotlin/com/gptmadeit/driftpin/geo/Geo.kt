package com.gptmadeit.driftpin.geo

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** A plain latitude/longitude point in decimal degrees. */
data class LatLng(val lat: Double, val lng: Double) {
    fun isValid() = lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)
}

/**
 * Spherical geometry helpers. Everything is WGS-84-ish on a mean-radius sphere, which is accurate
 * to a fraction of a percent over the distances a person walks or drives — far below the GPS noise
 * we add on top.
 */
object Geo {
    const val EARTH_RADIUS_M = 6_371_000.0
    private const val DEG = Math.PI / 180.0

    /** Great-circle distance in metres. */
    fun distance(a: LatLng, b: LatLng): Double {
        val dLat = (b.lat - a.lat) * DEG
        val dLng = (b.lng - a.lng) * DEG
        val la1 = a.lat * DEG
        val la2 = b.lat * DEG
        val h = sin(dLat / 2).let { it * it } +
            cos(la1) * cos(la2) * sin(dLng / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Initial bearing from a to b, degrees clockwise from true north, 0..360. */
    fun bearing(a: LatLng, b: LatLng): Double {
        val la1 = a.lat * DEG
        val la2 = b.lat * DEG
        val dLng = (b.lng - a.lng) * DEG
        val y = sin(dLng) * cos(la2)
        val x = cos(la1) * sin(la2) - sin(la1) * cos(la2) * cos(dLng)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /** The point [distanceM] metres from [from] along [bearingDeg]. */
    fun destination(from: LatLng, bearingDeg: Double, distanceM: Double): LatLng {
        val d = distanceM / EARTH_RADIUS_M
        val br = bearingDeg * DEG
        val la1 = from.lat * DEG
        val lo1 = from.lng * DEG
        val la2 = Math.asin(sin(la1) * cos(d) + cos(la1) * sin(d) * cos(br))
        val lo2 = lo1 + atan2(
            sin(br) * sin(d) * cos(la1),
            cos(d) - sin(la1) * sin(la2),
        )
        return LatLng(la2 / DEG, ((lo2 / DEG + 540) % 360) - 180)
    }

    /** Linear interpolation between a and b; [t] in 0..1. Good enough at per-second steps. */
    fun lerp(a: LatLng, b: LatLng, t: Double) =
        LatLng(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t)

    /** Smallest signed turn from [from] to [to] in degrees, -180..180. */
    fun turn(from: Double, to: Double): Double {
        var d = (to - from + 540.0) % 360.0 - 180.0
        if (d <= -180.0) d += 360.0
        return d
    }

    /** Total length in metres of a polyline. */
    fun pathLength(points: List<LatLng>): Double {
        var sum = 0.0
        for (i in 1 until points.size) sum += distance(points[i - 1], points[i])
        return sum
    }

    /** A tiny east/north metre offset expressed back as degrees at this latitude. */
    fun offsetMeters(at: LatLng, eastM: Double, northM: Double): LatLng {
        val dLat = northM / EARTH_RADIUS_M / DEG
        val dLng = eastM / (EARTH_RADIUS_M * cos(at.lat * DEG)) / DEG
        return LatLng(at.lat + dLat, at.lng + dLng)
    }

    fun magnitude(eastM: Double, northM: Double) = hypot(eastM, northM)
}

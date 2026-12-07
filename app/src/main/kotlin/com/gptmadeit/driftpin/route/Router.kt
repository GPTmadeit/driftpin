package com.gptmadeit.driftpin.route

import com.gptmadeit.driftpin.geo.LatLng
import com.gptmadeit.driftpin.net.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/**
 * Snaps a list of tapped waypoints to real roads/paths using a public OSRM server, so route
 * playback follows streets instead of cutting across buildings. Falls back to the straight
 * polyline if the server can't be reached — the caller still gets something to play.
 */
object Router {

    enum class Profile(val osrm: String, val label: String) {
        DRIVING("driving", "Driving"),
        CYCLING("cycling", "Cycling"),
        WALKING("foot", "Walking"),
    }

    private const val BASE = "https://router.project-osrm.org/route/v1"

    data class Result(val points: List<LatLng>, val snapped: Boolean)

    suspend fun route(waypoints: List<LatLng>, profile: Profile): Result =
        withContext(Dispatchers.IO) {
            if (waypoints.size < 2) return@withContext Result(waypoints, false)
            runCatching {
                val coords = waypoints.joinToString(";") { "${it.lng},${it.lat}" }
                val url = "$BASE/${profile.osrm}/$coords?overview=full&geometries=geojson"
                val request = Request.Builder().url(url)
                    .header("User-Agent", "Driftpin")
                    .build()
                Net.http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("OSRM HTTP ${response.code}")
                    val body = response.body?.string() ?: error("empty body")
                    val json = JSONObject(body)
                    if (json.optString("code") != "Ok") error("OSRM ${json.optString("code")}")
                    val geometry = json.getJSONArray("routes")
                        .getJSONObject(0)
                        .getJSONObject("geometry")
                        .getJSONArray("coordinates")
                    val out = ArrayList<LatLng>(geometry.length())
                    for (i in 0 until geometry.length()) {
                        val pair = geometry.getJSONArray(i)
                        out += LatLng(pair.getDouble(1), pair.getDouble(0))
                    }
                    Result(out, true)
                }
            }.getOrElse { Result(waypoints, false) }
        }
}

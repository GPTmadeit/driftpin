package com.gptmadeit.driftpin.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gptmadeit.driftpin.App
import com.gptmadeit.driftpin.geo.LatLng
import com.gptmadeit.driftpin.geo.TrackReader
import com.gptmadeit.driftpin.mock.DriftProfile
import com.gptmadeit.driftpin.mock.MockEngine
import com.gptmadeit.driftpin.mock.MockService
import com.gptmadeit.driftpin.route.Router
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class TravelMode(val label: String, val maxSpeedMps: Double, val osrm: Router.Profile) {
    WALK("Walk", 1.6, Router.Profile.WALKING),
    BIKE("Bike", 6.0, Router.Profile.CYCLING),
    DRIVE("Drive", 16.0, Router.Profile.DRIVING),
}

enum class Tab { FIXED, JOYSTICK, ROUTE }

/**
 * All the editable UI state plus the actions that drive [MockEngine]. Held across recompositions
 * with `remember`; the engine's own running state is observed separately from its StateFlow.
 */
class DriftpinState(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val app = context.applicationContext as App
    val engine: MockEngine get() = app.engine

    var tab by mutableStateOf(Tab.FIXED)
    var mapCenter by mutableStateOf(DEFAULT_CENTER)
    var recenterTo by mutableStateOf<LatLng?>(null)
        private set

    /** Fixed-mode destination. */
    var target by mutableStateOf<LatLng?>(null)
        private set

    /** Route builder. */
    val waypoints = mutableStateListOf<LatLng>()
    var route by mutableStateOf<List<LatLng>>(emptyList())
        private set
    var routeSnapped by mutableStateOf(false)
        private set
    var routeNote by mutableStateOf<String?>(null)

    var travel by mutableStateOf(TravelMode.DRIVE)
    var cruiseKmh by mutableStateOf(40f)
    var loopRoute by mutableStateOf(false)
    var urban by mutableStateOf(false)

    private fun profile() = if (urban) DriftProfile.URBAN else DriftProfile.OPEN
    private fun recenter(p: LatLng) { recenterTo = p; mapCenter = p }

    // --- map interaction ------------------------------------------------------------------------

    fun onTap(p: LatLng) {
        when (tab) {
            Tab.ROUTE -> { waypoints.add(p); snap() }
            else -> pinTarget(p)
        }
    }

    fun onLongPress(p: LatLng) = pinTarget(p)

    fun pinTarget(p: LatLng) {
        target = p
        if (engine.running && engine.state.value.modeLabel == "Fixed") engine.moveFixed(p)
    }

    /** Metres between the live fix and a pending teleport — the UI warns when this is huge. */
    fun jumpDistance(): Double? = target?.let { engine.jumpDistanceFrom(it) }

    // --- route building -------------------------------------------------------------------------

    fun snap() {
        if (waypoints.size < 2) { route = waypoints.toList(); routeSnapped = false; return }
        scope.launch {
            val result = Router.route(waypoints.toList(), travel.osrm)
            route = result.points
            routeSnapped = result.snapped
            routeNote = if (result.snapped) null else "Couldn't reach the router — using straight lines"
        }
    }

    fun clearRoute() { waypoints.clear(); route = emptyList(); routeSnapped = false; routeNote = null }

    fun importTrack(uri: Uri) {
        scope.launch {
            runCatching {
                context.contentResolver.openInputStream(uri)!!.use {
                    TrackReader.read(it, "Imported track")
                }
            }.onSuccess {
                waypoints.clear()
                route = it.points
                routeSnapped = true
                routeNote = "Loaded ${it.points.size} points (${(it.lengthMeters / 1000).format(1)} km)"
                recenter(it.points.first())
                tab = Tab.ROUTE
            }.onFailure { routeNote = "Couldn't read that file: ${it.message}" }
        }
    }

    // --- start / stop ---------------------------------------------------------------------------

    fun startFixed() {
        val t = target ?: return
        engine.profile = profile()
        engine.start(MockEngine.Mode.Fixed(t), t)
        MockService.start(context)
        recenter(t)
    }

    fun startJoystick() {
        val origin = engine.lastPosition ?: target ?: mapCenter
        engine.profile = profile()
        engine.start(MockEngine.Mode.Joystick(travel.maxSpeedMps), origin)
        MockService.start(context)
        recenter(origin)
    }

    fun startRoute() {
        if (route.size < 2) return
        engine.profile = profile()
        engine.start(
            MockEngine.Mode.Route(route, (cruiseKmh / 3.6), loopRoute),
            route.first(),
        )
        MockService.start(context)
        recenter(route.first())
    }

    fun stop() {
        engine.stop()
        MockService.stop(context)
    }

    fun joystick(headingDeg: Double, throttle: Double) = engine.setJoystick(headingDeg, throttle)

    // --- places ---------------------------------------------------------------------------------

    fun savePlace(name: String) { target?.let { app.places.add(name, it) } }
    fun go(p: LatLng) { pinTarget(p); recenter(p) }

    companion object {
        // A neutral default so the map opens somewhere sensible before the first fix.
        val DEFAULT_CENTER = LatLng(37.4220, -122.0841)
    }
}

private fun Double.format(dp: Int) = "%.${dp}f".format(this)

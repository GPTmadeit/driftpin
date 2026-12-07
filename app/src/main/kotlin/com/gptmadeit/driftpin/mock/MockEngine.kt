package com.gptmadeit.driftpin.mock

import android.content.Context
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import com.gptmadeit.driftpin.geo.Geo
import com.gptmadeit.driftpin.geo.LatLng
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The running spoofer. Registers Driftpin's own test providers on GPS and network, then once a
 * second computes the next believable fix for whatever [Mode] is active and feeds it to every
 * provider. Everything a location consumer reads from LocationManager (and, on current Android,
 * the fused provider that sits on top of it) comes from here.
 *
 * This is the stock, unrooted path: it works only while the user has picked Driftpin as the
 * "mock location app" in Developer options, and it never tries to hide that the fix is mocked.
 */
class MockEngine(context: Context, private val scope: CoroutineScope) {

    private val app = context.applicationContext
    private val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    sealed interface Mode {
        /** Hold a single point; only jitter moves the reported fix. */
        data class Fixed(val target: LatLng) : Mode
        /** Walk/drive under live heading + throttle control. */
        data class Joystick(val maxSpeedMps: Double) : Mode
        /** Follow a snapped or imported polyline at a cruise speed. */
        data class Route(val points: List<LatLng>, val cruiseMps: Double, val loop: Boolean) : Mode
    }

    data class State(
        val running: Boolean = false,
        val authorized: Boolean = true,
        val modeLabel: String = "Idle",
        val fix: Fix? = null,
        val routeFraction: Float = 0f,
        val routeFinished: Boolean = false,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private var loop: Job? = null
    private var kin: Kinematics? = null
    private var player: RoutePlayer? = null

    // Live joystick controls, read each tick.
    @Volatile private var joyHeading = 0.0
    @Volatile private var joyThrottle = 0.0

    var profile: DriftProfile = DriftProfile.OPEN
    var tickMs: Long = 1000

    val running: Boolean get() = _state.value.running
    val lastPosition: LatLng? get() = _state.value.fix?.position

    /** Start (or restart) the feed in [mode], beginning at [origin]. */
    fun start(mode: Mode, origin: LatLng) {
        stop(clearProviders = false)
        if (!enableProviders()) return

        val k = Kinematics(origin, profile)
        kin = k
        player = null
        when (mode) {
            is Mode.Fixed -> k.teleport(mode.target)
            is Mode.Joystick -> { joyThrottle = 0.0; joyHeading = k.headingDeg }
            is Mode.Route -> {
                player = RoutePlayer(mode.points, mode.loop).also { k.teleport(it.pointAt(0.0)) }
            }
        }

        _state.value = State(running = true, authorized = true, modeLabel = label(mode))
        loop = scope.launch { run(mode, k) }
    }

    private suspend fun run(mode: Mode, k: Kinematics) {
        val dt = tickMs / 1000.0
        while (scope.isActive && _state.value.running) {
            val (desiredSpeed, desiredHeading) = when (mode) {
                is Mode.Fixed -> 0.0 to k.headingDeg
                is Mode.Joystick -> (joyThrottle * mode.maxSpeedMps) to joyHeading
                is Mode.Route -> routeTargets(mode, k, dt)
            }
            k.step(dt, desiredSpeed, desiredHeading)
            val fix = k.observe(dt)
            if (!push(fix)) return

            val frac = player?.fraction ?: 0f
            val finished = player?.done == true
            _state.value = _state.value.copy(fix = fix, routeFraction = frac, routeFinished = finished)
            if (finished) { // settle into a hold at the destination
                _state.value = _state.value.copy(modeLabel = "Arrived")
                holdAtEnd(k)
                return
            }
            delay(tickMs)
        }
    }

    private fun routeTargets(mode: Mode.Route, k: Kinematics, dt: Double): Pair<Double, Double> {
        val p = player ?: return 0.0 to k.headingDeg
        val aheadM = (mode.cruiseMps * 2.0).coerceAtLeast(6.0)
        val turn = p.upcomingTurnDeg(aheadM)
        val speed = k.speedForTurn(mode.cruiseMps, turn)
        val target = p.lookAhead(aheadM)
        val heading = Geo.bearing(k.position, target)
        p.advance(k.speedMps * dt)
        return speed to heading
    }

    /** After arrival, keep emitting a still fix so the consumer doesn't see the feed stop dead. */
    private suspend fun holdAtEnd(k: Kinematics) {
        while (scope.isActive && _state.value.running) {
            k.step(tickMs / 1000.0, 0.0, k.headingDeg)
            if (!push(k.observe(tickMs / 1000.0))) return
            delay(tickMs)
        }
    }

    private fun label(mode: Mode) = when (mode) {
        is Mode.Fixed -> "Fixed"
        is Mode.Joystick -> "Joystick"
        is Mode.Route -> "Route"
    }

    // --- live control ---------------------------------------------------------------------------

    fun setJoystick(headingDeg: Double, throttle: Double) {
        joyHeading = (headingDeg % 360.0 + 360.0) % 360.0
        joyThrottle = throttle.coerceIn(0.0, 1.0)
    }

    /** Teleport the active Fixed feed to a new point. */
    fun moveFixed(target: LatLng) { kin?.teleport(target) }

    /** Distance in metres the last reported fix is from [target] — for the teleport-cooldown warning. */
    fun jumpDistanceFrom(target: LatLng): Double? =
        _state.value.fix?.let { Geo.distance(it.position, target) }

    fun stop(clearProviders: Boolean = true) {
        loop?.cancel()
        loop = null
        kin = null
        player = null
        _state.value = _state.value.copy(running = false, modeLabel = "Idle", routeFinished = false)
        if (clearProviders) disableProviders()
    }

    // --- Android test-provider plumbing ---------------------------------------------------------

    @Suppress("DEPRECATION")
    private fun enableProviders(): Boolean = try {
        for (p in PROVIDERS) {
            runCatching { lm.removeTestProvider(p) }
            lm.addTestProvider(
                p,
                /* requiresNetwork = */ false,
                /* requiresSatellite = */ false,
                /* requiresCell = */ false,
                /* hasMonetaryCost = */ false,
                /* supportsAltitude = */ true,
                /* supportsSpeed = */ true,
                /* supportsBearing = */ true,
                Criteria.POWER_LOW,
                Criteria.ACCURACY_FINE,
            )
            lm.setTestProviderEnabled(p, true)
        }
        true
    } catch (e: SecurityException) {
        Log.w(TAG, "not the selected mock app", e)
        _state.value = State(running = false, authorized = false, modeLabel = "Idle", error = NOT_AUTHORIZED)
        false
    } catch (e: Exception) {
        Log.w(TAG, "could not register providers", e)
        _state.value = State(running = false, authorized = true, error = e.message ?: "Provider error")
        false
    }

    private fun push(fix: Fix): Boolean = try {
        val now = System.currentTimeMillis()
        val realtime = SystemClock.elapsedRealtimeNanos()
        for (p in PROVIDERS) {
            val loc = Location(p).apply {
                latitude = fix.position.lat
                longitude = fix.position.lng
                accuracy = fix.accuracyM
                altitude = fix.altitudeM
                speed = fix.speedMps
                bearing = fix.bearingDeg
                time = now
                elapsedRealtimeNanos = realtime
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    verticalAccuracyMeters = fix.verticalAccuracyM
                    speedAccuracyMetersPerSecond = fix.speedAccuracyMps
                    bearingAccuracyDegrees = fix.bearingAccuracyDeg
                }
                extras = Bundle().apply { putInt("satellites", fix.satellites) }
            }
            lm.setTestProviderLocation(p, loc)
        }
        true
    } catch (e: SecurityException) {
        _state.value = _state.value.copy(running = false, authorized = false, error = NOT_AUTHORIZED)
        false
    } catch (e: Exception) {
        Log.w(TAG, "push failed", e)
        _state.value = _state.value.copy(running = false, error = e.message ?: "Push error")
        false
    }

    private fun disableProviders() {
        for (p in PROVIDERS) {
            runCatching { lm.setTestProviderEnabled(p, false) }
            runCatching { lm.removeTestProvider(p) }
        }
    }

    companion object {
        private const val TAG = "Driftpin/Engine"
        const val NOT_AUTHORIZED =
            "Driftpin isn't the selected mock location app. Open Developer options → Select mock location app → Driftpin."
        private val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    }
}

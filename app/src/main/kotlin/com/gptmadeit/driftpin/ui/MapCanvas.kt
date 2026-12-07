package com.gptmadeit.driftpin.ui

import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import com.gptmadeit.driftpin.geo.LatLng
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

/**
 * An osmdroid slippy map wrapped for Compose. Draws the current spoofed position, any route line
 * and its waypoints, and reports taps/long-presses back as [LatLng]. Recentres only when
 * [recenterTo] changes, so it never fights the user's own panning.
 */
@Composable
fun MapCanvas(
    center: LatLng,
    recenterTo: LatLng?,
    you: LatLng?,
    bearingDeg: Float,
    route: List<LatLng>,
    waypoints: List<LatLng>,
    onTap: (LatLng) -> Unit,
    onLongPress: (LatLng) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tapState = rememberUpdatedState(onTap)
    val longState = rememberUpdatedState(onLongPress)

    val map = remember {
        val prefs = context.getSharedPreferences("osmdroid", 0)
        Configuration.getInstance().apply {
            load(context, prefs)
            userAgentValue = context.packageName
            osmdroidBasePath = context.cacheDir
            osmdroidTileCache = context.cacheDir.resolve("tiles").apply { mkdirs() }
        }
        prefs.edit { } // ensure file exists
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            setUseDataConnection(true)
            controller.setZoom(16.0)
            controller.setCenter(GeoPoint(center.lat, center.lng))
            val events = MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                    tapState.value(LatLng(p.latitude, p.longitude)); return true
                }
                override fun longPressHelper(p: GeoPoint): Boolean {
                    longState.value(LatLng(p.latitude, p.longitude)); return true
                }
            })
            overlays.add(events)
        }
    }

    // Lifecycle: osmdroid needs resume/pause or it leaks the tile threads.
    DisposableEffect(Unit) {
        map.onResume()
        onDispose { map.onPause() }
    }

    val lastRecenter = remember { arrayOfNulls<LatLng>(1) }

    AndroidView(factory = { map }, modifier = modifier) { view ->
        // Rebuild the content overlays (everything after the events overlay at index 0).
        while (view.overlays.size > 1) view.overlays.removeAt(view.overlays.size - 1)

        if (route.size >= 2) {
            view.overlays.add(Polyline(view).apply {
                setPoints(route.map { GeoPoint(it.lat, it.lng) })
                outlinePaint.color = AndroidColor.parseColor("#00E5FF")
                outlinePaint.strokeWidth = 10f
            })
        }
        waypoints.forEach { wp ->
            view.overlays.add(Marker(view).apply {
                position = GeoPoint(wp.lat, wp.lng)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = "%.5f, %.5f".format(wp.lat, wp.lng)
            })
        }
        you?.let {
            view.overlays.add(Marker(view).apply {
                position = GeoPoint(it.lat, it.lng)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                rotation = -bearingDeg
                title = "Spoofed position"
            })
        }

        if (recenterTo != null && recenterTo != lastRecenter[0]) {
            lastRecenter[0] = recenterTo
            view.controller.animateTo(GeoPoint(recenterTo.lat, recenterTo.lng))
        }
        view.invalidate()
    }
}

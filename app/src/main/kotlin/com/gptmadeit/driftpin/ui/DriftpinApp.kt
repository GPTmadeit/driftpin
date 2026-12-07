package com.gptmadeit.driftpin.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gptmadeit.driftpin.App
import com.gptmadeit.driftpin.geo.LatLng

@Composable
fun DriftpinApp(sharedTrack: Uri?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { DriftpinState(context, scope) }

    val engineState by state.engine.state.collectAsStateWithLifecycle()
    val places by App.instance.places.places.collectAsStateWithLifecycle()

    var showSettings by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }

    // Permissions needed before the engine can register as a provider / show its notification.
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    LaunchedEffect(Unit) {
        val want = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        perms.launch(want.toTypedArray())
        App.instance.updates.checkQuietly()
    }
    LaunchedEffect(sharedTrack) { sharedTrack?.let(state::importTrack) }

    val you = engineState.fix?.position

    Box(Modifier.fillMaxSize()) {
        MapCanvas(
            center = state.mapCenter,
            recenterTo = state.recenterTo,
            you = you,
            bearingDeg = engineState.fix?.bearingDeg ?: 0f,
            route = state.route,
            waypoints = state.waypoints.toList(),
            onTap = state::onTap,
            onLongPress = state::onLongPress,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatusBar(engineState, onSettings = { showSettings = true })
            if (!engineState.authorized) {
                Spacer(Modifier.height(8.dp))
                NotAuthorizedBanner { openDevOptions(context) }
            }
        }

        // Joystick floats above the panel while driving manually.
        if (state.tab == Tab.JOYSTICK && engineState.running) {
            Joystick(
                onChange = state::joystick,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 230.dp),
            )
        }

        ControlPanel(
            state = state,
            running = engineState.running,
            modifier = Modifier.align(Alignment.BottomCenter),
            onSave = { showSave = true },
        )
    }

    if (showSettings) SettingsDialog(state, places, onDismiss = { showSettings = false })
    if (showSave) SavePlaceDialog(
        onConfirm = { name -> state.savePlace(name); showSave = false },
        onDismiss = { showSave = false },
    )
}

@Composable
private fun StatusBar(s: com.gptmadeit.driftpin.mock.MockEngine.State, onSettings: () -> Unit) {
    Surface(color = Panel.copy(alpha = 0.92f), shape = RoundedCornerShape(14.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val dot = if (s.running) Cyan else TextDim
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(dot))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                val fix = s.fix
                Text(
                    if (s.running) "Driftpin · ${s.modeLabel}" else "Driftpin · off",
                    style = MaterialTheme.typography.titleSmall, color = Color(0xFFE6EDF5),
                )
                Text(
                    fix?.let {
                        "%.5f, %.5f · %.0f km/h · ±%.0fm · %d sats".format(
                            it.position.lat, it.position.lng, it.speedMps * 3.6, it.accuracyM, it.satellites,
                        )
                    } ?: "tap the map to drop a pin",
                    style = MaterialTheme.typography.bodySmall, color = TextDim,
                )
            }
            IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Settings", tint = Cyan) }
        }
    }
}

@Composable
private fun NotAuthorizedBanner(onFix: () -> Unit) {
    Surface(color = Pink.copy(alpha = 0.18f), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, null, tint = Pink)
            Spacer(Modifier.width(10.dp))
            Text(
                "Pick Driftpin as the mock location app in Developer options.",
                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = onFix) { Text("Open") }
        }
    }
}

@Composable
private fun ControlPanel(
    state: DriftpinState,
    running: Boolean,
    modifier: Modifier,
    onSave: () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Panel.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Tabs
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tab.entries.forEach { t ->
                    FilterChip(
                        selected = state.tab == t,
                        onClick = { state.tab = t },
                        label = { Text(t.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            when (state.tab) {
                Tab.FIXED -> FixedControls(state, onSave)
                Tab.JOYSTICK -> JoystickControls(state)
                Tab.ROUTE -> RouteControls(state)
            }

            val canStart = when (state.tab) {
                Tab.FIXED -> state.target != null
                Tab.JOYSTICK -> true
                Tab.ROUTE -> state.route.size >= 2
            }
            Button(
                onClick = { if (running) state.stop() else start(state) },
                enabled = running || canStart,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (running) Pink else Cyan, contentColor = VoidBlack,
                ),
            ) {
                Icon(if (running) Icons.Default.Stop else Icons.Default.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text(if (running) "Stop spoofing" else "Start spoofing", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

private fun start(state: DriftpinState) = when (state.tab) {
    Tab.FIXED -> state.startFixed()
    Tab.JOYSTICK -> state.startJoystick()
    Tab.ROUTE -> state.startRoute()
}

@Composable
private fun FixedControls(state: DriftpinState, onSave: () -> Unit) {
    val t = state.target
    Text(
        t?.let { "Pinned at %.5f, %.5f".format(it.lat, it.lng) }
            ?: "Tap or long-press the map to drop your pin.",
        style = MaterialTheme.typography.bodyMedium, color = TextDim,
    )
    val jump = state.jumpDistance()
    if (jump != null && jump > 2000) {
        Text(
            "⚠ %.0f km from the current fix — a real device can't teleport. Consider a route instead."
                .format(jump / 1000),
            style = MaterialTheme.typography.bodySmall, color = Pink,
        )
    }
    if (t != null) {
        OutlinedButton(onClick = onSave) {
            Icon(Icons.Default.BookmarkAdd, null); Spacer(Modifier.width(6.dp)); Text("Save this place")
        }
    }
}

@Composable
private fun JoystickControls(state: DriftpinState) {
    Text("Drag the stick to walk or drive. Let go to stop.", color = TextDim, style = MaterialTheme.typography.bodyMedium)
    TravelRow(state)
}

@Composable
private fun RouteControls(state: DriftpinState) {
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(state::importTrack)
    }
    Text(
        when {
            state.route.size >= 2 -> "Route: ${state.route.size} points${if (state.routeSnapped) " · on roads" else ""}"
            state.waypoints.isNotEmpty() -> "Tap more points to build a route (${state.waypoints.size})"
            else -> "Tap the map to add waypoints, or import a GPX/KML file."
        },
        color = TextDim, style = MaterialTheme.typography.bodyMedium,
    )
    state.routeNote?.let { Text(it, color = Cyan, style = MaterialTheme.typography.bodySmall) }
    TravelRow(state) { state.cruiseKmh = defaultKmh(it); state.snap() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Speed ${state.cruiseKmh.toInt()} km/h", Modifier.width(120.dp), style = MaterialTheme.typography.bodySmall)
        Slider(
            value = state.cruiseKmh, onValueChange = { state.cruiseKmh = it },
            valueRange = 3f..130f, modifier = Modifier.weight(1f),
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = state.loopRoute, onCheckedChange = { state.loopRoute = it })
        Spacer(Modifier.width(8.dp)); Text("Loop", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { picker.launch("*/*") }) { Icon(Icons.Default.UploadFile, null); Spacer(Modifier.width(4.dp)); Text("Import") }
        TextButton(onClick = state::clearRoute) { Icon(Icons.Default.Clear, null); Spacer(Modifier.width(4.dp)); Text("Clear") }
    }
}

@Composable
private fun TravelRow(state: DriftpinState, onPick: (TravelMode) -> Unit = {}) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TravelMode.entries.forEach { m ->
            FilterChip(
                selected = state.travel == m,
                onClick = { state.travel = m; onPick(m) },
                label = { Text(m.label) },
            )
        }
    }
}

private fun defaultKmh(m: TravelMode) = when (m) {
    TravelMode.WALK -> 5f; TravelMode.BIKE -> 20f; TravelMode.DRIVE -> 45f
}

@Composable
private fun SavePlaceDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(name) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Save place") },
        text = { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true) },
    )
}

@Composable
private fun SettingsDialog(
    state: DriftpinState,
    places: List<com.gptmadeit.driftpin.store.Place>,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val update by App.instance.updates.status.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        title = { Text("Driftpin") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = state.urban, onCheckedChange = { state.urban = it })
                    Spacer(Modifier.width(8.dp))
                    Column { Text("Urban GPS noise"); Text("Looser accuracy, more wander, fewer satellites", style = MaterialTheme.typography.bodySmall, color = TextDim) }
                }
                HorizontalDivider()
                Text("Saved places", style = MaterialTheme.typography.titleSmall)
                if (places.isEmpty()) Text("None yet — pin a spot and tap Save.", color = TextDim, style = MaterialTheme.typography.bodySmall)
                places.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Place, null, tint = Cyan)
                        Spacer(Modifier.width(8.dp))
                        Text(p.name, Modifier.weight(1f))
                        TextButton(onClick = { state.go(p.latLng); onDismiss() }) { Text("Go") }
                        IconButton(onClick = { App.instance.places.remove(p) }) { Icon(Icons.Default.Delete, "Delete", tint = TextDim) }
                    }
                }
                HorizontalDivider()
                Text("Setup", style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { openDevOptions(ctx) }) { Text("Open Developer options (pick mock app)") }
                HorizontalDivider()
                Text("Updates", style = MaterialTheme.typography.titleSmall)
                Text(App.instance.updates.summary(update), style = MaterialTheme.typography.bodySmall, color = TextDim)
                UpdateRow(update)
            }
        },
    )
}

@Composable
private fun UpdateRow(status: com.gptmadeit.driftpin.update.Updater.Status) {
    val ctx = LocalContext.current
    when (status) {
        is com.gptmadeit.driftpin.update.Updater.Status.Available ->
            Button(onClick = {
                if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
                } else App.instance.updates.install(status.release)
            }) { Text("Install ${status.release.tag}") }
        is com.gptmadeit.driftpin.update.Updater.Status.Failed ->
            TextButton(onClick = { App.instance.updates.check() }) { Text("Retry") }
        else -> TextButton(onClick = { App.instance.updates.check() }) { Text("Check for updates") }
    }
}

private fun openDevOptions(ctx: android.content.Context) {
    runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
        .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) } }
}

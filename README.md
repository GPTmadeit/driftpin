# Driftpin

A GPS location spoofer for stock, unrooted Android (built and tested against a Pixel 10a). Pick a
spot on the map and your phone reports being there — or walk around with a joystick, or follow a
real-road route or an imported GPX/KML track. The fixes it feeds are made to look like they came
from a real receiver: small positional wander, accuracy that breathes, believable altitude,
bearing and satellite counts, and speeds that accelerate and corner like a real device instead of
teleporting.

Driftpin uses Android's **built-in mock location** feature. It does **not** root your device, and
it does **not** hide that the location is mocked — any app that calls `Location.isMock()` /
`isFromMockProvider()` will still correctly see a mock. It's for developing and testing
location-aware apps, checking your own app's location-integrity handling, and privacy.

## Setup (one time)

1. Install the APK (see [Releases](https://github.com/GPTmadeit/driftpin/releases)).
2. Enable **Developer options**: Settings → About phone → tap *Build number* seven times.
3. Settings → System → Developer options → **Select mock location app** → **Driftpin**.
4. Open Driftpin and grant location + notification permission when asked.

If Driftpin isn't the selected mock app, it shows a banner with a shortcut to Developer options.

## Modes

- **Fixed** — tap or long-press to drop a pin; Driftpin holds you there with lifelike jitter. A
  teleport of more than ~2 km from the current fix is flagged, because a real device can't jump.
- **Joystick** — drag the stick to walk, cycle or drive under live control; let go to stop. Speed
  ramps up and down and turns are rate-limited.
- **Route** — tap waypoints (snapped to real roads via OSRM) or **import a GPX/KML** file, set a
  cruise speed and optional looping, and Driftpin drives it, slowing for corners.

Saved places let you jump back to spots you use often. The feed runs in a foreground service, so
it keeps going with the screen off until you tap **Stop** (in-app or from the notification).

## What it is not

Driftpin is deliberately the honest, stock-device version. It will not pass apps that detect mock
locations (many driver, banking, betting and anti-cheat apps do). That's by design — making a
spoof invisible to those checks is defeating anti-fraud systems, and Driftpin doesn't do it.

## Build

```bash
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:testDebugUnitTest    # unit tests (geo + motion realism)
```

The release key lives outside the repo in `~/.config/driftpin`; `keystore.properties` points at it
and is git-ignored. Without it, builds are debug-signed and can't update an installed release.

## Updates

Driftpin checks its GitHub Releases on launch and offers one-tap self-update from Settings. The
downloaded APK's signing certificate is checked against the running app before install, so it only
ever updates to a build from the same key.

## Credits

Built by GPTmadeit with Claude. Uses Jetpack Compose, osmdroid, OkHttp and kotlinx.serialization.
Map data © OpenStreetMap contributors; routing by the public OSRM demo server.

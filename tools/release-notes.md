**Driftpin** is a GPS location spoofer for stock, unrooted Android (built for the Pixel 10a). Drop a pin, drive a joystick, or follow a real-road route or GPX/KML track — with fixes that look like they came from a real receiver. It uses Android's built-in mock location feature and never hides that the location is mocked.

## What's new in {{VERSION}}

{{CHANGES}}

## Download

| File | What it is | How to open it |
|---|---|---|
| `Driftpin-android-v{{VERSION}}.apk` ({{SIZE}}) | The app, for Android 9 and newer | Download it on your phone, tap it, allow "install unknown apps" when Android asks |
| `SHA256SUMS.txt` | Checksum of the APK | `sha256sum -c SHA256SUMS.txt` to verify the download |

## Setup

1. Install the APK.
2. Enable Developer options (Settings → About phone → tap *Build number* seven times).
3. Developer options → **Select mock location app** → **Driftpin**.
4. Open Driftpin, grant location + notification permission.

## Install and update

- **First install:** download the APK above on your phone and open it.
- **Updates:** Driftpin checks this page on launch; open Settings → Install when a new version is out. It verifies the download is signed with the same key before handing it to Android's installer.

## Credits

Built by GPTmadeit with Claude. Uses Jetpack Compose, osmdroid, OkHttp and kotlinx.serialization. Map data © OpenStreetMap contributors.

# Changelog

## 0.1.0 — first release

- Fixed, Joystick and Route spoofing modes on stock, unrooted Android via the built-in mock
  location provider (GPS + network).
- Realistic fixes: gaussian positional wander, breathing accuracy, drifting altitude, believable
  bearing/speed accuracy and satellite counts; acceleration-limited speed and rate-limited turns.
- Real-road routing (OSRM) from tapped waypoints, plus GPX/KML import (share a track to Driftpin).
- Open-sky and urban GPS-noise profiles.
- Saved places, foreground-service feed with a Stop action, osmdroid map.
- Teleport-distance warning when a Fixed jump is too far to be physically plausible.
- Self-update from GitHub Releases with same-key signature verification.

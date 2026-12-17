# C-HR Launcher

A custom home-screen launcher and system-wide control bar for the aftermarket NWD head unit in a 2019 Toyota C-HR (right-hand drive). It runs on the unit's own Android 10 as a normal app. No root, no firmware changes, no CAN-bus writes.

## What works (tested on the head unit)

| Feature | Status |
|---|---|
| Home screen: clock, weather (Open-Meteo), suburb, Wi-Fi state | Working |
| Car image, headlight state from the firmware (`mcu_light_state`) | Working (reads 0 with lights off; lights-on not yet seen in the car) |
| Map (osmdroid / OpenStreetMap) with dimmed night style, current location | Working |
| Google Maps / Waze turn instruction shown on the map card | Code done, needs a real route to confirm |
| Music widget: art, title, artist, prev / play / next | Working with apps that publish a media session |
| Six-tile dock, each tile re-assignable in Settings | Working |
| **Control bar** over every app: mute, volume, prev / play / next, day/night, back, home, recents, navigate | Working |
| Bar hidden while reversing, and over camera and permission screens | Code done, reverse **must be tested in the car** |
| Theme: auto by headlights, auto by sunset, manual day, manual night | Working |
| Brightness: day/night levels, raised minimum, gradual fade | Working |
| Settings screen (appearance, display, audio, apps, vehicle, system) | Working |
| Battery voltage | **Not available**: the firmware only exposes it over a private serial protocol |

## Install

```sh
gradlew.bat assembleDebug
adb connect 192.168.68.72:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

One-time grants (all reversible, see [docs/SYSTEM_INTEGRATION.md](docs/SYSTEM_INTEGRATION.md)):

```sh
adb shell pm grant com.carlauncher android.permission.WRITE_SECURE_SETTINGS
adb shell pm grant com.carlauncher android.permission.ACCESS_FINE_LOCATION
adb shell appops set com.carlauncher WRITE_SETTINGS allow
adb shell cmd notification allow_listener com.carlauncher/com.carlauncher.MediaListener
adb shell settings put system whitelist_packagename com.carlauncher
adb shell settings put secure enabled_accessibility_services com.carlauncher/com.carlauncher.controlbar.ControlBarService
adb shell settings put secure accessibility_enabled 1
adb shell cmd package set-home-activity com.carlauncher/.ui.MainActivity
```

## Going back to the original launcher

The original launcher (`com.android.launcher`) is untouched.

```sh
adb shell cmd package set-home-activity com.android.launcher/com.android.launcher2.Launcher
adb shell settings put secure enabled_accessibility_services null
adb shell settings delete system whitelist_packagename
```

or *Settings → System → Restore original launcher* inside the app.

## Docs

- [docs/PROJECT_PLAN.md](docs/PROJECT_PLAN.md): phases and what's left
- [docs/HARDWARE_COMPATIBILITY.md](docs/HARDWARE_COMPATIBILITY.md): what the unit really is
- [docs/UI_SPECIFICATION.md](docs/UI_SPECIFICATION.md): layout, colours, control bar
- [docs/SYSTEM_INTEGRATION.md](docs/SYSTEM_INTEGRATION.md): firmware hooks, permissions, undo steps
- [docs/DEVELOPMENT_PROGRESS.md](docs/DEVELOPMENT_PROGRESS.md): development log
- [docs/TESTING.md](docs/TESTING.md): what's tested and the in-car checklist

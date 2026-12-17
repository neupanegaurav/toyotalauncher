# CLAUDE.md

Custom launcher for an NWD Allwinner T3 head unit (Android 10, armeabi-v7a, GLES 2, 2 GB). Read `docs/HARDWARE_COMPATIBILITY.md` before choosing libraries.

## Build and deploy

- Build: `cmd /c "C:\Users\nyaup\CarLauncher\gradlew.bat assembleDebug -q 2>&1"` (run from the project dir; the wrapper hardcodes the JDK 21 path).
- adb: `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`, device `192.168.68.72:5555` (Wi-Fi; reconnect with `adb connect` if it drops).
- Screenshots: use bash `adb exec-out screencap -p > file.png`. PowerShell `>` corrupts binary.

## Rules

- No CAN-bus writes, no MCU/firmware changes, no `com.nwd.action.*` command broadcasts, no headlight control.
- Don't root, flash, factory-reset, or remove system apps without the owner's explicit approval.
- Never show demo vehicle data without the DEMO badge. Unavailable data shows as unavailable.
- Keep `com.android.launcher` installed; it's the fallback.
- Device tests only while the car is parked.
- Commit in logical stages; never push without permission.

## Layout

- `controlbar/`: accessibility overlay bar, panel, self-enabler
- `data/`: prefs, weather
- `media/`: media sessions
- `system/`: audio, brightness, boot
- `theme/`: theme mode + manager
- `vehicle/`: provider interface, NWD provider (firmware settings), demo provider
- `ui/`: dashboard, app drawer, settings

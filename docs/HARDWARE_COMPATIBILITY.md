# Hardware compatibility

## What the unit actually is

The seller's listing (Android 13, 8 GB RAM, MediaTek) does not match the hardware. Measured over adb:

| | Listed | Measured |
|---|---|---|
| SoC | MediaTek octa-core | Allwinner T3 (`sun8iw11p1`), 4× Cortex-A7, **only 2 cores online** |
| ABI | arm64 | `armeabi-v7a` (32-bit) |
| GPU | – | Mali-400 MP, **OpenGL ES 2.0 only** |
| Android | 13 | **10 (API 29)** |
| RAM | 8 GB | **2 GB** |
| Storage | 128 GB | 24 GB |
| Display | – | 1024 × 600, 160 dpi (mdpi) |
| Firmware | – | `K2001Q_NWD_S212903.20201119`, `user/test-keys`, model "QUAD-CORE T3 P1" |
| Modem | 4G | No SIM, no telephony |
| Bluetooth | – | Separate GOC module (`com.bt.bc03`); Android's own Bluetooth stack is never enabled |

## Consequences for the design

- **Views, not Compose.** Compose on a dual-A7 with Mali-400 was too slow to start and scroll. Classic XML views with Kotlin.
- **osmdroid, not MapLibre.** MapLibre's native renderer needs GLES 3. osmdroid draws raster tiles on the CPU, which this unit manages.
- **SharedPreferences, not DataStore.** Same behaviour here; one less dependency and faster cold start.
- **minSdk 26, targetSdk 35**, but every API call is checked against API 29 (e.g. `LocationListener` has no default methods on 29).
- Night map is a `ColorMatrix` on the tile overlay. Cheap on CPU and doesn't need a second tile set.

## Firmware features found

| What | Where | Used |
|---|---|---|
| Headlights on/off | `Settings.System mcu_light_state` (0/1) | Read |
| Reverse gear | `Settings.System mcu_backcar_state` (0/1) | Read (hide bar) |
| Backlight % | `mcu_back_light_day`, `mcu_back_light_night`, `key_system_true_value_backlight` | Read |
| Backlight range | `key_system_min_backlight=80`, `key_system_max_backlight=255` | Read (maps `screen_brightness` to %) |
| Steering / panel keys | broadcast `com.nwd.action.ACTION_OS_KEY_VALUE` (`extra_key_name`, `extra_key_code`, `extra_key_type` as Byte) | Read (shown in Settings → Vehicle) |
| Steering key learning | `com.nwd.factory.setting/com.nwd.factory.study.StudyMainActivity` | Opened from Settings |
| Background app killer | `nwdbackground` service, whitelist in `Settings.System whitelist_packagename` | Launcher added |
| Battery voltage | `ACTION_QUERY_CAN_BATTERY_VOLTAGE` → private UART protocol in `com.nwd.kernel.setting` | **Not used**, protocol undocumented |
| Navigation app | `Settings.System navigation_packagename` | Not changed |

## Not possible on this unit without root or firmware changes

- Reserving a screen strip for the bar: `wm overscan` is ignored by this firmware.
- Restyling the firmware's top status bar (`com.nwd.statusbartop`).
- Stopping the firmware's default action for a steering button (the launcher only listens).
- Live battery voltage.

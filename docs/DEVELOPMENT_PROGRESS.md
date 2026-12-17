# Development log

## Device changes made outside the app (all reversible)

| Change | Undo |
|---|---|
| Removed for user 0: `com.lsx.carrec2021`, `com.nwd.logrecorder`, `com.nwd.dvd`, `com.nwd.guidebookskin`, `com.nwd.filemanager`, `com.android.chrome`, `com.google.android.youtube`, `com.android.traceur`, `com.android.bookmarkprovider`, `com.android.dreams.basic`, `com.android.wallpapercropper`, `com.android.wallpaperbackup`, `com.nwd.carstore.service`, **`com.nwd.android.phone`** | `adb shell pm install-existing <package>` |
| Animation scales 1.0 → 0.5 | `settings put global window_animation_scale 1` (and transition/animator) |
| Cleared data of Maps, Play services, Play Store | n/a (they re-sync) |
| `mcu_back_light_night` 24 → 35 | `settings put system mcu_back_light_night 24` |
| Screensaver off | `settings put secure screensaver_enabled 1` |
| `whitelist_packagename=com.carlauncher` | `settings delete system whitelist_packagename` |
| HOME set to `com.carlauncher` | see README |

⚠ Removing `com.nwd.android.phone` probably breaks Bluetooth phone calls. Re-install it if calls are needed.

## Log

**v0.1**: Java launcher matching the first mockup; volume/brightness sliders on the dashboard.

**v0.2**: Night map style, brightness mapped to the firmware's backlight percent (fixed a negative-backlight bug), minimum brightness floor.

**v0.3 (17 Dec 2026)**
- Rewritten in Kotlin with an app-level repository layer (`AppPrefs`, `WeatherRepository`, `MediaRepository`, `VehicleHub`, `ThemeManager`).
- Dashboard sliders replaced by the system-wide control bar from the new mockup.
- Found and worked around the firmware's background-service killer (whitelist setting) and accessibility reset on update (self re-enable).
- Steering key extras arrive as `Byte`; parsing made type-agnostic.
- Brightness panel width fixed (overlay root params were lost on inflate).
- Settings screen with six categories.
- Git repository created (local only, nothing pushed).

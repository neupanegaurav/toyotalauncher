# System integration

Everything here uses standard Android APIs or firmware settings that the firmware itself reads. Nothing writes to the CAN bus, the MCU, or system partitions. Each change has an undo command.

## Components

| Component | Type | Purpose |
|---|---|---|
| `ui.MainActivity` | HOME activity | Dashboard |
| `controlbar.ControlBarService` | Accessibility service | Draws the control bar over every app (`TYPE_ACCESSIBILITY_OVERLAY`), performs back/home/recents, tracks the foreground app for safety hiding |
| `MediaListener` | Notification listener | Media sessions for the music widget and bar; Maps/Waze turn instructions |
| `system.BootReceiver` | Receiver | Startup volume; re-enables the control bar after boot and after updates |

## Grants and how to undo them

| Grant | Command | Undo |
|---|---|---|
| Location | `pm grant com.carlauncher android.permission.ACCESS_FINE_LOCATION` | `pm revoke …` |
| Change brightness | `appops set com.carlauncher WRITE_SETTINGS allow` | `appops set … default` |
| Notification access | `cmd notification allow_listener com.carlauncher/com.carlauncher.MediaListener` | `cmd notification disallow_listener …` |
| Secure settings (animation scale, self-enable bar) | `pm grant com.carlauncher android.permission.WRITE_SECURE_SETTINGS` | `pm revoke …` |
| Control bar | `settings put secure enabled_accessibility_services com.carlauncher/com.carlauncher.controlbar.ControlBarService` + `settings put secure accessibility_enabled 1` | `settings put secure enabled_accessibility_services null` |
| Survive NWD background killer | `settings put system whitelist_packagename com.carlauncher` | `settings delete system whitelist_packagename` |
| Hide firmware top bar (set by the app itself while the control bar shows at the bottom) | `settings put global policy_control immersive.status=*` | `settings put global policy_control null` (the app also clears it whenever the bar goes away) |
| Default home | `cmd package set-home-activity com.carlauncher/.ui.MainActivity` | `cmd package set-home-activity com.android.launcher/com.android.launcher2.Launcher` |

## Why the control bar is an accessibility overlay

- `TYPE_APPLICATION_OVERLAY` windows sit below the firmware status bar and can't press back/home.
- `TYPE_ACCESSIBILITY_OVERLAY` sits above it, needs no extra permission once the service is enabled, and the service can call `performGlobalAction(BACK/HOME/RECENTS)`.
- It does not read screen content (`canRetrieveWindowContent=false`). It only gets window-change events to learn the foreground package.

### Firmware behaviour found while integrating

1. **Background killer.** `NwdBackgroundManagerService` (`dumpsys nwdbackground`) stops background services of apps not on its whitelist, so the accessibility service was never bound. Its built-in list covers NWD, Google, ZLink and similar apps. It also reads extra packages from `Settings.System whitelist_packagename` (comma-separated). Adding `com.carlauncher` there fixed binding.
2. **Disabled on update.** Reinstalling the APK clears it from `enabled_accessibility_services`. With `WRITE_SECURE_SETTINGS` granted, `ControlBarEnabler` puts it back on app start, boot, and `MY_PACKAGE_REPLACED`.
3. **No reserved area.** `wm overscan 0,0,0,64` is ignored. So, as in the mockup, a bottom bar floats over the bottom 64 dp of other apps. The launcher's own screens pad themselves. *Settings → Appearance → Control bar position → Top* places it exactly over the firmware status bar instead, which covers nothing.

### Making the bar "the" system navigation bar: what was tried

| Approach | Result |
|---|---|
| Platform-signed app registering a real `TYPE_NAVIGATION_BAR` | Not possible: firmware says `test-keys`, but its platform cert (SHA-1 `b6a1684c…`) is **not** the public AOSP test key (`27196e38…`) |
| Framework overlay enabling `config_showNavigationBar` at 64 dp | Rejected: Android 10 refuses unsigned framework overlays, and this framework declares no `<overlayable>` groups |
| `wm overscan` to reserve the strip | Ignored by this firmware |
| Hide firmware top bar via `policy_control immersive.status=*`, bar floats at bottom | **Works.** This is what's used (Settings → Appearance → Hide the original top bar) |

With root (spare unit, approved 18 Dec 2026; adb already runs as uid 0 with SELinux permissive, `ro.secure=0`, so nothing was flashed):

| Approach | Result |
|---|---|
| Bottom display cutout via a preinstalled overlay in `/product/overlay` | Not installed: this `WmDisplayCutout` only computes left/right insets on a landscape-native panel, so a bottom band would squeeze apps from both sides |
| NWD's own `/data/nwdappconfig/app/NavigationBar.xml` (`orientation="bottom"`) | Parsed by `com.nwd.app.NwdNaviBarManager`, but nothing in this build uses it (the `com.nwd.statusbarbottom` app isn't installed). Tried, then restored the original file (md5 `8cdc564b…`) |
| `wm overscan` as root | Still ignored; the firmware never even writes it to `display_settings.xml` |

Partition backups (boot, vbmeta ×3, misc, env) and the original `NavigationBar.xml` are in `C:\Users\nyaup\CarLauncher-device-backup`.

Still left: patching `services.jar` (DisplayPolicy) or Magisk + an LSPosed hook. Both rewrite core system or boot code.

So the control bar is the only navigation bar, always at the bottom, but apps still draw under its 64 dp. Reserving real space needs root or a rebuilt SystemUI/firmware, which hasn't been approved.

## Safety hiding

The bar window is **removed** (not just made invisible) when:

- `mcu_backcar_state == 1` (reverse), or
- the foreground package is one of `com.nwd.backcar`, `com.nwd.carkit360camera`, `com.nwd.carkithd2cam`, or a package installer / permission controller.

It comes back when the condition clears. Reverse detection has only been read at 0 (parked). **Confirm in the car** (see TESTING.md).

## Brightness

`screen_brightness` (0–255) is mapped by the firmware onto its MCU backlight as `(value − 80) / 175`. Writing below 80 gave a negative backlight, so the launcher works in backlight percent and never writes below `key_system_min_backlight`. The user-set floor (default 10 %) is stored in the app, not the firmware. Theme changes fade over about 1 s (16 steps) instead of jumping.

## Steering wheel keys

- The firmware broadcasts every steering and panel key as `com.nwd.action.ACTION_OS_KEY_VALUE`. The launcher logs the last key in *Settings → Vehicle* so key names can be mapped.
- **Re-learning** what each physical button sends is done in the firmware's own screen, `StudyMainActivity`, opened from *Settings → Vehicle → Steering wheel learning*. It must be done in the car with the ignition on.
- The launcher can *add* behaviour to a key it receives. It **cannot stop** the firmware's own action for that key. An app-level remap is therefore only safe for keys the firmware leaves unused.

## Not used on purpose

- `com.nwd.action.*` command broadcasts (SET_MUTE, INJECT_KEY, REQUEST_SET_SYSTEM_VOLUME, …): undocumented, so the launcher uses Android's `AudioManager` instead.
- The battery-voltage query (private UART protocol).
- Any CAN-bus write, MCU setting, or headlight control.

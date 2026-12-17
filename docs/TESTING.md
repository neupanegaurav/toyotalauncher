# Testing

## Done on the head unit (parked, 17 Dec 2026)

| Test | Result |
|---|---|
| Build `assembleDebug`, install over adb | Pass |
| Launcher starts as HOME, no crash in `logcat -b crash` | Pass |
| Control bar appears over the launcher and over Google Maps | Pass |
| Bar survives an APK update (self re-enable) | Pass |
| Long-press sun/moon opens the brightness + theme panel | Pass |
| Panel reflects real backlight (5 % read from firmware) | Pass |
| Headlight state read (`mcu_light_state=0` → "Lights off") | Pass (off state only) |
| Steering/panel key broadcasts received | Pass (key events seen in logcat while buttons were used) |
| Weather + suburb from location | Pass |
| Day theme screenshot | Pass |

## Must be tested in the car (parked, then driving where noted)

Do these with the car **parked** unless the step says otherwise.

1. **Reverse.** Engage reverse with the handbrake on. The bar must disappear before the camera image shows. Back to P: the bar returns.
2. **360 / HD camera** apps: open each one; the bar must not be visible.
3. **Headlights.** Turn the lights on with theme *Auto · lights*. The screen must change to night within about 2 s, and brightness must fade to the night level rather than jump. *Settings → Vehicle* must show "Lights on".
4. **Steering keys.** Press each steering button and note the key name shown in *Settings → Vehicle → Last key*. Send the list so the names can be mapped.
5. **Volume.** Move the bar's slider and check the actual speaker volume follows. The firmware has its own volume path (`nwdaudio`), which needs confirming.
6. **Ignition cycles.** Turn ACC off and on five times. The launcher must come back as home, and the bar must come back without adb.
7. **Bluetooth calls.** `com.nwd.android.phone` was removed earlier. Re-install it (`adb shell pm install-existing com.nwd.android.phone`) and confirm an incoming call shows.
8. **CarPlay (ZLink).** The bar floats over ZLink's bottom edge. Check nothing important is covered. If it is, use *bar position → Top*.
9. **Driving (passenger operates).** Glare and readability, day and night.

## Not yet covered

- No automated tests. The logic that would benefit most (`ThemeManager.compute`, brightness mapping) is small and pure enough to unit-test next.

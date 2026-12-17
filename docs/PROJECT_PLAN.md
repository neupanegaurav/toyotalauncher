# Project plan

| Phase | Scope | State |
|---|---|---|
| 1. Discovery | Verify the hardware, find firmware hooks, back up the original launcher choice | Done |
| 2. Core launcher | Kotlin dashboard, weather, map, media, dock, themes | Done |
| 3. Control bar | System-wide bar, safety hiding, brightness panel | Done; reverse test pending |
| 4. Settings | Six categories, permissions overview, restore original launcher | Done |
| 5. Vehicle data | Read-only firmware provider + labelled demo provider | Done for lights / reverse / keys; voltage not possible |
| 6. In-car validation | Checklist in TESTING.md | **Next**, needs the car |
| 7. Polish | Steering key actions for unused keys, unit tests, signed release build | After phase 6 |

## Decisions

- Native Kotlin + Views (not Compose / MapLibre) because of the GLES 2 dual-core hardware. See HARDWARE_COMPATIBILITY.md.
- Accessibility overlay for the bar, because it is the only non-root way to draw above the firmware status bar and press back/home.
- No CAN, MCU, or undocumented protocol use. Vehicle data that isn't exposed as a setting is shown as unavailable.

## Open questions for the owner

1. Keep the bar at the bottom (as in the mockup, floats over apps) or move it to the top (covers the firmware status bar, nothing hidden)?
2. Which steering buttons, if any, should get launcher actions?
3. Re-install the NWD Bluetooth phone app (removed earlier)?

# UI specification

Screen 1024 × 600 at 160 dpi, so 1 dp = 1 px. Day and night share the same layout. Only colours change (`values/colors.xml` / `values-night/colors.xml`).

## Dashboard

```
┌───────────────────────────────────────────────────────────────┐
│ 11:53 PM │ ☾ 20°C Canberra                      [DEMO] ⌔ [V] │  status row
│ (Toyota) │ C-HR          ┌──────────────────────────────────┐ │
│                          │  ▲ Where to? / 300 m  Hindmarsh  │ │
│      [car image]         │                                  │ │
│                          │           map (osmdroid)         │ │
│ ≡D Lights off            └──────────────────────────────────┘ │
│ [art] Song / Artist  ⏮ ▶ ⏭ │ CarPlay BT Spotify Radio Apps ⚙ │
├───────────────────────────────────────────────────────────────┤
│ 🔇 ━━━━━━━━━━━ 🔊 │ ⏮ (▶) ⏭ │ (☀|☾) │ ↶  ⌂  ▢  ➤            │  control bar 64 dp
└───────────────────────────────────────────────────────────────┘
```

- `[DEMO]` badge appears only when the demo vehicle source is selected. Demo values never appear without it.
- `[V]` voltage only appears if a provider reports a real value (none today).
- Map tap opens the chosen navigation app.
- Dock tiles: default CarPlay (ZLink), Bluetooth (NWD BT app), Music (Spotify), Radio (NWD), Apps, Settings. Any tile can be set to any app in Settings, and it then shows that app's icon and name.

## Colours

| Token | Day | Night |
|---|---|---|
| `bg` | `#F2F3F5` | `#0B0D10` |
| `text_primary` | `#111317` | `#F2F4F7` |
| `text_secondary` | `#5D6470` | `#8A93A0` |
| Accent (bar active, play) | `#0A84FF` | `#0A84FF` |
| Control bar | `#000000`, white icons | same |

## Control bar

- Always black, white icons, blue for the active state (mute on, current theme).
- Height 64 dp (≈ 10.7 % of 600 px). Adjustable from 56 to 80 dp.
- Groups, left to right: **Audio** (mute, volume slider, volume) · **Media** (prev, play/pause, next) · **Display** (sun/moon toggle) · **Navigation** (back, home, recents, navigate).
- Sun/moon tap switches to manual day/night. Long-press opens the panel: a brightness slider (floor = minimum brightness setting) and chips for *Auto · lights*, *Auto · sunset*, *Day*, *Night*. The panel closes after 6 s without touches.
- Position: bottom (default, matches the mockup) or top (covers the firmware status bar).
- Never auto-hides, except for the safety cases in SYSTEM_INTEGRATION.md.

## Touch targets

All buttons are at least 48 × 48 dp; bar buttons are 56 dp wide. Text is at least 15 sp on the bar and 18 sp on the dashboard, to be readable at arm's length.

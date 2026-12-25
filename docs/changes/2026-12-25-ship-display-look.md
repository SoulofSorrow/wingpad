---
date: 2026-12-25
type: feature
scope: app/src/main/kotlin/app/wingpad/ui
files: [app/src/main/kotlin/app/wingpad/ui/Hud.kt, app/src/main/kotlin/app/wingpad/ui/Theme.kt, app/src/main/kotlin/app/wingpad/ui/Instruments.kt, app/src/main/kotlin/app/wingpad/ui/CockpitScreen.kt, app/src/main/kotlin/app/wingpad/ui/DeckScreen.kt, app/src/main/kotlin/app/wingpad/ui/PilotScreen.kt, app/src/main/kotlin/app/wingpad/ui/SettingsScreen.kt, app/src/main/kotlin/app/wingpad/ui/WingPadApp.kt, app/src/main/res/font/saira.ttf, third_party/saira/OFL.txt]
breaking: false
---
# Look of a ship display

## Context

- Request: the app should look like Star Citizen.
- Limit: `third_party/star-citizen/LICENSE`, section 3, allows no game artwork, icons or logos and requires own branding.

## Change

- `ui/Hud.kt` (new): building blocks `backdrop`, `frame`, `PanelTitle`, `segments`, `lightBar`, `HudButton`, `HudOutlinedButton`, `Caps`.
- `ui/Theme.kt`: blue palette, Material shapes with cut corners, typeface Saira narrowed to 88 % for all text.
- `ui/WingPadApp.kt`: own navigation keys instead of the Material rail and bar.
- `ui/Instruments.kt`, `ui/CockpitScreen.kt`, `ui/DeckScreen.kt`, `ui/PilotScreen.kt`, `ui/SettingsScreen.kt`: use the building blocks. Behavior is unchanged.
- `app/src/main/res/values/themes.xml`, `ic_launcher_foreground.xml`: start screen and launcher icon in the new colors.
- `app/build.gradle.kts`: version 0.3.0 (`versionCode` 3).

## Decisions

- Everything is drawn in code or comes from the open font Saira. Rejected: icons, logos and the font `CIGGEOCON` of the game, because the license forbids them.
- `Caps` changes only what is drawn. Screen readers and tests get the original text.
- Switched-off keys have a dimmed label besides the unlit bar, so the state does not depend on color alone.

## Usage / Verification

```bash
./gradlew :app:testDebugUnitTest
```

Screenshots: `app/build/screens/*.png`.

## Follow-ups

- Colors per ship maker are not implemented.

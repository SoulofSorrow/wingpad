---
date: 2026-12-25
type: feature
scope: core, app
files: [core/src/main/kotlin/app/wingpad/core/Alerts.kt, core/src/main/kotlin/app/wingpad/core/DemoGame.kt, app/src/main/kotlin/app/wingpad/AlertPlayer.kt, app/src/main/kotlin/app/wingpad/AppViewModel.kt, app/src/main/kotlin/app/wingpad/SettingsStore.kt, app/src/main/kotlin/app/wingpad/ui/Alerts.kt, app/src/main/kotlin/app/wingpad/ui/WingPadApp.kt]
breaking: false
---
# Alerts and split view

## Context

- Warnings were visible only as small lamps on the cockpit screen.
- On a tablet the player had to switch between cockpit and deck.

## Change

- `core/Alerts.kt` (new): `Alert`, `AlertWatch`, `ringAlerts()`, `AlertSound` (computed tones).
- `core/DemoGame.kt`: each minute shows a missile (20 to 26 s), a hit (32 to 35 s) and weak shields (44 to 50 s).
- `app/AlertPlayer.kt` (new): plays the tones with `AudioTrack`, usage `USAGE_GAME`.
- `app/SettingsStore.kt`: settings `alertSound` and `alertFrame`, both on by default.
- `ui/Alerts.kt` (new): `AlertFrame` and `AlertTags`.
- `ui/WingPadApp.kt`: `Tab.SPLIT`, only on windows whose shorter side is at least 600 dp, and the first screen there.
- `app/build.gradle.kts`: version 0.4.0 (`versionCode` 4).

## Decisions

- Alerts linger 1.5 s, because the lamps of the game blink. Rejected: following each blink, because every blink would restart the sound.
- Tones are computed. Rejected: sounds of the game, because the license forbids them.
- Media volume instead of alarm volume, so the volume keys work as expected and silence is possible.

## Usage / Verification

```bash
./gradlew :core:test --tests '*AlertsTest*' :app:testDebugUnitTest --tests '*tablet*' --tests '*missile*'
```

## Follow-ups

- The sound was not heard on a physical device yet.

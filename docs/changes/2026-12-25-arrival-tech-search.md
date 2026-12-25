---
date: 2026-12-25
type: feature
scope: core, app
files: [core/src/main/kotlin/app/wingpad/core/Alerts.kt, core/src/main/kotlin/app/wingpad/core/Tech.kt, core/src/main/kotlin/app/wingpad/core/Discovery.kt, core/src/main/kotlin/app/wingpad/core/TelemetryClient.kt, core/src/main/kotlin/app/wingpad/core/TelemetryReducer.kt, core/src/main/kotlin/app/wingpad/core/DemoGame.kt, app/src/main/kotlin/app/wingpad/AppViewModel.kt, app/src/main/kotlin/app/wingpad/ui/TechScreen.kt, app/src/main/kotlin/app/wingpad/ui/SettingsScreen.kt]
breaking: false
---
# Arrival signal, tech screen, search for the PC

## Context

- Long quantum jumps end without a signal on the tablet.
- The player could not tell whether the PC, the connection or the server causes a jerky game.
- The address of the PC had to be typed by hand.

## Change

- `core/Alerts.kt`: `Alert.ARRIVAL`, on from 15 s before the end of a jump.
- `core/Tech.kt` (new), `core/TelemetryReducer.kt`: `Telemetry.tech` from `GameFrame.debug`, `Tech.troubles()`.
- `core/Discovery.kt` (new): `neighbours()`, `homeNetworkHosts()`, `findGames()`.
- `core/TelemetryClient.kt`: `answersLikeTheGame()`; `openChannel()` is shared with it.
- `core/DemoGame.kt`: sends performance data; the server is slow from 30 to 45 s of each minute.
- `ui/TechScreen.kt` (new), `Tab.TECH`; `ui/SettingsScreen.kt`: button "Find PC".
- `app/build.gradle.kts`: version 0.5.0 (`versionCode` 5).

## Decisions

- Port search instead of mDNS, because the game does not announce itself.
- The search only fills in the address. Connecting without a press could send the passphrase to a stranger's computer.
- Only the last number of the address varies, so larger networks are searched in part. That covers usual home routers and keeps the search to a few seconds.

## Usage / Verification

```bash
./gradlew :core:test --tests '*TechTest*' --tests '*DiscoveryTest*' --tests '*AlertsTest*' :app:testDebugUnitTest
```

## Follow-ups

- The search was tested against the mock server on one computer, not in a real Wi-Fi.
- A PC in a different subnet, for example a guest network, is not found.

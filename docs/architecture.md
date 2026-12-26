# Architecture

## Modules

| Module | Type | Content |
| --- | --- | --- |
| `core` | Kotlin JVM library | Protocol files, gRPC client, mapping of frames, action catalogue, deck logic, demo game |
| `app` | Android app (Compose) | Screens, settings, keystore, lifecycle |
| `mockserver` | Kotlin JVM program | Fake game over gRPC, used by `make mock` and by the tests of `core` |

## Data flow

1. `TelemetryClient.run()` opens a plaintext gRPC channel to `host:2942` and sends `authorization: Bearer <passphrase>` with each call.
2. It calls `ListTriggerableActions`, then reads `TelemetryStream` (about 20 frames per second).
3. `TelemetryReducer.absorb()` turns each frame into an immutable `Telemetry`. It must see every frame, because contract details and life events are sent once.
4. `AppViewModel` exposes the newest `Telemetry` as a `StateFlow`; the screens draw it.
5. A press calls `AppViewModel.press()`, which calls `GameLink.trigger()`.

`GameLink` has two implementations: `TelemetryClient` (game) and `DemoLink` (built-in demo).

## Connection behavior

| Situation | Behavior |
| --- | --- |
| App leaves the screen | Connection closes; it reopens on return |
| Session ends | Reconnect after 1 s, doubling to 30 s, with 20 percent jitter |
| `UNAUTHENTICATED` | State `BadPassphrase`, no retry until the player changes the connection |
| No new `sequence` for 5 s | State `Online(stale = true)`, values are dimmed |
| No message for 10 s | Probe with `ListTriggerableActions`; no answer ends the session |
| `ListTriggerableActions` refused | Telemetry continues, the deck reports that actions are off |

## Shared layout with WingView

- `WingViewLink` connects to port 2943 of the game's host and offers `onPc`, the panels the PC shows, or null without WingView. Protocol: [shared-layout.md](shared-layout.md).
- `AppViewModel.wingView` is null in the demo, without a passphrase and with `Settings.shareLayout` off. It runs only while the app is on screen.
- `SharedPages` in `AppViewModel` gives WingView the own pages of the deck (`DeckLayout.own`). It refuses changes while the player edits on the tablet, and drops presses for 400 ms after a change.
- `CockpitScreen` leaves these panels out and marks them while editing. `Settings.panels` never changes because of it.

## Alerts

| Alert | Cause | Sound |
| --- | --- | --- |
| `MISSILE` | Lamp `MISL` is lit | Repeats every 900 ms, silences the others |
| `HIT` | Lamp `HIT` is lit | Once |
| `DOWNED` | Event `ACTOR_DOWNED`; lasts 10 s, because the game does not report getting up | Once |
| `SHIELDS_LOW` | `Ship.shield` below 0.25 until 0.35 is reached; not while landed or shields are off | Once |
| `FUEL_LOW` | Hydrogen or quantum fuel below 0.15 until 0.2 is reached; not while landed | Once |
| `ARRIVAL` | Quantum travel with 15 s or less left, until the jump ends | Once |

- `AlertWatch` decides, `ringAlerts()` times the sounds (both in `core/src/main/kotlin/app/wingpad/core/Alerts.kt`), `AlertPlayer` plays them, `ui/Alerts.kt` draws them.
- An alert ends 1.5 s after its cause, and at once when values are outdated, missing or the character is dead.

## Tech screen

- Source: `GameFrame.debug`, present only while `server.game.telemetry.debug.displayinfo` is on ("Game Telemetry Debug Info").
- `Tech.troubles()` in `core/src/main/kotlin/app/wingpad/core/Tech.kt` names likely causes. Its limits are rules of thumb of this app.

## Search for the PC

- `findGames()` in `core/src/main/kotlin/app/wingpad/core/Discovery.kt` tries the port on the up to 253 neighbours in each private IPv4 network of the device.
- It starts only when the player presses the button, and it never sends the passphrase.
- A computer counts as found when it answers `ListTriggerableActions` or refuses it like the game does.

## Layout, icons, banner

- `Settings.layout`, `buttonSize`, `panels`, `split` hold the arrangement (`core/src/main/kotlin/app/wingpad/core/Deck.kt`, `Panels.kt`). Edits are saved at once; `Settings.arrangedLike()` takes them back.
- `ui/Reorder.kt` drags items of both lazy grids. The grid needs `userScrollEnabled = false` during a drag, otherwise its scrolling takes the finger.
- `ui/ActionIcons.kt` and `res/drawable/mdi_*.xml` are written by `third_party/material-design-icons/import_icons.py`. Do not edit them by hand.
- `BannerStore` keeps the player's picture in `noBackupFilesDir/banner.png`. It never leaves the device.

## Rules that must hold

- No logo or artwork of the game in the repository or the APK (section 3 of `third_party/star-citizen/LICENSE`).

- Alerts only inform. They never trigger an action.
- The alert frame pulses about once per second. Never make it flash three or more times per second (risk of seizures).
- Only a press by the player may reach `GameLink.trigger()`. `PageFollower` changes the visible page and nothing else.
- Presses within 400 ms after an automatic page change are dropped (`PAGE_SWITCH_GUARD_MS`).
- `parseEndpoint()` refuses public addresses, because the connection is not encrypted.
- The passphrase is never logged and never stored in plain text. `Passphrase.toString()` hides it.
- Lamps on buttons show `Telemetry.toggles` from the game, never a guess from the last press.

## Where to change what

| Task | Place |
| --- | --- |
| New action label | `core/src/main/resources/app/wingpad/core/actions.tsv`, then copy it to `assets/actions.tsv` of WingView |
| State lamp for an action | `toggles()` in `core/src/main/kotlin/app/wingpad/core/TelemetryReducer.kt` |
| Icon of an action | `third_party/material-design-icons/icons.tsv`, then run `import_icons.py` |
| New instrument panel | `PanelId` in `Panels.kt`, `PanelContent()` and `label()` in `ui/CockpitScreen.kt` |
| Default instruments | `PanelLayout.DEFAULT` in `Panels.kt` |
| Default buttons | `DeckLayout.DEFAULT` in `core/src/main/kotlin/app/wingpad/core/Deck.kt` |
| New protocol version | Replace the files in `core/src/main/proto` with those of the matching SDK release |

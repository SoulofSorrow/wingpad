---
date: 2026-12-25
type: feature
scope: core, app
files: [core/src/main/kotlin/app/wingpad/core/Deck.kt, core/src/main/kotlin/app/wingpad/core/Panels.kt, core/src/main/kotlin/app/wingpad/core/Telemetry.kt, core/src/main/kotlin/app/wingpad/core/TelemetryReducer.kt, core/src/main/kotlin/app/wingpad/core/DemoGame.kt, core/src/main/resources/app/wingpad/core/actions.tsv, app/src/main/kotlin/app/wingpad/ui/CockpitScreen.kt, app/src/main/kotlin/app/wingpad/ui/DeckScreen.kt, core/src/main/kotlin/app/wingpad/core/Alerts.kt, app/src/main/kotlin/app/wingpad/ui/PilotScreen.kt, app/src/main/kotlin/app/wingpad/SettingsStore.kt, app/src/main/kotlin/app/wingpad/MainActivity.kt, Makefile, .gitattributes]
breaking: false
---
# Assist page, power panel, more alerts and values

## Context

The comparison with the protocol showed gaps: most flight assists were on no page, and the single power systems were not shown.

## Change

- `DeckPage.ASSIST` with 16 buttons. `DeckLayout.decode()` gives it to saved layouts, because missing pages get their defaults.
- `PowerSystem`, `Ship.power` and `PanelId.POWER`. The panel only shows; the game offers actions for engines, weapons, shields and all power, and those are deck buttons.
- `PanelLayout.encode()` ends with a version. An unchanged cockpit from 0.6.x gains the panel; a changed one keeps its panels.
- `v_ifcs_core_toggle` and `v_ifcs_core_off` need confirmation (`c` in `actions.tsv`).
- German labels say "ausfahren" and "einfahren", because "aus" also means "off".

- `DeckPage.OWN` starts empty.
- `Weapons.guns` groups weapons by name and condition; `Pilot.seat`, `Vitals.gravity`, `Vitals.pressure`, `Vitals.intoxication` are new and shown.
- `Alert.FUEL_LOW`: hydrogen or quantum fuel below 15 %, off again from 20 %, never while landed. `Alert.DOWNED`: lasts 10 seconds.
- `Settings.fullScreen` hides the system bars; off by default.
- `Makefile`: `tag` uses `tea` for a Gitea release. `.gitattributes` fixes line endings.

## Decisions

- `Telemetry.downs` counts instead of a flag: the game reports going down but not getting up, and a flag in one frame could be missed.
- Confirmation for the IFCS core: switching it off by accident in flight can cost the ship.

## Usage / Verification

- `make test`

## Follow-ups

- Not yet tested with the real game or on a tablet.

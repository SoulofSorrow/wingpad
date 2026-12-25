---
date: 2026-12-25
type: fix
scope: app
files: [app/src/main/kotlin/app/wingpad/BannerStore.kt, app/src/main/kotlin/app/wingpad/ui/WingPadApp.kt, app/src/main/kotlin/app/wingpad/ui/CockpitScreen.kt, app/src/main/kotlin/app/wingpad/ui/PilotScreen.kt, app/src/test/kotlin/app/wingpad/AppTest.kt]
breaking: false
---
# Review fixes

## Context

Review of all features against the code, and comparison with the protocol and `actions.toml` of `cig-oss/sc-stardeck-plugin`.

## Change

- `BannerStore.choose()` drops the alpha channel of pictures that have no transparent pixel.
- `WingPadApp`: one state (`before`) instead of two, so an edit never lasts without something to discard to.
- Values that were read but never shown: `Flight.atmosphere`, `Flight.boostEngaged`, `Vitals.radiation`, `Telemetry.game`.

## Comparison with the game

| Part | Result |
| --- | --- |
| Actions | All 193 of `actions.toml` are in `actions.tsv`; 78 are on a page by default, the rest can be added |
| State lamps | All switches the official plugin mirrors are mirrored |
| Not shown | Advanced HUD, course prediction, landing assist, single power systems, gravity, pressure, intoxication, seat name, single weapons, `ACTOR_DOWNED` |
| Not useful on a tablet | `ForceFeedbackFrame` |

## Decisions

- The list above stays open instead of being filled in at once: the player decides what is worth the space.

## Usage / Verification

- `make test`
- The client was shrunk with the release rules by R8 9.5.29 and run on a JVM against `sc-telemetry-mock` of `cig-oss/sc-stardeck-plugin`: search, passphrase check, stream, actions, hold time and all four alerts worked.

## Follow-ups

- Not yet tested with the real game or on a tablet.

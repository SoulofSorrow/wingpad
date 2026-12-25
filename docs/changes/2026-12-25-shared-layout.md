---
date: 2026-12-25
type: feature
scope: core, app
files: [core/src/main/kotlin/app/wingpad/core/WingViewLink.kt, app/src/main/kotlin/app/wingpad/AppViewModel.kt, app/src/main/kotlin/app/wingpad/SettingsStore.kt, app/src/main/kotlin/app/wingpad/ui/CockpitScreen.kt, app/src/main/kotlin/app/wingpad/ui/SettingsScreen.kt, mockserver/src/main/kotlin/app/wingpad/mock/MockWingView.kt, docs/shared-layout.md]
breaking: false
---
# Shared layout with WingView

## Context

WingPad (tablet) and WingView (PC) run side by side and showed the same panels twice.

## Change

- `WingViewLink` follows the protocol in `docs/shared-layout.md`.
- The cockpit leaves out the panels the PC shows. While editing they stay visible and carry the tag "On the PC".
- `Settings.shareLayout`, on by default; the settings screen tells whether WingView is connected.
- `MockWingView` stands in for WingView in tests.

## Decisions

- The stored layout stays as it is, so nothing is lost when WingView is gone.
- Reconnect after 1 s if the connection had worked; the protocol leaves this open.
- The pilot and tech screens stay complete, because the player opens them on purpose.

## Usage / Verification

- `make test`

## Follow-ups

- Tested against `src/tablet.rs` of WingView 0.2.0, not yet with both apps on real devices or the real game.
- The protocol belongs to both programs. Change it only together with WingView.

---
date: 2026-12-25
type: fix
scope: core, tests
files: [core/src/main/kotlin/app/wingpad/core/TelemetryClient.kt, core/src/test/kotlin/app/wingpad/core/TelemetryClientTest.kt, app/src/test/kotlin/app/wingpad/AppTest.kt, mockserver/src/main/kotlin/app/wingpad/mock/MockGameServer.kt]
breaking: false
---
# Lost retry fixed, tests for pickers and error messages

## Context

A coverage measurement showed no tests for the button and panel pickers and for most error messages. While closing these gaps, `a vanished computer is noticed` failed on a busy computer.

## Change

- `TelemetryClient.run()` drops old retry requests before it publishes `LinkState.Offline`, not after. A retry sent as soon as the state changed was dropped, and the client then waited the full backoff.
- New tests: search and add a button, add a panel, every offline reason, every answer to a press, and their messages on screen.
- `MockGameServer.triggerFailure` and `triggerAnswer` provoke refused presses.

## Decisions

- No new test for the lost retry: the existing test reproduces it under load.

## Usage / Verification

- `make test`

## Follow-ups

- `KeystoreSecretBox` is tested only with a stand-in, because Robolectric has no Android keystore.

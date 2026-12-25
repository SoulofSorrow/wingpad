---
date: 2026-12-24
type: feature
scope: app, core, mockserver
files: [core/, app/, mockserver/, gradle/libs.versions.toml, Makefile]
breaking: false
---
# First version of WingPad

## Context

The StarDeck plugin (`cig-oss/sc-stardeck-plugin`) shows live values of Star Citizen on a Stream Deck and sends actions. The same telemetry API should be usable from an Android phone.

## Change

- `core`: gRPC client for `sc.game.telemetry.v1`, mapping of frames, catalogue of 193 actions in English and German, deck pages, demo game.
- `app`: screens Cockpit, Deck, Pilot and Settings; passphrase encrypted with the Android keystore; permission `ACCESS_LOCAL_NETWORK` for Android 17.
- `mockserver`: fake game for tests and for trying the app over the network.

## Decisions

- Direct connection to the game: the SDK documents `grpc.client.server.external` for it. Rejected: a relay program on the PC, because it adds an installation without a benefit.
- `protobuf-javalite` and `grpc-okhttp`: small and made for Android. Rejected: a WebView around a web app, because browsers cannot speak plain gRPC.
- MIT for own code. Rejected: GPL, because the terms of the protocol files forbid commercial use, which GPL does not allow as an added restriction.
- Own name and text labels. Rejected: the StarDeck name and the game icons, because the license forbids both.

## Usage / Verification

```bash
make test
make mock
```

## Follow-ups

- Test against the real game.
- Name a support and privacy contact before the app is shared with others.
- Optional: find the PC in the network automatically.

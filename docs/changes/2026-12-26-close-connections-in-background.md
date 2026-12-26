---
date: 2026-12-26
type: fix
scope: app, tests
files: [app/src/main/kotlin/app/wingpad/AppViewModel.kt, app/src/test/kotlin/app/wingpad/AppTest.kt, mockserver/src/main/kotlin/app/wingpad/mock/MockGameServer.kt]
breaking: false
---
# Connections close when the app leaves the screen

## Context

On the first use with a real WingView, the tablet held two connections to it. The connections to the game and to WingView stayed open when the app left the screen or the connection settings changed, and the return opened another one. WingView accepts four connections, so later ones could be refused.

## Change

- `AppViewModel` runs both links with `withContext` inside `collectLatest`. Before, `launch` started them in the scope of the view model, so that `collectLatest` cancelled only the wait for them.
- New tests: both connections close while the app is away. `MockGameServer.openStreams` counts the clients that receive frames.

## Usage / Verification

- `make test`. The test for WingView needs port 2943, as the app has no setting for it.

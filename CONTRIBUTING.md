# Contributing

1. Read [docs/README.md](docs/README.md) first.
2. Install JDK 17 or later and the Android SDK, then set `sdk.dir` in `local.properties`.
3. Run `pre-commit install`.
4. Run `make test lint` before you commit.
5. Add a file in `docs/changes/` and a line in `CHANGELOG.md` for each change.

## Rules that come from the developer terms of the game

- An action may be sent only in direct response to a press by the player. Never send one from a timer, a telemetry update or a macro.
- Do not store telemetry and do not send it anywhere but to the screen.
- Do not add artwork, logos or icons from the game, and do not use its names in the app name.
- Keep the app free of charge, without ads and paid features.

## Style

- Code, comments and commit messages in English. Every text on screen exists in `values` and `values-de`.
- Type annotations on all public declarations. No emojis.

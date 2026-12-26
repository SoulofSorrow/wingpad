# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), versions follow [SemVer](https://semver.org).

## [Unreleased]

## [0.9.0] - 2026-12-26

### Added

- Any number of own deck pages: **+** adds one, and WingView edits them on the PC. Details: [docs/changes/2026-12-26-own-pages.md](docs/changes/2026-12-26-own-pages.md)
- Screenshots in the README. Details: [docs/changes/2026-12-26-readme-screenshots.md](docs/changes/2026-12-26-readme-screenshots.md)

### Changed

- `make` finds the JDK and the Android SDK by itself. Details: [docs/changes/2026-12-26-build-env.md](docs/changes/2026-12-26-build-env.md)
- GitHub builds and tests each push to `main` and publishes a release for each tag. Details: [docs/changes/2026-12-26-github-releases.md](docs/changes/2026-12-26-github-releases.md)

### Fixed

- The connections to the game and to WingView stayed open when the app left the screen, and the return opened more. Details: [docs/changes/2026-12-26-close-connections-in-background.md](docs/changes/2026-12-26-close-connections-in-background.md)
- The banner test passes on Windows. Details: [docs/changes/2026-12-26-banner-test-windows.md](docs/changes/2026-12-26-banner-test-windows.md)

## [0.8.0] - 2026-12-25

### Added

- Works together with WingView, the display for the PC: the cockpit leaves out the panels that the PC shows. Details: [docs/changes/2026-12-25-shared-layout.md](docs/changes/2026-12-25-shared-layout.md)

## [0.7.1] - 2026-12-25

### Fixed

- A tap on "Retry" right after the connection broke could be ignored. Details: [docs/changes/2026-12-25-retry-fix-and-tests.md](docs/changes/2026-12-25-retry-fix-and-tests.md)

## [0.7.0] - 2026-12-25

### Added

- Deck page for the flight assists.
- Empty deck page "Own" to fill with favorite buttons.
- Weapons by kind with their condition, seat, gravity, air pressure and intoxication.
- Alerts for low fuel and for going down.
- Full screen as an option.
- Cockpit panel with the nine power systems. Details: [docs/changes/2026-12-25-assist-page-power-panel.md](docs/changes/2026-12-25-assist-page-power-panel.md)

### Changed

- Switching the IFCS core needs a press of 1.5 seconds.
- `make tag` publishes to Gitea with `tea` instead of GitHub.
- Clearer German labels for landing gear and wings.

## [0.6.1] - 2026-12-25

### Added

- Air density, boost tag, radiation, and a status for the main menu and for loading.

### Fixed

- Opaque pictures with an alpha channel now fill the banner instead of being shown small.
- "Discard" did nothing after Android had restarted the screen during an edit. Details: [docs/changes/2026-12-25-review-fixes.md](docs/changes/2026-12-25-review-fixes.md)

## [0.6.0] - 2026-12-25

### Added

- The player arranges the layout: move, add, remove and resize buttons and instruments, change the shares and sides of the split view.
- An icon on every button, from Material Design Icons.
- A banner at the top, drawn for this app, or a picture of the player's own. Details: [docs/changes/2026-12-25-layout-icons-banner.md](docs/changes/2026-12-25-layout-icons-banner.md)

## [0.5.0] - 2026-12-25

### Added

- Signal 15 seconds before a quantum jump ends.
- Tech screen with frame rate, ping, packet loss, server load and shard.
- Search for the PC in the home network. Details: [docs/changes/2026-12-25-arrival-tech-search.md](docs/changes/2026-12-25-arrival-tech-search.md)

## [0.4.0] - 2026-12-25

### Added

- Alerts with sound and a pulsing frame for missiles, hits and low shields.
- Split view on tablets: cockpit and buttons on one screen. Details: [docs/changes/2026-12-25-alerts-and-split-view.md](docs/changes/2026-12-25-alerts-and-split-view.md)

## [0.3.0] - 2026-12-25

### Changed

- New look modelled on ship displays: blue glass panels with cut corners, segmented bars, lit switches, technical typeface. Details: [docs/changes/2026-12-25-ship-display-look.md](docs/changes/2026-12-25-ship-display-look.md)

## [0.2.0] - 2026-12-24

### Changed

- Larger instruments and buttons on tablets, sized for the Galaxy Tab A9+. Details: [docs/changes/2026-12-24-tablet-layout.md](docs/changes/2026-12-24-tablet-layout.md)

## [0.1.0] - 2026-12-24

### Added

- First version with cockpit, deck, pilot and options screens. Details: [docs/changes/2026-12-24-initial-app.md](docs/changes/2026-12-24-initial-app.md)

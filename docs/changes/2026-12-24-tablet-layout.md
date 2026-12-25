---
date: 2026-12-24
type: feature
scope: app
files: [app/src/main/kotlin/app/wingpad/ui/WingPadApp.kt, app/src/main/kotlin/app/wingpad/ui/DeckScreen.kt, app/src/test/kotlin/app/wingpad/AppTest.kt, app/build.gradle.kts]
breaking: false
---
# Larger layout for tablets

## Context

- Target device: Samsung Galaxy Tab A9+, 11 inch, 1920 x 1200 pixels, about 206 ppi, Android 13 up to 16.
- Version 0.1.0 worked at that size but kept phone-sized controls and left more than half of the screen empty.

## Change

- `ui/WingPadApp.kt`: a window whose shorter side is at least 600 dp counts as a tablet. `Magnified` draws cockpit, deck and pilot 1.25 times larger there.
- `ui/DeckScreen.kt`: on a tablet `deckColumns` picks the fewest columns that show every button without scrolling. Phones keep the adaptive grid.
- `app/build.gradle.kts`: version 0.2.0 (`versionCode` 2).

## Decisions

- Magnify by density: panels keep one implementation. Rejected: separate tablet screens, because they duplicate every panel.
- Factor 1.25: the largest step that keeps three columns of panels in landscape and two upright on 1280 x 800 dp.
- Decide by window size, not by device: in split screen the phone layout returns.

## Usage / Verification

```bash
./gradlew :app:testDebugUnitTest --tests '*tablet*' --tests '*DeckColumnsTest*'
```

Screenshots: `app/build/screens/tablet-*.png`.

## Follow-ups

- The tests assume 240 dpi (1280 x 800 dp). Not checked on a physical Galaxy Tab A9+.

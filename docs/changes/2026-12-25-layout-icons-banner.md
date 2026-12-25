---
date: 2026-12-25
type: feature
scope: app, core
files: [core/src/main/kotlin/app/wingpad/core/Panels.kt, core/src/main/kotlin/app/wingpad/core/Deck.kt, app/src/main/kotlin/app/wingpad/BannerStore.kt, app/src/main/kotlin/app/wingpad/SettingsStore.kt, app/src/main/kotlin/app/wingpad/AppViewModel.kt, app/src/main/kotlin/app/wingpad/ui/Reorder.kt, app/src/main/kotlin/app/wingpad/ui/Editing.kt, app/src/main/kotlin/app/wingpad/ui/Banner.kt, app/src/main/kotlin/app/wingpad/ui/ActionIcons.kt, app/src/main/kotlin/app/wingpad/ui/CockpitScreen.kt, app/src/main/kotlin/app/wingpad/ui/DeckScreen.kt, app/src/main/kotlin/app/wingpad/ui/WingPadApp.kt, third_party/material-design-icons/import_icons.py]
breaking: false
---
# Layout editor, icons and banner

## Context

The player asked to arrange the layout, above all the buttons, and for an icon pack and a Star Citizen banner.

## Change

- `Panels.kt`: `PanelId`, `PlacedPanel`, `PanelLayout` (order, wide panels, size, text form) and `SplitLayout` (share and side). `DeckLayout.moveTo` puts a button in the place of another.
- `Settings`: `panels`, `split`, `buttonSize`, `banner`. `Settings.arrangedLike` takes back an edit.
- `Reorder.kt`: drag after a long press for both lazy grids. An item gives way after the finger has rested on it for 120 ms.
- `Editing.kt`: tools, the bar with edit, discard and done, and `SplitScreen` with its handle.
- Cockpit: any of the 13 panels, also those of the pilot and tech screens. Panels without data are hidden, except while editing.
- `ActionIcons.kt` and `res/drawable/mdi_*.xml` are written by `import_icons.py` from `icons.tsv`.
- `Banner.kt` draws the banner. `BannerStore` copies a picture chosen by the player to `noBackupFilesDir/banner.png`, at most 2048 pixels wide or high.

## Decisions

- No Star Citizen logo or game art in the app: section 3 of `third_party/star-citizen/LICENSE` says "No game artwork or logos are licensed" and allows compatibility only as plain text. Hence a banner of our own and the option of a local picture.
- Material Design Icons instead of the StarDeck icons: the same section forbids those in community builds.
- System photo picker instead of a storage permission: the app sees only the chosen picture.
- `buttonSize` is relative to the automatic number of columns, so one setting suits both orientations.
- No banner below 600 dp of height, so that a phone in landscape keeps its room.

## Usage / Verification

```bash
./gradlew :core:test :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
# After changing icons.tsv:
npm pack @mdi/svg@7.4.47 && tar xzf mdi-svg-7.4.47.tgz
python3 third_party/material-design-icons/import_icons.py package/svg
```

## Follow-ups

- Dragging and the photo picker are tested with Robolectric only, not on a tablet.

---
date: 2026-12-26
type: fix
scope: app, tests
files: [app/src/main/kotlin/app/wingpad/BannerStore.kt, app/src/test/kotlin/app/wingpad/AppTest.kt]
breaking: false
---
# The banner test passes on Windows

## Context

`own picture replaces the banner` failed on Windows, and `make test` and `make tag` with it. The app on the tablet was not affected.

## Change

- The test hands over the picture as `content://`, like the picker of Android. Robolectric cannot decode `file://` pictures on Windows.
- `BannerStore.choose` replaces the old picture with `Files.move`. `File.renameTo` does not overwrite a file on Windows.
- `BannerStore.load` closes the file itself. `BitmapFactory.decodeFile` left it open in Robolectric, and Windows does not delete open files.

## Decisions

- The test is not skipped on Windows, because the app is built and released there.

## Usage / Verification

- `make test` on Windows

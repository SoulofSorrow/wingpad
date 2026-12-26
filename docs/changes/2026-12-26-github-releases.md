---
date: 2026-12-26
type: feature
scope: build, release
files: [.github/workflows/build.yml, Makefile, CHANGELOG.md, docs/README.md, docs/operations.md, README.md, README.de.md]
breaking: false
---
# Builds and releases on GitHub

## Context
Releases were built on a computer at home and published on Gitea, which mirrors to GitHub. They should be built on GitHub.

## Change
- `.github/workflows/build.yml`: tests and builds each push to `main`. A tag `v*` also publishes a release with the APK and a ZIP with the licenses and the section of `CHANGELOG.md`.
- `Makefile`: `make notes` writes that section, for `make tag` and for GitHub. `make tag` only checks and pushes the tag; it no longer builds or publishes on Gitea and no longer needs `tea` or the signing key.
- READMEs: GitHub Issues as the contact for help and privacy, which the developer terms of the game require.

## Decisions
- The signing key comes from GitHub secrets and is written to the temporary folder of the run only. Without the secrets a tag publishes nothing: an APK with the debug key of the runner could never be updated.
- The licenses are a separate file, because the APK does not contain them and the developer terms of the game ask for them with every copy.
- The job is skipped outside of github.com, because Gitea can run workflows from this folder, too.
- Only actions by GitHub itself are used, and the token of the run is given only to the step that publishes.

## Usage / Verification
Push to `main` and look at the tab **Actions** on GitHub. Release: see [../operations.md](../operations.md).

## Follow-ups
- The first tag has yet to show that publishing works.

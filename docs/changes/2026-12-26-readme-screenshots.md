---
date: 2026-12-26
type: docs
scope: readme
files: [README.md, README.de.md, docs/images/split.jpg, docs/images/deck.jpg, docs/images/alert.jpg, docs/images/pilot.jpg]
breaking: false
---
# Screenshots in the README

## Context

The pages of the repository on Gitea and GitHub showed only text.

## Change

- Both READMEs show four pictures from `docs/images/`, with demo data only.

## Decisions

- JPEG, 1280 pixels wide, to keep the repository small.

## Usage / Verification

- `make test` writes the originals to `app/build/screens/` (`tablet-landscape-*.png`).

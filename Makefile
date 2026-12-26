SHELL := /bin/bash
.SHELLFLAGS := -eu -o pipefail -c
.DEFAULT_GOAL := help

GRADLE := . scripts/build-env.sh && ./gradlew
GRADLE_SDK := . scripts/build-env.sh sdk && ./gradlew
VERSION := $(shell sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
TAG := v$(VERSION)
APK := app/build/outputs/apk/release/app-release.apk
PORT ?= 2942
PASSPHRASE ?= demo

.PHONY: help build test lint install mock notes tag clean

help: ## Show the targets
	@grep -E '^[a-z]+:.*##' $(MAKEFILE_LIST) | sed 's/:.*## /\t/'

build: ## Build the release APK
	$(GRADLE_SDK) :app:assembleRelease

test: ## Run all tests
	bash scripts/build-env-test.sh
	$(GRADLE_SDK) :core:test :app:testDebugUnitTest

lint: ## Run Android lint
	$(GRADLE_SDK) :app:lintRelease

install: ## Install the release APK on the connected phone
	$(GRADLE_SDK) :app:assembleRelease
	. scripts/build-env.sh sdk && adb install -r $(APK)

mock: ## Start a fake game for a phone in the same network
	$(GRADLE) -q :mockserver:run --args="$(PORT) $(PASSPHRASE)"

notes: ## Write the changelog section of the version to dist/notes.md
	@mkdir -p dist
	@awk -v v="$(VERSION)" 'index($$0, "## [" v "]") == 1 {on=1; next} /^## \[/ {on=0} on' CHANGELOG.md > dist/notes.md
	@grep -q '[^[:space:]]' dist/notes.md || { echo "CHANGELOG.md has no section for $(VERSION)"; exit 1; }

tag: ## Check, tag and publish the version from app/build.gradle.kts
	@test -n "$(VERSION)" || { echo "versionName not found"; exit 1; }
	@test -z "$$(git status --porcelain)" || { echo "Working tree is not clean"; exit 1; }
	@! git rev-parse -q --verify "refs/tags/$(TAG)" >/dev/null || { echo "Tag $(TAG) exists already"; exit 1; }
	@! git ls-remote --exit-code --tags origin "$(TAG)" >/dev/null || { echo "Tag $(TAG) exists on origin"; exit 1; }
	@test -n "$${WINGPAD_KEYSTORE:-}" || { echo "Set WINGPAD_KEYSTORE; releases need your own key"; exit 1; }
	@tea login status >/dev/null || { echo "Sign in first: tea login add"; exit 1; }
	@$(MAKE) notes
	$(MAKE) test lint build
	cp $(APK) dist/wingpad-$(VERSION).apk
	git tag -a "$(TAG)" -m "$(TAG)"
	git push origin "$(TAG)" || { git tag -d "$(TAG)"; exit 1; }
	tea releases create --tag "$(TAG)" --title "$(TAG)" --note-file dist/notes.md --asset dist/wingpad-$(VERSION).apk \
		|| { tea releases delete --confirm "$(TAG)" || true; git push origin ":refs/tags/$(TAG)"; git tag -d "$(TAG)"; exit 1; }

clean: ## Remove build output
	$(GRADLE) clean
	rm -rf dist

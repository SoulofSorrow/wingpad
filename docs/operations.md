# Operations

## Build and test

| Command | Result |
| --- | --- |
| `make test` | Tests of `core` and `app`; screenshots in `app/build/screens` |
| `make lint` | Android lint |
| `make build` | `app/build/outputs/apk/release/app-release.apk` |
| `make install` | Builds and installs on the phone connected with `adb` |
| `make mock PORT=2942 PASSPHRASE=demo` | Fake game on all network interfaces |

`make` finds a JDK 17 or later and the Android SDK in their usual folders. Set `JAVA_HOME`, or `sdk.dir` in `local.properties`, only if yours are elsewhere. On Windows, `make` needs Git for Windows.

## Signing

Without variables, the debug key of the computer signs the release build. For your own key:

```bash
keytool -genkeypair -keystore ~/wingpad.jks -alias wingpad -keyalg RSA -keysize 4096 -validity 10000
export WINGPAD_KEYSTORE=~/wingpad.jks
export WINGPAD_KEY_ALIAS=wingpad
export WINGPAD_KEYSTORE_PASSWORD=<from your password manager>
export WINGPAD_KEY_PASSWORD=<from your password manager>
make build
```

An APK signed with another key does not install over the old one. Uninstall the old app first; this deletes its settings.

## Release

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Add a `## [x.y.z]` section to `CHANGELOG.md` and commit.
3. Run `make tag` with the signing variables set. It needs a Gitea remote named `origin` and the client `tea`, signed in with `tea login add`. If a step fails, the target removes the tag and the release again.

## Release on GitHub

Gitea mirrors the repository to GitHub, including tags. `.github/workflows/build.yml` runs there: each push to `main` is tested and built, and each tag `v*` also becomes a release with the APK and the licenses. So `make tag` publishes on both.

A release needs these secrets in the settings of the GitHub repository (**Secrets and variables > Actions**). Without them the run for a tag stops before anything is published.

| Secret | Content |
| --- | --- |
| `WINGPAD_KEYSTORE_BASE64` | The keystore file as text: `base64 -w0 ~/wingpad.jks` |
| `WINGPAD_KEYSTORE_PASSWORD` | Password of the keystore |
| `WINGPAD_KEY_ALIAS` | Name of the key, `wingpad` in the example above |
| `WINGPAD_KEY_PASSWORD` | Password of the key |

On Windows, in PowerShell and signed in to `gh`; `keytool` and `gh` ask for the passwords:

```powershell
keytool -genkeypair -keystore "$HOME\wingpad.jks" -alias wingpad -keyalg RSA -keysize 4096 -validity 10000
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\wingpad.jks")) | gh secret set WINGPAD_KEYSTORE_BASE64 -R SoulofSorrow/wingpad
gh secret set WINGPAD_KEY_ALIAS -R SoulofSorrow/wingpad --body wingpad
gh secret set WINGPAD_KEYSTORE_PASSWORD -R SoulofSorrow/wingpad
gh secret set WINGPAD_KEY_PASSWORD -R SoulofSorrow/wingpad
```

Keep a copy of the file and the password in a safe place. Without them no update can ever install over the app.

- Use the same key for GitHub and for `make tag`, otherwise the two APKs do not install over each other.
- Push only to Gitea. The mirror overwrites changes made on GitHub.
- If the token of the mirror is a classic token, it needs the scope `workflow`, otherwise GitHub refuses pushes that change the workflow.
- The tag must match `versionName`.
- If `make tag` fails after the push, it removes the tag on Gitea. Look on GitHub whether a release was published by then, and delete it there.

## First push to Gitea

1. Create an empty repository in Gitea, without README, license or `.gitignore`.
2. `git remote add origin https://<gitea-host>/<owner>/wingpad.git`
3. `git push -u origin main`

The signing key is not in the repository and must not be added; `.gitignore` excludes `*.keystore` and `*.jks`.

## Troubleshoot

| Message in the app | Check |
| --- | --- |
| PC does not answer | Game running, **Local Services Access** is **External**, Windows firewall allows TCP 2942 in private networks, guest Wi-Fi off |
| Wrong passphrase | Copy it again; **Regenerate** in the game makes the old one invalid |
| Game accepts no actions | **Game Telemetry Actions** is **Yes** |
| Not possible in your current situation | The action belongs to a seat or mode you are not in |

# VoiceMix — Roblox soundboard for Android

VoiceMix is a native Android project focused exclusively on using a local soundboard alongside Roblox. It is being reconstructed from the supplied Soundpad Windows installers; those MSI files are references, not Android source code.

## Product rules
- Core app functionality is local to the Android phone.
- No VoiceMix account, cloud service, remote audio relay, or app backend.
- Local audio import and playback.
- Roblox is the only intended destination app.

## Current prototype
- Kotlin + Jetpack Compose Android app.
- Local audio file picker.
- Sound list with play, pause, and stop controls.
- Dark interface foundation.

## Important microphone limitation
A normal Android app cannot create a universal virtual microphone or inject audio into another app's microphone stream using the public SDK. Playing a clip through the phone speaker is not the same as routing it into Roblox voice chat. See [MIC_ROUTING.md](MIC_ROUTING.md) for the local-only feasibility plan and acceptance criteria. We will only claim Roblox microphone support after testing proves Roblox actually receives the sound as microphone input.

## Build
GitHub Actions builds a debug APK and uploads the VoiceMix-debug-apk artifact. Build tooling may download standard Gradle dependencies; the installed app's core operation is designed not to need network access.


## In-app updates (GitHub Releases)

VoiceMix checks the latest public GitHub Release once when the app opens. It also exposes **Buscar actualizaciones** on the Inicio screen. The app compares numeric major/minor/patch versions, displays the release notes, downloads the first APK asset to its private cache, and hands installation to Android through FileProvider. The app does not silently install APKs: Android displays its system installer and may require the user to allow installs from VoiceMix in system settings.

The release lookup is configured in `app/build.gradle.kts`:
- `GITHUB_OWNER = "alex829jsg-dot"`
- `GITHUB_REPO = "VoiceMix"`

The updater requires internet only for checking/downloading releases. Local soundboard playback remains on-device. The repository must be public for the unauthenticated latest-release API request used here; private repositories or API rate limits produce a user-visible error only when the user checks manually.

### Signing is mandatory for seamless updates

**Every published APK must be signed with the exact same keystore and signing key.** If the signing certificate changes, Android blocks the update with a signature conflict; users would have to uninstall the existing app first (which can remove app data).

The tag-triggered workflow `.github/workflows/release.yml` expects these GitHub Actions repository secrets:
- `ANDROID_KEYSTORE_BASE64`: base64-encoded JKS/keystore file
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Keep the original keystore and its passwords backed up securely. Never commit the keystore or passwords to the repository. The release workflow intentionally fails if the signing secrets are missing, rather than publishing an unsigned APK that cannot update an installed signed build.

### Publishing a new version

1. Increase `versionCode` and update `versionName` in `app/build.gradle.kts` (for example, `0.1.1`).
2. Commit and push those changes, then create and push a matching tag such as `v0.1.1`.
3. GitHub Actions builds the signed release APK with the configured secrets and attaches it to the GitHub Release. Add release notes to the Release body; VoiceMix shows them in the update dialog.

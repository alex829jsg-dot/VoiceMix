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

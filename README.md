# VoiceMix — Android Soundboard

VoiceMix is being rebuilt as a native Android soundboard inspired by the supplied Soundpad 4.0.35 Windows installers. The Windows MSI files are reference installers, not Android source code; this project recreates the relevant experience using Kotlin and Jetpack Compose.

## Current Android prototype
- Native Android app module (app/).
- Import local audio through Android's document picker.
- List imported clips and play, pause, and stop them.
- Dark, glass-inspired starting interface.

## Microphone-routing research
See [MIC_ROUTING.md](MIC_ROUTING.md). Public Android SDK APIs do not let an ordinary app create a universal system microphone or inject arbitrary sound into every other app's microphone input. VoiceMix will investigate practical routes such as compatible USB audio interfaces with loopback, and will only claim compatibility after real-device testing.

## Build
GitHub Actions builds a debug APK with gradle assembleDebug and uploads it as the VoiceMix-debug-apk workflow artifact.

## Assets
Existing media references are retained under assets/ and described in [manifest.json](manifest.json).

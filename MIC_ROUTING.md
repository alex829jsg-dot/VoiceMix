# VoiceMix — Roblox audio routing on Android (local-only)

## Product scope
VoiceMix is intended only for use alongside Roblox on the same Android phone. The installed app must not require a VoiceMix account, cloud service, remote API, external server, or network connection for its core features. Sound files are selected from local device storage.

## Critical Android platform constraint
An ordinary Android app cannot register a system-wide virtual microphone or inject its generated audio into another app's microphone capture stream through the public Android SDK. Android's audio playback capture APIs capture eligible playback; they do not provide an output-to-microphone injection path. Roblox cannot be assumed to accept audio from another app as microphone input.

Therefore, a software-only, same-phone, app-to-app route is not currently established. We must not label speaker playback as microphone injection: it may be picked up acoustically by the phone microphone, but this is not a clean or reliable virtual-mic route and can cause echo or feedback.

## Local-only investigation plan
1. Build a reliable local soundboard and audio engine: import, organize, preview, play, pause, stop, and adjust clip volume.
2. Inspect Android audio device and routing capabilities exposed to normal apps on the target phone.
3. Test whether Android and Roblox expose any supported, user-selectable audio input route that can receive VoiceMix audio. Record device model, Android version, Roblox version, permissions, and test outcome.
4. If no supported software route exists, state that limitation clearly. Do not add a cloud relay or pretend an unsupported API exists.

## Non-goals
- No remote audio streaming, cloud processing, external server, or VoiceMix account.
- No Accessibility-service workaround for microphone injection.
- No stealth recording or microphone capture. Microphone access must be explicit and user-controlled.
- No promise of compatibility with every Android device or Roblox session without reproducible tests.

## Acceptance criteria
The first milestone is a fully local soundboard that builds and plays imported clips. The microphone-routing milestone is only complete when Roblox demonstrably receives the clip as microphone input in a repeatable test, not merely when the clip plays from the phone speaker.

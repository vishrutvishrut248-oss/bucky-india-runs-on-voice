# Bucky Android — current source notes

This is the current Kotlin/Compose app. Repository-level status and verification limits are in `../PROJECT_STATUS_README.txt`. The `ml-training/` directory is a separate historical intent-model research/evaluation project; it is not compiled into the current Android app. Its old screen/Reel labels do not imply an Android feature.

## Current behavior

- **No bundled chat LLM:** the 1.44 GB LFM3/LiteRT chat path and runtime have been removed. The separate Vosk wake-word model remains an optional ~44 MB download.
- **Provider-backed chat:** Gemini → Groq → OpenRouter/free. Keys are entered in the app and stored in app-private preferences; they are not hard-coded or logged. Gemini Search is optional; backup providers may not support it. An internet connection and at least one provider key are required for open-ended AI answers.
- **Voice and wake privacy:** the background wake-word check is local. Ambient audio is not sent to a provider. A spoken question is processed only after the wake phrase or a user tap. Direct audio answering needs a Gemini or Groq key; with only OpenRouter, Android speech recognition transcribes the activated question before the provider chain answers it.
- **No Android Reel/screen reader:** the Reel/Instagram Accessibility service, floating overlay, screen-dump controls, playback-audio capture, related settings and request fields have been removed. The app does not capture or upload screen images. The separate Python harness/server has its own optional vision path; it is not an Android feature.
- **Bucky Circle identity:** authenticated username-prefix search (3+ characters) finds accounts on the same server; Add sends a friend request, not an automatic membership. Exact `@handle` requests remain available. Incoming requests can be accepted, declined or blocked; acceptance is directional, so each person chooses whose emergency alerts they receive. Signup remains **code-gated**. The invite UI shares the reusable server-wide signup code with the server URL and Bucky ID; unique per-user invitation codes are not implemented. Phone-only profiles do not use the circle account or inbox; the Circle screen opens the existing invite-only signup form.
- **SOS:** an emergency is designed to notify accepted Bucky-circle members, not strangers, police or 112; the app does not place calls or send SMS. The local/remote behavior has not been validated on real phones. Remote SOS is **not verified** and Bucky is **not a replacement for emergency services**.
- **Phone-only/backend separation:** chat can use direct provider keys without a Bucky account. Circle-server API/TTS access is gated on an authenticated circle account, not merely on having a local phone-only profile.
- **UI/accessibility:** custom switches, choices and buttons expose their interaction semantics and use larger touch targets. Tapping an active SOS opens it; a long-press starts a new alert.

## Build and test

Requires JDK 17+ and Android SDK platform 34/build-tools 35. From this directory:

```sh
bash ./gradlew :app:compileDebugKotlin --no-daemon --max-workers=1
bash ./gradlew :app:testDebugUnitTest --no-daemon --max-workers=1
bash ./gradlew :app:assembleDebug --no-daemon --max-workers=1
```

**Latest verification (29 Nov 2026):** `:app:processDebugManifest` and `:app:compileDebugKotlin` pass. Focused tests: **23 passed, 0 failed, 0 errors**—`SettingsTest` (9), `ApiTest` (10), and `CircleRequestUiTest` (4), covering invite-code persistence/clearing, search API/UI, request actions, invite share, and the invite-only signup form. On memory-constrained workspaces, lower the Robolectric worker heap with `-PbuckyTestHeapSize=650m` (the default is 1100m); this run used a 768 MB Gradle heap. This is not the full suite. The full unit suite, device behavior and screenshot/native-render classes remain unverified.

**Current debug APK (29 Nov 2026):** [`../Bucky-Circle-debug.apk`](../Bucky-Circle-debug.apk), 27,850,065 bytes, package `com.bucky.companion` version `1.0.0`. `:app:assembleDebug` succeeded after adding the missing accessibility-description string; archive integrity and Android APK v2 debug-signature checks passed. SHA-256: `ce4f1bb9ae8ce0d6c2a2849f808952e5a395b9ad2520eec4f30245eb57bb97b7`. It is debug-signed, not release-signed. No physical Android device or emulator was used; install, Play Protect behavior, wake-word accuracy, foreground-service survival, lock-screen alerts, and SOS delivery remain unverified. A previous debug APK was reported blocked by Play Protect, so check the current install prompt carefully.

## Shared backend status

The Python service is at `../bucky_server/`. The Cloudflare Worker + D1 circle backend is at `../bucky-cloudflare/`. The deployed Worker is `https://bucky-circle-chikodi.vishrutvishrut248.workers.dev`. A prior live `curl` check verified health, signup with the existing code, two temporary accounts requesting/accepting each other by `@handle`, and both resulting circle views; the test accounts were deleted. Current Python and local Worker source implement username-prefix search, but the latest search changes were not deployed or remotely verified because the Cloudflare API token is unavailable. Signup is still code-gated. The live smoke did not test the Android app, inbox delivery, alerts, Firebase service-account configuration, real FCM sends, or two-phone notifications. The app's default URL is not proof of reliable emergency delivery. Do not rely on remote SOS.

See `../PROJECT_STATUS_README.txt` and `../bucky-cloudflare/README.md` for the full limits. No provider keys or release-signing credentials are included.

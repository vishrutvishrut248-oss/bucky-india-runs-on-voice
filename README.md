# 🎙️ Bucky — India Runs on Voice

**Scaler × Wispr Flow Hackathon · Round 2 (The Build) · Track: Everyday access for all**

> **A hands-free, voice-first companion for the 89 out of 100 Indians the keyboard left behind.**
> Say **"Bucky"** → speak naturally in **Hindi, Hinglish, or English** → Bucky answers out loud in ~1–2 seconds and runs your phone's everyday tasks (SMS, alarms, battery, flashlight, location, calls, reminders, and offline Emergency SOS) without touching a menu.

---

## ⚡ Quick Start (One Command — Docker Compose)

Starts immediately on **port `3000`** **without a `.env` file or any secret API keys**:

```bash
docker compose up --build
```

Then open **[http://localhost:3000](http://localhost:3000)** in Chrome/Edge:
- **Works out of the box with zero keys:** Tap the microphone (or click any Hindi/Hinglish voice prompt chip) to test all **8 hands-free phone actions** and **Emergency SOS** with live spoken replies.
- **Clear `"Key not set"` handling:** Open-ended AI questions gracefully display `"Key not set"` until an optional free key (`GEMINI_KEY`, `GROQ_KEY`, `OPENROUTER_KEY`, `NVIDIA_KEY`, or `MISTRAL_KEY`) is added via `.env` (see `.env.example`) or the in-app **Settings** tab.

---

## 📱 Native Android App (Kotlin + Jetpack Compose)

Alongside the Docker web companion, this repository contains the **complete native Android app source** (`bucky-android/` — 107 Kotlin source files):

- **Ready-to-Install Android APK (v6.7-fast):** [**Download from Google Drive ↗**](https://drive.google.com/file/d/1DLBqQP6jAgYPXVzgLKPI8AQK-6nN2kzy/view?usp=sharing)
- **Build from source:**
  ```bash
  cd bucky-android
  export ANDROID_HOME=/path/to/android-sdk
  ./gradlew :app:assembleDebug
  # Output: app/build/outputs/apk/debug/app-debug.apk
  ```
  *(Optional)* To bake your own free-tier keys before building, set env vars and run `python3 tools/bake-keys.py`, then restore clean placeholders immediately afterward with `python3 tools/bake-keys.py --restore`. Real keys are **never** committed to source control.

---

## 🇮🇳 Why Bucky Matters for India

- **89 of 100 Indians do not speak English**, and millions of elders, first-time smartphone owners, and low-literacy users find nested English UI menus intimidating — yet they speak effortlessly.
- **22 scheduled languages & code-mixed Hinglish:** Real Indian speech switches languages mid-sentence (*"Amma ko SMS bhejo ki main 10 minute mein ghar aa raha hoon"*).
- **₹0 forever:** Chained across **5 free-tier AI providers** with quota-aware pre-emptive switching and an **offline floor** (local Vosk wake word + phone HD TTS + offline Emergency SOS).

---

## ✨ Core Features

| Capability | How it works |
|---|---|
| **On-device Wake Word** | Local Vosk wake engine listens for *"Bucky"* — ambient audio never leaves the device prior to wake |
| **Code-Mixed Speech** | Understands Hindi (Devanagari), Hinglish (Roman), and English — including mid-sentence switching |
| **Low-Latency Voice (~1–2s)** | 300ms VAD silence tail + SSE streaming (`streamGenerateContent`) so sentence 1 speaks while sentence 2 generates |
| **8 Hands-Free Phone Tools** | Battery status, Send SMS, Set Alarm, Flashlight/Torch, GPS Location, Reminders, Speakerphone Call, App launch |
| **Emergency Circle SOS** | *"Bucky emergency"* triggers a cancellable countdown + siren and dispatches live GPS coordinates to your trusted Circle |
| **5-Provider Free Failover Ring** | `Gemini → Groq → NVIDIA NIM → Mistral → OpenRouter` with key-ring rotation and automatic log key scrubbing (`AppLog.kt`) |

---

## 🗂️ Repository Structure

```text
bucky-india-runs-on-voice/
├── docker-compose.yml        # Starts Bucky Web Voice Companion on port 3000 (no keys needed)
├── Dockerfile                # Lightweight Python 3.11 container
├── .env.example              # Placeholder env vars (app runs without .env)
├── web/                      # Browser Voice-First Simulator + 8-tool backend + Orb canvas
│   ├── server.py
│   └── static/index.html
├── bucky-android/            # Full Native Android App (Kotlin, Jetpack Compose, Vosk, Gemini SSE)
│   ├── app/src/main/java/com/bucky/companion/
│   │   ├── brain/            # AiBackends (5-provider ring), Gemini, SarvamVoice, Sentences
│   │   ├── service/          # ListenService, EmergencyService, AlertService
│   │   ├── wake/             # VoskWake, SpeechGate (300ms VAD), NameVerifier
│   │   ├── emergency/        # EmergencyMachine, EmergencyController, SirenWave
│   │   ├── data/             # Settings, AppLog (key scrubber), BuiltInKeys (placeholders)
│   │   └── ui/               # Design, Orb, FriendScreen, CircleScreen, SettingsScreen
│   ├── ml-training/          # Hinglish/Hindi/English intent rules, evaluation & training suites
│   └── tools/bake-keys.py    # Build-time key injector / placeholder restorer
└── docs/
    ├── ARCHITECTURE.md       # Voice latency budget, provider ring logic & privacy model
    ├── BUILDING.md           # Step-by-step Android SDK & APK signing guide
    └── SUBMISSION.md         # Hackathon Round 2 summary & 60-second voice demo script
```

---

## 🎤 60-Second Voice Demo Script

1. **Battery:** *"Bucky"* → *"Phone kitna charge hai?"* → Instant spoken reply
2. **Hands-free SMS:** *"Amma ko SMS bhejo ki main ghar aa raha hoon"* → SMS sent & confirmed aloud
3. **Voice Alarm:** *"Subah 7 baje ka alarm laga do"* → 07:00 AM alarm created
4. **Emergency SOS:** *"Bucky emergency"* → Alerts trusted Circle with live GPS coordinates

---

## 🛠️ Built by Voice with Wispr Flow

Prompts, architecture docs, commit descriptions, and test utterances were dictated hands-free using **Wispr Flow** — building voice-first software for India by talking, not typing.

## 📄 License

MIT — see [`LICENSE`](LICENSE).

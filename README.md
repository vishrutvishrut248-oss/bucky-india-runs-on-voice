# 🎙️ Bucky — India Runs on Voice

**Scaler × Wispr Flow Hackathon · Round 2 (The Build) · Track: Everyday access for all**

Bucky is a **hands-free, voice-first AI companion built for India** — designed for the 89 out of 100 Indians and millions of elders, first-time smartphone users, and everyday citizens whom English keyboards and nested menus left behind. Just say **"Bucky"** (or tap the mic), speak naturally in **Hindi, Hinglish, or English**, and Bucky replies out loud in ~1–2 seconds while handling real phone tasks — sending SMS, setting alarms, checking battery or GPS location, toggling the flashlight, making speakerphone calls, saving spoken reminders, and triggering Emergency Circle SOS — completely hands-free at **₹0 cost**.

---

## 🚀 How to Use Bucky (Step-by-Step)

### Option A · Use on Your Android Phone (Ready APK — 1 Minute)
1. **Download the APK:** Open [**Bucky Final Release APK (Google Drive) ↗**](https://drive.google.com/file/d/1tihd8vHWLQeskRwWWjxZ5AMj7QvJruY_/view?usp=sharing) on your Android phone (Android 8.0+).
2. **Install:** Tap the downloaded file. If Google Play Protect shows an unknown-sideload prompt, tap **More details → Install anyway** (standard for hackathon APKs outside the Play Store).
3. **Allow Voice & Phone Permissions:** Open **Bucky** and grant **Microphone** (plus optional SMS/Location if you want hands-free texting and GPS SOS).
4. **Start Talking (No Typing Needed!):**
   - Tap the central **Mic / Orb** button — or enable **Wake Word** in *Settings* so you can simply say **"Bucky"** anytime.
   - Speak naturally in **Hindi, Hinglish, or English** (you can even switch languages mid-sentence!):
     - *"Bucky, phone kitna charge hai?"* → Speaks battery level aloud
     - *"Amma ko SMS bhejo ki main 10 minute mein ghar aa raha hoon"* → Sends SMS hands-free
     - *"Subah 7 baje ka alarm laga do"* → Sets your 7:00 AM alarm
     - *"Torch chalu karo"* → Turns on the phone flashlight
     - *"Bucky emergency"* (or hold **SOS**) → Starts a cancellable countdown + siren and alerts your trusted **Bucky Circle** with your live location

### Option B · Run Locally on Any Laptop via Docker Compose (One Command, Zero Keys Needed)
Evaluators and judges can run Bucky's interactive Web Voice Companion immediately **without a `.env` file or any secret API keys**:

```bash
git clone https://github.com/vishrutvishrut248-oss/bucky-india-runs-on-voice.git
cd bucky-india-runs-on-voice
docker compose up --build
```

1. Open **[http://localhost:3000](http://localhost:3000)** in Chrome or Edge.
2. Choose **Hinglish**, **हिन्दी**, or **English** at the top, then **tap the Mic** (or click any sample voice chip) to watch Bucky execute all **8 phone voice tools** and **Emergency SOS** with live spoken replies.
3. *(Optional)* For open-ended general AI questions, add a free `GEMINI_KEY` or `GROQ_KEY` in the **Settings** tab or via `.env` (see `.env.example`). Without keys, open-ended AI cleanly displays `"Key not set"` while all 8 voice phone actions work offline.

---

## 🔭 Future Roadmap — Bucky's Future Plans

### 1. 5-Kilometer Zero-Internet, Zero-Network Alerts (Without App Download)
- **What we are building:** An offline proximity broadcast system capable of delivering emergency distress alerts to people within a **5-kilometer radius** even when mobile data and cellular towers are completely unavailable — including reaching nearby phones that **do not have the Bucky app installed**.
- **Why it matters:** Real-world emergencies frequently strike in dead-signal zones, highways, rural/remote stretches, or during disaster-induced network congestion. Alerting people physically nearby in those critical first minutes can save lives before distant help arrives.

### 2. Official Emergency Services (`112`) Integration
- **What we are building:** Expanding beyond the user's trusted friend/family Bucky Circle toward structured integration with official emergency response infrastructure such as **India's 112 Emergency Response Support System (ERSS)**.
- **Why it matters:** While family and friends provide immediate personal awareness, connecting formal emergency responders simultaneously with verified context, spoken distress details, and accurate GPS coordinates closes the loop on urgent rescue.

### 3. More Life-Saving Updates & Smarter Situational Emergency Flows
- **What we are building:** Dedicated, high-assurance voice and sensor workflows tailored to diverse crisis scenarios — more resilient hands-free triggers, richer situational awareness, and faster multi-person help coordination.
- **Why it matters:** No two emergencies look the same — women's safety on a commute, an elderly medical crisis at home, a highway accident, or a dropped phone with a shattered/unresponsive screen each demand specialized, fail-safe protection when tapping a screen is impossible.

### 4. Full Production Reliability & Scale Beyond the Prototype
- **What we are building:** Hardening the current Round 2 prototype flows — friend search & circle onboarding, continuous background wake-word & voice conversation, and remote backend + push alert delivery verification — into battle-tested, real-world production reliability.
- **Why it matters:** Keeping non-essential distractions (such as social media/Reel overlays and floating bars) strictly **out of scope** ensures our engineering focus stays 100% locked on dependable everyday voice access and life-safety reliability at population scale.

---

## 🇮🇳 Why Bucky Matters Today

- **89 of 100 Indians do not speak English**, yet smartphone interfaces still assume literacy in English menus and tiny touch keyboards.
- **22 scheduled languages & code-mixed Hinglish:** Indians naturally blend mother tongue and English mid-sentence — Bucky listens the way India actually speaks.
- **₹0 forever:** Chained across **5 free-tier AI providers** (`Gemini → Groq → NVIDIA NIM → Mistral → OpenRouter`) with quota-aware pre-emptive failover, key-ring rotation, automatic log key scrubbing (`AppLog.kt`), and an offline floor.

---

## ✨ Core Features Built in Round 2 (v6.6-final (Release Signed))

| Capability | How it works |
|---|---|
| **On-device Wake Word** | Local Vosk wake engine listens for *"Bucky"* — zero ambient audio leaves the phone before wake |
| **Code-Mixed Speech** | Understands Hindi (Devanagari), Hinglish (Roman), and English — including mid-sentence switches |
| **Low-Latency Voice (~1–2s)** | 300ms VAD silence tail + SSE streaming (`streamGenerateContent`) so sentence 1 speaks while sentence 2 generates |
| **8 Hands-Free Phone Tools** | Battery status, Send SMS, Set Alarm, Flashlight/Torch, GPS Location, Reminders, Speakerphone Call, App launch |
| **Emergency Circle SOS** | *"Bucky emergency"* triggers a cancellable countdown + siren and dispatches live GPS coordinates to your trusted Circle |
| **5-Provider Free Failover Ring** | `Gemini → Groq → NVIDIA NIM → Mistral → OpenRouter` with automatic key masking in logs |

---

## 🛠️ Build Native Android App from Source

Full Android Kotlin + Jetpack Compose source (`107 Kotlin files`) lives in [`bucky-android/`](bucky-android/):

```bash
cd bucky-android
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
# Output APK: app/build/outputs/apk/debug/app-debug.apk
```

*(Optional)* To bake your own free-tier keys into a personal APK build, set `GEMINI_KEY` / `GROQ_KEY` / `OPENROUTER_KEY` / `NVIDIA_KEY` / `MISTRAL_KEY`, run `python3 tools/bake-keys.py`, build, and immediately run `python3 tools/bake-keys.py --restore`. Real keys are never committed.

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
    └── SUBMISSION.md         # Hackathon Round 2 summary, demo script & roadmap
```

---

## 🗣️ Built by Voice with Wispr Flow

Prompts, architecture notes, roadmap breakdowns, and test utterances were dictated hands-free using **Wispr Flow** — building voice-first tools for India by talking, not typing.

## 📄 License

MIT — see [`LICENSE`](LICENSE).

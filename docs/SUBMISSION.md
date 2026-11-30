# Round 2 Submission — Bucky (`bucky-india-runs-on-voice`)

**Project name:** Bucky
**Track:** Everyday access for all
**Repo:** https://github.com/vishrutvishrut248-oss/bucky-india-runs-on-voice
**APK:** https://drive.google.com/file/d/1tihd8vHWLQeskRwWWjxZ5AMj7QvJruY_/view?usp=sharing

---

## One-liner
Bucky is a hands-free AI companion that lives on your phone — say "Bucky", speak Hindi, Hinglish, or English, and it understands, answers out loud in ~1–2 seconds, and executes everyday phone tasks (SMS, alarm, torch, location, battery, calls, reminders, and Emergency SOS) by itself.

## How to Use
- **Android APK:** Download from the Google Drive link above → Install (*More details → Install anyway* if prompted by Play Protect) → Grant Mic permission → Tap the Orb/Mic (or enable `"Bucky"` wake word in Settings) and speak in Hindi, Hinglish, or English.
- **Docker Compose Web Companion:** Run `docker compose up --build` and open `http://localhost:3000` (works with zero API keys; all 8 voice phone actions & SOS run offline).

## Future Roadmap (Bucky's Future Plans)
1. **5-Kilometer Zero-Internet, Zero-Network Alerts (Without App Download):** Broadcast emergency distress alerts across a 5 km radius even in dead-signal zones, highways, remote areas, or network congestion — reaching nearby phones even without Bucky installed.
2. **Official Emergency Services (`112`) Integration:** Extend beyond the trusted friend/family circle to connect India's official `112` ERSS response infrastructure with accurate context and live location.
3. **Smarter Situational Life-Saving Flows:** Add resilient voice/sensor triggers, situational awareness, and faster help-coordination tailored to women's safety, medical emergencies, road accidents, or broken/unresponsive phone screens.
4. **Full Production Reliability & Focused Scope:** Harden friend circle onboarding, continuous background voice conversation, and remote backend/push alert verification to production grade — while keeping distractions like Reel reactions and floating bars out of scope.

## Problem (India-specific)
89 of 100 Indians do not speak English, yet almost every smartphone workflow assumes English menus and typing. Elders, first-time smartphone users, and low-literacy citizens struggle with nested forms — but they can talk effortlessly.

## What we built (v6.6-final (Release Signed))
- **Wake word on-device** (Vosk) — no audio leaves the phone until "Bucky" is heard.
- **Code-mixed understanding** — Hindi, Hinglish, English, mid-sentence switches.
- **Low-latency spoken replies (~1–2s)** — 300ms VAD silence tail + SSE sentence streaming + Gemini TTS with phone HD voice fallback.
- **Hands-free actions** — 8 phone tools invoked via voice/function calling.
- **Emergency Circle SOS** — "Bucky emergency" → cancellable countdown + siren → alerts trusted circle with live GPS.
- **₹0 forever** — 5 free AI providers chained with quota-aware failover and log key scrubbing.

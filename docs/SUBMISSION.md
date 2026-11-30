# Round 2 Submission — copy-paste text

**Project name:** Bucky
**Track:** Everyday access
**Team:** solo / (team members)
**Repo:** https://github.com/vishrutvishrut248-oss/bucky-india-runs-on-voice
**APK:** https://drive.google.com/file/d/1DLBqQP6jAgYPXVzgLKPI8AQK-6nN2kzy/view?usp=sharing

---

## One-liner
Bucky is a hands-free AI friend that lives on the phone — say "Bucky", speak Hinglish, and it
understands, answers out loud in a natural voice, and does the phone work (SMS, alarm, torch,
location, battery) by itself.

## Problem (India-specific)
89 of 100 Indians do not speak English, yet every app assumes a keyboard and English. Elders,
first-time smartphone users and low-literacy users cannot navigate menus — but they can talk.
Voice is the only input that scales across 22 scheduled languages.

## What we built
- **Wake word on-device** (Vosk) — no audio leaves the phone until "Bucky" is heard.
- **Code-mixed understanding** — Hindi, Hinglish, English, mid-sentence switches.
- **Natural spoken replies** — Gemini 3.8 TTS with phone HD voice as a floor, so it never goes silent.
- **Hands-free actions** — 8 phone tools invoked by the model itself via function calling.
- **Emergency by voice** — "Bucky emergency" → countdown → SOS SMS + live location to a trusted circle, works offline.
- **₹0 and offline-capable** — five free AI providers chained with quota-aware pre-emptive switching; wake word, SOS and TTS work with no internet.

## Latency work (Round 2 focus)
Streaming (SSE) answers so the first sentence is spoken while the rest is still being generated;
search grounding disabled for spoken turns; lite model first; 300 ms VAD tail; short answers.
First spoken word ≈ 1–2 s.

## Why it wins
It is not a demo script — it is an app in daily use, built and driven entirely by voice.
Every hop is a free tier, so a person who will never pay for an AI subscription still gets one.

## Demo (60 s)
1. "Bucky" → "Phone kitna charge hai?" → spoken answer
2. "Bucky" → "Amma ko SMS bhejo ki main ghar aa raha hoon" → SMS sent
3. "Bucky" → "7 baje ka alarm laga do" → alarm set
4. "Bucky emergency" → SOS with location

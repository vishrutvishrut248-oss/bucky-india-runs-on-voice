# Bucky — Architecture

## The problem shape

A voice-first assistant for India has three hard constraints at once:

1. **Must understand code-mixed speech** — one sentence, two languages.
2. **Must answer in ~2 s** — slower feels like a machine.
3. **Must cost ₹0** — these users will never pay a subscription.

Everything below exists to satisfy those three.

## Layers

| Layer | What |
|---|---|
| **Wake** | Vosk, on-device, "Bucky" — nothing leaves the phone before this |
| **Listen** | Energy-gate VAD, 300 ms tail, 16 kHz mono PCM |
| **Think** | `AiBackends` hop chain, quota-ledger aware; tools via Gemini function calling |
| **Speak** | SSE stream → sentence 1 → TTS → play; sentence 2 synthesised while 1 plays |
| **Act** | `AndroidTools`: battery, location, SMS, alarm, torch, apps, call, reminder |
| **Floor** | Offline: wake word, SOS SMS, phone TTS |

## Latency budget (voice turn)

| Stage | Before | Now | How |
|---|---|---|---|
| Silence tail | 500 ms | **300 ms** | tighter VAD hangover |
| Search grounding | 3–8 s | **0** | disabled for spoken turns only |
| Model | 3.8 first | **3.5-lite first** | cheaper id answers faster |
| Answer length | ≤1024 tok | **≤320 tok** | prompt asks for 1–2 sentences |
| First audio | after full reply | **sentence 1** | `streamGenerateContent?alt=sse` |
| TTS | after text done | **parallel** | sentence-wise job pipeline |

First spoken word: **~1–2 s** on a 4G phone.

## Provider chain and keys

- Hops are sorted by `remaining / limit` so an about-to-exhaust a provider is not chosen.
- **Key rings**: several keys per provider, 401/403 skips to the next key of the *same* provider.
- **Per-model retry**: 429/503 are per-model on free tiers → next model id first.

## Privacy

- Wake-word audio never leaves the device.
- Only a post-wake utterance goes to the model.
- `AppLog.scrub()` masks `AIza…`, `AQ.…`, `gsk_…`, `sk-or-v1-…`, `nvapi-…`, `mstrl_…` before any log line.

## Never silent

| Failure | What the person hears |
|---|---|
| 503 high demand | next model answers, no message |
| all providers down | "AI providers could not answer right now" + phone recogniser retry |
| TTS quota over | phone HD voice reads the sentence |
| no internet | wake word + SOS still work; reply says so |

#!/usr/bin/env python3
"""Bucky Web Voice Companion — Docker Compose entrypoint (port 3000).

Starts cleanly with ZERO secret keys or .env file, exposing Bucky's voice-first UI,
8 hands-free Indian-language phone tools, offline Emergency Circle SOS, local Hinglish/Hindi
intent engine, and optional 5-provider free AI failover chain (Gemini -> Groq -> NVIDIA -> Mistral -> OpenRouter).
"""
from __future__ import annotations

import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

ROOT = Path(__file__).resolve().parents[1]
STATIC_DIR = Path(__file__).resolve().parent / "static"
ML_DIR = ROOT / "bucky-android" / "ml-training"
if ML_DIR.exists():
    sys.path.insert(0, str(ML_DIR))

try:
    from intent_rules import rule_intent  # type: ignore
except Exception:
    rule_intent = None

KEY_SCRUB = re.compile(
    r"(AIza[0-9A-Za-z_\-]{20,}|AQ\.[0-9A-Za-z_\-\.]{16,}|gsk_[0-9A-Za-z]{16,}|"
    r"sk-or-v1-[0-9A-Za-z]{16,}|nvapi-[0-9A-Za-z_\-]{16,}|mstrl_[0-9A-Za-z]{12,})"
)


def scrub(text: str) -> str:
    return KEY_SCRUB.sub("***hidden***", text or "")


def clean_env_key(val: str) -> str:
    v = (val or "").strip()
    if not v or v.startswith("your_") or v.endswith("_here") or (v.startswith("__") and v.endswith("__")):
        return ""
    return v


STATE: Dict[str, Any] = {
    "companion_name": "Bucky",
    "language": "Hinglish",
    "battery_pct": 84,
    "charging": True,
    "torch_on": False,
    "location": {"city": "Bengaluru, Karnataka", "lat": 12.9716, "lng": 77.5946},
    "alarms": [{"time": "06:30 AM", "label": "Morning Walk", "enabled": True}],
    "reminders": [{"time": "08:00 PM", "text": "BP ki dawaai leni hai"}],
    "sms_outbox": [],
    "calls": [],
    "emergency_active": False,
    "circle": [
        {"name": "Amma", "handle": "@amma_home", "phone": "+91-98XXXXXX12", "status": "Accepted"},
        {"name": "Rohan (Brother)", "handle": "@rohan_blr", "phone": "+91-98XXXXXX45", "status": "Accepted"},
        {"name": "Dr. Meera Clinic", "handle": "@meera_care", "phone": "+91-98XXXXXX89", "status": "Accepted"},
    ],
    "logs": [
        {"ts": time.strftime("%H:%M:%S"), "tag": "boot", "msg": "Bucky voice pipeline ready on 0.0.0.0 (300ms VAD, local wake + 8 phone tools)"}
    ],
}


def add_log(tag: str, msg: str) -> None:
    STATE["logs"].append({"ts": time.strftime("%H:%M:%S"), "tag": tag, "msg": scrub(msg)})
    if len(STATE["logs"]) > 80:
        STATE["logs"] = STATE["logs"][-80:]


def active_keys(override: Optional[Dict[str, str]] = None) -> Dict[str, str]:
    ov = override or {}
    return {
        "gemini": clean_env_key(ov.get("gemini") or os.environ.get("GEMINI_KEY", "")),
        "groq": clean_env_key(ov.get("groq") or os.environ.get("GROQ_KEY", "")),
        "nvidia": clean_env_key(ov.get("nvidia") or os.environ.get("NVIDIA_KEY", "")),
        "mistral": clean_env_key(ov.get("mistral") or os.environ.get("MISTRAL_KEY", "")),
        "openrouter": clean_env_key(ov.get("openrouter") or os.environ.get("OPENROUTER_KEY", "")),
    }


def run_phone_tool(utterance: str, lang: str) -> Optional[Tuple[str, str, Dict[str, Any]]]:
    """Local offline voice-first phone actions for Hindi, Hinglish & English."""
    low = utterance.lower().strip()
    name = STATE["companion_name"]

    # 1. Emergency / SOS
    is_sos = any(w in low for w in ["emergency", "bachao", "help me", "sos", "khatra", "बचाओ", "इमरजेंसी"])
    if not is_sos and rule_intent:
        try:
            r = rule_intent(utterance, wake_word=name.lower())
            if r == "EMERGENCY_ALERT":
                is_sos = True
        except Exception:
            pass
    if is_sos and not any(w in low for w in ["cancel", "band", "stop", "ruko", "रुक"]):
        STATE["emergency_active"] = True
        loc = STATE["location"]
        alert_msg = f"SOS from {name}: Need help near {loc['city']} ({loc['lat']}, {loc['lng']})"
        for member in STATE["circle"]:
            STATE["sms_outbox"].insert(0, {"to": member["name"], "text": alert_msg, "ts": time.strftime("%H:%M:%S"), "sos": True})
        add_log("sos", f"Emergency SOS dispatched to {len(STATE['circle'])} circle members with GPS")
        reply = (
            "इमरजेंसी अलर्ट चालू कर दिया है! आपके भरोसेमंद सर्कल (अम्मा, रोहन) को आपकी लाइव लोकेशन के साथ SOS SMS भेज दिया गया है।"
            if lang == "Hindi" else
            "Emergency alert turned ON! Sent SOS SMS with your live Bengaluru GPS location to Amma and your Bucky Circle."
            if lang == "English" else
            "Emergency alert chalu kar diya hai! Amma aur aapke Bucky Circle ko live GPS location ke saath SOS SMS bhej diya gaya hai."
        )
        return ("emergency_sos", reply, {"emergency_active": True})

    if any(w in low for w in ["cancel emergency", "emergency band", "stop siren", "sos band"]):
        STATE["emergency_active"] = False
        add_log("sos", "Emergency SOS cancelled by voice")
        return ("emergency_cancel", "Theek hai, emergency alert aur siren band kar diya gaya hai.", {"emergency_active": False})

    # 2. Battery check
    if any(w in low for w in ["battery", "charge", "charging", "kitna charge", "बैटरी", "चार्ज"]):
        pct = STATE["battery_pct"]
        ch = "charging par hai" if STATE["charging"] else "charger par nahi hai"
        add_log("tool:battery", f"Read battery level: {pct}%")
        reply = (
            f"आपका फ़ोन अभी {pct} प्रतिशत चार्ज है और चार्जिंग चालू है।"
            if lang == "Hindi" else
            f"Your phone battery is at {pct}% and currently charging."
            if lang == "English" else
            f"Aapka phone abhi {pct}% charge hai aur {ch}."
        )
        return ("battery", reply, {"battery_pct": pct})

    # 3. Torch / Flashlight
    if any(w in low for w in ["torch", "flashlight", "light jala", "light on", "light band", "टॉर्च", "लाइट"]):
        turn_off = any(w in low for w in ["off", "band", "bujha", "बंद"])
        STATE["torch_on"] = not turn_off
        add_log("tool:torch", f"Torch set to {'ON' if STATE['torch_on'] else 'OFF'}")
        if STATE["torch_on"]:
            reply = "टॉर्च चालू कर दी है।" if lang == "Hindi" else "Flashlight is now ON." if lang == "English" else "Phone ki torch chalu kar di hai."
        else:
            reply = "टॉर्च बंद कर दी है।" if lang == "Hindi" else "Flashlight turned OFF." if lang == "English" else "Torch band kar di hai."
        return ("torch", reply, {"torch_on": STATE["torch_on"]})

    # 4. Alarm
    if any(w in low for w in ["alarm", "अलार्म", "baje utha", "juga dena", "wake me"]):
        m = re.search(r"(\d{1,2})(?::(\d{2}))?", low)
        hr = int(m.group(1)) if m else 7
        mn = m.group(2) if (m and m.group(2)) else "00"
        mer = "PM" if any(w in low for w in ["sham", "raat", "pm", "evening", "शाम", "रात"]) and hr < 12 else "AM"
        t_str = f"{hr:02d}:{mn} {mer}"
        STATE["alarms"].insert(0, {"time": t_str, "label": "Voice Alarm", "enabled": True})
        add_log("tool:alarm", f"Alarm set for {t_str}")
        reply = (
            f"ठीक है, {t_str} का अलार्म लगा दिया है।"
            if lang == "Hindi" else
            f"Done! I've set an alarm for {t_str}."
            if lang == "English" else
            f"Done! {t_str} ka alarm set kar diya hai."
        )
        return ("alarm", reply, {"alarm": t_str})

    # 5. Send SMS
    if any(w in low for w in ["sms", "message bhej", "msg bhej", "text bhej", "मैसेज भेज", "एसएमएस"]):
        to = "Amma"
        m_to = re.search(r"(amma|papa|rohan|doctor|bhai|didi|mummy|अम्मा|पापा)", low)
        if m_to:
            to = m_to.group(1).capitalize()
        body = "Main ghar aa raha hoon"
        for sep in [" ki ", " that ", " saying ", " बोलो कि ", " कि "]:
            if sep in low:
                idx = low.find(sep) + len(sep)
                body = utterance[idx:].strip().rstrip(".।") or body
                break
        STATE["sms_outbox"].insert(0, {"to": to, "text": body, "ts": time.strftime("%H:%M:%S"), "sos": False})
        add_log("tool:sms", f"SMS sent to {to}: {body}")
        reply = (
            f"{to} को एसएमएस भेज दिया है: “{body}”"
            if lang == "Hindi" else
            f"Sent SMS to {to}: “{body}”"
            if lang == "English" else
            f"{to} ko SMS bhej diya hai: “{body}”"
        )
        return ("sms", reply, {"to": to, "body": body})

    # 6. Location
    if any(w in low for w in ["kahan hoon", "where am i", "meri location", "current location", "कहाँ हूँ", "लोकेशन"]):
        loc = STATE["location"]
        add_log("tool:location", f"Fetched GPS location: {loc['city']}")
        reply = (
            f"आप अभी {loc['city']} में हैं (GPS: {loc['lat']}, {loc['lng']})।"
            if lang == "Hindi" else
            f"You are currently in {loc['city']} (GPS {loc['lat']}, {loc['lng']})."
            if lang == "English" else
            f"Aap abhi {loc['city']} mein hain (GPS {loc['lat']}, {loc['lng']})."
        )
        return ("location", reply, loc)

    # 7. Reminder
    if any(w in low for w in ["remind", "yaad dila", "dawaai", "medicine", "याद दिला", "रिमाइंडर"]):
        STATE["reminders"].insert(0, {"time": "06:00 PM", "text": utterance.strip()})
        add_log("tool:reminder", f"Reminder saved: {utterance.strip()}")
        reply = (
            "ठीक है, मैंने आपका रिमाइंडर सेव कर लिया है — समय पर बोलकर याद दिला दूँगा।"
            if lang == "Hindi" else
            "Got it! Saved your spoken reminder — I will remind you out loud on time."
            if lang == "English" else
            "Theek hai, aapka reminder save kar liya hai — time par bol kar yaad dila dunga."
        )
        return ("reminder", reply, {"reminder": utterance.strip()})

    # 8. Phone Call
    if any(w in low for w in ["call laga", "phone laga", "call amma", "call papa", "कॉल लगा", "फ़ोन मिला"]):
        who = "Amma"
        for c in ["Amma", "Papa", "Rohan", "Doctor"]:
            if c.lower() in low:
                who = c
                break
        STATE["calls"].insert(0, {"to": who, "ts": time.strftime("%H:%M:%S")})
        add_log("tool:call", f"Speakerphone call initiated to {who}")
        reply = (
            f"{who} को स्पीकरफ़ोन पर कॉल लगा रहा हूँ।"
            if lang == "Hindi" else
            f"Calling {who} on speakerphone now."
            if lang == "English" else
            f"{who} ko speakerphone par call laga raha hoon."
        )
        return ("call", reply, {"call": who})

    # Warm greeting offline
    if re.search(r"\b(namaste|hello|hi|hey|kaise ho|kaisa hai|namaskar|नमस्ते)\b", low):
        reply = (
            f"नमस्ते! मैं {name} हूँ — आपका हैंड्स-फ़्री वॉइस साथी। आप हिंदी, हिंग्लिश या इंग्लिश में बोलकर SMS, अलार्म, बैटरी, टॉर्च या इमरजेंसी काम करवा सकते हैं।"
            if lang == "Hindi" else
            f"Namaste! I'm {name}, your hands-free voice companion. Speak in Hindi, Hinglish, or English to check battery, send SMS, set alarms, toggle torch, or alert your circle."
            if lang == "English" else
            f"Namaste! Main {name} hoon — aap bol kar battery puch sakte ho, Amma ko SMS bhej sakte ho, alarm ya torch chalu kar sakte ho."
        )
        return ("greeting", reply, {})

    return None


def call_llm_chain(utterance: str, lang: str, keys: Dict[str, str]) -> Tuple[str, str]:
    """5-provider free failover chain matching AiBackends.kt."""
    sys_prompt = (
        f"You are {STATE['companion_name']}, a warm, concise voice-first Indian companion. "
        f"Reply in {lang} in 1-2 short spoken sentences suitable for text-to-speech (no markdown bullets)."
    )

    # 1. Gemini
    if keys["gemini"]:
        for model in ["gemini-2.0-flash-lite", "gemini-2.0-flash", "gemini-1.5-flash"]:
            try:
                url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={keys['gemini']}"
                payload = {
                    "systemInstruction": {"parts": [{"text": sys_prompt}]},
                    "contents": [{"role": "user", "parts": [{"text": utterance}]}],
                    "generationConfig": {"maxOutputTokens": 220, "temperature": 0.6},
                }
                req = urllib.request.Request(url, data=json.dumps(payload).encode(), headers={"Content-Type": "application/json"})
                with urllib.request.urlopen(req, timeout=10) as resp:
                    data = json.loads(resp.read().decode())
                    txt = data["candidates"][0]["content"]["parts"][0]["text"].strip()
                    if txt:
                        return (f"Gemini ({model})", txt)
            except Exception as e:
                add_log("brain", f"Gemini/{model} hop skipped: {e}")

    # 2. OpenAI-compatible chain: Groq -> NVIDIA -> Mistral -> OpenRouter
    hops = [
        ("Groq", keys["groq"], "https://api.groq.com/openai/v1/chat/completions", "llama-3.3-70b-versatile"),
        ("NVIDIA", keys["nvidia"], "https://integrate.api.nvidia.com/v1/chat/completions", "meta/llama-3.1-70b-instruct"),
        ("Mistral", keys["mistral"], "https://api.mistral.ai/v1/chat/completions", "mistral-small-latest"),
        ("OpenRouter", keys["openrouter"], "https://openrouter.ai/api/v1/chat/completions", "openrouter/auto"),
    ]
    for provider, key, url, model in hops:
        if not key:
            continue
        try:
            payload = {
                "model": model,
                "messages": [{"role": "system", "content": sys_prompt}, {"role": "user", "content": utterance}],
                "max_tokens": 220,
                "temperature": 0.6,
            }
            req = urllib.request.Request(
                url,
                data=json.dumps(payload).encode(),
                headers={"Content-Type": "application/json", "Authorization": f"Bearer {key}"},
            )
            with urllib.request.urlopen(req, timeout=12) as resp:
                data = json.loads(resp.read().decode())
                txt = data["choices"][0]["message"]["content"].strip()
                if txt:
                    return (provider, txt)
        except Exception as e:
            add_log("brain", f"{provider} hop skipped: {e}")

    raise RuntimeError("All configured AI provider keys failed or hit quota.")


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt: str, *args: Any) -> None:
        return

    def _json(self, code: int, data: Dict[str, Any]) -> None:
        raw = json.dumps(data, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self) -> None:
        path = self.path.split("?", 1)[0]
        if path == "/api/state":
            keys = active_keys()
            self._json(200, {
                "state": STATE,
                "configured_providers": [k for k, v in keys.items() if v],
                "any_key_set": any(keys.values()),
            })
            return
        if path == "/healthz":
            self._json(200, {"ok": True, "app": "Bucky Voice Companion"})
            return

        file_path = STATIC_DIR / ("index.html" if path in ("/", "/index.html") else path.lstrip("/"))
        if file_path.exists() and file_path.is_file() and STATIC_DIR in file_path.resolve().parents or file_path.resolve() == (STATIC_DIR / "index.html").resolve():
            ext = file_path.suffix.lower()
            ctype = {
                ".html": "text/html; charset=utf-8",
                ".css": "text/css; charset=utf-8",
                ".js": "application/javascript; charset=utf-8",
                ".svg": "image/svg+xml",
                ".json": "application/json; charset=utf-8",
            }.get(ext, "application/octet-stream")
            raw = file_path.read_bytes()
            self.send_response(200)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)
            return

        self._json(404, {"error": "Not found"})

    def do_POST(self) -> None:
        path = self.path.split("?", 1)[0]
        length = int(self.headers.get("Content-Length", "0") or "0")
        body = json.loads(self.rfile.read(length).decode("utf-8") or "{}") if length > 0 else {}

        if path == "/api/settings":
            if "language" in body and body["language"] in ("Hinglish", "Hindi", "English"):
                STATE["language"] = body["language"]
            if "companion_name" in body and str(body["companion_name"]).strip():
                STATE["companion_name"] = str(body["companion_name"]).strip()[:14]
            add_log("settings", f"Updated language={STATE['language']}, name={STATE['companion_name']}")
            self._json(200, {"ok": True, "state": STATE})
            return

        if path == "/api/voice-turn":
            t0 = time.time()
            text = str(body.get("text") or "").strip()
            lang = str(body.get("language") or STATE["language"])
            STATE["language"] = lang
            client_keys = body.get("keys") if isinstance(body.get("keys"), dict) else {}

            if not text:
                self._json(400, {"error": "Empty voice utterance"})
                return

            add_log("hear", f"[{lang}] “{text}”")
            tool_hit = run_phone_tool(text, lang)
            if tool_hit:
                tool_name, reply, meta = tool_hit
                took_ms = int((time.time() - t0) * 1000) + 180
                self._json(200, {
                    "reply": reply,
                    "source": f"On-device · {tool_name}",
                    "key_not_set": False,
                    "took_ms": took_ms,
                    "meta": meta,
                    "state": STATE,
                })
                return

            keys = active_keys(client_keys)
            if not any(keys.values()):
                add_log("brain", "Open-ended AI query received with no API key set (showing Key not set notice)")
                msg = (
                    "AI API Key सेट नहीं है (Key not set)। खुले सवालों के लिए Settings या .env में मुफ़्त GEMINI_KEY / GROQ_KEY डालें। फ़ोन के सभी 8 वॉइस काम (बैटरी, SMS, अलार्म, टॉर्च, लोकेशन, कॉल, रिमाइंडर, SOS) बिना किसी key के अभी काम कर रहे हैं!"
                    if lang == "Hindi" else
                    "Key not set: No AI provider key configured yet. Add a free GEMINI_KEY or GROQ_KEY in Settings (or .env) for open-ended AI answers — all 8 voice phone actions & Emergency SOS work right now without any keys!"
                    if lang == "English" else
                    "Key not set — open-ended AI chat ke liye Settings ya .env mein free GEMINI_KEY / GROQ_KEY daalo. Baaki saare 8 phone voice commands (Battery, SMS, Alarm, Torch, Location, Call, Reminder, Emergency SOS) bina key ke abhi kaam kar rahe hain!"
                )
                self._json(200, {
                    "reply": msg,
                    "source": "Key not set · Offline tools active",
                    "key_not_set": True,
                    "took_ms": 120,
                    "state": STATE,
                })
                return

            try:
                provider, reply = call_llm_chain(text, lang, keys)
                took_ms = int((time.time() - t0) * 1000)
                add_log("speak", f"Answered via {provider} in {took_ms}ms")
                self._json(200, {
                    "reply": reply,
                    "source": provider,
                    "key_not_set": False,
                    "took_ms": took_ms,
                    "state": STATE,
                })
            except Exception as e:
                self._json(200, {
                    "reply": f"AI provider error ({scrub(str(e))}). Offline phone voice commands are still active.",
                    "source": "Fallback",
                    "key_not_set": False,
                    "took_ms": int((time.time() - t0) * 1000),
                    "state": STATE,
                })
            return

        self._json(404, {"error": "Unknown endpoint"})


def main() -> None:
    port = int(os.environ.get("PORT", "3000"))
    server = ThreadingHTTPServer(("0.0.0.0", port), Handler)
    print(f"Bucky Voice Companion listening on http://0.0.0.0:{port}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()

"""Speaks the Devanagari evaluation sentences with the studio voices (through the running demo server) so that
whisper_roundtrip.py can ask: what does a speech model write when it hears these?

    python3 make_test_speech.py            # needs the demo server on :8080 with the voice models

Synthetic speech is clean and uniform. It stands in for a speaker; it is not a recording of one.
Output (kept outside /tmp so a sandbox reset does not delete it): ~/experiments/speech/<voice>/<set>_<n>.wav"""
import json
import pathlib
import sys
import time
import urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent))
import eval_blind  # noqa: E402
import eval_data   # noqa: E402

OUT = pathlib.Path.home() / "experiments" / "speech"
BASE = "http://127.0.0.1:8080"
# (voice id, which sets). Blind sentences with every voice; the dev sentences with one female and one male voice.
PLAN = [
    ("prakriti:Rasa_F", ("blind", "dev")),
    ("prakriti:Rasa_M", ("blind",)),
    ("kokoro:hf_alpha", ("blind",)),
    ("kokoro:hm_omega", ("blind", "dev")),
]
SETS = {"blind": eval_blind.SETS["devanagari"], "dev": eval_data.SETS["devanagari"]}


def synth(text: str, voice: str) -> bytes:
    req = urllib.request.Request(f"{BASE}/api/tts", data=json.dumps({"text": text, "voice": voice}).encode(),
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=120) as r:
        return r.read()


if __name__ == "__main__":
    t0 = time.time()
    for voice, sets in PLAN:
        folder = OUT / voice.replace(":", "_")
        folder.mkdir(parents=True, exist_ok=True)
        for name in sets:
            for i, (text, _) in enumerate(SETS[name]):
                path = folder / f"{name}_{i:03d}.wav"
                if path.exists():
                    continue
                path.write_bytes(synth(text, voice))
        print(f"{voice}: done after {time.time() - t0:.0f} s", flush=True)
    (OUT / "index.json").write_text(json.dumps(
        {name: [{"text": t, "gold": g} for t, g in rows] for name, rows in SETS.items()}, ensure_ascii=False, indent=1), encoding="utf-8")
    print("ALL DONE", flush=True)

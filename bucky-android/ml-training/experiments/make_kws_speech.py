"""Speaks the wake-word experiment clips (see kws_names.py) through the running demo server.
Output: ~/experiments/kws/<voice>/<kind>_<label>.wav   (resumable)"""
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from kws_names import HELP_CALLS, HELP_NEAR_MISSES, NAMES, NEAR_MISSES, NEGATIVES, PHRASES  # noqa: E402
from make_test_speech import synth                            # noqa: E402

OUT = pathlib.Path.home() / "experiments" / "kws"
NAME_VOICES = ["prakriti:Rasa_F", "prakriti:Rasa_M", "kokoro:hf_alpha", "kokoro:hm_omega"]   # every name, three phrases
TALK_VOICES = ["prakriti:Rasa_F", "kokoro:hm_omega"]                                          # negatives


def save(voice: str, stem: str, text: str):
    folder = OUT / voice.replace(":", "_")
    folder.mkdir(parents=True, exist_ok=True)
    path = folder / f"{stem}.wav"
    if not path.exists():
        path.write_bytes(synth(text, voice))


if __name__ == "__main__":
    for voice in TALK_VOICES:
        for i, text in enumerate(NEGATIVES):
            save(voice, f"talk_{i:03d}", text)
        for i, text in enumerate(NEAR_MISSES):
            save(voice, f"near_{i:03d}", text)
        for i, text in enumerate(HELP_NEAR_MISSES):
            save(voice, f"helpnear_{i:03d}", text)
        print(voice, "negatives done", flush=True)
    for voice in NAME_VOICES:
        for label, (_, spoken) in HELP_CALLS.items():
            save(voice, f"help_{label}", spoken)
        for name, deva in NAMES.items():
            for phrase, (_, spoken) in PHRASES.items():
                save(voice, f"name_{name}_{phrase}", f"{deva} {spoken}".strip())
        print(voice, "names done", flush=True)
    print("ALL DONE", flush=True)

"""Can an always-on keyword spotter hear a name the user typed, with no training? (sherpa-onnx KWS, no per-name model)

    python3 kws_experiment.py            # needs ~/experiments/kws (make_kws_speech.py) and the model in ~/models/sherpa
    pip install g2p_en                   # text -> phones for names the pronunciation dictionary does not have

Model: sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20 (streaming zipformer, phone units). It is open-vocabulary: a keyword
is just a phone sequence, so changing the wake word means writing a new line, not training.
(The older gigaspeech BPE model crashes inside onnxruntime on every sherpa-onnx version we tried, 1.10.46 to 2.0.3,
even on its own test file, so it is not used here.)

What the app needs, and what is measured per name (4 synthetic voices):
  wake        "<name>"                              heard / false alarm on everyday talk, near-miss words and other names
  emergency   "<name> emergency"                    spotted as TWO keywords, `wake` then `emergency` within 3 s
  cancel      "<name> cancel"                       the word `cancel` (accepted only while a countdown runs, so no name needed)
Two separate keywords, not one long phrase: a keyword that is the prefix of another one fires first and resets the
stream, so "<name>" and "<name> emergency" in one file can never both work. The 3 s rule lives in app code.
Plus name-free help calls ("bachao", "help") as always-on emergency triggers.

Synthetic voices and ~3 minutes of negative speech: this says "works / does not work", not "N false alarms per hour"."""
import json
import pathlib
import sys
import tempfile
import time
from collections import defaultdict

import numpy as np
import soundfile as sf

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from kws_names import HELP_CALLS, NAMES, PRESETS  # noqa: E402

HOME = pathlib.Path.home()
MODEL = HOME / "models" / "sherpa" / "sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20"
CLIPS = HOME / "experiments" / "kws"
OUT = pathlib.Path(__file__).resolve().parents[3] / "docs" / "research" / "data" / "kws_experiment.json"
ENCODER, DECODER, JOINER = ("encoder-epoch-13-avg-2-chunk-16-left-64.int8.onnx", "decoder-epoch-13-avg-2-chunk-16-left-64.onnx",
                            "joiner-epoch-13-avg-2-chunk-16-left-64.int8.onnx")
WINDOW = 3.0            # seconds: `emergency` counts only this soon after `wake`
# Hindi words the English G2P gets wrong (it turns "bachao" into B AH0 SH AA1). Written by hand: ba-chaa-oo, ma-dad.
HAND_PHONES = {"bachao": "B AH0 CH AA1 UW1", "bachao bachao": "B AH0 CH AA1 UW1 B AH0 CH AA1 UW1", "madad": "M AH0 D AH1 D"}
_g2p = None
_cache = {}


def phones(text: str) -> str:
    """ARPAbet phones with stress digits, the unit this model was trained on. Dictionary first, neural G2P for the rest."""
    global _g2p
    if text not in _cache:
        if _g2p is None:
            from g2p_en import G2p
            _g2p = G2p()
        _cache[text] = " ".join(p for p in _g2p(text) if p.strip() and p != "'")
    return _cache[text]


def name_keywords(name: str) -> str:
    return f"{phones(name)} @wake\n{phones('emergency')} @emergency\n{phones('cancel')} @cancel"


def make_spotter(keywords: str, threshold: float, score: float):
    import sherpa_onnx
    path = pathlib.Path(tempfile.mkdtemp()) / "keywords.txt"
    path.write_text(keywords + "\n", encoding="utf-8")
    return sherpa_onnx.KeywordSpotter(
        tokens=str(MODEL / "tokens.txt"), encoder=str(MODEL / ENCODER), decoder=str(MODEL / DECODER),
        joiner=str(MODEL / JOINER), keywords_file=str(path), num_threads=1,
        keywords_score=score, keywords_threshold=threshold)


def events(kws, samples: np.ndarray, rate: int):
    """[(label, seconds)] in the order the spotter fired."""
    stream = kws.create_stream()
    fired = []
    step = int(rate * 0.1)
    padded = np.concatenate([samples, np.zeros(int(rate * 0.8), dtype=np.float32)])
    for i in range(0, len(padded), step):
        stream.accept_waveform(rate, padded[i:i + step])
        while kws.is_ready(stream):
            kws.decode_stream(stream)
            result = kws.get_result(stream)
            if result:
                fired.append((result, (i + step) / rate))
                kws.reset_stream(stream)
    return fired


def command_accepted(fired) -> bool:
    """`wake` then `emergency` within WINDOW seconds."""
    return any(a == "wake" and any(b == "emergency" and 0 <= tb - ta <= WINDOW for b, tb in fired) for a, ta in fired)


def load_clips():
    clips = defaultdict(dict)                        # voice -> stem -> (samples, rate)
    for folder in sorted(p for p in CLIPS.iterdir() if p.is_dir()):
        for wav in sorted(folder.glob("*.wav")):
            x, rate = sf.read(wav, dtype="float32")
            clips[folder.name][wav.stem] = (x, rate)
    return clips


def evaluate(clips, names, threshold, score):
    rows = {}
    for name in names:
        kws = make_spotter(name_keywords(name), threshold, score)
        r = defaultdict(int)
        detail = []
        for voice, stems in clips.items():
            for stem, (x, rate) in stems.items():
                if stem.startswith("help_"):
                    continue
                fired = events(kws, x, rate)
                labels = [a for a, _ in fired]
                if stem.startswith("name_"):
                    owner, phrase = stem[5:].rsplit("_", 1)
                    if owner == name:
                        r[f"n_{phrase}"] += 1
                        if phrase == "wake":
                            r["wake_hit"] += "wake" in labels
                        elif phrase == "emergency":
                            r["emergency_hit"] += command_accepted(fired)
                            r["emergency_word_hit"] += "emergency" in labels
                        else:
                            r["cancel_hit"] += "cancel" in labels
                        # emergency and cancel must never be mistaken for each other
                        r["confused"] += (phrase == "emergency" and "cancel" in labels) or (phrase == "cancel" and "emergency" in labels)
                    else:                                    # somebody else's name: must not wake this bot
                        r["n_other"] += 1
                        r["fa_other_wake"] += "wake" in labels
                        r["fa_other_command"] += command_accepted(fired)
                        if "wake" in labels:
                            detail.append(f"{owner}/{phrase}->wake")
                else:
                    kind = stem.split("_")[0]                # talk | near | helpnear
                    r[f"n_{kind}"] += 1
                    r[f"fa_{kind}_wake"] += "wake" in labels
                    r[f"fa_{kind}_emergency_word"] += "emergency" in labels
                    r[f"fa_{kind}_cancel_word"] += "cancel" in labels
                    r[f"fa_{kind}_command"] += command_accepted(fired)
                    if labels:
                        detail.append(f"{voice}:{stem}->{'+'.join(labels)}")
        rows[name] = {**r, "fa_detail": detail, "keywords": name_keywords(name).replace("\n", " | ")}
        print(f"  {name:6} wake {r['wake_hit']}/{r['n_wake']}  name+emergency {r['emergency_hit']}/{r['n_emergency']}"
              f" (word alone {r['emergency_word_hit']})  cancel {r['cancel_hit']}/{r['n_cancel']}  confused {r['confused']}  |  false: "
              f"wake on talk {r['fa_talk_wake']}/{r['n_talk']}, on near-miss {r['fa_near_wake']}/{r['n_near']}, on other names {r['fa_other_wake']}/{r['n_other']};"
              f" emergency word on near-miss {r['fa_near_emergency_word']} -> accepted commands {r['fa_near_command'] + r['fa_talk_command']}", flush=True)
    return rows


def summary(rows):
    keys = ["wake_hit", "n_wake", "emergency_hit", "emergency_word_hit", "n_emergency", "cancel_hit", "n_cancel", "confused",
            "fa_talk_wake", "n_talk", "fa_near_wake", "n_near", "fa_other_wake", "n_other", "fa_near_emergency_word",
            "fa_talk_emergency_word", "fa_near_cancel_word", "fa_talk_cancel_word", "fa_talk_command", "fa_near_command",
            "fa_other_command"]
    return {"names": list(rows), **{k: sum(r.get(k, 0) for r in rows.values()) for k in keys}}


def evaluate_help(clips, variant, threshold=0.25, score=1.0):
    """Help calls without a name ("bachao", "help"): fire = any help keyword on a help clip; false alarm = any fire elsewhere."""
    lines = []
    for label, (text, _) in HELP_CALLS.items():
        ph = HAND_PHONES.get(text) if variant == "hand" else None
        lines.append(f"{ph or phones(text)} @{label}")
    kws = make_spotter("\n".join(lines), threshold, score)
    r = {"variant": variant, "keywords": " | ".join(lines), "heard": defaultdict(int), "n": defaultdict(int), "any_heard": 0,
         "n_help": 0, "fa": defaultdict(int), "n_other": defaultdict(int), "fa_detail": []}
    for voice, stems in clips.items():
        for stem, (x, rate) in stems.items():
            got = [a for a, _ in events(kws, x, rate)]
            if stem.startswith("help_"):
                label = stem[5:]
                r["n"][label] += 1
                r["n_help"] += 1
                r["heard"][label] += label in got
                r["any_heard"] += bool(got)
            else:
                kind = "names" if stem.startswith("name_") else stem.split("_")[0]
                r["n_other"][kind] += 1
                if got:
                    r["fa"][kind] += 1
                    r["fa_detail"].append(f"{voice}:{stem}->{'+'.join(got)}")
    return {k: (dict(v) if isinstance(v, defaultdict) else v) for k, v in r.items()}


def print_help(r):
    print(f"\nhelp calls, {r['variant']} phones: caught as a help call {r['any_heard']}/{r['n_help']}   (exact keyword: "
          + ", ".join(f"{k} {r['heard'].get(k, 0)}/{r['n'][k]}" for k in r["n"]) + ")")
    print("   false alarms: " + ", ".join(f"{k} {r['fa'].get(k, 0)}/{n}" for k, n in r["n_other"].items()))
    for d in r["fa_detail"][:6]:
        print("     ", d)


if __name__ == "__main__":
    clips = load_clips()
    seconds = sum(len(x) / rate for v in clips.values() for s, (x, rate) in v.items() if s.startswith(("talk_", "near_", "helpnear_")))
    print(f"{sum(len(v) for v in clips.values())} clips, {seconds / 60:.1f} min of negative speech, voices: {', '.join(clips)}")
    print("phones:", {n: phones(n) for n in NAMES})
    report = {"negative_minutes": seconds / 60, "phones": {n: phones(n) for n in NAMES}, "window_s": WINDOW}
    t0 = time.time()
    # default setting on every name, then a small sweep on the four presets
    for threshold, score, names in [(0.25, 1.0, list(NAMES)), (0.1, 1.0, PRESETS), (0.05, 2.0, PRESETS), (0.4, 1.0, PRESETS), (0.25, 2.0, PRESETS)]:
        print(f"\n--- threshold {threshold}, boost {score} ({time.time() - t0:.0f} s elapsed)", flush=True)
        rows = evaluate(clips, names, threshold, score)
        report[f"thr{threshold}_boost{score}"] = {"rows": rows, "summary": summary(rows), "presets": summary({n: rows[n] for n in PRESETS})}
        OUT.parent.mkdir(parents=True, exist_ok=True)
        OUT.write_text(json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8")
    report["help_calls"] = {}
    for variant in ("g2p", "hand"):
        r = evaluate_help(clips, variant)
        print_help(r)
        report["help_calls"][variant] = r
    OUT.write_text(json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8")
    print("saved", OUT)

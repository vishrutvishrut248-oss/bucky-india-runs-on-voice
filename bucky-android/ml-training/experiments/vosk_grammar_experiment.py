"""Plan B for the wake word: use the 42 MB Vosk Hindi model itself as the keyword spotter, with a runtime grammar.

    python3 vosk_grammar_experiment.py        # needs ~/experiments/kws clips, ~/models/vosk, pip install vosk

Vosk's small models accept a grammar at run time: KaldiRecognizer(model, 16000, '["बकी", "इमरजेंसी", "[unk]"]') only
outputs those words (or [unk]). Any name that is in the model's vocabulary (model.vosk_model_find_word) can be a wake word
without training; a name that is not can be refused up front. Same clips and the same questions as kws_experiment.py:
wake / "<name> emergency" / cancel / name-free help calls, and false alarms on everyday speech, near misses, other names.
Cost to remember: this runs the whole 79 MB recogniser (RTF ~0.2 on 2 cores), not a 5 MB spotter, so it should only run
on audio that a cheap voice-activity detector already marked as speech."""
import json
import pathlib
import sys
import time
from collections import defaultdict

import numpy as np
import soundfile as sf

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from kws_names import NAMES  # noqa: E402
from whisper_roundtrip import to_16k  # noqa: E402

HOME = pathlib.Path.home()
CLIPS = HOME / "experiments" / "kws"
OUT = pathlib.Path(__file__).resolve().parents[3] / "docs" / "research" / "data" / "vosk_grammar_experiment.json"
EMERGENCY, CANCEL = "इमरजेंसी", "कैंसल"
HELP = ("बचाओ", "हेल्प", "मदद")
# every preset plus four typed names that are in the vocabulary
NAMES_TESTED = ["Bucky", "Zoro", "Koko", "Chiku", "Tommy", "Rocky", "Sheru", "Dhoni"]


def load_clips():
    clips = []                                       # (voice, stem, pcm16 bytes)
    for folder in sorted(p for p in CLIPS.iterdir() if p.is_dir()):
        for wav in sorted(folder.glob("*.wav")):
            x, rate = sf.read(wav, dtype="float32")
            x = np.concatenate([to_16k(x, rate), np.zeros(8000, dtype=np.float32)])
            clips.append((folder.name, wav.stem, (np.clip(x, -1, 1) * 32767).astype(np.int16).tobytes()))
    return clips


def command(words, name_word) -> bool:
    return name_word in words and EMERGENCY in words[words.index(name_word) + 1:]


if __name__ == "__main__":
    from vosk import KaldiRecognizer, Model, SetLogLevel
    SetLogLevel(-1)
    model = Model(str(HOME / "models" / "vosk" / "vosk-model-small-hi-0.22"))
    clips = load_clips()
    print(len(clips), "clips;", {n: int(model.vosk_model_find_word(NAMES[n])) >= 0 for n in NAMES}, flush=True)
    report = {"in_vocabulary": {n: int(model.vosk_model_find_word(NAMES[n])) >= 0 for n in NAMES}, "rows": {}}
    t_audio = t_cpu = 0.0
    for name in NAMES_TESTED:
        word = NAMES[name]
        rec = KaldiRecognizer(model, 16000, json.dumps([word, EMERGENCY, CANCEL, *HELP, "[unk]"], ensure_ascii=False))
        r = defaultdict(int)
        detail = []
        for voice, stem, pcm in clips:
            t0 = time.perf_counter()
            rec.AcceptWaveform(pcm)
            words = json.loads(rec.FinalResult()).get("text", "").split()
            t_cpu += time.perf_counter() - t0
            t_audio += len(pcm) / 32000
            rec.Reset()
            if stem.startswith("help_"):
                r["n_help"] += 1
                r["help_hit"] += any(w in HELP for w in words)
                continue
            if stem.startswith("name_"):
                owner, phrase = stem[5:].rsplit("_", 1)
                if owner == name:
                    r[f"n_{phrase}"] += 1
                    if phrase == "wake":
                        r["wake_hit"] += word in words
                    elif phrase == "emergency":
                        r["emergency_hit"] += command(words, word)
                        r["emergency_word_hit"] += EMERGENCY in words
                    else:
                        r["cancel_hit"] += CANCEL in words
                    r["confused"] += (phrase == "emergency" and CANCEL in words) or (phrase == "cancel" and EMERGENCY in words)
                elif phrase == "wake":                    # somebody else's name said alone
                    r["n_other"] += 1
                    r["fa_other_wake"] += word in words
                    detail += [f"{voice}:{stem}->{' '.join(words)}"] if word in words else []
                continue
            kind = stem.split("_")[0]                    # talk | near | helpnear
            r[f"n_{kind}"] += 1
            r[f"fa_{kind}_wake"] += word in words
            r[f"fa_{kind}_command"] += command(words, word)
            r[f"fa_{kind}_emergency_word"] += EMERGENCY in words
            r[f"fa_{kind}_help"] += any(w in HELP for w in words)
            if word in words or any(w in HELP for w in words):
                detail.append(f"{voice}:{stem}->{' '.join(words)}")
        report["rows"][name] = {**r, "fa_detail": detail}
        print(f"{name:6} wake {r['wake_hit']}/{r['n_wake']}  name+emergency {r['emergency_hit']}/{r['n_emergency']}"
              f" (word alone {r['emergency_word_hit']})  cancel {r['cancel_hit']}/{r['n_cancel']}  help calls {r['help_hit']}/{r['n_help']}"
              f"  confused {r['confused']} | false: wake on talk {r['fa_talk_wake']}/{r['n_talk']}, near-miss {r['fa_near_wake']}/{r['n_near']},"
              f" other names {r['fa_other_wake']}/{r['n_other']}; help words on talk {r['fa_talk_help']}, near {r['fa_near_help']},"
              f" helpnear {r['fa_helpnear_help']}/{r['n_helpnear']}; accepted commands on negatives {r['fa_talk_command'] + r['fa_near_command']}", flush=True)
    report["rtf"] = t_cpu / t_audio
    print(f"RTF {report['rtf']:.2f}")
    OUT.write_text(json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8")
    print("saved", OUT)

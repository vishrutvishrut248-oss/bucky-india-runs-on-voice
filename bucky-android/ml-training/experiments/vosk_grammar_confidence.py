"""Vosk grammar spotting fires too easily on ordinary speech (see vosk_grammar_experiment.py). Does the per-word
confidence Vosk reports separate real help calls from false hits?

    python3 vosk_grammar_confidence.py       # same clips; one grammar (name Bucky), thresholds swept on the word confidence"""
import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from vosk_grammar_experiment import CANCEL, CLIPS, EMERGENCY, HELP, HOME, NAMES, load_clips  # noqa: E402

OUT = pathlib.Path(__file__).resolve().parents[3] / "docs" / "research" / "data" / "vosk_grammar_confidence.json"
THRESHOLDS = [0.0, 0.5, 0.7, 0.8, 0.9, 0.95, 0.99]


def run(name: str):
    from vosk import KaldiRecognizer, Model, SetLogLevel
    SetLogLevel(-1)
    model = Model(str(HOME / "models" / "vosk" / "vosk-model-small-hi-0.22"))
    word = NAMES[name]
    rec = KaldiRecognizer(model, 16000, json.dumps([word, EMERGENCY, CANCEL, *HELP, "[unk]"], ensure_ascii=False))
    rec.SetWords(True)
    rows = []
    for voice, stem, pcm in load_clips():
        rec.AcceptWaveform(pcm)
        words = json.loads(rec.FinalResult()).get("result", [])
        rec.Reset()
        rows.append({"voice": voice, "stem": stem, "words": [(w["word"], round(w.get("conf", 0), 3)) for w in words]})
    return word, rows


def best(rows, targets, t):
    return max((c for w, c in rows if w in targets), default=0) >= t


if __name__ == "__main__":
    report = {}
    for name in ("Bucky", "Koko"):
        word, rows = run(name)
        pos = [r for r in rows if r["stem"].startswith("help_")]
        neg = [r for r in rows if not r["stem"].startswith(("help_", "name_"))]                  # talk, near, helpnear
        names_other = [r for r in rows if r["stem"].startswith("name_") and not r["stem"].startswith(f"name_{name}_")]
        wake_pos = [r for r in rows if r["stem"] == f"name_{name}_wake"]
        wake_neg = neg + [r for r in names_other if r["stem"].endswith("_wake")]
        print(f"\n{name} ({word}): word confidence threshold -> help calls kept / false help hits, wake kept / false wake hits")
        report[name] = []
        for t in THRESHOLDS:
            h = sum(best(r["words"], HELP, t) for r in pos)
            fh = sum(best(r["words"], HELP, t) for r in neg)
            w = sum(best(r["words"], {word}, t) for r in wake_pos)
            fw = sum(best(r["words"], {word}, t) for r in wake_neg)
            print(f"  conf >= {t:<4}  help {h:>2}/{len(pos)}  false {fh:>2}/{len(neg)}   |   wake {w}/{len(wake_pos)}  false {fw:>2}/{len(wake_neg)}")
            report[name].append({"threshold": t, "help_hit": h, "n_help": len(pos), "help_false": fh, "n_neg": len(neg),
                                 "wake_hit": w, "n_wake": len(wake_pos), "wake_false": fw, "n_wake_neg": len(wake_neg)})
        report[name + "_rows"] = rows
    OUT.write_text(json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8")
    print("saved", OUT)

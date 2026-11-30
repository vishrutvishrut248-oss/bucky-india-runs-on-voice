"""Scores BuckyOfflineIntentEngine on the held-out set and prints accuracy, per-class recall and the confusion matrix.

    python3 bucky-android/ml-training/evaluate.py            # report
    python3 bucky-android/ml-training/evaluate.py --errors   # also list every wrong prediction
    python3 bucky-android/ml-training/evaluate.py --blind    # eval_blind.py: score it ONCE per model version, never tune on it
"""
import argparse
import sys
from collections import Counter, defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import eval_blind                                             # noqa: E402
import eval_blind_en                                          # noqa: E402
import eval_data                                              # noqa: E402
import eval_data_en                                           # noqa: E402
import eval_hinglish                                          # noqa: E402
import eval_stress                                            # noqa: E402

DEV_SETS = {**eval_data.SETS, **eval_data_en.SETS, "hinglish": eval_hinglish.DEV}
BLIND_SETS = {**eval_blind.SETS, **eval_blind_en.SETS, "hinglish": eval_hinglish.BLIND}
from intent_engine import BuckyOfflineIntentEngine            # noqa: E402

LABELS = ["EMERGENCY_ALERT", "CASUAL_DOST_CHAT", "REEL_REACTION"]
SHORT = {"EMERGENCY_ALERT": "emerg", "CASUAL_DOST_CHAT": "chat", "REEL_REACTION": "reel"}


def score(engine, rows):
    confusion = defaultdict(Counter)
    wrong = []
    for text, gold in rows:
        got = engine.predict(text)["intent"]
        confusion[gold][got] += 1
        if got != gold:
            wrong.append((text, gold, got))
    correct = sum(confusion[g][g] for g in confusion)
    return correct, len(rows), confusion, wrong


def report(engine, show_errors=False, out=print, sets=None):
    sets = sets or DEV_SETS
    results = {}
    for name, rows in sets.items():
        correct, n, confusion, wrong = score(engine, rows)
        results[name] = (correct, n, confusion, wrong)
        out(f"\n{name}: {correct}/{n} = {100 * correct / n:.1f}%")
        out("          " + "".join(f"{SHORT[l]:>7}" for l in LABELS) + "   recall")
        for gold in LABELS:
            total = sum(confusion[gold].values())
            if not total:
                continue
            row = "".join(f"{confusion[gold][l]:>7}" for l in LABELS)
            out(f"  {SHORT[gold]:<7} {row}   {100 * confusion[gold][gold] / total:5.1f}%")
        if show_errors:
            for text, gold, got in wrong:
                out(f"    ✗ {text!r}: wanted {SHORT[gold]}, got {SHORT[got]}")
    main = [r for k, r in results.items() if k != "tricky"]
    c = sum(r[0] for r in main)
    n = sum(r[1] for r in main)
    out(f"\ncommands (all scripts): {c}/{n} = {100 * c / n:.1f}%   |   majority-class baseline: {100 * max(Counter(g for k in sets if k != 'tricky' for _, g in sets[k]).values()) / n:.1f}%")
    return results


def requests_report(engine, out=print):
    import eval_requests
    for name in ("DEV", "BLIND"):
        rows = getattr(eval_requests, name)
        alarms = sum(engine.predict(t)["intent"] == "EMERGENCY_ALERT" for t in rows)
        out(f"ordinary polite/hurried requests ({name.lower()}), false sirens: {alarms}/{len(rows)}")


def stress_report(engine, out=print):
    caught = sum(engine.predict(t)["intent"] == "EMERGENCY_ALERT" for t in eval_stress.LONG_EMERGENCIES)
    jokes = eval_stress.JOKES_THAT_CONTAIN_HELP_WORDS
    alarmed = sum(engine.predict(t)["intent"] == "EMERGENCY_ALERT" for t in jokes)
    out(f"\nstress, long unseen emergencies: caught {caught}/{len(eval_stress.LONG_EMERGENCIES)}"
        f"   |   everyday sentences with a help word that also alarm (known price): {alarmed}/{len(jokes)}")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--errors", action="store_true")
    ap.add_argument("--blind", action="store_true")
    args = ap.parse_args()
    eng = BuckyOfflineIntentEngine("Bucky")
    eng.train()
    report(eng, show_errors=args.errors, sets=BLIND_SETS if args.blind else None)
    if not args.blind:
        stress_report(eng)
    requests_report(eng)

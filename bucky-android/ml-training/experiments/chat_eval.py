"""Runs every candidate brain through the same ENGLISH prompts, using the production code path (the harness: persona prompt, llama-server,
sentence streaming), and reports speed plus mechanical checks. Replies are saved so they can be READ: no automatic
score says whether a friend is warm. (The Hinglish, Hindi and English set is `python -m harness.evals.run_brain`.)

    python3 chat_eval.py qwen2b qwen08          # tiers from harness/models/tiers.py (models in ~/models/llm)
    python3 chat_eval.py --all                  # everything that is downloaded
Results: docs/research/data/chat_eval_<tier>.json   (stop the demo server first on a 4 GB machine)"""
import json
import pathlib
import statistics
import sys
import time

ROOT = pathlib.Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from harness import Harness, Profile                         # noqa: E402
from harness.models.local import LocalProvider               # noqa: E402
from harness.models.tiers import CANDIDATES                  # noqa: E402
from chat_prompts import PROMPTS, grade                      # noqa: E402

OUT = ROOT / "docs" / "research" / "data"


def run_tier(tier, prompts=PROMPTS):
    local = LocalProvider(tiers=(tier,))
    if not local.tier_available(tier):
        print(f"{tier.id}: model file missing", flush=True)
        return None
    harness = Harness(local=local, profile=Profile(distill_every=0))            # no intent engine, no memory: the model answers everything that is not a skill
    t0 = time.time()
    list(harness.run({"messages": [{"role": "user", "content": "hi"}], "tier": tier.id, "max_tokens": 8, "prefs": {"lang": "english"}}))      # load + warm up
    load_s = time.time() - t0
    rows = []
    for item in prompts:
        history = [{"role": r, "content": c} for r, c in item["turns"]]
        sentences, done, error = [], {}, None
        for ev in harness.run({"messages": history, "tier": tier.id, "name": "Bucky", "max_tokens": 200, "prefs": {"lang": "english"}}):
            if "sentence" in ev:
                sentences.append(ev["sentence"])
            elif ev.get("done"):
                done = ev
            elif "error" in ev:
                error = ev
        reply = " ".join(sentences)
        checks = grade(item, reply, len(sentences), done.get("finish"))
        rows.append({"cat": item["cat"], "q": item["turns"][-1][1], "reply": reply, "error": error, "checks": checks,
                     "first_ms": done.get("first_ms"), "ms": done.get("ms"), "tps": done.get("tps"), "tokens": done.get("tokens")})
        flag = "" if all(checks.values()) else "  <-- " + ",".join(k for k, v in checks.items() if not v)
        print(f"[{tier.id}] {item['cat']:9} {item['turns'][-1][1][:44]:44} -> {reply[:110]}{flag}", flush=True)
    rss_mb = None                                           # resident memory of the model server after the whole run (what the phone must have free)
    try:
        for line in pathlib.Path(f"/proc/{local._backend._proc.pid}/status").read_text().splitlines():
            if line.startswith("VmRSS:"):
                rss_mb = int(line.split()[1]) // 1024
    except (OSError, AttributeError):
        pass
    local.stop()
    return {"tier": tier.id, "model": tier.file, "size_mb": tier.size_mb, "load_s": round(load_s, 1), "rss_mb": rss_mb, "rows": rows}


def summarize(result):
    rows = result["rows"]
    by_check = {}
    for r in rows:
        for k, v in r["checks"].items():
            by_check.setdefault(k, []).append(v)
    med = lambda key: statistics.median([r[key] for r in rows if r[key]]) if any(r[key] for r in rows) else None   # noqa: E731
    return {"tier": result["tier"], "size_mb": result["size_mb"], "load_s": result["load_s"], "rss_mb": result.get("rss_mb"), "n": len(rows),
            **{k: f"{sum(v)}/{len(v)}" for k, v in by_check.items()},
            "median_first_sentence_ms": med("first_ms"), "median_total_ms": med("ms"), "median_tps": med("tps"),
            "all_checks_passed": sum(all(r["checks"].values()) for r in rows)}


if __name__ == "__main__":
    wanted = [a for a in sys.argv[1:] if not a.startswith("--")]
    tiers = [t for t in CANDIDATES if "--all" in sys.argv or t.id in wanted]
    OUT.mkdir(parents=True, exist_ok=True)
    for t in tiers:
        result = run_tier(t)
        if result:
            (OUT / f"chat_eval_{t.id}.json").write_text(json.dumps({**result, "summary": summarize(result)}, ensure_ascii=False, indent=1), encoding="utf-8")
            print("SUMMARY", json.dumps(summarize(result)), flush=True)

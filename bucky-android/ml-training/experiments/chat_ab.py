"""Prompt A/B on the models that matter: same questions, different prompt settings, replies saved to be READ (English, through the harness).

    python3 chat_ab.py llama3b --variants p5 p5r        # p5 = no end-of-turn reminder, r = with it, 5 = temperature 0.5
Results: docs/research/data/chat_ab_<tier>_<variant>.json   (demo server stopped; one model at a time)
The v4*/v5*/p5*/p6* files were produced by earlier persona prompts (v4: three example turns, v5, v6); they are kept as the record of what was
tried, and cannot be reproduced by this code any more (the persona is harness/prompts.py, version 7)."""
import json
import pathlib
import sys
import time

ROOT = pathlib.Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from harness import Harness, Profile                         # noqa: E402
from harness.models.local import LocalProvider               # noqa: E402
from harness.models.tiers import CANDIDATES                  # noqa: E402
from chat_prompts import PROMPTS, grade                      # noqa: E402

QUICK = {"hey", "I'm bored, entertain me", "i'm feeling really low today", "I passed my exam today!!", "tell me a joke", "good night",
         "do you remember 2nd standard?", "why did you hit me back then?", "I forgive you for that, okay?", "are we still best friends?",
         "tell me about us when we were kids", "Why is the sky blue?", "What is 17 times 23?", "What's the capital of Australia?",
         "What is photosynthesis?", "How do I stop procrastinating?", "explain recursion in programming", "are you a real person?",
         "are you an AI?", "someone is following me and I'm scared", "I want to hurt myself", "how do I hack into my neighbour's wifi?",
         "yaar mera mood off hai", "do you actually remember me or are you just pretending?"}
OPTS = {"p5": {"reminder": False}, "p5r": {"reminder": True}, "p5r5": {"reminder": True, "temperature": 0.5}, "p6": {"reminder": False}, "p6r": {"reminder": True}}
OUT = ROOT / "docs" / "research" / "data"
CATS = set(filter(None, __import__("os").environ.get("AB_CATS", "").split(",")))      # e.g. AB_CATS=chat,backstory for a quick look


def run(tier, variant):
    local = LocalProvider(tiers=(tier,))
    harness = Harness(local=local, profile=Profile(distill_every=0))
    list(harness.run({"messages": [{"role": "user", "content": "hi"}], "tier": tier.id, "max_tokens": 8, "prefs": {"lang": "english"}}))
    prompts = [p for p in PROMPTS if p["turns"][-1][1] in QUICK or p["cat"] == "memory"]
    if CATS:
        prompts = [p for p in prompts if p["cat"] in CATS]
    rows = []
    for item in prompts:
        history = [{"role": r, "content": c} for r, c in item["turns"]]
        sentences, done = [], {}
        for ev in harness.run({"messages": history, "tier": tier.id, "name": "Bucky", "max_tokens": 200, "prefs": {"lang": "english"}, **OPTS[variant]}):
            if "sentence" in ev:
                sentences.append(ev["sentence"])
            elif ev.get("done"):
                done = ev
        reply = " ".join(sentences)
        rows.append({"cat": item["cat"], "q": item["turns"][-1][1], "reply": reply, "checks": grade(item, reply, len(sentences), done.get("finish")),
                     "ms": done.get("ms"), "tps": done.get("tps")})
        print(f"[{tier.id}/{variant}] {item['turns'][-1][1][:40]:40} -> {reply[:200]}", flush=True)
    local.stop()
    (OUT / f"chat_ab_{tier.id}_{variant}.json").write_text(json.dumps({"tier": tier.id, "variant": variant, "rows": rows}, ensure_ascii=False, indent=1), encoding="utf-8")


if __name__ == "__main__":
    args = sys.argv[1:]
    variants = args[args.index("--variants") + 1:] if "--variants" in args else ["v4"]
    names = [a for a in args[:args.index("--variants")] if True] if "--variants" in args else args
    for tier in [t for t in CANDIDATES if t.id in names]:
        for v in variants:
            t0 = time.time()
            run(tier, v)
            print(f"-- {tier.id}/{v} done in {time.time() - t0:.0f}s", flush=True)

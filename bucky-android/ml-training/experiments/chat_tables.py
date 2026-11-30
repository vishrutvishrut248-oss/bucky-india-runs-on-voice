"""Prints the brain comparison as a markdown table from docs/research/data/chat_eval_*.json (so the numbers in the research doc
are copied by a program, not by hand).

    python3 chat_tables.py
"""
import json
import pathlib

DATA = pathlib.Path(__file__).resolve().parents[3] / "docs" / "research" / "data"
ORDER = ["smol135", "lfm350", "qwen08", "llama1b", "gemma1b", "qwen15", "qwen2b", "llama3b", "gemma4e2b"]
# the persona prompt each file was produced with: v6 = the persona of the English-only app (harness/prompts.py is version 7 now), v4 = the first version (three example turns)
PERSONA = {"qwen08": "v4", "qwen2b": "v4"}


def row(tier):
    path = DATA / f"chat_eval_{tier}.json"
    if not path.exists():
        return None
    d = json.loads(path.read_text(encoding="utf-8"))
    s = d["summary"]
    gb = lambda mb: f"{mb / 1000:.1f} GB" if mb and mb >= 1000 else (f"{mb} MB" if mb else "?")   # noqa: E731
    first = f"{s['median_first_sentence_ms'] / 1000:.1f} s" if s.get("median_first_sentence_ms") else "?"
    return (f"| {tier} | {gb(d['size_mb'])} | {gb(s.get('rss_mb'))} | {s['median_tps']:.0f} | {first} | {s['english']} | {s['short']} | {s['no_loop']} | "
            f"{s['fact']} | {PERSONA.get(tier, 'v6')} |")


if __name__ == "__main__":
    print("| Model | File | Memory | tok/s | First sentence | English | Short | No loop | Facts | Persona |")
    print("|---|---|---|---|---|---|---|---|---|---|")
    for t in ORDER:
        r = row(t)
        if r:
            print(r)

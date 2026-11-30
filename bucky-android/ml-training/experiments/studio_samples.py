"""Writes the same two lines as piper_samples.py for every studio voice the simulator offers, so all voices can be
compared by ear in one folder.   python3 studio_samples.py  (demo server on :8080)  ->  docs/research/audio/<voice>_<line>.wav"""
import json
import pathlib
import sys
import urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from make_test_speech import BASE, synth      # noqa: E402
from piper_samples import LINES, OUT          # noqa: E402

if __name__ == "__main__":
    voices = json.load(urllib.request.urlopen(f"{BASE}/api/voices"))["voices"]
    OUT.mkdir(parents=True, exist_ok=True)
    for v in voices:
        if not v["available"]:
            continue
        name = v["id"].replace(":", "_")
        for key, text in LINES.items():
            (OUT / f"{name}_{key}.wav").write_bytes(synth(text, v["id"]))
        print(v["id"], v["gender"], flush=True)

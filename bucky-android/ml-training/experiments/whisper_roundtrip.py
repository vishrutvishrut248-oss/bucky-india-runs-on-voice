"""Speech -> Whisper -> intent engine: how much of the text-level accuracy survives a real speech model?

    python3 whisper_roundtrip.py transcribe      # slow: runs Whisper over ~/experiments/speech, saves transcripts
    python3 whisper_roundtrip.py vosk            # adds the 42 MB Vosk Hindi model (Kaldi) to the same transcript file
    python3 whisper_roundtrip.py score           # fast: scores the saved transcripts with the CURRENT engine

Run `transcribe` with the demo server stopped (two processes with models do not fit in 4 GB).
Inputs are synthetic voices (make_test_speech.py) with synthetic white noise, so this measures the speech-model step
on clean-ish speech, not on real people in real rooms. Whisper tiny/base are the int8 sherpa-onnx builds."""
import argparse
import json
import pathlib
import sys
import time
from collections import defaultdict

import numpy as np
import soundfile as sf

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent))
from intent_engine import BuckyOfflineIntentEngine, clean_devanagari  # noqa: E402

HOME = pathlib.Path.home()
MODELS = HOME / "models" / "sherpa"
SPEECH = HOME / "experiments" / "speech"
DOCS = pathlib.Path(__file__).resolve().parents[3] / "docs" / "research" / "data"
RESULT = DOCS / "whisper_roundtrip.json"
SNRS_FOR_BLIND = [None, 15, 5]          # dB; None = clean
MAX_TOKENS_PER_SECOND = 25              # sherpa-onnx default is 6, which cuts Hindi off (Devanagari costs many Whisper tokens)
# (model, forced language). 'auto' lets Whisper detect the language itself.
CONFIGS = [("tiny", "hi"), ("base", "hi"), ("base", "auto")]
AUTO_ONLY_ON = ("prakriti_Rasa_F",)      # the auto-detect run is a spot check, not the full grid


def recognizer(model: str, lang: str):
    import sherpa_onnx
    folder = MODELS / f"sherpa-onnx-whisper-{model}"
    return sherpa_onnx.OfflineRecognizer.from_whisper(
        encoder=str(folder / f"{model}-encoder.int8.onnx"), decoder=str(folder / f"{model}-decoder.int8.onnx"),
        tokens=str(folder / f"{model}-tokens.txt"), language="" if lang == "auto" else lang, task="transcribe",
        num_threads=2, decoding_method="greedy_search")


def decode(rec, samples, rate, tokens_per_second=MAX_TOKENS_PER_SECOND):
    stream = rec.create_stream()
    stream.set_option("max_tokens_per_second", str(tokens_per_second))
    stream.accept_waveform(rate, samples)
    rec.decode_stream(stream)
    return stream.result.text.strip()


def truncation_probe():
    """How many Hindi transcripts does the default token limit cut short? (Whisper tiny, 24 blind sentences, one voice)"""
    rec = recognizer("tiny", "hi")
    cut, chars_default, chars_raised = 0, 0, 0
    wavs = sorted((SPEECH / "prakriti_Rasa_F").glob("blind_*.wav"))
    for wav in wavs:
        x, rate = sf.read(wav, dtype="float32")
        short, full = decode(rec, x, rate, 6), decode(rec, x, rate)
        cut += len(short) < len(full)
        chars_default += len(short)
        chars_raised += len(full)
    return {"model": "tiny", "clips": len(wavs), "cut_short_at_default_6": cut,
            "chars_default": chars_default, "chars_raised": chars_raised}


def add_noise(x: np.ndarray, snr_db: float, seed: int) -> np.ndarray:
    rms = float(np.sqrt(np.mean(x ** 2))) or 1e-4
    noise = np.random.default_rng(seed).normal(0.0, rms / (10 ** (snr_db / 20)), x.shape).astype(np.float32)
    return np.clip(x + noise, -1.0, 1.0)


def transcribe():
    index = json.loads((SPEECH / "index.json").read_text(encoding="utf-8"))
    rows = []
    for model, lang in CONFIGS:
        rec = recognizer(model, lang)
        for folder in sorted(p for p in SPEECH.iterdir() if p.is_dir()):
            if lang == "auto" and folder.name not in AUTO_ONLY_ON:
                continue
            for wav in sorted(folder.glob("*.wav")):
                subset, n = wav.stem.split("_")
                if lang == "auto" and subset != "blind":
                    continue
                samples, rate = sf.read(wav, dtype="float32")
                for snr in (SNRS_FOR_BLIND if subset == "blind" else [None]):
                    x = samples if snr is None else add_noise(samples, snr, seed=int(n))
                    t0 = time.perf_counter()
                    text = decode(rec, x, rate)
                    rows.append({"model": model, "lang": lang, "voice": folder.name, "set": subset, "idx": int(n), "snr": snr,
                                 "text": text, "sec": time.perf_counter() - t0, "audio_sec": len(samples) / rate})
            print(f"{model}/{lang}: {folder.name} done ({len(rows)} transcripts)", flush=True)
    probe = truncation_probe()
    print("truncation probe:", probe, flush=True)
    DOCS.mkdir(parents=True, exist_ok=True)
    RESULT.write_text(json.dumps({"index": index, "rows": rows, "truncation": probe}, ensure_ascii=False, indent=1), encoding="utf-8")
    print("saved", RESULT)


def to_16k(x: np.ndarray, rate: int) -> np.ndarray:
    """Low-pass below the new Nyquist, then linear interpolation. Plenty for speech recognition."""
    if rate == 16000:
        return x
    cutoff, taps = 7600 / rate, 129
    t = np.arange(taps) - (taps - 1) / 2
    h = np.sinc(2 * cutoff * t) * 2 * cutoff * np.hamming(taps)
    y = np.convolve(x, h / h.sum(), mode="same")
    return np.interp(np.arange(0, len(y) - 1, rate / 16000), np.arange(len(y)), y).astype(np.float32)


def transcribe_vosk():
    from vosk import KaldiRecognizer, Model, SetLogLevel
    SetLogLevel(-1)
    model = Model(str(HOME / "models" / "vosk" / "vosk-model-small-hi-0.22"))
    data = json.loads(RESULT.read_text(encoding="utf-8"))
    rows = [r for r in data["rows"] if r["model"] != "vosk"]
    for folder in sorted(p for p in SPEECH.iterdir() if p.is_dir()):
        for wav in sorted(folder.glob("*.wav")):
            subset, n = wav.stem.split("_")
            samples, rate = sf.read(wav, dtype="float32")
            for snr in (SNRS_FOR_BLIND if subset == "blind" else [None]):
                x = samples if snr is None else add_noise(samples, snr, seed=int(n))
                pcm = (np.clip(to_16k(x, rate), -1, 1) * 32767).astype(np.int16).tobytes()
                t0 = time.perf_counter()
                rec = KaldiRecognizer(model, 16000)
                rec.AcceptWaveform(pcm)
                text = json.loads(rec.FinalResult()).get("text", "").strip()
                rows.append({"model": "vosk", "lang": "hi", "voice": folder.name, "set": subset, "idx": int(n), "snr": snr,
                             "text": text, "sec": time.perf_counter() - t0, "audio_sec": len(samples) / rate})
        print(f"vosk: {folder.name} done", flush=True)
    data["rows"] = rows
    RESULT.write_text(json.dumps(data, ensure_ascii=False, indent=1), encoding="utf-8")
    print("saved", RESULT)


def letters(text: str) -> str:
    text = clean_devanagari(text.lower())
    return "".join(c for c in text if c.isalnum() or "ऀ" <= c <= "ॿ")


def cer(ref: str, hyp: str) -> float:
    a, b = letters(ref), letters(hyp)
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb)))
        prev = cur
    return prev[-1] / max(1, len(a))


def latin_share(text: str) -> float:
    dev = sum("ऀ" <= c <= "ॿ" for c in text)
    lat = sum(c.isascii() and c.isalpha() for c in text)
    return lat / max(1, dev + lat)


def score(show_wrong: bool = False, show_wake: bool = False):
    data = json.loads(RESULT.read_text(encoding="utf-8"))
    engine = BuckyOfflineIntentEngine("Bucky")
    engine.train()
    groups = defaultdict(list)
    for r in data["rows"]:
        ref = data["index"][r["set"]][r["idx"]]
        pred = engine.predict(r["text"])
        norm = engine._normalize_text(r["text"]).split()
        groups[(r["model"], r["lang"], r["set"], r["snr"])].append({
            "ok": pred["intent"] == ref["gold"], "gold": ref["gold"], "pred": pred["intent"], "cer": cer(ref["text"], r["text"]),
            "latin": latin_share(r["text"]), "wake": "__wake__" in norm, "sec": r["sec"], "audio": r["audio_sec"],
            "ref": ref["text"], "hyp": r["text"], "voice": r["voice"]})
    print(f"{'model/lang':<11}{'set':<7}{'noise':<9}{'n':>4}  {'intent acc':>10}  {'emerg recall':>12}  {'CER':>6}  {'latin':>6}  {'name ok':>8}  {'RTF':>5}")
    for key in sorted(groups, key=lambda k: (k[0], k[1], k[2], -(k[3] if k[3] is not None else 99))):
        g = groups[key]
        emer = [x for x in g if x["gold"] == "EMERGENCY_ALERT"]
        model, lang, subset, snr = key
        print(f"{model + '/' + lang:<11}{subset:<7}{('clean' if snr is None else f'{snr} dB'):<9}{len(g):>4}  "
              f"{100 * np.mean([x['ok'] for x in g]):>9.1f}%  {100 * np.mean([x['pred'] == x['gold'] for x in emer]):>11.1f}%  "
              f"{100 * np.mean([x['cer'] for x in g]):>5.1f}%  {100 * np.mean([x['latin'] for x in g]):>5.1f}%  "
              f"{100 * np.mean([x['wake'] for x in g]):>7.1f}%  {sum(x['sec'] for x in g) / sum(x['audio'] for x in g):>5.2f}")
        if show_wrong:
            for x in g:
                if not x["ok"]:
                    print(f"      ✗ [{x['voice']}] want {x['gold'][:4]} got {x['pred'][:4]}: {x['hyp']}    (said: {x['ref']})")
    if show_wake:
        words = defaultdict(int)
        for key, g in groups.items():
            if key[2] == "dev" and key[1] == "hi":
                for x in g:
                    first = x["hyp"].split()[0] if x["hyp"].split() else ""
                    if "बकी" in x["ref"].split()[:1]:
                        words[first] += 1
        print("\nhow the DEV sentences that start with 'बकी' begin in the transcripts:", dict(words))


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("mode", choices=["transcribe", "vosk", "score"])
    ap.add_argument("--wrong", action="store_true")
    ap.add_argument("--wake", action="store_true")
    args = ap.parse_args()
    {"transcribe": transcribe, "vosk": transcribe_vosk}.get(args.mode, lambda: score(args.wrong, args.wake))()

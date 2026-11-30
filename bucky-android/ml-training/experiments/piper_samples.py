"""Speaks the same two lines with the Android-sized Piper Hindi voices (sherpa-onnx, int8, ~21 MB each) so they can be
compared by ear with the studio voices the simulator uses.   python3 piper_samples.py  ->  docs/research/audio/piper_*.wav"""
import pathlib
import sys
import time

import numpy as np
import soundfile as sf

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[3] / "simulator"))
from voice.audio import normalize     # noqa: E402  (same loudness as the studio voices, so the comparison is fair)

HOME = pathlib.Path.home()
OUT = pathlib.Path(__file__).resolve().parents[3] / "docs" / "research" / "audio"
LINES = {
    "hello": "नमस्ते! मैं आपका दोस्त हूँ। मेरी आवाज़ कैसी लग रही है?",
    "sos": "घबराओ मत, मैं यहीं हूँ। पाँच सेकंड में तुम्हारे सर्कल को बता दूँगा, रोकना हो तो बोल दो।",
}
VOICES = {"priyamvada": "female", "pratham": "male"}

if __name__ == "__main__":
    import sherpa_onnx
    OUT.mkdir(parents=True, exist_ok=True)
    for voice, gender in VOICES.items():
        folder = HOME / "models" / "piper" / f"vits-piper-hi_IN-{voice}-medium-int8"
        config = sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
            vits=sherpa_onnx.OfflineTtsVitsModelConfig(model=str(folder / f"hi_IN-{voice}-medium.onnx"), lexicon="",
                                                       tokens=str(folder / "tokens.txt"), data_dir=str(folder / "espeak-ng-data")),
            num_threads=2))
        tts = sherpa_onnx.OfflineTts(config)
        for key, text in LINES.items():
            t0 = time.perf_counter()
            audio = tts.generate(text, sid=0, speed=1.0)
            took = time.perf_counter() - t0
            seconds = len(audio.samples) / audio.sample_rate
            sf.write(OUT / f"piper_{voice}_{key}.wav", normalize(np.asarray(audio.samples), audio.sample_rate), audio.sample_rate)
            print(f"{voice} {key}: {seconds:.1f} s of audio in {took:.1f} s (RTF {took / seconds:.2f}), {audio.sample_rate} Hz", flush=True)

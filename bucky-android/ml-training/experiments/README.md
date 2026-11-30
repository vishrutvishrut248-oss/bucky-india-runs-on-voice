# Experiments behind docs/research/2026-11-26-open-questions.md

Everything the research document claims was produced by one of these scripts. Raw numbers are in `docs/research/data/`.
All speech is synthetic (the demo server's voices) and all noise is synthetic white noise; read the caveats in the document.

## Setup
```
pip install -r simulator/voice/requirements.txt          # the demo server's voices (also needs: sudo apt install espeak-ng)
pip install sherpa-onnx soundfile numpy vosk g2p_en sentencepiece pypinyin onnxruntime pillow
bash bucky-android/ml-training/experiments/fetch_models.sh
python3 simulator/voice/download_models.py               # Prakriti + Kokoro for the test voices
PORT=8080 python3 simulator/server.py &                  # needed only to generate the clips
python3 bucky-android/ml-training/experiments/make_test_speech.py     # ~/experiments/speech (Devanagari test sentences, 4 voices)
python3 bucky-android/ml-training/experiments/make_kws_speech.py      # ~/experiments/kws (names, help calls, negatives)
```
**Stop the demo server before the model-heavy runs below:** the box this was built on has 4 GB and two model processes at once get one of them killed.

| Script | Question |
|---|---|
| `whisper_roundtrip.py transcribe` / `vosk` / `score` | speech to text to intent: which script, how accurate, with noise |
| `kws_experiment.py` | can the 5 MB spotter hear typed names, "emergency", "cancel", "bachao"? |
| `vosk_grammar_experiment.py`, `vosk_grammar_confidence.py` | same questions with the Vosk model and a run-time grammar |
| `reel_content_probe.py` | can a 3.7 MB image model tell what a reel shows? |
| `piper_samples.py`, `studio_samples.py` | the listening kit in `docs/research/audio/` (Piper needs sherpa-onnx 1.10.46; 2.0.3 fails on it) |
| `../evaluate.py [--blind]` | intent accuracy; **score the blind set once per model version and never tune on it** |

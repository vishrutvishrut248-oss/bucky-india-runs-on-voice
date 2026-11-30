#!/bin/bash
# Downloads the models the experiments use into $BUCKY_MODELS (default ~/models). Safe to re-run; skips what is there.
#   ~0.7 GB in total: Whisper tiny + base, wake-word model, VAD, Vosk Hindi, MobileNetV2, two Piper voices.
set -e
M="${BUCKY_MODELS:-$HOME/models}"
G=https://github.com/k2-fsa/sherpa-onnx/releases/download
mkdir -p "$M/sherpa" "$M/vosk" "$M/vision" "$M/piper"

get() {   # url, destination file
  [ -f "$2" ] || curl -sL --fail -o "$2" "$1" || { echo "FAILED $1"; exit 1; }
}
unpack() {   # folder, tarball
  [ -d "$1" ] || { tar -xjf "$2" -C "$(dirname "$2")" && rm "$2"; }
}

cd "$M/sherpa"
for f in asr-models/sherpa-onnx-whisper-tiny asr-models/sherpa-onnx-whisper-base kws-models/sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20; do
  n=$(basename "$f"); [ -d "$n" ] || { get "$G/$f.tar.bz2" "$n.tar.bz2"; unpack "$n" "$n.tar.bz2"; }
done
get "$G/asr-models/silero_vad.onnx" silero_vad.onnx

cd "$M/vosk"
[ -d vosk-model-small-hi-0.22 ] || { get https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip hi.zip; unzip -q hi.zip && rm hi.zip; }

cd "$M/vision"
get https://media.githubusercontent.com/media/onnx/models/main/validated/vision/classification/mobilenet/model/mobilenetv2-12-int8.onnx mobilenetv2-12-int8.onnx
get https://raw.githubusercontent.com/onnx/models/main/validated/vision/classification/synset.txt synset.txt

cd "$M/piper"
for v in priyamvada pratham; do
  n=vits-piper-hi_IN-$v-medium-int8; [ -d "$n" ] || { get "$G/tts-models/$n.tar.bz2" "$n.tar.bz2"; unpack "$n" "$n.tar.bz2"; }
done
echo "models ready in $M"

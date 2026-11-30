"""Can a tiny on-device image classifier tell what a reel is about? (plan B for reading the screen: screenshot -> classifier)

    python3 reel_content_probe.py        # needs ~/models/vision/mobilenetv2-12-int8.onnx + synset.txt (ONNX model zoo)

Runs MobileNetV2 int8 (3.7 MB, ImageNet-1k) on the five stock photos the simulator shows as reels and maps the top-5
ImageNet classes to the reaction categories Bucky has lines for. It is a plausibility check on clean photos,
NOT a test on real Instagram frames (captions, stickers, UI chrome, filters, text-only reels)."""
import pathlib
import time

import numpy as np
import onnxruntime as ort
from PIL import Image

HOME = pathlib.Path.home()
MODEL = HOME / "models" / "vision" / "mobilenetv2-12-int8.onnx"
LABELS = [line.split(" ", 1)[1].split(",")[0].strip() for line in (HOME / "models" / "vision" / "synset.txt").read_text().splitlines()]
PHOTOS = pathlib.Path(__file__).resolve().parents[3] / "simulator" / "src" / "photos"
EXPECT = {"lion": "animal", "noodles": "food", "dumbbells": "gym", "chai": "food", "sunrise": "scenery"}
FOOD = ("carbonara", "pizza", "plate", "soup bowl", "espresso", "cup", "coffee mug", "teapot", "wok", "frying pan", "burrito",
        "cheeseburger", "hotdog", "ice cream", "bagel", "pretzel", "spaghetti", "consomme", "hot pot", "trifle", "guacamole",
        "menu", "dough", "red wine", "eggnog", "chocolate sauce", "potpie", "meat loaf", "mixing bowl", "cocktail shaker", "pot")
GYM = ("dumbbell", "barbell", "horizontal bar", "parallel bars", "punching bag", "balance beam", "weight", "gym")
SCENERY = ("seashore", "lakeside", "valley", "alp", "volcano", "cliff", "promontory", "sandbar", "coral reef", "geyser", "sunglass")


def category(index: int) -> str:
    label = LABELS[index].lower()
    if any(w in label for w in GYM):
        return "gym"
    if any(w in label for w in FOOD) or 923 <= index <= 969:
        return "food"
    if any(w in label for w in SCENERY):
        return "scenery"
    return "animal" if index <= 397 else "other"


def preprocess(path: pathlib.Path) -> np.ndarray:
    img = Image.open(path).convert("RGB")
    scale = 256 / min(img.size)
    img = img.resize((round(img.width * scale), round(img.height * scale)), Image.BILINEAR)
    left, top = (img.width - 224) // 2, (img.height - 224) // 2
    x = np.asarray(img.crop((left, top, left + 224, top + 224)), dtype=np.float32) / 255.0
    x = (x - np.array([0.485, 0.456, 0.406], dtype=np.float32)) / np.array([0.229, 0.224, 0.225], dtype=np.float32)
    return x.transpose(2, 0, 1)[None]


if __name__ == "__main__":
    sess = ort.InferenceSession(str(MODEL), providers=["CPUExecutionProvider"])
    name = sess.get_inputs()[0].name
    sess.run(None, {name: preprocess(next(PHOTOS.glob("reel-*.webp")))})            # warm-up
    hits = 0
    for key, want in EXPECT.items():
        x = preprocess(PHOTOS / f"reel-{key}.webp")
        t0 = time.perf_counter()
        logits = sess.run(None, {name: x})[0][0]
        ms = (time.perf_counter() - t0) * 1000
        p = np.exp(logits - logits.max())
        p /= p.sum()
        top = np.argsort(-p)[:5]
        votes = {}
        for i in top:
            votes[category(int(i))] = votes.get(category(int(i)), 0) + float(p[i])
        got = max(votes, key=votes.get)
        hits += got == want
        print(f"{key:10} want {want:8} got {got:8} {'OK ' if got == want else 'MISS'} {ms:5.1f} ms   top-5: "
              + ", ".join(f"{LABELS[i]} {100 * p[i]:.0f}%" for i in top))
    print(f"\n{hits}/{len(EXPECT)} reels put in the right reaction category by a {MODEL.stat().st_size / 1e6:.1f} MB model")

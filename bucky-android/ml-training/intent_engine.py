import json
import math
import random
import re
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path
from typing import Dict, List, Tuple

import sys
sys.path.insert(0, str(Path(__file__).resolve().parent))
from intent_rules import has_danger_word, HARD_PAIRS, HARD_WORDS, PATTERNS, rule_intent  # noqa: E402
from training_data import TRAINING_DATA  # noqa: E402


# the phrases live in training_data.py (both scripts, balanced words, hard negatives); eval_data.py is held out

RESPONSES_BY_INTENT: Dict[str, str] = {
    "EMERGENCY_ALERT": "{name} Emergency is on. Your siren is playing and your trusted circle is getting your live location.",
    "CASUAL_DOST_CHAT": "Hey! {name} here, fully offline on your phone. What's going on?",
    "REEL_REACTION": "Got it. {name} is looking at your screen right now.",
}


# Words that already carry intent: a companion named like one of these would be
# swallowed by the <WAKE> normalization and silently break that intent.
RESERVED_NAMES = {
    "emergency", "sos", "help", "bachao", "bacha", "reel", "reels", "insta", "instagram",
    "screen", "siren", "danger", "khatra", "cancel", "stop", "alert", "location", "save", "rescue", "alarm",
}
# Everyday words: allowed, but they trigger a wake-word engine by accident.
COMMON_WORDS = {
    "bhai", "dost", "yaar", "hai", "kya", "ok", "okay", "hi", "hey", "hello",
    "haan", "nahi", "aur", "tu", "main", "friend", "buddy", "pal", "dude", "yes", "no", "please", "thanks", "sorry",
}
SHARP_CONSONANTS = set("bkpdgtzjc")
MIN_NAME_LETTERS = 3
MAX_NAME_LETTERS = 12
MAX_NAME_WORDS = 2


def validate_companion_name(name: str) -> Dict[str, object]:
    """
    Rates a companion name as a wake word. Returns
    {"ok": bool, "level": "blocked"|"weak"|"good"|"great", "score": 0-100, "reasons": [str]}.
    "blocked" names must be refused; "weak" names are allowed with a warning.
    """
    cleaned = name.strip()
    words = cleaned.split()
    letters = cleaned.replace(" ", "")
    blocked: List[str] = []

    if not cleaned:
        blocked.append("Name is empty")
    elif not letters.isascii() or not letters.isalpha():
        blocked.append("Use English letters only (a-z)")
    elif len(letters) < MIN_NAME_LETTERS:
        blocked.append(f"At least {MIN_NAME_LETTERS} letters, or it will wake up by mistake")
    elif len(letters) > MAX_NAME_LETTERS:
        blocked.append(f"At most {MAX_NAME_LETTERS} letters")
    elif len(words) > MAX_NAME_WORDS:
        blocked.append(f"At most {MAX_NAME_WORDS} words")
    elif any(w.lower() in RESERVED_NAMES for w in words):
        blocked.append("That word is reserved for emergency commands")

    if blocked:
        return {"ok": False, "level": "blocked", "score": 0, "reasons": blocked}

    lowered = cleaned.lower()
    syllables = len(re.findall(r"[aeiouy]+", lowered))
    score = 40
    reasons: List[str] = []

    if 2 <= syllables <= 3:
        score += 20
    elif syllables == 4:
        score += 10
    else:
        reasons.append("A name with 2-3 syllables is picked up best")
    if any(ch in SHARP_CONSONANTS for ch in lowered):
        score += 15
    else:
        reasons.append("A sharp letter (K, T, B, Z) helps in noisy rooms")
    if 4 <= len(letters) <= 9:
        score += 10
    if any(w in COMMON_WORDS for w in lowered.split()):
        score -= 25
        reasons.append("It is an everyday word, so normal conversation could trigger it")

    score = max(0, min(100, score))
    level = "great" if score >= 80 else "good" if score >= 55 else "weak"
    return {"ok": True, "level": level, "score": score, "reasons": reasons}


# ───────── script handling and the keyword layer (this is the part to port to Kotlin together with the weights) ─────────
def clean_devanagari(text: str) -> str:
    """Whisper writes the same word several ways: with/without nukta (ज़/ज), chandrabindu/anusvara (मैं/मै), danda."""
    text = unicodedata.normalize("NFD", text).replace("\u093c", "")
    text = text.replace("\u0901", "\u0902")
    return re.sub("[\u0964\u0965]", " ", text)


# Devanagari spellings of the preset names (after clean_devanagari). Any other name stays an unknown token,
# which the model treats neutrally.
# "बाकी" is how the 42 MB Vosk Hindi model writes the name Bucky (measured, experiments/whisper_roundtrip.py).
DEVANAGARI_NAMES = {
    "bucky": {"बकी", "बक्की", "बुकी", "बकि", "बक्कि", "बाकी"},
    "zoro": {"जोरो", "ज़ोरो", "जोरु", "ज़ोरू"},
    "koko": {"कोको", "कोकू", "कोक़ो"},
    "chiku": {"चीकू", "चिकू", "चिकु", "चीकु"},
}
DEVANAGARI_NAMES = {k: {clean_devanagari(v) for v in vs} for k, vs in DEVANAGARI_NAMES.items()}

# The rules that run before the model live in intent_rules.py (bachao, questions about alarming things, explicit
# commands, danger happening now). HELP_WORDS / HELP_PAIRS stay importable for the exported model file.
HELP_WORDS, HELP_PAIRS = HARD_WORDS, HARD_PAIRS


class BuckyOfflineIntentEngine:
    """
    Lightweight offline intent classifier: English, Hinglish and Devanagari (~0.8 MB serialized, budget is 5 MB).
    Supports dynamic companion name normalization (<WAKE>) so users can rename
    'Bucky' to 'Zoro', 'Koko', 'Chiku', etc. at runtime without retraining.
    """

    def __init__(self, companion_name: str = "Bucky"):
        self.companion_name = companion_name
        self.weights: List[Dict[str, float]] = []
        self.bias: List[float] = []
        self.idf: Dict[str, float] = {}
        self.intents: List[str] = []

    def set_companion_name(self, new_name: str) -> None:
        verdict = validate_companion_name(new_name)
        if not verdict["ok"]:
            raise ValueError("; ".join(verdict["reasons"]))
        self.companion_name = new_name.strip()

    def _normalize_text(self, text: str) -> str:
        lowered = text.lower().strip()
        name = self.companion_name.lower()
        if name:
            lowered = re.sub(rf"\b{re.escape(name)}\b", "<wake>", lowered)
        lowered = lowered.replace("<wake>", " __wake__ ")
        lowered = clean_devanagari(lowered)
        lowered = re.sub(r"[^a-z0-9_\u0900-\u097f]+", " ", lowered)
        tokens = lowered.split()
        variants = DEVANAGARI_NAMES.get(name)
        if variants:                                       # Whisper writes the name in Devanagari
            tokens = ["__wake__" if t in variants else t for t in tokens]
        return " ".join(tokens)

    def _extract_features(self, text: str) -> List[str]:
        norm = self._normalize_text(text)
        words = norm.split()
        feats: List[str] = []
        # Word unigrams & bigrams
        for i, w in enumerate(words):
            feats.append(f"w:{w}")
            if i + 1 < len(words):
                feats.append(f"b:{w}_{words[i+1]}")
        # Character 3-grams and 4-grams for Hinglish spelling resilience
        compact = f"#{norm.replace(' ', '_')}#"
        for n in (3, 4):
            for i in range(max(0, len(compact) - n + 1)):
                feats.append(f"c:{compact[i:i+n]}")
        return feats

    # ── the model: multinomial logistic regression over TF-IDF word and character n-gram features ──
    EPOCHS, LEARNING_RATE, L2, SEED = 60, 1.0, 1e-4, 1234
    # The rules catch explicit emergencies; what is left for the model is the unusual wording. A model that cries wolf in a chat
    # you have all day is worse than one that is a little shy, so it must be at least this sure before it starts a siren.
    EMERGENCY_MIN_P = 0.6
    EMERGENCY_SURE_P = 0.9                              # needed when the sentence has no danger word at all
    _cache: Dict[str, tuple] = {}                       # trained weights per companion name (training is name-independent otherwise)

    def _vector(self, text: str) -> Dict[str, float]:
        """Sparse L2-normalised TF-IDF vector: every phrase has the same length, so long sentences do not shout."""
        vec = {f: self.idf[f] for f in set(self._extract_features(text)) if f in self.idf}
        norm = math.sqrt(sum(v * v for v in vec.values())) or 1.0
        return {f: v / norm for f, v in vec.items()}

    def _scores(self, vec: Dict[str, float]) -> List[float]:
        return [self.bias[k] + sum(self.weights[k].get(f, 0.0) * v for f, v in vec.items()) for k in range(len(self.intents))]

    def train(self) -> None:
        key = self.companion_name.lower()
        if key in self._cache:
            self.intents, self.idf, self.weights, self.bias = self._cache[key]
            return
        phrases = [(self._extract_features(p), intent) for p, intent in TRAINING_DATA]
        self.intents = sorted({intent for _, intent in phrases})
        doc_counts: Counter = Counter()
        for feats, _ in phrases:
            doc_counts.update(set(feats))
        total_docs = len(phrases)
        self.idf = {f: math.log((1.0 + total_docs) / (1.0 + df)) + 1.0 for f, df in doc_counts.items()}
        data = [(self._vector_from(feats), self.intents.index(intent)) for feats, intent in phrases]
        self.weights = [defaultdict(float) for _ in self.intents]
        self.bias = [0.0] * len(self.intents)
        rng = random.Random(self.SEED)
        for epoch in range(self.EPOCHS):
            rng.shuffle(data)
            lr = self.LEARNING_RATE / (1.0 + 0.05 * epoch)
            for vec, y in data:
                scores = self._scores(vec)
                top = max(scores)
                exps = [math.exp(s - top) for s in scores]
                total = sum(exps)
                for k, e in enumerate(exps):
                    grad = e / total - (1.0 if k == y else 0.0)
                    w = self.weights[k]
                    for f, v in vec.items():
                        w[f] -= lr * (grad * v + self.L2 * w[f])
                    self.bias[k] -= lr * grad
        self.weights = [{f: round(v, 4) for f, v in w.items() if abs(v) >= 0.005} for w in self.weights]
        self.bias = [round(b, 4) for b in self.bias]
        self._cache[key] = (self.intents, self.idf, self.weights, self.bias)

    def _vector_from(self, feats: List[str]) -> Dict[str, float]:
        vec = {f: self.idf[f] for f in set(feats) if f in self.idf}
        norm = math.sqrt(sum(v * v for v in vec.values())) or 1.0
        return {f: v / norm for f, v in vec.items()}

    def predict(self, text: str) -> Dict[str, object]:
        if not self.weights:
            self.train()
        norm = self._normalize_text(text)
        scores = self._scores(self._vector(text))
        top = max(scores)
        exps = [math.exp(s - top) for s in scores]
        total = sum(exps)
        probs = {intent: round(e / total, 4) for intent, e in zip(self.intents, exps)}

        rule = rule_intent(norm.split())
        decided_by = f"rule: {rule[1]}" if rule else "model"
        if rule:
            probs = {k: (1.0 if k == rule[0] else 0.0) for k in probs}
        elif max(probs, key=probs.get) == "EMERGENCY_ALERT" and not has_danger_word(norm) and probs["EMERGENCY_ALERT"] < self.EMERGENCY_SURE_P:
            probs["EMERGENCY_ALERT"] = 0.0                          # no word a real emergency contains, and not sure: it is a request, not a call for help
            rest = sum(probs.values()) or 1.0
            probs = {k: round(v / rest, 4) for k, v in probs.items()}
            decided_by = "model (no danger word, not sure enough)"
        elif max(probs, key=probs.get) == "EMERGENCY_ALERT" and probs["EMERGENCY_ALERT"] < self.EMERGENCY_MIN_P:
            probs["EMERGENCY_ALERT"] = 0.0                          # not sure enough: the next best intent wins
            rest = sum(probs.values()) or 1.0
            probs = {k: round(v / rest, 4) for k, v in probs.items()}
            decided_by = "model (emergency not sure enough)"
        best_intent = max(probs, key=probs.get)
        reply_template = RESPONSES_BY_INTENT[best_intent]
        return {
            "intent": best_intent,
            "confidence": probs[best_intent],
            "probabilities": probs,
            "companion_name": self.companion_name,
            "normalized_input": norm,
            "decided_by": decided_by,
            "spoken_reply": reply_template.format(name=self.companion_name),
        }

    def export_model(self, file_path: str) -> None:
        if not self.weights:
            self.train()
        payload = {
            "model_name": "bucky-offline-intent-v3",
            "emergency_min_p": self.EMERGENCY_MIN_P,
            "rule_patterns": PATTERNS,
            "default_companion_name": self.companion_name,
            "help_words": sorted(HELP_WORDS),
            "help_pairs": sorted(" ".join(pair) for pair in HELP_PAIRS),
            "devanagari_names": {k: sorted(v) for k, v in DEVANAGARI_NAMES.items()},
            "intents": self.intents,
            "responses": RESPONSES_BY_INTENT,
            "idf": self.idf,
            "weights": dict(zip(self.intents, self.weights)),
            "bias": dict(zip(self.intents, self.bias)),
        }
        with open(file_path, "w", encoding="utf-8") as f:
            json.dump(payload, f, ensure_ascii=False)


if __name__ == "__main__":
    engine = BuckyOfflineIntentEngine("Bucky")
    engine.train()
    out_file = str(Path(__file__).with_name("bucky_intent_model.json"))
    engine.export_model(out_file)
    print(f"Exported offline intent model to {out_file}")

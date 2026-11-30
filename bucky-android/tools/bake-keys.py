#!/usr/bin/env python3
"""Bake the owner's API keys into BuiltInKeys.kt for one build, then restore the placeholders.

Keys come from the environment (GEMINI_KEY, GROQ_KEY, OPENROUTER_KEY, NVIDIA_KEY, MISTRAL_KEY) and are
never printed. Run with --restore right after assembleDebug so the repo goes back to placeholders.
"""
import os, pathlib, sys

KT = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/java/com/bucky/companion/data/BuiltInKeys.kt"
PLACEHOLDERS = {
    "GEMINI": "__GEMINI_KEY__", "GROQ": "__GROQ_KEY__", "OPENROUTER": "__OPENROUTER_KEY__",
    "NVIDIA": "__NVIDIA_KEY__", "MISTRAL": "__MISTRAL_KEY__",
}
ENV = {"GEMINI": "GEMINI_KEY", "GROQ": "GROQ_KEY", "OPENROUTER": "OPENROUTER_KEY", "NVIDIA": "NVIDIA_KEY", "MISTRAL": "MISTRAL_KEY"}

s = KT.read_text()
if "--restore" in sys.argv:
    for name in PLACEHOLDERS:
        # current value -> placeholder, whatever it is now
        import re
        s = re.sub(rf'(const val {name}: String = )"[^"]*"', rf'\1"{PLACEHOLDERS[name]}"', s)
    KT.write_text(s)
    print("restored placeholders")
    sys.exit(0)

count = 0
for name, env in ENV.items():
    val = os.environ.get(env, "").strip()
    if not val:
        continue
    import re
    s = re.sub(rf'(const val {name}: String = )"[^"]*"', rf'\1"{val}"', s)
    count += 1
KT.write_text(s)
print(f"baked {count} keys")

# APK banana — step by step

## 1. Zaroorat
- **JDK 21** (`java -version` = 21)
- **Android SDK** with `platforms;android-34` and `build-tools;35.0.0`

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export PATH=$JAVA_HOME/bin:$PATH
export ANDROID_HOME=/path/to/android-sdk
```

## 2. Keys (optional — bina keys app khulta hai par jawab nahi dega)
```bash
cd bucky-android
export GEMINI_KEY=AQ...        # aistudio.google.com/apikey
export GROQ_KEY=gsk_...        # console.groq.com/keys
export OPENROUTER_KEY=sk-or-v1-...
export NVIDIA_KEY=nvapi-...    # build.nvidia.com/settings/api-keys
export MISTRAL_KEY=mstrl_...   # console.mistral.ai/api-keys
python3 tools/bake-keys.py
```

## 3. Build
```bash
chmod +x gradlew
./gradlew :app:assembleDebug
# APK -> app/build/outputs/apk/debug/app-debug.apk
```

Kam RAM wale machine pe:
```bash
./gradlew --no-daemon -Dorg.gradle.jvmargs="-Xmx1000m -XX:+UseSerialGC" \
  -Porg.gradle.workers.max=1 :app:assembleDebug
```

## 4. Sign (Play Protect ka "Android Debug" warning hatane ke liye)
```bash
keytool -genkeypair -keystore my-release.jks -alias bucky -keyalg RSA \
  -keysize 2048 -validity 10000 -storepass YOURPASS -keypass YOURPASS \
  -dname "CN=Bucky, O=Bucky, C=IN"

BT=$ANDROID_HOME/build-tools/35.0.0
$BT/zipalign -f -p 4 app-debug.apk aligned.apk
$BT/apksigner sign --ks my-release.jks --ks-pass pass:YOURPASS \
  --key-pass pass:YOURPASS --ks-key-alias bucky --out Bucky-release.apk aligned.apk
$BT/apksigner verify --print-certs Bucky-release.apk   # CN=Bucky dikhna chahiye
```

## 5. Keys wapas safe karo
```bash
python3 tools/bake-keys.py --restore    # BuiltInKeys.kt me placeholders wapas
```

**Kbi bhi** apni `BuiltInKeys.kt` (bhari hui) commit mat karna. `.gitignore` me already block hai.

## Play Protect
Sideloaded APK par Google ka "unsafe" prompt **har** APK par aata hai jo Play Store se nahi aaya.
Install ke waqt **More details → Install anyway** — ek baar ka tap. Release certificate use karne
se "Android Debug" wali warning nahi aati.

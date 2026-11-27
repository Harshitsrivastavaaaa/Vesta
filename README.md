# Vesta

**Your voice assistant, thinking on your phone.**

Vesta is an Android voice assistant whose AI runs entirely on the phone. Tap the glowing orb and
talk, in English or Hindi. Vesta answers out loud in a natural voice, and keeps the conversation
going hands-free. When a question needs fresh facts (today's news, the weather in your city, a
price, a score, who someone is), Vesta looks it up on the internet by itself and answers from
what it finds. No cloud AI, no account, no API key: the model that writes every answer is an
800-million-parameter language model running on the phone's own processor.

Vesta has two brains. **Qwen3.5 0.8B** is a ready-made model that speaks Hindi and English and
can use web tools. **Mini** is a tiny 0.8M-parameter model trained from scratch in this project,
re-implemented in pure Kotlin. It works fully offline as a backup.

> Demo: [docs/vesta-demo.mp4](docs/vesta-demo.mp4) (screen recording from a Samsung Galaxy A20)

---

## Highlights

| | |
|---|---|
| 🧠 **On-device AI** | Qwen3.5 0.8B (800M parameters, hybrid Gated DeltaNet architecture, mixed 4/8-bit, 464 MB), run by Google LiteRT-LM on the CPU |
| 🌐 **Internet by itself** | Web search (DuckDuckGo, then Wikipedia), reads web pages, live weather (Open-Meteo), news headlines (Google News); no keys |
| 🇮🇳 **English + Hindi** | Listens and answers in Hindi (Devanagari) or English; each sentence is read by a matching English or Hindi voice |
| 🎙️ **Hands-free** | Tap once and keep talking; tap the orb to interrupt, say "bye" or "अलविदा" to end |
| 🗣️ **Natural voices** | Voice picker with accents, female/male voices, speed and pitch; defaults to a smooth British female and a female Hindi voice |
| ✨ **Design** | iOS-style light/dark design, a living glass orb, Siri-style edge glow, light and dark app icons, an About screen with live specs |
| 🛠️ **Built from scratch too** | Mini: a Llama-style transformer trained on this PC, running in pure Kotlin, verified identical to PyTorch to within 0.00001 |

## How Vesta answers

```
 you speak ──► Android speech recognition (en-IN or hi-IN) ──► text
                                                                  │
     needs fresh facts? (news, weather in X, who/what/when, price…) │
          yes ──► WebAccess looks it up: DuckDuckGo/Wikipedia,      │
                  Open-Meteo, Google News                           ▼
                                   Qwen3.5 0.8B on the phone (LiteRT-LM)
                                   • can also call web_search, read_webpage,
                                     get_weather, get_news by itself
                                                                  │
 answer streams on screen ◄── sentence by sentence ──► text-to-speech
                                   (English voice / Hindi voice)  │
                          hands-free: listen again ◄──────────────┘
```

---

## Requirements

**To build and install** (a Windows PC; this project was made on Windows 11):
- **Android Studio** (it provides the Android SDK, `adb` and the Java runtime the build uses).
  This build uses AGP 9.4.1, Gradle 9.6, Kotlin 2.4.20, compileSdk 37.
- A USB cable.

**The phone:**
- Android 7.0 or newer (minSdk 24), a 64-bit ARM processor (almost every phone since 2017).
- About **1 GB of free memory** for Qwen3.5 (it ran on a 3 GB Galaxy A20) and **600 MB of storage**.
- Internet (Wi-Fi or data) for web answers and speech recognition. Without internet Vesta still
  answers from what the model knows.

**Only to train Mini yourself** (optional): Python 3.10+ with PyTorch and NumPy.

---

## Quick start (build → install → run)

All commands are for PowerShell.

**1. Turn on USB debugging on the phone.** Settings › About phone › tap **Build number** 7 times,
then Settings › Developer options › **USB debugging** on. Plug the phone in and tap **Allow** on
"Allow USB debugging?".

**2. Check the phone is connected:**
```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices
```
It should list your phone as `device`. (If it says `offline`, see Troubleshooting.)

**3. Build and install the app** (from the `android` folder):
```powershell
cd "E:\Voice Agent\android"
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat installDebug
```
The first build downloads libraries and can take 15–20 minutes on a slower PC; later builds take 1–5.
Or open the `android` folder in Android Studio and press **Run ▶**.

**4. Copy the AI model to the phone** (from the project root, 464 MB, about a minute):
```powershell
cd "E:\Voice Agent"
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" push models\Qwen3.5-0.8B_mixed48_h1024.litertlm /sdcard/Android/data/com.voiceagent.minichat/files/models/
```
If `models\` is empty, download the file first. Source and checksum are in [models/README.md](models/README.md).

**5. Open Vesta** on the phone. It loads Qwen3.5 in about 15 seconds ("Loading Qwen3.5"), then
shows **"Tap the orb to start talking"**. Allow the microphone the first time.

---

## Using Vesta

| To… | Do this |
|---|---|
| Talk | Tap the orb once and speak. With hands-free on, Vesta listens again after every answer |
| Interrupt | Tap the orb while Vesta is thinking or speaking |
| End a conversation | Tap the orb while it's listening, say "bye" / "अलविदा", or stay quiet twice |
| Type instead | Swipe up (conversation and keyboard), or Settings › Type a message |
| Switch to Hindi | Settings (•••) › Language › हिन्दी. Vesta listens for Hindi and answers in Hindi |
| Change the voice | Settings › Voice: pick English and Hindi voices, speed and pitch; tap a voice to hear it |
| Choose the brain | Settings › Brain: Qwen3.5 0.8B (Hindi, web) or Mini (tiny, offline, English) |
| See the specs | Settings › tap **Vesta** at the top (About) |

Try asking: *"What's the weather in Delhi?"*, *"Latest news in India"*, *"Price of gold today"*,
*"दिल्ली का मौसम कैसा है?"*, *"आज की ताज़ा खबरें"*.

---

## Project layout

```
Voice Agent/
├── README.md               ← this guide
├── android/                ← the Vesta app (Kotlin + Jetpack Compose)       → android/README.md
│   ├── app/src/main/java/com/voiceagent/minichat/
│   │   ├── ChatViewModel.kt   app state: brains, look-ups, speech in/out, language, hands-free
│   │   ├── model/          OnDeviceBrain (Qwen3.5 via LiteRT-LM), TinyGpt + ChatEngine (Mini)
│   │   ├── web/            WebAccess: search, pages, weather, news + tools for the model
│   │   ├── voice/          VoiceCatalog: English and Hindi voices
│   │   └── ui/             orb screen, sheets, settings, About, voice picker, theme, icons
│   ├── app/src/main/res/   light + dark app icons
│   └── docs/               icon_preview.html, vesta-demo.mp4
├── minillm/                ← training Mini from scratch (Python + PyTorch)  → minillm/README.md
├── models/                 ← ready-made models to copy to the phone          → models/README.md
└── logs/                   ← training, evaluation and build logs
```

## Build reference

| Command (in `android\`) | Does |
|---|---|
| `.\gradlew.bat assembleDebug` | builds `app\build\outputs\apk\debug\app-debug.apk` |
| `.\gradlew.bat installDebug` | builds and installs on the connected phone |
| `.\gradlew.bat testDebugUnitTest` | checks Mini's Kotlin model against PyTorch |
| `.\gradlew.bat assemblePreview` | a faster, non-debuggable build for judging smoothness |

Set `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"` first. Libraries: Jetpack Compose
(BOM 2026.09.00), Google LiteRT-LM 0.20.0, jsoup 1.24.1.

## Training Mini (optional)

From `minillm\` (see [minillm/README.md](minillm/README.md) for details):
```powershell
python chat.py                                    # talk to Mini on the PC
python make_chat_data.py --name chat_v3           # new training conversations
python prepare.py datasets/chat_v3.txt --name chat_v3 --vocab chat_v2
python train.py --name chat_v3 --size chat --init_from chat_v2 --max_iters 1200 --lr 1e-3 --warmup 50
python eval_chat.py chat_v2 chat_v3               # compare old vs new
python export_android.py --name chat_v3           # put it in the app, then rebuild
```
If training stops (this PC's PyTorch sometimes crashes), rerun the same command with `--resume`.

---

## Privacy and permissions

- **Microphone:** only while the orb is listening.
- **Internet:** Vesta sends your *search words* (not recordings) to DuckDuckGo or Wikipedia, city names
  to Open-Meteo, and news topics to Google News. Android's speech recognition may send audio to
  Google unless offline speech is installed.
- **The AI itself never leaves the phone:** answers are computed on the device; no conversation is
  sent to an AI service.

## Troubleshooting

| Problem | Fix |
|---|---|
| `adb devices` shows `offline` | Turn off USB tethering on the phone, restart it, replug, tap **Allow** |
| "Qwen3.5 0.8B isn't on this phone yet" | Do step 4 of the Quick start, then Settings › Brain › Qwen3.5 |
| "couldn't load" in Settings › Brain | Free some memory (close other apps) and tap Qwen3.5 to retry; details are in `adb logcat -s Vesta` |
| No Hindi voice / a voice is silent | Settings › Voice › *Download more voices* → get "Hindi (India)" in Speech Services by Google |
| Build fails with "insufficient memory" | Close other programs; the build is already tuned for an 8 GB PC |
| Web answers say nothing was found | Check the phone's internet; see `adb logcat -s VestaWeb` |

## Credits

- **Qwen3.5 0.8B** by the Qwen team (Alibaba), Apache-2.0; LiteRT-LM build by litert-community.
- **Google LiteRT-LM** (Apache-2.0): on-device model runtime.
- **jsoup** (MIT): reading web pages.
- Weather data by **Open-Meteo.com** (CC BY 4.0); search via **DuckDuckGo** and **Wikipedia**
  (CC BY-SA); headlines via **Google News**.
- Mini, the app and the design: made in this project.

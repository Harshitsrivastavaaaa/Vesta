# Vesta, the Android app

A voice-first assistant. A large animated orb fills the screen: tap it and talk. Everything else
lives in sheets: the conversation (swipe up), Settings (••• top right) and About (top of Settings).

**Setup, build, install and usage are in the [main README](../README.md).** This file covers the
app's code. Demo video: [docs/vesta-demo.mp4](docs/vesta-demo.mp4).

## Features
- **Two brains, both running on the phone:**
  - **Qwen3.5 0.8B**, a ready-made 800-million-parameter model run by Google's LiteRT-LM runtime
    ([OnDeviceBrain.kt](app/src/main/java/com/voiceagent/minichat/model/OnDeviceBrain.kt)). Hindi and
    English, streams its answers, about 1 GB of memory.
  - **Mini** (0.8M parameters), trained from scratch in `../minillm` and run by a pure-Kotlin transformer
    ([TinyGpt.kt](app/src/main/java/com/voiceagent/minichat/model/TinyGpt.kt)); a unit test proves it
    gives the same numbers as PyTorch. Offline, English only.
- **Internet, on its own** ([WebAccess.kt](app/src/main/java/com/voiceagent/minichat/web/WebAccess.kt)):
  web search (DuckDuckGo, then Wikipedia), reading web pages, weather (Open-Meteo) and news
  (Google News, English or Hindi). Questions that need fresh facts are looked up automatically, and the
  model can call the same abilities as tools. No cloud AI, no accounts, no API keys.
- **Hindi:** Settings › Language switches what Vesta listens for and answers in. Each spoken sentence uses
  the matching voice: Hindi (Devanagari) by the Hindi voice, English by the English voice.
- **Voice:** a picker for accent, female/male voices, speed and pitch, defaulting to a smooth British
  female voice and a female Hindi voice, preferring Google's speech engine.
- **Hands-free conversation:** tap the orb once and keep talking. Vesta listens again after each reply.
  Tap the orb to interrupt, say "bye" (or "अलविदा") to finish, or stay quiet and it pauses.
- **Look:** iOS-style light and dark design, a living glass orb, a Siri-style edge glow, app icons for
  light and dark mode, and an About screen with the real specs.

## Code map (`app/src/main/java/com/voiceagent/minichat/`)
| File | Role |
|---|---|
| `MainActivity.kt` | entry point |
| `ChatViewModel.kt` | app state: brains, look-ups, sending, speech in/out, language, hands-free loop |
| `model/OnDeviceBrain.kt` | Qwen3.5 via LiteRT-LM with web tools; `TagFilter` strips `<think>`/`<tool_call>` |
| `model/TinyGpt.kt`, `model/ChatEngine.kt` | Mini's transformer in Kotlin and its chat wrapper |
| `web/WebAccess.kt` | search, pages, weather, news; automatic look-ups; `WebToolSet` for the model |
| `voice/VoiceCatalog.kt` | lists, labels and picks English and Hindi voices |
| `ui/ChatScreen.kt` | the orb home screen and the sheets on top of it |
| `ui/Conversation.kt` | iMessage-style transcript and input bar |
| `ui/Settings.kt`, `ui/VoicePicker.kt`, `ui/About.kt` | settings, voice choice, About |
| `ui/Visuals.kt`, `ui/Waveform.kt`, `ui/Icons.kt` | orb, Siri glow, waveform, drawn icons |
| `ui/Sheet.kt`, `ui/Theme.kt` | iOS-style sheet and colours |

The internal package name stays `com.voiceagent.minichat`: changing it would install Vesta as a new
app and lose the model copied to the phone. The app icons are in `app/src/main/res/drawable` (light)
and `drawable-night` (dark), previewed in [docs/icon_preview.html](docs/icon_preview.html).

## Build and install
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat installDebug          # phone plugged in, USB debugging allowed
.\gradlew.bat testDebugUnitTest     # check Mini's Kotlin model against PyTorch
```

## Put Qwen3.5 on the phone
```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" push ..\models\Qwen3.5-0.8B_mixed48_h1024.litertlm /sdcard/Android/data/com.voiceagent.minichat/files/models/
```

## Update Mini's model
```powershell
cd ..\minillm
python export_android.py --name chat_v2
```

## Troubleshooting
- **adb shows the phone as "offline":** turn off USB tethering on the phone, restart it, and tap
  Allow on the USB-debugging prompt.
- **A voice is silent or no Hindi voice is listed:** Settings › Voice › *Download more voices*, then get
  "Hindi (India)" in Google's speech engine.
- **The build says "insufficient memory":** close other apps; `gradle.properties` is already tuned for 8 GB.

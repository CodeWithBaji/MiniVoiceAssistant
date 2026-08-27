# Auralis Mini

A small Android learning app: a **local, rule-based voice assistant**. It is not a production Google Assistant clone and does not call any AI or paid API.

The loop is:

```text
Start → Listen → Speech-to-text → Keyword command → Spoken reply → Listen again
```

Use it to study foreground-ready architecture (the loop currently lives in the Activity ViewModel), `SpeechRecognizer`, `TextToSpeech`, a finite state machine, Kotlin Coroutines / Flow, Jetpack Compose, and Hilt.

## What it can do

Spoken phrases are matched with simple keywords (case-insensitive):

| You say (contains) | Command | Example reply |
|---|---|---|
| `time` | Current time | It is 3:45 PM |
| `date` | Today's date | Today is Thursday, August 27, 2026 |
| `battery` | Battery percent | Your battery is at 84 percent |
| `hello` | Greeting | Hello |
| `stop` | End session | (stops; no speech) |
| anything else | Unknown | I don't understand "…" |

Timeouts and “no match” restart listening. Microphone or TTS init failures show an error on screen; tap **Start Assistant** to retry.

## Requirements

- **Android Studio** that can open AGP 9.x projects (the wrapper uses Gradle 9.5 and Android Gradle Plugin 9.3.2)
- **JDK 17** (or the JDK bundled with Android Studio)
- **Android SDK** with `compileSdk` / `targetSdk` 37
- **Device or emulator**
  - minSdk **24**
  - Microphone
  - A speech-recognition service (Google app / speech services on most Play-store devices)
  - A TTS engine (usually preinstalled)
- Network is often required for Google’s speech recognizer (`INTERNET` is declared)

Emulators without Google speech services will report that recognition is unavailable.

## Setup

1. Clone or copy this folder and open it in Android Studio (**File → Open** → select the project root, not only `app/`).
2. Let Gradle sync. If Hilt/KSP fails, use **File → Invalidate Caches** and sync again.
3. Connect a device or start an emulator.
4. Run the `app` configuration (green Run button), or from the project root:

```bash
./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

On Windows use `gradlew.bat`.

5. On first **Start Assistant**, allow **microphone** permission. Denying it shows an error; Start remains enabled so you can try again.

## How to use

1. Tap **Start Assistant**.
2. Wait until the status reads **Listening...** (the mic glow brightens).
3. Speak a command from the table above.
4. The last command and spoken response appear on screen; TTS reads the response.
5. The app returns to listening automatically.
6. Say **stop** or tap **Stop Assistant** to end the session.

Closing the Activity (back / swipe away) **stops** the loop. There is no foreground service yet, so the assistant does not keep running in the background.

## Architecture

```text
Compose UI  →  AssistantViewModel  →  AssistantController  →  AssistantStateMachine
                                                      ↓
                                     SpeechRecognizer | CommandParser/Processor | TextToSpeech
```

| Piece | Role |
|---|---|
| `AssistantScreen` | Renders `StateFlow`. Requests `RECORD_AUDIO`. No speech APIs. |
| `AssistantViewModel` | Start/Stop only. Survives rotation. Releases TTS in `onCleared`. |
| `AssistantController` | Listen → parse → speak → listen. Structured concurrency on `viewModelScope`. |
| `AssistantStateMachine` | Legal transitions only. No Android types. |
| `SpeechRecognizerManager` | One session as a `Flow`. Created and callbacked on the **main thread**. |
| `TextToSpeechManager` | Suspend `speak()` until done. Utterance callbacks are on a **binder thread**. |
| `CommandParser` / `CommandProcessor` | Keywords → reply. Battery via `BatteryManager`. |

Hilt uses constructor injection (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`). There is no extra `di/` module.

### Package layout

```text
com.minivoiceassistant.app
├── AuralisMiniApp.kt          Hilt Application
├── MainActivity.kt
├── assistant/                 State + controller
├── command/                   Parser + processor
├── ui/                        Compose + ViewModel
│   └── theme/                 Material 3 purple (#6200EE)
└── voice/                     SpeechRecognizer + TTS wrappers
```

### State machine

```text
Idle → Listening → Processing → Speaking → Listening → …
Any running state → Stopped
Any state → Error → Listening (Start again) or Stopped
```

Invalid transitions throw. Late speech results after Stop are ignored.

## Theme

Light theme primary is **`#6200EE`**. Dynamic (wallpaper) colors are **disabled** so the brand purple does not change on Android 12+. The screen uses a vertical lavender → white gradient (dark mode: deep purple → near-black). Buttons and listening status use the same primary. The adaptive-icon background matches `#6200EE`.

## Permissions

| Permission | Why |
|---|---|
| `RECORD_AUDIO` | `SpeechRecognizer` |
| `INTERNET` | Typical Google on-device/cloud speech path |

`AndroidManifest` also declares a `<queries>` intent for `RecognitionService` (Android 11+ package visibility).

## Project notes

- **No AI backend.** Commands are keyword rules only.
- **No wake word.** Listening starts only after the user taps Start.
- **No foreground service.** The session is tied to `AssistantViewModel`.
- Speech recognition quality depends on the OEM/Google engine, language, and network.
- After TTS, the controller waits ~400 ms before listening again so the mic is less likely to hear the reply.

## Troubleshooting

| Symptom | What to try |
|---|---|
| “Speech recognition is not available” | Use a Play-services image or a physical device with Google speech. |
| Network errors while listening | Check Wi-Fi/data; many recognizers need a connection. |
| No voice output | Settings → Accessibility / system TTS; install a language pack if prompted. |
| Immediate “no speech detected” | Wait for **Listening...**, then speak. Quiet room, grant mic permission. |
| Gradle / Hilt plugin errors | JDK 17, AGP 9-capable Studio. This repo already pins Hilt 2.59 (AGP 9) and KSP `2.2.10-2.0.2`. |

## License

Learning / personal project. Use and modify freely for study.

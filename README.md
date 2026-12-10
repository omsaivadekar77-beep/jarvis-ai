# JARVIS AI: Stage 1

Project skeleton and holographic command centre.

## What Stage 1 contains
- Gradle project (AGP 8.7.2, Kotlin 2.0.21, Compose BOM 2024.09.00, minSdk 26, targetSdk 34)
- Electric-blue holographic theme with glass panels
- Animated JARVIS core (idle, listening, processing, speaking states)
- Command log, system status (battery, RAM, CPU, network, mic), responsive layout
- Voice/text mode switch and bottom controls
- Live system status refresh every 3 seconds

Gemini, speech, app launching, Termux, the app builder and memory are not implemented yet.
The buttons for those features show honest placeholder messages.

## File placement
```
JarvisAI/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── res/values/themes.xml
        └── java/com/jarvis/ai/
            ├── MainActivity.kt
            ├── JarvisViewModel.kt
            └── ui/
                ├── JarvisScreen.kt
                ├── JarvisCore.kt
                ├── BottomBar.kt
                ├── theme/Theme.kt
                └── panels/Panels.kt
```

## Build the APK
1. Install Android Studio (latest stable) on a PC, or use Android Studio on a larger machine.
2. File > Open > select the `JarvisAI` folder. Let Gradle sync. Android Studio creates the Gradle wrapper automatically if it's missing.
3. Phone: enable Developer options and USB debugging on the Galaxy F13.
4. Press Run to install the debug build, or Build > Build APK(s) to get `app-debug.apk`.
5. Install the APK and allow "install unknown apps" when prompted.

## Test checklist
- App opens with "JARVIS online. How may I assist you?" in the log
- Microphone permission prompt appears; denying it shows an error in the log
- Rotating core animates; status panel values update
- Rotate the phone or split-screen to see the wide layout
- Switch to TEXT mode, send a command, and confirm the log and mode switch keep history

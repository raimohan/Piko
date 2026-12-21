# Piko for Android

[Project](../README.md) · [Screenshots](../docs/screenshots/README.md#android) · [Permissions and data](../docs/privacy.md)

Install `Piko-Android.apk` on Android 10 or later. Open **Piko**, tap **Tap to speak**, enter your [Groq key](https://console.groq.com/keys) and grant microphone access. Tap **Done** to compare, edit, copy or share the result. To change the key later, open **Settings → Groq key**.

## Use the floating mic

Choose **Floating mic** on Home. You can keep your regular keyboard.

| Mode | Permission | What happens |
| --- | --- | --- |
| Insert at cursor | Enable **Piko voice typing** in Accessibility after reviewing the disclosure | Focus a supported text field. Piko shows a mic and inserts the result when you finish. |
| Copy and paste | Display over other apps | Piko places your result on the clipboard for you to paste. This mode works without Accessibility. |

Drag the mic to move it. Tap to speak, ✓ to finish or × to discard. If the destination changes, check the clipboard before recording again. Piko skips detected password fields. Custom editors and apps that block overlays may require manual paste.

The floating mic uses a foreground service. It hides on the lock screen and inside Piko. Stop it from Piko or its notification. If Android stops the service or restarts, enable it again inside Piko.

## Build and test

Open this directory in Android Studio or use JDK 17, Android SDK Platform 36 and Build Tools 36.0.0. The project includes the Gradle 8.13 wrapper.

```sh
sh checks/run.sh
sh gradlew :app:assembleDebug :app:testDebugUnitTest
```

On Windows use `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest` in PowerShell. The debug APK is under `app/build/outputs/apk/debug/`. The shell checks need curl, a JDK and a POSIX shell. They download a JSON parser and simulate the API responses. Robolectric exercises the screens, themes, dictionary, release banner and recording bar. Neither suite needs a Groq key.

For a signed APK follow [the release guide](../docs/releases.md). A signing certificate mismatch prevents an in-place Android upgrade. Save important text before switching signing identities.

## Code map

Start in [the Java package](app/src/main/java/in/piko/voice). `MainActivity` owns navigation. `Session` manages recording, retries and cancellation. `FloatService` and `TypingService` handle the floating mic and insertion. `Groq`, `TextRules` and `SpellingHints` build requests. `UpdateWatcher` schedules public release checks through `Releases`.

# Piko for Android

[Project](../README.md) · [Screenshots](../docs/screenshots/README.md#android) · [Permissions and data](../docs/privacy.md)

Install `Piko-Android.apk` on Android 10 or later. Open **Piko**, tap **Tap to speak**, enter your [Groq key](https://console.groq.com/keys) and grant microphone access. Tap **Done** to compare, edit, copy or share the result. To change the key later, open **Settings → Groq key**.

## Piko Keyboard

1. Open **Piko Keyboard** from Home and tap **Enable Piko Keyboard**.
2. Turn Piko on in Android’s input settings. Return to the app and tap **Choose Piko Keyboard**.
3. Choose Piko, then tap **Try the keyboard**. For voice, set up **Voice typing** with a personal Groq key and allow microphone access. For text, just type.

You can use the keyboard and the floating mic independently. With the keyboard, start recording at the mic next to the suggestions. Tap ✓ to finish or × to cancel. Piko checks the active input connection before committing a result. A field change can cancel the recording. Starting with **Tap to speak** on Home opens the in-app review.

| Gesture | Action |
| --- | --- |
| Tap the globe | Switch between English and Hindi |
| Hold the spacebar | Open Android’s keyboard picker |
| Slide across space | Move the cursor |
| Swipe left from Delete | Delete the previous word |
| Press Delete just after autocorrect | Undo the correction |
| Hold a letter | Use its alternate characters |
| Double-tap Shift | Lock uppercase |

In **Piko Keyboard**, choose a colour accent, the keyboard theme, height and one-handed layout. Toggle the number row, key backgrounds, Hindi layout, suggestions, autocorrect, double-space period, pop-ups, animations, haptics and sound.

## Screenshots and GIFs

**Clipboard → Show recent screenshots** is optional. With full photo access the panel refreshes as you take screenshots. With limited access on supported devices, use **Select more** to include new captures. Piko looks for screenshot filenames and folders in local media. A renamed image or a manufacturer’s custom folder may be missed.

Up to 12 recent captures from the last day appear under the current clipboard item. Tap to paste in an image-capable chat. Hold for **Copy** or **Share**. Plain search fields can only receive text. Turn off the feature from **Piko Keyboard → Recent screenshots**. Revoke the system permission separately in Android settings.

Search the emoji or GIF trays by name. Open **GIFs → +** to manage up to 30 of your own animations, each up to 8 MB and 2048 × 2048 pixels. Piko stores a local copy. The Share option is available when the target cannot accept GIFs directly.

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

On Windows use `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest` in PowerShell. The debug APK is under `app/build/outputs/apk/debug/`. The shell checks need curl, a JDK and a POSIX shell. They download a JSON parser and simulate the API responses. Robolectric renders screens and tests typing, dictation routing, field changes, media sharing, permissions, and system navigation insets. The sample PNGs under the test resources are Piko UI renders. No personal screenshots are required. Neither suite needs a Groq key.

For a signed APK follow [the release guide](../docs/releases.md). A signing certificate mismatch prevents an in-place Android upgrade. Save important text before switching signing identities.

## Code map

Start in [the Java package](app/src/main/java/in/piko/voice). `PikoKeyboard` implements the Android input method. `KeyInsets` keeps the keys above system controls, `KeyEditor` sends text to the input connection and `ClipboardPanel` owns the optional screenshot panel. `MainActivity` owns navigation. `Session` manages recording, retries and cancellation. `FloatService` and `TypingService` handle the floating mic and insertion. `Groq`, `TextRules` and `SpellingHints` build requests. `UpdateWatcher` schedules public release checks through `Releases`.

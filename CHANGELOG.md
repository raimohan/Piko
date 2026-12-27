# Changes

## Android 1.3.1

- The spacebar, language switch and action key now sit above the navigation bar. The keyboard accounts for gesture navigation, button navigation and side insets.
- Clipboard shows up to 12 screenshots from the previous 24 hours with permission. Tap a thumbnail to paste it, or hold for Copy and Share. Existing copied text stays available.
- The keyboard hides the screenshot strip in private fields and disables its clipboard in recognised password fields.

[Android setup](android/README.md#piko-keyboard) · [Download APK](https://github.com/raimohan/Piko/releases/download/android-v1.3.1/Piko-Android.apk) · [Checksums](Installers/SHA256SUMS.txt)

Windows and macOS remain at 1.2.1. The desktop builds still need live testing in browsers and chat apps.

## Android 1.3.0

- Added Piko Keyboard with its own voice button, direct insertion into the active input connection and an independent floating mic.
- Added English and Hindi layouts, local word suggestions, autocorrect undo, a cursor gesture, one-handed mode and AMOLED colours.
- Added emoji search, a library of 55 animated GIFs, and imports for personal GIFs.

## 1.2.1

[Download the test builds](Installers/README.txt) · [Installation and usage](README.md#getting-started)

- **macOS** joins Android and Windows. The universal app supports Apple silicon and Intel. The menu bar, floating mic and global shortcut let you dictate without switching windows.
- **Smart** replaces Natural. It reads the whole dictation to keep your final choice, fix grammar and preserve unrelated details. Verbatim remains available.
- **Editing** starts with GPT-OSS 120B. If it misses a clear correction, Piko can request one revision. If the model is unavailable, Piko can try GPT-OSS 20B instead. The limit is two editing requests per recording.
- **Dictionary** can suggest a saved spelling when one internal sound in a longer name is missing, extra or different. Competing matches are skipped.
- **Mac insertion** starts enabled. Grant Accessibility access, then use the shortcut in a supported field. Piko checks the field before writing and can try a temporary paste. See [Mac setup](macos/README.md#dictate).
- **Website** adds Mac setup, a Mac preview and downloads for all three platforms.

These are test builds. The automated checks use simulated service replies and sample text. Live dictation quality, upgrades and native insertion still need physical-device testing.

## 1.2.0

Android and Windows shared a repository, a preferred spelling dictionary and update notifications from GitHub Releases.

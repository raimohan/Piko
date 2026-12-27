<p align="center">
  <img src="docs/brand/piko.png" width="100%" alt="Piko. You speak. Piko types.">
</p>

<p align="center">
  <a href="https://github.com/raimohan/Piko/actions/workflows/checks.yml"><img alt="Piko checks" src="https://github.com/raimohan/Piko/actions/workflows/checks.yml/badge.svg?branch=main"></a>
  <a href="https://github.com/raimohan/Piko/releases"><img alt="Release downloads" src="https://img.shields.io/github/downloads/raimohan/Piko/total?label=downloads&amp;color=3478cc"></a>
</p>

<p align="center">
  <strong>Open-source voice typing for Android, Windows and macOS</strong><br>
  Speak in English, Hindi or Hinglish. Correct yourself halfway through a sentence.<br>
  Piko puts your final wording at the cursor.
</p>

<p align="center">
  <a href="#getting-started">Get started</a> &nbsp;·&nbsp;
  <a href="#piko-keyboard">Keyboard</a> &nbsp;·&nbsp;
  <a href="docs/screenshots/README.md">Screenshots</a> &nbsp;·&nbsp;
  <a href="docs/privacy.md">Privacy</a> &nbsp;·&nbsp;
  <a href="#build-from-source">Build</a> &nbsp;·&nbsp;
  <a href="CHANGELOG.md">Changelog</a>
</p>

<p align="center">
  <a href="https://github.com/raimohan/Piko/releases/download/android-v1.3.1/Piko-Android.apk"><img src="docs/brand/android.svg" width="31%" alt="Download Android 1.3.1 for Android 10 or later"></a>
  <a href="https://github.com/raimohan/Piko/releases/download/android-v1.3.1/Piko-Windows-x64.msi"><img src="docs/brand/windows.svg" width="31%" alt="Download Windows 1.2.1 for Windows 10 or 11, x64"></a>
  <a href="https://github.com/raimohan/Piko/releases/download/android-v1.3.1/Piko-macOS-Universal.zip"><img src="docs/brand/macos.svg" width="31%" alt="Download macOS 1.2.1 for macOS 13.3 or later"></a>
</p>

<p align="center">
  <sub><a href="https://github.com/raimohan/Piko/releases/tag/android-v1.3.1">Release notes</a> &nbsp;·&nbsp; Test builds &nbsp;·&nbsp; Android <b>1.3.1</b> &nbsp;·&nbsp; Windows and Mac <b>1.2.1</b> &nbsp;·&nbsp; <a href="https://github.com/raimohan/Piko/releases/download/android-v1.3.1/SHA256SUMS.txt">SHA-256</a> &nbsp;·&nbsp; <a href="Installers/README.txt">Signing notes</a></sub>
</p>

## Change your mind mid-sentence

In **Smart** mode, Piko reads the whole dictation before it edits. It can retract a plan, correct a number and keep the details you still meant.

| You say | Piko can write |
| --- | --- |
| “I’ll come tomorrow. I’m busy today. Wait, I can come today instead.” | I’ll come today. |
| “Main kal aaunga… nahi, ruko, aaj aaunga.” | Main aaj aaunga. |
| “Riya will come Friday. Book four seats, sorry, five. Maybe Dev will join.” | Riya will come Friday. Book five seats. Maybe Dev will join. |

These examples show the intended edits. Check names, dates and amounts before sending.

<p align="center">
  <a href="docs/screenshots/windows-result.png"><img src="docs/screenshots/windows-result.png" width="73%" alt="Compare a polished message with the original transcript on Windows"></a>
  <a href="docs/screenshots/android-home.png"><img src="docs/screenshots/android-home.png" width="23%" alt="Piko on Android with separate options for the floating mic and keyboard"></a>
</p>

## Getting started

Install a [test build](https://github.com/raimohan/Piko/releases/tag/android-v1.3.1). Voice typing needs a [Groq API key](https://console.groq.com/keys), an internet connection and microphone access. Add the key in Piko’s settings. There is no Piko account. **Ordinary keyboard typing works offline without an API key.**

| Platform | Dictate in another app |
| --- | --- |
| [Android 10+](android/README.md) | Enable **Piko Keyboard** and tap its mic, or turn on **Floating mic** and keep your usual keyboard. Tap ✓ to finish. |
| [Windows 10 / 11 · x64](windows/README.md) | Click a text box. Press <kbd>Ctrl</kbd> + <kbd>Alt</kbd> + <kbd>Space</kbd> to start and again to finish. |
| [macOS 13.3+ · Intel and Apple silicon](macos/README.md) | Grant Piko Accessibility access. Focus a text box and press <kbd>Control</kbd> + <kbd>Option</kbd> + <kbd>Space</kbd> to start or stop. |

The Windows MSI is unsigned. The Mac app has an ad hoc signature and lacks Apple notarization. Your computer may block these test builds. See the [installation notes](Installers/README.txt).

## Piko Keyboard

Open **Piko → Piko Keyboard → Enable Piko Keyboard**. Turn Piko on in Android settings, return to the app and tap **Choose Piko Keyboard**. You can use the keyboard mic without granting overlay or Accessibility access.

<p align="center">
  <a href="docs/screenshots/android-voice-keyboard.png"><img src="docs/screenshots/android-voice-keyboard.png" width="48%" alt="Piko Keyboard recording a voice message"></a>
  <a href="docs/screenshots/android-hindi.png"><img src="docs/screenshots/android-hindi.png" width="48%" alt="The Hindi keyboard with Devanagari vowel signs"></a>
</p>

- **Switch languages.** Tap the globe for English or Hindi. Slide on the spacebar to move the cursor, or hold it to switch keyboards.
- **Personalise the keys.** Choose AMOLED, Light, System or the app theme. Adjust height, accents, one-handed layout, the number row, sound and haptics.
- **Paste a screenshot.** Open **Clipboard → Show recent screenshots**. With permission, up to 12 screenshots from the last 24 hours appear below your copied text. Tap to paste or hold for Copy and Share.
- **Send a reaction.** Search emoji and 55 bundled GIFs offline, or add your own animation with **GIFs → +**.

<p align="center">
  <a href="docs/screenshots/android-clipboard.png"><img src="docs/screenshots/android-clipboard.png" width="48%" alt="Copied text and recent screenshots in Clipboard"></a>
  <a href="docs/screenshots/android-gif-picker.png"><img src="docs/screenshots/android-gif-picker.png" width="48%" alt="Piko’s searchable offline GIF picker"></a>
</p>

[Keyboard guide](android/README.md) · [All screenshots](docs/screenshots/README.md) · [Photo access and privacy](docs/privacy.md#android-keyboard)

## Make it sound like you

Switch between **Smart**, **Casual**, **Formal**, **List** and **Verbatim**. Choose Auto, English, Hindi in Devanagari or Hinglish in Latin script. Save a preferred spelling such as **Shriya** to help with similar pronunciations. For a recurring mistake, map an exact spoken alias like “ray tube” to **RaiTube** in Dictionary.

<p align="center">
  <a href="macos/docs/Themes.png"><img src="macos/docs/Themes.png" width="73%" alt="Mac theme settings in dark mode"></a>
  <a href="docs/screenshots/android-dictionary.png"><img src="docs/screenshots/android-dictionary.png" width="23%" alt="Preferred spellings on Android"></a>
</p>

<details>
<summary><strong>Why did a dictation open in Piko?</strong></summary>

Starting inside Piko opens the review screen. For another app, put the cursor in the destination and start from the keyboard mic, floating mic or desktop shortcut. Keep that field focused until processing finishes.

On desktop, certain editors can prevent direct insertion. Check **Insert at cursor** and, on Mac, Accessibility permission. If Piko cannot confirm the destination, copy the result from review. The desktop builds here still have this limitation.

</details>

<details>
<summary><strong>What does Piko send to Groq?</strong></summary>

Groq’s Whisper Large v3 Turbo receives audio and spelling hints. Smart editing sends the transcript, style instructions and dictionary hints to GPT-OSS 120B. Piko can request one revision or use GPT-OSS 20B as a fallback. Existing text from the destination, keyboard taps and screenshots stay out of these requests.

Each device can keep up to 80 dictations locally. You can disable saving or clear History. See [data and permissions](docs/privacy.md).

</details>

## Build from source

| Project | Implementation | Guide |
| --- | --- | --- |
| [Android](android/) | Java, native views, input method and floating mic | [Gradle and JDK 17](android/README.md#build-and-test) |
| [Windows](windows/) | C#, WinForms, WebView2 and WiX | [App and installer](windows/README.md#build-and-test) |
| [macOS](macos/) | Objective-C, AppKit and WebKit | [Universal app](macos/README.md#build-on-a-mac) |
| [Website](website/) | HTML, CSS and JavaScript | [Local preview](website/README.md) |

Run `python3 tools/check_project.py` to verify the repository and `python3 tools/build_site.py` to assemble the standalone website. The [contribution guide](CONTRIBUTING.md) covers tests. See [releases](docs/releases.md) before publishing an update.

---

<p align="center">
  An open-source alternative to Wispr Flow by <a href="https://github.com/raimohan"><strong>@raimohan</strong></a>.<br>
  <sub><a href="LICENSE">MIT license</a> &nbsp;·&nbsp; <a href="NOTICE.md">Third-party notices</a> &nbsp;·&nbsp; <a href="https://github.com/raimohan/Piko/issues">Report an issue</a></sub>
</p>

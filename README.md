<p align="center">
  <img src="windows/UI/piko.png" width="80" alt="">
</p>

<h1 align="center">Piko</h1>

<p align="center">
  Voice typing for Android and Windows. An open-source alternative to Wispr Flow.<br>
  Built by <a href="https://github.com/raimohan">@raimohan</a>
</p>

<p align="center">
  <a href="https://github.com/raimohan/Piko/releases">Releases</a> ·
  <a href="docs/screenshots/README.md">Screenshots</a> ·
  <a href="docs/privacy.md">Privacy</a> ·
  <a href="CONTRIBUTING.md">Contribute</a>
</p>

<p align="center">
  <img src="docs/screenshots/windows-home.png" width="73%" alt="Piko on Windows with the dictation button, keyboard shortcut and an example correction">
  &nbsp;
  <img src="docs/screenshots/android-dark.png" width="23%" alt="Piko on Android in the dark theme with a violet accent">
</p>

## Change your mind mid-sentence

> “I’ll come tomorrow. Wait, I can come today instead.”

In **Natural** mode, Piko can turn that into **“I’ll come today.”** The editor reads the whole recording before deciding what changed. “Maybe today” is still a possibility. You can compare the original transcript with the edit before copying it.

## Start typing by voice

Get the file for your device from [GitHub Releases](https://github.com/raimohan/Piko/releases). Open Piko, enter a personal [Groq API key](https://console.groq.com/keys) and allow microphone access. Piko has no sign-in. Dictation requires internet access and uses your Groq quota.

| Device | Install | Dictate in another app |
| --- | --- | --- |
| [Android 10 or later](android/README.md) | `Piko-Android.apk` | Enable **Floating mic**, choose an insertion mode and tap the mic. Tap ✓ to finish. |
| [Windows 10 or 11, x64](windows/README.md) | `Piko-Windows-x64.msi` | Place the cursor in a text field. Press **Ctrl + Alt + Space** to start and again to finish. |

Try your first recording inside Piko to review the text. Recordings stop after three minutes. Piko leaves sending the message to you.

## Teach Piko a name

In **Dictionary**, save **Shriya** as the preferred spelling. If the transcript says “Shreeya”, Piko can suggest your spelling to the editor. If two entries sound alike, the matcher withholds the suggestion. For a recurring mistake, add an explicit alias such as **“ray tube” → RaiTube**.

The editor also uses sentence context for unfamiliar names and technical terms. It can still guess wrong, especially with short names. Check names, numbers and dates before sending.

<p align="center">
  <img src="docs/screenshots/android-home.png" width="29%" alt="Android home screen in light mode">
  &nbsp;
  <img src="docs/screenshots/android-dictionary.png" width="29%" alt="Preferred spellings and spoken aliases">
  &nbsp;
  <img src="docs/screenshots/android-themes.png" width="29%" alt="Dark theme, Jade accent and black recording bar">
</p>

## Choose how it writes

- **Language** — Auto, English, Hindi in Devanagari or Hinglish in Latin letters.
- **Style** — Natural, Casual, Formal, List or Verbatim. Verbatim keeps false starts and skips pronunciation guesses. Saved spellings and script conversion can still apply.
- **Appearance** — Follow the system or choose Light or Dark. Pick one of eight accents. The floating recording bar stays black.
- **History** — Keep up to 80 dictations on the device, or turn off saving. The phone and PC have separate dictionaries and histories.

## How it works

Groq runs Whisper Large v3 Turbo for transcription and GPT-OSS 20B for editing. Audio and spelling hints go directly to Groq. When editing is needed, the transcript and dictionary go there too. If editing fails, Piko returns the transcript for review. See [data and permissions](docs/privacy.md).

The apps check [raimohan/Piko](https://github.com/raimohan/Piko/releases) for a newer stable release on startup and every five minutes while active. Android checks with the app open. Windows also checks in the tray. Open **Settings → Check for updates** to check now. The banner opens the release page so you can review and install the update yourself.

## Build and contribute

| Project | Main code | Build and test |
| --- | --- | --- |
| Android | [Java and Android views](android/app/src/main/java/in/piko/voice) | [Gradle and JDK 17](android/README.md#build-and-test) |
| Windows | [C# host](windows/src) and [WebView2 interface](windows/UI) | [.NET and WiX](windows/README.md#build-and-test) |

See [Contributing](CONTRIBUTING.md) for the checks to run and [Publishing a release](docs/releases.md) for signing and versioning.

Piko is [MIT licensed](LICENSE). [Third-party notices](NOTICE.md) cover bundled components. This is an independent project by [@raimohan](https://github.com/raimohan).

# Data and permissions

[Back to Piko](../README.md)

## When you dictate

Piko starts the microphone only when you begin a recording. Voice processing is online. The apps connect directly to Groq using the key saved on that device. There is no Piko account or Piko relay server.

| Request | Data sent | Purpose |
| --- | --- | --- |
| Groq transcription | Audio, language choice where applicable, and a limited list of preferred spellings | Whisper Large v3 Turbo produces the initial transcript |
| Groq editing | Transcript, language and style instructions, dictionary entries and any pronunciation hints | GPT-OSS 120B, with 20B as a fallback, edits the wording or converts the script |
| GitHub release check | A public request for the latest release with a platform user agent | Compare the published version with the local one |

If an edit looks like an unresolved correction, Piko may submit the same transcript once more. It never resends the audio for an editing retry.

Verbatim mode skips the editor except for Hinglish script conversion. The dictionary can contain sensitive names. Do not save terms you would be uncomfortable sharing with the transcription or editing service. Turning off local history does not change these requests. See [Groq data controls](https://console.groq.com/docs/your-data) and [usage limits](https://console.groq.com/docs/rate-limits).

## What stays on the device

**Android.** The app encrypts the Groq key using a key held in Android Keystore. History, preferences and the dictionary are in app-private storage. Audio is temporarily cached during recording and upload. Piko removes clips after transcription, cancellation or expiry of the retry window, and clears abandoned clips on its next launch.

**Windows.** The profile in `%LOCALAPPDATA%\Piko\Voice` is protected with DPAPI for the current user. It includes the key, settings, history and dictionary. Audio stays in memory during processing and for a limited retry period. The latest result can remain in memory for review until Piko exits. Uninstalling leaves the local profile in place. To remove it, quit from the tray and delete that folder.

**macOS.** The API key is stored in Keychain. The dictionary, preferences and history are plaintext in the user’s Application Support folder. A temporary audio file is removed when recording stops. A failed upload can be held in memory for up to one minute.

Each device keeps up to 80 original and edited texts in History. Turning off saving stops new entries. Use **Clear history** to remove saved ones. The dictionary and key have separate removal controls. A key exposed in a chat, screenshot or public repository should be revoked in [Groq Console](https://console.groq.com/keys).

## Android keyboard

The input method sends typed characters to the selected app through Android’s input connection. It can read nearby text and selection state locally for spacing, correction and deletion. Suggestions use a bundled word list and the local dictionary. Microphone access is independent of keyboard activation. The keyboard works without Accessibility and overlay permissions.

Opening **Clipboard** reads the current system clipboard item. Piko masks clips that the source marks sensitive. The optional **Recent screenshots** feature requests image access on Android 13 and later, or shared storage read access on Android 10–12. With full access Piko can read photos, though its screenshot query filters by folder, filename and date. Where Android offers limited access, you can choose individual screenshots instead.

Only an open Clipboard panel checks for new captures. It displays up to 12 matching screenshots from the previous 24 hours. Turning off the feature stops these checks. Revoke photo access separately in Android settings. Screenshots stay out of Groq requests. Ordinary typing, suggestions, clipboard contents and screenshots do not enter dictation history.

The keyboard hides screenshot suggestions and skips saving voice history and emoji recents when an editor requests private input. Recognised password fields disable voice, predictions and media panels. The destination app controls these field flags.

On paste or share, Piko grants the chosen app read access to the selected image. If the target requires a different format, Piko can create a PNG or JPEG copy. Converted images and outgoing GIFs use temporary app cache files. The next cache write removes files older than a day. Imported GIFs remain in the app until removed. Using **Copy** puts the chosen image on the system clipboard.

## Working in other apps

- Android's optional Accessibility service reads the selected field and cursor locally to insert text. The separate overlay mode needs permission to draw over apps and uses the clipboard. Either mode can be disabled in Piko.
- Windows uses UI Automation to verify the destination. It can temporarily use the clipboard to paste text and restore simple clipboard text when possible. Clipboard history and other clipboard tools may retain copies.
- The Mac app uses Accessibility for supported fields and may send Command-V to the original process. It briefly uses the clipboard and restores it only if unchanged. Clipboard history software may retain copies.
- Existing field contents are not included in requests to Groq. All apps skip detected password fields. Check the destination before dictating sensitive information.

## Update checks

**Settings → Check automatically** controls periodic requests to GitHub. You can still use **Check for updates** manually. The update client sends no Groq key, dictations or dictionary entries. GitHub can see connection metadata such as the IP address. Selecting an update opens the release in your browser. Piko does not install software in the background.

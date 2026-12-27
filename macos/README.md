# Piko for Mac

Dictate a message, change your mind mid-sentence, and review the final wording. Piko uses the same bird, typeface and writing modes as the Windows app. It runs as a macOS application with a menu bar item, global shortcut and movable recording panel.

**Test build 1.2.1** · macOS 13.3+ · Apple silicon and Intel · [raimohan/Piko](https://github.com/raimohan/Piko)

![Piko home view](docs/Home.png)

## Build on a Mac

Use the Xcode Command Line Tools with a macOS 14 or newer SDK. Open Terminal in this directory and run

```sh
bash build.sh
open build/Piko.app
```

The script compiles both architectures, embeds the local UI and licenses, signs ad hoc, and runs Apple's `codesign --verify --strict`. It creates `build/Piko.app` and `build/Piko-macOS-Universal.zip`. Building requires no Groq key or JavaScript packages.

The downloadable test build was cross-compiled on Linux with Clang 19, the macOS 14.4 SDK, LLD, and apple-codesign. The Mac script uses Apple's local toolchain. The test build has an ad hoc signature without an Apple Developer ID or notarization. Gatekeeper can prevent a downloaded copy from launching. Keep Gatekeeper enabled. Use the local source build for development.

## Dictate

1. Open **Settings → Groq key**. Save a personal key from [Groq Console](https://console.groq.com/keys).
2. Click **Start dictation**, allow microphone access, and speak. Click **Done**. Review the result and switch to **Original** to check the transcript.
3. In another app, press **Control + Option + Space** to start and finish. Pick another shortcut in Settings if the combination is taken. The floating bar shows elapsed time and audio levels. Its × button cancels the current take.
4. **Insert at cursor** starts enabled after upgrading from 1.2.0. Allow Piko in **System Settings → Privacy & Security → Accessibility**. To review every recording, turn insertion off. If you start inside Piko, finish with the global shortcut while a supported external text box has focus to type there. Piko checks the original application, writable field, and insertion point. It skips detected password fields and nonempty selections. If direct writing is unavailable, Piko can post Command-V to the original app. It temporarily uses the clipboard and restores the previous items if unchanged. Clipboard managers may retain pasted text. Some editors omit the caret range, so Piko can only check the same focused field and exposed selection information. If the destination cannot be verified, review the result in Piko.
5. Turn on **Floating mic** to keep a draggable control above other windows. Right-click it to hide it. Closing the main window leaves the menu bar item active. Choose **Quit Piko** or press **Command + Q** to exit.

Piko uses the default system microphone. Select it in **System Settings → Sound → Input**. Allow up to three minutes per take. If a network error interrupts an upload, retry from the review window within a minute.

## Speech and corrections

| Step | Behavior |
| --- | --- |
| Transcription | Groq `whisper-large-v3-turbo` receives a mono AAC recording and a short list of preferred spellings. |
| Editing | Groq `openai/gpt-oss-120b` receives the transcript, editing instructions, and dictionary. Smart, Casual, Formal and List modes preserve the final clear correction. |
| Verbatim | Skips editing unless Hinglish needs transliteration. Saved word replacements still apply. |
| Dictionary | Up to 100 pronunciations and preferred spellings. Unambiguous sound matches are suggestions to the editor. |
| Recovery | An obvious echo of a correction triggers one more editing attempt. If the main editor is unavailable, Piko can use GPT-OSS 20B. Up to two editing calls may count against your quota. An unresolved edit returns to review. A retry leaves the old text field alone. |

For example, “I’ll come tomorrow. Wait, I can come today instead” should become “I’ll come today.” This is an intended result. Models can still mishear names or change meaning. Review the result before sending.

## Privacy and updates

- The local WebKit view uses bundled files with network access disabled in its content security policy. Native code contacts Groq for speech processing and GitHub for optional update checks. There is no Piko account or bundled credential. Groq usage limits and charges depend on the user's account.
- The Groq key lives in Keychain under `in.piko.mac.groq`. Remove it in Settings. Never put a key in the repository.
- Settings, the dictionary and up to 80 history entries live in `~/Library/Application Support/in.piko.mac/profile.json`. This file is local plaintext with user-only permissions. Turning off history stops future saves. Clear earlier entries separately.
- A temporary M4A file is removed after recording. Interrupted uploads can remain in memory for up to a minute. On launch, Piko also clears abandoned recording files in its own folder.
- When enabled, checks run at startup and every five minutes while running. The app compares numeric stable tags from [GitHub Releases](https://github.com/raimohan/Piko/releases) and opens the release page on request. The notice applies to the whole repository. Check for a Mac asset before downloading. There is no automatic installer.

## Code map

| Path | Purpose |
| --- | --- |
| `Sources/App.m` | Application lifecycle, WebKit bridge, menus and hotkeys |
| `Sources/Panel.m` | Nonactivating AppKit recording panel and level animation |
| `Sources/Speech.m` | Audio, Keychain, HTTPS requests and release checks |
| `Sources/Insertion.m` | Capture and verify the focused field, direct insertion and temporary paste |
| `UI/rules.js` | Correction instructions, spelling hints and version comparison |
| `UI/mac.js` | Recording state, cancellation, retry and settings |
| `UI/app.js` | Local interface, review, history, themes and dictionary |

## Checks

Run the offline rules and simulated host tests with Node.js 20+.

```sh
node --test Tests/core.test.js
cc -Wall -Wextra Tests/field_test.c -o /tmp/piko-field-test && /tmp/piko-field-test
```

The optional browser check uses Python 3 and Playwright. It supplies a simulated host, blocks HTTPS, checks four sizes, and writes interface previews to `build/previews`.

```sh
python3 -m pip install playwright
python3 -m playwright install chromium
python3 Tests/check_ui.py
```

The included images are browser renders of the local interface. The offline tests do not exercise a real microphone, a live API, Apple's permission dialogs, or macOS window behavior.

Before publishing, test on Apple silicon and Intel. Check the first-run prompt, microphone denial, Keychain persistence, recording while the window is closed, changes of focus in TextEdit, selecting text during a recording, cancelling a take, and an interrupted upload. Verify a live correction in each language. For public distribution use your own Developer ID, enable the appropriate hardened runtime audio permission, sign, [notarize and staple](https://developer.apple.com/documentation/security/notarizing-macos-software-before-distribution), then verify the downloaded build on a clean Mac.

![Dark theme with Jade accent](docs/Themes.png)

## Credits

[raimohan](https://github.com/raimohan) · [MIT](LICENSE). Font and icon notices are in `Resources`.

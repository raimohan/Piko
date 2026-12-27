Piko test builds   /   Android 1.3.1   /   Windows and macOS 1.2.1

Android 10 or newer
Open Piko-Android.apk. It uses the application ID and signing identity from
the previous personal build. The launcher shows Piko. If you already have
important dictations, copy them before uninstalling or switching signers.

Keyboard setup
Choose Piko Keyboard on Home. Enable it in Android settings, then return
to Piko and choose the keyboard. Typing works offline. Voice requires a
personal Groq key and microphone access. For recent screenshots open the
keyboard Clipboard and choose Show recent screenshots. Photo access is
optional. You can still use the separate floating mic.

Windows 10 or 11, x64
Quit Piko from the tray before installing Piko-Windows-x64.msi. The MSI is
unsigned and may show an unknown-publisher warning. The app needs .NET
Framework 4.8 and Microsoft Edge WebView2 Runtime.

macOS 13.3 or later, Apple silicon or Intel
Quit the current copy of Piko. Extract Piko-macOS-Universal.zip and move
Piko.app to Applications. The Mac test build has an ad hoc signature and
no Apple notarization. Gatekeeper may block it. The source folder contains
instructions to build locally using macOS and Xcode Command Line Tools.
Allow Piko under System Settings → Privacy & Security → Accessibility.
Place the cursor in a text box, then press Control + Option + Space to
start and finish. Insert at cursor starts enabled in this update.

First use
Open Piko, enter your own Groq API key under Settings and grant microphone
access. No credentials are bundled. Dictation requires an internet connection.
Use Settings > Check for updates to look for a newer GitHub release.

Source and public releases
Source directories are android, windows, macos and website at the repository
root. The screenshot gallery is in docs/screenshots. The update screenshots
use sample releases. Publishing a stable GitHub release is a separate step.

For the first public Android release, sign from source using a long-lived
keystore that you own and can back up. This personal test signing key is
not included. Changing the signing key prevents in-place Android upgrades.
See docs/releases.md for release procedures and version numbers.

The Windows MSI was cross-built from the supplied project using the .NET
SDK and wixl. The installer includes cleanup for the optional startup link.
The Android package was compiled with SDK 36 and signed with apksigner.
These builds have not been tested on a physical device. Check the three file
hashes in SHA256SUMS.txt to detect archive corruption.


Choose Smart in Writing style for grammar, word choice and self-corrections.
The editor uses Groq GPT-OSS 120B, with a 20B fallback. It can make one extra
editing request if the first answer fails or echoes an obvious false start.
Check names, amounts and commitments before sending. Select Verbatim when you
want a literal transcript. No Groq key is bundled.

Offline checks used simulated service responses. Native insertion, microphone
access, live voice quality and upgrades still need real-device checks.

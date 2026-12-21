Piko 1.2.0   /   Personal install files

Android 10 or newer
Open Piko-Android.apk. It uses the application ID and signing identity from
the previous personal build. The launcher shows Piko. If you already have
important dictations, copy them before uninstalling or switching signers.

Windows 10 or 11, x64
Quit Piko from the tray before installing Piko-Windows-x64.msi. The MSI is
unsigned and may show an unknown-publisher warning. The app needs .NET
Framework 4.8 and Microsoft Edge WebView2 Runtime.

First use
Open Piko, enter your own Groq API key under Settings and grant microphone
access. No credentials are bundled. Dictation requires an internet connection.
Use Settings > Check for updates to look for a newer GitHub release.

Source and public releases
Use the contents of the adjacent Piko folder as the GitHub repository root,
including .github and .gitignore. Keep this Installers folder out of Git.
The screenshot gallery is in Piko/docs/screenshots. The update screenshots
use a sample release.

For the first public Android release, sign from source using a long-lived
keystore that you own and can back up. This personal test signing key is
not included. Changing the signing key prevents in-place Android upgrades.
See Piko/docs/releases.md for both release procedures and version numbers.

The Windows MSI was cross-built from the supplied project using the .NET
SDK and wixl. The installer includes cleanup for the optional startup link.
The Android package was compiled with SDK 36 and signed with apksigner.
These builds have not been tested on a physical device. Check the two file
hashes in SHA256SUMS.txt to detect archive corruption.

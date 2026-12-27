# Publishing a release

[Back to Piko](../README.md) · [Releases](https://github.com/raimohan/Piko/releases)

### Current builds

Android is at **1.3.1**. Windows and macOS are at **1.2.1**. The apps share [one stable release feed](https://api.github.com/repos/raimohan/Piko/releases/latest). Marking an Android-only release as the latest stable version would also prompt desktop users.

The [Android 1.3.1 preview](https://github.com/raimohan/Piko/releases/tag/android-v1.3.1) includes the Windows and Mac 1.2.1 installers for convenience. For a new Android version with fresh release notes, run **Actions → Draft Android preview → Run workflow** on `main` after the checks pass. The [manual workflow](../.github/workflows/android-preview.yml) verifies the APK and prepares an unpublished Android prerelease using an `android-v` tag with the installer, checksum and [Android notes](notes/android-1.3.1.md). Review it in GitHub Releases. Keep the prerelease flag on and leave Latest off if you decide to publish. Pushing commits alone does not create a release or trigger notifications.

Run `python3 tools/check_project.py android-v1.3.1` locally. With Android Build Tools 36.0.0 on PATH, `python3 tools/check_apk.py` verifies the signature, SDK levels and package. This project pins the public signing fingerprint for its bundled builds. Forks that use a different key should update that fingerprint deliberately.

### Next shared stable release

All three builds need the same version before using a standard stable tag.

## 1. Prepare the version

Use three numbers, for example `1.4.0`. Change all of the following together.

| File | Change |
| --- | --- |
| [android/app/build.gradle](../android/app/build.gradle) | Set `versionName` and increment `versionCode`. Keep `in.piko.dictation`. |
| [windows/Piko.csproj](../windows/Piko.csproj) | Set `Version`. |
| [windows/Assets/app.manifest](../windows/Assets/app.manifest) | Set the four-part version, for example `1.4.0.0`. |
| [windows/Installer/Piko.wxs](../windows/Installer/Piko.wxs) | Update `Product/@Version` and generate a **new** `Product/@Id`. Preserve `UpgradeCode`. |

Update the version displayed in `website/index.html` and the release notes in [CHANGELOG.md](../CHANGELOG.md). Replace the three test builds in `Installers/` and regenerate `SHA256SUMS.txt` from that folder. Update `macos/Info.plist` with the same short version and an incremented build number.

Run `python tools/check_project.py` from the repository root. Pass a tag such as `v1.4.0` as the argument to also verify the intended release tag. Run all three platforms' tests and check the previous installer upgrades correctly on a real device.

## 2. Build the installers

**Android.** Open `android/` in Android Studio. Use **Generate Signed Bundle / APK** and choose **APK**, the app module and the release variant. Choose a private release keystore that the maintainer controls. Back it up securely outside Git. Keep the same signing identity for every public release. If the installed APK was signed with a different key, Android requires a separate installation or uninstalling first, which deletes local data. Export or copy important text first. Rename the signed file `Piko-Android.apk`. Verify it with `apksigner verify --verbose --print-certs Piko-Android.apk` and compare the signing fingerprint with the previous release.

**Windows.** In `windows/` run `.\Build.ps1 -Test -Installer`. The result is `artifacts\Piko-Windows-x64.msi`. Use a trusted publisher certificate for public distributions. If you sign the executable, do so before linking the MSI, then sign the completed package. Quit Piko from the tray before testing an upgrade.

**Mac.** Build with [the Mac instructions](../macos/README.md), then sign with Developer ID and notarize before public distribution. Use `Piko-macOS-Universal.zip` as the asset name.

## 3. Publish together

1. Create a release in [raimohan/Piko](https://github.com/raimohan/Piko/releases/new) from the tested commit. Use a tag matching the builds, such as `v1.4.0`.
2. Add release notes, `Piko-Android.apk`, `Piko-Windows-x64.msi` and `Piko-macOS-Universal.zip`. Include a `SHA256SUMS.txt` generated from the **final** assets. On Linux use `sha256sum Piko-Android.apk Piko-Windows-x64.msi Piko-macOS-Universal.zip > SHA256SUMS.txt`.
3. Publish as a stable release and mark it **Latest**. The clients share one feed and compare the version tag. All platform assets should be available before publishing.
4. In an older installation, select **Settings → Check for updates**. Open the banner and confirm the correct release page. The new build should show no upgrade offer for its own version.

## What the clients check

Checks run on opening the app, then about every five minutes while Android is in the foreground or a desktop app is running, including the Windows tray or Mac menu bar. Android resumes the schedule on return. A disabled automatic check, unavailable network, GitHub rate limit or a closed app can delay the notice.

Versions are compared numerically. Drafts, prereleases and unsupported tag formats are ignored. No published stable release is a normal state. Network failures preserve the last known valid version. The clients construct the release link from the repository and validated tag. They do not run code from the response.

Fork maintainers should change the feed and web link in [Releases.java](../android/app/src/main/java/in/piko/voice/Releases.java) and [Releases.cs](../windows/src/Releases.cs) as well as [Speech.m](../macos/Sources/Speech.m) and [App.m](../macos/Sources/App.m). Update the tests before distributing a fork.

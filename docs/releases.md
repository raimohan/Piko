# Publishing a release

[Back to Piko](../README.md) · [Releases](https://github.com/raimohan/Piko/releases)

Android and Windows share a version and a release page. Both clients read [the latest stable release](https://api.github.com/repos/raimohan/Piko/releases/latest). A branch push, a tag by itself or a draft does not trigger an update.

## 1. Prepare the version

Use three numbers, for example `1.2.1`. Change all of the following together.

| File | Change |
| --- | --- |
| [android/app/build.gradle](../android/app/build.gradle) | Set `versionName` and increment `versionCode`. Keep `in.piko.dictation`. |
| [windows/Piko.csproj](../windows/Piko.csproj) | Set `Version`. |
| [windows/Assets/app.manifest](../windows/Assets/app.manifest) | Set the four-part version, for example `1.2.1.0`. |
| [windows/Installer/Piko.wxs](../windows/Installer/Piko.wxs) | Update `Product/@Version` and generate a **new** `Product/@Id`. Preserve `UpgradeCode`. |

Run `python tools/check_project.py` from the repository root. Pass a tag such as `v1.2.1` as the argument to also verify the intended release tag. Run both platforms' tests and check the previous installer upgrades correctly on a real device.

## 2. Build the installers

**Android.** Open `android/` in Android Studio. Use **Generate Signed Bundle / APK** and choose **APK**, the app module and the release variant. Choose a private release keystore that the maintainer controls. Back it up securely outside Git. Keep the same signing identity for every public release. If the installed APK was signed with a different key, Android requires a separate installation or uninstalling first, which deletes local data. Export or copy important text first. Rename the signed file `Piko-Android.apk`. Verify it with `apksigner verify --verbose --print-certs Piko-Android.apk` and compare the signing fingerprint with the previous release.

**Windows.** In `windows/` run `.\Build.ps1 -Test -Installer`. The result is `artifacts\Piko-Windows-x64.msi`. Use a trusted publisher certificate for public distributions. If you sign the executable, do so before linking the MSI, then sign the completed package. Quit Piko from the tray before testing an upgrade.

## 3. Publish both together

1. Create a release in [raimohan/Piko](https://github.com/raimohan/Piko/releases/new) from the tested commit. Use a tag matching the builds, such as `v1.2.1`.
2. Add release notes, `Piko-Android.apk` and `Piko-Windows-x64.msi`. Include a `SHA256SUMS.txt` generated from the **final** assets. On Linux use `sha256sum Piko-Android.apk Piko-Windows-x64.msi > SHA256SUMS.txt`.
3. Publish as a stable release and mark it **Latest**. The clients share one feed and compare the version tag. Both platform assets should be available before publishing.
4. In an older installation, select **Settings → Check for updates**. Open the banner and confirm the correct release page. The new build should show no upgrade offer for its own version.

## What the clients check

Checks run on opening the app, then about every five minutes while Android is in the foreground or the Windows app is running, including the tray. Android resumes the schedule on return. A disabled automatic check, unavailable network, GitHub rate limit or a closed app can delay the notice.

Versions are compared numerically. Drafts, prereleases and unsupported tag formats are ignored. No published stable release is a normal state. Network failures preserve the last known valid version. The clients construct the release link from the repository and validated tag. They do not run code from the response.

Fork maintainers should change the feed and web link in [Releases.java](../android/app/src/main/java/in/piko/voice/Releases.java) and [Releases.cs](../windows/src/Releases.cs) and update the tests before distributing a fork.

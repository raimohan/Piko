# Piko for Windows

[Project](../README.md) · [Screenshots](../docs/screenshots/README.md#windows) · [Permissions and data](../docs/privacy.md)

Run `Piko-Windows-x64.msi` on 64-bit Windows 10 or 11. The installer adds Piko to the Start menu, desktop and installed apps for your Windows user. The app requires .NET Framework 4.8 and the [Microsoft Edge WebView2 Runtime](https://developer.microsoft.com/microsoft-edge/webview2/#download-section).

Open **Piko** and click **Start dictation** to save your [Groq key](https://console.groq.com/keys). In **Settings → Microphone**, choose an input and check microphone access for desktop apps.

## Everyday controls

| Action | Control |
| --- | --- |
| Start or finish dictation in another app | **Ctrl + Alt + Space**, configurable in Settings |
| Discard a recording | **Esc** or the cross |
| Dictate with the mouse | Enable **Floating mic**, click the mic, then click ✓ |
| Reopen Piko | Click the bird in the system tray |
| Review the last text or quit | Right-click the tray icon |

Closing the main window leaves Piko in the tray. Launch at sign-in is optional. If a field changes, is elevated or blocks insertion, review the result in Piko and copy it manually. Check that it was not already inserted before pasting again.

## Build and test

Use the .NET 8 SDK and the .NET Framework 4.8 developer pack. Run these commands in PowerShell from this directory. The first build restores pinned NuGet dependencies.

```powershell
.\Build.ps1 -Test
.\bin\Release\net48\Piko.exe
```

Keep the adjacent DLLs, configuration file, `UI` and `Licenses` with the executable. For an installer, put WiX 3.14 `candle.exe` and `light.exe` on PATH and run `.\Build.ps1 -Installer`. Output goes to `artifacts\Piko-Windows-x64.msi`. See [the release guide](../docs/releases.md) before publishing.

The UI checks use Python and Playwright. They simulate the host and write screen captures to `artifacts/previews`.

```powershell
python -m pip install playwright
python -m playwright install chromium
python Tests/check_interface.py
```

## Code map

[The C# host](src) owns the microphone, keyboard shortcut, floating window, tray, profile and network calls. [The interface](UI) uses local HTML, CSS and JavaScript served through a WebView2 virtual host. [Installer/Piko.wxs](Installer/Piko.wxs) defines the per-user MSI.

"""Check release metadata and documentation from a clean source tree."""

import argparse
import plistlib
import hashlib
from pathlib import Path
import re
import zipfile
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "android"
WINDOWS = ROOT / "windows"


def require(condition, explanation):
    if not condition:
        raise SystemExit(explanation)


def gradle_value(field):
    source = (ANDROID / "app/build.gradle").read_text(encoding="utf-8")
    value = re.search(rf"^\s*{field}\s+['\"]?([\w.]+)", source, re.MULTILINE)
    require(value, f"Missing {field} in Android build file")
    return value.group(1)


def metadata(tag):
    version = gradle_value("versionName")
    require(re.fullmatch(r"\d+\.\d+\.\d+", version), "Expected major.minor.patch")
    require(int(gradle_value("versionCode")) > 0, "Android versionCode must be positive")
    labels = ET.parse(ANDROID / "app/src/main/res/values/styles.xml")
    require(labels.findtext("string[@name='app_name']") == "Piko", "Check launcher name")
    mac = plistlib.loads((ROOT / "macos/Info.plist").read_bytes())
    android_version = version
    version = mac["CFBundleShortVersionString"]
    require(re.fullmatch(r"\d+\.\d+\.\d+", version), "Check desktop version")
    if tag and tag.startswith("android-v"):
        require(tag == "android-v" + android_version, "Check Android preview tag")
    elif tag:
        require(tag == "v" + android_version and android_version == version,
                "Shared stable tags must match all three installed versions")
    project = ET.parse(WINDOWS / "Piko.csproj")
    require(project.findtext(".//Version") == version, "Windows assembly version mismatch")
    manifest = ET.parse(WINDOWS / "Assets/app.manifest").find("{*}assemblyIdentity")
    require(manifest.get("version") == version + ".0", "Windows manifest version mismatch")
    msi = ET.parse(WINDOWS / "Installer/Piko.wxs").find("{*}Product")
    require(msi.get("Name") == "Piko", "Check installer product name")
    require(msi.get("Version") == version, "MSI version mismatch")
    require(msi.get("Id") != msi.get("UpgradeCode"), "MSI product and upgrade GUIDs must differ")
    for folder in ["UI", "Licenses"]:
        expected = {p.name for p in (WINDOWS / folder).iterdir() if p.is_file()}
        bundled = {
            item.get("Name")
            for item in msi.iterfind(".//{*}File")
            if f"/{folder}/" in item.get("Source", "").replace("\\", "/")
        }
        require(expected == bundled, f"Check MSI entries for {expected ^ bundled}")
    return android_version, version


def keyboard_assets():
    assets = ANDROID / "app/src/main/assets"
    names = [line.split("|", 1)[0] for line in (assets / "reactions.txt").read_text(encoding="utf-8").splitlines()]
    files = {p.stem for p in (assets / "reactions").glob("*.gif")}
    require(len(names) == len(set(names)) and files == set(names), "GIF index mismatch")
    with zipfile.ZipFile(ROOT / "Installers/Piko-Android.apk") as apk:
        require(apk.testzip() is None and "classes.dex" in apk.namelist(), "Invalid APK")
        for path in assets.rglob("*"):
            if path.is_file():
                name = "assets/" + path.relative_to(assets).as_posix()
                require(path.read_bytes() == apk.read(name), f"APK asset mismatch for {name}")
    with zipfile.ZipFile(ROOT / "Installers/Piko-macOS-Universal.zip") as archive:
        plist = next(name for name in archive.namelist() if name.endswith("Piko.app/Contents/Info.plist"))
        info = plistlib.loads(archive.read(plist))
        mac = plistlib.loads((ROOT / "macos/Info.plist").read_bytes())
        require(info["CFBundleShortVersionString"] == mac["CFBundleShortVersionString"], "Mac ZIP version mismatch")


def documentation():
    for page in ROOT.rglob("*.md"):
        if any(p in page.parts for p in (".git", "bin", "obj", "build", "artifacts")):
            continue
        links = re.findall(r'(?:\]\(|(?:src|href)=")([^"\s)]+)', page.read_text(encoding="utf-8"))
        for link in links:
            if link.startswith(("https://", "http://", "#", "mailto:")):
                continue
            path = page.parent / link.split("#")[0].split("?")[0]
            require(path.exists(), f"{page.name} has a missing local link to {link}")


def main():
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("tag", nargs="?", help="Optional expected release tag, e.g. v1.2.0")
    android, desktop = metadata(args.parse_args().tag)
    keyboard_assets()
    documentation()
    installers = ROOT / "Installers"
    expected = {"Piko-Android.apk", "Piko-Windows-x64.msi", "Piko-macOS-Universal.zip"}
    for line in (installers / "SHA256SUMS.txt").read_text().splitlines():
        digest, name = line.split()
        require(name in expected, "Unexpected or repeated installer")
        expected.remove(name)
        require(hashlib.sha256((installers / name).read_bytes()).hexdigest() == digest,
                f"Installer checksum mismatch for {name}")
    require(not expected, f"Missing checksums for {expected}")
    for file in ("website/index.html", "README.md", "Installers/README.txt"):
        text = (ROOT / file).read_text(encoding="utf-8")
        require(all(v in text for v in (android, desktop)), f"Update the versions in {file}")
    wrapper = ANDROID / "gradle/wrapper/gradle-wrapper.jar"
    expected = "81a82aaea5abcc8ff68b3dfcb58b3c3c429378efd98e7433460610fecd7ae45f"
    require(hashlib.sha256(wrapper.read_bytes()).hexdigest() == expected, "Check Gradle wrapper")
    print(f"Piko Android {android} / desktop {desktop} · project and installer checks passed.")


if __name__ == "__main__":
    main()

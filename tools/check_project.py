"""Check release metadata and documentation from a clean source tree."""

import argparse
import hashlib
from pathlib import Path
import re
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
    if tag:
        require(tag == "v" + version, f"Expected tag v{version}, got {tag}")
    labels = ET.parse(ANDROID / "app/src/main/res/values/styles.xml")
    require(labels.findtext("string[@name='app_name']") == "Piko", "Check launcher name")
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
    return version


def documentation():
    for page in ROOT.rglob("*.md"):
        if any(p in page.parts for p in (".git", "bin", "obj", "build", "artifacts")):
            continue
        links = re.findall(r'(?:\]\(|(?:src|href)=")([^"\s)]+)', page.read_text(encoding="utf-8"))
        for link in links:
            if link.startswith(("https://", "http://", "#", "mailto:")):
                continue
            path = page.parent / link.split("#")[0]
            require(path.exists(), f"{page.name} has a missing local link to {link}")


def main():
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("tag", nargs="?", help="Optional expected release tag, e.g. v1.2.0")
    version = metadata(args.parse_args().tag)
    documentation()
    wrapper = ANDROID / "gradle/wrapper/gradle-wrapper.jar"
    expected = "81a82aaea5abcc8ff68b3dfcb58b3c3c429378efd98e7433460610fecd7ae45f"
    require(hashlib.sha256(wrapper.read_bytes()).hexdigest() == expected, "Check Gradle wrapper")
    print(f"Piko {version} · versions, names, installer resources, wrapper and local links agree.")


if __name__ == "__main__":
    main()

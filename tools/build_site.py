"""Create a self-contained static distribution without exposing the source tree."""
import hashlib
from pathlib import Path
import shutil

root = Path(__file__).resolve().parents[1]
web = root / "website"
out = root / "build/site"
downloads = out / "downloads"
packages = root / "Installers"
expected = {"Piko-Windows-x64.msi", "Piko-Android.apk", "Piko-macOS-Universal.zip"}
checksums = packages / "SHA256SUMS.txt"
entries = dict(line.split()[::-1] for line in checksums.read_text().splitlines() if line.strip())
if set(entries) != expected:
    raise SystemExit("Expected a checksum for each platform")
for filename, digest in entries.items():
    if hashlib.sha256((packages / filename).read_bytes()).hexdigest() != digest:
        raise SystemExit(f"Unexpected contents in {filename}")
downloads.mkdir(parents=True, exist_ok=True)
for filename in sorted(expected | {"SHA256SUMS.txt"}):
    shutil.copy2(packages / filename, downloads / filename)
for filename in ("site.css", "site.js", "LICENSE.txt"):
    shutil.copy2(web / filename, out / filename)
shutil.copytree(web / "assets", out / "assets", dirs_exist_ok=True)
page = (web / "index.html").read_text(encoding="utf-8")
(out / "index.html").write_text(page.replace("../Installers/", "downloads/"), encoding="utf-8")
print("Built build/site with all three verified downloads.")

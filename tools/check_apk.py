"""Compare the bundled APK with Android build metadata and the previous signing identity."""

import re
import subprocess

from check_project import ROOT, gradle_value, require

PACKAGE = "in.piko.dictation"
CERTIFICATE = "9e84d0e0b2741204a76c5469260829f8e12a59c7e1beb619e36a8fc8c81232b1"
apk = ROOT / "Installers" / "Piko-Android.apk"


def output(*args):
    return subprocess.check_output([*args, str(apk)], text=True)


badging = output("aapt", "dump", "badging")
package = badging.splitlines()[0]
for label, value in {
    "name": PACKAGE,
    "versionName": gradle_value("versionName"),
    "versionCode": gradle_value("versionCode"),
}.items():
    require(f"{label}='{value}'" in package, f"APK {label} differs from the build")
require(f"sdkVersion:'{gradle_value('minSdk')}'" in badging, "Minimum SDK mismatch")
require(f"targetSdkVersion:'{gradle_value('targetSdk')}'" in badging, "Target SDK mismatch")
require("application-debuggable" not in badging, "Expected a release APK")
certs = output("apksigner", "verify", "--print-certs")
fingerprints = re.findall(r"certificate SHA-256 digest: ([0-9a-f]+)", certs)
require(fingerprints == [CERTIFICATE], "APK signer differs from the earlier Piko builds")
output("zipalign", "-c", "-P", "16", "4")
print("APK version, SDK levels, package ID, release signature and alignment verified.")

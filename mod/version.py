#!/usr/bin/env python3
"""Independent Telegyou APK version and install-compatibility checks."""
import argparse
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
VERSION_FILE = ROOT / "mod" / "version.txt"
APP_GRADLE = ROOT / "TMessagesProj_App" / "build.gradle"
APK_DIR = ROOT / "TMessagesProj_App" / "build" / "outputs" / "apk"
# The installed 3.9.0 afat APK (confirmed on-device): 73779.
LAST_LEGACY_CODE = 73779
PACKAGE = "com.telegyou.app.beta"
# Public SHA-256 fingerprint of the installed 3.9.0 APK certificate, not a key.
CERT_SHA256 = "a08d7dc323ddf71ef3201944397e0d3cce7d40847263e11f328b68bbe19229ab"


def base_code(version):
    """Map M.m.p (m,p <= 99) to a monotonically increasing independent base."""
    match = re.fullmatch(r"(0|[1-9][0-9]{0,4})\.(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)", version)
    if not match:
        raise ValueError(f"Invalid Telegyou version: {version!r}; expected M.m.p")
    major, minor, patch = map(int, match.groups())
    # 4.0.0 starts at 7378; Telegram's app plugin adds the ABI digit:
    # afat = 9, bundleAfat = 1. Both exceed every known legacy code.
    code = 7378 + (major - 4) * 10000 + minor * 100 + patch
    if major < 4 or code * 10 + 1 <= LAST_LEGACY_CODE or code * 10 + 9 > 2100000000:
        raise ValueError(f"Telegyou version out of supported range: {version}")
    return code


def patch_gradle(source, version):
    code = base_code(version)
    # Fail closed if upstream changes the version DSL. Never overwrite the
    # upstream APP_VERSION_* properties (used by Telegram's core library).
    source, codes = re.subn(
        r"^([ \t]*defaultConfig\.versionCode[ \t]*=[ \t]*)(?:Integer\.parseInt\(APP_VERSION_CODE\)|[0-9]+)[ \t]*$",
        lambda m: m[1] + str(code), source, flags=re.M,
    )
    source, names = re.subn(
        r"""^([ \t]*versionName[ \t]+)(?:APP_VERSION_NAME|["'][0-9]+\.[0-9]+\.[0-9]+["'])[ \t]*$""",
        lambda m: m[1] + '"' + version + '"', source, flags=re.M,
    )
    if (codes, names) != (1, 1):
        raise ValueError(f"Expected one app versionCode and versionName assignment; found {codes}, {names}")
    return source


def check_badging(output, version):
    expected = base_code(version) * 10 + 9
    match = re.search(r"^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']*)'", output, re.M)
    if not match:
        raise ValueError("Cannot read APK package and version metadata")
    package, code, name = match.groups()
    if (package, int(code), name) != (PACKAGE, expected, version):
        raise ValueError(
            f"APK has {package}, versionCode={code}, versionName={name}; "
            f"expected {PACKAGE}, versionCode={expected}, versionName={version}"
        )


def check_signer(output):
    certs = re.findall(r"^Signer #[0-9]+ certificate SHA-256 digest: ([0-9a-fA-F:]+)\s*$", output, re.M)
    certs = [cert.replace(":", "").lower() for cert in certs]
    if certs != [CERT_SHA256]:
        raise ValueError(f"APK signer changed or could not be verified: {certs}")


def verify_apks(version, sdk):
    tools = sdk / "build-tools" / "36.0.0"
    apks = sorted(APK_DIR.rglob("*.apk"))
    if not apks:
        raise ValueError(f"No APKs found under {APK_DIR}")
    for apk in apks:
        badging = subprocess.check_output([str(tools / "aapt"), "dump", "badging", str(apk)], text=True)
        check_badging(badging, version)
        signer = subprocess.check_output([str(tools / "apksigner"), "verify", "--print-certs", str(apk)], text=True)
        check_signer(signer)
        print(f"Verified {apk.name}: {PACKAGE} {version} ({base_code(version) * 10 + 9}), signature OK, {apk.stat().st_size} bytes")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("apply", "verify"))
    args = parser.parse_args()
    try:
        version = VERSION_FILE.read_text(encoding="utf-8").strip()
        if args.command == "apply":
            original = APP_GRADLE.read_text(encoding="utf-8")
            modified = patch_gradle(original, version)
            if modified != original:
                APP_GRADLE.write_text(modified, encoding="utf-8")
            print(f"Telegyou {version}: base={base_code(version)}, afat APK={base_code(version) * 10 + 9}")
        else:
            sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
            if not sdk:
                raise ValueError("Android SDK location is missing")
            verify_apks(version, Path(sdk))
    except (ValueError, OSError, subprocess.CalledProcessError) as exc:
        parser.exit(1, f"Telegyou APK version check failed: {exc}\n")


if __name__ == "__main__":
    main()

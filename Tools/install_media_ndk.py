"""Install Media3's pinned NDK before Gradle, rejecting truncated/error downloads."""
from pathlib import Path
import hashlib
import os
import subprocess
import sys
import tempfile
import time

VERSION = "28.2.13676358"
ARCHIVE = "android-ndk-r28c-linux.zip"
URL = "https://dl.google.com/android/repository/" + ARCHIVE
# Google Android SDK repository2-3.xml, ndk;28.2.13676358, Linux archive.
SHA1 = "a7b54a5de87fecd125a17d54f73c446199e72a64"
SIZE = 722261334


def archive_ok(path):
    if not path.is_file() or path.stat().st_size != SIZE:
        return False
    digest = hashlib.sha1()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest() == SHA1


def installed(path):
    props = path / "source.properties"
    if not props.is_file():
        return False
    revision = next((line.split("=", 1)[1].strip() for line in props.read_text().splitlines()
                     if line.strip().startswith("Pkg.Revision")), "")
    compiler = path / "toolchains/llvm/prebuilt/linux-x86_64/bin/clang++"
    return revision == VERSION and compiler.is_file() and os.access(compiler, os.X_OK)


def install(sdk):
    root = sdk / "ndk"
    root.mkdir(parents=True, exist_ok=True)
    destination = root / VERSION
    if installed(destination):
        print("Media3 NDK " + VERSION + " already installed")
        return
    with tempfile.TemporaryDirectory(prefix="telegyou-ndk-", dir=root) as directory:
        work = Path(directory)
        archive = work / ARCHIVE
        for attempt in range(3):
            print("Downloading Media3 NDK, attempt " + str(attempt + 1), flush=True)
            result = subprocess.run(["curl", "--fail", "--location", "--silent", "--show-error",
                "--connect-timeout", "30", "--max-time", "600",
                "--retry", "2", "--retry-all-errors", URL, "--output", str(archive)])
            if result.returncode == 0 and archive_ok(archive):
                break
            print("Download failed archive size/checksum verification", flush=True)
            archive.unlink(missing_ok=True)
            if attempt == 2:
                raise RuntimeError("Could not download the verified Media3 NDK archive")
            time.sleep(3 * (attempt + 1))
        subprocess.run(["unzip", "-q", str(archive), "-d", str(work)], check=True)
        unpacked = work / "android-ndk-r28c"
        if not installed(unpacked):
            raise RuntimeError("NDK revision or compiler validation failed")
        # Keep a previous partial installation until its verified replacement is ready.
        backup = work / "previous"
        if destination.exists():
            destination.rename(backup)
        try:
            unpacked.rename(destination)
        except BaseException:
            if backup.exists():
                backup.rename(destination)
            raise
    print("Installed verified Media3 NDK " + VERSION, flush=True)


if __name__ == "__main__":
    if sys.platform != "linux":
        raise SystemExit("This CI installer supports Linux only")
    install(Path(sys.argv[1]).resolve())

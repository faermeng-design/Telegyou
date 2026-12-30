"""Link the pinned exteraGram Prefab archives for System.loadLibrary("exterahook")."""
import os
from pathlib import Path
import platform
import subprocess
import sys
import tempfile
from zipfile import ZipFile

NDK = "29.0.14206865"
TARGETS = {"arm64-v8a": "aarch64-linux-android", "armeabi-v7a": "armv7a-linux-androideabi"}
LIB = "libexterahook.so"
OUTPUT = Path("TMessagesProj_App/src/main/jniLibs")


def link(source, ndk):
    host = {"Linux": "linux-x86_64", "Darwin": "darwin-x86_64", "Windows": "windows-x86_64"}[platform.system()]
    tools = ndk / "toolchains/llvm/prebuilt" / host / "bin"
    repo = source / "Tools/maven/com"
    core = repo / "exteragram/hook/hook-core/1.0.0/hook-core-1.0.0.aar"
    plant = repo / "exteragram/hook/thirdparty/lsplant/6.4-extera.8/lsplant-6.4-extera.8.aar"
    shadow = repo / "bytedance/android/shadowhook/2.0.1/shadowhook-2.0.1.aar"
    with tempfile.TemporaryDirectory() as directory:
        work = Path(directory)
        with ZipFile(core) as archive:
            (work / "exterahook.h").write_bytes(archive.read("prefab/modules/exterahook/include/exterahook.h"))
        for abi, target in TARGETS.items():
            libraries = []
            for aar, module, ext in ((core, "exterahook", "a"), (plant, "lsplant", "a"),
                                     (plant, "dex_builder_static", "a"), (shadow, "shadowhook", "so")):
                filename = f"lib{module}.{ext}"
                with ZipFile(aar) as archive:
                    blob = archive.read(f"prefab/modules/{module}/libs/android.{abi}/{filename}")
                (work / filename).write_bytes(blob)
                libraries.append(work / filename)
            result = OUTPUT / abi / LIB
            result.parent.mkdir(parents=True, exist_ok=True)
            subprocess.run([tools / "clang++", f"--target={target}24", "-shared", "-static-libstdc++",
                            "-fPIC", "-fvisibility=hidden", "-I", work, "plugins/exterahook_jni.cpp",
                            "-Wl,--no-undefined,--exclude-libs,ALL,-z,max-page-size=16384",
                            f"-Wl,-soname,{LIB}", "-Wl,--start-group", *libraries, "-Wl,--end-group",
                            "-llog", "-ldl", "-lz", "-latomic", "-s", "-o", result], check=True)
            symbols = subprocess.check_output([tools / "llvm-nm", "-D", "--defined-only", result], text=True)
            for symbol in ("JNI_OnLoad", "JNI_OnUnload"):
                if symbol not in symbols.split():
                    raise RuntimeError(f"{result}: missing {symbol}")
            print(f"Linked {result} ({result.stat().st_size} bytes)")


def check_apks():
    apks = list(Path("TMessagesProj_App/build/outputs/apk").rglob("*.apk"))
    if not apks:
        raise RuntimeError("APK missing")
    for apk in apks:
        with ZipFile(apk) as archive:
            for abi in TARGETS:
                for filename in (LIB, "libshadowhook.so", "libc++_shared.so"):
                    if not archive.read(f"lib/{abi}/{filename}").startswith(b"\x7fELF"):
                        raise RuntimeError(f"{apk}: invalid {abi}/{filename}")
        print(f"Verified exteraHook and runtime libraries in {apk.name}")


if __name__ == "__main__":
    if sys.argv[1] == "--check-apks":
        check_apks()
    else:
        ndk = os.environ.get("TELEGYOU_HOOK_NDK")
        link(Path(sys.argv[1]), Path(ndk) if ndk else Path(os.environ["ANDROID_HOME"]) / "ndk" / NDK)

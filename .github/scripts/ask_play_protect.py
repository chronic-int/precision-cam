#!/usr/bin/env python3
"""What Google Play Protect says when somebody installs an APK of this project, on an emulator that has the Play Store.

    python3 .github/scripts/ask_play_protect.py --serial emulator-5554 --out shots 0.10.0=a.apk 0.12.0=b.apk

It only reads the answer and never accepts a warning. A version that Google warns about must be changed, not talked around.
"""
import argparse
import re
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'tools'))
from try_download import PACKAGE, Phone  # noqa: E402

SPEAKS = re.compile(r"play protect|harmful|unsafe|blocked|scan|risk|fraud|malware|virus|don.t install|install anyway", re.I)
WARNS = re.compile(r"harmful|unsafe|blocked|fraud|malware|virus|risk", re.I)


def ask(phone, name, apk, out):
    phone.run("uninstall", PACKAGE, check=False)
    phone.shell("input", "keyevent", "KEYCODE_HOME")
    began = time.monotonic()
    install = subprocess.Popen(["adb", "-s", phone.serial, "install", "-i", "com.android.chrome", "-r", str(apk)], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace")
    said = []
    while time.monotonic() - began < 100:
        words = [w for w, *_ in phone.screen()]
        fresh = [w for w in words if w not in said]
        if any(SPEAKS.search(w) for w in fresh):
            said += fresh
            (out / f"{name}-{len(said)}.png").write_bytes(subprocess.run(["adb", "-s", phone.serial, "exec-out", "screencap", "-p"], capture_output=True, timeout=30).stdout)
        if install.poll() is not None or any(WARNS.search(w) for w in said):
            break
        time.sleep(1)
    if install.poll() is None:
        phone.shell("input", "keyevent", "KEYCODE_BACK")
        try:
            install.wait(40)
        except subprocess.TimeoutExpired:
            install.kill()
    result = " ".join(install.communicate()[0].split())[-160:]
    warned = any(WARNS.search(w) for w in said) or "VERIFICATION" in result
    print(f"{'WARNED' if warned else 'quiet':7} {name:24} {time.monotonic() - began:4.0f} s  {result}", flush=True)
    for words in said:
        print("          ", words[:220], flush=True)
    return warned


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--serial", required=True)
    parser.add_argument("--out", type=Path, default=Path("play-protect"))
    parser.add_argument("--must-be-quiet", action="append", default=[])
    # A file that Google is known to block. Silence about the others means something only while this one is blocked.
    parser.add_argument("--known-blocked", type=Path)
    parser.add_argument("apks", nargs="+", metavar="name=file")
    options = parser.parse_args()
    phone = Phone(options.serial)
    options.out.mkdir(exist_ok=True)
    # What comes over the cable is looked at like any other installation.
    for key, value in (("package_verifier_enable", 1), ("verifier_verify_adb_installs", 1), ("package_verifier_user_consent", 1), ("hide_error_dialogs", 1)):
        phone.shell("settings", "put", "global", key, str(value))
    print("Google Play Services", re.findall(r"versionName=(\S+)", phone.shell("dumpsys", "package", "com.google.android.gms"))[:1], flush=True)
    print("Play Store", re.findall(r"versionName=(\S+)", phone.shell("dumpsys", "package", "com.android.vending"))[:1], flush=True)
    awake = [ask(phone, "control-before", options.known_blocked, options.out)] if options.known_blocked else []
    warned = {name for name, file in (entry.split("=", 1) for entry in options.apks) if ask(phone, name, Path(file), options.out)}
    print("Verifier:", phone.shell("logcat -d | grep -iE 'VerifyApps|verification timed out|PackageVerif|Verification' | tail -40", check=False)[-5000:])
    if options.known_blocked:
        awake.append(ask(phone, "control-after", options.known_blocked, options.out))
    phone.run("uninstall", PACKAGE, check=False)
    if not all(awake):
        print("Play Protect let the known file pass, so its silence about the others proves nothing.")
    sys.exit(1 if warned & set(options.must_be_quiet) or not all(awake) else 0)


if __name__ == "__main__":
    main()

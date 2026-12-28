#!/usr/bin/env python3
"""How long the app takes from the touch on its icon to its first picture, for several APKs side by side.

    python3 tools/measure_start.py --serial emulator-5554 without=a.apk with=b.apk

Each APK is measured as it is right after its installation, and once Android has used the profile that it carries, which
a phone does by itself during the first night. The rounds alternate, so that a machine that slows down slows all of them.
"""
import argparse
import re
import statistics
import subprocess
import sys
import time

PACKAGE = "com.precisioncam.app.lab"
STARTS, ROUNDS = 8, 6


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--serial", required=True)
    parser.add_argument("apks", nargs="+", metavar="name=file")
    args = parser.parse_args()

    def adb(*words, timeout=180):
        return subprocess.run(["adb", "-s", args.serial, *words], capture_output=True, text=True, errors="replace", timeout=timeout).stdout

    if not args.serial.startswith("emulator-"):
        sys.exit("This installs and removes the app, so it only runs on an emulator.")
    found = {}
    for round_ in range(ROUNDS):
        for name, file in (entry.split("=", 1) for entry in args.apks):
            adb("uninstall", PACKAGE)
            if "Success" not in adb("install", file):
                sys.exit(f"{name} could not be installed")
            adb("shell", "pm", "grant", PACKAGE, "android.permission.CAMERA")
            for state in ("installed", "compiled"):
                if state == "compiled":
                    said = adb("shell", "am", "broadcast", "-a", "androidx.profileinstaller.action.INSTALL_PROFILE", f"{PACKAGE}/androidx.profileinstaller.ProfileInstallReceiver")
                    adb("shell", "am", "force-stop", PACKAGE)
                    done = adb("shell", "cmd", "package", "compile", "-f", "-m", "speed-profile", PACKAGE)
                    if "result=1" not in said or "Success" not in done:
                        sys.exit(f"{name}: the profile was not used: {said.strip()[-80:]} / {done.strip()[-80:]}")
                for start in range(STARTS + 1):
                    adb("shell", "am", "force-stop", PACKAGE); time.sleep(1.5)
                    time_ = re.search(r"TotalTime: (\d+)", adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/com.precisioncam.app.MainActivity"))
                    if not time_:
                        sys.exit(f"{name} did not start")
                    # The first one after an installation also prepares the app's data.
                    if start:
                        found.setdefault((name, state), []).append(int(time_[1]))
                    time.sleep(1)
    for (name, state), times in found.items():
        times.sort()
        print(f"{name:10} {state:10} median {statistics.median(times):6.0f} ms   quarter {times[len(times) // 4]:5} to {times[len(times) * 3 // 4]:5} ms   {len(times)} starts")


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Installs the app and its tests on a disposable emulator, runs them all and says which ones failed, and why.

    python3 tools/run_app_tests.py --serial emulator-5554

Unlike the laboratory it collects no evidence, so it works on every version of Android. It never runs on a phone.
"""
import argparse
import subprocess
import sys
import time

APP = "app/build/outputs/apk/lab/app-lab.apk"
TESTS = "app/build/outputs/apk/androidTest/lab/app-lab-androidTest.apk"
PACKAGE = "com.precisioncam.app.lab"
# They drive the camera by themselves and have a harness of their own.
ELSEWHERE = ["ManualCameraLabTest", "RawCameraLabTest", "BurstCameraLabTest", "VideoFinishLabTest"]
DEADLINE = 1200


def read(output):
    """What `am instrument -r` said: one entry (name, state, reason) for each test, and whether it came to its end."""
    tests, now, key, running, ended = [], {}, None, None, False
    for line in output.splitlines():
        if line.startswith("INSTRUMENTATION_STATUS: "):
            key, _, value = line.removeprefix("INSTRUMENTATION_STATUS: ").partition("=")
            now[key] = value
        elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
            code = int(line.split(": ", 1)[1])
            if code != 1 and "test" in now:
                name = f"{now.get('class', '').rsplit('.', 1)[-1]}.{now['test']}"
                tests.append((name, {0: "passed", -3: "left out", -4: "left out"}.get(code, "FAILED"), now.get("stack", "")))
            running = f"{now.get('class', '').rsplit('.', 1)[-1]}.{now.get('test')}" if code == 1 else None
            now, key = {}, None
        elif line.startswith("INSTRUMENTATION_CODE: "):
            ended = line.split(": ", 1)[1].strip() == "-1"
        elif line.startswith("INSTRUMENTATION_"):
            key = None
        elif key:
            now[key] += "\n" + line
    return tests, ended, running


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--serial", required=True)
    serial = parser.parse_args().serial
    adb = ["adb", "-s", serial]

    def shell(*words, timeout=60):
        return subprocess.run([*adb, "shell", *words], capture_output=True, text=True, errors="replace", timeout=timeout).stdout

    if not serial.startswith("emulator-") or shell("getprop", "ro.kernel.qemu").strip() != "1" and shell("getprop", "ro.boot.qemu").strip() != "1":
        sys.exit("This only runs on an emulator: it installs an app and changes its permissions.")
    for file in (APP, TESTS):
        subprocess.run([*adb, "install", "-r", "-t", file], check=True, timeout=240)
    shell("logcat", "-c")
    began = time.monotonic()
    command = [*adb, "shell", "am", "instrument", "-w", "-r", "-e", "notClass", ",".join(f"com.precisioncam.app.{c}" for c in ELSEWHERE),
               f"{PACKAGE}.test/androidx.test.runner.AndroidJUnitRunner"]
    try:
        output = subprocess.run(command, capture_output=True, text=True, errors="replace", timeout=DEADLINE).stdout
    except subprocess.TimeoutExpired as late:
        output = late.stdout.decode("utf-8", "replace") if isinstance(late.stdout, bytes) else late.stdout or ""
    tests, ended, running = read(output)
    for name, state, reason in tests:
        print(f"{state:9} {name}")
        if state == "FAILED":
            print("\n".join("          " + line for line in reason.splitlines()[:25]))
    count = {state: sum(1 for t in tests if t[1] == state) for state in ("passed", "FAILED", "left out")}
    print(f"Android {shell('getprop', 'ro.build.version.release').strip()}: {count['passed']} passed, {count['FAILED']} failed, "
          f"{count['left out']} left out, {time.monotonic() - began:.0f} s")
    if not ended:
        print(f"The tests did not come to their end. The last one was {running or (tests[-1][0] if tests else 'none')}.")
        print(shell("logcat", "-d", "-b", "crash", "-t", "80"))
        print(output[-1500:])
    # A run that shrinks without anybody noticing would prove less and less.
    sys.exit(0 if ended and not count["FAILED"] and count["passed"] >= 60 else 1)


if __name__ == "__main__":
    main()

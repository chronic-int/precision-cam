#!/usr/bin/env python3
"""Installs the app and its tests on a disposable emulator, runs them all and says which ones failed, and why.

    python3 tools/run_app_tests.py --serial emulator-5554

Unlike the laboratory it collects no evidence, so it works on every version of Android. It never runs on a phone.
"""
import argparse
import subprocess
import sys
import time
from pathlib import Path

from try_download import Phone, foreign_stall

APP = "app/build/outputs/apk/lab/app-lab.apk"
TESTS = "app/build/outputs/apk/androidTest/lab/app-lab-androidTest.apk"
PACKAGE = "com.precisioncam.app.lab"
RUNNER = f"{PACKAGE}.test/androidx.test.runner.AndroidJUnitRunner"
NEWER = "/data/local/tmp/newer.apk"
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


def version(phone):
    text = phone.shell("dumpsys", "package", PACKAGE)
    return int(text.split("versionCode=", 1)[1].split()[0])


def update(serial, newer):
    """Lets the app install a newer version of itself, and answers Android's question the way its owner would."""
    phone = Phone(serial)
    before = version(phone)
    phone.run("push", newer, NEWER, timeout=120)
    phone.shell("chmod", "644", NEWER)
    phone.shell("pm", "grant", PACKAGE, "android.permission.CAMERA")
    # The owner's yes to "install from this source", which Android asks for once.
    phone.shell("appops", "set", PACKAGE, "REQUEST_INSTALL_PACKAGES", "allow")
    test = subprocess.Popen(["adb", "-s", serial, "shell", "am", "instrument", "-w", "-r", "-e", "newer", NEWER, "-e", "class",
                             "com.precisioncam.app.UpdateInstallTest", RUNNER], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace")
    problem = None
    try:
        print("Android asks:", phone.tap("Update", "UPDATE", "Install", "INSTALL", seconds=90))
        end = time.monotonic() + 60
        while version(phone) <= before and time.monotonic() < end:
            time.sleep(1)
    except RuntimeError as error:
        problem = str(error)
    after = version(phone)
    print(f"{'passed' if after > before else 'FAILED':9} the app installs a newer version of itself: {before} -> {after}")
    if after <= before:
        print(problem or "")
        test.kill()
        print(test.communicate()[0][-2000:])
    test.kill()
    return after > before


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--serial", required=True)
    parser.add_argument("--newer", type=Path, help="an APK with a higher version code and the same signature")
    options = parser.parse_args()
    serial = options.serial
    adb = ["adb", "-s", serial]

    def shell(*words, timeout=60):
        return subprocess.run([*adb, "shell", *words], capture_output=True, text=True, errors="replace", timeout=timeout).stdout

    if not serial.startswith("emulator-") or shell("getprop", "ro.kernel.qemu").strip() != "1" and shell("getprop", "ro.boot.qemu").strip() != "1":
        sys.exit("This only runs on an emulator: it installs an app and changes its permissions.")
    for file in (APP, TESTS):
        subprocess.run([*adb, "install", "-r", "-t", file], check=True, timeout=240)
    # On a slow machine Android's own interface stands still now and then, and its message would cover the app for the rest of the run.
    # An app of ours that stands still is ended without a message, which breaks the run off and is seen.
    shell("settings", "put", "global", "hide_error_dialogs", "1")
    # One that is already there stays until somebody answers it.
    for _ in range(6):
        stall = foreign_stall(Phone(serial).screen())
        if not stall:
            break
        print("Android's own interface stood still before the tests")
        shell("input", "tap", *map(str, stall))
        time.sleep(5)
    print("On the screen before the tests:", next((l.strip() for l in shell("dumpsys", "window").splitlines() if "mCurrentFocus" in l), "unknown"))
    shell("logcat", "-c")
    began = time.monotonic()
    command = [*adb, "shell", "am", "instrument", "-w", "-r", "-e", "notClass", ",".join(f"com.precisioncam.app.{c}" for c in ELSEWHERE),
               RUNNER]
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
    for line in shell("logcat", "-d", "-b", "main,system", "-s", "ActivityManager:E").splitlines():
        if "ANR in" in line:
            print("Stood still:", line.split("ANR in", 1)[1].strip()[:120])
    if not ended:
        print(f"The tests did not come to their end. The last one was {running or (tests[-1][0] if tests else 'none')}.")
        print(shell("logcat", "-d", "-b", "crash", "-t", "80"))
        print(output[-1500:])
    # A run that shrinks without anybody noticing would prove less and less.
    fine = ended and not count["FAILED"] and count["passed"] >= 60
    if options.newer:
        fine = update(serial, options.newer) and fine
    sys.exit(0 if fine else 1)


if __name__ == "__main__":
    main()

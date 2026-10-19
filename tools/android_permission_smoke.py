"""Opt-in isolated emulator UI check. Never run on a physical/user device.

No camera pixels, camera IDs or raw device identifiers enter the report.
"""
import argparse
import json
import re
import subprocess
import time
from pathlib import Path
from xml.etree import ElementTree

PACKAGE = "com.precisioncam.app"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--serial", required=True)
    parser.add_argument("--report", type=Path, required=True)
    args = parser.parse_args()
    if not re.fullmatch(r"emulator-[0-9]+", args.serial):
        parser.error("Only an isolated emulator is supported")

    def adb(*command):
        return subprocess.run(["adb", "-s", args.serial, *command], check=True,
                              capture_output=True, text=True, timeout=25).stdout

    if adb("shell", "getprop", "ro.kernel.qemu").strip() != "1":
        raise RuntimeError("Emulator confirmation failed")
    results = {}

    def node(text, timeout=20, enabled=False):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            raw = adb("exec-out", "uiautomator", "dump", "/dev/tty")
            start, end = raw.find("<?xml"), raw.rfind("</hierarchy>")
            if start >= 0 and end >= start:
                for item in ElementTree.fromstring(raw[start:end + len("</hierarchy>")]).iter("node"):
                    if (item.get("text", "").casefold() == text.casefold() or item.get("content-desc", "").casefold() == text.casefold()) and (not enabled or item.get("enabled") == "true"):
                        return item
            time.sleep(0.5)
        raise AssertionError(f"Expected UI state missing: {text}")

    def tap(item):
        bounds = [int(value) for value in re.findall(r"[0-9]+", item.get("bounds", ""))]
        assert len(bounds) == 4 and item.get("enabled") == "true"
        adb("shell", "input", "tap", str((bounds[0] + bounds[2]) // 2), str((bounds[1] + bounds[3]) // 2))

    def launch():
        adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity")

    try:
        # This workflow owns this fresh emulator and its installation only.
        launch()
        node("Camera access required")
        # Permission is absent, so this UI screenshot contains no camera frames.
        screenshot = subprocess.run(["adb", "-s", args.serial, "exec-out", "screencap", "-p"],
                                    check=True, capture_output=True, timeout=25).stdout
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.with_name("permission-ui.png").write_bytes(screenshot)
        results["initial_denial_state"] = "PASS"
        tap(node("Allow camera"))
        tap(node("Deny"))
        node("Camera access required")
        results["permission_denied"] = "PASS"
        adb("shell", "pm", "grant", PACKAGE, "android.permission.CAMERA")
        adb("shell", "am", "force-stop", PACKAGE)
        launch()
        node("Take photo", timeout=35, enabled=True)
        results["permission_granted_preview"] = "PASS"
        # Revocation intentionally kills this app; relaunch must request access again.
        adb("shell", "pm", "revoke", PACKAGE, "android.permission.CAMERA")
        launch()
        node("Camera access required")
        results["permission_revoked_relaunch"] = "PASS"
        adb("shell", "pm", "set-permission-flags", PACKAGE, "android.permission.CAMERA", "user-set", "user-fixed")
        adb("shell", "am", "force-stop", PACKAGE)
        launch()
        node("Open Android settings")
        results["permanent_denial_settings"] = "PASS"
        adb("shell", "pm", "clear-permission-flags", PACKAGE, "android.permission.CAMERA", "user-set", "user-fixed")
        adb("shell", "pm", "grant", PACKAGE, "android.permission.CAMERA")
        adb("shell", "am", "force-stop", PACKAGE)
        launch()
        node("Take photo", timeout=35, enabled=True)
        # OS test override on this emulator, not measured device thermal evidence.
        adb("shell", "cmd", "thermalservice", "override-status", "4")
        node("Camera paused for cooling")
        adb("shell", "am", "force-stop", PACKAGE)
        launch()
        node("Camera paused for cooling")
        results["critical_latch_survives_process_restart"] = "PASS"
        adb("shell", "cmd", "thermalservice", "override-status", "0")
        node("Take photo", timeout=50, enabled=True)
        results["observed_nominal_baseline_recovery"] = "PASS"
    finally:
        adb("shell", "cmd", "thermalservice", "reset")
        adb("shell", "pm", "clear-permission-flags", PACKAGE, "android.permission.CAMERA", "user-set", "user-fixed")
        adb("shell", "pm", "grant", PACKAGE, "android.permission.CAMERA")
        adb("shell", "am", "force-stop", PACKAGE)
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(json.dumps({"environment": "isolated API 29 emulator", "checks": results}, indent=2) + "\n")


if __name__ == "__main__":
    main()

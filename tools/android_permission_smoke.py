"""Opt-in isolated emulator UI check. Never run on a physical/user device.

No camera pixels, camera IDs or raw device identifiers enter the report.
"""
import argparse
import json
import re
import subprocess
import sys
import time
from pathlib import Path
from xml.etree import ElementTree

PACKAGE = "com.precisioncam.app"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--serial", required=True)
    parser.add_argument("--report", type=Path, required=True)
    parser.add_argument("--capture-permission-ui", action="store_true",
                        help="Capture only the denied-permission page; requires explicit owner screenshot consent")
    args = parser.parse_args()
    if not re.fullmatch(r"emulator-[0-9]+", args.serial):
        parser.error("Only an isolated emulator is supported")

    def adb(*command):
        return subprocess.run(["adb", "-s", args.serial, *command], check=True,
                              capture_output=True, text=True, encoding="utf-8", timeout=25).stdout

    if adb("shell", "getprop", "ro.kernel.qemu").strip() != "1":
        raise RuntimeError("Emulator confirmation failed")
    if adb("shell", "getprop", "ro.build.version.sdk").strip() != "29":
        raise RuntimeError("This native permission UI fixture requires API 29")
    results = {}

    def node(text, timeout=20, enabled=False):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            raw = adb("exec-out", "uiautomator", "dump", "/dev/tty")
            start, end = raw.find("<?xml"), raw.rfind("</hierarchy>")
            if start >= 0 and end >= start:
                for item in ElementTree.fromstring(raw[start:end + len("</hierarchy>")]).iter("node"):
                    if (item.get("text", "").casefold() == text.casefold() or item.get("content-desc", "").casefold() == text.casefold() or item.get("resource-id") == text) and (not enabled or item.get("enabled") == "true"):
                        return item
            time.sleep(0.5)
        raise AssertionError(f"Expected UI state missing: {text}")

    def tap(item):
        bounds = [int(value) for value in re.findall(r"[0-9]+", item.get("bounds", ""))]
        assert len(bounds) == 4 and item.get("enabled") == "true"
        adb("shell", "input", "tap", str((bounds[0] + bounds[2]) // 2), str((bounds[1] + bounds[3]) // 2))

    def launch():
        adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity")

    completed = False
    try:
        # This workflow owns this fresh emulator and its installation only.
        launch()
        # The very first start begins with a short introduction.
        tap(node("Skip"))
        node("Camera access required")
        if args.capture_permission_ui:
            # Opt-in only, after owner consent. No live camera frames on this page.
            screenshot = subprocess.run(["adb", "-s", args.serial, "exec-out", "screencap", "-p"],
                                        check=True, capture_output=True, timeout=25).stdout
            args.report.parent.mkdir(parents=True, exist_ok=True)
            args.report.with_name("permission-ui.png").write_bytes(screenshot)
        results["initial_denial_state"] = "PASS"
        tap(node("Allow camera"))
        tap(node("Deny"))
        node("Camera access required")
        results["permission_denied"] = "PASS"
        # API 29 lacks the later pm permission-flag commands. Exercise real UI.
        tap(node("Allow camera"))
        tap(node("com.android.permissioncontroller:id/permission_deny_and_dont_ask_again_button"))
        node("Open Android settings")
        results["permanent_denial_settings"] = "PASS"
        tap(node("Open Android settings"))
        tap(node("Permissions"))
        tap(node("Camera"))
        tap(node("Allow"))
        for _ in range(3):
            adb("shell", "input", "keyevent", "4")
        node("Take photo", timeout=35, enabled=True)
        results["permission_granted_preview"] = "PASS"
        # Revocation intentionally kills this app; relaunch must request access again.
        adb("shell", "pm", "revoke", PACKAGE, "android.permission.CAMERA")
        launch()
        node("Camera access required")
        results["permission_revoked_relaunch"] = "PASS"
        # Restore through Settings so runtime permission and UID app-op agree.
        adb("shell", "am", "start", "-W", "-a", "android.settings.APPLICATION_DETAILS_SETTINGS", "-d", "package:" + PACKAGE)
        tap(node("Permissions")); tap(node("Camera")); tap(node("Allow"))
        for _ in range(3):
            adb("shell", "input", "keyevent", "4")
        node("Take photo", timeout=35, enabled=True)
        results["permission_regranted_preview"] = "PASS"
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
        completed = True
    finally:
        primary_failure = sys.exc_info()[0] is not None
        cleanup_failed = False
        for command in [("shell", "cmd", "thermalservice", "reset"), ("shell", "am", "force-stop", PACKAGE)]:
            try:
                adb(*command)
            except (subprocess.SubprocessError, OSError):
                cleanup_failed = True
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(json.dumps({"environment": "isolated API 29 emulator", "status": "PASS" if completed and not cleanup_failed else "FAIL", "checks": results, "cleanup_failed": cleanup_failed}, indent=2) + "\n")
        if cleanup_failed and not primary_failure:
            raise AssertionError("Emulator fixture cleanup failed")


if __name__ == "__main__":
    main()

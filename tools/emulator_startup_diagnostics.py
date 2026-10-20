"""Classify CI emulator startup faults without retaining raw logs or identifiers."""
import argparse
import json
import re
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--log", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    raw = args.log.read_text(errors="replace") if args.log.exists() else ""
    patterns = {
        "ACCELERATION_UNAVAILABLE": r"(?:KVM|hardware acceleration).*(?:not|denied|fail|unavailable|require)|accel.*not supported",
        "GPU_INITIALIZATION_FAILURE": r"(?:EGL|GLES|Vulkan|GPU|OpenGL).*(?:fail|error|invalid|not supported)|failed to initialize.*(?:GL|Vulkan)",
        "MISSING_SHARED_LIBRARY": r"error while loading shared libraries|cannot open shared object file",
        "AVD_OR_SDK_PATH_FAILURE": r"unknown AVD|broken AVD|cannot find.*(?:AVD|system image)|PANIC.*(?:path|SDK)",
        "HOST_INSTRUCTION_FAILURE": r"illegal instruction|unsupported CPU|requires.*(?:AVX|SSE)",
        "EMULATOR_CRASH": r"segmentation fault|SIGSEGV|fatal signal|crash detected",
        "DUPLICATE_AVD": r"multiple emulators with the same AVD",
        "DISK_SPACE": r"not enough.*(?:disk|space)|no space left",
    }
    issues = [code for code, pattern in patterns.items() if re.search(pattern, raw, re.I)] or ["UNCLASSIFIED_STARTUP_FAILURE"]
    libraries = [name for name in ("libpulse.so.0", "libxcb.so.1", "libX11.so.6", "libvulkan.so.1", "libnss3.so", "libxcb-cursor.so.0") if name in raw]
    # Output only fixed allowlisted labels, never substrings taken from the log.
    result = {"boot_completed": False, "issue_codes": issues, "referenced_libraries": libraries}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2) + "\n")
    print(json.dumps(result))


if __name__ == "__main__":
    main()

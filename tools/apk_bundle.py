"""Verify an explicitly selected P0/P1/P2 APK policy, then prepare a private test artifact.

This never signs, installs, publishes, generates credentials or reads passwords.
Python 3.10+; Android Build Tools 36.0.0 and the build JDK are required.
"""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import zipfile

APPLICATION_ID = "com.precisioncam.app"
BUILD_TOOLS = "36.0.0"
PERMISSIONS = {APPLICATION_ID + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def run(command):
    result = subprocess.run([str(arg) for arg in command], capture_output=True, text=True, check=False)
    # This tool invokes no signing operation and has no secret arguments. Limit errors
    # to the tool name/exit status; do not forward arbitrary subprocess diagnostics.
    require(result.returncode == 0, f"{Path(command[0]).name} verification failed (exit {result.returncode})")
    return result.stdout, result.stderr


def normalize_fingerprint(value):
    result = value.replace(":", "").lower()
    require(re.fullmatch(r"[0-9a-f]{64}", result), "Expected a complete SHA-256 certificate fingerprint")
    return result


def manifest_policy(badging, xmltree, variant, phase="p0"):
    require(phase in {"p0", "p1", "p2"}, "Unknown implementation phase")
    require(variant in {"debug", "internalTesting", "lab", "labP23", "neuralLab", "denoiseLab"}, "Unknown build variant")
    require(variant not in {"lab", "labP23", "neuralLab", "denoiseLab"} or phase in {"p1", "p2"}, "Laboratories require explicit runtime attribution")
    require(variant != "labP23" or phase == "p2", "P2.3 coexistence requires explicit P2 attribution")
    require(variant != "denoiseLab" or phase == "p2", "Trained denoiser requires explicit P2 attribution")
    neural = variant in {"neuralLab", "denoiseLab"}
    expected_id = {"labP23": "com.precisioncam.app.lab.p23", "neuralLab": "com.precisioncam.neurallab", "denoiseLab": "com.precisioncam.denoiselab"}.get(variant, APPLICATION_ID + (".lab" if variant == "lab" else ""))
    debuggable = variant != "internalTesting"
    package = re.search(r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'", badging, re.M)
    require(package is not None, "APK identity missing")
    app_id, version_code, version_name = package.groups()
    require(app_id == expected_id, "Unexpected application ID")
    require(version_code.isdecimal() and 0 < int(version_code) <= 2_100_000_000, "Invalid APK versionCode")
    suffix = {"debug": "-dev", "internalTesting": "-internal", "lab": "-lab-dev", "labP23": "-lab-p23-dev", "neuralLab": "-cpu-lab-dev", "denoiseLab": "-denoise-lab-dev"}[variant]
    require(re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+(?:-[A-Za-z0-9.-]+)?", version_name)
            and version_name.endswith(suffix), "Missing explicit preview versionName")
    if variant == "internalTesting":
        require(int(version_code) > 1, "Internal testing versionCode must be explicitly allocated above 1")
    if phase == "p1" and not neural:
        require("-p1" in version_name and int(version_code) >= 2, "P1 requires its own preview version and code")
        if variant == "internalTesting":
            require(int(version_code) > 5, "P1 internal testing code must be allocated above debug code 5")
    min_sdk = 24 if neural else 23
    require(re.search(rf"^minSdkVersion:'{min_sdk}'$", badging, re.M), "Unexpected minimum API")
    require(re.search(r"^targetSdkVersion:'37'$", badging, re.M), "Expected targetSdk 37")
    label = {"debug": "Precision Cam", "internalTesting": "Precision Cam Internal Preview",
             "lab": "Precision Cam Lab", "labP23": "Precision Cam P2.3 Lab", "neuralLab": "Precision CPU Control Lab", "denoiseLab": "Precision Denoiser Lab"}[variant]
    require(f"application-label:'{label}'" in badging.splitlines(), "Missing preview application label")
    labels = re.findall(r"^application-label(?:-[^:]+)?:'([^']*)'$", badging, re.M)
    if variant in {"lab", "labP23", "neuralLab", "denoiseLab"}:
        require(all(value == label for value in labels), "Localized label hides laboratory identity")
    require(("application-debuggable" in badging.splitlines()) == debuggable, "Unexpected debuggable flag")
    test_only = re.search(r":testOnly\([^)]*\)=([^\s]+)", xmltree)
    require(test_only is None or test_only[1] in {"false", "0x00000000"}, "testOnly APK is unsuitable for ordinary installation")
    permissions = set(re.findall(r"^uses-permission[^:]*: name='([^']+)'", badging, re.M))
    allowed = {expected_id + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"} | ({"android.permission.CAMERA", "android.permission.WRITE_EXTERNAL_STORAGE", "android.permission.READ_EXTERNAL_STORAGE"} if phase in {"p1", "p2"} and not neural else set())
    if phase == "p2" and not neural:
        allowed.add("android.permission.RECORD_AUDIO")
        # Photos and videos are finished on the phone after the app is closed. Networking stays forbidden.
        allowed |= {"android.permission." + name for name in ("FOREGROUND_SERVICE", "FOREGROUND_SERVICE_DATA_SYNC", "FOREGROUND_SERVICE_MEDIA_PROCESSING", "WAKE_LOCK", "POST_NOTIFICATIONS", "INTERNET", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_VISUAL_USER_SELECTED", "ACCESS_COARSE_LOCATION", "ACCESS_FINE_LOCATION", "REQUEST_INSTALL_PACKAGES")}
    require(permissions <= allowed, "Unexpected camera foundation permission")
    if phase == "p2" and not neural:
        require("-p2" in version_name and int(version_code) >= 6, "P2 requires its own preview version/code")
        if variant == "internalTesting":
            require(int(version_code) > 8, "P2 internal testing needs an explicitly allocated code above 8")
    if phase in {"p1", "p2"} and not neural:
        require("android.permission.CAMERA" in permissions, "P1 requires explicit camera permission")
        if "android.permission.WRITE_EXTERNAL_STORAGE" in permissions:
            require(re.search(r"^uses-permission[^:]*: name='android.permission.WRITE_EXTERNAL_STORAGE' maxSdkVersion='28'$", badging, re.M),
                    "Legacy write permission must end at API 28")
        # The gallery may show the photos of the whole phone, but only once the owner has asked for it. Up to Android 12 that is this permission.
        whole_phone = phase == "p2" and re.findall(r"^uses-permission[^:]*: name='android.permission.READ_EXTERNAL_STORAGE'(.*)$", badging, re.M) == [" maxSdkVersion='32'"]
        if "android.permission.READ_EXTERNAL_STORAGE" in permissions and not whole_phone:
            require("android.permission.WRITE_EXTERNAL_STORAGE" in permissions and
                    re.search(r"^uses-permission: name='android.permission.READ_EXTERNAL_STORAGE' maxSdkVersion='28'$", badging, re.M) and
                    re.search(r"^uses-implied-permission: name='android.permission.READ_EXTERNAL_STORAGE' maxSdkVersion='28' reason='requested WRITE_EXTERNAL_STORAGE'$", badging, re.M) and
                    "android.permission.READ_EXTERNAL_STORAGE" not in xmltree,
                    "Only Android's bounded implicit legacy read permission is allowed")
    abis = re.search(r"^native-code: (.+)$", badging, re.M)
    return {"application_id": app_id, "version_code": int(version_code), "version_name": version_name,
            "min_sdk": min_sdk, "target_sdk": 37, "label": label, "localized_labels_verified": True, "debuggable": debuggable,
            "permissions": sorted(permissions), "native_abis": re.findall(r"'([^']+)'", abis[1]) if abis else []}


def payload_policy(apk, variant):
    """Inspect actual packaged bytes: no runtime/model can leak into a camera APK."""
    expected = {
        "assets/controls/identity.tflite": "c2ae61af8b9081ea1707608e8cd4bbffbd733cab4183f8b2e57c6dfaa6597c7a",
        "assets/controls/blur_control.tflite": "c6b5543e0841fe5ee10f06fa59b1ed6b9594e335ea22ffe7e642a231fd30ce23",
    }
    if variant == "denoiseLab":
        expected = {"assets/denoise/dncnn.tflite": "59bc280342afd08357282232784d135c29a4ec64cd61b5172921e4d3d881d9fd"}
    with zipfile.ZipFile(apk) as archive:
        names = archive.namelist()
        models = {name for name in names if name.lower().endswith((".tflite", ".onnx"))}
        runtime = any("litert" in name.lower() for name in names if name.startswith("lib/"))
        dex_runtime = False
        for name in names:
            if re.fullmatch(r"classes\d*\.dex", name):
                data = archive.read(name)
                if b"com/google/ai/edge/litert/" in data or b"org/tensorflow/lite/" in data:
                    dex_runtime = True; break
        if variant in {"neuralLab", "denoiseLab"}:
            require(models == set(expected) and runtime and dex_runtime, "CPU lab requires exactly its trusted models and isolated runtime")
            for name, digest in expected.items():
                data = archive.read(name)
                require(len(data) == (2_227_980 if variant == "denoiseLab" else 1000) and hashlib.sha256(data).hexdigest() == digest, "Untrusted or changed model")
            if variant == "neuralLab":
                require("assets/controls/LICENSE-CONTROLS.txt" in names, "Missing authored-control licence")
            else:
                verified = {
                    "LICENSE-DNCNN.txt": "448e69b705d64f21bf8cb86562301e0edd99ac79026064ddd75af8242b067be5",
                    "input.bin": "3a4d442ecc9b2ce5ff8563e541756c9fd112557455b607ca4bf25222c20b60de",
                    "reference.bin": "710804c0a2c6beb965bf74ba5e7a990f3b5085744cd434967cef71eb063ad9da",
                    "clean.bin": "a5f973f69a3139abfa0d5d4cf4f4d63efae6ea75ea6215e3817e01ba6fca0e21",
                }
                for name, digest in verified.items():
                    key = "assets/denoise/" + name
                    require(key in names and hashlib.sha256(archive.read(key)).hexdigest() == digest, "Denoiser licence/reference integrity failure")
            require(not any("gpu" in name.lower() or "npu" in name.lower() for name in names if name.startswith("lib/")), "Accelerated delegate is not authorized")
        else:
            require(not models and not runtime and not dex_runtime, "Inference assets/runtime leaked into the camera APK")
    return {"model_assets": sorted(models), "inference_runtime_present": runtime and dex_runtime,
            "photographic_enhancement_qualified": False}


def signature_policy(stdout, expected_certificate=None):
    certificates = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)$", stdout, re.M)
    require(len(certificates) == 1, "Expected exactly one APK signing certificate")
    fingerprint = normalize_fingerprint(certificates[0])
    if expected_certificate:
        require(fingerprint == normalize_fingerprint(expected_certificate), "APK signing certificate does not match the owner-approved fingerprint")
    schemes = {scheme: value == "true" for scheme, value in re.findall(r"^Verified using (v[\d.]+) scheme .*: (true|false)$", stdout, re.M)}
    require(schemes.get("v1") and schemes.get("v2"), "Expected API 23-compatible v1 and whole-APK v2 signatures")
    return {"certificate_sha256": fingerprint, "schemes": schemes}


def source_context(commit, allow_dirty):
    require(re.fullmatch(r"[0-9a-f]{40}", commit), "Expected an exact 40-character source commit SHA")
    head, _ = run(["git", "rev-parse", "HEAD"])
    require(head.strip() == commit, "Requested source SHA does not match checked-out HEAD")
    status, _ = run(["git", "status", "--porcelain=v1", "--untracked-files=normal"])
    dirty = bool(status.strip())
    require(not dirty or allow_dirty, "Source tree is dirty; commit first or explicitly mark a local experiment with --allow-dirty")
    return {"commit_sha": commit, "source_dirty": dirty,
            "ref": os.environ.get("GITHUB_REF"), "run_id": os.environ.get("GITHUB_RUN_ID"),
            "run_attempt": os.environ.get("GITHUB_RUN_ATTEMPT")}


def prepare(args):
    context = source_context(args.commit, args.allow_dirty)
    if args.variant == "internalTesting":
        require(not args.allow_dirty, "Controlled testing requires a clean committed source tree")
        require(args.expected_certificate_sha256 is not None, "BLOCKED: controlled signing requires an owner-approved certificate SHA-256")
    if args.expected_certificate_sha256:
        normalize_fingerprint(args.expected_certificate_sha256)
    require(args.apk.is_file(), "APK file not found")
    require(not args.output_dir.exists() or not any(args.output_dir.iterdir()), "Output directory is not empty; artifacts are never silently replaced")
    require(args.sdk is not None, "Set ANDROID_HOME or supply --sdk")
    tools = args.sdk / "build-tools" / BUILD_TOOLS
    executable_suffix = ".exe" if os.name == "nt" else ""
    java_home = os.environ.get("JAVA_HOME")
    java = Path(java_home) / "bin" / ("java" + executable_suffix) if java_home else shutil.which("java")
    require(java is not None, "Set JAVA_HOME to the documented build JDK")
    aapt2 = tools / ("aapt2" + executable_suffix)
    badging, _ = run([aapt2, "dump", "badging", args.apk])
    xmltree, _ = run([aapt2, "dump", "xmltree", args.apk, "--file", "AndroidManifest.xml"])
    metadata = manifest_policy(badging, xmltree, args.variant, args.phase)
    payload = payload_policy(args.apk, args.variant)
    # Verify both signature schemes explicitly at the API23 cryptographic floor.
    # With a minSdk24 manifest, apksigner otherwise skips v1 when v2 already covers it.
    # The independently checked manifest still forbids installation below the variant minimum.
    signing, warnings = run([java, "--enable-native-access=ALL-UNNAMED", "-jar", tools / "lib" / "apksigner.jar",
                             "verify", "--verbose", "--print-certs", "--min-sdk-version", "23", args.apk])
    signature = signature_policy(signing, args.expected_certificate_sha256)
    run([tools / ("zipalign" + executable_suffix), "-c", "-P", "16", "4", args.apk])
    name = f"precision-cam-{metadata['version_name']}-vc{metadata['version_code']}-{args.commit}-{args.variant}.apk"
    # Only create distribution files after every check succeeds. Hash the final copy.
    args.output_dir.mkdir(parents=True, exist_ok=True)
    target = args.output_dir / name
    shutil.copyfile(args.apk, target)
    digest = hashlib.sha256(target.read_bytes()).hexdigest()
    metadata.update(context)
    metadata.update(payload)
    metadata.update({"schema": 1, "variant": args.variant, "filename": name, "apk_sha256": digest,
                     "build_tools": BUILD_TOOLS, "signature": signature, "alignment_verified": True,
                     "signing_warning_count": sum(line.startswith("WARNING:") for line in (signing + warnings).splitlines()),
                     "phase": args.phase,
                     "camera_functionality": ("none; isolated trained grayscale reference test" if args.variant == "denoiseLab" else "none; isolated authored CPU controls only") if args.variant in {"neuralLab", "denoiseLab"} else ("not implemented" if args.phase == "p0" else ("CameraX JPEG + Recorder implemented; physical validation not implied" if args.phase == "p2" else "CameraX JPEG runtime implemented; physical validation not implied")),
                     "experimental_only": args.variant in {"lab", "labP23", "neuralLab", "denoiseLab"},
                     "physical_installation": "not tested",
                     "publication_approved": False})
    (args.output_dir / "build-metadata.json").write_text(json.dumps(metadata, indent=2) + "\n", encoding="utf-8")
    (args.output_dir / "SHA256SUMS").write_text(f"{digest}  {name}\n", encoding="utf-8")
    print(json.dumps({"apk": str(target), "sha256": digest, "certificate_sha256": signature["certificate_sha256"],
                      "commit_sha": args.commit, "source_dirty": context["source_dirty"]}, indent=2))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, required=True)
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    parser.add_argument("--sdk", type=Path, default=Path(sdk) if sdk else None)
    parser.add_argument("--variant", choices=["debug", "internalTesting", "lab", "labP23", "neuralLab", "denoiseLab"], required=True)
    parser.add_argument("--phase", choices=["p0", "p1", "p2"], default="p0", help="Explicit manifest/runtime policy; never infer implementation from a build")
    parser.add_argument("--commit", required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--expected-certificate-sha256")
    parser.add_argument("--allow-dirty", action="store_true", help="Local experiments only; metadata records dirty source")
    args = parser.parse_args()
    try:
        prepare(args)
    except (ValueError, OSError) as error:
        parser.exit(1, f"APK verification failed: {error}\n")


if __name__ == "__main__":
    main()

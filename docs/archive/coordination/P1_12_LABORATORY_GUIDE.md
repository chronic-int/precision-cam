# P1.12 private experimental laboratories

2026-10-20. These experiments do not qualify enhanced photography or a public alpha.
The normal Natural JPEG camera remains independently buildable with minSdk23.
No APK is publicly published, and no physical phone is installed automatically.

## Build and verify

Use the pinned SDK/JDK documented in README. On Windows substitute gradlew.bat.

```sh
./gradlew -PincludeNeuralLab=true -PcameraTestBuildType=lab verifyFoundationConfiguration verifyExperimentalIsolation :core:contracts:test :app:assembleDebug :app:lintDebug :app:assembleLab :app:lintLab :app:assembleLabAndroidTest :lab:neural:assembleDebug :lab:neural:lintDebug :lab:neural:assembleDebugAndroidTest --no-daemon --console=plain --max-workers=2
python -m unittest discover -s tools -p 'test_*.py'
```

| Application | APK relative to checkout | Identity / version / minimum |
| --- | --- | --- |
| Normal camera | app/build/outputs/apk/debug/app-debug.apk | com.precisioncam.app / 0.1.12-p1-dev (5) / API23 |
| Camera Lab | app/build/outputs/apk/lab/app-lab.apk | com.precisioncam.app.lab / 0.1.12-p1-lab-dev (5) / API23 |
| CPU control Lab | lab/neural/build/outputs/apk/debug/neural-debug.apk | com.precisioncam.neurallab / 0.1.12-cpu-lab-dev (1) / API24 |

The camera Lab uses its own package-private journal, FileProvider authority and
Pictures/Precision Cam Lab gallery album. It never imports the normal app's retained files.
Its experiments are disabled on launch; settings opt-in is session-only. The CPU
Lab has no camera/media/network permission and no model downloads. Normal builds
exclude the optional module entirely. Both camera APK dependency graphs and ZIP
payloads are checked for accidental neural runtime/model inclusion.

The CPU Lab contains only two authored, hash-pinned CC0 analytic controls and
LiteRT2.3 CPU runtime. They are identity and Gaussian blur, not trained photographic
enhancers. Initialization success is insufficient: output must match an independent
reference. Gaussian deliberately fails the texture gate. GPU/NPU are not enabled.

## Private test artifacts

Open the private repository's Actions, **P1.12 isolated Android laboratories**, and
select the successful run for the exact tested source SHA. Its
`p112-lab-apks-<SHA>-<run>-<attempt>` artifact contains camera/cpu bundles. Native
test failure prevents that APK artifact upload. The separate evidence artifact
retains sanitized status and measurements even after failure. Retention is14days.
No release asset, Pages deployment or public download is created.

Each bundle includes an APK, SHA256SUMS and build-metadata.json with source SHA,
package/version, certificate SHA256, signing verification, manifest and payload
policy. Compare these before installation. Independently generated CI debug keys
are not a stable update certificate. On certificate mismatch stop and preserve
data; do not uninstall an existing application to force an update.

For local bundles use a clean committed checkout and a fresh output directory:

```sh
python tools/apk_bundle.py --apk app/build/outputs/apk/lab/app-lab.apk --variant lab --phase p1 --commit <40-character-source-SHA> --output-dir .verification/p112-camera-bundle
python tools/apk_bundle.py --apk lab/neural/build/outputs/apk/debug/neural-debug.apk --variant neuralLab --phase p1 --commit <40-character-source-SHA> --output-dir .verification/p112-cpu-bundle
```

Local native harness explicitly rejects phones and checks the selected AVD before
installing the two Labs. Use only an isolated emulator created for this purpose:

```sh
python tools/run_android_laboratories.py --serial emulator-5580 --expected-avd PrecisionCam_P1_API29 --camera-source emulated --output .verification/p112-android.json
```

API28 may use `--expected-avd PrecisionCam_P1_API28 --storage-only` with its own
serial. This does not test its camera. `--allow-dirty` is development-only and
records uncommitted source explicitly; CI forbids it. Requested emulator camera
source is recorded as a launch setting, never sensor or physical qualification.

## Later physical validation by the owner

1. Preserve the installed normal app and photographs. Verify approved SHA, APK
   checksum, package and certificate. Install only the separately identified Lab
   APKs after choosing the intended device; never use an unqualified generic ADB
   target. API23 can run Camera Lab but cannot install the API24 CPU Lab.
2. Grant Camera only through the visible action. Point at a non-private test sheet.
   Check preview, one Natural JPEG, Review/orientation, private retention/retry,
   front/rear switch and portrait/landscape. Do not export private photographs.
3. Open Camera Lab settings. Confirm experiments initially off. Enable local
   experiments and bound-resolution telemetry. Compare Bound JPEG with acquired
   and saved measurements; a bound size is not a saved-photo promise. High-resolution
   capture must remain disabled with its qualification/adapter blockers.
4. In CPU Lab explicitly enable controls and Run identity/Gaussian separately.
   Expect reference PASS, identity change0 and Gaussian texture FAIL. Record local
   latency and before/after memory snapshots; they are not peaks or thermal proof.
   Cancel, rotate/recreate and retry; no operation should run merely on launch.
5. Verify the original normal app still opens and retains its own photographs.
   Record failures with version, stage and controlled code; sharing is voluntary.
   No automatic telemetry or photo attachment is present.

Follow the existing controlled native-camera comparison protocol for photographic
quality. Emulator timings and an 8x8 metadata-heavy file fixture are not physical
image-quality or high-resolution evidence. Do not enable trained models, higher
sensor modes or public distribution from these results alone.

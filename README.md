# Precision Cam

[License](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md) · [Contributing](CONTRIBUTING.md) · [Code of conduct](CODE_OF_CONDUCT.md) · [Security](SECURITY.md)

A native Android camera foundation focused on reliable capture, truthful image
processing, runtime feature detection and offline privacy.

**Current stage: P2.5 refinement, prepared for `main`.** Natural JPEG photographs and
CameraX MP4 recording work with durable private recovery, fluid zoom, exposure, tap
focus, grid (thirds or centre cross), horizon level, self-timer, torch, flash
(off/auto/on) and optional mirrored selfies. The suites run on disposable API 29
emulators. This revision has **no physical-device validation**.

Photo, Night, Portrait, Pro and Video are the executable camera modes; the other eight remain Planned in
the mode library. Photos are processed on the phone's own processor and stay on the phone: see
"Shutter routes" in the [engine contract](docs/architecture/PRECISION_ENGINE_CONTRACT.md). Portrait uses a small
person-outline model without any inference runtime. A separately buildable DnCNN CPU laboratory uses a
registered synthetic chart and is not part of the camera APK.

Read the [P2.5 runtime and UX report](docs/coordination/P2_5_RUNTIME_AND_UX_REPORT.md),
which holds the open findings, and the
[P2.5 refinement report](docs/coordination/P2_5_REFINEMENT_ENGINEERING_REPORT.md).
The P2.1 to P2.4 reports in docs/coordination/ are historical.

## Repository

```text
app/                          Native Compose camera UI and Android adapters
  .../camera/                 CameraX coordinator, Camera2 probe, thermal monitor
  .../media/                  Separate durable JPEG/MP4 journals, publication and SAF
core/contracts/               Pure Kotlin capability/policy and interface module
  .../device/                 Per-camera support and session evidence
  .../camera/                 Capture and photo admission contracts
  .../processing/             Precision Engine and frame ownership
  .../neural/                 Optional backend qualification
  .../video/                  Independent recording lifecycle
  .../performance/            Memory/time/thermal admission
  .../media/                  Published versus privately retained output
gradle/                       Version catalog and pinned wrapper
docs/product/                 Scope and experience requirements
docs/architecture/            System, capability, engine, ADRs, research and gates
docs/roadmap/                 P1 implementation and preserved full product vision
docs/coordination/            Ownership, results, file list and reproducible handoff
```

Antigravity exclusively owns docs/ux/, docs/modes/, docs/qa/ and distribution/site/.
Their documents and gated static website are present in this staging-derived tree.
Production Compose implementation belongs to Codex under the current engineering assignment.

Visit the [official Precision Cam website](https://chronic-int.github.io/precision-cam/) for Android APK downloads. See [site/README.md](site/README.md) to publish a new version.

## Build and test

Use a JDK compatible with Gradle 9.6.1; the verified local host is Temurin 25.0.1.
Set JAVA_HOME to its JDK directory. Bare java on this machine points to Java 8,
so do not rely on PATH alone. Source/bytecode target is Java 17; see ADR 0001 for
the pinned AGP's JDK 17 lint issue and the separate build-runtime requirement.

Android: install base platform API 37 (package platforms;android-37.0), Build
Tools 36.0.0 and platform-tools through Android Studio/official Android CLI.
Set ANDROID_HOME or an ignored local.properties containing sdk.dir pointing to
that SDK. Use base API 37, not a preview/canary platform. No NDK is needed.

With the current Android CLI, replace <SDK> with the absolute SDK path:

```powershell
android --no-metrics --sdk '<SDK>' sdk install 'platforms/android-37.0'
android --no-metrics --sdk '<SDK>' sdk install 'build-tools/36.0.0'
android --no-metrics --sdk '<SDK>' sdk install 'platform-tools'
.\gradlew.bat verifyFoundationConfiguration :app:assembleDebug :app:lintDebug :core:contracts:test --console=plain --max-workers=2
```

On macOS/Linux use ./gradlew with the same tasks. The wrapper downloads Gradle
9.6.1 and verifies its pinned distribution SHA-256. Dependencies need network on
first build. This does not introduce a network dependency into the installed app.
Versions are in gradle/libs.versions.toml; rationale and retrieval evidence are
in docs/architecture/RESEARCH.md and ADR 0001.

The standalone APK command is:

```sh
./gradlew :app:assembleDebug
```

On Windows use `.\gradlew.bat :app:assembleDebug`. This produces the development
preview at `app/build/outputs/apk/debug/app-debug.apk`, application ID
`com.precisioncam.app`, version `0.2.3-p2-dev` / code `8`, minimum Android 6.0
(API 23). These are manifest/build properties, not evidence of device installation.
See [APK build, internal artifacts and installation](docs/coordination/APK_BUILD_AND_INSTALL.md)
and [signing and proposed release architecture](docs/architecture/APK_DISTRIBUTION.md).
Controlled testing uses a separately signed, non-debuggable `internalTesting`
candidate; persistent signing is blocked until the owner supplies an approved key.

For an independently installable experiment, use `./gradlew :app:assembleLab`:
`app/build/outputs/apk/lab/app-lab.apk`, `com.precisioncam.app.lab`, version
`0.2.3-p2-lab-dev` / code `8`. It has separate private storage and does not migrate
the normal app's photographs. Do not install the normal debug APK over the owner's
app or uninstall an existing Lab to bypass a certificate mismatch. Compare the
installed and candidate certificates first. Audio is off initially; microphone
permission and Record are separate explicit actions. API 23–28 Video uses private
retention and user-chosen export; runtime compatibility there remains unverified.

P2 verification adds:

```powershell
python -m unittest discover -s tools -p 'test_*.py'
.\gradlew.bat -PincludeNeuralLab=true -PincludeDenoiseLab=true -PcameraTestBuildType=lab verifyFoundationConfiguration verifyExperimentalIsolation :core:contracts:test :app:assembleLab :app:lintLab :app:assembleLabAndroidTest :lab:neural:assembleDebug :lab:neural:lintDebug :lab:neural:assembleDebugAndroidTest :lab:denoise:assembleDebug :lab:denoise:lintDebug :lab:denoise:assembleDebugAndroidTest --no-daemon --console=plain --max-workers=2
```

The guarded native harness `tools/run_android_laboratories.py --phase p2` requires
an explicitly selected, allowlisted disposable emulator. It must never target an
owner's phone. The private laboratory workflow retains source-bound APKs only after
the native suites pass; artifact IDs, SHA-256 and signing identities are in the report.

Optional CPU applications are separate from the camera APK: `com.precisioncam.neurallab`
(identity/Gaussian controls, minSdk24) and `com.precisioncam.denoiselab` (trained,
fixed-size grayscale DnCNN chart experiment, minSdk24). Neither is AI-enhanced
photography. See the [model review](experiments/denoise/MODEL_REVIEW.md).
Before any authorized Lab update, run the read-only
[installation preflight](docs/coordination/LAB_INSTALL_PREFLIGHT.md). Do not uninstall
an existing Lab or clear its media to resolve a certificate mismatch.

Core contracts can be tested without an Android SDK:

```powershell
.\gradlew.bat -PcoreOnly=true :core:contracts:test --console=plain
```

Core-only mode intentionally excludes app from Gradle settings; it never verifies
Android resources, dexing, Compose or platform compatibility. Android tasks use
the default settings without coreOnly. Test report: core/contracts/build/reports/
tests/test/index.html. Debug APK: app/build/outputs/apk/debug/app-debug.apk.

Observed results and NOT RUN device checks are recorded in
[BUILD_AND_TEST_RESULTS.md](docs/coordination/BUILD_AND_TEST_RESULTS.md). Physical
camera/quality/latency/thermal claims require evidence for the tested revision.
P0 canonical APIs and historical supporting corrections are in the
[technical truth ledger](docs/coordination/P0_TECHNICAL_TRUTH_LEDGER.md); fresh
alignment evidence and review triage are in the
[final technical handoff](docs/coordination/P0_CODEX_FINAL_HANDOFF.md).
[P0_HARDENING_REPORT.md](docs/coordination/P0_HARDENING_REPORT.md) records the earlier
assignment. Historical P1 implementation and test evidence are in the
[P1 implementation report](docs/coordination/P1_CODEX_IMPLEMENTATION_REPORT.md)
and [Android runtime contract](docs/architecture/P1_ANDROID_RUNTIME.md).
The earlier P1.9 follow-up introduced the modular Obsidian UI and bounded photographic
resolution/measurement improvements. Read the [P1.9 redesign report](docs/coordination/P1_PREMIUM_REDESIGN_REPORT.md),
[quality investigation and physical comparison protocol](docs/coordination/P1_IMAGE_QUALITY_INVESTIGATION.md),
and [legacy status](docs/coordination/P1_LEGACY_COMPATIBILITY_STATUS.md).
P1.10 raises ordinary JPEG exploration to 12.9 MP, records resolution sources and
separate performance stages, and keeps the 32 MiB payload gate. P1.11 adds planning
contracts and an isolated host CPU control experiment; no neural enhancement is active
in the camera APK. Read the [resolution/performance report](docs/coordination/P1_10_RESOLUTION_PERFORMANCE_REPORT.md)
and [neural feasibility report](docs/coordination/P1_11_NEURAL_FEASIBILITY_REPORT.md).
P1.12 adds separately installable camera/CPU laboratories and bounded file ingress,
with high-resolution capture disabled pending qualification. Read the
[experimental sprint report](docs/coordination/P1_12_EXPERIMENTAL_SPRINT_REPORT.md)
and [laboratory guide](docs/coordination/P1_12_LABORATORY_GUIDE.md).
The late UX/QA handoff is reconciled in the [technical alignment](docs/coordination/P1_10_ANTIGRAVITY_TECHNICAL_ALIGNMENT.md).
Earlier physical results do not validate this build. Default identity is 0.2.3-p2-dev,
versionCode 8; controlled candidates require an explicitly allocated code above 8.
GitHub Actions validates JVM contracts and Android compile/lint in separate jobs.
An optional manual `emulator_tests` input also runs permission UI, CameraX and
storage instrumentation on an isolated API 29 emulator. This remains separate
from physical camera validation. Source/CI changes trigger builds; docs-only pushes do not.
The workflow verifies pushes to p0/codex-foundation, p1/codex-camera-runtime, integration/p0 and main
when that workflow revision is present on each branch. Validated private branch
builds retain an APK/checksum/metadata artifact for 14 days; PRs retain reports
but do not upload an installable APK. This does not create or update other branches.
Confirm the resulting run's `head_sha` before citing any artifact or test result.

## Architecture and workflow

Start with [product scope](docs/product/PRODUCT_REQUIREMENTS.md),
[system architecture](docs/architecture/SYSTEM_ARCHITECTURE.md),
[capability contract](docs/architecture/CAPABILITY_CONTRACT.md), and
[Precision Engine contract](docs/architecture/PRECISION_ENGINE_CONTRACT.md).
Core has no Android or app dependency. App implements CameraX 1.6.2 adapters;
Camera2 supplies advertised ranges and observes actual session configuration.
Readiness requires a current configured session and visible preview stream.
Natural uses the device pipeline. Adaptive and Maximum add on-device CPU processing; see the
[engine contract](docs/architecture/PRECISION_ENGINE_CONTRACT.md). Neither has physical-device quality evidence yet.
Contract tests and synthetic storage fixtures grant no hardware capability proof.
Video has a separate verified Preview/encoder session, admission policy, feature
controller and media journal; it does not pass through PhotoPolicy. Read the
[mode/Video architecture](docs/architecture/P2_MODE_AND_VIDEO_ARCHITECTURE.md) and
[Antigravity/runtime alignment](docs/coordination/P2_DESIGN_RUNTIME_ALIGNMENT.md).

`main` is the target branch; work on a separate branch and integrate it with owner
approval. `integration/p0` and the `p1/*` branches are historical. Never let two agents
edit/commit the same working tree or silently change ownership. Review the
[coordination contract](docs/coordination/P0_CONTRACT.md) before contributing.
Commit related units; include commands and observed results. No force pushes,
protected/default branch integration without owner approval.

The normal camera has no accounts, telemetry SDKs, model downloads or third-party neural runtime.
It uses the network for one thing: `UpdateCheck` reads the number of the newest version from the project's
site once a day, sends nothing about the owner or the phone, and can be switched off in the settings. The gallery groups people and scenery with three small networks that
run in this project's own Kotlin code; what they find stays in the app's private storage, and the
owner can switch it off, which erases it. Its application ID remains com.precisioncam.app. Optional P1.12
laboratories use separate IDs and private storage; see the [laboratory guide](docs/coordination/P1_12_LABORATORY_GUIDE.md).
They are internal experiments, not a release or qualified photographic enhancement.
SDKs, build caches, local paths and verification artifacts are
ignored. Do not commit secrets, personal device identifiers or private images.

The bundled JetBrains Mono font uses the SIL Open Font License 1.1;
the licence text ships in app/src/main/assets/licenses/. The gallery's networks come from MediaPipe and
TensorFlow (Apache 2.0), dlib (public domain) and face-api (MIT); see
core/contracts/src/main/resources/gallery-networks.LICENSE.txt.

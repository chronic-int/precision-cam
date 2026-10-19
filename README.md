# Precision Cam

A native Android camera foundation focused on reliable capture, truthful image
processing, runtime feature detection and offline privacy.

**Current stage: P0 foundation and contract hardening.** The app is an explicitly labelled
Compose shell. It does not open a camera, capture media, record video, run a
model or simulate those features. Antigravity's supporting work is preserved in
`integration/p0`; final supporting alignment, independent review and owner approval
remain pending. The technical alignment branch is `p0/final-codex-sync`, based on
reviewed staging commit `d42c19d80ebc751bf5dabdc9f828fa64e653eaf6`.
P1 has not been authorized.

## Repository

```text
app/                          Android entry point and foundation screen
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
docs/roadmap/                 Sequenced P1 proposal
docs/coordination/            Ownership, results, file list and reproducible handoff
```

Antigravity exclusively owns docs/ux/, docs/modes/, docs/qa/ and distribution/site/.
Their documents and gated static website are present in this staging-derived tree.
feature/camera-ui is reserved and intentionally uncreated.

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
`com.precisioncam.app`, version `0.0.1-p0-dev` / code `1`, minimum Android 6.0
(API 23). These are manifest/build properties, not evidence of device installation.
See [APK build, internal artifacts and installation](docs/coordination/APK_BUILD_AND_INSTALL.md)
and [signing and proposed release architecture](docs/architecture/APK_DISTRIBUTION.md).
Controlled testing uses a separately signed, non-debuggable `internalTesting`
candidate; persistent signing is blocked until the owner supplies an approved key.

Core contracts can be tested without an Android SDK:

```powershell
.\gradlew.bat -PcoreOnly=true :core:contracts:test --console=plain
```

Core-only mode intentionally excludes app from Gradle settings; it never verifies
Android resources, dexing, Compose or platform compatibility. Android tasks use
the default settings without coreOnly. Test report: core/contracts/build/reports/
tests/test/index.html. Debug APK: app/build/outputs/apk/debug/app-debug.apk.

Observed results and NOT RUN device checks are recorded in
[BUILD_AND_TEST_RESULTS.md](docs/coordination/BUILD_AND_TEST_RESULTS.md). All physical
camera/quality/latency/thermal claims remain unverified until device testing.
Current canonical APIs and supporting corrections are in the
[technical truth ledger](docs/coordination/P0_TECHNICAL_TRUTH_LEDGER.md); fresh
alignment evidence and review triage are in the
[final technical handoff](docs/coordination/P0_CODEX_FINAL_HANDOFF.md).
[P0_HARDENING_REPORT.md](docs/coordination/P0_HARDENING_REPORT.md) records the earlier
assignment. GitHub Actions
validates JVM contracts and Android compile/lint in separate jobs; this is not
an emulator or real-camera run. Source/CI changes trigger it; docs-only pushes do not.
The workflow verifies pushes to p0/codex-foundation, integration/p0 and future main
when that workflow revision is present on each branch. Validated private branch
builds retain an APK/checksum/metadata artifact for 14 days; PRs retain reports
but do not upload an installable APK. This does not create or update other branches.
`p0/final-codex-sync` is outside the automatic push filter; use `workflow_dispatch`
with that exact branch and confirm the resulting run's `head_sha` before citing it.

## Architecture and workflow

Start with [product scope](docs/product/PRODUCT_REQUIREMENTS.md),
[system architecture](docs/architecture/SYSTEM_ARCHITECTURE.md),
[capability contract](docs/architecture/CAPABILITY_CONTRACT.md), and
[Precision Engine contract](docs/architecture/PRECISION_ENGINE_CONTRACT.md).
Core has no Android or app dependency. App assembles adapters in future milestones.
CameraX 1.6.2 is the planned mainstream stack, with narrowly justified Camera2 use.
No runtime camera probe, Android lifecycle coordinator, media adapter or image
processor exists in this shell. A pure, tested state reducer and qualification
policies now exist. Examples/tests are simulations, never hardware results.

Use p0/final-codex-sync for this final technical alignment. Earlier lead and
supporting heads remain preserved in integration/p0. Never let two agents
edit/commit the same working tree or silently change ownership. Review the
[coordination contract](docs/coordination/P0_CONTRACT.md) before contributing.
Commit related units; include commands and observed results. No force pushes,
protected/default branch integration or P1 transition without owner approval.

No accounts, telemetry SDKs, INTERNET permission, model downloads, proprietary
SDKs, signing keys or production release are part of P0. Package/application ID
remains com.precisioncam.app; changing its update identity requires owner review.
SDKs, build caches, local paths and verification artifacts are
ignored. Do not commit secrets, personal device identifiers or private images.

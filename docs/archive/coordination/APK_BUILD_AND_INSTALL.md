# APK build, private artifacts and installation

Updated 21 October 2026 for the P2.2/P2.3 private engineering candidate. Exact
source, bytes, certificates and executed gates are recorded in
[P2_PHYSICAL_TEST_CANDIDATE.md](P2_PHYSICAL_TEST_CANDIDATE.md). Older P0/P1 reports
remain historical. Photo and Video execute; the other 11 camera modes and
photographic neural enhancement are unavailable in this build.

## Build identities

| Build | Package | Version / code | Minimum Android | Purpose |
| --- | --- | --- | --- | --- |
| Normal Debug | `com.precisioncam.app` | `0.2.3-p2-dev` / 8 | API23 | Development baseline; do not overwrite an owner's app automatically |
| Camera Lab | `com.precisioncam.app.lab` | `0.2.3-p2-lab-dev` / 8 | API23 | Separate storage; experimental Photo/Video candidate |
| Optional CPU controls | `com.precisioncam.neurallab` | `0.2.1-cpu-lab-dev` / 2 | API24 | Identity and Gaussian numeric controls |
| Optional trained Lab | `com.precisioncam.denoiselab` | `0.2.3-denoise-lab-dev` / 1 | API24 | Trained grayscale DnCNN on a registered synthetic chart |

The Labs do not migrate the normal app's photographs. No inference runtime or
model enters either camera APK. The trained Lab is not an AI Photo profile and
accepts no gallery/camera input. ABI and runtime support need execution evidence;
minSdk is not a universal physical-compatibility claim. API23-28 camera/Video
physical testing is NOT RUN; the prior API28 camera/HAL issue remains OPEN.

Use the pinned wrapper, compatible JDK (verified local Temurin25.0.1), base
platform37.0, Build Tools36.0.0 and platform-tools. Set JAVA_HOME and ANDROID_HOME;
the bare java on the development host points to Java8. See [README](../../../README.md).

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleLab
.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:lintDebug :app:lintLab --no-daemon --console=plain --max-workers=2
python -m unittest discover -s tools -p 'test_*.py'
```

Normal output: `app/build/outputs/apk/debug/app-debug.apk`. Recommended isolated
camera output: `app/build/outputs/apk/lab/app-lab.apk`. Optional CPU modules are
included only with `-PincludeNeuralLab=true` or `-PincludeDenoiseLab=true`; build
`:lab:neural:assembleDebug` or `:lab:denoise:assembleDebug` respectively.

Build reproducibility means pinned, reviewable inputs and a documented procedure,
not guaranteed identical bytes across hosts. Debug certificates differ and some
transitive/hosted inputs remain unlocked. Always retain actual APK hash, source,
certificate and version. A controlled non-debuggable `internalTesting` candidate
requires owner-provided approved signing secrets and an allocated versionCode
above8. Do not invent a persistent key, commit a keystore/password or print secrets.

CAMERA is requested through explicit visible action. RECORD_AUDIO is optional,
off initially, and requires opt-in; a later Record action starts recording.
WRITE_EXTERNAL_STORAGE (and Android's implied READ) is bounded through API28 for
explicit legacy Photo gallery saving; denied/partial grants preserve a private
original. Legacy Video remains private with explicit SAF export. No INTERNET,
location, read-media, telemetry or background recording service is introduced.
AndroidX's own signature-protected dynamic receiver permission is internal, not
an additional runtime request. The two CPU Labs request no permissions.

## Verify and retain source-bound bytes

Run at a clean committed source HEAD; use a new empty output directory:

```powershell
$sourceCommit = git rev-parse HEAD
python tools/apk_bundle.py --apk app/build/outputs/apk/lab/app-lab.apk --sdk "$env:ANDROID_HOME" --variant lab --phase p2 --commit $sourceCommit --output-dir '<new-private-bundle-directory>'
```

The helper checks source identity/cleanliness, manifest and payload policy,
`apksigner` v1/v2 and 16KiB native alignment. It writes a versioned APK,
`SHA256SUMS` and `build-metadata.json`. The default camera Lab filename is
`precision-cam-0.2.3-p2-lab-dev-vc8-<40-character-source>-lab.apk`.
A dirty experiment is never equivalent to a committed candidate.

## Obtain the private CI artifact

1. Sign into GitHub with access to private `chronic-int/precision-cam`.
2. Open the exact successful run linked from the candidate report. Confirm its
   complete `head_sha`, source_dirty=false, jobs and native result files.
3. Download `p23-lab-apks-<source>-<run>-<attempt>` from the laboratory workflow.
   Camera, CPU-control and trained-Lab folders each contain APK, checksum and
   metadata. The Lab upload follows build, Lint, policy and complete native gates.
4. Extract the ZIP. Keep metadata/checksums beside the APK. Compare the actual
   package/version/certificate and SHA-256 with the intended candidate before use.

Artifacts expire after14days and require private-repository access. They are not
public downloads. The preserved normal foundation workflow covers configured
source/integration/main branches and retains `precision-cam-debug-<source>-<run>-<attempt>`
after build/Lint/policy checks. Its optional native suite runs afterwards; artifact
presence does not establish that suite passed. Reports upload separately, including
available failure evidence. PRs do not upload an installable APK. No Release,
public repository or Pages deployment is created. Docs-only pushes do not rebuild;
use the report's tested executable SHA rather than relabelling an older artifact.

```powershell
Get-FileHash -Algorithm SHA256 -LiteralPath '<extracted-apk>'
```

Compare the complete digest with SHA256SUMS and metadata. An artifact ZIP's digest
is distinct from the APK digest. A hash verifies bytes; authenticity also depends
on the trusted run and signing certificate.

## Installation requires a new authorized device session

**The owner's existing Lab update is BLOCKED until its installed certificate and
retained-media status are checked.** Historical P1.12/CI and local certificates
differ; none is assumed to be the currently installed certificate. Increasing
versionCode does not solve a signing mismatch. Do not uninstall, clear data,
migrate originals, downgrade or overwrite a package to bypass it.

Follow [LAB_INSTALL_PREFLIGHT.md](LAB_INSTALL_PREFLIGHT.md). The read-only helper
compares package/API/version/certificates and fixed-directory media counts; it
never installs, uninstalls, copies photographs or clears data. UNKNOWN retention
blocks an existing update. A CLI authorization flag cannot replace owner consent.
The helper only accepts Camera Lab. Existing CPU-control/trained-Lab installations
need their own certificate/version verification; do not assume package absence or
overwrite another Lab. Compatible signing is not camera qualification. Controlled signing remains blocked
until the owner approves key custody and supplies appropriate secrets.

After approval and a compatible preflight, transfer the extracted APK to Files
or use explicitly selected ADB. Do not target every connected device or run the
disposable-emulator test harness on a physical phone. No installation is executed
by this document or the build tool.

```powershell
adb -s '<authorized-test-target>' install -r '<approved-compatible-lab-apk>'
```

For a first installation use only an owner-approved package after checking it is
absent. Android8+ may request per-source unknown-app permission; older releases
use a device-wide control. Follow system/device policy, preserve Play Protect,
and disable the installation-source permission afterwards. No public Chrome URL
exists yet. Record source/APK/certificate/version, API/ABI, date and controlled OS
result without serials, accounts or unredacted dumps.

Installation PASS means installation and launch were observed. Test actual preview,
JPEG readability/orientation/integrity, Photo/Video switching, native recording,
pause/resume/finalization/publication and interrupted private recovery separately.
Use the candidate report's physical priorities; emulator tests and historical
phone results do not qualify this revision.

## Diagnose failures

| Observation | Action |
| --- | --- |
| UPDATE_INCOMPATIBLE / package conflict | Compare installed/candidate certificates; obtain a compatible signed update or an owner-approved non-destructive alternative. Never uninstall automatically. |
| VERSION_DOWNGRADE | Check allocated codes; do not bypass with downgrade flags. |
| OLDER_SDK / NO_MATCHING_ABIS | Compare API and ABI against this exact APK's metadata; do not assume minSdk proves runtime compatibility. |
| TEST_ONLY / parse or signature error | Use an assemble artifact, extract the ZIP, check full SHA-256 and signature; reject truncated/modified bytes. |
| Insufficient storage | Record the failure and ask the owner to free space; preserve retained originals. |
| Unknown-app / managed-device block | Follow Android/admin policy; do not disable security protections. |
| 404 / expired artifact | Use the intended private account and current successful exact-source run. |
| Installed but preview/recording fails | Record permission/privacy/lifecycle/thermal/storage state; preserve originals and do not claim device support. |

Future approved website and versioned Release architecture remains in
[APK_DISTRIBUTION.md](../architecture/APK_DISTRIBUTION.md). Official references:
[build tools](https://developer.android.com/build/building-cmdline),
[signing](https://developer.android.com/studio/publish/app-signing),
[apksigner](https://developer.android.com/tools/apksigner) and
[private artifact access](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/download-workflow-artifacts).

# APK build, installation and P1 camera testing

2026-10-20. The authorized P1 alpha implements CameraX preview and Natural JPEG.
An APK build, signature check or installation does not verify photography, video,
ISP, thermal behavior, image quality or device compatibility. No simulated camera
controls or camera output are included in production. Synthetic Android-test
JPEG fixtures exercise storage only and are not camera evidence.

## Build the development preview

Use the repository wrapper, Temurin 25.0.1/JAVA_HOME, SDK base platform 37.0,
Build Tools 36.0.0 and platform-tools. README documents setup. Python 3.10+ is
needed only for the additional artifact checks, not for assembling the APK.

```sh
./gradlew :app:assembleDebug
```

Windows equivalent:

```powershell
.\gradlew.bat :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`. Default identity:

| Property | Value |
| --- | --- |
| Application ID | com.precisioncam.app (unchanged; no build-type ID suffix) |
| versionName / versionCode | 0.1.12-p1-dev / 5 |
| Launcher label | Precision Cam Dev Preview |
| In-app status | P1 / Internal camera alpha; Natural JPEG only |
| Minimum / target API | 23 (Android 6.0) / 37 |
| Debuggable / signing | Yes / ordinary local Android debug certificate |

CAMERA is requested only through the visible user action. WRITE_EXTERNAL_STORAGE
has maxSdkVersion 28 and is requested, together with its bounded implied READ,
only for an explicit legacy gallery save;
capture can retain privately without it. No microphone, location, read-media or
INTERNET permission is requested.
Android implies READ_EXTERNAL_STORAGE from WRITE through API 28; the source does
not separately declare READ. The legacy launcher explicitly requests both runtime
grants; partial grants retain privately, since URI readback also needs READ.
APK policy checks distinguish that bounded manifest implication
from an unexpected explicit read or network-state permission.
The merged AndroidX manifest includes the app's own signature-protected
`com.precisioncam.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; this is internal
receiver protection, not a runtime user permission. Do not remove it to claim an
empty manifest. Current APK native ABIs are recorded in artifact metadata; actual
OS/ABI installation and runtime behavior must be tested on devices.

The procedure is repeatable with pinned wrapper/build inputs. It does not promise
byte-identical APKs across independent hosts: debug keys differ, and transitive
dependencies/hosted SDK images are not fully locked. Retain the actual APK hash,
signing certificate fingerprint, version and commit for every test installation.
Android documents [command-line APK builds](https://developer.android.com/build/building-cmdline).

Full local verification:

```powershell
.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:lintDebug --console=plain --max-workers=2
python -m unittest discover -s tools -p 'test_*.py'
$sourceCommit = git rev-parse HEAD
python tools/apk_bundle.py --apk app/build/outputs/apk/debug/app-debug.apk --sdk "$env:ANDROID_HOME" --variant debug --phase p1 --commit $sourceCommit --output-dir app/build/distributions/debug
```

Set ANDROID_HOME to the SDK first; the helper also accepts ANDROID_SDK_ROOT.
Use a new empty output directory for each bundle; it never silently replaces an
existing bundle. It verifies source HEAD and cleanliness, manifest policy,
`apksigner verify` (API 23+, v1/v2) and 16 KiB native-library alignment using
Build Tools. It produces an APK, SHA256SUMS and build-metadata.json. A local
`--allow-dirty` experiment explicitly records dirty source and must not be treated
as a committed or publishable build. CI never uses that override.

For an authorized, isolated emulator or consenting test device, wait for Android
to finish booting before running the native suite. Select the intended serial;
do not silently target every connected device:

```powershell
$env:ANDROID_SERIAL = '<intended-test-serial>'
.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon --console=plain --max-workers=2
```

The tests capture real CameraX JPEGs and clean up their own media. Storage tests
also use explicitly synthetic JPEG fixtures, including private retention and the
API 23-28 gallery path; those fixtures never establish camera capability evidence.
API-specific assumptions produce skips, which must be counted separately from
passes. The legacy storage fixture grants both bounded permissions directly;
this establishes storage behavior, not native storage-dialog acceptance.
The optional permission helper is limited to a fresh isolated API 29
emulator: it changes that fixture's camera permission and OS thermal test override,
then clears the override. Do not run it against a user/physical device. Native
and permission results from an emulated sensor do not establish physical quality,
thermal safety or OEM compatibility.

## Obtain the private CI artifact

1. Sign into GitHub with read access to chronic-int/precision-cam. Open Actions,
   Android foundation verification, then the successful run for the intended exact commit.
2. Confirm both contracts and android jobs passed. Source branches covered by
   this workflow are p0/codex-foundation, p1/codex-camera-runtime, integration/p0 and main;
   other branches do not receive this workflow revision until separately integrated.
3. In Artifacts download
   `precision-cam-debug-<40-character-commit>-<run-id>-<attempt>` and extract its ZIP.
   Do not attempt to install the ZIP. Artifacts expire after 14 days and require
   repository access; they are not public release downloads.
4. Retain the APK, SHA256SUMS and build-metadata.json together. Check that metadata's
   commit_sha, source_dirty=false, version, variant, run and certificate match
   your intended installation. A green workflow is not owner publication approval.

The APK filename is
`precision-cam-0.1.10-p1-dev-vc4-<40-character-commit>-debug.apk` by default.
Reports are separate `contract-reports-<sha>-<run>-<attempt>` (JUnit XML, HTML,
Python policy-test log and provenance) and `android-lint-reports-<sha>-<run>-<attempt>`.
Reports upload on failure where available; an APK uploads only after successful
tests, configuration, Android build, Lint and APK policy/signature checks.
APK upload is disabled for PRs. All upload steps require the intended private
source repository. No public repository upload, Release or Pages deployment exists.
The optional manual emulator suite runs after the build-verified APK is retained.
Its failure leaves the workflow red and preserves that private APK for troubleshooting;
artifact presence proves neither runtime-test success nor physical compatibility.
Inspect the actual run/results before describing its validation status.
GitHub documents [artifact download access](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/download-workflow-artifacts).

Check the extracted APK on a desktop:

```powershell
Get-FileHash -Algorithm SHA256 -LiteralPath '<downloaded-apk-path>'
```

Compare the complete digest with SHA256SUMS and metadata, not a shortened prefix.
On Linux/macOS a SHA-256 utility can verify SHA256SUMS. The checksum detects changed
bytes; authenticity still depends on the trusted GitHub run and signing identity.
An Actions ZIP digest is different from the APK's SHA-256.

## Install and record the result

For a consenting tester's device, use Android 6.0+ and a supported APK ABI with
sufficient storage. Transfer the extracted APK over USB or download the private
artifact while authenticated, then open the APK in Files. No public Chrome
download URL exists yet. The later approved Release flow is described in
[APK_DISTRIBUTION.md](../architecture/APK_DISTRIBUTION.md).

On Android 8+ the system may request permission for the source app (Files or Chrome)
to install unknown apps. On older Android versions the setting is device-wide.
Authorize only the intended source for this test, then turn that installation
permission back off. Follow the OS prompts; keep Play Protect and device policy
protections enabled. Labels/settings vary by Android/OEM version. Registration,
enterprise or regional installation rules can also apply; see the official
[developer verification guidance](https://developer.android.com/developer-verification).
This assignment does not register a developer identity or promise universal sideload access.

Alternative with platform-tools and the tester's USB debugging authorization:

```sh
adb devices
adb install path/to/precision-cam.apk
```

For an existing installation, use `adb install -r` only after confirming the same
application ID and certificate and an appropriate versionCode. Independently
generated debug certificates commonly prevent updating another runner's APK.
Do not automatically uninstall: uninstalling removes app data. A tester may
explicitly choose a fresh installation after preserving any data they need.

Record source SHA, APK SHA-256, certificate SHA-256, versionCode/versionName,
Android/API, ABI, device class alias, exact install command/system message, launch
result and date. Avoid device serials, accounts and unredacted diagnostic dumps.
An installation PASS means package installation and launch were actually observed.
It does not establish camera success. Test real preview, capture, orientation,
saved JPEG readability and permission/lifecycle behavior separately using the P1
report's device checklist. Video and advanced processing remain unimplemented.
The build and artifact helper do not execute installation.

## Diagnose an installation failure

| Observation | Check / action |
| --- | --- |
| INSTALL_FAILED_UPDATE_INCOMPATIBLE / conflicting package | Compare certificate fingerprints with the installed app; stable ID alone is insufficient. Obtain the correctly signed update or explicitly plan a data-safe reinstall |
| INSTALL_FAILED_VERSION_DOWNGRADE | Compare versionCodes; build an approved update with a greater code. Do not use downgrade flags as the release rollback strategy |
| INSTALL_FAILED_OLDER_SDK | Check device API against minSdk 23; do not lower the requirement without compatibility work |
| INSTALL_FAILED_NO_MATCHING_ABIS | Compare the device ABI with metadata/native_abis; minSdk alone does not prove compatibility |
| INSTALL_FAILED_TEST_ONLY | Use the command-line assembleDebug artifact; do not distribute an Android Studio Run/testOnly APK |
| Invalid package / signature / parse error | Confirm it is the extracted APK, recheck SHA-256 and apksigner; discard truncated or modified downloads |
| Insufficient storage | Free space with the tester's consent and retry; do not delete unrelated files automatically |
| Unknown-app source, managed device or developer verification block | Record the OS message and follow official admin/Android guidance. Do not bypass security policy or disable Play Protect |
| Download requires sign-in / expired artifact / 404 | Use an authorized GitHub account and a current successful run; CI artifacts are temporary private test assets |
| Installs but no camera appears | Inspect permission, thermal pause, camera privacy switch, other apps and the displayed recovery state. Record failure without claiming device compatibility |

The [signing contract](https://developer.android.com/studio/publish/app-signing)
and [APK verification tool](https://developer.android.com/tools/apksigner) explain
identity/signature checks. Installation success must be evidenced separately;
current P1 evidence is in [P1_CODEX_IMPLEMENTATION_REPORT.md](P1_CODEX_IMPLEMENTATION_REPORT.md).
The earlier [APK_DISTRIBUTION_REPORT.md](APK_DISTRIBUTION_REPORT.md) is P0 history.

## P1.12 isolated variants

Normal debug remains minSdk23 with no inference dependency. The optional camera
Lab and API24 CPU control application have independent IDs and storage. Use the
[P1.12 laboratory guide](P1_12_LABORATORY_GUIDE.md) for their build, private artifacts,
model limitations and non-destructive physical-test procedure. Neither is publicly distributed.

# Build and test evidence

Historical initial foundation evidence at a4398cb. Current hardening results are
in [P0_HARDENING_REPORT.md](P0_HARDENING_REPORT.md); the original 16-test evidence
below is preserved as history, not the current suite count or contract schema.

Observed 2026-10-19 on Windows 11, PowerShell, Temurin 25.0.1, Gradle wrapper
9.6.1. This is Prompt A verification only, not P0 approval or camera acceptance.
Validated final source commit: ec0c6c12b14050ba1aa03b0a893cf767bd27aae6.
Core logic/tests were unchanged by that commit's manifest/resource refinements.

## Environment and setup

Initial workspace was empty and not a repository. Git author identity and Git
Credential Manager were configured. Java on PATH resolved to Java 8; JAVA_HOME
resolved to Temurin 25.0.1 and was used by Gradle. Installed global Gradle was
9.6.1. No SDK was at the normal local path and neither Android SDK variable was
set. No existing Android work was overwritten.

Installed official command-line tools 23.0 locally under ignored .tooling/android-sdk,
checking the downloaded archive against the official SDK metadata checksum.
Current sdkmanager forwards to the Android CLI; its old semicolon package syntax
did not install the requested platform/build tools despite exit code 0. Corrected
the invocation to the current CLI's slash-delimited package names. Then installed:

```powershell
& '.\.tooling\android-sdk\cmdline-tools\latest\bin\android.exe' --no-metrics --sdk 'D:\PRECISION CAM\.tooling\android-sdk' sdk install 'platforms/android-37.0'
& '.\.tooling\android-sdk\cmdline-tools\latest\bin\android.exe' --no-metrics --sdk 'D:\PRECISION CAM\.tooling\android-sdk' sdk install 'build-tools/36.0.0'
```

platform-tools 37.0.1 was also installed. Platform source.properties confirms
base API 37.0, revision 2, empty codename and PreviewSdkInt=0. local.properties
points at this SDK; it is ignored. No emulator image, NDK, model or proprietary
SDK was installed for this project. Gradle downloads its own normal build
dependencies. The wrapper pins the official distribution SHA-256:
`9c0f7faeeb306cb14e4279a3e084ca6b596894089a0638e68a07c945a32c9e14`.

## Commands and observed results

Commands ran from D:\PRECISION CAM. PASS means the named check completed; it does
not imply camera quality or runtime compatibility on physical hardware.

| Command | Observation |
| --- | --- |
| `gradle -PcoreOnly=true wrapper --gradle-version 9.6.1 --distribution-type bin` | PASS; BUILD SUCCESSFUL, 1m35s, wrapper generated |
| `.\gradlew.bat -PcoreOnly=true :core:contracts:test --console=plain` | PASS; BUILD SUCCESSFUL, 2m50s, 4 executed tasks. Actual JUnit XML: 16 tests, 0 failures, 0 errors, 0 skipped |
| `.\gradlew.bat :app:assembleDebug :app:lintDebug :core:contracts:test --console=plain --max-workers=2` (initial attempt) | FAIL; KotlinAndroidTarget/BaseVariant class loading when Android plugin existed only at app scope. No build success claimed for this attempt |
| Same combined command after root plugin fix | PASS; BUILD SUCCESSFUL, 4m25s, 50 actionable tasks (48 executed, 2 up-to-date). APK generated; core test task up-to-date against the successful 16-test run; initial lint had 2 warnings |
| `.\gradlew.bat -PcoreOnly=true :core:contracts:test --console=plain --max-workers=2` after root fix | PASS; 3s, 4 up-to-date tasks. Confirms updated core-only configuration; not a second fresh 16-test execution |
| `.\gradlew.bat :app:assembleDebug :app:lintDebug --console=plain --max-workers=2` after icon/backup refinement | PASS; BUILD SUCCESSFUL, 15s, 48 actionable tasks (24 executed, 24 up-to-date). Final SARIF: 0 issues |
| `git diff --cached --check` | PASS for source and final staged documentation; no whitespace errors |

Root plugin fix declares Android, Kotlin JVM and Compose compiler plugins together
at root with apply false. Final refinement adds a provisional native vector icon,
disabled legacy full backup and explicit cloud/device-transfer exclusions. It
resolves DataExtractionRules and MissingApplicationIcon warnings, without changing
capability policy. Initial build also warned that libandroidx.graphics.path.so
could not be stripped and would be packaged as supplied. This is a transitive
Compose library, not a custom imaging stage; no NDK is required to build this shell.

## Verifiable artifacts and policy coverage

- Debug APK: app/build/outputs/apk/debug/app-debug.apk (local, ignored).
- Lint HTML/SARIF: app/build/reports/lint-results-debug.html and
  lint-results-debug.sarif (local, ignored; final 0 issues).
- JUnit XML: core/contracts/build/test-results/test/TEST-com.precisioncam.core.camera.PhotoPolicyTest.xml.
- JUnit HTML: core/contracts/build/reports/tests/test/index.html.
- Merged manifest: app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml.

Merged manifest confirms minSdk 23 and targetSdk 37. Only the app-scoped
DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION signature permission is requested by an
AndroidX dependency; no CAMERA, RECORD_AUDIO, storage or INTERNET permission is
present. This inspection is not a network traffic test on a running device.

The 16 unit methods cover: permission across profiles/formats; hardware-level
independence; unknown/advertised session rejection; Natural baseline; unimplemented
engine fallback; distinct YUV session requirements; admitted measured burst fixture;
third-stream rejection; RAW feature/session requirements without JPEG substitution;
front/rear independence; unknown/moderate/severe/critical thermal decisions;
record-time still refusal; separate memory/frame/time limits; overflow/exact memory
boundary; invalid dimensions; negative budget. Inputs are synthetic fixtures and
never presented as real capability reports. No actual engine/burst is implemented.

## NOT RUN / limitations

ADB inventory returned 0 authorized and 0 unauthorized connected devices. No
emulator run or app installation/launch was performed. The following remain
NOT RUN: physical preview/photo/video, real capability probing, per-lens/RAW/YUV
outputs, microphone/permission-denial UI, MediaStore/legacy storage recovery,
orientation/lifecycle behavior, frame latency/FPS, thermal/memory stress, energy,
accessibility runtime checks and stock-camera/image-quality comparison. These are
planned tests, not blocked release failures in an implemented camera.

No release build/shrinking/signing/store publication was attempted. A local debug
signing key is used only by the Android build and is not committed. The deliberate
AGP compatibility pin still needs patch-upgrade review before production. The
minimum API is accepted by dependency/manifest checks, but actual API 23 runtime
behavior is NOT RUN. Prompt B, independent review and owner approval are outstanding.

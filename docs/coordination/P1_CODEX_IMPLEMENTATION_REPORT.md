# P1 Codex implementation report

2026-10-19. Branch: p1/codex-camera-runtime. **Implementation delivered for review.**
At the initial handoff, physical-device validation was BLOCKED by device availability.
The follow-up below supersedes that availability blocker for one phone; P1 acceptance
remains subject to independent review and outstanding coverage. A build or emulated
sensor cannot establish physical camera, ISP, thermal or image-quality behavior.

**Physical follow-up, 2026-10-19:** the owner subsequently connected a phone.
[P1_PHYSICAL_VALIDATION_REPORT.md](P1_PHYSICAL_VALIDATION_REPORT.md) records successful
installation, seven physical native passes/one API-specific skip, controls/permission
checks and owner visual confirmation. The initial no-device blocker below is
historical for that handoff; modern single-device evidence is now available. Flash,
older-camera reproduction and broader acceptance coverage remain open.

## Authorization and source identity

The owner's P1 camera-runtime assignment explicitly authorizes CameraX preview,
Natural JPEG, permission/lifecycle coordination, storage, controls and production
Compose UI. It supersedes the historical P0 restriction. Approved baseline:
5030c2648eedda8e81121e0ebd9c9cfcb7878990. Remote main, integration/p0 and the existing
P1 branch were verified there before changes. An isolated managed worktree tracks
the P1 branch. Other worktrees and independent work were preserved. Only this P1
branch is pushed; no merges, force pushes, resets or default-branch changes.

| Commit | Change |
| --- | --- |
| 53aac3648e5f3aafb6ee2b7c1b3d672e9e5c679c | Pure runtime/publication safety contracts, 22 additional JVM cases and authorization record |
| 4454b3a5d29e8a23cd282157e0f2398cdf0c138f | CameraX 1.6.2 and Android runtime dependencies |
| 9bda02c5a302407bed069d871861f058d0cc332e | CameraX/Camera2 runtime, JPEG repository, native UI and instrumentation tests |
| 75200617e862c3443b365530f8f63279f9857a3a | P1 APK policy and opt-in emulator CI |
| dfda6be587c47adcd6f7055b5530d0d0e6ae3a61 | Runtime/build/installation/P1 documentation |
| 3b3e2c02757735ed6a0080992bd681f175c6765c | Remove unused transitive network permission; bound Android's implicit legacy read |
| d397e6917ba25bac5e25cc2666f0ec4ac8a23019 | Bound emulator startup, explicit AVD location, software renderer retry and allowlisted failure diagnostics |
| e9e0025e032409de424a6e00d078cb955128ba84 | Limit the isolated AVD data partition; retain the build-verified private APK before optional runtime tests |
| 7de58f7f94cee781ed1a0fe3dd0fe1f1f881485c | Correct dark Surface/system-bar contrast; extend rotated capture and legacy publication tests; fix already-deleted test-row cleanup |
| 94bf9f070d0a7dce61e3ef124f824a32b73b9b61 | Exercise actual API 29 permission/settings UI and bound its fixture; reclaim only unused stock SDK on disposable CI runner |
| ae6ad41fc1baac742a99fec346cc0fce375bc4cb | Isolate the legacy storage fixture with explicit bounded READ/WRITE grants |
| aa9363cb72dc0223d65b88b3de334b9d7f96b5f1 | Fix actual legacy launcher/admission to require both grants; conservative read default and two additional JVM regressions |

Implementation/CI test source head: **aa9363cb72dc0223d65b88b3de334b9d7f96b5f1**.
Earlier complete hosted evidence targets 94bf9f0; it precedes the legacy permission
correction and must not be described as testing the corrected application.
This final report is a later documentation-only commit, identified by
git log -1 --format=%H -- docs/coordination/P1_CODEX_IMPLEMENTATION_REPORT.md.
Do not attribute an earlier APK to that report commit.

## Implemented features and architecture

Canonical details: [P1_ANDROID_RUNTIME.md](../architecture/P1_ANDROID_RUNTIME.md).
Core remains Android-free; app implements CaptureSession. There is no invented
core:cameraruntime module. Capability schema remains 0.2; APK/journal schemas 1.
Reports, imports and persisted media never become live capability evidence.

| Increment | Actual behavior |
| --- | --- |
| P1.1 | Real provider enumeration and Camera2 characteristics: ID/facing, logical membership, individual preview/JPEG sizes and advertised controls. Camera-local evidence; hardware level never grants support |
| P1.2 | Visible CAMERA request/settings; denial, revocation, foreground/background and surface lifecycle; serialized reducer effects, current-token guards, one automatic retry per attempt and explicit retry/timeouts |
| P1.3 | Lifecycle-bound CameraX Preview in COMPATIBLE/FIT_CENTER PreviewView. Configured session, negotiated sizes and STREAMING are required before exact two-output SDR preview+JPEG proof/ACTIVE |
| P1.4 | Real ImageCapture JPEG, mandatory ImageProxy release including allocation-failure cleanup, one copied payload process-wide, 32 MiB/available-heap bounds. Natural-only PhotoPolicy.select. Acquisition, writing and publication separated; saving does not stop preview |
| P1.5 | Atomic private original/integrity journal; independently sanitized/validated JPEG; API 29+ pending/close/validate/commit/confirm; API 23-28 private retention or explicitly authorized legacy gallery path; SAF document export; inventory/review/recovery/uninstall warning |
| P1.6 | Accessible camera switching, acknowledged zoom/EV, supported AF/AE metering and center action; flash ON/OFF after live API observations. No optical route or per-exposure flash firing claim |
| P1.7 | Dark/sage/amber Compose UI, Photo/Natural JPEG identity, accessible shutter/switch/review, permission/cooling/recovery states, retained count and portrait/landscape layout |

Every process gets a nonce; camera/surface/permission/bind interruptions invalidate
evidence before release. Advertised individual outputs never become inferred
combined sessions. Controls qualify through real API observations/acknowledgements,
not branding. Tap AF also requires a supported AF region; scene lock is separate.
Critical thermal status closes camera and persists a latch. Recovery requires 30s
continuous foreground OS NOMINAL samples; warm/unknown/background reset it. This
is conservative baseline policy, not measured cooling/workload qualification.

Known GPS/owner/serial/unique-image tags are removed from shared JPEGs; photographic
data and MakerNote are preserved/checked. Originals/journals remain private,
backup-excluded and outside FileProvider. No network client, telemetry, diagnostic
image contents, raw build fingerprint or device serial is collected. CameraX view
has unused video/controller/Media3 transitives; its NETWORK_STATE declaration is
explicitly removed. Legacy WRITE implies READ through API 28 only; APK policy
rejects separate/unbounded READ, modern read-media, INTERNET, microphone/location.

Video/audio, RAW/DNG, Panorama, Night, Portrait AI, fusion/neural/custom HDR engines,
manual ISO/shutter, optical routes and public downloads are not implemented. All 13
modes remain untouched in the master roadmap; public 1.0 scope remains owner-owned.

## Files changed

- app/build.gradle.kts; gradle/libs.versions.toml: actual dependencies, test runner, alpha version/code and controlled-build version guard.
- app/src/main/AndroidManifest.xml; app/src/main/res/xml/retained_paths.xml: permissions, optional hardware and constrained private sharing.
- app/src/main/kotlin/com/precisioncam/app/MainActivity.kt: native UI and permission/settings/review/export launchers.
- app/src/main/kotlin/com/precisioncam/app/camera/{AndroidCapabilityProbe,CameraCoordinator,ThermalMonitor}.kt: Android adapters.
- app/src/main/kotlin/com/precisioncam/app/media/PhotoRepository.kt: durable JPEG preparation/publication/recovery.
- app/src/main/res/values/strings.xml; app/src/internalTesting/res/values/strings.xml: truthful status/accessibility/alpha labels.
- app/src/androidTest/kotlin/com/precisioncam/app/{CameraRuntimeTest,PhotoRepositoryTest}.kt: adapter execution and explicitly synthetic storage fixtures.
- core/contracts/src/main/kotlin/com/precisioncam/core/camera/{CameraState,CaptureSession,RuntimeSafety}.kt; .../media/PhotoPublication.kt: retry/invalidation/NO_CAMERA and pure safety protocols.
- core/contracts/src/test/kotlin/com/precisioncam/core/camera/{CameraStateTest,RuntimeSafetyTest}.kt; .../media/PhotoPublicationTest.kt: 24 additional JVM cases, including independently denied legacy read/write grants.
- .github/workflows/p0-verification.yml; tools/{apk_bundle,test_apk_bundle,android_permission_smoke,summarize_android_tests,emulator_startup_diagnostics}.py: private P1 build/runtime evidence and policy.
- README.md; docs/architecture/{P1_ANDROID_RUNTIME,APK_DISTRIBUTION}.md; docs/coordination/{APK_BUILD_AND_INSTALL,P1_CODEX_IMPLEMENTATION_REPORT}.md; docs/roadmap/P1_IMPLEMENTATION_PLAN.md: implementation, testing and handoff.

No edits under docs/ux/, docs/modes/, docs/qa/ or distribution/site/. Exact list:
git diff --name-only 5030c2648eedda8e81121e0ebd9c9cfcb7878990 HEAD.

## Executed local checks

Windows/Temurin 25.0.1, Gradle 9.6.1, AGP 9.3.1, Kotlin/Compose 2.4.21, min API 23,
compile/target 37, Build Tools 36.0.0. APK: com.precisioncam.app, 0.1.0-p1-dev/code 2,
Precision Cam Dev Preview; arm64-v8a/armeabi-v7a/x86/x86_64. These declarations
do not establish installation/runtime compatibility on those cohorts.

| Check | Actual result |
| --- | --- |
| Core-only configuration/JVM with --rerun-tasks | PASS; 122 tests, 0 failures/errors/skips; 47s initial focused run |
| Full configuration/JVM/debug/test-APK/Lint with --rerun-tasks | PASS; 2m26s, 81 executed tasks, 122 tests; 0 Lint issues |
| AF-region and allocation-cleanup follow-ups, same full task selection | PASS; 1m44s and 1m51s. Changed Android tasks executed; unchanged JVM results UP-TO-DATE, not newly rerun |
| Corrected manifest: configuration/JVM/debug/Lint | PASS; 1m27s, 14 executed/37 up-to-date; core unchanged |
| Python APK policy | PASS; 23 tests freshly executed after correction |
| actionlint -shellcheck= | PASS; ShellCheck NOT RUN because unavailable |
| Historical clean-source APK policy/apksigner v1+v2/zipalign -P16 | PASS for 3b3e2c0; superseded Android UI, not the latest artifact |
| Earlier local API 29 permission/settings/thermal UI fixture | PASS; 8 checks, cleanup successful; actual permission dialogs/settings and OS test thermal override, not measured thermal behavior. Predates the legacy correction; final hosted rerun is recorded below |
| Earlier local API 29 CameraX/storage instrumentation and Lint | PASS before legacy correction; 8 JUnit cases: 7 passed, 1 legacy-only skipped, 0 failures/errors; 4m13s. Portrait/landscape JPEG, preview continuity, switch, lifecycle and surface recreation; latest-source validation is the final hosted run below |
| Local API 28 CameraX suite | FAIL in initial run: JPEG terminal result was camera error; emulator HAL logged request-queue timeout/-38. Subsequent retries were interrupted, never counted as passes; the AVD also developed a system-wide System UI ANR. Older-camera compatibility remains unresolved |
| Local API 28 storage-only suite | PASS on aa9363c: 5 applicable cases passed, 2 modern-only skipped; 4.699s, no failures. Private retention with WRITE alone, full legacy publication after both explicit fixture grants, metadata, malformed/truncated payload and restart recovery. Not storage-dialog acceptance |
| Complete --rerun-tasks verification before legacy correction | PASS; 5m49s, all 81 actionable tasks executed, 122 JVM tests with zero failures/errors/skips; zero Lint issues. Log: .verification/p1-final-rerun.log |
| Final full configuration/JVM/debug/test-APK/Lint --rerun-tasks | PASS on aa9363c; 5m35s, all 81 actionable tasks executed; 124 JVM tests, zero failures/errors/skips, zero Lint issues. Log: .verification/p1-legacy-fix-full.log |
| Physical installation/preview/capture/controls/ISP/quality/thermal/compatibility | BLOCKED; ADB detects no physical device and the owner confirmed none is available |
| Physical legacy gallery/SAF/storage-full/process-death/foldable/TalkBack/orientation matrix | NOT RUN |

Local emulators use official API 29 default x86_64 rev 8 and API 28 default x86_64
rev 4 images, emulator 37.2.12, headless SwiftShader and WHPX acceleration. Initial
unaccelerated attempts failed; checking the actual emulator accelerator established
WHPX is usable, and API 29 booted in 18.642s. Earlier speculation about unavailable
firmware virtualization was incorrect. Only owned disposable test AVDs were changed.
The permission-only screenshot was inspected; missing Material content contrast
was corrected and checked again. No sensor screenshot or private photograph is
included in committed or CI diagnostic evidence.

Commands actually executed, with official SDK configured in ANDROID_HOME:

```powershell
.\gradlew.bat -PcoreOnly=true verifyFoundationConfiguration :core:contracts:test --rerun-tasks --no-daemon --console=plain --max-workers=2
.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug --rerun-tasks --no-daemon --console=plain --max-workers=2
.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug --no-daemon --console=plain --max-workers=2
.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:lintDebug --no-daemon --console=plain --max-workers=2
python -m unittest discover -s tools -p 'test_*.py'
actionlint -shellcheck= .github/workflows/p0-verification.yml
$sourceCommit = git rev-parse HEAD
python tools/apk_bundle.py --apk app/build/outputs/apk/debug/app-debug.apk --variant debug --phase p1 --commit $sourceCommit --output-dir app/build/distributions/p1-corrected
adb devices
python tools/android_permission_smoke.py --serial emulator-5580 --report .verification/local-emulator/permission-results.json
$env:ANDROID_SERIAL = 'emulator-5580'
.\gradlew.bat :app:connectedDebugAndroidTest :app:lintDebug --no-daemon --console=plain --max-workers=2
adb -s emulator-5582 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5582 install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5582 shell am instrument -w -r -e class com.precisioncam.app.PhotoRepositoryTest com.precisioncam.app.test/androidx.test.runner.AndroidJUnitRunner
```

The final API 28 command ran on the owned disposable emulator after revoking its
legacy storage grants, so the denied/partial-grant assertions were executed rather
than skipped due to a previous grant. Raw output remains ignored locally at
.verification/api28-storage-aa9363c.log. Both owned emulators were stopped after use.

Earlier clean-source local APK checks passed for 3b3e2c0. That APK predates the
contrast and legacy-permission corrections and is superseded by the final hosted
artifact below. It is not physical installation evidence.

Early compile/Lint failures were corrected and superseded by executed passes.
One build saw a newly edited string after resource generation; the stable fresh
run passed. Initial APK policy correctly FAILED on unused transitive network and
implicit legacy-read handling; 3b3e2c0 fixed them, then the actual APK passed.
Canceled/superseded CI requests are not counted as passes.
The first API 29 native suite failed in test cleanup when deleting an already
deleted pending-row URI. The unchanged production assertions and corrected
existence-checked cleanup passed on rerun. The first permission helper incorrectly
used unsupported API 29 permission-flag shell commands and a shell grant that left
the UID camera AppOp denied. The corrected fixture exercises the native permanent
denial button and Settings grant; the application permission policy was not bypassed.

API 28 testing first encountered incomplete initial encryption/framework startup,
then an actual CameraX capture assertion failure and HAL in-flight-queue timeout.
Retries did not complete and were explicitly stopped on the owned emulator; they
are not successful suites. A control attempt to open the stock Camera instead
encountered a system-wide System UI ANR. This does not prove that either the emulator
or application is the sole cause; physical/alternate-image reproduction is required.
The independent storage suite runs without camera permission and uses synthetic
JPEG fixtures. Native storage-dialog automation also failed in this unstable AVD.

The storage experiment exposed a real application defect, not merely a fixture
problem: WRITE alone did not grant READ for URI verification. Android 8+ grants
individual requested permissions; see the official
[permission behavior changes](https://developer.android.com/about/versions/oreo/android-8.0-changes#rmp).
aa9363c corrects RequestMultiplePermissions and both UI/repository admission checks,
with no additional XML permission or modern storage prompt. StoragePolicy.destination
now accepts legacyReadGranted=false as an explicit conservative third argument;
partial grants keep private bytes. The fixture explicitly grants each permission
and tests private retention before read access. A shell grant is never presented
as successful native permission-dialog acceptance.

## Hosted evidence

Final [run 39327150964](https://github.com/chronic-int/precision-cam/actions/runs/39327150964),
source **aa9363cb72dc0223d65b88b3de334b9d7f96b5f1**, attempt 1, emulator_tests=true: **PASS**. Contracts job
118316061343 and Android job 118316600520 both succeeded. Fresh checks: 124 JVM
tests, 23 Python tests, configuration, Android debug compilation, zero Lint issues,
APK identity/permission/signature/alignment checks, all eight native permission/
thermal UI checks and seven passing API 29 instrumentation cases plus one explicitly
skipped legacy-only case. That CameraX case exercises preview, exact generation,
portrait/landscape JPEG, continued preview, switch, foreground reopening and surface
recreation. OS thermal test overrides establish policy behavior, not measured safety.

Downloaded artifacts were inspected; SHA/ref/run/attempt provenance matches:

| Private artifact | ID | ZIP SHA-256 |
| --- | --- | --- |
| android-runtime-reports-aa9363cb72dc0223d65b88b3de334b9d7f96b5f1-39327150964-1 | 12223821118 | a022b6732ccd67ebc0b19999163ef93be10e9f0ee2d2d92f35e4bbd4cb0e4cd3 |
| android-lint-reports-aa9363cb72dc0223d65b88b3de334b9d7f96b5f1-39327150964-1 | 12223421597 | c8fd84513e435814d7c81bbcc22feb6aa19a347faaeacd770125c599b55c3baa |
| contract-reports-aa9363cb72dc0223d65b88b3de334b9d7f96b5f1-39327150964-1 | 12223026701 | 5ee70279271e3e7c099eb287497c845110e2b295b7ed2c1ed7a24c8f48689a09 |
| precision-cam-debug-aa9363cb72dc0223d65b88b3de334b9d7f96b5f1-39327150964-1 | 12222921957 | 167d6de1548f027342f3eab116e632f4b2eb9540f76cdc6c32ea5aa9e1d68077 |

Exact internal APK: [artifact 12222921957](https://github.com/chronic-int/precision-cam/actions/runs/39327150964/artifacts/12222921957).
Filename: precision-cam-0.1.0-p1-dev-vc2-aa9363cb72dc0223d65b88b3de334b9d7f96b5f1-debug.apk.
APK SHA-256: **93a0f51ed18a00e52bc0adef11567e5eecc6dce5de4c69cb8602271723d52bdd**.
Debug certificate SHA-256: **419823ecea74c5c802a00720ebf52e0720fdee256900e8caf5f43703d24ba921**.
Metadata records clean source, phase P1, app ID com.precisioncam.app, version
0.1.0-p1-dev/code 2, min 23/target 37 and publication_approved=false. The downloaded
APK's actual hash/certificate, apksigner v1/v2 and zipalign -c -P 16 4 were independently
checked locally and passed. Signature tools report 83 warnings, including META-INF
entries outside v1 protection; whole-APK v2 passes. No stable internal update key
or production credential is created. The retained screenshot is permission-only,
before sensor access. This artifact identifies the exact tested source above,
not the later documentation-only handoff commit. It is not a public release.

Historical runs are retained as narrower evidence, never substituted for this run:

| Run / source | Actual outcome |
| --- | --- |
| 39313947177 / 3b3e2c0 | Contracts/build/Lint/APK checks PASS; overall FAIL at emulator boot timeout; native runtime NOT RUN |
| 39315994988 / d397e69 | Contracts/build/Lint/APK checks PASS; overall FAIL at DISK_SPACE; native runtime NOT RUN |
| 39317107504 / e9e0025 | Same disk failure despite smaller AVD data; private build APK retained, runtime NOT RUN |
| 39323775520 / 94bf9f0 | Complete API 29 run PASS: 122 JVM, 23 Python, eight UI checks, seven native passes/one skip. Superseded by actual legacy permission correction |

The final CI revision reclaims only the literal, verified unused stock SDK directory
on its disposable hosted runner; the job then installs its own pinned SDK. Existing
JVM/configuration/debug/Lint gates are preserved. P1 pushes and opt-in API 29 runtime
checks are supported. APK upload requires the intended private repository, a non-PR
event and successful base gates; it precedes optional runtime checks, whose failure
still makes the workflow red. Artifact presence alone is never runtime acceptance.
Private artifacts expire in 14 days and include SHA/run/attempt. Runtime evidence
omits raw logcat/properties/camera pixels. No Releases, Pages, public repository,
source-visibility change or owner signing secrets are involved.

## Risks, supporting handoff and next steps

| Rank | Remaining work |
| --- | --- |
| HIGH | Initial physical-availability blocker superseded for one modern phone by the linked physical follow-up. Broader device/rotation/storage/thermal acceptance remains open; no automatic P1 promotion |
| HIGH | API 28 capture/close sequence failed amid HAL queue timeouts and System UI ANR. Reproduce on another image and physical API 23-28 hardware; no older-camera compatibility claim is justified |
| HIGH | Verify actual front/rear readiness/JPEG, 0/90/180/270 orientation, flash, AF/AE/EV/zoom, contention/privacy-switch and repeated permission/lifecycle/surface interruptions across OEMs |
| HIGH | Physical/OEM legacy gallery/permission and modern pending-output acceptance, actual disk-full/interrupted-write/process-death recovery and external SAF providers remain unverified. API 28 fixture storage and API 29 emulator publication passes are narrower evidence. Provider I/O can hang and hold the serialized queue; never report it as saved |
| MEDIUM | Measure low-memory/latency and CameraX/OEM buffer costs. Payload bounds are not benchmarks; process death before durable bytes can lose an exposure |
| MEDIUM | Thermal recovery is observed OS status policy, not qualified workload/phone-temperature safety; physical interruption behavior unverified |
| MEDIUM | Legacy temp/scanner lacks pending isolation; crash between modern insert/journal can leave an owned pending orphan for platform cleanup |
| MEDIUM | Opaque vendor MakerNote may contain private fields; blanket destructive stripping was avoided. Remote document durability/grant behavior varies |
| LOW | Native UX acceptance: large text/TalkBack/fold/multiwindow, display rotations and reopening while an earlier worker saves. No fold-posture/optical-level/grid implementation |
| BLOCKED for distribution | Persistent internal signing key/pin and release approval absent; no production credentials or public downloads created |

Antigravity should align against actual MainActivity and P1_ANDROID_RUNTIME:
dark/sage/amber tokens, FIT_CENTER sensor framing, shutter/switch/review, distinct
acquired/saving/published notices, camera-local controls, retained count and
uninstall warning. Scene focus lock is separate from metering completion. Natural
Photo is the only active mode. Avoid optical, neural, quality or physical-device
compatibility claims without evidence. Supporting UX/QA/site remain its exclusive
assignment; no cross-agent file edits or messages were sent.

Owner/QA next action: connect consenting USB-debuggable devices (older API 23-28/
low-memory and modern Android, front/rear), retain exact source/APK/certificate
identity, then test installation and real preview/JPEG separately. Exercise denied/
permanent/revoked permissions, background/foreground/rotation/process recreation,
saved EXIF/readability, retained recovery/export and storage-full paths. Record
performance/thermal observations with actual sample sizes and device/scene aliases;
do not upload private photos or raw device identifiers. Independent owner review
is required before merging, release or declaring P1 complete.

Owner decisions remain device acceptance/cohort, later MVP/video/public 1.0 scope,
approved signing custody and public distribution. No scope assignment is silently
changed by this implementation.

Recommendation: ready for independent implementation review and consented device
testing, **not P1 acceptance or promotion**. Resolve the older-camera reproduction
and complete the physical matrix before any acceptance decision. No merge or
public distribution has been authorized or performed by this handoff.

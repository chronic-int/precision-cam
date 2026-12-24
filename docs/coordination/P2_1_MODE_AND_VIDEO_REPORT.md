# P2.1 — Mode architecture and real Video checkpoint

Date: 21 October 2026. Repository: private `chronic-int/precision-cam`.
Branch: **`p1/codex-camera-runtime`**.
Executable source tested locally and by both final CI runs:
**`f1f359984f9d0eb07f1e6c035a1407d16505c815`**.

Recommendation: **READY FOR INDEPENDENT P2.1 TECHNICAL / UX REVIEW**.
This is a working experimental checkpoint, not a release, physical qualification,
approval of all P2 work, or completion of the P2.2 redesign. Later documentation
commits do not relabel these APKs or test runs with a different executable SHA.

## Baseline, history and ownership

The prior physical report was at `cd74d7e1b74aa7894a140b72b86de2198e00f3ce`.
Latest integrated baseline `cd289e99a07afb5b1033da25ce60b588ec0e98a4` was normally
merged into the existing feature branch in
`d89279f1827e9ef30c9cdb56fe6957ab95ab4ce6`, without conflicts or rewriting commits.
The incoming Antigravity documentation was preserved; no Antigravity-owned file
was edited by this implementation.

Engineering commits:

| Commit | Change |
| --- | --- |
| `ac9e2ee32346e8b60af0ca38ec4e6aa17f2c793c` | Actual Recorder integration, focused controllers/repository, mode contracts, UI, native/JVM tests, build/CI policy and architecture. |
| `27ca8513985e518f0a1ebd21e212cd17dbe05e90` | Reset microphone test permission before instrumentation, avoiding killing its own UID during a running suite. |
| `f1f359984f9d0eb07f1e6c035a1407d16505c815` | Finalize on thermal escalation, preserve the first interruption cause, test live recording controls and correct busy telemetry. |

Protected heads at delivery preparation remain `main` =
`5030c2648eedda8e81121e0ebd9c9cfcb7878990` and `integration/p0` =
`cd289e99a07afb5b1033da25ce60b588ec0e98a4`. Neither was pushed or promoted.
The default branch remains `main`; source remains private. No public release,
download repository, website deployment, signing key generation or phone installation
was performed. Only the authorized feature branch is pushed.

Antigravity's P2 handoff was read through Git at
`656cf4313ed80893d65b76901d5050a16c886ee8`, without merging that design branch.
See [design/runtime alignment](P2_DESIGN_RUNTIME_ALIGNMENT.md).

## Implemented behavior

### Mode and session architecture

`CameraMode`, `ModeCatalog`, `ModeRequirements` and `ModePolicy` describe all 13
canonical identities, implementation state, route and explicit availability blockers.
Only Photo and Video dispatch implemented actions. The remaining 11 are labelled
planned in the build library; no roadmap or approved release scope was removed.
Video bypasses `PhotoPolicy.select`; it requires a current exact Preview plus
PRIVATE_ENCODER SDR/default session. A configured and streaming binding grants
session evidence, not proof that a recording has completed or is photographically good.

Mode/camera/quality changes invalidate old evidence and rebind with a new generation.
The reducer separately represents preview, photo exposure/processing/saving and
video preparing/recording/paused/finalizing/terminal phases. Recording and pause
remain busy: still capture and camera/mode changes are refused. Permission loss,
backgrounding, hardware failure and thermal interruption have tested transitions.
Stale start/pause/resume callbacks cannot revive an interrupted recording.

### Actual Video capture

`VideoFeatureController` uses CameraX **1.6.2** VideoCapture and Recorder; the added
video artifact matches the existing CameraX version. It discovers SDR qualities per
selected camera, defaults to the lowest advertised choice, and requires a fresh
binding after quality changes. It does not promise 4K, a frame rate, stabilization,
optical lenses or stereo support based on labels or hardware marketing.

Start, elapsed time, pause, resume and finalize reflect native Recorder events.
Recording starts only through Record. Audio is off initially; explicit selection
requests runtime microphone permission, and a separate Record action is still
required. Denial leaves a clearly labelled silent option. A requested but missing
audio track cannot become an apparently successful audio recording.

Zoom and focus use the current verified camera controls during recording when
available; the native video test exercises those paths where advertised. There is
no still snapshot or camera switch during recording. Encoder and storage work have
separate executors from Photo processing. Status updates are coalesced by elapsed
seconds, avoiding a Compose write for every native status callback.

### Output integrity and recovery

`VideoRepository` writes a private file, with an atomic, separate video journal
created before the producer starts. Finalization validates container/track/sample,
duration, dimensions, rotation, size and audio presence and syncs the original.
The native suite additionally decodes a frame from a real Recorder-produced MP4.
No MP4 passes through the 32 MiB JPEG ByteArray path; Photo's payload and metadata
integrity rules remain unchanged.

On API 29+, publication uses a journal-owned pending MediaStore row, bounded 64 KiB
streaming, output synchronization, hash/metadata readback, observed pending-flag
commit and durable acknowledgement before deleting a private original. Rollback
can delete only an observed pending row, guarded by a pending selection. Published
or unknown rows and the original are preserved. Explicit retry can reconcile a
commit whose response was lost. Private retention and explicit SAF export are
available; arbitrary existing media is never adopted or deleted.

Interrupted valid clips remain privately recoverable, without published-success
feedback. Invalid/unfinalized bytes are preserved and labelled unplayable. Keeping
bytes cannot repair a missing MP4 moov atom after an encoder/process failure.
API 23–28 Video deliberately uses private retention/user-chosen export, since it
cannot provide pending-row gallery isolation. That runtime route is **NOT RUN**.

### Admission and thermal behavior

The new policy checks exact session, camera/microphone permission, busy state,
storage, managed headroom and thermal category with overflow-safe arithmetic.
Current conservative limits are 256 MiB / 10 minutes, reduced to 64 MiB / 60 seconds
for UNKNOWN or MODERATE thermal information; SEVERE/CRITICAL refuse start. A 16 MiB
managed headroom floor and a 32 MiB disk reserve plus three clip-sized portions are
admission bounds, not measured native encoder peaks or thermal qualification.

Thermal escalation finalizes existing clips with typed causes. UNKNOWN/MODERATE
also stops a formerly longer recording at 60 seconds; a clip already configured
for that limit retains Recorder's native limit finalization. The original cause is
preserved across subsequent lifecycle interruptions. These branches have JVM
coverage; emulator overrides are not physical thermal measurements.

### Confirmed P1 defects and UI scope

- Null high-resolution candidates now produce the appropriate no-candidate result,
  rather than an invented STALE_GENERATION. Actual stale camera evidence is still denied.
- CPU Lab applies system-bar insets and keeps Cancel/control actions outside the
  scrolling diagnostic region. The long-output UI regression passes on API 29.
  Physical API 36 confirmation remains NOT RUN.
- The high-resolution panel reflects a real recording-busy state. Capture above
  the qualified ordinary path remains disabled; discovery is not capture evidence.
- Functional Photo/Video navigation, native recording feedback and a labelled mode
  library are implemented in reusable UI components. The full Obsidian Optics 2.0
  layout, bottom carousel and instrument redesign are **P2.2, NOT IMPLEMENTED here**.

See [mode/Video architecture](../architecture/P2_MODE_AND_VIDEO_ARCHITECTURE.md)
for detailed responsibilities, resource limits and media boundaries.

## Commands and actual verification

Build JDK: Temurin 25.0.1; Gradle 9.6.1; AGP 9.3.1; Kotlin 2.4.21; compile/target
API 37; Build Tools 36.0.0. Camera minSdk remains 23; isolated CPU Lab remains 24.
Existing dependency versions were preserved; no inference dependency or model was
added to the camera graph.

Baseline after the normal integration merge was freshly checked before implementation:
173 JVM tests and configuration/debug compile/Lint passed (`--rerun-tasks`, 53 tasks
executed, 2m52s). This is baseline evidence, not the final source result.

Final clean executable source command:

```powershell
$env:JAVA_HOME = '<Temurin 25.0.1 JDK>'
$env:ANDROID_HOME = '<Android SDK>'
.\gradlew.bat -PincludeNeuralLab=true -PcameraTestBuildType=lab verifyFoundationConfiguration verifyExperimentalIsolation :core:contracts:cleanTest :core:contracts:test :app:assembleDebug :app:assembleLab :app:assembleLabAndroidTest :app:lintDebug :app:lintLab :lab:neural:assembleDebug :lab:neural:assembleDebugAndroidTest :lab:neural:lintDebug --no-daemon --console=plain --max-workers=2
python -m unittest discover -s tools -p 'test_*.py'
python tools/run_android_laboratories.py --phase p2 --serial emulator-5580 --expected-avd PrecisionCam_P2_API29 --camera-source emulated --output .verification/p21-f1f3599-full-laboratories.json
```

The harness refuses physical devices and non-allowlisted AVDs; use an explicit
disposable emulator target, never adapt the command to the owner's phone.

| Check at exact source `f1f3599` | Result | Evidence/limits |
| --- | --- | --- |
| Fresh JVM contracts | **PASS: 185**, zero failures/errors/skips | `cleanTest` forced actual execution. Includes mode/permission/busy/generation, overflow/resource/thermal, first-cause retention and null-candidate regressions. |
| Python APK/harness policy | **PASS: 32** | Re-executed after final executable commit; P0/P1 policies remain restrictive. |
| Configuration/dependency isolation/build | **PASS** | Final local build 3m14s, 41 tasks executed, 175 up-to-date. Up-to-date tasks are not claimed as fresh recompilation. Both final CI runs independently built this source. |
| Android Lint debug/Lab/CPU Lab | **PASS**, zero local XML issues | Also checked in final CI. |
| Local API 29 Camera Lab | **PASS: 23; NOT RUN: 1** | All five required Video/media tests pass. Legacy pre-29 Photo case not applicable. |
| Local API 29 CPU Lab | **PASS: 5** | Actual CPU control inference, integrity/deadline/cancellation and UI regression. Not a trained enhancer. |
| Private Lab CI, API 29 | **PASS: 23 + 5 CPU; NOT RUN: 1** | Same required Video tests, Photo regression, retained-media/restart and UI checks. |
| Normal-debug CI native suite, API 29 | **PASS: 18; NOT RUN: 6** | Five Lab-only storage/UI cases and one pre-29 case excluded; those Lab cases run in the separate Lab workflow. |
| Normal CI permission/critical-latch checks | **PASS: 8** | Denial/settings/grant/revocation and simulated critical-latch persistence/recovery. Not physical thermal qualification. |
| Manual emulator UI | **PASS** | Actual Record/Stop/Saved in both orientations; Review opens MovieActivity and renders the virtual clip. |
| APK identity/hash/signing/alignment/payload | **PASS** | CI download ZIP digests and actual APK bytes independently verified locally; v1/v2 and 16 KiB alignment. |
| P2 physical camera/audio/thermal/quality | **NOT RUN** | No new phone session authorized or accessed. Earlier P1 results remain historical. |
| Legacy API 23–28 Video and physical CPU UI correction | **NOT RUN / UNVERIFIED** | minSdk/build support is not runtime proof. Prior API 28 issue remains open. |
| Trained enhancement, GPU/NPU, Portrait/Night extensions/Pro | **NOT IMPLEMENTED** | Later checkpoints; no false enabled modes or quality claims. |

The successful silent-video test produced these real **emulator** observations:

| Environment | MP4 track | Rotation | Duration | Bytes | Audio |
| --- | --- | --- | --- | --- | --- |
| Final local AVD | 1280 × 720 | 90° | 3435 ms | 509246 | Absent, explicitly silent |
| Final Linux CI AVD | 1280 × 720 | 90° | 4281 ms | 526668 | Absent, explicitly silent |

These are sample clip properties, not capture latency, phone resolution, image
quality, sustained FPS or orientation qualification on a physical camera. The
separate audio opt-in test checks an actual encoded audio track, not intelligible
speech, stereo calibration or audio/video synchronization quality.

The 34,080,079-byte file-first JPEG fixture still passes exact coded-JPEG preservation,
restart and publication using at most 65,536 bytes per source read. Its authored
8×8 pixels plus padding are storage-test data, not a high-resolution photograph.

CPU controls still match their registered references (maximum reference error 0).
Gaussian changes checker texture and correctly **fails enhancement qualification**;
the test passes by rejecting that qualification. Process heap snapshots and emulator
timings are neither native peak-memory measurements nor phone performance claims.

## Failures retained and environment investigation

Early development checks are not silently relabelled PASS:

1. One intermediate compilation failed due to a missing test permission argument;
   it was corrected before the executable commits above.
2. The first audio fixture revoked microphone permission while instrumentation
   shared the target UID, terminating its own process. Commit `27ca851` moves reset
   outside instrumentation and orders opt-in last; final local/CI suites pass.
3. The Windows disposable AVD initially exposed zero cameras. Restarting its actual
   test camera-provider service made two emulated cameras available. The initial
   registration timing cause is not proven; no application capability bypass was added.
4. That AVD's actual process heap was 16 MiB despite a 512 MiB system property.
   Admission correctly refused it. Restarting the owned emulator's Android runtime
   restored an observed 512 MiB process heap; the 16 MiB safety floor was unchanged.
   Linux CI also observed 512 MiB without that repair.
5. A pre-final full local run at `27ca851` had 21 PASS, 2 UI FAIL, 1 NOT RUN. Window/UI
   inspection showed a blocking **System UI isn't responding** dialog over the app.
   Choosing Wait and repeating the same APK's two tests passed. Final clean-source
   full local and CI runs pass without changing test thresholds to hide the failure.

This OS-dialog observation explains those two local test failures; it does **not**
establish the cause of earlier physical blank ADB/display captures. That physical
finding remains **OPEN**. An emulator idle/stay-awake observation does not close it.
Superseded/cancelled Actions runs are not counted as passing final validation.

## Private APK provenance and signing

Final Lab workflow: [run 39574395736](https://github.com/chronic-int/precision-cam/actions/runs/39574395736).
Normal configuration/contracts/debug/native workflow:
[run 39574697427](https://github.com/chronic-int/precision-cam/actions/runs/39574697427).
Both have `head_sha = f1f359984f9d0eb07f1e6c035a1407d16505c815` and conclusion success.

Private physical-test candidate artifact:
[`p21-lab-apks-f1f359984f9d0eb07f1e6c035a1407d16505c815-39574395736-1`](https://github.com/chronic-int/precision-cam/actions/runs/39574395736/artifacts/12334660652),
ID **12334660652**, retention 14 days. ZIP SHA-256:
`21d563dd3d0ca0515e2e1e12275792adeeea1ceb4ff18ea392f28f7f01ea0748`.
It contains separate `camera/` and `cpu/` APKs, metadata and SHA256SUMS.

| APK | Identity | APK SHA-256 |
| --- | --- | --- |
| `camera/precision-cam-0.2.1-p2-lab-dev-vc6-f1f359984f9d0eb07f1e6c035a1407d16505c815-lab.apk` | `com.precisioncam.app.lab`, code 6, min23/target37 | `de7ab1c2dc8b297563a011419cca444bd4a109f31eac5b11813198b7320a88d7` |
| `cpu/precision-cam-0.2.1-cpu-lab-dev-vc2-f1f359984f9d0eb07f1e6c035a1407d16505c815-neuralLab.apk` | `com.precisioncam.neurallab`, code 2, min24/target37 | `f5ee85e812151ac027512062012d18be7a412cec72305e343b07a206fafc4100` |

Both CI APKs have certificate SHA-256
`8b848af9e4f847f17ce696d06e78d43dacdc3c325f60e08b7c7262d7b3d510a2`.
Downloaded bytes were rechecked with the explicit P2 manifest/payload policy,
apksigner `verify --verbose --print-certs --min-sdk-version 23`, and zipalign
`-c -P 16 4`. Whole-APK v2 and API23-compatible v1 signatures pass. The camera
verification retains 83 warnings concerning META-INF entries outside v1 coverage;
these are not zero-warning results. The whole-APK v2 signature passes; no dependency
licences were stripped to suppress warnings.

Sanitized CI evidence artifact ID **12334635814**, ZIP SHA-256
`e09c828f68e8f6d1d39b0c622b438d711a10150fbf2d498144ebb6bdc1f6f002`.
Normal native evidence artifact ID **12333349731**, ZIP SHA-256
`fbfa6ea160f459699b1635b1159fe2a07de3814ff8b9b8f2d9043f5b90340ac6`.
Downloaded ZIP hashes matched GitHub's artifact digests.

The locally tested camera APK is separately retained under ignored
`.verification/p21-camera-f1f3599/`, SHA-256
`5f88a1cd6429e3b5f2193813f8c9db11d571aae7309b592e120a9417737772e0`.
Local CPU APK under `.verification/p21-cpu-f1f3599/` has SHA-256
`3c2d485cc34b23a93e2a2c5098285334a6382513320256cb276b5fbbad142510`.
Local certificate SHA-256 is
`80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04`.
Different host/CI signing identities and APK hashes are explicitly separate evidence.

The previous P1.12 CI certificate was
`0fc0c53de3af1804e94cb36d3fc242e6ed1d82cb11fc0a7e18f531c7237325c2`.
If that build remains installed, neither differently signed candidate above can
update it in place. **Stable internal signing remains BLOCKED on an owner-approved
persistent certificate/key path.** No key was generated and no Lab was uninstalled
to bypass this. Separately named packages protect the normal app but do not eliminate
certificate requirements for updates to an already installed Lab package.

## Visual evidence and P2.2 handoff

Only the consented isolated emulator's virtual scene was captured. These are actual
screenshots of the tested local APK, not mockups or physical image-quality evidence.

| Portrait recording | Landscape recording |
| --- | --- |
| ![P2.1 portrait Recorder UI, emulated scene](evidence/p21-video-recording-portrait.png) | ![P2.1 landscape Recorder UI, emulated scene](evidence/p21-video-recording-landscape.png) |

[External player rendering the recorded virtual clip](evidence/p21-video-review-emulator.png).
The functional selector is currently above the viewfinder. A more compact top
capsule, bottom carousel, richer instruments and visual polish remain P2.2 work;
this report does not claim those designs are already implemented.

Supporting alignment must retain actual Recorder states, disabled busy actions,
explicit microphone choice and published-versus-private feedback. Do not add the
design's still-during-recording example, fake aperture/depth, fixed manual ranges,
invented optical/FPS badges, calibrated meters or ordinary JPEG under Portrait.

## Remaining risks, decisions and next checkpoints

| Priority/status | Remaining issue or dependency |
| --- | --- |
| HIGH / NOT RUN | New physical Photo/Video/audio/pause/orientation/review/lifecycle/thermal session. Earlier Infinix Photo and CPU evidence cannot qualify this code. |
| HIGH / BLOCKED for in-place updates | Owner-approved persistent internal signing and installed-certificate comparison. Never uninstall retained experimental media or overwrite normal Photo automatically. |
| HIGH / OPEN | Vendor stop/finalize and storage-provider calls are not hard-preemptible. A stalled callback stays incomplete; crash before moov can leave an unplayable original. No universal recovery claim. |
| MEDIUM / UNVERIFIED | API23–28 Video retention/SAF and old hardware compatibility; earlier API28 issue remains open. Compile support does not prove universal Android6–9 compatibility. |
| MEDIUM / OPEN | Earlier physical blank ADB/display capture cause; controlled reproduction still needed. |
| MEDIUM / NOT RUN | Long duration, storage exhaustion/provider failure injection, native peak memory, real heat/energy, A/V synchronization, quality changes and all device camera/codec combinations. Existing policy/failure tests cover only their stated fixtures. |
| MEDIUM / P2.2 | Full Antigravity responsive design integration and fresh visual/a11y review; current functional controls are a checkpoint. |
| LATER / P2.3 | CameraX BOKEH/NIGHT/HDR availability discovery and real extension sessions; Pro controls, RAW/Document/Macro and other modes remain unimplemented. No unsupported mode dispatch is enabled. |
| LATER / P2.4 | Trained/licensed processing, full image-quality comparisons and GPU/NPU qualification. Identity/Gaussian controls are not enhancement. |
| OPEN physical investigation | Prior ~2.17s rear result / ~1.05s publication sample, ~7.99MP and low-light ISO3055/~1/16.7s remain historical uncontrolled evidence. No comparable before/after phone performance or quality claim is made. |

No essential final baseline build or smoke gate is failing. All 13 modes and owner
release-scope decisions remain preserved. The owner and independent reviewers decide
integration/release readiness; no merge or P2 approval is performed here.

For a later authorized physical session:

1. Verify package/version/certificate against the installed Lab before any update;
   resolve signing incompatibility with the owner, preserving retained files.
2. Use only the separate Lab package and a prepared neutral rear/front scene. Do
   not replace `com.precisioncam.app` or reuse screenshot/photograph consent for
   unrelated private content.
3. Recheck Photo/JPEG review, then Video silent start/pause/resume/stop, actual
   gallery playback, rotation and Photo return. Record real supported qualities.
4. Test microphone denial first, then explicit audio opt-in and native permission
   choice; verify audible sound and synchronization without private speech.
5. Check busy controls, background/interruption/private recovery, thermal and storage
   handling in controlled conditions. Export valuable retained media before any
   owner-approved package removal. Record NOT RUN rather than infer success.

P2.2 depends on this source and Antigravity's P2 handoff; P2.3 depends on independent
per-camera extension/manual discovery and generation-safe adapters. No trained model,
new production delegate or later mode is necessary to review P2.1 now.

## Evidence and complete changed-path summary

Committed sanitized evidence (no raw logcat, phone serial, private image or keystore):

- [CI source/jobs/artifact status](evidence/p21-ci-status.json).
- [Local native suites and observations](evidence/p21-local-android-laboratories.json).
- [CI Lab/CPU suites and observations](evidence/p21-ci-android-laboratories.json).
- [CI normal-debug native results](evidence/p21-ci-runtime-tests.json) and
  [permission/critical-latch checks](evidence/p21-ci-runtime-permissions.json).
- [Build counts, APK metadata/hashes/certificates and screenshot hashes](evidence/p21-build-and-apk-verification.json).

Executable checkpoint paths changed relative to the integration merge `d89279f`:

```text
.github/workflows/p0-verification.yml
.github/workflows/p112-laboratory.yml
app/build.gradle.kts
app/src/androidTest/kotlin/com/precisioncam/app/VideoRepositoryTest.kt
app/src/androidTest/kotlin/com/precisioncam/app/VideoRuntimeTest.kt
app/src/main/AndroidManifest.xml
app/src/main/kotlin/com/precisioncam/app/MainActivity.kt
app/src/main/kotlin/com/precisioncam/app/camera/CameraCoordinator.kt
app/src/main/kotlin/com/precisioncam/app/camera/VideoFeatureController.kt
app/src/main/kotlin/com/precisioncam/app/media/VideoRepository.kt
app/src/main/kotlin/com/precisioncam/app/ui/CameraSafetyPanels.kt
app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt
app/src/main/kotlin/com/precisioncam/app/ui/LaboratoryPanel.kt
app/src/main/kotlin/com/precisioncam/app/ui/VideoControls.kt
app/src/main/res/values/strings.xml
app/src/main/res/xml/retained_paths.xml
core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraMode.kt
core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt
core/contracts/src/main/kotlin/com/precisioncam/core/camera/HighResolutionPolicy.kt
core/contracts/src/main/kotlin/com/precisioncam/core/camera/RuntimeSafety.kt
core/contracts/src/main/kotlin/com/precisioncam/core/video/RecordingSession.kt
core/contracts/src/main/kotlin/com/precisioncam/core/video/VideoAdmission.kt
core/contracts/src/test/kotlin/com/precisioncam/core/camera/CameraModeTest.kt
core/contracts/src/test/kotlin/com/precisioncam/core/camera/CameraStateTest.kt
core/contracts/src/test/kotlin/com/precisioncam/core/camera/HighResolutionPolicyTest.kt
core/contracts/src/test/kotlin/com/precisioncam/core/video/VideoAdmissionTest.kt
docs/architecture/P2_MODE_AND_VIDEO_ARCHITECTURE.md
docs/coordination/P2_DESIGN_RUNTIME_ALIGNMENT.md
gradle/libs.versions.toml
lab/neural/build.gradle.kts
lab/neural/src/androidTest/kotlin/com/precisioncam/neurallab/CpuLabUiTest.kt
lab/neural/src/main/kotlin/com/precisioncam/neurallab/MainActivity.kt
tools/apk_bundle.py
tools/run_android_laboratories.py
tools/test_laboratory_policy.py
```

The subsequent evidence handoff changes only `README.md`, this report and the nine
listed JSON/PNG evidence files. It does not modify the tested executable or any
Antigravity-owned path. Obtain that documentation commit with
`git log -1 --format=%H -- docs/coordination/P2_1_MODE_AND_VIDEO_REPORT.md`;
the deliverable's executable/APK reference remains the exact `f1f3599…` SHA above.

# P2.5-A runtime, Obsidian 2.1 and advanced Camera2 laboratory

Engineering branch: `p1/codex-camera-runtime`. Executable source: **`ecbe626804974621cb32f7538108371c5e927d03`**. This handoff may have a later documentation-only HEAD; it does not relabel executable or physical evidence. Baseline documentation: `f2e40a73cfd6b67719420b5716a83e7b921fa142`; previous executable: `bcf9f4e8d766e2bb022ec37f9b6a9ac8f7f32025`.

Design was read through Git from Antigravity **`b43054bb936966aa5ab90f56b7e538d8f1a0a914`**: P2_4_UX_IMPLEMENTATION_HANDOFF, P2_4_OBSIDIAN_OPTICS_EVOLUTION and P2_4_VISUAL_ACCEPTANCE_MATRIX. No branch merge was performed. Protected heads stayed `main=5030c2648eedda8e81121e0ebd9c9cfcb7878990` and `integration/p0=cd289e99a07afb5b1033da25ce60b588ec0e98a4`; the repository remains private with default branch main. [Safety evidence](evidence/p25/repository-safety.json). No phone, installed owner application or real retained media was accessed. Earlier Infinix physical evidence remains attached to 6ae8b646eb2433575690654b5382a8bd0d09519e, not this code or a later documentation HEAD. The exact new QA matrix is owner-authorized; other Antigravity UX/QA/mode/site files are unchanged.

## Reviewable commits

| Source | Change |
| --- | --- |
| `9f4668f5be0b7c33138af7b7093dcbecfb75b485` | Critical-error retry policy, stale-generation exception guard, bounded session trace, quality-selection provenance |
| `ca73c852653f3bc48dbdeeb95bbe21f2ef6a471e` | Six production Obsidian2.1 refinements and bounded async video thumbnails |
| `590b6ee7068e4ca1173c1aebee6a6b6fac78b22e` | Camera-scoped manual contracts and real test-only Camera2 adapter |
| `7b548b0b112cbb83034c0e7d731e5e2f1b7c4769` | RAW admission, TIFF/DNG header checks, original-first failure fixtures |
| `ec9e6cfaf780d81f984985764334eda196a248bc` | Memory-only thumbnail receipts, independent recovery action regression and complete session diagnostics |
| `08b439fd12b17f78ef95239f83531a336b5266ee` | Complete resource translation coverage, Portuguese plurals and variant-label isolation policy |
| `5e479f42b5d8196383041fd61582e35144f91457` | Logical unbind retains its original generation; native provenance assertion |
| `0b8b52308f28986af6564d51c99b903c2925b8fa` / `44a1fb0933f19595557dd1b4b572f79c182cc361` | In-flight phase/thread diagnostics, partial evidence persistence, timeout cleanup |
| `2a135e21e00a355b320d89b04eba7ea8b637c274` | One explicit owned FD/retriever and missing-URI fixture |
| `75cd9965d4777c7714f72b35ea4ce7b849e39306` | Private camera-free Lab host and corrected fixture cleanup |
| `ecbe626804974621cb32f7538108371c5e927d03` | Missing manual-result fields, frame duration/EV and observed Auto restoration |

Exact baseline-to-handoff change paths, including the documentation, are in [changed-files.json](evidence/p25/changed-files.json). Runtime changes cover CameraCoordinator/BindingTrace/VideoFeatureController, VideoRepository/VideoThumbnail and CameraScreen/ObsidianChrome/VideoControls/VideoGallery. New core contracts are BindingErrorPolicy, ModeReadiness, ManualControl and RawLab, with regression tests. Camera2Fixture, ManualCameraLabTest, RawCameraLabTest and LabRawStore exist only in the test APK. Tools/CI add a separate guarded advanced-camera gate and preserve all previous mandatory camera cases.

## S-04: diagnosis and application response

Two application-side defects were established by source inspection: generic `fail` could automatically retry a critical native error, and an exception enclosing a synchronous observer failure could target a generation already released by that observer. Critical errors now receive no generic opening retry; a stream-configuration rejection can use only an independently eligible alternative under the existing retry budget. The stale enclosing exception is discarded. Native fatal code 6 is not classified as a recoverable opening error. Waiting for explicitly recoverable CameraX opening state never grants session evidence or extends the12s bind deadline.

Mode dispatch, reducer invalidation, PreviewView surface requests, unbind, Recorder/use-case lifetime, provider state, negotiated output and recreation were inspected. Camera operations remain on the main executor; opening-version/generation guards reject late work. Unbind returning is not proof that the CameraDevice, session or Recorder resources have physically finished closing. No unsupported manual release of CameraX's CameraDevice/Recorder was added, and no arbitrary release delay or higher timeout was introduced.

The trace keeps at most64 fixed-schema events and16 generation mappings. It records process-local generation/attempt/camera ordinals, original mode, candidate index, requested/selected preview and output dimensions, surface provision/cancellation, CameraX state/error, exception category, retry eligibility, unbind success/failure and actual Camera2 session/device close callbacks. It exports no persistent camera identifier, serial, absolute timestamp, exception message or media path. A bounded tail can omit older events; absent close in that tail does not prove a leak.

Historical P2.4 observed4 failures in12 additional scenarios, including stream 4, fatal6 and opening 1. No causal attribution to the emulator/service, stale surfaces or incomplete Recorder release is established merely from those codes. **S-04 remains OPEN at its lower-level root cause**, even when the new bounded sample passes. Controlled critical-error response is implemented and JVM-tested; native fault injection and sustained device qualification are separate gates. An error invalidates live readiness; stale preview is not presented as a successful session.

### Predeclared repeated-test matrix and preserved failures

CheckpointA: pinned Linux API29 full camera/CPU/Denoiser suites plus exactly3 additional complete portrait/landscape Obsidian scenarios. Final corrected source: same suites plus exactly3 additional scenarios. Existing40s readiness,12s binding,240s per-repeat and600s full-suite deadlines remain. The harness retains each failed result and executes the declared count, rather than rerunning until green. Independent advanced tests run once per eligible virtual camera/environment. API28 storage subset runs once.

At `9f4668f`, [foundation39900669567](https://github.com/chronic-int/precision-cam/actions/runs/39900669567) and [laboratories39900669576](https://github.com/chronic-int/precision-cam/actions/runs/39900669576) passed:33 camera cases,1 API28-only exclusion,5 CPU,3 Denoiser and3/3 additional scenarios. The private evidence ZIP12479271889 matched authenticated SHA256 `250d75fc0f45d532be49d5d74e91898bff3a9028a1c50af4d4764e287a2005cc`.

At `ec9e6cf`, local and CI Lint failed with 78 MissingTranslation and 6 UnusedResources errors. [Foundation39905296337](https://github.com/chronic-int/precision-cam/actions/runs/39905296337) and [laboratories39905296310](https://github.com/chronic-int/precision-cam/actions/runs/39905296310) remain FAIL; native CI was NOT RUN after that gate. The first local translation correction exposed one Portuguese MissingQuantity error; it was fixed by supplying the many plural. Resource fixes were verified before the new source was pushed. Uncommitted development compile attempts also caught a wrong icon helper, a missing import, an unnecessary non-null assertion under strict warnings and an invalid nullable-IntArray helper; each was corrected before its implementation checkpoint. No assertion, Lint baseline/suppression or test threshold was weakened. Authenticated failed-artifact digests remain in [failure history](evidence/p25/resource-failure-history.json).

At `08b439f`, foundation39906597198 passed with 216 JVM cases and clean Debug/LabP23 Lint. Native laboratory39906597289 failed:32 completed passes and1 legacy exclusion out of 37 declared cases,600s deadline in `VideoRuntimeTest.silentVideoPauseResumeFinalizeAndPhotoReturnUseSeparateSessions`, followed by exactly3 additional 240s deadlines with zero completed cases. Their original parser lost the in-flight name on progress status2; zero completed cases does not prove zero starts. CPU 5, Denoiser 3 and advanced 2/1 RAW exclusion passed independently; no native-gated APK was uploaded. The retained Obsidian scenario itself passed and its bounded trace contained three logical-release generation/mode correlation errors, now corrected.

At `44a1fb0933f19595557dd1b4b572f79c182cc361`, foundation39912232331 and laboratory39912232284 passed:36 camera PASS/1 legacy NOT RUN,3/3 additional Obsidian PASS, CPU 5 PASS, Denoiser 3 PASS, advanced 2 PASS/1 RAW NOT RUN. Four retained traces had no native errors or release-provenance mismatches; this is bounded-tail evidence, not proof that no earlier event occurred. Private APK artifact12484915057 and evidence12484033784 were downloaded and their ZIP digests matched authenticated metadata. The camera artifact hash matched both actual UI and advanced-harness APK hashes.

A Windows single VideoRuntime replay at 0b8b523 passed once (24.25s total test invocation; not publication latency). Its sampled main thread was painting while the test inspected media and the thumbnail worker entered native data-source setup; this does not establish a cause for the earlier CI timeout. A separate first FD five-case sequence at 2a135e2 failed1 PASS/4 FAIL, including an observed 16MiB heap versus the CI512MiB reference and a duplicate-delete cleanup SecurityException. Those failures are preserved. The resource difference is not retrospectively labelled a proven emulator/application defect. The component fixture now uses a private camera-free Lab host; no real integration assertion was removed. Its effect on S-04 is not assumed.

The final corrected source runs one full pinned suite and exactly3 additional scenarios once, with the same deadlines and unchanged memory/hash policies. After timeouts, both owned target/test packages are stopped on the guarded emulator. Reports checkpoint partial results atomically as INCOMPLETE and preserve fixed-scene screenshots even on a failed suite; passing suites still require every expected screenshot. A final Windows five-case sequence uses the explicitly declared2GiB reference guest profile without changing application limits.

Final-source [foundation40028721350](https://github.com/chronic-int/precision-cam/actions/runs/40028721350) **PASS** at `ecbe626804974621cb32f7538108371c5e927d03`:217 JVM cases, zero failures/errors/skips; both authenticated Debug/LabP23 Lint reports say No issues found. Contract ZIP12533518639 and Lint ZIP12533679048 were downloaded and matched their API digests. [Final foundation evidence](evidence/p25/final-foundation-ci.json) includes the exact source and artifact identities.

Final-source [laboratories40028721313](https://github.com/chronic-int/precision-cam/actions/runs/40028721313) **FAIL** because the predeclared repetition gate was not complete. The full camera suite **PASS:37/38,1 API28-only NOT RUN**; CPU **5 PASS**, Denoiser **3 PASS**, advanced Camera2 **2 PASS/1 RAW NOT RUN**. Additional Obsidian repetitions were **PASS/PASS/BLOCKED**, with the third reaching its unchanged 240s instrumentation deadline. No fourth replay was launched. The [complete sanitized final evidence](evidence/p25/final-native-ci.json) preserves every case and the failed repetition.

The blocked repetition last reported `landscape:resume`. Four retained thread samples put MAIN in HardwareRenderer.nSyncAndDrawFrame, TEST in accessibility refresh and later Instrumentation.waitForIdleSync, and THUMBNAIL waiting for a queued task. This is evidence of renderer/idleness interaction during this timeout, not proof of an emulator, Compose, camera-service or thumbnail root cause. The failed case did not produce its completed BindingTrace; the three available completed traces had no native-error events or logical-release provenance mismatches. Their absence cannot clear a failure whose trace was not returned. S-04 remains **OPEN**, with both the historical camera-bind failures and this distinct repeat timeout requiring investigation.

The private evidence [artifact12535821132](https://github.com/chronic-int/precision-cam/actions/runs/40028721313/artifacts/12535821132) ZIP matched authenticated SHA256 `b7c6296ae9aaca56292c201d2d6a874bc13b72ed8bd28250838470267c8675a7`. **The native-gated APK artifact was withheld**; foundation build artifacts are not substitutes for a fully passed native gate. All 13 fixed virtual-scene screenshot hashes matched the evidence manifest. Photo portrait, recording landscape and finalized portrait were visually inspected at this exact source: shutter/Stop/capsule remained visible, REC appeared only during recording, and the finalized video displayed a decoded virtual-scene thumbnail. The 200% font semantics/bounds case also passed; Portuguese visual review, full TalkBack and physical UI qualification remain NOT RUN. Images stay in the private ignored artifact, outside Git.

Final native manual results on both virtual camera ordinals were MATCHED: requested/observed ISO100, exposure1,000,000ns and frame duration33,333,333ns; Auto AE/WB and advertised unlocks were confirmed before success. Focus calibration remained APPROXIMATE. This is isolated virtual control execution, not real focus accuracy or photographic qualification. Actual RAW capture remains NOT RUN because both inventories contain zero RAW sizes.

### S-04 follow-up, 24 December 2026

S-04 combined separate causes. Earlier paragraphs are kept as written at the time.

| Cause | Status |
| --- | --- |
| The scenario itself was too slow for its 240s deadline | Corrected. Each screen query refreshed every accessibility node separately; it now clears the cache once and reads the tree in batches. Idle waits are limited to 2s. |
| One failed Video bind could disable Video until the camera changed or the process restarted | Corrected in the application (`VideoQualityPolicy.selectAvoiding`). The last safe quality is never exhausted. |
| A control was read one frame before its semantics were published | Corrected in the test, within the existing 10s limit. |
| The emulator's fake camera stops for 10s (`Sensor sync timed out after 10000 ms`) and its HAL rejects the request | **OPEN.** Why the fake camera stops is unknown. |

No deadline was raised, no assertion removed and no failure reclassified.

| Source | Change under test | Additional repetitions |
| --- | --- | --- |
| [`74fc098`](https://github.com/chronic-int/precision-cam/actions/runs/51473846877) | Unlimited idle waits | 8: 4 PASS, 1 FAIL, 3 BLOCKED |
| [`74fc098`](https://github.com/chronic-int/precision-cam/actions/runs/51473846877) | Idle waits limited to 2s | 8: 7 PASS, 1 FAIL |
| [`210c072`](https://github.com/chronic-int/precision-cam/actions/runs/51477903724) | Idle waits limited to 2s | 20: 12 PASS, 2 FAIL, 6 BLOCKED |
| [`b0a3308`](https://github.com/chronic-int/precision-cam/actions/runs/51482299874) | Batched queries added | 20: 19 PASS, 1 FAIL |
| [`098e3b2`](https://github.com/chronic-int/precision-cam/actions/runs/51486613062) | Video fix added | 20: 17 PASS, 3 FAIL |
| [`ff80cac`](https://github.com/chronic-int/precision-cam/actions/runs/51489787959) | Actionable-control wait added | 20: 17 PASS, 3 FAIL |

Limiting idle waits alone was not enough; runner speed explains the favourable first comparison. With batched queries there were no blocked repetitions in 60. Six of the seven failures in those 60 recorded the fake-camera stall; the seventh was the control-reading race. Other repetitions recorded a stall and still passed. The slowest pass took 207s, so a slow runner still has limited margin.

A stall surfaced as CameraX error 3, 4 or 6, as a 12s bind timeout, and once as an Android 10 `FinalizerWatchdogDaemon` process termination while the framework waited to close the camera session. The historical failures with codes 1, 4 and 6 kept no native log, so attributing them to the same stall is plausible but unproven.

The Video regression test `failedVideoBindsNeverLeaveVideoPermanentlyUnavailable` failed with the old policy restored and passed on all four runners with the fix. Critical camera errors still receive no automatic retry, by design.

The laboratory passed at `210c072`, `b0a3308` and [`ff80cac`](https://github.com/chronic-int/precision-cam/actions/runs/51489787909), and failed at [`098e3b2`](https://github.com/chronic-int/precision-cam/actions/runs/51486612954) because of one stall. It now prints a sanitized reason and the native fault counts for each repetition. Nothing here qualifies a physical phone.

**Replacement rule (owner decision, 24 December 2026).** A failed repetition in which the emulator camera stall was recorded is run once more. The original failure stays in the report and the replacement is final. Any other failure, including a deadline without a recorded stall, still fails the gate. A replacement can hide an intermittent application fault that coincides with a stall, so replaced repetitions must be read, not only counted. The full suite has no replacement.

## Recovered from the December `main`, 24 December 2026

Adopting P2.5 replaced the separate application on `main`. These parts were brought
back in the P2.5 architecture; the old classes were not restored.

- Launcher icon set. The legacy square PNGs on `main` were fully transparent, so they
  were regenerated from the original artwork; the adaptive background now matches it.
- Space Grotesk and JetBrains Mono, with their OFL texts in the APK.
- Application label "Precision Cam", including debug. The APK policy expects it. Lab
  and internal-testing labels are unchanged.
- Flash off/auto/on. Automatic resets with the session, as forced flash did.
- Centre-cross grid, in addition to thirds.
- Optional mirrored selfies, off by default and front camera only. EXIF orientation
  2/4/5/7 mirrors the photo, so the encoded JPEG payload stays identical. The choice is
  journalled for recovery. A viewer that ignores EXIF orientation shows it unmirrored.
- The author tag is now removed. Location, serial-number and owner tags already were.

Not recovered: histogram, AF/AE lock, 4:3/16:9 choice, swipe between modes, Pro, Night
and Portrait. Photos that the December build kept in `no_backup/retained_media` are
not read by this version.

## Obsidian Optics2.1 implementation

| Refinement | Executable behavior |
| --- | --- |
| UX-01 | ModeReadiness derives ACTIVE/BINDING/READY_TO_SWITCH/BLOCKED/UNAVAILABLE/PLANNED from real state and generation. Ready to switch means an allowed attempt, not a verified target session. All11 other identities remain planned; OEM extension absence does not rule out future computational Portrait/Night. |
| UX-02 | Capsule follows available width, separates telemetry/build identity and keeps 48dp controls. Large text reduces optional detail. Camera error takes priority over busy/loading decoration. Idle Video never says REC. |
| UX-03 | Resource-backed quality reasons reflect automatic balanced/resource admission, explicit requested candidate or real fallback. A rebind no longer turns the selected candidate into user intent. No verified FPS, stabilization or sensor-tier claim. |
| UX-04 | Accessible zoom state announces a rounded ratio. No optical/digital threshold or inferred physical lens. |
| UX-05 | Published review and private recovery are separate48dp actions, including coexistence. Empty, loading, failed, busy, published and retained states remain distinct. Lifecycle/URI changes cancel or discard work; review is disabled in background/busy states. |
| UX-06 | Current generation-scoped telemetry and historical JPEG/MP4 measurements have separate sections/provenance. A previous front capture is not renamed as a rear live measurement. |

Thumbnail work uses a dedicated one-thread executor with one pending slot, 128px output,32MiB managed headroom admission and a 2.1MP codec input ceiling. The UI has a 5s cancellation deadline. API23-26 uses the honest review icon; API27+ uses one owned MediaMetadataRetriever and an explicitly opened read-only AssetFileDescriptor, with bounded scaled extraction. There is no MediaProvider thumbnail-generation call or native URI fallback after an open failure. No Gallery enumeration, original scan, disk/global bitmap cache, publication worker decode or full-resolution fallback is used. The FD remains owned until the retriever is released; deletion/security/open failures return an icon rather than retrying by a native URI string. At most one displayed bitmap is owned by the component; it is not recycled while RenderNode might still reference it.

Review caught a concurrency defect in the initial thumbnail implementation: opening AtomicFile journals from its worker could interfere with a writer's pending .new file. Ownership now uses 16 bounded process-local publication receipts, registered after durable acknowledgement or serialized last-publication restoration. A native regression preserves an authored .new sentinel during decode. URI deletion/permission/codec failure falls back to the review icon without claiming the media disappeared. Native codecs cannot be forcibly preempted mid-call on any supported scaled-extraction API; late results are discarded and another decoder cannot overlap. Native peak memory and API27/28 decoder behavior remain unqualified. The earlier MediaProvider route was removed to reduce implicit ownership and native work, not because it was proven to cause the recorded CI stall. Android10 source explicitly falls back from the Context/Uri overload after SecurityException; FileNotFoundException already fails closed. See [AOSP implementation](https://android.googlesource.com/platform/frameworks/base/+/android-10.0.0_r1/media/java/android/media/MediaMetadataRetriever.java).

Portuguese resources cover the existing default resource keys and new statuses; variant labels preserve Lab identity. This is not complete localization of legacy hardcoded English UI text. Portuguese-screen visual review and owner-led TalkBack remain NOT RUN. The component regression now uses a non-exported AndroidX ComponentActivity declared only in Lab/LabP23. It never opens the camera; all real Photo/Video tests still launch MainActivity and retain every integration assertion. The ordinary Debug/internal-testing variants have no component host and no new library or permission was introduced.

## Manual and RAW laboratory outcomes

See [advanced architecture](../architecture/P2_5_ADVANCED_CAMERA_FOUNDATION.md). Public Pro/RAW remain planned. No manual request is injected into the Natural Photo/Video CameraX sessions, and no new inference runtime/model is bundled in the camera APK.

The Windows API29 run at `ec9e6cf` was complete:2 PASS/1 NOT RUN. Both actual virtual-camera sessions observed requested ISO100 and exposure1,000,000ns exactly, classified MATCHED, then restored AE ON; focus calibration was APPROXIMATE. This verifies virtual Camera2 request/result mechanics, not sensor image quality, physical focus or thermal safety. Both inventories exposed zero RAW sizes, so actual RAW/DngCreator capture was NOT RUN. The separate authored-byte writer-failure fixture passed and preserved its original/partial output without publication. These original-source results are [retained](evidence/p25/windows-api29-advanced-ec9e6cf.json), not relabelled as final-source runs.

The real adapter is limited to the exercised Auto/manual-sensor/AWB-AUTO path with capability-derived optional focus/locks. Final contracts additionally require observed frame duration and requested EV; missing requested focus/WB/lock fields are MISSING_RESULT and supported unlocks are checked. The native sequence verifies its Auto restoration before logging success. Other WB presets, nonzero native EV exercise, a general asynchronous production controller and physical adjustment accuracy remain unqualified. ADJUSTED means a difference was observed, not that a photographic result is acceptable.

RAW code includes live capability/size/resource admission, exact generation and sensor/image timestamp pairing, row-stride/buffer bounds, real DngCreator invocation when eligible and original-first atomic private journal. Header/control fixtures are not decoded photographs. Full DNG pixel/color decoding, production orientation policy, complete metadata persistence for process-death reconstruction, hard cancellation/native memory qualification and JPEG+RAW concurrency are NOT IMPLEMENTED/UNQUALIFIED. Nothing is publicly published or renamed from JPEG to DNG.

## Commands and actual local results

JDK25.0.1.8, Gradle9.6.1, AGP9.3.1, Kotlin2.4.21 and CameraX1.6.2 were preserved. Camera minSdk23/target37 and optional lab API floors remain unchanged.

```powershell
.\gradlew.bat verifyFoundationConfiguration verifyExperimentalIsolation :core:contracts:cleanTest :core:contracts:test :app:assembleDebug :app:assembleLab :app:assembleLabP23 :app:assembleLabAndroidTest :app:lintDebug :app:lintLab :app:lintLabP23 -PcameraTestBuildType=lab --no-daemon --console=plain --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx768m -XX:MaxMetaspaceSize=768m' '-Pkotlin.compiler.execution.strategy=in-process'
python -m unittest discover -s tools -p "test_*.py"
actionlint
git diff --check
```

Fresh JVM 217 PASS/0 failed; Python 64 PASS. [Local verification summary](evidence/p25/local-verification.json) retains command-log digests and actual XML totals; raw logs stay private and ignored. Configuration/isolation, Debug/Lab/LabP23/test compilation and all three camera Lint variants PASS after correction. The last variant-label verification reused unchanged Debug tasks; this is not described as a fresh rerun of every cached task. The earlier B Lint invocation was deliberately interrupted on a superseded snapshot under host memory pressure; it is not PASS. CI uses the established optional CPU/Denoiser flags and clean checkout, with the independent advanced gate even if another native gate fails.

The final Windows five-case qualification at ecbe626 also returned1 PASS/4 FAIL. The video assertion again observed 16MiB managed maximum, while guest dalvik.vm.heapsize reported512m; the reference guest had2GiB configured RAM. Publication fixtures failed before the camera-free host/thumbnail assertions could qualify. This discrepancy remains OPEN and is not proof of an emulator or application cause. No memory gate was raised and no further identical local replay was executed. Results are retained in [final Windows sequence](evidence/p25/windows-api29-final-sequence-ecbe626.json).

Windows native commands used only guarded disposable fixtures: `run_advanced_camera_lab.py --serial emulator-5554 --expected-avd PrecisionCam_P2_API29 --include-raw` and an ignored copy of the established storage fixture runner selecting PrecisionCam_P1_API28 and only VideoRepositoryTest/FeedbackReportTest. API28 storage at `ec9e6cf`:7 PASS/3 API29-only NOT RUN, byte/metadata probe COMPLETE. The initial owned API29 boot on port5580 could not register its ADB transport; no tests ran there. It was stopped and the same AVD booted on the free default port. No ADB server reset, phone access, wipe or uninstall was used. All session-owned emulator instances were stopped after their bounded invocations. Local native JPEG/Video success at 0b8b523 and UI fixtures at 5e479f4 retain their original source and APK hashes; final local failures are not hidden by those earlier passes.

## APK handoff and isolation

Local private output for executable `ecbe626`:

| Variant/package | APK SHA256 |
| --- | --- |
| Lab / `com.precisioncam.app.lab` | `2b1397b7900832694639bc45461d093fcda961d198db952d22ee6519a7370671` |
| LabP23 / `com.precisioncam.app.lab.p23` | `56ed527387f9f2f9e2cc896f04429d5a0a0b56985324daec28e61d15a4b06d2f` |

Local certificate SHA256: `80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04`. Version names remain 0.2.3-p2-lab-dev /0.2.3-p2-lab-p23-dev, code 8. apk_bundle verified manifests, permissions, native ABIs, alignment and v1/v2 signing. Test-only Camera2 adapters, authored MP4, model assets and inference runtime are absent from camera APKs. Source-bound [Lab metadata](evidence/p25/local-camera-lab-build.json) and [LabP23 metadata](evidence/p25/local-camera-lab-p23-build.json) retain exact filenames. Files remain ignored under `.verification/p25/qualification-apks/`; none was installed on a phone or publicly uploaded.

The final CI-tested Lab APK hash was `5eda77fe16c733965c562985fa8b25bab3fe06b4dc6646b23c5e8a82755c111f`, with certificate SHA256 `2c813e163f0b7d2bf946ffe6e22a149d716285bcb2579e6ab3a06b3e0ecb2c8e`. The independent UI and Camera2 harnesses reported the same APK hash. Its binary was not uploaded by the failed native-gated workflow. Local APKs above remain compiled experimental outputs, not fully qualified installation candidates.

CI artifacts have their own runner-local certificate/hash and must never be mixed with local APK provenance. Future owner installation requires a new explicit authorization, exact read-only preflight, certificate/version compatibility and retained-media protection. Existing old Lab journals and the real retained MP4 remain untouched. Owner must choose certificate continuity/coexistence and allocate future controlled version codes; no persistent key was generated or rotated.

## Remaining risks and next checkpoint

| Priority | Status / next work |
| --- | --- |
| HIGH / failed qualification gate | (24 December 2026: see the S-04 follow-up; only the emulator camera stall remains open.) S-04 remains OPEN. Final repeat 3 timed out at landscape:resume despite the full camera suite and two repeats passing. Preserve the renderer/idleness samples; obtain generation/state evidence during an incomplete case before assigning cause. No fully passed final native gate or gated APK. |
| MEDIUM | RAW acquisition is unsupported on current virtual fixtures; no real DNG decode or production recovery. Keep public RAW disabled. |
| MEDIUM | Manual sensor mechanics are isolated/virtual-tested only; qualify real camera bounds, applied frame duration/focus/WB and safe cancellation before any Pro integration. |
| MEDIUM | Final Windows five-case fixture sequence remains 1 PASS/4 FAIL with unexplained 16MiB managed maximum; Linux success does not erase that discrepancy. Investigate the guest/process configuration without raising app budgets. |
| MEDIUM | Thumbnail native peak memory, API27/28, cancellation under a blocked codec, Portuguese visuals and owner-led TalkBack remain unqualified. |
| MEDIUM | S-05 physical 3.5s publication and prior callback gaps retain their original P2.3/P2.4 provenance. No new phone speedup or rendered-frame-time claim. |
| MEDIUM | S-06 signing decision; S-07 physical lifecycle/front Video/rotation/recovery/quantitative A-V sync; S-08 legacy physical camera; S-15 full accessibility remain separate gates. The existing API28 camera-emulator problem remains OPEN; storage fixtures do not resolve it. |
| LOW | Bounded trace can evict old events; no raw camera-service trace/physical causal attribution. Legacy hardcoded English copy remains. |

All 13 mode identities and the independent Natural JPEG/Video paths are preserved. No neural profile, default manual/RAW route, new permission, release, public download, merge or protected-branch modification was introduced. The future physical plan remains [P2_4_PHYSICAL_TEST_PLAN](P2_4_PHYSICAL_TEST_PLAN.md), subject to new owner authorization; elapsed time after 17h does not grant it.

**Recommendation: NEEDS TECHNICAL REVISION at the S-04 qualification gate; independent review of the completed checkpoints can proceed.** This is an experimental implementation handoff, not P2 completion, physical validation, production qualification or release approval. Next engineering work should isolate landscape-resume renderer/accessibility idleness and preserve in-flight camera state without relaxing deadlines, then target reproducible native bind failures and codec cancellation/resource qualification and a genuinely RAW-capable isolated fixture before public advanced-mode work.

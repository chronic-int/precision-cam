# P0 technical truth ledger

2026-10-19. Canonical technical reference for final supporting alignment and
independent review. Based on inspection of the actual Kotlin/build/site sources,
not on website API examples. Delivery branch: `p0/final-codex-sync`. Baseline:
`d42c19d80ebc751bf5dabdc9f828fa64e653eaf6` on `integration/p0`; it had not advanced
when fetched. Exact delivered/tested commits and results are recorded in the
[final handoff](P0_CODEX_FINAL_HANDOFF.md) and external final commit receipt.

This ledger supersedes current-state claims in older assignment reports; their
historical commit/test records remain historical. It does not approve P0, a
release, integration, public distribution or P1. Antigravity's files are audited
but deliberately preserved for its own alignment.

## Identity and implemented boundary

| Item | Actual identity / source |
| --- | --- |
| Gradle root | `PrecisionCam`; [settings.gradle.kts](../../../settings.gradle.kts) |
| Physical modules | `:app` and `:core:contracts`; `-PcoreOnly=true` excludes app. No `:core:cameraruntime`, camera adapter or feature module exists |
| Android namespace / application ID | `com.precisioncam.app`; [app build](../../../app/build.gradle.kts); `MainActivity` is in the same package |
| Core packages | `com.precisioncam.core.device`, `.camera`, `.processing`, `.neural`, `.performance`, `.video`, `.media` (seven packages in one pure JVM module) |
| APK debug defaults | `versionName=0.0.1-p0-dev`, `versionCode=1`, label `Precision Cam Dev Preview`, debuggable, local/runner debug certificate |
| Controlled candidate | `internalTesting`: explicit allocated code >1, base version plus `-internal`, non-debuggable, unsigned; no stable certificate supplied |
| SDK / bytecode | minSdk 23; compile/targetSdk 37; Java/JVM 17 bytecode. These are build properties, not physical compatibility results or a maximum supported API |
| Build tools | Wrapper Gradle 9.6.1 with distribution checksum; AGP 9.3.1; Kotlin/Compose compiler 2.4.21; Compose BOM 2026.09.00; Activity 1.13.0; Build Tools 36.0.0; verified build JDK Temurin 25.0.1 |
| CameraX | Catalog 1.6.2 aliases reserved for future use; no CameraX dependency is used by app/core today |
| Architecture contract revision | `0.2` in architecture documents; final alignment is a compatible reducer correction, not a fabricated new API/schema |
| Proposed diagnostic schema | `schemaVersion: "0.2"` is a design/example envelope. No Kotlin schema constant, diagnostic DTO, serializer, exporter or importer exists |
| Other schemas | Website release configuration `schemaVersion: "1.0"`; Python APK `build-metadata.json` field `schema: 1`. These are different formats, not the Kotlin contract or APK version |
| Website display version | `0.2.0-p0-preview` in HTML, JSON and JS fallback is not the APK version. It must be relabelled as a site/architecture revision or aligned to actual build metadata |
| Permissions | Source manifest requests no camera, microphone, location, storage or network permission. Compiled APK includes AndroidX's own signature-protected receiver permission; this is not a runtime hardware permission |
| Operational status | Compose foundation screen only. No live probe, viewfinder, capture, recorder, media store/journal, EXIF rewriter, engine, model, governor or diagnostic exporter |

Versions can be explicitly overridden using `precisionVersionName` and
`precisionVersionCode`; default identities above must not be used to describe an
overridden artifact. Update compatibility requires the same application ID,
compatible signing identity and a compatible increasing allocated versionCode.
Debug certificates on separate ephemeral runners are not a stable update identity.

## Canonical exported API map

Paths below resolve to actual source; signatures show the public boundary rather
than an imagined Android implementation. All core paths start at
`core/contracts/src/main/kotlin/com/precisioncam/core/`.

| Source | Exported API and precise meaning |
| --- | --- |
| [device/Capabilities.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt) | `Support { UNKNOWN, UNSUPPORTED, ADVERTISED, VERIFIED }`; `EvidenceOrigin { SYNTHETIC, DEVICE_OBSERVATION }`; `SessionGeneration(cameraId: String, processNonce: String, number: Long)`; `invalidate(reason: InvalidationReason): InvalidatedGeneration` |
| Same file | `CapabilityEvidence(support, source, origin=SYNTHETIC, generation=null)`; `isVerifiedFor(current: SessionGeneration): Boolean` requires VERIFIED, DEVICE_OBSERVATION and equality of the full generation |
| Same file | `StreamSpec(format, width, height, role, physicalCameraId?)`; `SessionSettings(frameRate?, dynamicRange, stabilization, extension, highSpeed, sensorMode)`; `SessionConfiguration(streams: Set<StreamSpec>, settings=SessionSettings())` |
| Same file | `SessionVerification(configuration, evidence)`; `SessionCombination(configuration, verification?)`; `isVerifiedFor(requested: SessionConfiguration, current: SessionGeneration): Boolean` |
| Same file | `CameraCapabilities(cameraId, facing, hardwareLevel, generation, physicalCameraIds, features, sessions, videoProfiles, controls)`; `supports(feature: Feature, current): Boolean`; `sessionFor(requested: SessionConfiguration, current): SessionCombination?`; `baselineStillSession(format: OutputFormat, current): SessionCombination?` |
| Same file | `CapabilityProbe.inspect(generation: SessionGeneration): CameraCapabilities` is suspend and has no implementation. `VideoProfile(configuration, framesPerSecond, mimeType, verification?)` is descriptive, not recording admission |
| [device/Controls.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt) | `VerifiedControl<T>(descriptor, evidence, observedDescriptor=descriptor).availableFor(current): T?`; `ZoomCapability`, `FocusCapability`, `FocusType`, `ExposureCompensation`, `EvStep`, `ManualExposure`, `PhysicalLensRoute`, `ControlCapabilities` |
| [camera/PhotoPolicy.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt) | `PhotoPolicy.select(camera: CameraCapabilities, current: SessionGeneration, permissionGranted: Boolean, output: StillOutput, profile: PhotoProfile, budget: WorkloadBudget, recipes: List<RecipeRegistration> = emptyList(), runtime: ProcessingRuntime? = null): PhotoDecision` |
| Same file | `StillOutput { JPEG, RAW_DNG }`; `PhotoPipeline { BASELINE_JPEG, BASELINE_RAW, MULTI_FRAME }`; `PhotoDecision.Available(pipeline, session, requestedProfile, plannedProfile=NATURAL, recipe=null, fallbackReasons=emptySet())`; `PhotoDecision.Unavailable(reason: UnavailableReason)` |
| [performance/WorkloadBudget.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt) | `ProcessingCost(frames: Int, fixedMemoryBytes: Long, bytesPerFrame: Long, p95Millis: Long)`; `WorkloadBudget(processingMemoryBytes: Long, maxPhotoFrames: Int, maxProcessingMillis: Long, thermalState: ThermalState, recordingActive: Boolean).assess(cost, measuredThermalStates: Set<ThermalState>): Set<ResourceLimit>` |
| [processing/RecipeQualification.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/processing/RecipeQualification.kt) | `PhotoProfile { NATURAL, PRECISION_ADAPTIVE, MAXIMUM_QUALITY }`; `ImplementationKey`, `RuntimeKey`, `RecipeSpec.sameExecutionAs(other: RecipeSpec): Boolean`; `RecipeQualification`, `RecipeRegistration`, `ImplementationStatus`, `ProcessingRuntime` |
| [camera/CameraState.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt) | `CameraReducer.reduce(state: CameraState, event: CameraEvent): CameraTransition`; `Accepted(state, effects)` or `Rejected(reason: String)`. `CameraState` has preview/foreground/permission/photo/video/recovery/retry/thermal/generation fields, not a flat lifecycle enum |
| Same file | `PreviewLifecycle`, `ExposureState`, `ProcessingState`, `MediaSavingState`, `RecoveryState`, `PhotoState`, `VideoState`; events include `ExposureCompleted(id, processingRequired)`, `ProcessingCompleted(id, applied)`, `SaveStarted`, `MediaPublished`, `MediaRetained`, typed failures, recording finalization and safety events |
| [camera/CaptureSession.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CaptureSession.kt) | `CaptureSession.state: CameraState`; suspend `capture(decision: PhotoDecision.Available, onEvent: (CameraEvent) -> Unit): CaptureOutcome`; suspend `close()`. `AppliedProcessing(profile, recipeId?, recipeVersion?)` is separate from a plan; `CaptureOutcome.Published(media, applied)`, `.Retained(media)`, `.Failed(error: CameraError)` |
| [media/MediaOutcome.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/media/MediaOutcome.kt) | `MediaUri`, `MediaKind`, `PublishedMedia`, `RecoverableMedia(token, kind, location, decodable)`, `RetentionLocation`, `MediaOutput.None/Published/Recoverable`, `PrivateMediaInventory.unexportedPrivateMediaCount`. No `MediaRepository` interface or implementation exists |
| [video/RecordingSession.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/video/RecordingSession.kt) | `RecordingSession.state: RecordingState`; suspend `start(audioEnabled: Boolean)` and `stop(): RecordingResult`; `RecordingResult.Published(media, hasAudio)` or `.Failed(error: RecordingError, output: MediaOutput = MediaOutput.None)` |
| [processing/PrecisionEngine.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/processing/PrecisionEngine.kt) | `PixelFormat`, `ColorEncoding`, `CaptureMetadata`, `FramePlane`, `FrameLease : AutoCloseable`, `ProcessingRecipe`, `ProcessingOutcome.Completed(output, recipe)` / `.UseOriginal(original, reason: String)`; suspend `PrecisionEngine.process(frames: List<FrameLease>, recipe: ProcessingRecipe, budget: WorkloadBudget): ProcessingOutcome` |
| [neural/NeuralRuntime.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/neural/NeuralRuntime.kt) | `Accelerator { CPU, GPU, NPU }`; `RuntimeQualification`; suspend `NeuralRuntime.qualify(modelSha256: String, accelerator: Accelerator): RuntimeQualification?`; `close()`. This interface alone grants no recipe admission |
| [MainActivity.kt](../../../app/src/main/kotlin/com/precisioncam/app/MainActivity.kt) | `MainActivity.onCreate` renders four status text resources. It does not instantiate any core camera or processing implementation |

Some terminal boundary fields remain strings (`ProcessingOutcome.UseOriginal.reason`,
`CameraTransition.Rejected.reason`); do not claim all errors are typed. Recording
errors and policy availability/fallback reasons are typed. `ProcessingRecipe` is
the small execution envelope, distinct from admission `RecipeSpec`; a future
trusted registry must connect these identities and enforce lease/output semantics.
Constructors cannot prove a valid media write, an installed factory or a real model.

## Evidence, exact matching and ownership

Each camera's feature/control/session proof is independent. HardwareLevel, facing,
branding, physical-ID membership and logical zoom bounds never enable a feature.
`VerifiedControl` also checks descriptor equals observedDescriptor. Logical zoom
ratios do not prove optical focal lengths, openable lenses or physical routing.

Session matching compares the requested configuration with both declared and
observed configurations plus the exact camera/process/generation proof. Stream
format, size, role, physical route, FPS, dynamic range, stabilization, extension,
high-speed and sensor mode all participate. Stream order is immaterial; no
subset/superset inheritance exists. Three-or-more streams are queryable only with
their own exact proof. Baseline selection requires two outputs: private preview
plus JPEG or RAW, SDR/default sensor/no extension/no high speed. FPS/stabilization
can vary if the complete configuration was verified.

Invalidate after permission loss, disconnect, route/surface/configuration/software
changes or failed binds. Interruption advances the reducer's generation; external
configuration changes and camera switches require the future coordinator to advance
it as well. Open validates the supplied generation; it does not unconditionally
increment it. Overflow throws instead of wrapping. A fresh coordinator uses a new
nonce and empty state. Diagnostic imports must never supply that live nonce.

Only exact stream sets and measured thermal coverage are defensively copied.
Other capability/runtime/inventory collections are read-only Kotlin views, not
universally immutable snapshots. P1's trusted producers must publish owned stable
snapshots through serialized operations and recheck before execution. No hostile
input attestation, importer or deserializer exists. Tests explicitly emulate a
trusted observer using labelled fixtures; they are not actual device observations.

## Selection and thermal/resource truth

`select` checks permission, CRITICAL, recording, generation, then exact baseline
availability. Missing baseline is unavailable even with a qualified YUV session.
Natural JPEG is the camera's baseline JPEG route, with no custom enhancement;
it is not unprocessed sensor data, an ISP bypass or a zero-shutter-lag guarantee.

RAW requires its own RAW feature and two-output RAW session. It yields BASELINE_RAW,
never JPEG. An advanced requested profile yields plannedProfile=NATURAL and
RAW_BYPASSES_PROCESSING; Natural RAW has an empty reason set. This does not claim
RAW is a JPEG or that an advanced recipe ran. RAW+JPEG output, extension capture,
high-resolution admission, WB controls and general mode selection are future
contracts; representable SessionSettings do not implement those routes.

Advanced JPEG candidates must be IMPLEMENTED, installed, qualified for exact recipe
snapshot/camera/runtime/driver/backend, correctness and baseline fallback; neural
models must be locally available by matching hash. The current exact YUV session
must include preview and STILL YUV. Adaptive orders by p95 time; Maximum by quality
rank, rejecting execution identical to any registered Adaptive recipe. A label,
rank or cost estimate alone cannot make a different execution. No recipe is
registered or executed in the P0 app. AppliedProcessing only describes completion
asserted by a future executor; it is not a UI preference badge.

All current fallback enum values, verbatim:

```text
PROFILE_NOT_QUALIFIED PIPELINE_NOT_IMPLEMENTED ENGINE_UNAVAILABLE
SYNTHETIC_QUALIFICATION QUALIFICATION_MISMATCH PROFILE_RECIPE_IDENTICAL
RUNTIME_UNAVAILABLE YUV_SESSION_NOT_VERIFIED MEMORY_LIMIT TIME_LIMIT FRAME_LIMIT
THERMAL_UNKNOWN THERMAL_UNQUALIFIED THERMAL_THROTTLED RAW_BYPASSES_PROCESSING
```

All unavailable enum values, verbatim:

```text
CAMERA_PERMISSION CRITICAL_THERMAL RECORDING_ACTIVE STALE_GENERATION OUTPUT_NOT_VERIFIED
```

WorkloadBudget independently assesses MEMORY, TIME, FRAME_COUNT, THERMAL_UNKNOWN,
THERMAL_UNQUALIFIED, THERMAL_THROTTLED and RECORDING. Fixed overhead is subtracted
only when it fits, then remaining bytes are divided by positive frame count;
there is no unchecked multiplication/sum. This admits a plan, reserves no memory,
measures nothing and does not continuously cancel work. The future governor must
reserve incremental allowance after camera/OS/encoder costs and observe changes.

UNKNOWN always refuses enhanced work; SEVERE/CRITICAL cannot be overridden by a
qualification set. NOMINAL, LIGHT and MODERATE each require measured coverage.
MODERATE may select a separately qualified reduced recipe that fits all current
limits. Battery/phone temperature, a forced OS category or an invented frame-count
divisor does not establish safety. No physical thermal envelopes exist here.

Reasons depend on evaluation order: with no recipes, an advanced JPEG request
returns PROFILE_NOT_QUALIFIED before thermal assessment. Natural JPEG/RAW bypass
burst assessment and have no thermal fallback reason for UNKNOWN/SEVERE alone.
Only otherwise qualified candidates produce resource/thermal reasons. CRITICAL
blocks all still outputs. Unavailability is not a JPEG fallback. A future runtime
failure must use the validated original/encoding path; the pure selector does not
perform a rebind, save an image or execute that recovery.

## Lifecycle, video, media and privacy truth

Preview, exposure, processing, saving and recording are independent axes.
ExposureCompleted requires actual acquisition completion from a future adapter.
MediaPublished requires a repository-validated terminal write. Neither proves the
other; preview may remain active while processing/saving. One photo stays busy
through WRITING. IDs must remain unique beyond the reducer's immediate reuse
check. Stale probe/bind generations and mismatched operation callbacks are rejected.

After acquisition, background processing/saving may continue with suspended preview.
Frame leases therefore need not be zero merely because preview is SUSPENDED;
require zero camera-owned leases after release and zero transferred processing
leases after their job terminates. The reducer emits effects but closes no lease.
It is neither an Android lifecycle actor nor a persistent job manager.

Critical thermal blocks Open and Retry, cancels optional work, and finalizes video
before release. A later camera error cannot bypass the outstanding block. Recovery
must come from the trusted measured governor, preserves the retry count and must
wait for finalization. Permission state remains independently required. Timeouts,
dispatchers, hysteresis and cancellation completion remain unimplemented.

RecordingError values: AUDIO_PERMISSION_DENIED, CAMERA_PERMISSION_REVOKED,
STORAGE_FULL, THERMAL_CRITICAL, LIFECYCLE_INTERRUPTED, CAMERA_DISCONNECTED,
CAMERA_UNAVAILABLE, ENCODER_FAILED, FINALIZATION_FAILED, CANCELLED, UNKNOWN.
Failure cause is independent from preserved/published output. Photo work and camera
retries cannot overlap busy video STARTING/RECORDING/FINALIZING. Actual encoder,
surface/executor isolation and interrupted-file validation are future obligations.

PublishedMedia is a repository assertion, not verified by its constructor.
RecoverableMedia uses an opaque token and may refer to durable private files,
evictable cache or an owned pending MediaStore row. Not every retained item is a
private file; pending rows are not published and are not indefinitely recoverable.
API 23–28 shared publication needs the documented permission/SAF plan; private
retention is lost on uninstall/data clearing and cache can be evicted. Inventory
counts are computed types, not a journal/export UI. No storage permissions are
requested by this P0 shell.

Ordinary photographs should preserve useful EXIF/color/orientation/DNG calibration;
remove known GPS when location is off and suppress known private identifiers using
tested parsing. No blanket destructive MakerNote stripping is specified. Diagnostics
are separate allowlisted derivatives: exclude raw build fingerprints/camera IDs,
nonce, serials, personal paths, exceptions, EXIF/MakerNote blobs and image bytes.
RuntimeKey.deviceSoftwareToken and RuntimeQualification.driverFingerprint are
internal matching data, not permission to export raw identifiers. No exporter or
metadata sanitizer runs in P0; synthetic diagnostic JSON must stay diagnostic data.

## Complete alignment findings and replacements

These are current inconsistencies or overclaims found in the inspected tracked
sources. Historical sections explicitly labelled 0.1/earlier-SHA remain valid as
history. Design proposals and measurements marked NOT RUN are not implementation.

| ID | Location / mismatch | Correct reference / supporting action |
| --- | --- | --- |
| T-01 | site README + index status: `core:cameraruntime` | Only :app and :core:contracts exist; use the package/source map above |
| T-02 | index simulator footer: `PhotoPolicy.evaluate()` | `PhotoPolicy.select(...)` with the actual eight inputs/defaults above |
| T-03 | index changelog/privacy: EvidenceOrigin.NONE, DECLARED_CAPABILITY, SIMULATED, IMPORTED_DIAGNOSTIC | No such enum members. Actual origin is SYNTHETIC or DEVICE_OBSERVATION. Unknown/advertised are Support states, not origin aliases. Imports have no live proof path; do not create fake enum replacements |
| T-04 | index changelog: BUDGET_CONSTRAINED; old historical docs: BUDGET_LIMIT / permitsBurst | Current reasons are MEMORY_LIMIT/TIME_LIMIT/FRAME_LIMIT plus independent thermal/implementation reasons; `WorkloadBudget.assess` replaces old burst API. Preserve explicitly historical examples as history |
| T-05 | site `PhotoDecision.fallbackReasons` shorthand | Property belongs to PhotoDecision.Available only; Unavailable has reason. Check sealed type first |
| T-06 | JS and index RAW profile button | RAW_DNG is StillOutput, not PhotoProfile. Separate output/profile; RAW_BYPASSES_PROCESSING occurs only with an advanced requested profile. Natural RAW has no bypass reason |
| T-07 | JS UNKNOWN/MODERATE/SEVERE branches; UX thermal §6.3; QA thermal prose | Cannot predict a reason from thermal category alone. Apply qualification ordering above. No recipes means PROFILE_NOT_QUALIFIED; Natural baseline has no thermal fallback reason; NOMINAL also needs measured recipe coverage |
| T-08 | JS nominal hypothetical MULTI_FRAME and CRITICAL text | Illustrations omit permission/generation/baseline/installed/runtime/model/resource checks. PhotoPolicy does not call CameraReducer; the coordinator must separately deliver CriticalThermal. Label examples as assumed fixtures or align to explicit complete inputs |
| T-09 | index generation/frame-release claims and changelog | Open accepts a validated generation, not unconditional increment. Reducer checks order/emits effects; lease close is an unimplemented engine/adapter obligation, not executed reducer behavior |
| T-10 | site release JSON/JS/index and feedback template version | Distinguish APK 0.0.1-p0-dev/code1 from contract revision 0.2 and site config schema1.0; obtain version/hash from exact artifact metadata |
| T-11 | site unqualified PASS/98 and supporting 98-test ledger | 98 is valid historical baseline evidence, not a timeless head check. This branch adds two state regression tests, giving 100 across six suites (state29/photo28/capability19/media11/budget9/recipe4); also report the separate 14 Python policy tests with exact SHA/run. Fresh results belong to the handoff |
| T-12 | site historical hash 467346045b365530ad493e3a8bc51ea3101679b3428634eb6313ad956d354f35 | Local APK at historical 7bbad750918299c8d773c143bb41bdc9cb8cb22b, not current dev-labelled APK or public asset. Label exact historic source, remove stale current reference, never infer a certificate/hash across runners |
| T-13 | site privacy + DEVICE_TEST_MATRIX §3.2 imply existing diagnostic exports | v0.2 is a proposed envelope, not implemented serialization. The JSON example is invented test data despite DEVICE_OBSERVATION fields; label it explicitly synthetic/non-measured and never import it as proof |
| T-14 | site feedback requests build fingerprint | Replace with allowlisted coarse OS/API/patch/driver class and camera alias. No raw fingerprint/ID/nonce or system dump in shared feedback. Battery temperature may be a separate diagnostic signal, never qualification |
| T-15 | site P1–P4 plan includes Video in P1 / planned 1.0 core | Canonical P1 is internal preview/JPEG alpha; MVP adds dependable Photo/SDR Video. Public1.0 scope/freeze and seven unresolved mode slots belong to owner. P2–P4 labels are not an approved engineering schedule |
| T-16 | index API 23–37 support/full thermal telemetry/NOMINAL reliable | min/target are build facts, not maximum API, device acceptance or guaranteed telemetry. Treat absent/untrusted telemetry as UNKNOWN on any OS. No live adapter exists |
| T-17 | site v2/v3 signing advice | Current APK policy requires v1 (API23) and v2; v3 is not required/claimed. Compare an independently approved certificate fingerprint, not just a displayed same-source digest. Public signer remains absent |
| T-18 | site download validator calls itself strict asset verification | It checks approval string, URL shape and two digest shapes; it fetches/verifies no APK bytes, certificate, release existence or owner approval. Keep disabled; reviewed publication and actual signature/hash checks precede any future config change |
| T-19 | UX Natural is zero-lag/authentic sensor; site privacy describes capture/EXIF/export as operating | Baseline uses OEM JPEG/ISP; no zero-lag/minimal-ISP or working-camera guarantee. Privacy/runtime statements are future requirements; P0 only has the static screen and no runtime permission request |
| T-20 | DEVICE_TEST_MATRIX §3.3 zero leases whenever preview SUSPENDED | Conflicts with permitted independent acquired-frame processing. Account for camera-owned versus transferred worker leases and test eventual closure after each owner terminates; no counters/lease implementation exists |
| T-21 | modes matrix `sessionFor(YUV_420_888)` and RAW+JPEG/general modes using select | sessionFor takes full SessionConfiguration + current generation, not OutputFormat. select supports JPEG/RAW_DNG only and a two-output fallback; three-stream/extension/high-resolution capture has no selection/execution API yet |
| T-22 | mode/UX flash modes, WB, AF/AE boxes, macro/document thresholds and unimplemented mode reasons | Current descriptors are coarse. Feature.FLASH does not qualify Off/Auto/On/Torch individually; ManualExposure has no WB control; focus diopters do not guarantee AF success/optical quality at a distance. PIPELINE_NOT_IMPLEMENTED describes candidate recipes, not all 13 modes. Missing runtime contracts require explicit later design, not invented API usage |
| T-23 | fixed debounce/animations, acquisition cue, publication/finalization/quality timing proposals | UX goals and proposed acceptance thresholds are not measured guarantees or implemented scheduling. PreviewStarted/ExposureCompleted/Published constructors do not establish physical event timing; adapters must prove it |
| T-24 | older lead README/product handoff + SYSTEM_ARCHITECTURE six packages + ADR0003 no native packaging | Corrected current lead entry points: supporting work already integrated; seven core packages including media; no app-authored JNI but transitive AndroidX native libraries can ship. Historical reports retain original assignment claims |
| T-25 | reducer: CriticalThermal -> CameraFailed -> Retry could resume while blocked | Fixed here: Retry explicitly denies thermalBlocked, camera errors retain COOLING_DOWN, measured recovery restores remaining retry action without resetting count. Two regression tests were first observed failing before correction |
| T-26 | CI Python policy-test output piped to tee without an explicit shell | Fixed here with shell: bash, enabling pipefail so a test failure cannot be masked by tee success. Local injected-failure probe returned 0 with unspecified-shell options and 1 with explicit Bash options; workflow syntax rechecked |

Antigravity owns T-01–T-23 supporting edits. Some affect several files: align HTML,
JSON, JS embedded fallback, site README and all UX/QA/mode examples consistently.
Do not replace accurate historical 16/98-test records with a claim that those old
commits ran 100 tests. Link the new tested commit as a separate entry. All inherited
supporting bytes remain unchanged on this technical branch.

## C-01 through C-10 reassessment

RESOLVED below means the stated P0 contract concern is resolved; it never means
an operational Android implementation exists. Deferred runtime work is explicit.

| Finding | Classification | Source evidence / implementation boundary |
| --- | --- | --- |
| C-01 | RESOLVED | Budget assessment is overflow-safe with independent limits and measured per-recipe coverage, including NOMINAL. Thermal observer/reservation/governor and stress measurements are deferred to P1 or later |
| C-02 | RESOLVED | Qualification, installed implementation/model checks and sameExecutionAs prevent declared profile placebo. No active factory/recipe/model or quality benefit exists; later real quality qualification is mandatory |
| C-03 | RESOLVED | Exact separately observed multi-output keys are scoped per camera/process/generation; baseline remains two outputs. Physical binds are deferred, never inherited from sibling cameras or old generations |
| C-04 | RESOLVED | Orthogonal reducer separates exposure/processing/publication and video finalization. This branch closes the later-error thermal Retry bypass. Android actor/timeouts/state consumers remain P1/MVP obligations |
| C-05 | RESOLVED | Optional verified typed zoom/focus/EV/manual/physical-route descriptors exist. Probe and control execution are deferred; ratios never prove lens access |
| C-06 | RESOLVED | Typed RecordingError and independent MediaOutput retain valid partial outputs without hiding failure. Recorder/executor/media implementation is deferred to MVP |
| C-07 | PARTIALLY RESOLVED | Retention/count/risk types plus EXIF/diagnostic requirements exist. No journal, MediaStore/SAF, EXIF sanitizer or exporter exists; runtime privacy cannot be verified until P1. Supporting diagnostic example/privacy copy still needs T-13/T-14/T-20 alignment |
| C-08 | DEFERRED TO P1 OR LATER | Unlocked activity and orientation design guidance exist; display/targetRotation/surface/fold/multi-window behavior and physical saved orientation are not implemented/tested |
| C-09 | DEFERRED TO P1 OR LATER | One in-flight photo through saving is intentional. A later resource-reserved bounded queue requires measured cadence/memory/lifecycle evidence; no universal two-save allowance is adopted |
| C-10 | RESOLVED | RAW_BYPASSES_PROCESSING explicitly explains advanced preference without changing RAW output. Natural RAW has no such reason; actual RAW adapter/calibration/DNG verification is later work |

No C item is silently discarded. Reject unconditional MODERATE admission, treating
synthetic overrides as thermal safety, model/brand capability inference, restoring
diagnostics as live proof, fake API additions, destructive default EXIF stripping
and an unapproved public1.0 reduction. Remaining supporting discrepancies above
are STILL OPEN until Antigravity submits its owned alignment for independent review.

## Product and distribution authority

All 13 modes remain in the unchanged
[master roadmap](../roadmap/MASTER_PRODUCT_ROADMAP.md): Photo, Portrait, Video,
Pro Photo, Pro Video, Night, Panorama, Time-lapse, Slow Motion, Macro, High
Resolution, RAW/DNG and Document. Internal P1 alpha, MVP, public1.0 and full vision
are separate milestones. Public1.0 freeze and unresolved Pro Video/Panorama/
Time-lapse/Slow Motion/Macro/High Resolution/Document scheduling are owner decisions;
neither this ledger nor website wording can postpone an approved commitment.

The existing workflow automatically checks code pushes only on p0/codex-foundation,
integration/p0 and future main; docs/README-only pushes are ignored. PRs and manual
dispatch exist. Final-sync verification therefore requires manual dispatch on its
exact ref and inspection of head_sha. Wrapper/configuration/JVM/Android/Lint/APK
checks remain intact, with private SHA/run-specific artifacts and contents:read.
There is no publisher, Pages deploy, signing secret or public-download automation.
Dependency versions/actions/tools are pinned, but transitive lock/checksum metadata
and immutable hosted images are absent; no byte-identical cross-host guarantee.

CI failure propagation follows GitHub's documented distinction between unspecified
shell (`bash -e`) and explicit Bash (`bash --noprofile --norc -eo pipefail`):
[workflow shell and exit-code reference](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax#exit-codes-and-error-action-preference),
checked 2026-10-19. This correction preserves the successful jobs, triggers,
private artifact gates and version pins; it does not authorize public delivery.

Persistent internal signing is BLOCKED on owner key/custody/fingerprint/version
allocation. No keystore/password/production credential is generated or committed.
Private Actions artifacts are installation-test candidates, not approved Releases.
Public repository creation, Pages, public assets, main promotion, P0 acceptance
and P1 authorization remain separate explicit owner actions. No camera works merely
because the shell compiles or its APK signature verifies.

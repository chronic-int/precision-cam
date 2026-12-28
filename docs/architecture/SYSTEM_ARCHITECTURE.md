# System architecture

P0 hardening, 2026-10-19. Only the shell, pure contracts, reducer and planning policy
exist in P0. All Android camera/media adapters and processing implementations
below are planned. Decisions: ADRs 0001–0007; references: RESEARCH.md and the
[technical truth ledger](../coordination/P0_TECHNICAL_TRUTH_LEDGER.md).

## Physical modules and direction

`app -> core:contracts -> Kotlin/JDK standard library`. Core tests use JUnit only.
The JVM module emits Java 17 bytecode. It contains no Android, UI, executor,
network or CameraX dependency. P0 packages represent seven logical boundaries:

| Package | Owns | Must not own |
| --- | --- | --- |
| device | Per-camera evidence, stream/session matrix, probing interface | Product UI, processing or brand tiers |
| camera | Capture state/error contracts and pure photo route selection | Encoder lifecycle, neural backend or storage implementation |
| processing | Frame ownership, pixel/color metadata, engine boundary | Camera binding, user permission requests or recorder threads |
| neural | Model/backend qualification interface | Camera discovery, automatic device tier assumptions |
| performance | Incremental workload allowance and conservative burst admission | UI policy or vendor identity |
| video | Recording lifecycle and finalization boundary | Blocking photo enhancement |
| media | Published/retained output and private inventory types | Android storage, journal or EXIF implementation |

App is the composition root and currently displays a clearly labelled foundation
screen. In P1 introduce Android adapters behind core interfaces; split physical
modules at that point if the adapters acquire independent dependencies. Do not
create six empty Android libraries. `feature/camera-ui/` remains reserved and
uncreated; no UI ownership has been transferred to Antigravity for implementation.

## Orthogonal state protocol

CameraState is an aggregate consumed through the pure CameraReducer. The reducer
validates event order and returns state plus effects; it performs no Android access,
processing, media IO or P1 coordinator work.

| Axis | States / responsibility |
| --- | --- |
| PreviewLifecycle | CLOSED, AWAITING_PERMISSION, DISCOVERING, BINDING, ACTIVE, SUSPENDED, ERROR |
| Photo exposure | IDLE, EXPOSING, COMPLETE, FAILED; actual acquisition completion is an independent event |
| Background processing | IDLE, RUNNING, COMPLETE, FAILED; may continue after preview suspension |
| Media saving | IDLE, WRITING, RECOVERABLE, PUBLISHED, FAILED; no gallery success before publication |
| Video | IDLE, STARTING, RECORDING, FINALIZING, FINALIZED, FAILED; independent finalization |
| Recovery | Typed action/error, bounded retry and an independent thermal block |

Open(permission,generation) -> ProbeCompleted(generation) -> PreviewStarted(generation)
drives readiness. Stale bind/probe callbacks are rejected. Interruption advances the
generation and emits INVALIDATE_CAPABILITIES. Camera switching uses a new number;
replacing a live coordinator's nonce is rejected. The P1 Android actor must serialize
events and recheck exact session proof before capture; configuration/lens changes
outside this reducer must also invalidate its generation.

Shutter(id) -> ExposureCompleted(id,processingRequired) -> optional
ProcessingCompleted(id,AppliedProcessing) -> SaveStarted(id) -> MediaPublished or
MediaRetained. Preview can remain ACTIVE throughout exposure, processing and saving.
Exposure completion is neither processing completion nor media publication. The
adapter must observe actual acquisition completion, not a button animation. Mapping
sensor exposure/burst acquisition timing needs physical validation.

CaptureSession exposes this aggregate and an event callback before returning its
terminal outcome. Operation IDs must be unique across coordinator lifetimes;
mismatched callbacks and immediate ID reuse are rejected. Initially allow one
in-flight photo operation. A separate repository tracks retained private media
after that operation terminates. No UI integration is implemented in P0.

Backgrounding cancels unfinished exposure and suspends preview but preserves
already-acquired processing/saving. These jobs still need bounded workers and
process-death-safe storage in P1; reducer state is not durability. Critical thermal
requests cancellation of optional processing and requires measured recovery;
permission changes cannot erase the thermal block. A subsequent camera failure
also preserves cooling-down recovery. Retry is denied until ThermalRecovered;
recovery restores the existing retry allowance without replenishing it. The event
itself is a trusted governor assertion, not a temperature measurement by the reducer.

VideoStartRequested -> VideoStarted -> VideoStopRequested -> VideoFinalized.
New photo/video starts are blocked while the other operation is in flight.
Interruptions emit FINALIZE_VIDEO; RELEASE_CAMERA is deferred until finalization.
Repeated interruptions do not issue duplicate finalization. Camera retries cannot
race it; one automatic retry is permitted before user action is required. The P1
actor must add finalization timeouts/resource cleanup for absent or failed callbacks,
without claiming a successful output. This pure protocol is not a recorder.

## Photo route

1. Resolve selected accessible camera, current permission, profile and output.
2. Probe advertised support and negotiate a baseline Preview + JPEG session;
   successful binding makes that exact tuple VERIFIED. No deadlock: internal
   validation binds the candidate before the pure policy can offer capture.
3. Select baseline unless an implemented per-profile registered recipe, matching
   device/runtime qualification, exact Preview + YUV route and measured allowance
   all exist. P0 has no engine/runtime registry entries; no custom processing is active.
4. Capture metadata and frames off the main thread. On a processing failure use
   the retained anchor/original; never claim enhancement succeeded. A burst route
   must demonstrate single-YUV-frame encoding fallback before it can be qualified.
5. Save through a media repository; publish atomically where the API permits.
   The shutter callback and processing result cannot emit CaptureOutcome.Published.
6. Close all frame/output leases exactly once by ownership. Cancellation must
   close frames, pending descriptors and partially written owned output rows.

RAW is an explicit request and requires verified RAW feature plus exact session.
Never silently convert an unsuccessful RAW request into a JPEG save. P1 does not
implement RAW. In P0 the pure policy is more conservative than platform advertised
capabilities; this is intentional.

## Video route and isolation

Planned CameraX VideoCapture + Recorder drives encoder surfaces directly. Discover
supported SDR quality/FPS for the selected camera and validate Preview + Video
before exposing Record. Prefer 1080p/30 when verified; allow supported lower
quality with a visible selected value. A camera output size alone is insufficient.

Recorder events, muxing/finalization and media writes have a separate executor
and ownership from photo processing. Optional ImageAnalysis is KEEP_ONLY_LATEST
with a strict time budget and always closes ImageProxy; bind it only if the full
combination works. Remove analysis before accepting Record if uncertain. Never
wait for enhancement completion to feed the encoder or record timestamps.

During recording lock lens/mode/session changes and decline still rebinds; P0's
policy enforces this. P1/MVP stop and finalize on background, permission loss,
camera disconnect or critical thermal condition. No background recording or
foreground-service policy is promised. Audio denial is resolved before start;
never silently change audio tracks mid-recording. Handle finalization errors and
recover only decodable owned media. Thermal changes first drop optional analysis;
never reconfigure recording resolution mid-file. Warn then finalize if needed.

## Threading, backpressure and errors

Main thread owns lifecycle binding commands and immutable UI state updates.
A serialized camera-command coordinator prevents bind/capture/close races.
Image callbacks hand off through bounded leases, not unbounded ByteArray copies.
Photo workers have a one-job queue initially; recorder work never shares it.
Media IO uses a separate bounded dispatcher. Neural/GPU contexts respect runtime
thread affinity. A future JNI stage may not retain JNI/Android object references
past lease lifetime. Cancellation propagates without swallowing close/finalize.

| Failure | Recovery policy |
| --- | --- |
| Camera permission denied/revoked | Stop access, clear stale capabilities, explicit rationale/settings state |
| Camera busy/disconnected | Close, one foreground retry after debounce; user retry after failure |
| Session bind error | Invalidate exact tuple; one simpler supported bind, then surface error |
| Processing failure/budget change | Return validated original path, free scratch memory; no automatic retry storm |
| Storage full/write failure | Preserve owned recoverable temporary data; explain retry/export; never report saved |
| Critical thermal/OS camera error | Finalize recorder if running, release resources, remain suspended until safe |
| Process death | Reconcile owned pending media on next start; do not resume camera/recording automatically |

No busy loops or unlimited rebinding. Timeout values are measured in P1 and tied
to state transitions; document chosen deadlines in device reports.

## Permissions, storage, orientation and privacy

P0 requests no runtime permissions because it uses no hardware. P1 adds CAMERA
and declares optional camera features explicitly. Runtime grant is rechecked on
resume and immediately before access. Add RECORD_AUDIO only when implementing
video; request in context, never during initial photography onboarding.

API 29+: insert owned MediaStore row with IS_PENDING, write/close/verify, clear
pending, then report URI. Delete only the failed owned row on unrecoverable failure.
API 23–28: permission-gated WRITE_EXTERNAL_STORAGE with maxSdkVersion 28 for shared
gallery publication; handle denial with app-private temporary capture and explicit
Storage Access Framework export. Do not report a private temp file as gallery
publication. Expose unexportedPrivateMediaCount and warn that private media is lost
on uninstall; cache may also be evicted. Use durable private/no-backup files for
unexported captures. A dismissible export prompt alone is insufficient.
Reading other apps' libraries uses a system picker/appropriate URI
grant; no blanket read permission for the capture MVP. Never use DATA column paths.

Apply sensor orientation/display transform to preview and capture target rotation;
record EXIF or encoded orientation exactly once and validate 0/90/180/270 degrees.
Saved front images do not inherit preview mirroring implicitly. Separate display
rotation/targetRotation updates from actual surface/configuration changes: keep
a valid binding when its configuration is unchanged and invalidate when changed.
Test fold/unfold, resized multi-window and large screens. Do not add an orientation
lock or promise a universal rebind blackout duration (C-08).

The INTERNET permission serves `UpdateCheck` alone, which reads the newest version number from the
project's site once a day unless it is switched off (owner decision, 2026-12-28). No ads, telemetry, accounts, remote model resolution or
photos in logs. Geolocation is absent until a separately consented feature.
P0 disables legacy app backup and declares explicit API 31+ cloud/device-transfer
exclusions for all app storage domains. This does not control a user's separate
gallery/cloud service backing up media they save. Prune owned private temporary
files and reviewed stale pending rows. Explicit diagnostic export is redacted.
Native crash/performance collection in future requires a documented local-first
policy and user consent before any network transmission.

EXIF privacy, recovery and diagnostic sanitization are defined in
MEDIA_AND_PRIVACY_CONTRACT.md. Preserve useful photographic metadata by default;
do not copy opaque HAL metadata into diagnostics or blanket-strip ordinary photos
to solve an export-privacy problem.

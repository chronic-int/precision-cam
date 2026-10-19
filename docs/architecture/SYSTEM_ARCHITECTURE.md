# System architecture

Technical proposal, 2026-10-19. Only the shell, pure contracts and planning policy
exist in P0. All Android camera/media adapters and processing implementations
below are planned. Decisions: ADRs 0001–0005; references: RESEARCH.md.

## Physical modules and direction

`app -> core:contracts -> Kotlin/JDK standard library`. Core tests use JUnit only.
The JVM module emits Java 17 bytecode. It contains no Android, UI, executor,
network or CameraX dependency. P0 packages represent the six logical boundaries:

| Package | Owns | Must not own |
| --- | --- | --- |
| device | Per-camera evidence, stream/session matrix, probing interface | Product UI, processing or brand tiers |
| camera | Capture state/error contracts and pure photo route selection | Encoder lifecycle, neural backend or storage implementation |
| processing | Frame ownership, pixel/color metadata, engine boundary | Camera binding, user permission requests or recorder threads |
| neural | Model/backend qualification interface | Camera discovery, automatic device tier assumptions |
| performance | Incremental workload allowance and conservative burst admission | UI policy or vendor identity |
| video | Recording lifecycle and finalization boundary | Blocking photo enhancement |

App is the composition root and currently displays a clearly labelled foundation
screen. In P1 introduce Android adapters behind core interfaces; split physical
modules at that point if the adapters acquire independent dependencies. Do not
create six empty Android libraries. `feature/camera-ui/` remains reserved and
uncreated; no UI ownership has been transferred to Antigravity for implementation.

## Planned capture state machine

| Current state / event | Next state and required action |
| --- | --- |
| CLOSED / foreground entry | AWAITING_PERMISSION if missing; otherwise DISCOVERING |
| AWAITING_PERMISSION / grant | DISCOVERING; fresh probe, no stale saved permission assumption |
| AWAITING_PERMISSION / denial | Remain with rationale/settings recovery; no repeated prompt loop |
| DISCOVERING / evidence ready | BINDING; validate exact chosen baseline streams |
| BINDING / successful bind and first frame | PREVIEWING; enable capture only when usable |
| BINDING / unsupported combination | Try one simpler supported route, then ERROR with reason |
| PREVIEWING / shutter accepted | CAPTURING; serialize camera commands and reject duplicate pending shutters |
| CAPTURING / frames received | SAVING; processing can continue on bounded worker; baseline first |
| SAVING / publication complete | PREVIEWING; emit Saved URI and enable gallery entry |
| PREVIEWING / start video | RECORDING after recorder start event, not button press |
| RECORDING / stop or lifecycle interruption | FINALIZING; stop recorder, await final event, publish valid media |
| FINALIZING / success or failure handled | PREVIEWING if foreground, else SUSPENDED; release surfaces afterwards |
| Any / permission revoked, camera disconnected, storage error | Structured failure; close leases, bounded recovery as below |
| Any non-recording / background | SUSPENDED; cancel pending capture safely, release camera resources |
| SUSPENDED / foreground | Recheck permission, camera IDs, budgets and bind; never restore a stale recording |

This table is the implementation contract; the enum is not a working reducer.
SAVING is a user operation state; preview may continue if the bound route permits.
P1 permits at most one in-flight capture/write to make ownership and failure
semantics testable. Later queueing requires memory reservation and explicit UI.

## Photo route

1. Resolve selected accessible camera, current permission, profile and output.
2. Probe advertised support and negotiate a baseline Preview + JPEG session;
   successful binding makes that exact tuple VERIFIED. No deadlock: internal
   validation binds the candidate before the pure policy can offer capture.
3. Select baseline unless an implemented, qualified engine, a verified alternate
   Preview + YUV route and a measured burst allowance all exist. P0 has no such
   engine, so production assembly must supply no BurstCandidate.
4. Capture metadata and frames off the main thread. On a processing failure use
   the retained anchor/original; never claim enhancement succeeded. A burst route
   must demonstrate single-YUV-frame encoding fallback before it can be qualified.
5. Save through a media repository; publish atomically where the API permits.
   The shutter callback and processing result cannot emit CaptureOutcome.Saved.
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
publication. Reading other apps' libraries uses a system picker/appropriate URI
grant; no blanket read permission for the capture MVP. Never use DATA column paths.

Apply sensor orientation/display transform to preview and capture target rotation;
record EXIF or encoded orientation exactly once and validate 0/90/180/270 degrees.
Saved front images do not inherit preview mirroring implicitly. Configuration
changes preserve user selection but invalidate surface-bound session evidence.

No INTERNET permission, ads, telemetry, accounts, remote model resolution or
photos in logs. Geolocation is absent until a separately consented feature.
P0 disables legacy app backup and declares explicit API 31+ cloud/device-transfer
exclusions for all app storage domains. This does not control a user's separate
gallery/cloud service backing up media they save. Prune owned private temporary
files and reviewed stale pending rows. Explicit diagnostic export is redacted.
Native crash/performance collection in future requires a documented local-first
policy and user consent before any network transmission.

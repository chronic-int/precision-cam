# P2 mode and Video architecture

Implementation reference: `p1/codex-camera-runtime`. This is experimental engineering,
not production or physical-device qualification. The checkpoint report records exact
executed source and APK identities separately from later documentation commits.

## Scope and contracts

`CameraMode.kt` preserves the canonical13 identities. `ModeCatalog` describes route,
build implementation and capability/session requirements. Only Photo and Video are
implemented in this checkpoint; the library labels the other11 planned in this
build. This does not change their master roadmap or owner-approved release scope.

`ModePolicy` uses the current camera generation and exact live session. Photo requires
Preview+JPEG; Video requires Preview+PRIVATE_ENCODER, SDR/default settings. Entering
Video discovers a new session; it never reuses Photo verification. Video never goes
through `PhotoPolicy.select`. Neither a hardware tier nor a device brand enables it.
`VideoProfile.framesPerSecond` is not populated with an invented FPS. Recorder's
advertised qualities, bound output and actual MP4 track metadata are distinct facts.

`CameraReducer` owns mode transitions, independent photo exposure/processing/saving,
preview lifecycle and recording phases. `PAUSED` remains busy. Mode/camera switching
and still capture are rejected during start, recording, pause and finalization.
Mode/quality changes rebind in a fresh generation. Permission loss, backgrounding,
thermal interruption and camera failure invalidate evidence and request finalization;
release waits for terminal recording work. Old start/pause/resume events cannot
reactivate a finalized or interrupted operation. Preview restoration does not erase
a pending/failed photograph or convert retained media into published media.

## Focused Android ownership

- `CameraCoordinator`: binding, lifecycle, permission/thermal and reducer effects;
  existing JPEG acquisition/publication remains independent.
- `VideoFeatureController`: actual CameraX1.6.2 Recorder, discovered SDR QualitySelector,
  encoder executor, native Start/Status/Pause/Resume/Finalize events, coalesced UI
  updates and separate storage executor. It uses the shared RecordingState/Error/Result
  contracts; it does not pretend to implement the older suspend RecordingSession facade.
- `VideoRepository`: worker-only private originals, separate atomic video journal,
  container/track validation, bounded copy/hash, publication, retained inventory and
  explicit export. Photo journals and original photographs are not migrated.
- `VideoControls`: real Record/Stop/Pause/Resume, elapsed native recording duration,
  mode-specific review and settings. Pending, recording and published are distinct.

No automatic recording on launch, mode selection, foregrounding or permission grant.
Audio is off initially. Only explicit selection requests microphone permission;
only a later Record action starts capture. Denial leaves a clearly labelled silent
choice; a requested audio track cannot silently disappear into a successful result.
UI reports audio requested, not proof of audible speech. No stereo VU/optical-lens/
FPS/stabilization claim is made from unmeasured data. Zoom/focus use the current
bound camera's acknowledged capabilities; these controls do not add a still stream.

## Resource and lifecycle limits

`VideoAdmissionPolicy` independently checks camera/audio permission, exact session,
busy state, disk, managed headroom and thermal category. The current conservative
experimental floor is16MiB managed headroom. Disk reserves32MiB plus capacity for
three clip-sized portions; arithmetic subtracts/divides without overflowing free-
space inputs. Normal limits are256MiB/10minutes; UNKNOWN or MODERATE reduce to
64MiB/60seconds, and SEVERE/CRITICAL deny start. These bounds do not qualify native
encoder peaks or thermal safety. `VideoQualityPolicy.select` prefers FHD, then HD/SD
among actual advertised SDR candidates when thermal information is nominal/light
and managed headroom is at least48MiB. UNKNOWN/MODERATE or lower headroom restricts
selection to HD/SD; SEVERE/CRITICAL or less than16MiB selects none. QHD/UHD need
explicit selection and at least96MiB; high-only advertising never auto-enables one.
These are conservative experimental admission rules, not sustained encoder
qualification. Binding rejection is camera-scoped, with bounded candidate fallback;
actual session configuration and Record admission remain necessary.
Severe thermal escalation also finalizes an existing clip with THERMAL_THROTTLED;
critical uses the global cooldown path. A formerly longer clip is stopped at60s
if information becomes unknown/moderate. A clip already configured for60s keeps
Recorder's native duration-limit finalization. No policy interruption claims a
published clip before validation; a valid interrupted original remains private.

Recording uses a private file with native duration/file-size limits. Bytes do not
enter the32MiB JPEG ByteArray path. Video and optional CPU processing are separate;
no inference runtime or trained model is introduced into the camera APK. Native
stop/finalize and provider operations are not hard-preemptible; an indefinitely
stalled vendor callback cannot truthfully be announced as completed. This remains
a device-validation risk, not a reason to publish an open/incomplete MP4.

STARTING and the recording ID are reserved synchronously before output-preparation
I/O. Stop during preparation prevents a late native start; stale IDs/generations
and inappropriate Pause/Resume callbacks cannot reactivate a recording.
`RecordingTimings` records monotonic request→native Start, Stop→Finalize and
Finalize→validated-storage intervals separately; missing timestamps stay unknown.
Native elapsed recording time remains distinct from wall-clock publication latency.

## Durable media semantics

A preparation journal precedes Recorder output. Finalize closes the producer;
validation checks a video track, sample timestamp, dimensions, duration, rotation,
size and audio presence, then syncs the private original. Track/container validation
is not image quality or a guarantee that every frame decodes; native tests separately
decode a frame from a real recorded MP4.

Normal completion publishes only after validation. Interrupted/failed recordings
remain private, playable only if validation passes. Invalid originals are preserved
and labelled unplayable. An old process's unfinished journal may be reconciled only
after validating a closed original; never acknowledge a live writer. User review
and retry/export are explicit. A crash before MP4 moov finalization may leave no
playable video; preserving bytes cannot reconstruct missing encoder metadata.

On API29+, MediaStore receives a journal-owned pending row in Movies/Precision Cam
Lab (or the normal package's own album). A64KiB stream copies the original, syncs
output, compares source/readback SHA256 and metadata, then commits IS_PENDING=0 and
observes the commit. Only after durable publication acknowledgement may the original
be deleted. Rollback deletes only an observed pending row with an atomic pending
selection; published/unknown rows and the original are preserved. A committed row
whose response was lost can be acknowledged on an explicit retry after validation.

API23–28 lacks pending-row isolation: Video remains private and exposes user-chosen
SAF export rather than claiming a gallery publication. Export verifies copied bytes
and metadata; a failed/unsupported provider retains the original. Private files are
at risk on uninstall. No retained-media deletion or normal-app migration is automatic.

## Build identity and verification

Camera baseline minSdk23 and applicationId com.precisioncam.app remain unchanged.
Testing uses co-installable com.precisioncam.app.lab, version0.2.3-p2-lab-dev/code8.
Normal Debug is0.2.3-p2-dev/code8. Controlled signing requires an approved key and
an explicitly allocated versionCode above8.
The optional CPU module remains min24/com.precisioncam.neurallab, version
0.2.1-cpu-lab-dev/code2. CI debug certificates remain ephemeral; future phone updates
require checking the installed certificate and explicit test-session authorization.
The read-only `tools/apk_install_preflight.py` never installs, clears data or
exports media. UNKNOWN retention or a certificate mismatch blocks an existing update.
The optional trained DnCNN lab is separately packaged as com.precisioncam.denoiselab,
version0.2.3-denoise-lab-dev/code1, minSdk24, with no camera/runtime-model linkage.

The P2 APK policy admits RECORD_AUDIO only for the camera P2 phase; P0/P1 and CPU
permission policies remain restrictive. No network, location, background recording
service, release signing or public artifact distribution was introduced. Private
Lab artifact upload follows native suites and build/Lint/policy gates. Required
native Video cases cannot be skipped and still yield a successful laboratory gate.

The checkpoint report records actual checks, failures, environment repairs and
remaining risks. No older emulator or physical PASS is relabelled as a P2 execution.

API references: [CameraX Video capture](https://developer.android.com/media/camera/camerax/video-capture),
[Recorder](https://developer.android.com/reference/androidx/camera/video/Recorder),
[VideoCapture resolution information](https://developer.android.com/reference/androidx/camera/video/VideoCapture),
[VideoCapabilities](https://developer.android.com/reference/androidx/camera/video/VideoCapabilities).

## P2.2 / P2.3 reference

See the [Compose/hardening report](../coordination/P2_2_COMPOSE_IMPLEMENTATION_REPORT.md)
and [advanced foundations](../coordination/P2_3_ADVANCED_MODES_REPORT.md) for exact
source and evidence. The premium UI changes presentation without creating session
evidence. OEM advertising, bounded Pro proposals and an isolated trained CPU chart
experiment do not implement additional executable camera modes.

## P2.4-A stabilization contracts

A playable header alone does not close a native writer. Retained review, publication
and export require a finalized journal entry and container validation. Normal
completion reuses only the private measurement obtained within that same worker
operation; explicit recovery inspects again. Both source and destination SHA-256
passes, destination track/container checks, pending-row observation and durable
journal acknowledgement remain mandatory.

SAF export accepts a content document URI and rejects the application's own retained
provider before opening a sink. Construct the typed publication result before any
write/acknowledgement/cleanup that might consume the private original. The output
descriptor is flushed/synced, copied bytes and metadata verified, then the journal
is acknowledged; only then can the original be removed. A failed export is not a
Gallery save. Test document-provider fixtures live in the instrumentation APK only.

`VideoStorageProfile` measures fixed monotonic repository stages. `RecordingTimings`
separates storage queue, repository completion, retained inventory, main delivery,
durable acknowledgement and saved Compose composition. Composition and
`FrameDelivery` callback/CPU/dispatch-lag observations are proxies, not displayed
frame measurements. Optional exported diagnostics include fixed enums, durations
and counts, never device IDs, URIs, paths, media contents or absolute clocks.

An explicitly recoverable CameraX opening error may wait only while BINDING under
the existing12s deadline. Critical errors still fail; stream-configuration errors
use the existing camera-scoped bounded quality fallback. The reproduced critical
bind error in the API29 virtual-camera fixture remains OPEN. No automatic retry
may convert that diagnostic into verified session evidence.

The separately approved historical Camera Lab identity also includes
`com.precisioncam.app.lab.p23` (code8), with its own album/provider/sandbox. Future
signing and version allocation remain an [owner decision](EXPERIMENTAL_SIGNING_DECISION.md).
See the [source-bound engineering report](../coordination/P2_4_STABILITY_ENGINEERING_REPORT.md)
for executed checks, unresolved failures and the separate physical test plan.

# P1 Android runtime contract

Owner-authorized internal Photo alpha, based on approved P0
5030c2648eedda8e81121e0ebd9c9cfcb7878990. This describes implementation, not
physical-device acceptance. P0 reports/ledger remain historical evidence. Core's
existing 0.2 capability schema is retained; new Android observations are never
restored from reports, imports, preferences or journals.

## Source boundaries

| Source | Responsibility |
| --- | --- |
| app/.../camera/AndroidCapabilityProbe.kt | Actual Camera2 IDs, facing/logical membership, individual output sizes and advertised controls |
| app/.../camera/CameraCoordinator.kt | CaptureSession implementation; serialized commands/reducer effects; CameraX binding, preview, JPEG and controls |
| app/.../camera/ThermalMonitor.kt | Actual OS thermal status, persisted critical latch and observed baseline recovery |
| app/.../media/PhotoRepository.kt | Private journal/original, sanitized JPEG, MediaStore, legacy gallery, SAF and recovery |
| app/.../MainActivity.kt and ui/ | Permission/SAF/explicit sharing launchers and modular Obsidian Compose UI; see P1_PREMIUM_UI_IMPLEMENTATION.md |
| core/.../camera/RuntimeSafety.kt | Pure permission, binding-observation and thermal-recovery rules |
| core/.../media/PhotoPublication.kt | Storage API policy and publication ordering/fault semantics |

There is no core:cameraruntime module. Android adapters live in app; core:contracts
stays Android-free. CameraX core/camera2/lifecycle/view 1.6.2 and ExifInterface
1.4.2 are used. No extension, video recorder or neural engine is registered.

## Evidence and binding

Every coordinator has a fresh process nonce. Every open, camera switch, failed
bind, permission loss, background/surface interruption invalidates evidence before
releasing owned use cases. Delayed callbacks must match the current camera and
generation. Hardware level is diagnostic; branding is never read for decisions.
Camera2 physical membership is not verified routing or optical access.

Camera2 reads establish DEVICE_OBSERVATION with ADVERTISED/UNSUPPORTED individual
features. They do not verify combined sessions. Preview and JPEG use a preferred
4:3 resolution strategy (preview target 1280x960; still target selected from normal
advertised ordinary outputs up to 12.9 MP by JpegCapturePolicy, supported fallback negotiated
by CameraX). The former 1920x1440 still target is historical. Readiness requires all
of: current Camera2 session configured callback,
actual Preview surface size, ImageCapture negotiated size, and STREAMING observed
on a COMPATIBLE/FIT_CENTER PreviewView. Only that exact two-output SDR baseline
combination becomes VERIFIED. The configured combination does not prove an
individual exposure, image quality, optical route or another generation.

Additional internal CameraX implementation surfaces are not exposed as qualified
YUV/RAW/analysis pipelines. P1 registers no optional engine recipes. The UI uses
PhotoPolicy.select for NATURAL JPEG only. No RAW request is converted to JPEG;
the adapter rejects requests outside this baseline.

## Lifecycle, safety and controls

Main-thread commands, immutable UI snapshots and CameraReducer transitions
separate preview lifecycle, exposure, processing, saving and publication. CameraX
binds to the Activity lifecycle. Foreground/permission are rechecked at opening,
callback handling and shutter. Backgrounding invalidates/release camera; already
acquired bytes finish on a serial process-lifetime media worker. A ViewModel
survives configuration recreation, but surfaces and binding evidence do not.
Process death starts a new nonce and reconciles only durable media journals.

Provider/bind readiness has a 12-second limit; exposure 15 seconds. Automatic
camera retry is bounded to one per attempt; subsequent retries require the
visible user action. Control futures have a four-second UI timeout and late
results require a current generation. A control failure grants no new evidence.
CameraX's own availability monitoring/recovery is also subject to these guards.

Zoom range/readback plus an acknowledged neutral command qualifies software zoom;
EV uses the observed range/rational step and acknowledged index; metering uses
isFocusMeteringSupported and a completed live command. Autofocus-reported success,
failure and AE-only completion are distinct; none is measured sharpness or persistent
AF/AE lock. Exact-frame AF/AE/ISO/exposure observations remain separate from capability
evidence. Flash presence plus acknowledged torch OFF permits the
explicit ON/OFF capture setting; successful flash firing/illumination per exposure
is not claimed. Controls without qualifying observations stay hidden. There is
no promise of optical zoom, manual ISO/shutter or fixed-focus AF.

OS critical/emergency/shutdown status closes the camera and persists the block.
Recovery needs 30 seconds of continuous foreground NOMINAL samples, gaps no
greater than five seconds. Warm/unknown status, backgrounding or clock anomalies
reset that observation interval. Unknown thermal information permits baseline
JPEG under existing policy; it never qualifies advanced work. API 23-28 has no
thermal status API and remains UNKNOWN. This baseline recovery interval is a
conservative policy, not measured phone cooling or qualified workload safety.
No battery-temperature heuristic or synthetic diagnostic grants live evidence.

One JPEG copy is admitted process-wide, at most 32 MiB and at most one third of
currently available heap. ImageProxy is closed on every callback branch. This is
a bounded payload check, not a device throughput benchmark. CameraX buffers and
OEM processing still require measured low-memory testing. Severe OOM/process
termination can lose an exposure before its private write is durable.

## Media, privacy and recovery

The serialized repository first journals expected byte count/SHA-256, then fsyncs
an atomic private original. It independently builds a derived JPEG, sets EXIF
orientation from CameraX rotation metadata, removes known GPS/owner/serial/unique
image tags, and checks decode, photographic metadata and encoded JPEG payload
preservation. No production bitmap recompression is performed. Exposure,
ISO, aperture, focal length, timestamp, color and MakerNote are not stripped by
default. The unsanitized original remains private and is never granted by
FileProvider. Both copies are excluded from backup/transfer. Private integrity
digests and media locations are not exported as diagnostic data. Opaque vendor
MakerNotes may contain private fields; stronger scrubbing requires a separately
reviewed metadata policy. No diagnostic exporter or network client is added.

API 29+ creates an owned IS_PENDING=1 row, journals its URI, writes/fsyncs and
verifies identical bytes/decodability, closes it, clears pending and confirms the
row is published with nonzero size. Only then is PublishedMedia returned. Failed
or uncertain writes retain the private original. Restart reconciles only rows
from this app's journal; deletion rechecks pending before acting. A crash between
insert and URI journalling can leave an orphan pending row for platform cleanup;
it does not justify scanning/deleting unrelated gallery media.

API 23-28 without both WRITE and READ permission retains privately. The visible
Save to gallery action requests both bounded legacy permissions, then writes an owned hidden temporary
file, verifies/renames it and waits up to 15 seconds for confirmed MediaScanner
registration. Those OS versions cannot provide MediaStore pending isolation;
temporary/remnant visibility and scanner delays remain compatibility risks. The
private copy stays until publication is confirmed. No broad storage/read permission
is requested on modern Android.
The READ permission is already implied by the manifest's bounded WRITE declaration;
it is not separately added to XML. Android 8+ grants individual requested permissions,
so the application never assumes that granting WRITE also grants URI readback.
StoragePolicy.destination(sdk, legacyWriteGranted, legacyReadGranted = false) requires
both for legacy publication; omission or partial grants retain privately. See the
official [Android 8 permission changes](https://developer.android.com/about/versions/oreo/android-8.0-changes#rmp).

SAF uses CreateDocument, an explicit document URI, requested persistable access,
closed/durable output and byte/decode verification. Remote document providers can
have weaker durability guarantees; app-private bytes are retained on failure.
Provider I/O has no guaranteed platform cancellation deadline. A hung provider can
hold the serialized save queue; it must not be presented as success. Reconcile
only promotes an interrupted original whose full length and digest match, never
a merely decodable prefix. Media can still be lost by uninstall/data clearing;
the persistent count/panel explicitly warns users to export.

No permission for microphone, location, INTERNET or modern read-media is added in P1. Since 0.7.0 INTERNET serves
the daily version check (`UpdateCheck`) alone.
An unused Media3 transitive ACCESS_NETWORK_STATE declaration is explicitly removed.
Android implies READ_EXTERNAL_STORAGE from legacy WRITE through API 28; it is not
declared separately, and APK policy checks require that exact bounded implication.
FileProvider grants only sanitized captures, never journals or original files.
Names use UTC timestamps and opaque random tokens, never camera/device IDs.

## UI and validation boundaries

The native UI adopts Antigravity's dark/sage/amber tokens, visible Natural JPEG,
accessible shutter/switch/review, separate acquired/saving/published notices,
permission/settings/cooling/errors and persistent retained count. FIT_CENTER
preserves the negotiated sensor framing. Landscape uses a side control rail;
portrait has an always accessible shutter with scrolling optional controls.
Display rotation updates both use cases. Foldables, large text, TalkBack and
all saved rotations still need physical/UX acceptance; no fold posture adapter
or precision level/grid is implemented. Unsupported modes are not fake buttons.

Pure JVM tests cannot establish Android operation. Android storage tests use
explicit synthetic fixtures and establish only repository behavior. CameraRuntimeTest
executes real CameraX APIs against the available test sensor, verifies current
binding evidence, JPEG publication, preview continuity, switch and lifecycle.
An emulator's emulated sensor is not a physical camera or ISP quality test.
The optional CI permission test exercises native denial, grant, revocation and
permanent-denial settings without recording pixels or private device identifiers.
See the implementation report for the actual PASS/FAIL/BLOCKED/NOT RUN evidence.

Official references: [CameraX ImageCapture callbacks](https://developer.android.com/reference/androidx/camera/core/ImageCapture.OnImageCapturedCallback),
[PreviewView stream state](https://developer.android.com/reference/androidx/camera/view/PreviewView.StreamState),
[shared media and pending publication](https://developer.android.com/training/data-storage/shared/media),
[ExifInterface](https://developer.android.com/reference/androidx/exifinterface/media/ExifInterface),
[instrumented testing](https://developer.android.com/training/testing/instrumented-tests),
[emulator acceleration](https://developer.android.com/studio/run/emulator-acceleration).

# Precision Engine contract

Version 0.2, 2026-10-19. Interfaces and qualification/admission policies exist; no engine,
native stage, model or benchmark exists. This contract is for future implementation.

## Boundary and stage graph

Photo path: capture -> frame validation -> anchor/motion assessment -> alignment
-> motion rejection -> fusion/HDR -> denoise -> color/tone -> optional qualified
segmentation or reconstruction -> encode -> metadata -> publish. Each stage is
optional and versioned. Only a full, validated route can be advertised. A one-frame
fallback is required before a multi-frame route can be qualified.

Video uses an independent real-time graph and deadlines; it never calls this
blocking photo interface from encoder delivery. Future real-time effects need a
separate interface, bounded frame latency, drop strategy and tested codec surface
integration. A photo-stage implementation is not automatically a video stage.

## Inputs, ownership and metadata

FrameLease exposes dimensions, pixel format, CaptureMetadata and strided planes.
Frames must represent one camera/physical route and compatible exposure/color
calibration; reject mismatched dimensions, lens, timestamps or unavailable required
metadata. Sensors and elapsed clock use documented timebases; timestamps from
unrelated clock domains cannot be compared without calibration.

Caller transfers all input leases on process entry. Engine must close all inputs
except a lease explicitly transferred to the returned outcome. Completed owns an
independent output; UseOriginal may transfer the selected anchor unchanged. The
caller closes returned leases. Throw/cancel closes every input and scratch buffer;
close must be idempotent. No stage retains plane references after close. Android
adapter wraps ImageProxy/Image and releases them promptly, copying only under a
reserved memory budget when processing must outlive the camera buffer queue.

Minimum metadata: camera ID, sensor timestamp, exposure, ISO, rotation and color
encoding. Null exposure/ISO means unknown, never zero exposure or automatic default.
RAW processing additionally requires matching CaptureResult, sensor calibration,
black/white levels, CFA pattern, crop/active array, color transforms/illuminants,
lens shading as applicable and DNG writer compatibility. These Android-specific
records must extend the adapter envelope before a RAW engine is admitted; the
minimal P0 metadata data class is deliberately insufficient for RAW development.

## Formats and color interpretation

| Format | Interpretation and obligations |
| --- | --- |
| YUV_420_888 | Three logical planes, arbitrary row/pixel stride and crop; never assume packed NV21/I420. Carry actual range/matrix/transfer from adapter or verified conversion |
| RAW_SENSOR | Sensor-native Bayer values and calibration, not display RGB; only a matched capture result can produce a truthful DNG |
| LINEAR_RGB_F16 | Defined linear sRGB working space and white point; finite values, explicit gamut/clipping; document any wider-gamut extension |
| SRGB_RGBA_8888 | Display/encoding boundary with explicit transfer and alpha convention; do not fuse gamma-encoded values as linear light |
| JPEG (capture/output) | Baseline encoded original or final sRGB output; orientation and ICC/EXIF coherent, no repeated lossy encode |

UNKNOWN color encoding disables color-sensitive enhancement. BT.601/BT.709 limited
are explicit examples, not the default for Android YUV. Extend the enum with
full-range/wide-gamut encodings only with corresponding converters and tests.
Keep preview's display transform separate from processing's sensor/crop coordinates.
HDR display/Ultra HDR and HDR video are later contracts, not implied by HDR fusion.

## Computational budgets and extension points

RecipeSpec is the admission descriptor: exact input session, profile, implementation
ID/version, parameters version, frame/memory/time cost, quality rank and optional
model hash. RecipeQualification retains the exact tested descriptor, camera ID,
runtime/driver/backend tuple, provenance, correctness, baseline-encoding fallback
and measured thermal coverage. Coverage is defensively copied. Changing a recipe
cannot reuse qualification for its old descriptor. A diagnostic/synthetic report
is never an engine qualification; these are trusted probe/registry assertions.

ProcessingRuntime must reflect actual installed factories and locally validated
model assets. P0 has no factories, recipes or models. PhotoDecision is a plan;
AppliedProcessing describes what actually completed. Natural remains baseline;
unqualified Adaptive/Maximum explicitly fall back. Maximum needs distinct execution
parameters/frame count and separately justified quality ranking, not a renamed
Adaptive plan. Performance estimates alone cannot distinguish profiles.

WorkloadBudget supplies incremental memory, maximum frames, processing deadline,
thermal state and recording activity. A candidate is produced only by an implemented
and qualified engine for the exact input size, model, backend, recipe and device
software tuple. Its peak-memory estimate includes all live planes, native/GPU
allocations, scratch and output. No fitting a burst by counting only compressed
JPEG bytes. As an illustration, 12 MP YUV 4:2:0 is roughly 18 MB before stride and
scratch; four frames plus floating-point working buffers can exceed that greatly.
This arithmetic example is not a device measurement or a fixed allocation rule.

Governor reserves allowance before capture, observes budget changes and can cancel
optional stages. An allowance is not permission to hold camera buffers indefinitely.
Use bounded buffers; do not retry OOM with the same recipe. Decline enhanced work
when thermal is unknown/severe or recording is active. LIGHT/MODERATE require
coverage for this exact recipe/device/runtime; try a separately measured reduced
workload inside a reduced live allowance. No universal safe frame-count reduction
or measured thermal qualification exists in P0. At critical thermal return
control to camera coordinator for shutdown. Recovery/hysteresis belongs to the
Android governor; require sustained safe readings before re-enabling optional work.

Future stages implement a versioned descriptor: accepted formats/color/metadata,
maximum shape/frame count, estimated peak memory/deadline, cancellation behavior,
required native/runtime backend, calibration/quality test references and fallback.
No JNI or LiteRT dependency is required by core. Each native optimization needs
a benchmark against the simpler implementation and equivalent image output.

## Reproducibility, truthfulness and failures

ProcessingRecipe carries stable ID/version and optional model hash. A reproducible
local record also includes ordered input timestamps/hashes (private test corpus
only), settings, calibration version, backend/driver/runtime, stage versions,
random seeds where relevant, actual timings, peak memory and fallback reason.
Compare accelerated output to a reference with a declared numeric tolerance;
do not promise cross-device bit identity. Keep reproducible test inputs outside
public commits unless their license and privacy status permit publication.

No generative synthesis of missing scene content, replacement faces, invented
text or fabricated texture. Neural super-resolution is research until controlled
tests show useful reconstruction and acceptable artifacts; any invented-looking
detail rejects the candidate. Motion/disocclusion uses the anchor rather than
hallucinating. OEM extension internals may be opaque: identify the source and do
not claim captured-only reconstruction without evidence.

On low alignment confidence, moving subjects, unsupported color/calibration,
deadline/budget changes, delegate failure or failed output checks, return a valid
original with reason. Never mark processing complete with an empty frame. A saved
RAW stays a sensor original; enhanced JPEG is a separate labelled derivative.
Optional original preservation must explain storage cost and retention to the user.

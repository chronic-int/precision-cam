# ADR HR-01 — Ordinary JPEG and optional high-resolution routes

Date: 2026-10-20. Status: ordinary policy implemented; high-resolution execution **NOT IMPLEMENTED**.
Baseline: `61662908d8e437bc628d57d51885856229a3f1fb`, branch `p1/codex-camera-runtime`.
Final implementation commits and executable evidence: [P1.10 report](../coordination/P1_10_RESOLUTION_PERFORMANCE_REPORT.md).
This ADR precedes any high-resolution Camera2 adapter. No such adapter is introduced here.

## Separate facts from availability

`JpegCapturePolicy.MAX_PIXELS` is now **12,900,000**, an immediate ordinary exploration
bound, not a permanent product maximum. Only advertised dimensions are requested;
4:3 is preferred, then the largest bounded alternative. 4096×3072 fits; 4160×3120
does not. No upsampling or megapixel badge is generated. CameraX still negotiates
the actual Preview/JPEG pair, which must receive fresh exact-generation evidence.

`AndroidCapabilityProbe` records `JpegResolutionInventory`: normal JPEG sizes, slow
high-resolution sizes and, at API >=31, maximum-sensor-map JPEG sizes and the UHR
capability declaration. Lists are immutable and bound to a camera/generation.
`null` means not available/not supported; an empty queried list remains empty.
No list constitutes a verified session. Requested, negotiated, acquired and saved
dimensions are independent fields in `CaptureMeasurements`, never substituted for
one another. Opt-in diagnostics export dimensions, not camera IDs or process tokens.

| Discovery source | Meaning / execution consequence |
| --- | --- |
| Normal `SCALER_STREAM_CONFIGURATION_MAP.getOutputSizes(JPEG)` | Current ordinary CameraX candidates, filtered to 12.9 MP |
| `getHighResolutionOutputSizes(JPEG)` on that map | Additional slower outputs; a null list can mean no BURST_CAPTURE support. This is not a universal sensor maximum |
| CameraX `PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE` | Can consider the preceding two lists; it does not select maximum-resolution sensor-mode outputs |
| API 31+ `SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION` | Separate advertised configurations; requires explicit maximum pixel-mode execution and compatible surfaces |
| OEM camera UI / sensor marketing | May rely on private pipelines or unavailable modes. A 48/50/64/108/200 MP label proves none of the above |
| Configured session and acquired JPEG | Only live adapter callbacks plus actual output dimensions can establish execution evidence |

Sources: [CameraX ResolutionSelector](https://developer.android.com/reference/androidx/camera/core/resolutionselector/ResolutionSelector),
[StreamConfigurationMap](https://developer.android.com/reference/android/hardware/camera2/params/StreamConfigurationMap#getHighResolutionOutputSizes(int)),
[sensor pixel-mode request](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest#SENSOR_PIXEL_MODE).

## CameraX versus Camera2 decision

| Option | Feasibility | Cost / decision |
| --- | --- | --- |
| Keep ordinary CameraX Preview + ImageCapture | Existing lifecycle, controls, JPEG metadata and publication path | **Selected baseline**; explicit normal-resolution selector, 32 MiB payload limit unchanged |
| Optional CameraX slow high-resolution mode | Small API change, but new sizes can stall preview and need complete per-device measurements | Candidate experiment after device access; new generation/session proof, no automatic fallback label |
| Optional Camera2 maximum-resolution adapter | Can request `SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION` with matching configurations where exposed | **Deferred**. Must own camera/surfaces/requests/outputs/cancellation; cannot reuse CameraX's evidence or assume interop changes the sensor mode safely |

Camera2 must be a mutually exclusive adapter behind the existing capture/reducer
contracts. Unbind only our CameraX use cases, invalidate evidence, close camera and
outputs, then open a fresh generation. Return to baseline through another fresh
bind. An interruption of preview during route switching must be represented and
reviewed in UX, not concealed as continuous preview. Do not run two owners against
the same camera or borrow a logical zoom ratio as physical-lens access.

`SessionSettings.sensorMode` already distinguishes DEFAULT/MAXIMUM_RESOLUTION.
Maximum-mode proof must include the actual mode, camera ID, process nonce,
generation and every stream's dimensions/format/role. A verified Preview/JPEG pair
does not prove JPEG+YUV, a higher resolution or another camera. `BindingObservation`
currently qualifies only the ordinary two-output JPEG route; it does not qualify
the proposed routes. Imported diagnostics cannot create live evidence.

## Admission, cancellation and failure design

The ordinary managed JPEG path uses one permit and `JpegAdmission`: 4 bytes minimum,
at most **32 MiB**, at most one third of currently available managed heap. Resolution
does not override this independent check. Arithmetic uses Long and division;
neither multiplying pixels in Int nor overflowed memory sums can admit a capture.

For a larger route, require measured native/managed/GPU buffers, encoder demand,
frame count, thermal coverage, available storage, acquisition and processing
deadlines, cancellation and reliable baseline fallback. Unknown costs deny that
route. A file output avoids our full managed byte array but does **not** eliminate
HAL/ImageReader/encoder native buffers; 200 MP RGBA alone is 800 MB before other
allocations. No API or code in this increment claims those buffers are affordable.

Proposed typed outcomes (design, not exported implemented APIs): unavailable API,
output not advertised, exact session unverified, route unimplemented, memory/disk
budget, thermal unknown/unqualified, acquisition timeout, processing deadline,
cancelled, encoding/EXIF/publication failure. RAW stays RAW or unavailable; it never
becomes JPEG through a fallback. Do not expose a mode until its route is qualified.

## File-first large JPEG investigation

The current `PhotoRepository.save(ByteArray)` and schema-1 journal remain intact.
Do not pass a 100 MB payload through it or raise its limit. A future file-first port
needs a versioned journal migration and a bounded source-to-private-file copy:

1. Reserve disk quota for original, derived, temporary EXIF output and publication.
   Use checked subtraction/division for worst-case copies; no optimistic JPEG size.
2. Stream to a journal-owned AtomicFile, with a fixed buffer, incremental length and
   SHA-256. Commit only after the complete source, fsync and expected-length/hash
   checks. A decodable prefix never becomes a complete original.
3. Preserve that original while creating/sanitizing a derived file. Reuse the
   streaming coded-payload comparison, bounded decode validation and EXIF privacy
   policy. Orientation comes from the actual acquisition, not guessed dimensions.
4. Publish through the existing pending-row/verification/commit semantics. A
   failure retains the durable original; API 23–28 external temporary-media risks
   remain explicit. SAF is an explicit recovery action, never an automatic export.
5. Check cancellation/deadlines between bounded steps. A native camera/encoder
   operation needs a tested abort/close watchdog; coroutine cancellation alone is
   insufficient. Recover only journal-owned files/rows after restart; preserve
   incomplete ownership records until safe cleanup is possible.

This port is **designed, not implemented or benchmarked**. Deadline values and disk
quotas require device-specific measurements. There is no new maximum-mode UI,
physical high-resolution result or 200 MP capture claim. All 13 planned modes and
release assignments remain unchanged. Physical high-resolution testing: **NOT RUN**.

## P1.12 implemented discovery/admission and file ingress

The preceding unimplemented-port status is historical P1.10/11. P1.12 implements
`HighResolutionPolicy` and `BoundedTransfer` in core, plus laboratory-only
`PhotoRepository.importLabJpeg`. No CameraX file acquisition adapter is implemented.
There is no active high-resolution capture switch. Internal UI reports catalog
sources and typed blockers; it cannot turn advertised dimensions into live evidence.

Candidate selection uses current-generation normal/slow Camera2 JPEG sizes strictly
above 12.9MP, prefers 4:3 and the smallest eligible probe. Maximum-sensor maps stay
separate. Admission requires exact current Preview+JPEG session evidence, default
sensor settings, a matching physically measured route/resource qualification,
known covered thermal conditions, bounded memory/disk and deadline, permission,
no recording and no cancellation. No live caller supplies those missing proofs.
Unknown thermal/performance and absent adapter deny admission; Natural stays independent.

The file ingress is gated to an actual .lab application context and a worker. It
streams at most128MiB with one64KiB buffer, exact expected length/hash, disk reserve,
AtomicFile original/fsync and cooperative checkpoints. Caller source must remain
until durable acknowledgement. New streamed records use schema2 only in the lab;
existing Natural schema1 is not migrated. Schema2 recovery requires complete
length/hash and JPEG boundaries. Truncated/cancelled data never becomes complete.
Derived EXIF processing, coded-JPEG comparison, journal-owned pending rows and
verified publication reuse existing safety contracts. API23-28 Lab ingress retains
privately; its experimental publication is blocked there. Never request media from
the normal app or migrate retained photos between package identities.

A native test streams an explicitly synthetic 8x8 JPEG with >32MiB APP metadata,
restarts, checks orientation/coded-payload integrity and publishes its own fixture.
This proves bounded ingress/recovery for that fixture, not native encoder memory,
a real high-resolution sensor capture or photographic quality. EXIF/provider native
operations still need device peak-memory and cancellation qualification. The ordinary
32MiB ByteArray gate is unchanged. High-resolution capture remains NOT IMPLEMENTED
and physically NOT RUN. The 128MiB file cap is not a sensor-resolution promise.

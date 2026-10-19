# Capability and fallback contract

Schema v0.1, 2026-10-19. Code: `core/contracts/.../device/Capabilities.kt` and
`camera/PhotoPolicy.kt`. Reports below are synthetic examples, not device tests.

## Evidence, identity and validity

Each CameraManager-accessible ID has an independent immutable CameraCapabilities
report: facing, hardware level, physical IDs, per-feature evidence, exact still
session combinations and video profiles. ID strings are opaque and session-local;
never assume 0 is rear, 1 is front or physical IDs are independently openable.
Record physical membership on API 28+, then verify exposure/control through the
chosen logical/physical route. A marketing lens name is not runtime evidence.

Support has four values:

| Value | Meaning | UI consequence |
| --- | --- | --- |
| UNKNOWN | Not queried, absent key, stale result, probe failed, permission unavailable | Not available; no negative hardware claim |
| UNSUPPORTED | API reports absence, or exact combination fails with reproducible reason | Hide mode or show clear unavailability explanation |
| ADVERTISED | Characteristics/CameraX/encoder query says possible | Eligible for internal validation only |
| VERIFIED | Exact configuration/feature exercise succeeded in this binding generation | Eligible if implementation exists, budget permits and current permission holds |

VERIFIED is operational evidence, not image-quality certification. Camera2 hardware
levels describe platform guarantees but do not replace checks. A missing key stays
unknown. Successful JPEG alone cannot verify JPEG+RAW or Video+Analysis. Never
union support across cameras. Evidence source is a concise local probe/reference,
not an identifier or image payload. The Android adapter must attach generation,
OS/build, configuration and probe version in its report envelope, since P0's
minimal Kotlin model is not a durable serialized report format.

Invalidate operational evidence after permission loss, camera disconnect,
lifecycle surface recreation, camera switch, OS/app/driver change or bind error.
Re-query advertised facts on app/OS updates; recreate session evidence every bind.
Serialize coordinator actions so permission/budget cannot change unnoticed between
planning and execution; recheck volatile facts before shutter/record start.

## Probe matrix and feature gates

| Domain | Read/query | Required operational check |
| --- | --- | --- |
| Camera access | CameraManager.cameraIdList, CameraX selectors, lens facing | Permission grant, open/bind; gracefully handle empty list/busy/security failures |
| Formats/sizes | StreamConfigurationMap for JPEG, YUV_420_888, RAW_SENSOR and PRIVATE preview | Exact simultaneous outputs at selected sizes; bind/session query where supported plus actual bind |
| RAW | REQUEST_AVAILABLE_CAPABILITIES_RAW, sizes, raw metadata/result | Matched sensor result + RAW frame, DNG creation and decode; no assumption of manual exposure |
| Manual exposure | MANUAL_SENSOR, available request/result keys, ISO/exposure/frame-duration ranges | Apply within ranges; confirm capture result, 3A interaction and active lens |
| Focus | AF modes, minimum focus distance, request/result support | Fixed-focus is a valid result; confirm manual range and focus behavior |
| Flash/AE/AWB | Per-camera flash, AE modes, compensation range/step, locks, AWB support | Effective result under chosen capture/extension session |
| Stabilization | Optical/video stabilization modes and CameraX combination support | Verify active mode, crop/FOV, resolution/FPS/dynamic-range restrictions |
| High speed | Constrained high-speed capability, size/FPS pairs | Supported high-speed session plus encoder and output playback rate |
| Video | Recorder capabilities, encoder/profile constraints, dynamic range | Exact preview+record configuration; finalize and decode clip with timestamps/audio |
| Extensions | ExtensionsManager per-camera/per-mode availability | Supported extension use cases; successful extension session; latency/cancellation; disable on error |
| Logical/physical lenses | Logical multi-camera and physical IDs; focal lengths, zoom/focus ranges | Actual route accessibility and switch behavior; no forced private OEM access |
| High resolution | Exposed output sizes and maximum-resolution sensor-mode map where available | Correct sensor pixel mode and allowed streams; measure latency/memory |
| Compute | Runtime backend enumeration, model operators, driver/runtime tuple | Compile, reference-output correctness, latency/peak-memory/energy qualification |

Additional Android-specific ranges, calibration and request keys belong in versioned
adapter records before the relevant feature is implemented. P0's core model does
not pretend to enumerate the entire Camera2 API. VideoProfile records size, FPS,
MIME, dynamic range, stabilization and evidence as one tuple, not independent flags.

## Admission and fallback rules

Permission denial wins before every route. CRITICAL thermal blocks camera work.
When recording, still selection is unavailable: simultaneous capture is not
qualified and rebinding would risk the recording. A verified two-stream baseline
is mandatory; adding a third stream changes the session and must be revalidated.

| Requested behavior | Admission | Fallback |
| --- | --- | --- |
| Natural JPEG | Verified Preview + JPEG | Unavailable if none; never claim capture works |
| Adaptive/Maximum JPEG | Baseline exists, qualified engine candidate, verified Preview + YUV, nominal thermal, memory/frame/time allowance | Baseline JPEG with ENGINE_NOT_VALIDATED, YUV_SESSION_NOT_VERIFIED or BUDGET_LIMIT |
| RAW/DNG | Verified RAW feature and Preview + RAW session | Explicit OUTPUT_NOT_VERIFIED; never JPEG substitution |
| Video | Implemented recorder and verified VideoProfile/session tuple | User-visible supported lower quality; Photo remains separate |
| OEM extension | Implemented path plus verified selected extension/session | Plain Photo only with explicit mode change/explanation |

Maximum Quality cannot override critical/unknown thermal, memory, recording or
missing evidence. On API <29 the standard thermal status API is unavailable;
UNKNOWN admits baseline only until a documented device qualification supplies
another trustworthy bounded strategy. No phone model gets a permanent exemption.

Adaptive and Maximum Quality share the same admission constraints in P0. A future
qualified recipe selector may propose different candidates for the two preferences;
the present policy does not implement two distinct image-processing algorithms.

Processing memory is an incremental allowance after camera/encoder/OS reserves.
One qualified burst supplies measured peak bytes per frame including attributable
scratch buffers and estimated p95 time. Compare bytes through division to avoid
overflow. Shared fixed overhead must be included conservatively in this estimate
or deducted before admission. Update allowance on memory pressure. P0 policy uses
no invented default RAM size, benchmark or engine availability.

## Synthetic example reports

These are test fixtures for schema communication; they are not measurements.

```json
{
  "schema": "0.1-synthetic", "bindingGeneration": 1,
  "cameraId": "fixture-rear", "facing": "BACK", "hardwareLevel": "LIMITED",
  "physicalCameraIds": [],
  "features": {"RAW": {"support": "UNSUPPORTED", "source": "synthetic fixture"}},
  "sessions": [{"streams": ["PRIVATE_PREVIEW:1280x720", "JPEG:1920x1080"],
    "support": "VERIFIED", "source": "synthetic bind fixture"}],
  "videoProfiles": [], "selectedRoute": "BASELINE_JPEG",
  "fallback": "ENGINE_NOT_VALIDATED"
}
```

```json
{
  "schema": "0.1-synthetic", "bindingGeneration": 1,
  "cameraId": "fixture-front", "facing": "FRONT", "hardwareLevel": "FULL",
  "physicalCameraIds": [], "features": {}, "sessions": [], "videoProfiles": [],
  "requestedOutput": "RAW_DNG", "decision": "OUTPUT_NOT_VERIFIED"
}
```

The FULL label in the second fixture enables nothing by itself. A future export
must include app/probe versions, OS/API, anonymized device class, selected tuple,
support source, bind result and fallback reason. Keep no serial, account, unique
advertising ID, location, image bytes or personal filenames. No automatic upload;
the user reviews and initiates any export. Avoid persisting full build fingerprints
in public reports; use a redacted software/driver version sufficient to reproduce.

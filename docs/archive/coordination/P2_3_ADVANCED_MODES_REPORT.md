# P2.3 — Advanced discovery and isolated trained processing

21 October 2026. Branch `p1/codex-camera-runtime`.
Exact tested source: **`1a2f4bff47bc9481afb4f0f9c7f1078ed0c678bb`**. Photo and Video remain the only executable
camera modes. No OEM extension, Pro controller, RAW, Document or neural Photo
profile is promoted by this report.

## Checkpoint disposition

| Checkpoint | Status and concrete boundary |
| --- | --- |
| P2.1 hardening | IMPLEMENTED AND TESTED on CI emulator/JVM; physical safety/performance NOT RUN. See the P2.2 report. |
| Obsidian Optics 2 | IMPLEMENTED AND TESTED on CI emulator in both orientations and 200% text; physical UI review NOT RUN. |
| Portrait/Night | Per-camera discovery, typed planning and OEM-selector integration IMPLEMENTED AND TESTED; operational extension bind/capture NOT IMPLEMENTED on these unsupported targets. Physical execution NOT RUN. |
| Pro foundation | Actual per-camera characteristics inventory and bounded proposal policy IMPLEMENTED AND TESTED; applied manual CaptureRequest/controller NOT IMPLEMENTED. |
| Trained denoising | EXPERIMENTAL / ISOLATED Android CPU execution and independent numeric reference IMPLEMENTED AND TESTED; photographic qualification NOT IMPLEMENTED. |
| Document/Time-lapse | NOT IMPLEMENTED. Earlier operational mode/qualification checkpoints are incomplete; priority remained a coherent Photo/Video candidate. All 13 modes are preserved. |
| GPU/NPU | NOT IMPLEMENTED / NOT RUN; no accelerated delegate or marketing-based enablement. |

## OEM extensions: actual APIs and evidence

The app uses pinned `androidx.camera:camera-extensions:1.6.2`, matching the other
CameraX artifacts. `ExtensionDiscovery` calls `ExtensionsManager.getInstanceAsync`,
`isExtensionAvailable` and `getExtensionEnabledCameraSelector` for an exact camera
selector. Android identifiers are **BOKEH, NIGHT and HDR**. The existing pure-core
`ExtensionMode.PORTRAIT` is a logical session setting mapped to CameraX BOKEH;
there is no invented CameraX PORTRAIT API.

`AdvancedCameraCapabilities.kt` defines `ExtensionInventory`,
`ExtensionObservation`, `ExtensionAvailability`, `ExtensionRoutePolicy` and
`ExtensionBindingPlan`. Synthetic defaults cannot plan a live session. Planning
requires a live observation and an exact current camera/process/generation;
the proposed binding uses generation N+1, handles overflow and is not session
verification. Busy, denied and background states reject planning. Android
`selectorFor` checks that exact plan against the observed inventory.

Queries run off main with one worker and a queue bounded to one request. A 4s
query timeout produces a typed unavailable observation; invalidation discards
stale completions. This does not preempt a stuck OEM implementation, but it
prevents an unbounded backlog or old-camera result becoming current evidence.

Native queries on both API 29 emulated cameras returned BOKEH/NIGHT/HDR
**UNSUPPORTED**. Tests prove these observations do not enable feature flags,
manual execution or cross-camera/generation evidence. No extension capture adapter
is enabled or claimed. A future supported-device increment must bind Preview and
ImageCapture through the OEM selector, verify actual negotiated outputs, acquire
and preserve a real JPEG, handle interruption and explicitly return to Photo on
failure. An ordinary JPEG must never remain labelled Portrait/Night.

Official behavior: [CameraX Extensions API](https://developer.android.com/media/camera/camerax/extensions-api).
This reference supports API usage; it does not establish support on an owner's device.

## Professional capabilities

`AndroidCapabilityProbe` now records real manual-sensor ISO/exposure ranges,
AE_OFF, required sensor request keys, maximum frame duration, AF_OFF/focus
diopters/calibration, actual AWB presets and AE/AWB locks, RAW advertising and RAW
output sizes. Absence stays absent; hardware level and brand do not enable a control.

`ProfessionalCameraInventory`, `ManualExposureProposal` and
`ProControlPolicy.blockers` require internal opt-in, current trusted generation,
permission/foreground/idle Photo, a verified baseline JPEG session, bounded ISO and
exposure and a valid frame duration. **An admitted proposal is not an applied
CaptureRequest.** Native inventory tests keep `availableFor` unverified for manual
exposure even where emulator characteristics advertise manual sensor support.
No Camera2 interop writes are injected into working Photo/Video sessions, and no
decorative ISO, shutter, WB or aperture dial is shown. Antigravity's vernier controls
must wait for an isolated, acknowledged operation and physical interaction tests.

## Trained CPU denoising laboratory

This increment goes beyond identity/Gaussian controls: the new optional
`:lab:denoise` application executes a **trained DnCNN** model on Android CPU.
It is not registered with `PhotoPolicy`, not an enhancement profile and not a
substitute for a production engine. Existing two-frame processing recipes and
single-frame planning contracts keep their qualification rules.

| Property | Reviewed implementation |
| --- | --- |
| Source | Qualcomm DnCNN publisher revision `c6e2756ee2c6efe050a3184497163a77c589768f`, release v0.64.0 |
| License | KAIR MIT notice, pinned at `8c753aee63972ddde041200ca93f4be40213db04`; full notice distributed beside the model |
| Model integrity | 2,227,980 bytes; SHA-256 `59bc280342afd08357282232784d135c29a4ec64cd61b5172921e4d3d881d9fd` |
| Independent reference | Published ONNX weights executed by ONNX Runtime 1.27.0 CPU, one thread; NumPy 2.5.4. Trusted input/clean/output hashes are registered assets. |
| Tensor/color | Float32 NHWC `[1,256,256,1]`, grayscale code values in `[0,1]`; output is denoised image, not a noise residual. Photographic transfer function is unspecified. No RGB/YUV or RAW conversion is implemented. |
| Runtime | LiteRT 2.3.0 CompiledModel, CPU only, one thread; separate minSdk 24 module/package; camera minSdk remains 23 |
| Input | Authored ramp, flat patch, fine checker and stroke chart plus registered seeded sigma25 Gaussian noise; explicitly synthetic known ground truth, never hidden camera evidence |
| Execution | Dedicated worker, explicit per-session enable/Run, visible Cancel outside the scroll body, background cancellation, integrity/deadline/memory checks and safe cleanup |
| Memory | Fixed tensor bound; declared 192MiB reserve, system-memory/low-memory check and 32MiB managed headroom. These are admission policies, not measured peak-memory qualification. |
| Isolation | No camera, gallery, network or other permission; no accounts, automatic input collection, telemetry, download, GPU/NPU or normal-app dependency |

Full model/ONNX/licence/fixture hashes, licensing and tiling considerations are in
[MODEL_REVIEW.md](../../../experiments/denoise/MODEL_REVIEW.md).
[Publisher](https://huggingface.co/qualcomm/DnCNN) and
[pinned MIT licence](https://raw.githubusercontent.com/cszn/KAIR/8c753aee63972ddde041200ca93f4be40213db04/LICENSE)
are the primary provenance. No pickle or remote training script is executed.
Host downloads are explicit, bounded, fixed publisher assets with trusted hash checks.

Build only on explicit opt-in:

```powershell
.\gradlew.bat -PincludeDenoiseLab=true :lab:denoise:assembleDebug :lab:denoise:lintDebug :lab:denoise:assembleDebugAndroidTest --no-daemon --console=plain --max-workers=2
python experiments/denoise/prepare_reference.py --output <isolated-reference-directory> --download-reviewed-models
```

The reference script requires the two pinned host packages above in an isolated
environment. It refuses mismatched model/reference bytes. Camera APK policy
independently rejects inference model/runtime leakage; the optional Lab APK policy
checks this exact trained model, licence, reference assets, identity and permissions.
The separate minSdk24 gate remains deliberate despite inconsistent modern LiteRT
documentation; no API23 runtime compatibility or phone ABI execution is inferred.

### Executed results

| Observation | Current CI Android CPU (virtual API29 target) |
| --- | --- |
| Initialization (ms) | 362.65783 |
| Inference (ms) | 2821.60632 |
| Total (ms) | 4061.33737 |
| Maximum reference error | 1.5497208e-06 |
| Chart input PSNR (dB) | 20.2336068 |
| Chart output PSNR (dB) | 30.1079445 |
| Texture contrast ratio | 0.888427972 |
| Flat-patch mean shift | 0.000439138753 |
| Native after inference snapshot (bytes) | 152216600 |
| Native after cleanup snapshot (bytes) | 17961560 |


Registered gates: maximum reference error ≤0.0002, chart PSNR gain ≥0.5dB,
fine-texture contrast ≥0.85 and flat-patch mean shift ≤0.02. Android output passes
the independent reference and those registered chart gates. Approximate 0.888
texture contrast still means roughly 11% contrast loss on that patch. This is not
proof of natural-texture preservation, text fidelity or superiority to a native
camera. PSNR applies only to this chart's registered ground truth.

Reported managed/native values are process snapshots. Mapped buffers, true peak
RSS, energy, thermal sustainability and device latency remain **NOT MEASURED**.
Cancellation and deadlines are cooperative checkpoints; a native inference call
is not hard-preempted. No full-size photograph is admitted. A proposed 17px halo /
222px tile interior needs independent border, padding and stitching tests; tiling
is **NOT IMPLEMENTED**. Gaussian trained-noise assumptions do not establish a
match to real ISP/ISO/color noise. GPU/NPU, color management, JPEG output, arbitrary
image imports and normal-capture integration are absent.

## Verification and remaining work

| Check | Actual result / source scope |
| --- | --- |
| Configuration / isolation / dependency and wrapper policies | PASS locally and CI |
| JVM contracts | PASS — 197 tests; local cleanTest forced |
| Python APK/harness policies | PASS — 44 tests |
| Debug / Camera Lab / CPU control / trained Lab compilation | PASS |
| Lint: Debug / Camera Lab / CPU control / trained Lab | PASS — zero issues in each local XML; CI gates passed |
| Final-source local Android/manual UI | NOT RUN — unhealthy test target stopped; independent current CI evidence below |
| Earlier full local suites at 1f1163d | BLOCKED — two 600 s deadlines,25 / 12 completed passes; no full PASS |
| Earlier targeted local suite at 1338061 | FAIL — normal UI: 1 failure; Lab: 3 UI failures and 3 Photo/Video passes; CPU: 5 passes. Blocking System UI ANR observed; cause OPEN |
| Current CI Camera Lab | PASS — 27 PASS; 1 skipped; 0 failed |
| Current CI CPU controls / trained DnCNN | PASS — 5 / 3 native tests |
| Current CI normal Debug native / permission and thermal fixture | PASS — 22 PASS; 6 skipped; 0 failed; all permission/thermal checks passed |
| Current CI visual evidence | PASS — 13 virtual-scene PNGs linked to source and APK hashes |
| APK policy, signature and 16 KiB alignment | PASS — three local and three independently downloaded CI APKs |
| Physical P2 / API23–28 physical / real TalkBack | NOT RUN / UNVERIFIED |
| Prior API28 camera/HAL issue and historical physical blank-preview cause | OPEN |
| Owner Lab in-place update / persistent controlled signing | BLOCKED pending new authorized preflight and signing decision |

The trained Lab's three current CI native tests execute real CPU inference, verify independent
reference/chart gates and exercise integrity, cancellation, deadline, memory,
main-thread rejection, opt-in and accessible Cancel. The earlier five native CPU
control tests remain separate: identity must preserve pixels; Gaussian control
intentionally fails texture qualification. Initializing an engine is never enough
to declare photographic processing active.

Physical camera/extension/manual-control/neural performance, GPU/NPU and legacy
camera/Video compatibility are NOT RUN. The API 28 camera/HAL issue and historical
physical blank-preview root cause remain OPEN. No device support is inferred from
advertising or an emulator. The owner must authorize a new physical session and
resolve installation identity before device testing. Production processing needs
licensed color/real-noise data, trained-model evaluation, real resource/thermal
qualification, recovery and an independently recoverable Natural original.

Source changes, CI/APK provenance and emulator observations are linked from
[P2.2](P2_2_COMPOSE_IMPLEMENTATION_REPORT.md) and the
[physical candidate](P2_PHYSICAL_TEST_CANDIDATE.md). Recommendation: **review this
as working Photo/Video plus isolated foundations, not a completed advanced-mode release**.

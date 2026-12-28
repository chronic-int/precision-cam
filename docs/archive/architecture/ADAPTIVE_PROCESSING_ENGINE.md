# Adaptive processing engine — selection and execution boundaries

Date: 2026-10-20. Baseline `61662908d8e437bc628d57d51885856229a3f1fb`.
Implemented source names below are planning contracts. No production neural engine
is active. Exact commits, tests and unsupported work are recorded in the
[P1.11 report](../coordination/P1_11_NEURAL_FEASIBILITY_REPORT.md).

## Existing and additive contracts

| Contract | Actual responsibility |
| --- | --- |
| `PhotoPolicy.select` | Existing Natural/RAW/multi-frame selection; exact verified sessions; conservative fallback |
| `RecipeRegistration` / `ProcessingRuntime` | Existing multi-frame implementation, model/runtime and qualification identity |
| `WorkloadBudget.assess` / `ProcessingCost` | Existing >=2-frame cost admission, thermal coverage and overflow-safe memory checks |
| `SingleFrameCost` | New explicit one-input fixed/tensor/buffer allocation and measured peak/p95 cost |
| `SingleFrameRecipe` / `SingleFrameQualification` | Immutable exact implementation/model/parameter/session/cost snapshot plus physical correctness, scene/metadata/fallback/cancellation evidence |
| `ValidatedSingleFrameRuntime` / `InstalledModel` | Installed implementation/operation coverage, runtime/driver identity, API gate and verified offline/licensed model |
| `SingleFrameGovernor.select` | New typed plan or baseline/unavailable decision; no work execution |
| `AppliedProcessing` | Existing result provenance; the Android baseline still returns Natural only |

No new contract is a diagnostic import format. Platform PHYSICAL_DEVICE in unit
fixtures is a simulation of the trusted boundary, not physical evidence. The host
spike is SYNTHETIC and cannot enter the physical qualification path.

## Selection sequence

1. Use existing Natural/RAW selection first. Denied permission, critical thermal,
   active recording, stale generation or unavailable exact output prevents capture.
   RAW returns RAW or unavailable, never JPEG. Natural bypasses enhancement entirely.
2. For an enhanced request, consider only the requested profile. Adaptive sorts
   admissible recipes by measured p95 cost; Maximum sorts by qualified quality rank.
   Renaming the same execution cannot distinguish the two profiles.
3. Require implemented code and physical DEVICE_OBSERVATION qualification of the
   exact recipe, camera, software/runtime/driver key and measured costs. Wrong
   parameters or another camera invalidate the qualification.
4. Require a compatible installed backend, API support, every tensor operation and
   one matching verified/licensed/offline model. Delegate construction alone does
   not establish compatibility or successful full-graph inference.
5. Require the exact Preview/YUV/JPEG combination, current generation and qualified
   scene requirements (GENERAL, LOW_LIGHT, TEXT, MOTION, COLOR_CRITICAL). No inherited
   proof from separate pairs or prior sessions.
6. Account for all fixed/tensor/buffer memory by subtraction, compare measured peak
   independently, and require p95 within both the remaining deadline and budget.
   Recording is already excluded. UNKNOWN thermal rejects processing; SEVERE/CRITICAL
   throttle it. MODERATE admits only a separately measured workload covered at that
   state, potentially a smaller tile/recipe with its own costs.
7. Return a plan only after every gate passes. Otherwise retain a typed set of
   fallback reasons and the independently available baseline. A cancellation reason
   discards derived work; it is not permission to take a new picture.

These decisions depend on measurements and validated assets, never chipset branding,
Android hardware tier or a successful initialization message. Unknown performance,
unsupported delegates and failed output validation keep baseline recovery available.

## Future executor (design, not implemented)

Capture one exposure with the qualified combination and retain its original JPEG
before starting optional work. Check processing deadline/cancellation, obtain a
bounded worker/accelerator lease, verify model bytes, convert YUV with calibrated
range/matrix/chroma/orientation and process tiles with model-specific halo. Stitch
without seams or colour discontinuities; persist a complete derived file before
publication. Metadata orientation, privacy and photographic fields remain controlled.

Validate actual output dimensions, finite range, colour encoding, pixel/text/edge
integrity and completion. Only a successfully published derived result may report
its exact implementation/model/parameters/backend as applied. A processor failure,
deadline, cancellation or validation failure publishes/retains the independent
original with Natural provenance. Never reuse a partial tile output or silently
re-shoot a different scene to fabricate fallback success. No such executor or
execution receipt is emitted by this increment.

CPU reference is the numerical baseline; GPU/NPU need per-driver accuracy comparisons,
full workload profiling and memory/energy qualification. Mixed CPU/delegate execution
must have its own complete measured cost. Unsupported operations do not become
fast/safe through automatic delegate fallback assumptions.

## Qualification matrix and remaining work

Measure acquisition, conversion, inference, stitching, encoding and publication
separately. Retain input/output/tile/buffer dimensions and allocator/native peaks;
do not use free heap as a GPU/HAL memory estimate. Include cancellation during
initialization/invoke/storage and process-restart recovery, corrupt/missing models,
unsupported operations, API 23 and modern optional API gates, thermal transitions,
camera switching, text/skin/texture/edges and all EXIF orientations.

PSNR is used in the spike only with registered synthetic ground truth. SSIM,
perceptual metrics, OCR and real-image denoising are **NOT RUN** here; no universal
quality score or neural superiority follows from the control results. Physical
device, GPU, NPU, thermal/energy and large-image spool validation are **NOT RUN**.
All 13 planned camera modes remain in the product roadmap. Model adoption, a
production executor and public release require later explicit review/qualification.

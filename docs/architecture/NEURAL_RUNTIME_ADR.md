# ADR NR-01 — Isolated neural-runtime foundation

Date: 2026-10-20. Baseline `61662908d8e437bc628d57d51885856229a3f1fb`.
Status: experimental host CPU controls and additive planning contracts implemented;
production inference backend/model **NOT IMPLEMENTED**. Exact final commits/tests:
[P1.11 feasibility report](../coordination/P1_11_NEURAL_FEASIBILITY_REPORT.md).

## Decision and compatibility

Keep minSdk **23** and Natural CameraX JPEG unchanged. No LiteRT Maven dependency,
delegate, model asset, network permission or enhanced profile enters the Android
APK in this increment. `experiments/neural` is a separate Python environment,
unreferenced by Gradle, with pinned dependencies and a private text-only CI workflow.

Modern LiteRT documentation is inconsistent at the consulted date: the
[quickstart](https://developers.google.com/edge/litert/overview) labels Android
CompiledModel examples API 24+, while the
[Android version table](https://developers.google.com/edge/litert/android) lists
2.3.0 at API 23 and older 1.4.2 Interpreter at API 21. Preserve the assignment's
conservative **API >=24 gate** for any modern optional backend. Before packaging,
inspect the exact AAR/native library manifest/ABIs and execute API-23/24 tests;
neither webpage resolves operational compatibility. LiteRT 1.4.2 Interpreter is a
possible separately evaluated API-23 alternative, not an adopted dependency.

An eventual backend should be an optional module/delivered variant with its own
dependency graph, loader and SDK gate. A direct modern dependency in the base app
could alter manifest/native requirements even if a Kotlin `if` hides its use.
Do not use manifest overrides or increase the base minSdk to silence that conflict.

## Runtime options

| Backend | Foundation / qualification requirements |
| --- | --- |
| CPU reference | Spike actually invokes LiteRT 2.3.0 Interpreter BUILTIN_REF, one thread. It is a desktop numeric reference, not an Android thermal/performance qualification |
| GPU | Optional CompiledModel GPU package; validate supported operations, precision, buffers and driver/runtime identity against the CPU reference. Partial graph fallback can change memory/latency and must be measured |
| NPU | Vendor-specific runtime/dispatch, model/compiler compatibility, installed libraries and successful full workload execution are required. No chip-name enablement |

Official references: [GPU acceleration](https://developers.google.com/edge/litert/next/gpu),
[delegate constraints](https://developers.google.com/edge/litert/performance/gpu),
[NPU integration](https://developers.google.com/edge/litert/next/npu).
The NPU integration recipe consulted requires API 31+ and arm64; treat it as a
separate optional target. No GPU/NPU execution or energy measurement occurred here.

## Single frame is not a burst

P0 `ProcessingCost` still requires at least two frames. `RecipeSpec`,
`RecipeRegistration`, `ProcessingRuntime`, `PhotoPolicy.select` and existing
provenance retain their behaviour. Do not invent a second frame to register a
single-frame model.

The additive `SingleFrameRecipe`, `SingleFrameCost`, `SingleFrameQualification`,
`ValidatedSingleFrameRuntime` and `SingleFrameGovernor` model one captured input
explicitly. They are immutable planning contracts, with no Android registry,
execution adapter, persistence/import reader or UI entry. Existing serialized
contracts are not migrated or relabelled.

The proposed single-frame route requires an explicitly verified **Preview + YUV +
JPEG** combination so the original JPEG from the same exposure remains independently
recoverable. Two separately verified pairs do not qualify the triple. That adds
buffers and may be unavailable on a device. `BindingObservation` does not qualify
this combination today. Correctness, scene quality, metadata, baseline retention,
cancellation, physical-device evidence, runtime/model/driver identity and resource
measurements must all pass before a plan is possible. A plan is not an executed
stage or `AppliedProcessing` receipt. Cancellation must never initiate a replacement
shutter command or publish partial processing.

## Model lifecycle and privacy

Require owner-reviewed model/data licensing, a pinned model hash in a trusted
manifest, verified local bytes, tensor/operation schema, runtime version and
compatible drivers. Hash verification must precede interpreter creation. Changes
to weights, parameters, input session, costs or implementation invalidate the exact
qualification. Offline missing/corrupt models fall back without downloading or
sending photographs. Model updates need atomic installation, rollback and requalification;
never deserialize untrusted reports into live runtime/capability evidence.

Budget decode/colour conversion, original retention, halo/tile input/output, model,
scratch/activation buffers, delegate copies and final encoding. Run inference and
file work off main, serialize accelerator ownership as required and close resources
on every exit. A native invoke is not forcibly cancelled by a coroutine timeout:
tile checkpoints are cooperative; hard preemption needs a qualified backend abort
or isolated process. Keep input metadata/original JPEG until derived publication.

## Executed control spike and limits

Two reproducible 1000-byte, one-CONV_2D graphs are authored analytic controls:
identity and fixed positive Gaussian blur. Coefficients/fixtures are CC0; no training
dataset, third-party image or downloaded weight is used. Their manifest hashes,
generation source and licensing are committed; generated binaries are not bundled
in the APK. LiteRT and other dependencies retain their separate licences.

Tests execute inference on RGB float32 tiles with a one-pixel halo and compare
against an independent NumPy expression. Identity protects exact colour/text/edge
pixels; blur reduces registered flat noise but damages a checkerboard. That
deliberate **texture gate failure prevents promotion**. It is not a trained neural
denoiser, a camera result or evidence of photographic superiority.

The test-image bound is 262144 pixels, tensor input/output 26160 bytes, with a
declared 32 MiB runtime reserve plus accounted input/output buffers. The reserve
is policy, not measured native peak. Host lifetime peak RSS includes Python/imports;
it cannot qualify Android memory. No large-image file spooling, YUV conversion,
wide-gamut calibration, JPEG encoding or physical thermal testing exists in this spike.

## Candidate work and owner decisions

Prioritize conservative denoising, detail/text protection, colour/tone and
edge-aware processing, with scene-specific rejection gates. The authors' sources
for [DnCNN](https://github.com/cszn/DnCNN) and [FFDNet](https://github.com/cszn/FFDNet)
are research candidates; no weights/testsets were imported and redistribution/
training-data terms are not approved. A denoiser trained on Gaussian noise is not
automatically appropriate after an OEM JPEG ISP. Defer alignment/fusion until real
multi-frame acquisition is verified. Generative super-resolution is not prioritized.

Owner decisions remain model/licence selection, optional Android delivery strategy,
device matrix and quality acceptance criteria. None blocks this isolated foundation;
none authorizes release, enhanced UI labels or promotion into Natural JPEG.

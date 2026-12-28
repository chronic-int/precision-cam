# ADR NR-01 — Isolated neural-runtime foundation

Date: 2026-10-20. Baseline `61662908d8e437bc628d57d51885856229a3f1fb`.
Status: experimental host CPU controls and additive planning contracts implemented;
production inference backend/model **NOT IMPLEMENTED**. Exact final commits/tests:
[P1.11 feasibility report](../coordination/P1_11_NEURAL_FEASIBILITY_REPORT.md).

## Subsequent implementation — 21 October 2026

The decision below records P1.11. P1.12 added the optional Android identity/Gaussian
CPU control application; P2.3 adds an optional trained DnCNN grayscale chart lab.
Both have separate minSdk24 packages, explicit build opt-in and no dependency from
`:app`. The camera APK still contains no inference runtime/model or enhanced Photo
profile. Android emulator CPU execution now exists; physical, color/full-image,
thermal and production quality qualification do not. Read the
[P2.3 report](../coordination/P2_3_ADVANCED_MODES_REPORT.md) and
[model review](../../../experiments/denoise/MODEL_REVIEW.md) for exact hashes,
licensing, API/ABI bounds and independent reference results.

## Portrait outline — 24 December 2026

The camera APK now contains one model: the MediaPipe selfie segmenter (Apache-2.0), 214 KB, in
`core/contracts/src/main/resources/person-outline.net` with its licence beside it. `SmallNetwork` runs it in
plain Kotlin, so no inference runtime, native library or delegate enters the APK and minSdk stays 23.
On the committed test picture its output differs from LiteRT by at most 2 of 255. It only decides where
Portrait blurs; it paints nothing. Its quality on physical phones and across people is not yet evaluated.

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

## P1.12 executed Android follow-up (2026-10-20)

The host-only statements above describe P1.11. P1.12 adds optional `:lab:neural`,
included only with `-PincludeNeuralLab=true`. No app/core dependency points to it.
Its independent package `com.precisioncam.neurallab` requires API24; the camera
remains API23. The inspected official LiteRT 2.3.0 runtime/API AARs require API24
and provide arm64-v8a, armeabi-v7a and x86_64, not x86. The exact dependency is
`com.google.ai.edge.litert:litert:2.3.0`, with unused Play ai-delivery excluded.
Official references: [2.3 release](https://developers.google.com/edge/litert/releases/litert_oct)
and [CompiledModel migration](https://developers.google.com/edge/litert/migration).

`lab/neural/.../CpuControlLab.kt` executes real `CompiledModel` CPU inference with
one worker/thread, hash verification before initialization and bounded tiled RGB
float32 input. The same two authored CC0 1000-byte controls are now bundled only
in this separate APK. Its model hashes are pinned in Kotlin and the trusted
manifest. It has no camera, gallery, network or model-delivery permission. Default
launch does not infer: session opt-in and an explicit Run action are required.

Independent Kotlin reference comparisons and native emulator tests cover identity,
Gaussian output, input/hash/memory/deadline rejection, cooperative cancellation,
cleanup, main-thread rejection and UI opt-in. Identity and Gaussian are analytic
controls, not learned denoisers. Gaussian's checkerboard damage is a deliberate
texture-qualification FAIL; neither control is registered with PhotoPolicy or
SingleFrameGovernor or labelled photographic enhancement.

The Android fixture is limited to 16384 pixels, 32x32 tiles plus halo, 26160 tensor
I/O bytes and a soft 32MiB policy budget including a declared 16MiB native reserve.
Before/after heap snapshots are not peak measurements. Native invoke/provider calls
are not forcibly preemptible; cancellation/deadline checks surround bounded work.
Only executed OS/ABI combinations are tested. API24 minimum and ARM packaging do
not establish physical compatibility. Exact evidence is in the P1.12 sprint report.
No third-party trained weights, GPU/NPU delegate, camera pipeline inference or
photographic quality qualification is introduced.

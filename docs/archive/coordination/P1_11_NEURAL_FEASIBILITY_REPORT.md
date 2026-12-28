# P1.11 — Neural-processing feasibility and executed CPU foundation

Date: 2026-10-20 (Africa/Johannesburg). Working branch `p1/codex-camera-runtime`.
Status: isolated inference controls and tested policy contracts; no production
neural enhancement, trained denoiser, GPU/NPU qualification or camera quality claim.

## Exact commits and architecture

Reviewed baseline `61662908d8e437bc628d57d51885856229a3f1fb`.
Single-frame contracts/ADRs: `c3cbb1dd33312134a9670ae8019ed13db37c00a0`.
CPU spike/private workflow and pre-audit engineering checkpoint:
`aa1728df27762aa8076489faefafdf4c231776dd`.
Resolution/performance prerequisite: `f1cfe6492abee79fae49b65dc5f2017fdfdd3fcc`.
The later report commit changes documentation/evidence only; obtain its SHA with
`git log -1 --format=%H -- docs/coordination/P1_11_NEURAL_FEASIBILITY_REPORT.md`.

Decisions: [NEURAL_RUNTIME_ADR](../architecture/NEURAL_RUNTIME_ADR.md),
[ADAPTIVE_PROCESSING_ENGINE](../architecture/ADAPTIVE_PROCESSING_ENGINE.md) and
[high-resolution ADR](../architecture/PRECISION_HIGH_RESOLUTION_ARCHITECTURE.md).
Modern optional runtime gates stay conservative at API24; explicit legacy
Interpreter may target 23; proposed NPU target requires >=31. The conflicting
official LiteRT quickstart/API table is recorded, not used to raise minSdk or
promise operational support. Base Android minSdk remains **23**.

The old multi-frame `ProcessingCost` still requires >=2 frames. The new
`SingleFrameCost` and `SingleFrameRecipe` explicitly describe one input. The governor
requires an exact verified Preview/YUV/JPEG triple, physical-device qualification,
exact runtime/driver/software/model/parameters/costs, operations, API, scene,
deadlines, all buffers/peak memory, thermal coverage and baseline/cancellation/
metadata correctness. Unknown performance or unsupported acceleration falls back.
Natural bypasses it; unavailable RAW never becomes JPEG. It returns a plan, never
an executed-stage/provenance claim. The camera has no registry/executor for these
contracts and continues only Natural JPEG.

## Final post-audit source verification

Final source `ff2c6097ac9b518e6e43acc15bee8e83c676193f` additionally contains the
bounded UI/contact/accessibility fixes; the governor/model/runner code is unchanged
from aa1728d. The [supporting alignment](P1_10_ANTIGRAVITY_TECHNICAL_ALIGNMENT.md)
records the late Antigravity handoff and rejects unqualified profile activation.

**PASS**, [fresh CPU workflow 39387789151](https://github.com/chronic-int/precision-cam/actions/runs/39387789151),
job 118511715262, same final source, clean checkout. All ten tests passed; actual
reference invocation and independent comparisons ran again. Median whole-run times
were identity **8.6391 ms** and blur **8.7279 ms**; maximum reference error 0.0 in
these observations. [Final Linux JSON](evidence/p110-p111/cpu-reference-linux-final.json)
records exact versions, samples, hashes, source SHA and scope. The prior Windows
and Linux measurements below remain labelled checkpoint evidence, not fresh phone
measurements. Local host tests also passed again at final source (10 tests, 0.373s), runner unchanged.

Private text artifact [12248610205](https://github.com/chronic-int/precision-cam/actions/runs/39387789151/artifacts/12248610205),
`cpu-reference-ff2c6097ac9b518e6e43acc15bee8e83c676193f-39387789151-1`,
ZIP SHA-256 `bca6ec4fac617e83e9d15f6c4ad26dffa38085532742b398856c32cfade1e18d`.
Downloaded benchmark/provenance were checked, three text files only, retention 14 days.
Process lifetime peak RSS **67,543,040 bytes** again exceeded the declared 64 MiB
soft policy; it is **not** native/Android memory qualification. The blur still fails
the texture gate. No enhanced profile/runtime/model is packaged or production-qualified.
Final Android build/CI evidence is recorded in the [P1.10 report](P1_10_RESOLUTION_PERFORMANCE_REPORT.md).

## Actually executed experiment

`experiments/neural` contains a pinned host environment, deterministic model
generator/manifest, tiled CPU runner, independent NumPy reference, ten tests and
benchmark. Two 1000-byte fixed CONV_2D graphs use authored analytic coefficients:
identity and positive Gaussian blur. **They are untrained controls**, not a trained
enhancement candidate. Both inference and output comparison ran, rather than merely
initializing the engine.

Hashes: identity `c2ae61af8b9081ea1707608e8cd4bbffbd733cab4183f8b2e57c6dfaa6597c7a`;
blur `c6b5543e0841fe5ee10f06fa59b1ed6b9594e335ea22ffe7e642a231fd30ce23`.
Source coefficients/fixtures/model definitions are CC0; no third-party photographs,
training corpus or weights were downloaded. Runtime dependencies retain their own
licences. No `.tflite`, delegate, runtime dependency or network permission enters
the Android APK. Host LiteRT wheel download was 20.7 MB, not an APK-size estimate.

The backend actually used is LiteRT **2.3.0 Interpreter CPU BUILTIN_REF**, one thread,
with NumPy 2.5.4 and FlatBuffers 25.12.19 on Python 3.13.12. No GPU/delegate fallback
or Android inference was run. Thirty-two-pixel cores use a one-pixel halo and exact
edge replication. Inputs are finite RGB float32 [0,1], at most 262144 test pixels;
input/output tensors total 26160 bytes. Full small-fixture output is budgeted.

```powershell
python -m venv .verification/litert-env
.\.verification\litert-env\Scripts\python.exe -m pip install -r experiments/neural/requirements-lock.txt
.\.verification\litert-env\Scripts\python.exe -m unittest discover -s experiments/neural -p "test_*.py" -v
.\.verification\litert-env\Scripts\python.exe experiments/neural/control_models.py
.\.verification\litert-env\Scripts\python.exe experiments/neural/benchmark.py --output .verification/cpu-reference.json
```

## Engineering checkpoint results and limits (aa1728d)

| Check | Actual result |
| --- | --- |
| JVM contracts | **PASS** 163 total; includes 18 new governor tests, old burst/Natural/RAW policies and overflow/boundary checks |
| Host CPU tests, Windows | **PASS** 10; actual inference/reference, partial tile/halo seams, colour/channel isolation, exact identity/text/edges, range, hash, errors, memory, cancellation and deadline fallbacks |
| Isolated Linux CI | **PASS**, [run 39382642369](https://github.com/chronic-int/precision-cam/actions/runs/39382642369), same complete source SHA; 10 tests and benchmark, clean tree |
| APK/configuration/build/Lint/Python | **PASS** local; see P1.10 report for Android CI and platform-specific limitations |
| Real trained enhancement / OCR / SSIM | **NOT RUN**; no trained model or legitimately licensed photographic corpus adopted |
| Android neural CPU / GPU / NPU | **NOT RUN**; no optional Android backend packaged |
| Physical camera / thermal / energy / real native peak | **NOT RUN** |
| Trained-model admission into production | **BLOCKED** by absent implementation/physical qualification/licensed model selection; not enabled in UI |

Checkpoint Windows and Linux measurements are committed as
[Windows CPU reference](evidence/p110-p111/cpu-reference-windows.json) and
[Linux CPU reference](evidence/p110-p111/cpu-reference-linux.json), source clean.
Each measured graph processes a 256×192 synthetic RGB fixture, 48 tiles, ten runs
after warm-up; each run still includes interpreter setup. Maximum difference from
the independent NumPy expression was **0.0** in these observations, not a guarantee
for other models/accelerators. Median whole-run times: Windows identity **24.70 ms**,
blur **24.66 ms**, with concurrent host build/emulator load; Linux identity
**8.693 ms**, blur **8.599 ms**. These are separate environment observations,
not phone performance or real-model throughput.

Registered synthetic flat-field PSNR rose from **30.4195 dB** noisy to **39.0066 dB**
under blur, while the registered checkerboard changed by **0.5** per pixel. The
texture/text preservation gate therefore **FAILS for the blur control**. The unit
suite correctly passes by detecting that failure; no denoiser is qualified or
declared superior. Positive-kernel step-edge tests show no overshoot for that
control, not universal halo absence. No photographic result is synthesized to
stand in for a camera test.

Host lifetime peak RSS was **59,232,256 bytes** on Windows and **67,678,208 bytes**
in Linux CI, including Python/imports/fixtures. These are not per-recipe Android
native peaks. The 32 MiB runtime reserve in the allocation policy is declared,
not measured; its 64 MiB budget is **not an OS-enforced process memory cap**.
Linux process lifetime RSS slightly exceeded 64 MiB. This is a remaining resource
qualification issue, not grounds to enable a backend or claim native memory bounded
by that reserve. Managed test tensors/images are size bounded; physical peak
qualification and process/backend isolation remain necessary.

Cancellation/deadlines are cooperative before/after each native invoke, discard
partial derived output and return the exact original object. A native invoke
cannot be preempted here; hard watchdog/abort remains unimplemented. The spike has
no large-image file spool, YUV/colour-space conversion, JPEG encoding, EXIF transfer
or publication stage. Existing Android JPEG/metadata tests validate the unchanged
baseline route, not a nonexistent neural image pipeline.

Private text artifact:
[12246625444](https://github.com/chronic-int/precision-cam/actions/runs/39382642369/artifacts/12246625444),
`cpu-reference-aa1728df27762aa8076489faefafdf4c231776dd-39382642369-1`, 14-day retention.
ZIP SHA-256 `3b8d8166a115d965731e8c14ab3efc03c8aaf1a0bf66afe512b6632cd3105b68`.
Downloaded benchmark/provenance agree with the exact code SHA. No pixel arrays,
model binaries, photographs, APKs or public releases are in this artifact.

## Unsupported work and next decisions

HIGH: select/review actual model and training-data rights, validate hold-out texture,
text/skin/edges and realistic OEM noise/colour before training/export/adoption.
The DnCNN/FFDNet author sources are research candidates only; no distribution terms
for their weights/testsets have been approved. Prefer conservative denoising and
detail/colour preservation; defer generative super-resolution and later multi-frame
alignment/fusion until justified by real acquisition and quality evidence.

HIGH: implement/qualify optional Android delivery and exact AAR/native/API support,
real delegate operations/numerics/memory/latency/energy, hard cancellation and durable
baseline publication. MEDIUM: file-backed tiling/halo per real receptive field,
seam/wide-gamut tests, model installation/rollback/security and stale qualification
invalidation. Owner decisions are model/licence adoption, optional backend delivery,
device matrix and acceptance thresholds. None is requested as an interruption now.

The existing [physical seven-scene protocol](P1_IMAGE_QUALITY_INVESTIGATION.md) remains
prepared for later owner execution, with registered references and failed samples
retained. All 13 planned modes and release scope are preserved. **Recommendation:
review this isolated foundation and its deliberately failed texture control; do
not promote any enhancement, declare P1 complete or publish a release.**

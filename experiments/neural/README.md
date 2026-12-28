# Isolated CPU inference controls

This directory is not an Android module and is never imported or packaged by the
camera. No model weights, delegates, network permissions or LiteRT dependencies
are added to the production APK. Model initialization is not counted as a result:
the tests actually invoke two fixed CONV_2D graphs on authored synthetic inputs.

These are **untrained controls**, not a qualified neural denoiser. Identity tests
pixel/colour/text preservation. Gaussian blur tests reference agreement and shows
both noise reduction on registered flat ground truth and unacceptable texture loss.
No photograph or private file is read, saved or sent. No output pixels are retained
in CI artifacts. A PSNR change on this fixture is not a general quality score.

## Reproduce

Use Python 3.13.12 in a dedicated environment, without altering system/site packages:

```powershell
python -m venv .verification/litert-env
.\.verification\litert-env\Scripts\python.exe -m pip install -r experiments/neural/requirements-lock.txt
.\.verification\litert-env\Scripts\python.exe -m unittest discover -s experiments/neural -p "test_*.py" -v
.\.verification\litert-env\Scripts\python.exe experiments/neural/control_models.py
.\.verification\litert-env\Scripts\python.exe experiments/neural/benchmark.py --output .verification/cpu-reference.json
```

On Linux use the equivalent `.verification/litert-env/bin/python`. The separate
`neural-experiment.yml` workflow runs on changes to this experiment on the Codex
branch or explicit dispatch; it retains only private text evidence for 14 days.
It does not build, sign or release an APK. Commit source before recording evidence;
the benchmark records exact HEAD and whether the tree was dirty.

`control_models.py` builds deterministic 1000-byte FlatBuffer graphs using LiteRT's
schema object API. `model_manifest.json` pins their SHA-256 and expected lengths;
`registered_model` rejects generator drift. `run_control` checks that allowlist and
actual bytes before runtime creation. Coefficients and fixture definitions are
CC0 under [LICENSE-CONTROLS.txt](LICENSE-CONTROLS.txt), with no training data or
third-party weights. No generated `.tflite` is required in Git or the APK.

LiteRT 2.3.0 and FlatBuffers retain their Apache-2.0 notices; NumPy retains its BSD
licence. Other pinned dependencies retain their own notices. The Windows LiteRT
wheel downloaded for this experiment was 20.7 MB compressed; this is **not** an
Android APK size estimate. Dependencies must be reviewed again before any Android
packaging. No production dependency decision follows from a successful pip install.

## Safety and measured scope

Input is finite RGB float32 in [0,1], at most 262144 TEST pixels. The per-inference
input/output tensor allocation is 26160 bytes: 34×34 RGB input and 32×32 RGB output.
Tiles use a one-pixel halo, replicate global edges and copy only their valid core.
The entire small test output is also budgeted. Large-image file-backed stitching
is not implemented; do not raise this test bound to advertise full-resolution support.

The 32 MiB runtime reserve is a policy allowance, **not measured native peak**.
Reported lifetime peak RSS includes Python, imports and fixtures, not Android
per-recipe memory. Deadlines and cancellation are checked before/after each tile.
This budget is not a hard OS process-memory cap; native memory still requires
independent device measurement and process/backend isolation before qualification.
They discard every partial derived result and return the exact original object.
A native invoke cannot be preempted here; hard cancellation requires later backend
abort/process isolation. GPU/NPU, Android runtime/API compatibility, thermal/energy,
camera input conversion, EXIF/JPEG processing and trained-model quality are NOT RUN.

The production policy/metadata/JPEG tests are separate. See
[NEURAL_RUNTIME_ADR.md](../../docs/archive/architecture/NEURAL_RUNTIME_ADR.md) and
[ADAPTIVE_PROCESSING_ENGINE.md](../../docs/archive/architecture/ADAPTIVE_PROCESSING_ENGINE.md).

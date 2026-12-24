# Reviewed DnCNN experiment boundary

Reviewed before Android integration, 21 October 2026. This is an optional isolated
experiment, not a Natural Photo processor, Pro mode, generative super-resolution or
device qualification.

- Publisher: [Qualcomm DnCNN model card](https://huggingface.co/qualcomm/DnCNN),
  revision `c6e2756ee2c6efe050a3184497163a77c589768f`, release assets v0.64.0.
- Original model: [KAIR / DnCNN](https://github.com/cszn/KAIR); publisher's LICENSE
  points to KAIR's MIT licence. Licence snapshot commit
  `8c753aee63972ddde041200ca93f4be40213db04`, SHA-256
  `448e69b705d64f21bf8cb86562301e0edd99ac79026064ddd75af8242b067be5`.
  The copyright and full notice accompany redistributed experimental model bytes.
- TFLite: 2,227,980 bytes, SHA-256
  `59bc280342afd08357282232784d135c29a4ec64cd61b5172921e4d3d881d9fd`.
- Independent reference: ONNX model
  `8737c82a848de49a3bff3456e61d1acef6f10238be1dddbdaf65279abfb060ee`
  plus external data
  `025034640eec75077202afb8bc12d96a2ed406ae09fd8833503700031e096406`.
  CPU ONNX Runtime 1.27.0 / NumPy 2.5.4, one thread. Publisher metadata mentions
  1.27.1, which was unavailable from the host package index; the actual executable
  reference version is explicitly 1.27.0.
- A trained 17-layer grayscale residual denoiser for Gaussian sigma25. The exported
  graph outputs a denoised image, not the noise residual. Android tensor is NHWC
  float32 `[1,256,256,1]`, normalized grayscale `[0,1]`; reference ONNX uses NCHW.
  This is not a qualified color/sensor-RAW/real-ISO noise model.
  Publisher metadata does not specify a photographic transfer function; these are
  grayscale code values. RGB/YUV conversion, gamma and color management remain
  unimplemented and must be qualified before any photographic integration.
- Android: LiteRT 2.3.0 CompiledModel CPU only / one thread, minSdk24 in a separate
  opt-in module and package. Camera minSdk23 and dependency graphs stay unchanged.
  No GPU/NPU, downloaded delegate, account, network permission, gallery input or
  automatic inference. Model and fixture hashes are checked before execution.
- Input is an authored ramp/flat patch/2px checker/stroke chart plus registered
  seeded Gaussian noise. It is explicitly synthetic, has known ground truth and
  contains no private photograph. PSNR on it is not a universal quality score.
- Registered gates before Android execution: max reference error <=0.0002, chart
  PSNR gain >=0.5dB, texture contrast >=0.85 of clean contrast, flat mean shift <=0.02.
  Passing does not establish real photographic qualification or text preservation
  on arbitrary scenes. Smoothing texture, noise-model mismatch, tonal shifts and
  boundary artifacts remain risks.
- Memory: two 64-channel 256px float32 activations alone total32MiB; actual runtime
  can need substantially more. Declared reserve/admission is not measured native
  peak memory. Tensor size is fixed; no full-resolution photograph is accepted.
- Tiling strategy: proposed 17px halo / 222px interior follows the35px receptive
  field. Global borders, inter-layer padding and stitching need independent tests;
  no larger-image/streaming/tiled camera support is claimed by the first spike.
- Model adds about2.13MiB uncompressed to the optional APK, plus fixtures and the
  inference runtime. Actual APK size/signature/results belong in the sprint report.
  No weights or runtime are added to either camera APK or the existing control Lab.

Reproduce the reference in an isolated host environment with the pinned packages:

```powershell
python experiments/denoise/prepare_reference.py --output .verification/denoise-reference --download-reviewed-models
```

Downloads are fixed, bounded, hash-checked publisher assets; no Python pickle or
remote training code is executed. The chart files and independent reference values
are registered assets for the Android experiment. Android build opt-in is
`-PincludeDenoiseLab=true`; physical execution remains separately authorized.

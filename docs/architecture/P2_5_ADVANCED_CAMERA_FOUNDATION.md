# P2.5 isolated advanced camera foundation

The public Photo/Video routes, minSdk23 and all13 catalog identities are preserved. No manual Camera2 request is injected into CameraX, and public Pro/RAW remain planned. Native adapters live only in the instrumentation APK (`app/src/androidTest/.../advanced/`); core experimental contracts have no default camera caller.

## Manual contract and real adapter

`ManualControlSession` consumes camera/generation-scoped live inventory and evidence of an actually configured isolated session. Synthetic/untrusted inventory is rejected. Admission checks MANUAL_SENSOR-derived bounds, AE OFF and required request keys, frame duration, focus diopters/AF OFF, supported AWB presets and lock availability. Manual exposure rejects EV compensation and AE lock; AWB OFF is not admitted without a coherent color-gains/transform contract. No universal ISO/shutter/Kelvin/focus bounds exist.

A prepared ticket is requested intent, not applied evidence. `ObservedControls` carries the real request sequence and generation. Results classify MATCHED, ADJUSTED, MISSING_RESULT or STALE. A newer request or session invalidation rejects late confirmation. Auto uses a fresh request builder, not a reused manual builder with stale sensor fields.

The test-only `Camera2Fixture` opens an actual CameraDevice and one supported small YUV ImageReader session. `ManualCameraLabTest` executes Auto→Manual→Auto, obtains actual TotalCaptureResult, checks AE mode and observed sensor values, and records adjustments truthfully. Images are drained/closed without exporting scene pixels. Session/device closure is awaited with a bounded deadline; unconfirmed release fails the harness. No public mode, CameraX capability evidence or image-quality claim is produced.

`tools/run_advanced_camera_lab.py` requires an explicit emulator serial, exact AVD and kernel-qemu guard before any disposable install. Package, matching test certificate and source are checked. Only fixed numeric/enum observations are exported. An ephemeral run token filters stale log entries and is discarded from the report. No camera ID, serial, raw timestamp, private path or exception text is exported. Unsupported operations remain NOT RUN; an advertised operation that fails does not become PASS by assumption.

Official references: [Camera2 manual sensor characteristics](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics), [AE OFF semantics](https://developer.android.com/reference/android/hardware/camera2/CameraMetadata), [requested and resulting exposure](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest). A successful request call alone is not observation of its sensor effect.

## Current qualification

Core manual admission, invalidation, observed-value and Auto transition regressions compile and execute on JVM. The adapter/test APK compiles. Native manual execution is pending the separately recorded disposable-emulator run. Physical camera controls, sustained performance, focus sharpness and photographic quality are NOT RUN.

RAW/DNG research and executable fixtures follow in checkpoint D, with separate capability, matching, retention and metadata gates. Nothing here qualifies JPEG+RAW concurrency.

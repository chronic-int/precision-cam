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

## RAW/DNG executable laboratory boundary

`RawLabInventory` admits only a live, camera/generation-scoped RAW capability and an actual listed dimension. Its experimental12.9MP/64MiB limits are resource bounds, not a permanent product maximum. Admission includes two16-bit ImageReader slots and an8MiB reserve; acquired row stride/height/buffer size are checked separately without overflowing arithmetic. Advertisement is not configured/captured evidence.

The test-only RAW route configures a single RAW_SENSOR ImageReader, captures a real TotalCaptureResult, checks request tag, exact sensor/image timestamp and generation, and verifies acquired dimensions. It neither adds RAW to the CameraX session nor claims simultaneous JPEG+RAW support. ImageReader, Image, CameraCaptureSession, CameraDevice and DngCreator have explicit bounded cleanup.

`LabRawStore` first streams sensor bytes to an app-private original, syncs it and verifies readback SHA-256 before recording SENSOR_RETAINED atomically. Genuine DngCreator then writes a private partial DNG using the matching live characteristics/result and RAW image. Header/Exif checks precede rename and PRIVATE_DNG_WRITTEN acknowledgement. Failures preserve the sensor original, partial DNG and failure journal. There is no MediaStore publication, Gallery acknowledgement, disguised JPEG or premature original deletion. Emulator fixture cleanup is a separate explicit test action and never targets real retained media.

`DngHeaderReader` recognizes bounded TIFF/CFA/DNG tags, dimensions and orientation. It rejects a renamed JPEG, truncated directory and malicious offsets/counts. Its tiny registered TIFF header fixture is deliberately not a valid decoded photograph. Header recognition/Exif parsing do not prove every RAW pixel decodes correctly. Full DNG decode, exact pixel/color validation, real sensor calibration, orientation policy beyond the upright virtual fixture and JPEG+RAW concurrent sessions remain separate gates.

The sensor-byte copy is durable, but it does not serialize the complete Android TotalCaptureResult/CameraCharacteristics object graph. Reconstructing a DNG after process death is NOT IMPLEMENTED. Native DngCreator/codec work cannot be forcibly interrupted mid-call; checkpoints detect expired deadlines and preserve originals, but production hard cancellation/process isolation and measured native peak memory require further engineering. No physical thermal safety is inferred from the lab budget.

References: [RAW_SENSOR/DNG requirements](https://developer.android.com/reference/android/hardware/camera2/DngCreator), [Camera2 characteristics and stream configuration](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics). An actual unsupported emulator is reported NOT RUN, not substituted by the header/storage controls.

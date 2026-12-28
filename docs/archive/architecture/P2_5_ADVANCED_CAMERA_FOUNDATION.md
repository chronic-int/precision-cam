# P2.5 isolated advanced camera foundation

The public Photo/Video routes, minSdk23 and all 13 catalog identities are preserved. No manual Camera2 request is injected into CameraX, and public Pro/RAW remain planned. Native adapters live only in the instrumentation APK (`app/src/androidTest/.../advanced/`); core experimental contracts have no default camera caller.

## Manual contract and real adapter

`ManualControlSession` consumes camera/generation-scoped live inventory and evidence of an actually configured isolated session. Synthetic/untrusted inventory is rejected. Admission checks MANUAL_SENSOR-derived bounds, AE OFF and required request keys, frame duration, focus diopters/AF OFF, supported AWB presets and lock availability. Manual exposure rejects EV compensation and AE lock; AWB OFF is not admitted without a coherent color-gains/transform contract. No universal ISO/shutter/Kelvin/focus bounds exist.

A prepared ticket is requested intent, not applied evidence. `ObservedControls` carries the real request sequence and generation. Results classify MATCHED, ADJUSTED, MISSING_RESULT or STALE. Required absent WB/focus/lock metadata is MISSING_RESULT, not an adjustment; requested frame duration and EV also require observed values. Supported locks must confirm both lock and unlock transitions. A newer request or session invalidation rejects late confirmation. Auto uses a fresh request builder, not a reused manual builder with stale sensor fields.

The test-only `Camera2Fixture` opens an actual CameraDevice and one supported small YUV ImageReader session. `ManualCameraLabTest` executes Auto→Manual→Auto, obtains actual TotalCaptureResult, checks AE mode and observed sensor values, and records adjustments truthfully. Images are drained/closed without exporting scene pixels. Session/device closure is awaited with a bounded deadline; unconfirmed release fails the harness. No public mode, CameraX capability evidence or image-quality claim is produced.

`tools/run_advanced_camera_lab.py` requires an explicit emulator serial, exact AVD and kernel-qemu guard before any disposable install. Package, matching test certificate and source are checked. Only fixed numeric/enum observations are exported. An ephemeral run token filters stale log entries and is discarded from the report. No camera ID, serial, raw timestamp, private path or exception text is exported. Unsupported operations remain NOT RUN; an advertised operation that fails does not become PASS by assumption.

Official references: [Camera2 manual sensor characteristics](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics), [AE OFF semantics](https://developer.android.com/reference/android/hardware/camera2/CameraMetadata), [requested and resulting exposure](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest). A successful request call alone is not observation of its sensor effect.

## Current qualification

Core manual admission, invalidation, observed-value and Auto transition regressions compile and execute on JVM. The adapter/test APK compiles. At ec9e6cfaf780d81f984985764334eda196a248bc the Windows API29 fixture executed actual Auto/Manual/Auto on both virtual cameras: requested/observed ISO100 and1,000,000ns exposure matched, and Auto AE was restored. This is virtual request/result mechanics, not physical camera or quality qualification. Final source ecbe626804974621cb32f7538108371c5e927d03 has a separate CI gate recorded in the runtime report. Physical controls, sustained performance, focus sharpness and photographic quality are NOT RUN.

The native adapter is deliberately a narrow test harness: Auto/manual sensor values, optional advertised AF OFF/focus, AWB AUTO and advertised locks. Other WB presets and nonzero EV application remain unqualified by the native sequence. The stricter final adapter reads frame duration and EV from CaptureResult; final native results are recorded separately in the runtime report. ADJUSTED is an observation of a difference, not photographic approval. Nothing here qualifies JPEG+RAW concurrency.

## RAW/DNG executable laboratory boundary

`RawLabInventory` admits only a live, camera/generation-scoped RAW capability and an actual listed dimension. Its experimental12.9MP/64MiB limits are resource bounds, not a permanent product maximum. Admission includes two 16-bit ImageReader slots and an 8MiB reserve; acquired row stride/height/buffer size are checked separately without overflowing arithmetic. Advertisement is not configured/captured evidence.

The test-only RAW route configures a single RAW_SENSOR ImageReader, captures a real TotalCaptureResult, checks request tag, exact sensor/image timestamp and generation, and verifies acquired dimensions. It neither adds RAW to the CameraX session nor claims simultaneous JPEG+RAW support. ImageReader, Image, CameraCaptureSession, CameraDevice and DngCreator have explicit bounded cleanup.

`LabRawStore` first streams sensor bytes to an app-private original, syncs it and verifies readback SHA-256 before recording SENSOR_RETAINED atomically. Genuine DngCreator then writes a private partial DNG using the matching live characteristics/result and RAW image. Header/Exif checks precede rename and PRIVATE_DNG_WRITTEN acknowledgement. Failures preserve the sensor original, partial DNG and failure journal. There is no MediaStore publication, Gallery acknowledgement, disguised JPEG or premature original deletion. Emulator fixture cleanup is a separate explicit test action and never targets real retained media.

`DngHeaderReader` recognizes bounded TIFF/CFA/DNG tags, dimensions and orientation. It rejects a renamed JPEG, truncated directory and malicious offsets/counts. Its tiny registered TIFF header fixture is deliberately not a valid decoded photograph. Header recognition/Exif parsing do not prove every RAW pixel decodes correctly. Full DNG decode, exact pixel/color validation, real sensor calibration, orientation policy beyond the upright virtual fixture and JPEG+RAW concurrent sessions remain separate gates.

The sensor-byte copy is durable, but it does not serialize the complete Android TotalCaptureResult/CameraCharacteristics object graph. Reconstructing a DNG after process death is NOT IMPLEMENTED. Native DngCreator/codec work cannot be forcibly interrupted mid-call; checkpoints detect expired deadlines and preserve originals, but production hard cancellation/process isolation and measured native peak memory require further engineering. No physical thermal safety is inferred from the lab budget.

References: [RAW_SENSOR/DNG requirements](https://developer.android.com/reference/android/hardware/camera2/DngCreator), [Camera2 characteristics and stream configuration](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics). An actual unsupported emulator is reported NOT RUN, not substituted by the header/storage controls.

## Source and explicit unresolved work

Executable handoff: `ecbe626804974621cb32f7538108371c5e927d03`, branch `p1/codex-camera-runtime`. No dependency, minSdk or public mode activation change. The normal CameraX binding never calls this Camera2 adapter.

| Layer | Actual source | Boundary |
| --- | --- | --- |
| Typed manual contracts | `core/contracts/src/main/kotlin/com/precisioncam/core/experimental/ManualControl.kt` | Request admission and observed result classification, no camera operation |
| Typed RAW/header contracts | `core/contracts/src/main/kotlin/com/precisioncam/core/experimental/RawLab.kt` | Resource/pairing/header checks, no decoded image-quality assertion |
| Native isolated session | `app/src/androidTest/kotlin/com/precisioncam/app/advanced/Camera2Fixture.kt` | Test APK only, exclusive device/session/reader with bounded close |
| Manual execution | `app/src/androidTest/kotlin/com/precisioncam/app/advanced/ManualCameraLabTest.kt` | Real supported CaptureRequests and TotalCaptureResult; unsupported is NOT RUN |
| RAW execution/retention | `app/src/androidTest/kotlin/com/precisioncam/app/advanced/RawCameraLabTest.kt`, `LabRawStore.kt` | Real DngCreator only after eligible RAW image/result; authored failure fixture is explicitly not RAW pixels |
| Native gate | `tools/run_advanced_camera_lab.py` | Explicit emulator/qemu/AVD, package/signature/source guards; run-token-filtered numeric diagnostics |

The Windows API29 fixture advertises zero RAW sizes for both cameras. Actual RAW acquisition is therefore NOT RUN, while the independent authored-byte writer-failure retention test PASS is useful storage evidence only. Full DNG decoding and color/pixel calibration need a legitimately generated compatible DNG fixture or an authorized RAW-capable device; a TIFF header cannot replace it. Production process-death recovery also needs durable complete metadata, directory/rename power-loss policy, cancellation isolation and admission accounting for real native peak memory. Do not promote the laboratory journal as production-qualified recovery.

Auto/manual transitions are serialized in the synchronous harness, not a completed production asynchronous control service. The core ticket rejects late requests/generations, but a future real controller must serialize dispatch, propagate cancellation and confirm each requested field, including frame duration and WB/AE interactions. Preserve default Photo/Video independently and create new generation/session evidence for any eventual experimental route. No decorative ISO/shutter/Kelvin dials are enabled.

A future production controller must also qualify request-key availability for each optional focus/WB/lock field, use a real process/session generation allocator and serialize Auto/manual changes. The current synchronous fixture is a closed test context, not a production session-generation service.

## Component fixture isolation

The Gallery component regression uses the existing AndroidX ComponentActivity as a camera-free host. It is declared non-exported only in Lab/LabP23 manifests, with no launcher or production camera route. Debug and controlled internal-testing variants have no such host. The component and its callbacks/data remain test code; actual Photo/Video integration tests still launch MainActivity and keep every capture/publication/decode assertion. No new library or permission was added.

The first five-case Windows FD sequence had four failures and an observed 16MiB managed heap at the video assertion. It is retained as FAIL, not retrospectively converted to an emulator PASS/defect attribution. Gallery startup on MainActivity was unnecessary engine work, but is not established as the cause of that run. A separate missing-URI fixture cleanup bug attempted a second delete of an already deleted row; the corrected fixture owns no remaining row after successful deletion. Application memory gates were not relaxed.

The final Windows 2GiB guest replay also returned 1 PASS/4 FAIL with a 16MiB process maximum despite a512m guest heap property. Publication fixtures failed before qualifying the component/decoder assertions. It remains an open environment/qualification discrepancy; application budgets were not increased and those failures are preserved. Final Linux CI results are separate.

## Final exact-source native results

At `ecbe626804974621cb32f7538108371c5e927d03`, CI40028721313 executed 2 advanced cases successfully and excluded 1 actual RAW case for unsupported virtual inventory. Both camera ordinals observed requested ISO100, exposure1,000,000ns and frame duration33,333,333ns exactly; Auto AE/WB and supported unlocks were confirmed. The authored RAW-writer failure fixture preserved its original/partial output. Neither result qualifies physical photography or production recovery.

The overall laboratory workflow is FAIL because the third required Obsidian repetition reached 240s at landscape:resume; the independent advanced PASS does not override that gate. The full camera suite passed 37 cases with 1 legacy exclusion; two additional repetitions passed. No final native-gated APK was uploaded. See the runtime report and final-native-ci.json for exact hashes, preserved failures and thread samples. Keep the advanced code isolated and public Pro/RAW disabled.

# ADR 0003: Two physical modules; measured native work later

Date: 2026-10-19. Status: accepted for P0.

Choose app plus core:contracts. Keep device/camera/processing/neural/video/
performance as separate Kotlin packages in the core JVM module. This makes
capability rules testable without Android SDK/device setup while preserving
dependency direction. The smaller layout is an explicit adjustment to Prompt A's
suggested module list: six empty libraries would add configuration and dependency
cost without proving additional behavior.

Split physical Android modules when P1 adapters need CameraX/platform dependencies;
preserve the pure contract module. UI imports contract state, never image buffers
or native runtime instances. feature/camera-ui remains uncreated and reserved.

No C++, NDK, CMake, vendor SDK or native ABI packaging in P0. Profile an actual
implemented workload and equivalent Kotlin/simple reference before adding JNI.
Record frame size, copies, peak native/managed/GPU memory, p50/p95 time, energy,
thermal behavior and output tolerance. Require a measurable benefit that exceeds
copy/JNI overhead and supports required ABIs/page-size rules for the release.

Cost: a single core module cannot enforce package boundaries as strongly as
separate modules. Keep imports directed and review them; split before heavy
implementation grows. The present core depends only on standard library/JDK,
and its tests cannot certify Android camera compatibility.

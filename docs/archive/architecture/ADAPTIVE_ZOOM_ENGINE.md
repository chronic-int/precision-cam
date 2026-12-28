# Adaptive zoom control — R1

This is experimental P2.5 engineering. Public launch is reserved for P5. The main application identity, minSdk23, Natural JPEG and Video remain independent of future processing and high-resolution laboratories.

## Separate intent, observation and acknowledgement

`ConflatedZoom` in `core/contracts/.../camera/ConflatedZoom.kt` owns one current-generation requested ratio, one pending target and one current submitted command. `CameraZoomController` is the main-executor CameraX adapter. `ZoomControlState` separates requested, observed and confirmed ratios, pending work and a typed failure.

CameraX updates ZoomState before asynchronous camera application finishes. The latest successful CameraControl future, whose completion represents the repeating-result acknowledgement, advances the confirmed ratio. An observation alone does not. Neither signal proves physical lens routing, sharpness or rendered-frame presentation. [Official CameraControl contract](https://developer.android.com/reference/androidx/camera/core/CameraControl).

## Dispatch and ownership

Input overwrites the single pending target. A single timer submits at an initially32ms cadence; acknowledged latency adjusts it within16–100ms. A new command need not await its predecessor. Superseded completions cannot change intent or confirmed state, and expected supersession cancellation is counted separately from a current command failure. The four-second latest-command timeout is unchanged; it records failure without an automatic retry.

CameraX owns its requests and futures. Cancelling its future is documented as a no-op, so release invalidates our engine and removes the observer/timer rather than pretending to abort camera hardware. The existing CameraX owner closes its use cases. Camera/session changes allocate fresh evidence and a fresh zoom engine; old callbacks are ignored.

Pinch uses `setZoomRatio`. The slider and accessible progress action use `setLinearZoom` with reciprocal-ratio FOV mapping, not a linear interpolation of ratio endpoints. Ratio steppers change intent by0.1× within the actual verified range. The thumb can show intent; the numeric applied feedback retains the last acknowledgement. No preview stretching, optical badges, manufactured lens thresholds or unmeasured thermal ratio limits are added.

Zoom does not set the shared focus/EV `controlsBusy` flag. Permission, foreground, live preview, thermal, storage and photo-exposure guards remain. STARTING/FINALIZING Video rejects control dispatch; active/paused Video retains bounded zoom where the bound camera has verified zoom. A still exposure checks authoritative pending zoom work, including the interval before Compose receives its coalesced update. Camera switching can invalidate zoom without waiting on an obsolete command.

## UI and measurement

`FluidZoomControl` provides an FOV slider, ratio steppers, separate pending/error feedback and localized accessibility text. Its panel scrolls within a bounded height; in landscape it overlays the viewfinder rather than consuming the shutter rail. No error is hidden by a loading animation.

Diagnostics retain aggregate counts and at most64 latency samples per category: input→command, command→ZoomState and command→repeating acknowledgement. There are no raw pointer coordinates, persistent camera identifiers or absolute times. Input latency covers the latest coalesced target, not discarded samples. Existing preview-result and UI callback cadence measurements remain independent proxies; they are not displayed-frame timings.

JVM cases cover dense input, reversal, mapping, clamping, supersession, timeout and generation invalidation. `ZoomRuntimeTest` drives actual CameraX controls on an explicitly guarded emulator, checks that shared busy state remains independent, and exercises switching/backgrounding. Existing VideoRuntimeTest continues to exercise zoom during recording. Final commands, counts, failed runs and source SHAs belong in the refinement report. Physical pinch feel, slider smoothness, optical routing and phone latency are NOT RUN.

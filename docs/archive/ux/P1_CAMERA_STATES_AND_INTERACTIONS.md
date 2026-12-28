# Precision Cam — P1 State-to-Screen Contracts & Interaction Flows

**Document status:** P1 UX Flow & State Machine Contract — Implementation Ready (Agent B — Antigravity)
**Version:** 1.0 — 2026-10-19
**Branch:** `p1/antigravity-camera-ux` (Started from approved P0 SHA `5030c2648eedda8e81121e0ebd9c9cfcb7878990`)
**Owner:** Antigravity (UX Design & Quality Assurance Lead)
**Technical Lead:** Codex (`P1 — Real Camera Foundation`)
**Authoritative Kotlin Contracts Referenced:**
- [CameraState.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt) (`CameraState`, `PreviewLifecycle`, `ExposureState`, `ProcessingState`, `MediaSavingState`, `RecoveryState`, `PhotoState`, `VideoState`, `CameraEvent`, `CameraEffect`, `CameraTransition`, `CameraReducer`)
- [CaptureSession.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CaptureSession.kt) (`CameraError`, `AppliedProcessing`, `CaptureOutcome`, `CaptureSession`)
- [PhotoPolicy.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt) (`StillOutput`, `PhotoPipeline`, `UnavailableReason`, `FallbackReason`, `PhotoDecision`, `PhotoPolicy`)
- [Capabilities.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt) (`Support`, `EvidenceOrigin`, `Facing`, `HardwareLevel`, `Feature`, `OutputFormat`, `StreamRole`, `DynamicRange`, `ExtensionMode`, `SensorMode`, `InvalidationReason`, `SessionGeneration`, `InvalidatedGeneration`, `CapabilityEvidence`, `StreamSpec`, `FrameRateRange`, `SessionSettings`, `SessionConfiguration`, `SessionVerification`, `SessionCombination`, `VideoProfile`, `CameraCapabilities`, `CapabilityProbe`)
- [Controls.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt) (`VerifiedControl`, `ZoomCapability`, `FocusType`, `FocusCapability`, `EvStep`, `ExposureCompensation`, `ManualExposure`, `PhysicalLensRoute`, `ControlCapabilities`)
- [MediaOutcome.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/media/MediaOutcome.kt) (`MediaUri`, `MediaKind`, `RetentionLocation`, `PublishedMedia`, `RecoverableMedia`, `MediaOutput`, `PrivateMediaInventory`)
- [WorkloadBudget.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt) (`ThermalState`, `ResourceLimit`, `ProcessingCost`, `WorkloadBudget`)

---

## 1. Contract-to-UI Binding Architecture

### 1.1 Orthogonal State Model (`CameraState.kt`)
Precision Cam's UI never flattens camera state into a single enum. Instead, the P1 Compose screen observes an immutable UI state snapshot combining:
1. **`state: CameraState`** reduced deterministically by `CameraReducer.reduce(state: CameraState, event: CameraEvent): CameraTransition`:
   - `preview: PreviewLifecycle` (`CLOSED`, `AWAITING_PERMISSION`, `DISCOVERING`, `BINDING`, `ACTIVE`, `SUSPENDED`, `ERROR`)
   - `foreground: Boolean`
   - `permissionGranted: Boolean`
   - `photo: PhotoState` (`id: String?`, `exposure: ExposureState`, `processing: ProcessingState`, `saving: MediaSavingState`, `applied: AppliedProcessing`, `outcome: CaptureOutcome?`, computed `busy: Boolean`)
   - `video: VideoState` (`id: String?`, `phase: RecordingState`, `interruption: RecordingError?`, `result: RecordingResult?`, computed `busy: Boolean` — always `IDLE` in P1)
   - `recovery: RecoveryState` (`NONE`, `PERMISSION_REQUIRED`, `RETRY_AVAILABLE`, `USER_ACTION_REQUIRED`, `COOLING_DOWN`)
   - `retriesRemaining: Int` (defaults to `1`)
   - `releaseAfterFinalization: Boolean`
   - `thermalBlocked: Boolean`
   - `generation: SessionGeneration?` (`cameraId: String`, `processNonce: String`, `number: Long`)
   - `recoveryError: CameraError?` (`PERMISSION_REVOKED`, `CAMERA_BUSY`, `CAMERA_DISCONNECTED`, `BIND_FAILED`, `CAPTURE_FAILED`, `STORAGE_FULL`, `SAVE_FAILED`, `THERMAL_LIMIT`, `CANCELLED`)
2. **`capabilities: CameraCapabilities?`** produced by `CapabilityProbe.inspect(generation: SessionGeneration)` for the active camera and verified upon session bind (`Support.VERIFIED`, `EvidenceOrigin.DEVICE_OBSERVATION`).
3. **`decision: PhotoDecision`** computed by:
   ```kotlin
   PhotoPolicy.select(
       camera = capabilities,
       current = currentGeneration,
       permissionGranted = state.permissionGranted,
       output = StillOutput.JPEG,
       profile = requestedProfile, // PhotoProfile.NATURAL by default in P1
       budget = currentWorkloadBudget,
       recipes = emptyList(),      // Empty in P1
       runtime = null,             // Null in P1
   )
   ```
4. **`inventory: PrivateMediaInventory`** (`retained: List<RecoverableMedia>`, computed `unexportedPrivateMediaCount: Int`) maintained by the P1 Media Repository.

---

## 2. Master State-to-Screen Mapping Table

| # | Scenario / State | `CameraState.preview` | `CameraState.recovery` & `recoveryError` | `CameraState.photo` (`busy` / `saving` / `outcome`) | `PhotoDecision` Result | Zone 2 Viewfinder Stage | Zone 1 Top Bar & Zone 4 Capture Deck |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **S-01** | Cold Process Start | `CLOSED` | `NONE` / `null` | `IDLE` (`busy = false`) | Not yet evaluated (`generation == null`) | Neutral `CamSurfaceBase` (`#FF0B0D0C`) with `1.dp` `CamBorderHairline` | All controls `DISABLED` (`#FF68736D`) |
| **S-02** | Permission Needed / Refused | `AWAITING_PERMISSION` | `PERMISSION_REQUIRED` / `PERMISSION_REVOKED` | `IDLE` (`busy = false`) | `Unavailable(CAMERA_PERMISSION)` | `CamScrimHeavy` + **Permission Rationale Card** (`[ Grant Camera Access ]` or `[ Open App Settings ]`) | Shutter `DISABLED`; Gallery slot `AVAILABLE` (read-only system picker/viewer); Info/Privacy sheet `AVAILABLE` |
| **S-03** | Capability Probing | `DISCOVERING` | `NONE` / `null` | `IDLE` (`busy = false`) | `Unavailable(OUTPUT_NOT_VERIFIED)` until baseline verified | `CamSurfaceBase` frame; `"Inspecting camera capabilities…"` pill appears if `> 200ms` | Shutter `DISABLED`; Flash/Zoom/Switch hidden until probe completes |
| **S-04** | Session Binding | `BINDING` | `NONE` / `null` | `IDLE` (`busy = false`) | `Available(BASELINE_JPEG, ...)` once session verified | `150ms` frosted cross-dissolve (on switch) or dark frame (cold start) | Controls populated from `CameraCapabilities`; Shutter `DISABLED` until `PreviewStarted(generation)` |
| **S-05** | Live Viewfinder Ready | `ACTIVE` | `NONE` / `null` | `IDLE` (`busy = false`) | `Available(BASELINE_JPEG, session, requestedProfile, plannedProfile = NATURAL, recipe = null, fallbackReasons)` | Live `PreviewView` (`ScaleType.FIT_CENTER`), active tap AF/AE (`controls.focus`) & zoom (`controls.zoom`, `controls.physicalRoutes`) | Shutter `AVAILABLE` (`#FFF2F5F3`); Flash (`supports(FLASH, current)`), Switch (`>= 2` cams), Gallery `AVAILABLE` |
| **S-06** | Sensor Exposure Active | `ACTIVE` | `NONE` / `null` | `exposure = EXPOSING`, `saving = IDLE` (`busy = true`) | `Available(BASELINE_JPEG, ...)` | Live `PreviewView` continues; `"Capturing — hold steady"` pill if `> 150ms` | Shutter `BUSY` (inner disc `85%` `#FFB4D6BE`); Top bar & Camera Switch locked during sensor read |
| **S-07** | Exposure Done, Saving in Flight | `ACTIVE` | `NONE` / `null` | `exposure = COMPLETE`, `processing = COMPLETE`, `saving = WRITING` (`busy = true`) | `Available(BASELINE_JPEG, ...)` | `90ms` `1.5.dp` inset border pulse on `ExposureCompleted`; **live `PreviewView` continues uninterrupted** | Shutter `BUSY` (`40%` alpha disc); Gallery slot shows `2.dp` `CamAccentVerified` circular progress arc |
| **S-08** | Capture Published to Gallery | `ACTIVE` | `NONE` / `null` | `saving = PUBLISHED`, `outcome = CaptureOutcome.Published(media, AppliedProcessing(NATURAL))` (`busy = false`) | `Available(BASELINE_JPEG, ...)` | Live `PreviewView` ready for immediate next shot | Shutter `AVAILABLE`; Gallery slot animates in new thumbnail + `600ms` `CamAccentVerified` checkmark |
| **S-09** | Capture Retained Privately | `ACTIVE` | `NONE` / `null` | `saving = RECOVERABLE`, `outcome = CaptureOutcome.Retained(media)` (`busy = false`) | `Available(BASELINE_JPEG, ...)` | Live `PreviewView` + top amber banner: `[ ⚠️ {N} Retained Privately · Tap to Export ]` | Shutter `AVAILABLE`; Gallery slot shows amber archive badge (`#FFE5A93C`); tap opens SAF Export Sheet |
| **S-10** | Capture or Save Failed | `ACTIVE` | `NONE` / `null` | `saving = FAILED`, `outcome = CaptureOutcome.Failed(error)` (`busy = false`) | `Available(BASELINE_JPEG, ...)` | Live `PreviewView` + inline red/amber error banner above Zone 3 (`STORAGE_FULL`, `SAVE_FAILED`, `CAPTURE_FAILED`) | Shutter `AVAILABLE`; Gallery slot shows red `!` badge; tap opens Save Recovery Sheet |
| **S-11** | Transient Camera Error (`retriesRemaining > 0`) | `ERROR` | `RETRY_AVAILABLE` / `CAMERA_DISCONNECTED`, `CAMERA_BUSY`, or `BIND_FAILED` | `IDLE` or `FAILED(CANCELLED)` | `Unavailable(STALE_GENERATION)` | `CamScrimHeavy` + **Error Recovery Panel** with primary CTA **`[ Try Again ]`** (`CameraEvent.Retry`) | Shutter `DISABLED`; Camera Switch `AVAILABLE` (if `>= 2` cameras so user can switch away from broken lens) |
| **S-12** | Terminal Camera Error (`retriesRemaining == 0`) | `ERROR` | `USER_ACTION_REQUIRED` / `CAMERA_DISCONNECTED`, `CAMERA_BUSY`, or `BIND_FAILED` | `IDLE` or `FAILED(CANCELLED)` | `Unavailable(STALE_GENERATION)` | `CamScrimHeavy` + **Action Required Panel** explaining retry exhaustion; offers `[ Switch Camera ]` or `[ Reopen Camera Session ]` | Shutter `DISABLED`; Gallery & Settings `AVAILABLE` |
| **S-13** | App Backgrounded | `SUSPENDED` | Preserved (`NONE` or prior) | If `EXPOSING`: `FAILED(CANCELLED)`. If `WRITING`: **continues in background** | `Unavailable(STALE_GENERATION)` | Camera released (`CameraEffect.RELEASE_CAMERA`); neutral dark cover in recents | All interactive camera controls suspended until foreground `Open` |
| **S-14** | Thermal Critical Lockout | `SUSPENDED` | `COOLING_DOWN` / `THERMAL_LIMIT` (`thermalBlocked = true`) | If `EXPOSING`: `FAILED(CANCELLED)`. If `WRITING`: completes save | `Unavailable(CRITICAL_THERMAL)` | `CamScrimHeavy` + **Thermal Safety Cooldown Card**: *"Device temperature is critical. Camera paused to protect your phone."* | Shutter, Switch, and Retry `DISABLED` (`thermalBlocked == true` blocks `Open` and `Retry`) |
| **S-15** | Thermal Clearance Restored | `SUSPENDED -> DISCOVERING -> BINDING -> ACTIVE` | `NONE` (or restored `RETRY_AVAILABLE` / `USER_ACTION_REQUIRED`) | `IDLE` (`busy = false`) | Re-evaluated on new `Open` generation | Cooldown card dismisses; coordinator dispatches `Open` to resume live preview | Controls re-enabled once `PreviewStarted(generation)` arrives |
| **S-16** | Zero Supported Cameras | `ERROR` | `USER_ACTION_REQUIRED` / `BIND_FAILED` | `IDLE` (`busy = false`) | `Unavailable(OUTPUT_NOT_VERIFIED)` | `CamScrimHeavy` + **No Compatible Camera Card**: *"No usable camera hardware was detected on this device."* + `[ Retry Detection ]` | Shutter & Switch `DISABLED`; Gallery & Diagnostic Info `AVAILABLE` |

---

## 3. Detailed Specification of the 16 Required P1 User Flows

```mermaid
stateDiagram-v2
    [*] --> CLOSED
    CLOSED --> AWAITING_PERMISSION : 1. Open(permissionGranted=false, gen0)
    AWAITING_PERMISSION --> AWAITING_PERMISSION : 2/3. Refusal / Permanent Denial (Retry rejected)
    AWAITING_PERMISSION --> DISCOVERING : 4. Open(permissionGranted=true, gen0)
    CLOSED --> DISCOVERING : 4. Open(permissionGranted=true, gen0)
    DISCOVERING --> BINDING : 5. ProbeCompleted(gen0)
    BINDING --> ACTIVE : 6. PreviewStarted(gen0)
    ACTIVE --> ACTIVE : 7. Shutter(id) -> ExposureCompleted -> SaveStarted
    ACTIVE --> ACTIVE : 8. MediaPublished(id, PublishedMedia)
    ACTIVE --> ACTIVE : 9. MediaRetained(id, RecoverableMedia)
    ACTIVE --> ACTIVE : 10. PhotoFailed(id, STORAGE_FULL / SAVE_FAILED)
    DISCOVERING --> ERROR : 11/16. CameraFailed(BIND_FAILED / CAMERA_DISCONNECTED)
    BINDING --> ERROR : 11. CameraFailed(BIND_FAILED / CAMERA_BUSY)
    ACTIVE --> ERROR : 11. CameraFailed(CAMERA_DISCONNECTED / CAMERA_BUSY)
    ERROR --> DISCOVERING : 11. Retry [retriesRemaining > 0 && !thermalBlocked]
    ACTIVE --> DISCOVERING : 12. Camera Switch -> Open(true, gen+1) [when !photo.busy]
    ACTIVE --> SUSPENDED : 13. Backgrounded [gen.invalidate(SURFACE_RECREATED)]
    ACTIVE --> SUSPENDED : 14. CriticalThermal / CameraFailed(THERMAL_LIMIT) -> COOLING_DOWN
    SUSPENDED --> DISCOVERING : 15. ThermalRecovered -> Open(true, currentGen)
```

### Flow 1: First Launch Without Permission
- **Trigger & Preconditions:** User launches `com.precisioncam.app.MainActivity` for the first time (`ContextCompat.checkSelfPermission(CAMERA) != PERMISSION_GRANTED`). Coordinator allocates a fresh `processNonce` and initial `SessionGeneration(cameraId = defaultCameraId, processNonce = nonce, number = 0L)`.
- **Reducer Transition:**
  - Coordinator dispatches `CameraEvent.Open(permissionGranted = false, generation = gen0)`.
  - `CameraReducer.reduce` returns `CameraTransition.Accepted` with:
    - `preview = PreviewLifecycle.AWAITING_PERMISSION`
    - `foreground = true`, `permissionGranted = false`
    - `recovery = RecoveryState.PERMISSION_REQUIRED`, `recoveryError = CameraError.PERMISSION_REVOKED`
    - `generation = gen0`
    - `effects = setOf(CameraEffect.INVALIDATE_CAPABILITIES)`
- **`PhotoPolicy` Evaluation:** `PhotoPolicy.select(...)` returns `PhotoDecision.Unavailable(UnavailableReason.CAMERA_PERMISSION)`.
- **User-Visible Behavior:**
  - Zone 2 displays the **Camera Permission Card** over `CamScrimHeavy`:
    - **Title (`CamDisplayHero`):** `"Camera Access Required"`
    - **Body (`CamBodyPrimary`):** `"Precision Cam processes photos locally on your device with zero network access. Grant camera permission to enable the live viewfinder and capture photos."`
    - **Primary CTA:** **`[ Grant Camera Access ]`** (`48.dp` minimum height, `CamAccentVerified` fill `#FFB4D6BE`, dark ink `#FF0B0D0C`).
  - Zone 4 Shutter is `DISABLED` (`#FF68736D`).
- **TalkBack Announcement:** `"Camera access required. Grant camera permission to enable the live viewfinder. Button: Grant Camera Access."`

### Flow 2: Permission Refusal (Single Denial, Rationale Available)
- **Trigger & Preconditions:** User taps `[ Grant Camera Access ]`, sees the Android system permission dialog, and selects **Deny** (`shouldShowRequestPermissionRationale(CAMERA) == true`).
- **Reducer Transition:**
  - State remains `PreviewLifecycle.AWAITING_PERMISSION` (`permissionGranted = false`, `recovery = RecoveryState.PERMISSION_REQUIRED`, `recoveryError = CameraError.PERMISSION_REVOKED`).
  - Note: Any attempt to dispatch `CameraEvent.Retry` while `!state.permissionGranted` is rejected by `CameraReducer` (`CameraTransition.Rejected("Event is stale or invalid for the current operation")`).
- **User-Visible Behavior:**
  - **Strict Anti-Loop Rule:** The app **never** automatically re-triggers the system permission prompt on `onResume` after a refusal.
  - The Permission Card updates its subtitle to explain why the camera cannot start without permission and keeps **`[ Grant Camera Access ]`** available for an explicit user tap.
- **TalkBack Announcement:** `"Camera permission denied. Live viewfinder remains disabled until camera access is granted."`

### Flow 3: Permanent Permission Denial (`"Don't ask again"` / System Blocked)
- **Trigger & Preconditions:** User denies `CAMERA` permission twice or dismisses the OS prompt with `"Don't ask again"` (`!permissionGranted && !shouldShowRequestPermissionRationale(CAMERA)` after a permission request).
- **Reducer & Coordinator Transition:**
  - State remains `PreviewLifecycle.AWAITING_PERMISSION` (`RecoveryState.PERMISSION_REQUIRED`).
  - When the user taps **`[ Open App Settings ]`**, the activity transitions to background (`CameraEvent.Backgrounded` -> `PreviewLifecycle.SUSPENDED`, `generation` invalidated via `InvalidationReason.SURFACE_RECREATED` to `number + 1`).
  - When the user grants `CAMERA` in Android Settings and presses Back to return to Precision Cam, `onResume` detects `permissionGranted == true` and dispatches `CameraEvent.Open(permissionGranted = true, generation = state.generation)`.
- **User-Visible Behavior:**
  - Primary CTA on the Permission Card switches from `[ Grant Camera Access ]` to **`[ Open App Settings ]`** (`Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for `package:com.precisioncam.app`).
  - Secondary step text: `"In Android Settings, tap Permissions → Camera → Allow only while using the app, then return here."`
  - Upon return with permission granted, the viewfinder starts automatically without requiring an app restart.
- **TalkBack Announcement:** `"Camera permission is blocked in system settings. Double tap Open App Settings to allow camera access."`

### Flow 4: Camera Discovery (`PreviewLifecycle.DISCOVERING`)
- **Trigger & Preconditions:** `permissionGranted == true`, `!state.video.busy`, `!state.thermalBlocked`, `state.preview in {CLOSED, SUSPENDED, AWAITING_PERMISSION}`, and valid `SessionGeneration` (`gen`).
- **Reducer Transition:**
  - Coordinator dispatches `CameraEvent.Open(permissionGranted = true, generation = gen)`.
  - `CameraReducer.reduce` validates `previous.processNonce == gen.processNonce`, `gen.number >= previous.number`, and `(previous.cameraId == gen.cameraId || gen.number > previous.number)` and returns `Accepted`:
    - `preview = PreviewLifecycle.DISCOVERING`
    - `foreground = true`, `permissionGranted = true`
    - `recovery = RecoveryState.NONE`, `recoveryError = null`, `generation = gen`
    - `effects = setOf(CameraEffect.INVALIDATE_CAPABILITIES)`
- **Adapter Execution:** Coordinator clears any stale cached session proofs and invokes `CapabilityProbe.inspect(gen)` to inspect Camera2 `CameraCharacteristics` ranges, flash availability, focus type (`FIXED` vs `VARIABLE`), EV step (`EvStep`), zoom bounds (`ZoomCapability`), physical lens routes (`PhysicalLensRoute`), and candidate `Preview + JPEG` stream sizes for `gen.cameraId`.
- **User-Visible Behavior:**
  - Zone 2 shows the `CamSurfaceBase` 4:3 frame. If discovery exceeds `200ms`, displays `"Inspecting camera capabilities…"`.
  - Zone 4 Shutter remains `DISABLED` (`#FF68736D`).

### Flow 5: Preview Binding (`PreviewLifecycle.BINDING`)
- **Trigger & Preconditions:** `CapabilityProbe.inspect(gen)` completes while `state.preview == PreviewLifecycle.DISCOVERING && state.generation == gen`.
- **Reducer Transition:**
  - Coordinator dispatches `CameraEvent.ProbeCompleted(generation = gen)`.
  - `CameraReducer.reduce` transitions `preview = PreviewLifecycle.BINDING` (stale `ProbeCompleted` with mismatched `generation` returns `CameraTransition.Rejected`).
- **Adapter Execution:**
  - CameraX `ProcessCameraProvider.bindToLifecycle` binds `Preview` (`OutputFormat.PRIVATE_PREVIEW`) + `ImageCapture` (`OutputFormat.JPEG`) at the negotiated supported 4:3 resolution.
  - Once `bindToLifecycle` succeeds, the adapter records `SessionVerification(configuration, CapabilityEvidence(Support.VERIFIED, source = "CameraX.bindToLifecycle", origin = EvidenceOrigin.DEVICE_OBSERVATION, generation = gen))` so `camera.baselineStillSession(OutputFormat.JPEG, gen)` returns the verified `SessionCombination`.
- **User-Visible Behavior:**
  - Zone 1 and Zone 2 controls (Flash if `camera.supports(Feature.FLASH, gen)`, Zoom/Lens pills from `controls.zoom` / `controls.physicalRoutes`, Camera Switch if `>= 2` cameras) populate into their positions.
  - **Shutter remains `DISABLED`** until the first live frame is actually rendered on the viewfinder surface.

### Flow 6: Successful First Frame (`PreviewLifecycle.ACTIVE`)
- **Trigger & Preconditions:** `PreviewView.previewStreamState` emits `PreviewStreamState.STREAMING` (first real sensor frame rendered on surface) while `state.preview == PreviewLifecycle.BINDING && state.generation == gen && state.foreground && state.permissionGranted`.
- **Reducer Transition:**
  - Coordinator dispatches `CameraEvent.PreviewStarted(generation = gen)`.
  - `CameraReducer.reduce` transitions to:
    - `preview = PreviewLifecycle.ACTIVE`
    - `recovery = RecoveryState.NONE`, `recoveryError = null`
- **`PhotoPolicy` Evaluation:**
  - `PhotoPolicy.select(camera, gen, permissionGranted = true, StillOutput.JPEG, PhotoProfile.NATURAL, budget)` returns `PhotoDecision.Available(pipeline = PhotoPipeline.BASELINE_JPEG, session = verifiedBaseline, requestedProfile = PhotoProfile.NATURAL, plannedProfile = PhotoProfile.NATURAL, recipe = null, fallbackReasons = emptySet())`.
- **User-Visible Behavior:**
  - Cross-dissolve scrim clears (`120ms`); live 4:3 camera preview streams at negotiated frame rate (`30 fps` target).
  - Zone 4 Shutter transitions to `AVAILABLE` (`#FFF2F5F3` outer ring and solid white inner disc).
  - Tap-to-focus/AE, pinch-to-zoom, EV compensation, Flash toggle, and Camera Switch are `AVAILABLE`.
- **TalkBack Announcement:** `"Camera ready, {Back/Front} camera active."`

### Flow 7: Capture in Progress (`EXPOSING` -> `ExposureCompleted` -> `WRITING`)
- **Trigger & Preconditions:** User taps the Shutter button while `state.preview == PreviewLifecycle.ACTIVE && state.permissionGranted && !state.photo.busy && !state.video.busy && !state.thermalBlocked`.
- **Coordinator Pre-Shutter Recheck (`CAPABILITY_CONTRACT.md`):**
  - Coordinator generates a unique monotonic capture `id` (e.g., `"cap-${generation.number}-${seq}"`), re-evaluates `PhotoPolicy.select(...)` against current volatile permission/generation/thermal state, and verifies `decision is PhotoDecision.Available`.
- **Reducer Transition Sequence:**
  1. **Shutter Accepted:** `CameraEvent.Shutter(id)` -> `state.photo = PhotoState(id = id, exposure = ExposureState.EXPOSING)` (`state.photo.busy == true`).
     - *UI:* Shutter inner disc scales to `85%` in `CamAccentVerified` (`#FFB4D6BE`); `HapticFeedbackConstants.CONFIRM` fires. Any duplicate tap while `photo.busy == true` is rejected.
  2. **Sensor Acquisition Completed:** When CameraX `OnImageCapturedCallback` / `CameraCaptureSession.CaptureCallback.onCaptureCompleted` confirms actual sensor readout completion (never on button press alone, per `CameraState.kt` line 45), adapter emits `CameraEvent.ExposureCompleted(id = id, processingRequired = false)`.
     - *Reducer:* `photo.exposure = ExposureState.COMPLETE`, `photo.processing = ProcessingState.COMPLETE`.
     - *UI:* Viewfinder renders the **`90ms` `1.5.dp` inset frame pulse** + `HapticFeedbackConstants.CLOCK_TICK`. **Live `PreviewView` remains `PreviewLifecycle.ACTIVE` without freezing.**
  3. **Media Write Started:** Repository begins writing the JPEG stream and emits `CameraEvent.SaveStarted(id = id)`.
     - *Reducer:* `photo.saving = MediaSavingState.WRITING` (`photo.busy` remains `true` until terminal outcome).
     - *UI:* Shutter inner disc shows `40%` alpha waiting state; Gallery Slot wraps the previous thumbnail in a `2.dp` animated `CamAccentVerified` progress ring.

### Flow 8: Published JPEG (`CaptureOutcome.Published`)
- **Trigger & Preconditions:** Media Repository completes writing the JPEG bytes, closes the descriptor, validates non-empty decodable JPEG dimensions and normalized EXIF orientation (`0°/90°/180°/270°` with GPS tags stripped when location is off), and confirms `MediaStore` publication (`IS_PENDING = 0` on API 29+ or verified `MediaStore` insert on API 23–28) producing `PublishedMedia(uri = MediaUri("content://media/..."), kind = MediaKind.PHOTO)`.
- **Reducer Transition:**
  - Repository emits `CameraEvent.MediaPublished(id = id, media = publishedMedia)`.
  - `CameraReducer.reduce` transitions `state.photo` to:
    - `saving = MediaSavingState.PUBLISHED`
    - `outcome = CaptureOutcome.Published(media = publishedMedia, applied = AppliedProcessing(PhotoProfile.NATURAL))`
    - `state.photo.busy` becomes `false` (`saving in setOf(RECOVERABLE, PUBLISHED, FAILED)`).
- **User-Visible Behavior:**
  - Shutter immediately returns to `100%` `#FFF2F5F3` (`AVAILABLE`) for the next capture.
  - Gallery Thumbnail Slot animates the new decoded photo thumbnail into place (`180ms`) with a `600ms` `CamAccentVerified` checkmark badge.
- **TalkBack Announcement (`LiveRegionMode.Polite`):** `"Photo saved to gallery."`

### Flow 9: Recoverable Unpublished Output (`CaptureOutcome.Retained`)
- **Trigger & Preconditions:** Shared `MediaStore` publication cannot complete (for example, `WRITE_EXTERNAL_STORAGE` is denied on API 23–28, or shared provider commit fails while durable app-private storage succeeds). The Media Repository writes and validates the JPEG in durable private storage (`no_backup/retained_media/`), records the entry in the atomic private journal, and constructs `RecoverableMedia(token = "ret_8f3a...", kind = MediaKind.PHOTO, location = RetentionLocation.APP_PRIVATE_DURABLE, decodable = true)` (`atRiskOnUninstall == true`, `atRiskOnCacheEviction == false`).
- **Reducer Transition:**
  - Repository emits `CameraEvent.MediaRetained(id = id, media = recoverableMedia)` and updates `PrivateMediaInventory(retained = ...)`.
  - `CameraReducer.reduce` transitions `state.photo` to:
    - `saving = MediaSavingState.RECOVERABLE`
    - `outcome = CaptureOutcome.Retained(media = recoverableMedia)`
    - `state.photo.busy` becomes `false`.
- **User-Visible Behavior:**
  - **Never** displays a green gallery checkmark or `"Saved to gallery"` toast.
  - Gallery Thumbnail Slot displays an **amber archive badge (`#FFE5A93C`)** with the count of unexported items.
  - Zone 1 displays a persistent, high-contrast amber pill (`CamAccentOverride`): **`[ ⚠️ {unexportedPrivateMediaCount} Unexported · Tap to Save ]`** that remains visible across subsequent captures until `PrivateMediaInventory.unexportedPrivateMediaCount == 0`.
  - Tapping either the Zone 1 pill or the Gallery Slot opens the **Private Media Recovery & Export Sheet**, explaining uninstall/data-clear deletion risk (`media.atRiskOnUninstall`) and launching Storage Access Framework (`ACTION_CREATE_DOCUMENT`) export.
- **TalkBack Announcement (`LiveRegionMode.Polite`):** `"Photo retained in private app storage. Not visible in gallery. Double tap Retained Photos banner to export to device storage."`

### Flow 10: Storage Failure (`CameraError.STORAGE_FULL` / `SAVE_FAILED`)
- **Trigger & Preconditions:** Both shared `MediaStore` publication and private retention fail due to exhausted storage (`ENOSPC` -> `CameraError.STORAGE_FULL`) or unrecoverable I/O failure (`CameraError.SAVE_FAILED`). Any failed owned `PENDING_MEDIASTORE` row is deleted by the repository so no corrupt 0-byte orphan remains.
- **Reducer Transition:**
  - Repository emits `CameraEvent.PhotoFailed(id = id, error = CameraError.STORAGE_FULL)` (or `CameraError.SAVE_FAILED`).
  - `CameraReducer.reduce` transitions `state.photo` to:
    - `saving = MediaSavingState.FAILED`
    - `outcome = CaptureOutcome.Failed(error)`
    - `state.photo.busy` becomes `false`.
- **User-Visible Behavior:**
  - Live viewfinder remains `PreviewLifecycle.ACTIVE`.
  - Above Zone 3, a high-contrast `CamAccentDanger` (`#FFE05246`) recovery banner appears:
    - For `STORAGE_FULL`: **`"Storage Full — Photo could not be saved. Free up device space or export to external storage."`** with CTA **`[ Manage / Export ]`**.
    - For `SAVE_FAILED`: **`"Save Error — Could not write photo to storage."`** with CTA **`[ View Details ]`**.
  - Gallery Slot displays a red `!` badge.
- **TalkBack Announcement (`LiveRegionMode.Assertive`):** `"Alert: Photo could not be saved because device storage is full. Free up storage space before taking another photo."`

### Flow 11: Camera Disconnect / Busy / Bind Failure (`PreviewLifecycle.ERROR`)
- **Trigger & Preconditions:** While `DISCOVERING`, `BINDING`, or `ACTIVE`, the camera HAL disconnects (`CameraDevice.StateCallback.onDisconnected` / USB camera unplugged -> `CameraError.CAMERA_DISCONNECTED`), another high-priority process evicts the camera (`CameraError.CAMERA_BUSY`), or session binding fails (`CameraError.BIND_FAILED`).
- **Reducer Transition:**
  - Adapter emits `CameraEvent.CameraFailed(error = CameraError.CAMERA_DISCONNECTED)` (or `CAMERA_BUSY` / `BIND_FAILED`).
  - `CameraReducer.reduce`:
    - Sets `preview = PreviewLifecycle.ERROR`
    - Sets `recovery = if (state.thermalBlocked) RecoveryState.COOLING_DOWN else if (state.retriesRemaining > 0) RecoveryState.RETRY_AVAILABLE else RecoveryState.USER_ACTION_REQUIRED`
    - Sets `recoveryError = event.error`
    - Advances `generation = state.generation?.invalidate(InvalidationReason.BIND_FAILED)?.current`
    - If `state.photo.exposure == ExposureState.EXPOSING`, adds `CameraEffect.CANCEL_EXPOSURE` and marks `photo` failed with `CameraError.CANCELLED`.
    - Emits `effects = setOf(CameraEffect.INVALIDATE_CAPABILITIES, CameraEffect.RELEASE_CAMERA)`.
- **User-Visible Behavior:**
  - Zone 2 displays the **Camera Error Recovery Card** over `CamScrimHeavy`:
    - **Headline by `recoveryError`:**
      - `CAMERA_DISCONNECTED`: `"Camera Disconnected"`
      - `CAMERA_BUSY`: `"Camera in Use by Another App"`
      - `BIND_FAILED`: `"Could Not Start Camera Session"`
    - **When `recovery == RecoveryState.RETRY_AVAILABLE` (`retriesRemaining > 0`):**
      - Primary CTA: **`[ Try Again ]`** -> dispatches `CameraEvent.Retry`, which decrements `retriesRemaining` (`1 -> 0`), sets `preview = PreviewLifecycle.DISCOVERING`, `recovery = RecoveryState.NONE`, `recoveryError = null`, and emits `CameraEffect.INVALIDATE_CAPABILITIES` so the coordinator re-probes and re-binds using the invalidated `state.generation`.
    - **When `recovery == RecoveryState.USER_ACTION_REQUIRED` (`retriesRemaining == 0`):**
      - Explains that automatic retry was exhausted; offers **`[ Switch Camera ]`** (if `>= 2` cameras exist, dispatching a fresh `Open` for the alternate `cameraId`) and **`[ Reopen Camera ]`** (which starts a fresh coordinator session with `retriesRemaining = 1` upon explicit user request).
- **TalkBack Announcement (`LiveRegionMode.Assertive`):** `"Camera disconnected. Button: Try Again."`

### Flow 12: Front / Rear / External Camera Switch
- **Trigger & Preconditions:** User taps `[ ↻ ]` in Zone 4 while `state.preview in {PreviewLifecycle.ACTIVE, PreviewLifecycle.ERROR}` and `!state.photo.busy && !state.video.busy && !state.thermalBlocked`.
- **Coordinator & Reducer Transition:**
  - Coordinator selects the next accessible `cameraId` (`BACK -> FRONT -> EXTERNAL`) and constructs `nextGen = SessionGeneration(cameraId = targetCameraId, processNonce = currentGen.processNonce, number = currentGen.number + 1)` (satisfying `CameraReducer`'s rule `previous.cameraId != event.generation.cameraId && event.generation.number > previous.number`).
  - Coordinator releases the prior bound camera session and dispatches `CameraEvent.Open(permissionGranted = true, generation = nextGen)`.
  - `CameraReducer.reduce` transitions to `PreviewLifecycle.DISCOVERING` with `generation = nextGen` and `effects = setOf(CameraEffect.INVALIDATE_CAPABILITIES)`.
  - Adapter runs `CapabilityProbe.inspect(nextGen)` -> `ProbeCompleted(nextGen)` (`BINDING`) -> binds `Preview + ImageCapture` for `targetCameraId` -> `PreviewStarted(nextGen)` (`ACTIVE`).
- **User-Visible Behavior:**
  - `150ms` frosted cross-dissolve over Zone 2 while `DISCOVERING`/`BINDING`; Shutter is `DISABLED` during the switch and re-enables on `PreviewStarted(nextGen)`.
  - Zone 1 and Zone 2 controls immediately reflect `targetCameraId`'s own verified `CameraCapabilities` and `ControlCapabilities` (e.g., hiding Flash if front camera lacks verified `Feature.FLASH`, switching from variable-focus AF reticle to fixed-focus AE spot if front camera is `FocusType.FIXED`).
- **TalkBack Announcement (`LiveRegionMode.Polite`):** `"Switched to Front camera."` (or `"Switched to Back camera."`)

### Flow 13: Application Backgrounding & Foreground Resume
- **Trigger & Preconditions:** User presses Home, switches apps, or locks the device (`Lifecycle.Event.ON_STOP`).
- **Reducer Transition on Background (`CameraEvent.Backgrounded`):**
  - `preview = PreviewLifecycle.SUSPENDED`, `foreground = false`
  - `generation = state.generation?.invalidate(InvalidationReason.SURFACE_RECREATED)?.current`
  - `effects = setOf(CameraEffect.INVALIDATE_CAPABILITIES, CameraEffect.RELEASE_CAMERA)` (plus `CameraEffect.CANCEL_EXPOSURE` if `state.photo.exposure == ExposureState.EXPOSING`, setting `photo.outcome = CaptureOutcome.Failed(CameraError.CANCELLED)`).
  - **In-Flight Save Continuity (`CameraState.kt` line 154):** If `CameraEvent.ExposureCompleted` had already fired before `Backgrounded` (`photo.processing == RUNNING` or `photo.saving == WRITING`), `state.photo` is **not** cancelled! The background media write completes to `MediaPublished` or `MediaRetained` while `preview == PreviewLifecycle.SUSPENDED`, and all camera-owned `FrameLease`s are closed on `RELEASE_CAMERA`.
- **Reducer Transition on Foreground Resume (`Lifecycle.Event.ON_START` / `ON_RESUME`):**
  - Coordinator checks current runtime `CAMERA` permission and `!state.thermalBlocked`, then dispatches `CameraEvent.Open(permissionGranted = hasPermission, generation = state.generation)` using the generation that was incremented on `Backgrounded`.
  - Transitions `SUSPENDED -> DISCOVERING -> BINDING -> ACTIVE` (or `AWAITING_PERMISSION` if permission was revoked while backgrounded).

### Flow 14: Thermal Critical Interruption (`CameraEvent.CriticalThermal`)
- **Trigger & Preconditions:** Android `PowerManager.OnThermalStatusChangedListener` reports `THERMAL_STATUS_CRITICAL` / `THERMAL_STATUS_EMERGENCY` / `THERMAL_STATUS_SHUTDOWN` (`ThermalState.CRITICAL`), or the camera adapter emits `CameraEvent.CameraFailed(CameraError.THERMAL_LIMIT)`.
- **Reducer Transition:**
  - `CameraReducer` routes both `CameraEvent.CriticalThermal` and `CameraEvent.CameraFailed(CameraError.THERMAL_LIMIT)` through the `CriticalThermal` safety path:
    - `preview = PreviewLifecycle.SUSPENDED`
    - `recovery = RecoveryState.COOLING_DOWN`
    - `thermalBlocked = true`
    - `recoveryError = CameraError.THERMAL_LIMIT`
    - `generation = state.generation?.invalidate(InvalidationReason.SURFACE_RECREATED)?.current`
    - `effects` includes `CameraEffect.INVALIDATE_CAPABILITIES`, `CameraEffect.RELEASE_CAMERA`, plus `CANCEL_EXPOSURE` (if `EXPOSING`) and `CANCEL_OPTIONAL_PROCESSING` (if `RUNNING`).
  - **Regression Guard (`d1d6bb2`):** While `state.thermalBlocked == true`, any subsequent `CameraEvent.CameraFailed` keeps `recovery = RecoveryState.COOLING_DOWN`, and both `CameraEvent.Open` and `CameraEvent.Retry` are strictly rejected (`CameraTransition.Rejected`).
- **`PhotoPolicy` Evaluation:** `PhotoPolicy.select(...)` with `budget.thermalState == ThermalState.CRITICAL` returns `PhotoDecision.Unavailable(UnavailableReason.CRITICAL_THERMAL)`.
- **User-Visible Behavior:**
  - Camera hardware is released immediately to halt sensor/ISP heat generation.
  - Zone 2 displays the **Thermal Safety Protection Panel** over `CamScrimHeavy`:
    - **Icon:** Thermometer warning glyph in `CamAccentDanger` (`#FFE05246`)
    - **Title:** `"Camera Paused for Thermal Safety"`
    - **Body:** `"Device temperature has reached Android's critical safety limit. The camera sensor is paused while your phone cools down. Any completed photo capture is safely preserved."`
    - **Status Pill:** `"Cooling down — camera will resume automatically when safe"`
  - Shutter and Camera Switch are `DISABLED`; Gallery Slot remains `AVAILABLE` so the user can view or export already saved photos.
- **TalkBack Announcement (`LiveRegionMode.Assertive`):** `"Critical thermal alert. Camera paused to let your device cool down. Completed photos are preserved."`

### Flow 15: Recovery After Valid Thermal Clearance (`CameraEvent.ThermalRecovered`)
- **Trigger & Preconditions:** While `state.thermalBlocked == true` (`RecoveryState.COOLING_DOWN`), the P1 thermal monitor observes `PowerManager` thermal status drop below `CRITICAL` (`ThermalState.NOMINAL`, `LIGHT`, `MODERATE`, or `SEVERE`) and remain below `CRITICAL` for the sustained hysteresis window.
- **Reducer & Coordinator Transition Sequence:**
  1. Coordinator dispatches `CameraEvent.ThermalRecovered`.
  2. `CameraReducer.reduce` (when `state.thermalBlocked && !state.video.busy`) returns `Accepted`:
     - `thermalBlocked = false`
     - `recovery` transitions from `COOLING_DOWN` to:
       - `RecoveryState.PERMISSION_REQUIRED` if `!state.permissionGranted`
       - `RecoveryState.RETRY_AVAILABLE` if `state.preview == PreviewLifecycle.ERROR && state.retriesRemaining > 0` (preserving `retriesRemaining` without resetting it)
       - `RecoveryState.USER_ACTION_REQUIRED` if `state.preview == PreviewLifecycle.ERROR && state.retriesRemaining == 0`
       - `RecoveryState.NONE` otherwise (when `state.preview == PreviewLifecycle.SUSPENDED`).
  3. **Coordinator Follow-Up to Resume Preview:** Because `ThermalRecovered` clears `thermalBlocked` while leaving `state.preview == PreviewLifecycle.SUSPENDED`, if `state.foreground == true && state.permissionGranted == true`, the P1 coordinator immediately follows `ThermalRecovered` by dispatching `CameraEvent.Open(permissionGranted = true, generation = state.generation)` to transition `SUSPENDED -> DISCOVERING -> BINDING -> ACTIVE`.
- **User-Visible Behavior:**
  - Thermal Cooldown Card dismisses smoothly; live preview rebinds and resumes; if current thermal state is `ThermalState.SEVERE`, a subtle amber caption notes `"Device warm — running baseline Natural JPEG"`.
- **TalkBack Announcement (`LiveRegionMode.Polite`):** `"Device temperature safe. Resuming camera viewfinder."`

### Flow 16: Devices Lacking a Supported Camera
- **Trigger & Preconditions:** Device reports zero cameras (`CameraManager.cameraIdList.isEmpty()`, e.g., `EMU-NOCAM` or camera-less tablet/TV box) or no camera on the device can verify a baseline 2-output `PRIVATE_PREVIEW + JPEG` session (`camera.baselineStillSession(OutputFormat.JPEG, current) == null`).
- **Reducer & Policy Transition:**
  - On `Open(permissionGranted = true, generation = sentinelGen)`, the probe finds zero usable cameras or `baselineStillSession(OutputFormat.JPEG, current) == null` (`PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED)`).
  - Coordinator dispatches `CameraEvent.CameraFailed(CameraError.BIND_FAILED)` -> `PreviewLifecycle.ERROR`.
- **User-Visible Behavior:**
  - Zone 2 displays the **No Compatible Camera Panel** over `CamScrimHeavy`:
    - **Title:** `"No Compatible Camera Detected"`
    - **Body:** `"Precision Cam could not find an accessible camera supporting baseline preview and JPEG capture on this device."`
    - **Primary CTA:** **`[ Retry Detection ]`** (re-runs camera enumeration and `CameraEvent.Open`, e.g., if an external UVC camera was just plugged in).
  - Shutter and Camera Switch are `DISABLED` / hidden. No crash or ANR occurs (`<uses-feature android:name="android.hardware.camera.any" android:required="false" />`).
- **TalkBack Announcement (`LiveRegionMode.Assertive`):** `"No compatible camera detected on this device. Button: Retry Detection."`

---

## 4. Non-Blocking Thermal States in P1 (`UNKNOWN`, `NOMINAL`, `LIGHT`, `MODERATE`, `SEVERE`)

In P1 (`PhotoProfile.NATURAL` only, `recipes = emptyList()`), `PhotoPolicy.select(...)` behaves as follows across `ThermalState` values:
- **`NOMINAL`, `LIGHT`, `MODERATE`, `SEVERE`, and `UNKNOWN` (API 23–28 or unavailable telemetry):**
  - When `profile == PhotoProfile.NATURAL`, `PhotoPolicy.select(...)` returns `PhotoDecision.Available(pipeline = PhotoPipeline.BASELINE_JPEG, session = baseline, requestedProfile = PhotoProfile.NATURAL, plannedProfile = PhotoProfile.NATURAL, fallbackReasons = emptySet())`.
  - Under `ThermalState.SEVERE`, the P1 UI remains operational for baseline JPEG capture and displays a non-intrusive amber status badge in Zone 1 (`[ Warm · Baseline JPEG ]`) while suppressing any optional background preview overlays.
  - Under `ThermalState.UNKNOWN` (such as on API 23–28 devices lacking `PowerManager.getCurrentThermalStatus()`), the UI **never** labels the phone "Warm" or "Overheating" (`CAPABILITY_CONTRACT.md`); baseline `NATURAL` JPEG runs normally, and if the user inspects diagnostic details, thermal status is truthfully shown as `ThermalState.UNKNOWN`.

---

## 5. Technical Boundary Observations & Coordinator Requirements for Codex

Per Mission Section 4 (*"Do not change Kotlin contracts to fit the visual design. Report genuine contract gaps to Codex"*), no files under `:core:contracts` were modified. Below are the **5 P1 contract-to-runtime boundary observations (`PB-01`–`PB-05`)** identified while mapping `core/contracts` to the real P1 camera UI, together with the exact coordinator/adapter pattern recommended for Codex's P1 implementation:

| ID | Contract File & Symbol | Observation / Boundary Nuance | Recommended P1 Coordinator / Adapter Handling (Zero Contract Changes Required) |
| :--- | :--- | :--- | :--- |
| **PB-01** | [Capabilities.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt) (`Feature.FLASH`) & [Controls.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt) | `Feature.FLASH` is a coarse boolean capability (`camera.supports(Feature.FLASH, current)`), and `Controls.kt` does not define a `FlashMode` (`OFF`, `AUTO`, `ON`, `TORCH`) enum or `VerifiedControl<FlashCapability>`. | Gate Flash control visibility strictly on `camera.supports(Feature.FLASH, current)`. In the P1 camera runtime/UI state (`CameraUiState`), expose a per-camera `FlashMode` (`OFF`, `AUTO`, `ON`, `TORCH` when torch is supported by `CameraInfo.hasFlashUnit()`) that maps to `ImageCapture.FLASH_MODE_*` / `CameraControl.enableTorch(Boolean)` and resets/revalidates on camera switch. |
| **PB-02** | [CameraState.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt) (`PhotoState.outcome`) & [MediaOutcome.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/media/MediaOutcome.kt) (`PrivateMediaInventory`) | When a capture finishes with `MediaRetained(id, media)`, `state.photo.outcome` holds `CaptureOutcome.Retained(media)` and `state.photo.busy` becomes `false`. On the **next** `CameraEvent.Shutter(nextId)`, `CameraReducer` replaces `state.photo` with `PhotoState(id = nextId, exposure = ExposureState.EXPOSING)` (`outcome = null`). | Do **not** rely solely on `state.photo.outcome` to track unexported private photos across multiple captures. The P1 Media Repository must maintain and emit a persistent `StateFlow<PrivateMediaInventory>` backed by the durable private journal so `inventory.unexportedPrivateMediaCount` and the Zone 1 amber export warning persist across subsequent captures and app restarts until every retained item is exported via SAF or explicitly discarded. |
| **PB-03** | [CameraState.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt) (`CameraEvent.ThermalRecovered` at `L142–L148`) | `CameraEvent.CriticalThermal` transitions `preview` to `PreviewLifecycle.SUSPENDED` and invalidates `state.generation`. When `CameraEvent.ThermalRecovered` later fires, `CameraReducer` sets `thermalBlocked = false` and `recovery = RecoveryState.NONE`, but leaves `preview == PreviewLifecycle.SUSPENDED`. | In the P1 lifecycle coordinator, whenever `CameraEvent.ThermalRecovered` is accepted and `state.foreground && state.permissionGranted && state.preview == PreviewLifecycle.SUSPENDED`, immediately dispatch `CameraEvent.Open(permissionGranted = true, generation = state.generation)` so the camera re-probes and re-binds automatically without stranding the user on a suspended screen. |
| **PB-04** | [Capabilities.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt) (`SessionGeneration`) & [CaptureSession.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CaptureSession.kt) (`CameraError`) | `SessionGeneration` requires `cameraId.isNotBlank()`, and `CameraError` does not have a separate `NO_CAMERAS_AVAILABLE` enum value (`BIND_FAILED` / `UnavailableReason.OUTPUT_NOT_VERIFIED` cover missing baseline routes). | When `CameraManager.cameraIdList` is empty (`0` accessible cameras), use a non-blank sentinel ID (e.g., `cameraId = "no-camera"`) to construct the initial `SessionGeneration` for `CameraEvent.Open`, transition via `CameraEvent.CameraFailed(CameraError.BIND_FAILED)`, and expose `accessibleCameraIds.isEmpty()` in the P1 UI state so the error panel distinguishes `"No Compatible Camera Detected"` (Flow 16) from a transient session bind error (Flow 11). |
| **PB-05** | [Controls.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt) (`FocusCapability`, `ExposureCompensation`, `ZoomCapability`) | `ControlCapabilities` models static verified hardware bounds (`minRatio..maxRatio`, `minIndex..maxIndex`, `supportsTapAf`, `supportsTapAe`), not transient live adjustment values (current zoom ratio, current EV index, active tap `(x, y)` coordinates, or `AF/AE LOCKED` status). | Expose a companion `ActiveControlState(zoomRatio: Double, evIndex: Int, focusTapNormalized: Offset?, afAeLocked: Boolean, flashMode: FlashMode)` alongside `CameraState` and `CameraCapabilities` in the P1 coordinator, resetting transient tap/lock state whenever `SessionGeneration` changes. |

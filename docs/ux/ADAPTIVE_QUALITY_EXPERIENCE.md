# Precision Cam — Adaptive Quality Experience & Photographic Profiles UX

**Document Status:** Approved P1.10 UX Architecture Specification (Agent B — Antigravity)  
**Version:** 1.0 — 2026-10-20  
**Aligned Contracts:** [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), [PRECISION_ENGINE_CONTRACT.md](../architecture/PRECISION_ENGINE_CONTRACT.md), [IMAGE_QUALITY_PROTOCOL.md](../qa/IMAGE_QUALITY_PROTOCOL.md), `:core:contracts` (`PhotoProfile`, `PhotoPolicy`, `PhotoDecision`, `CaptureOutcome`, `ProcessingState`, `FallbackReason`)  
**Owner:** Antigravity (UX, QA & Performance Design Lead)  
**Technical Lead:** Codex  

---

## 1. Executive Summary & Profile Philosophy

Precision Cam is architected around **three strictly qualified photographic profiles**:
1. **Natural (Baseline):** Deterministic, zero-computational-delay photography. Delivers pure sensor truth via standard CameraX JPEG output with minimal vendor processing, zero neural hallucinations, and instant shutter response.
2. **Precision Adaptive (Enhanced Processing):** Multi-frame computational fusion, dynamic range extension, and adaptive tonemapping. **Only activated when a qualified processing recipe is installed, calibrated, and admitted** on the specific device and active `SessionGeneration`.
3. **Maximum Quality (Deep Computation):** Separately qualified, computationally intensive multi-frame reconstruction (e.g., night de-noising, super-resolution demosaicing). Operates with strict thermal, memory, and battery admission criteria.

> [!IMPORTANT]
> **Zero Placebo & Zero Fake Neural Claims (`QA-05`):**
> - In P1, **Natural** is the sole implemented and active profile.
> - The UI will **never** advertise neural processing, AI scene optimization, or computational fusion as active when the underlying pipeline is executing baseline JPEG capture.
> - When an advanced profile is selected in future releases but downgraded due to thermal, memory, or hardware limits, the UI explicitly displays the exact `FallbackReason` rather than displaying a false success state.

---

## 2. Three Photographic Profiles & Availability Matrix

```
+--------------------------------------------------------------------------------------------------+
| PHOTOGRAPHIC PROFILE MATRIX                                                                      |
+--------------------------------------------------------------------------------------------------+
| Profile               | Processing Pipeline            | Admission Criteria   | Latency Expectation|
+-----------------------+--------------------------------+----------------------+--------------------+
| Natural               | CameraX Baseline JPEG          | Universal (All hw)   | Instant (<100ms)   |
| Precision Adaptive    | Multi-frame Fusion / Recipe    | Qualified Recipe +   | 400ms – 1,200ms    |
|                       |                                | Thermal <= MODERATE  |                    |
| Maximum Quality       | Deep Multi-frame Reconstruction| Qualified Recipe +   | 1,500ms – 3,500ms  |
|                       | + Raw Demosaicing              | Thermal == NOMINAL   |                    |
+--------------------------------------------------------------------------------------------------+
```

### 2.1 Profile Availability Contract
A profile is rendered as selectable in the UI **only** when `PhotoPolicy.select(intent, context, capabilities)` evaluates to `PhotoDecision.Available`:
- If `recipeInstalled == false`: The profile option in Settings/Tray is visible but marked **`UNAVAILABLE (NO RECIPE INSTALLED)`** and disabled.
- If `hardwareUnsupported == true` (e.g. no NPU/GPU delegate or insufficient NEON instructions): The profile is marked **`INCOMPATIBLE WITH THIS DEVICE`**.
- If current thermal state is elevated: The profile displays **`TEMPORARILY RESTRICTED (DEVICE COOLING)`**.

---

## 3. Estimated vs. Measured Processing Information

Precision photography demands predictability. When computational processing is active, the user must understand the expected delay *before* capture and the exact measured time *after* publication.

```
PRE-CAPTURE HUD: Estimated Delay Disclosure
+-------------------------------------------------------------+
| [ NATURAL · JPEG ]   [ ADAPTIVE ~1.2s ]   [ THERMAL OK ]    |
+-------------------------------------------------------------+

POST-CAPTURE TOAST: Actual Measured Time Disclosure
+-------------------------------------------------------------+
| Photo saved · Adaptive Fusion (842 ms)                      |
+-------------------------------------------------------------+
```

1. **Pre-Capture Expectation:**
   - The UI displays an estimated processing badge: `[ ADAPTIVE ~1.2s ]`.
   - The shutter button renders a subtle concentric ring indicating a multi-frame burst requirement.
2. **Post-Capture Truth:**
   - Upon confirmed publication (`CaptureOutcome.Published(media, appliedProcessing)`), the notification pill displays the actual measured processing duration:
     `"Saved · Precision Adaptive (842 ms)"`.
   - Never display rounded or idealized marketing figures. If processing took 1,420 ms, display `1,420 ms`.

---

## 4. Multi-Stage In-Flight Processing UX

Precision Cam models in-flight capture as four orthogonal, user-visible stages:

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant UI as Camera Screen / Shutter
    participant VF as Viewfinder Stage
    participant Pipeline as Processing Pipeline
    participant Repo as Photo Repository / Gallery

    User->>UI: Taps Shutter Button
    UI->>Pipeline: Capture Request Dispatched
    Pipeline->>VF: Sensor Exposure Complete
    VF-->>User: 90ms Inset Frame Border Pulse (Zero Blackout)
    Note over UI,Pipeline: Shutter Core Returns to Normal; Gallery Thumbnail Shows Progress Ring
    Pipeline->>Pipeline: Processing In Flight (ProcessingState.RUNNING)
    Note over UI: Toast: "Processing Adaptive Fusion (Step 2/3)..."
    Pipeline->>Repo: Media Saving (MediaSavingState.WRITING)
    Repo-->>UI: CaptureOutcome.Published(AppliedProcessing)
    UI-->>User: Thumbnail Scale-In & Toast: "Saved · Adaptive (842 ms)"
```

### 4.1 Stage 1: Sensor Exposure Complete (`ExposureState.COMPLETE`)
- Viewfinder gives instantaneous feedback: `90ms` white inset frame border pulse.
- Shutter core releases immediately back to ready state.
- **Critical UX Rule:** The viewfinder **never goes black** or freezes, allowing the user to continue framing the next shot.

### 4.2 Stage 2: Computational Processing (`ProcessingState.RUNNING`)
- The gallery thumbnail displays a rotating `2.dp` circular progress indicator in `CamColors.Sage`.
- An unobtrusive status pill at the bottom of the viewfinder displays:
  `"Processing: Precision Adaptive (60%)"`.
- If the user presses the shutter again while processing is in flight, the request is evaluated against `WorkloadBudget.assess()`. If the budget permits, a second frame is buffered; if saturated, the shutter reflects a busy state with `CLOCK_TICK` haptic feedback.

### 4.3 Stage 3: Media Saving (`MediaSavingState.WRITING`)
- EXIF metadata is assembled and written to private storage or MediaStore without recompressing the stream.
- Thumbnail progress ring accelerates to solid circle.

### 4.4 Stage 4: Publication Confirmed (`CaptureOutcome.Published`)
- The newly published image thumbnail scales into the squircle frame (`48.dp`) with a smooth `180ms` spring transition.
- Toast confirmation displays applied profile truth.

---

## 5. Thermal, Memory & Hardware Fallback UX

When an advanced profile cannot be fulfilled due to runtime constraints, the application **must gracefully downgrade to Natural** and transparently notify the user.

```
+--------------------------------------------------------------------------------------------------+
| FALLBACK REASON & DISCLOSURE MAPPING                                                             |
+--------------------------------------------------------------------------------------------------+
| FallbackReason                | Visual Disclosure Badge        | Explanatory User Message        |
+-------------------------------+--------------------------------+---------------------------------+
| THERMAL_LIMIT                 | [ NATURAL · THERMAL FALLBACK ] | "Switched to Natural: device is |
|                               |                                | cooling down."                  |
| BUDGET_EXCEEDED (Memory)      | [ NATURAL · MEMORY FALLBACK ]  | "Switched to Natural: memory is |
|                               |                                | constrained."                   |
| UNQUALIFIED_RECIPE            | [ NATURAL · NO RECIPE ]        | "Adaptive processing recipe is  |
|                               |                                | not installed."                 |
| RAW_BYPASSES_PROCESSING       | [ RAW · DIRECT SENSOR ]        | "RAW capture bypasses           |
|                               |                                | computational fusion."          |
| UNSUPPORTED_PROCESSOR_BACKEND | [ NATURAL · INCOMPATIBLE NPU ] | "Device NPU/GPU delegate is     |
|                               |                                | unavailable."                   |
+--------------------------------------------------------------------------------------------------+
```

### 5.1 Graceful Transition Protocol
1. **No Interruption of Shutter Operation:** If a user presses shutter while in Adaptive mode but thermal limit strikes, the camera **does not refuse the shot**. It immediately captures in Natural baseline JPEG and tags the output with `FallbackReason.THERMAL_LIMIT`.
2. **Honest Post-Capture Metadata:** The EXIF and Technical Info sheet explicitly log:
   `Requested Profile: PRECISION_ADAPTIVE | Applied Profile: NATURAL (Reason: THERMAL_LIMIT)`.
3. **Automatic Restoration:** When thermal state returns to `NOMINAL` or memory recovers, the UI restores the user's requested profile automatically with a subtle green toast: `"Precision Adaptive restored"`.

---

## 6. Private Media Retention & Recovery Flow

If computational processing encounters an unrecoverable worker crash or storage I/O exception, the raw or intermediate JPEG payload is safely retained in private internal cache as a `RecoverableMedia` object (`CaptureOutcome.Retained`).

```
RETAINED MEDIA NOTIFICATION (Non-Disruptive Warning)
+-----------------------------------------------------------------------+
|  [ ! ] 1 photo retained privately (processing interrupted)  [ REVIEW ]|
+-----------------------------------------------------------------------+
```

1. **Persistent Visual Indicator:**
   - An amber warning pill or badge (`!`) appears on the gallery thumbnail and top instrument bar.
   - The warning persists across app restarts until resolved by the user.
2. **Recovery Actions inside `RetainedMediaPanel`:**
   - **Review Photo:** Opens private decryptable preview URI off-thread.
   - **Retry Gallery Publication:** Attempts re-encoding and publishing to MediaStore.
   - **Export via SAF:** Uses Android Storage Access Framework (`ACTION_CREATE_DOCUMENT`) to export the intact image directly to a user-chosen directory or SD card.
3. **Data Protection Notice:**
   - The recovery dialog explicitly warns: *"Retained photos are stored in private app storage and will be permanently lost if Precision Cam is uninstalled or app storage is cleared."*

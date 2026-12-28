# Precision Cam — Adaptive Quality Experience & Photographic Profiles UX

**Document Status:** Approved P1.10 UX Architecture Specification (Agent B — Antigravity)
**Version:** 1.1 — 2026-10-20 (Technical Alignment with Codex Reference `5386a88`)
**Aligned Contracts:** [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), [PRECISION_ENGINE_CONTRACT.md](../../architecture/PRECISION_ENGINE_CONTRACT.md), [IMAGE_QUALITY_PROTOCOL.md](../qa/IMAGE_QUALITY_PROTOCOL.md), `:core:contracts` (`PhotoProfile`, `PhotoPolicy`, `PhotoDecision`, `SingleFrameGovernor`, `SingleFrameSelection`, `CaptureOutcome`, `ProcessingState`, `FallbackReason`, `GovernorFallback`, `CameraError`)
**Owner:** Antigravity (UX, QA & Performance Design Lead)
**Technical Lead:** Codex

---

## 1. Executive Summary & Profile Philosophy

Precision Cam architecturally defines **three photographic profiles**:
1. **Natural (Baseline):** The foundational photographic profile implemented in P1. Delivers baseline photography without app-layer computational enhancements. Standard OEM ISP hardware processing, sensor demosaicing, and vendor JPEG encoding still take place. It is subject to real-world hardware constraints: sensor exposure duration, CameraX driver and queue latency, available heap reserve (`JpegAdmission.assess()`), storage I/O, and thermal gating (`ThermalState.CRITICAL` blocks capture entirely).
2. **Precision Adaptive (Enhanced Processing):** Multi-frame computational fusion, dynamic range expansion, or adaptive tonemapping. **Only planned when a qualified processing recipe is installed, calibrated, and admitted** on the specific camera and active `SessionGeneration`.
3. **Maximum Quality (Deep Computation):** Separately qualified multi-frame reconstruction (e.g., deep de-noising, multi-frame demosaicing) with strict memory, thermal, and qualification admission criteria.

> [!IMPORTANT]
> **Zero Placebo & Zero Fake Neural Claims (`QA-05`):**
> - In P1, **Natural** is the sole implemented and active profile.
> - The UI will **never** advertise neural processing, AI optimization, or computational fusion as active when baseline JPEG capture is executing.
> - `PhotoDecision.Available` alone does **not** establish that enhanced processing will execute. If `PhotoDecision.Available` has `pipeline == PhotoPipeline.BASELINE_JPEG`, it represents a Natural fallback with a non-empty set of `fallbackReasons`. A Natural fallback must **never** enable an advanced-profile badge or trigger an advanced processing state in the UI.
> - `PhotoDecision` is a *plan*, not a claim that processing or a neural model has run.

---

## 2. Three Photographic Profiles & Availability Matrix

```
+--------------------------------------------------------------------------------------------------+
| PHOTOGRAPHIC PROFILE MATRIX                                                                      |
+--------------------------------------------------------------------------------------------------+
| Profile               | Processing Pipeline            | Admission Criteria   | Latency Expectation|
+-----------------------+--------------------------------+----------------------+--------------------+
| Natural (P1 Baseline) | CameraX Baseline JPEG          | Baseline Session OK  | Sensor + ISP + I/O |
|                       | (up to 12.9 MP ceiling)        | Thermal != CRITICAL  | (device dependent) |
| Precision Adaptive    | Multi-frame Fusion / Recipe    | Qualified Recipe +   | Estimated pre-shot;|
| (Future Architecture) | (YUV streams admitted)         | Budget OK + DeviceObs| measured post-save |
| Maximum Quality       | Deep Multi-frame Reconstruction| Separately Qualified | Estimated pre-shot;|
| (Future Architecture) | + Raw / YUV Demosaicing        | Thermal == NOMINAL   | measured post-save |
+--------------------------------------------------------------------------------------------------+
```

### 2.1 Profile Admission & Fallback Truth
A profile is permitted to show an active enhanced-processing badge in the UI **only** when all of the following conditions are met:
1. `PhotoPolicy.select(...)` returns `PhotoDecision.Available` with:
   - `decision.pipeline == PhotoPipeline.MULTI_FRAME` (or `SingleFrameSelection.Plan` in single-frame governor planning).
   - `decision.plannedProfile == profile` (matching the user's requested profile).
   - `decision.recipe != null` (a verified recipe specification).
   - `decision.fallbackReasons.isEmpty()` (zero fallback reasons).
2. If `decision.plannedProfile == PhotoProfile.NATURAL` with non-empty `fallbackReasons`, the camera **is executing Natural baseline JPEG**. The UI must display `NATURAL` along with the transparent disclosure of why enhanced processing was bypassed.

---

## 3. Estimated vs. Measured Processing Information

Precision photography demands truth in reporting. When computational processing is eventually implemented and admitted:

```
PRE-CAPTURE HUD: Estimated Delay Disclosure (Future Milestone)
+-------------------------------------------------------------+
| [ NATURAL · JPEG ]   [ ADAPTIVE ~1.2s ]   [ THERMAL OK ]    |
+-------------------------------------------------------------+

POST-CAPTURE CONFIRMATION: Actual Measured Time Disclosure
+-------------------------------------------------------------+
| Photo saved · Precision Adaptive (842 ms)                   |
+-------------------------------------------------------------+
```

1. **Pre-Capture Expectation:**
   - The UI displays an estimated processing badge derived from the recipe's verified `p95Millis` cost (e.g., `[ ADAPTIVE ~1.2s ]`).
2. **Post-Capture Truth:**
   - Upon confirmed publication (`CaptureOutcome.Published(media, appliedProcessing)`), the notification displays the actual measured clock time:
     `"Saved · Precision Adaptive (842 ms)"`.
   - Never display rounded marketing numbers. If capture took 1,420 ms, display `1,420 ms`.

---

## 4. Multi-Stage In-Flight Processing UX (Future P2+ Pipeline)

In future releases supporting multi-frame or neural processing, capture progression is modeled across four distinct stages:

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant UI as Camera Screen / Shutter
    participant VF as Viewfinder Stage
    participant Pipeline as Processing Pipeline
    participant Repo as Photo Repository / Storage

    User->>UI: Taps Shutter Button
    UI->>Pipeline: Capture Request Dispatched
    Pipeline->>VF: Sensor Exposure Complete
    VF-->>User: 90ms Inset Frame Border Pulse (Zero Blackout)
    Note over UI,Pipeline: Shutter Core Recovers; Thumbnail Shows Saving Ring
    Pipeline->>Pipeline: Processing In Flight (ProcessingState.RUNNING)
    Note over UI: Status: "Processing: Precision Adaptive..."
    Pipeline->>Repo: Media Saving (MediaSavingState.WRITING)
    Repo-->>UI: CaptureOutcome.Published(AppliedProcessing)
    UI-->>User: Thumbnail Updates & Confirmation: "Saved · Adaptive (842 ms)"
```

### 4.1 Stage 1: Sensor Exposure Complete (`ExposureState.COMPLETE`)
- Instantaneous feedback: `90ms` white inset frame border pulse.
- Shutter core releases back to ready state.
- Live viewfinder stream continues without blackout.

### 4.2 Stage 2: Computational Processing (`ProcessingState.RUNNING`)
- Thumbnail displays a rotating `2.dp` circular progress indicator in `CamColors.Sage`.
- Ephemeral status chip indicates processing progress.

### 4.3 Stage 3: Media Saving (`MediaSavingState.WRITING`)
- Verified JPEG is written to private durable storage or MediaStore without lossy recompression.

### 4.4 Stage 4: Publication Confirmed (`CaptureOutcome.Published`)
- Newly decoded thumbnail scales into the squircle frame (`48.dp`) with a smooth transition.

---

## 5. Verified Fallback Identifiers & Thermal Realities

When an advanced profile cannot be fulfilled, the application transparently logs and displays verified contract identifiers:

```
+--------------------------------------------------------------------------------------------------+
| VERIFIED FALLBACK IDENTIFIERS IN :CORE:CONTRACTS                                                 |
+--------------------------------------------------------------------------------------------------+
| Contract Identifier           | Domain / Type       | User Disclosure Description                |
+-------------------------------+---------------------+--------------------------------------------+
| THERMAL_THROTTLED             | FallbackReason      | "Switched to Natural: device is cooling"   |
| THERMAL_UNKNOWN               | FallbackReason      | "Enhanced processing lacks thermal profile"|
| THERMAL_UNQUALIFIED           | FallbackReason      | "Current thermal level not qualified"      |
| MEMORY_LIMIT                  | FallbackReason      | "Switched to Natural: memory constrained"  |
| TIME_LIMIT                    | FallbackReason      | "Processing deadline exceeded"             |
| FRAME_LIMIT                   | FallbackReason      | "Buffer capacity exceeded"                 |
| PROFILE_NOT_QUALIFIED         | FallbackReason      | "Recipe not qualified for this camera"     |
| PIPELINE_NOT_IMPLEMENTED      | FallbackReason      | "Pipeline implementation not installed"    |
| ENGINE_UNAVAILABLE            | FallbackReason      | "Processing engine unavailable on device"  |
| RUNTIME_UNAVAILABLE           | FallbackReason      | "Required runtime environment missing"     |
| SYNTHETIC_QUALIFICATION       | FallbackReason      | "Synthetic test not admitted on hardware"  |
| QUALIFICATION_MISMATCH        | FallbackReason      | "Qualification does not match camera/spec" |
| PROFILE_RECIPE_IDENTICAL      | FallbackReason      | "Max Quality identical to Adaptive recipe" |
| YUV_SESSION_NOT_VERIFIED      | FallbackReason      | "YUV stream combination unverified"        |
| RAW_BYPASSES_PROCESSING       | FallbackReason      | "RAW capture bypasses computational fusion"|
| CRITICAL_THERMAL              | UnavailableReason   | Capture denied: device in critical thermal |
| THERMAL_LIMIT                 | CameraError         | Hardware camera error: thermal shutdown    |
+--------------------------------------------------------------------------------------------------+
```

### 5.1 SingleFrameGovernor Typed Fallbacks (`GovernorFallback`)
For experimental single-frame neural planning (`SingleFrameGovernor.kt`), typed fallbacks are explicitly distinguished:
- Recipe & qualification: `NO_RECIPE`, `UNIMPLEMENTED`, `UNQUALIFIED`, `NON_PHYSICAL_QUALIFICATION`, `RECIPE_OR_CAMERA_MISMATCH`, `SCENE_UNQUALIFIED`, `PROFILE_RECIPE_IDENTICAL`.
- Runtime & model: `RUNTIME_INCOMPATIBLE`, `MODEL_UNAVAILABLE`, `MODEL_INTEGRITY`, `MODEL_LICENSE`, `OFFLINE_MODEL_MISSING`, `OPERATIONS_UNSUPPORTED`, `API_UNSUPPORTED`.
- Session & budget: `SESSION_UNVERIFIED`, `MEMORY`, `DEADLINE`, `THERMAL_UNKNOWN`, `THERMAL_UNQUALIFIED`, `THERMAL_THROTTLED`, `CANCELLED`.

### 5.2 Critical Thermal Reality
- If `budget.thermalState == ThermalState.CRITICAL`, capture is **denied completely** (`PhotoDecision.Unavailable(UnavailableReason.CRITICAL_THERMAL)` or `CameraError.THERMAL_LIMIT`).
- Thermal fallback to Natural occurs only when thermal state is `ThermalState.SEVERE` or `MODERATE` with `FallbackReason.THERMAL_THROTTLED`.
- Re-admission requires passing current admission gates on the active generation; profile is not unconditionally or magically restored without qualification checks.

---

## 6. Durable Private Media Retention & Recovery Flow

If computational processing encounters an unrecoverable worker crash or storage I/O exception, the raw or intermediate JPEG payload is safely retained in durable app-private storage (`RetainedPhoto`), **not** a disposable temporary cache.

```
RETAINED MEDIA NOTIFICATION (Non-Disruptive Warning)
+-----------------------------------------------------------------------+
|  [ ! ] 1 photo retained privately (processing interrupted)  [ REVIEW ]|
+-----------------------------------------------------------------------+
```

1. **Persistent Visual Indicator:**
   - An amber warning pill or badge (`!`) appears on the gallery thumbnail and top instrument bar.
   - The indicator persists across app restarts until exported or resolved.
2. **Recovery Actions inside `RetainedMediaPanel`:**
   - **Review Photo:** Opens private decryptable preview URI off-thread.
   - **Retry Gallery Publication:** Re-attempts publication to MediaStore.
   - **Export via SAF:** Uses Android Storage Access Framework (`ACTION_CREATE_DOCUMENT`) to export directly to a user-chosen directory or SD card.
3. **Data Loss Warning:**
   - The recovery dialog explicitly warns: *"Retained photos are stored in app-private storage and will be permanently lost if Precision Cam is uninstalled or app data is cleared."*

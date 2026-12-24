# Precision Cam — P2.5 Resolution Selection & Computational Imaging UX

**Document Version:** 2.5.0  
**Status:** AUTHORITATIVE DESIGN & ARCHITECTURE SPECIFICATION  
**Lead Design Authority:** Antigravity (Product Design & UX Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Governing Contracts:** `:core:contracts` (`ResolutionDiscovery.kt`, `WorkloadBudget.kt`, `PhotoPolicy.kt`, `AdvancedCameraCapabilities.kt`)  
**Design Reference HEAD:** `f23649c1df9b6fc54f9ed6a07a46ad5239ce8b21`

---

## 1. Executive Summary & Core Philosophy

Mobile camera marketing has conditioned users to expect astronomical megapixel numbers (50 MP, 108 MP, 200 MP) without disclosing the severe optical and computational tradeoffs involved: sluggish shutter latency, excessive storage consumption, disabled zero-shutter-lag (ZSL), disabled HDR multi-frame fusion, and extreme sensor noise in low light.

**Precision Cam** approaches resolution and computational imaging with complete engineering truthfulness:
1. **Dynamic Capability Discovery:** Resolution controls reflect the active sensor's verified `JpegResolutionInventory` and `StreamConfigurationMap`. Universal, hardcoded 12MP/50MP labels are strictly prohibited.
2. **Transparent Operational Tradeoffs:** When a higher native unbinned resolution is qualified and admitted, the interface clearly communicates the physical tradeoffs (processing time, storage size, disabled burst/ZSL) before capture.
3. **Stream Constraint Honesty:** If sensor metadata advertises high-resolution capabilities but the active CameraX/Camera2 stream pipeline cannot bind them, the UI explicitly reports the constraint rather than deceptively claiming high-res output.
4. **Resilient Multi-Stage Computational Lifecycle:** Computational image processing follows a non-destructive lifecycle that **always** preserves the unprocessed sensor original in private storage before running enhancement workers, preventing permanent data loss.

---

## 2. Dynamic Resolution Selection Architecture

```
       ┌─────────────────────────────────────────────────────────────┐
       │             DYNAMIC RESOLUTION SELECTION SHEET              │
       ├─────────────────────────────────────────────────────────────┤
       │ STANDARD CAPTURE (RECOMMENDED)                              │
       │   [●] 8.0 MP · 3264 × 2448 (Quad-Binned)                   │
       │       • Instant shutter (ZSL enabled)                       │
       │       • Full computational processing & auto HDR            │
       │       • File size: ~2.4 MB · Optimal dynamic range          │
       ├─────────────────────────────────────────────────────────────┤
       │ HIGH-RESOLUTION SENSOR STREAM (QUALIFIED HARDWARE ONLY)     │
       │   [ ] 50.0 MP · 8160 × 6120 (Full Sensor Remosaic)          │
       │       [!] Capture Tradeoffs:                                │
       │       • ~1.8s shutter processing latency                    │
       │       • Multi-frame HDR & burst disabled                    │
       │       • File size: ~18.5 MB · Requires ample light          │
       ├─────────────────────────────────────────────────────────────┤
       │ SENSOR DISCOVERY STATUS                                     │
       │   Active Pipeline: Standard Binned JPEG (12.9 MP Ceiling)   │
       └─────────────────────────────────────────────────────────────┘
```

### 2.1 Resolution Profiles & Capability Gating

Resolution options are populated dynamically from `model.resolutionInventory`:

| Resolution Tier | Sensor Operation | UI Labeling & Metadata | Tradeoffs & Admission Constraints |
|:---|:---|:---|:---|
| **Standard Binned** | $2\times 2$ pixel binning (e.g. 50MP sensor binned to 12.5MP or 8.0MP). | `STANDARD · [MP] MP` (`[W] × [H]`) | **Zero tradeoffs.** Full ZSL, multi-frame HDR enabled, instant shutter, optimal low-light SNR. |
| **Native High-Res** | Full sensor readout without binning (e.g. 50MP Quad-Bayer remosaic). | `HIGH RESOLUTION · [MP] MP` (`[W] × [H]`) | **Gated by:** Adequate lux ($> 150\text{ lx}$), Normal thermal state, $\ge 64\text{ MB}$ memory budget. Multi-frame HDR disabled. ~1.5–2.5s capture delay. |
| **Stream-Constrained** | High-res sensor metadata discovered, but active Camera2 stream is limited. | `HIGH RES ADVERTISED · STREAM CONSTRAINED` | Sensor advertises high resolution in discovery, but current session configuration is clamped to standard ceiling. |
| **Temporarily Blocked** | High-res profile qualified, but temporarily restricted. | `HIGH RESOLUTION · BLOCKED` | Blocked by `ThermalState.MODERATE`/`SEVERE`, low battery, or low storage headroom. |

> [!IMPORTANT]
> **Separation of Native Resolution from Upscaling:** High-resolution mode must represent genuine, unbinned physical sensor pixel readout. Precision Cam **strictly forbids** digital bicubic/AI upscaling masquerading as high-resolution capture.

---

### 2.2 User-Readable Messaging for Stream Constraints

On many Android devices (such as budget and mid-range devices), the camera sensor hardware possesses a 50MP or 108MP physical matrix, but the device vendor restricts third-party Camera2/CameraX apps to a standard 8MP or 12MP binned YUV/JPEG stream.

When this occurs, Precision Cam displays a clear, educational explanation in the Resolution and Technical panels:
> *"Sensor Hardware: 50.0 MP matrix discovered in camera characteristics. Active Pipeline: Constrained by device vendor to 8.0 MP (3264 × 2448) stream. High-resolution unbinned capture is not exposed to third-party applications on this firmware."*

This protects the user from confusion and reinforces the product's reputation for absolute technical truthfulness.

---

## 3. The Multi-Stage Computational Imaging Lifecycle

Computational photography operations (such as neural denoising, portrait depth calculation, and document perspective unwarping) must never operate as a synchronous black box. 

Precision Cam enforces an explicit, resilient **5-Stage Computational Processing Lifecycle**:

```
┌───────────────────────────────────────────────────────────────────────────┐
│              COMPUTATIONAL PHOTOGRAPHY LIFECYCLE PIPELINE                 │
├───────────────┬───────────────┬───────────────┬──────────────┬────────────┤
│ 1. CAPTURING  │ 2. PRESERVING │ 3. PROCESSING │ 4. VALIDATING│ 5. SAVED   │
│ Sensor burst  │ Atomic write  │ Background ML │ Hash & media │ Published  │
│ acquisition   │ to private    │ inference     │ integrity    │ to Media-  │
│ (In-Flight)   │ storage       │ (CPU / GPU)   │ check        │ Store      │
└───────────────┴───────────────┴───────────────┴──────────────┴────────────┘
```

### 3.1 Detailed Lifecycle States

1. **Stage 1: Capturing (Sensor In-Flight)**
   * **State Indicator:** Shutter button scales down with subtle white pulse ring around viewfinder (60ms).
   * **User Feedback:** Viewfinder freezes momentarily or crossfades to live stream; status reads: `"Capturing exposure..."`.
2. **Stage 2: Preserving Original (Non-Destructive Safety Gate)**
   * **Rule:** Before any computational modification, neural filtering, or geometric warping occurs, the raw/unprocessed JPEG sensor frame is atomically written to app-private storage:
     `files/retained_originals/{token}_original.jpg`
   * **Safety Guarantee:** If the app is killed by the OS or a neural worker crashes, **the original photo is never lost**.
3. **Stage 3: Processing (Background Worker Execution)**
   * **User Feedback:** The UI remains 100% interactive. Shutter returns to ready state for the next photo. The bottom-left thumbnail slot displays a subtle rotating amber progress ring with status:
     `"Enhancing detail..."` (or `"Calculating depth..."`).
   * **Language Restraint:** Primary UI uses restrained human terms (`"Enhancing detail"`, `"Stacking frames"`). Jargon like `"CPU Core 4 Inference at 5.26s"` is strictly reserved for the Technical Panel.
   * **Worker Threading:** All processing runs on isolated background workers (`PhotoWorkers.media` / `NeuralWorkers.inference`) with strict thread priority ceilings (`THREAD_PRIORITY_BACKGROUND`).
4. **Stage 4: Validating Output (Integrity & Safety Check)**
   * Output image is verified for non-zero byte size, valid JPEG/DNG headers, and structural integrity.
   * Metadata (EXIF orientation, timestamps, lens telemetry) is embedded.
5. **Stage 5: Completed & Saved (Durable Publication)**
   * Image is committed to Android `MediaStore` (`DCIM/Precision Cam/`).
   * Thumbnail slot updates with the finished image.
   * An unobtrusive green badge flashes: `"Saved to Gallery"`.

---

### 3.2 Failure Handling & Graceful Degradation

If computational processing fails (e.g. out-of-memory error during neural segmentation, neural timeout, or user motion abort):
1. The application **does not crash or discard the capture**.
2. The engine immediately falls back to the preserved sensor original (`_original.jpg`).
3. The original is published to MediaStore, and the user is informed with an honest toast:
   `"Enhancement unavailable. Original sharp photo saved to Gallery."`
4. The private recovery journal records the failure reason without blocking subsequent captures.

---

## 4. Dual-Buffer Review: Original vs. Enhanced Comparison

To demonstrate computational quality without imposing destructive edits, Precision Cam provides a **Dual-Buffer Comparison Review** in the gallery preview:

```
┌──────────────────────────────────────────────────────────────────┐
│                   DUAL-BUFFER COMPARISON VIEW                    │
├──────────────────────────────────────────────────────────────────┤
│                                                                  │
│            ORIGINAL SENSOR           COMPUTATIONAL               │
│               [ NATURAL ]                 [ ENHANCED ]           │
│                         \                 /                      │
│                          \   SPLIT BAR   /                       │
│                           \      │      /                        │
│                            \     │     /                         │
│                                  │                               │
│                                  │ ◀ █ ▶                         │
│                                  │                               │
│                                  │                               │
│                                                                  │
├──────────────────────────────────────────────────────────────────┤
│  [ Keep Enhanced Only ]   [ Keep Both ]   [ Revert to Original ] │
└──────────────────────────────────────────────────────────────────┘
```

### 4.1 Interactive Comparison Controls
* **Split-Screen Slider:** A vertical dividing bar (`CamColors.Gold`, 2dp) with a draggable central handle allows the user to swipe left and right across the captured image:
  * Left side: Unprocessed Natural JPEG.
  * Right side: Computationally enhanced image (e.g. neural denoise, depth bokeh, or perspective rectified document).
* **Toggle Action:** Tapping and holding anywhere on the screen temporarily reveals the unenhanced original; releasing snaps back to the enhanced version.
* **Storage Options:**
  * **Keep Both:** Exports both images to MediaStore with distinct suffixes (`_ORIGINAL.jpg` and `_PORTRAIT.jpg`).
  * **Keep Enhanced Only:** Saves enhanced version and purges private original.
  * **Revert to Original:** Restores natural original and discards enhanced file.

---

## 5. Truthful Progress Indicators

> [!CAUTION]
> **Anti-Simulation Directive:** Under no circumstances may the application display fake progress bars, simulated percentages (e.g. artificial 0%–100% clocks), or false completion checkmarks.

* **Indeterminate Radial Progress:** For tasks with variable processing time (such as neural denoising or perspective rectification), the thumbnail slot renders a clean, continuous indeterminate circular progress ring (`strokeWidth = 2.dp`, `color = CamColors.Amber`).
* **Discrete Step Progress:** For multi-frame capture (such as computational night mode or HDR burst), the progress indicator displays exact, verifiable frame counts:
  `"Capturing frame 3 of 8"` (grounded in actual `ImageProxy` acquisition callbacks).

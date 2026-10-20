# P1.10 — Technical alignment of the late UX/QA handoff

Date: 2026-10-20. Read directly with `git show`, no merge or Antigravity-owned edit.
Latest supporting branch: `p1/antigravity-camera-ux`, commit
`b248e019de25ead5aa7732f5096cdef7df33cd68` (published during final verification).
Reviewed: `P1_10_PREMIUM_POLISH.md`, `P1_10_VISUAL_PERFORMANCE_GATE.md`,
`P1_10_ANTIGRAVITY_HANDOFF.md`, `HIGH_RESOLUTION_CAMERA_UX.md`,
`ADAPTIVE_QUALITY_EXPERIENCE.md`. Earlier reference: `02db3b9`.
The owner confirmed the audit was still developing at the start; this document
supersedes the initial unavailable status. A document's Approved label is not
owner acceptance or evidence that its listed tests were executed.

Engineering checkpoint: `aa1728df27762aa8076489faefafdf4c231776dd`.
Bounded UI fixes: `39f291955d7fca18f7597d8faec4eb64cb4ee4bd`.
The new hold regression also exposed stale visual state references in reused
AndroidView listeners; those references are now stable and each metering point is
stamped/filtered by the current generation. No focus command or capability proof
was redirected to a different camera. The original regression failure is retained
in the development history, not removed by weakening the test.
Generation fix: `bc442ec9df2807980c1eb8eefe9b2d8926a72210`.
Final source: `ff2c6097ac9b518e6e43acc15bee8e83c676193f`. The native regression
also found that contextual EV exposed its range and name in separate nodes.
`clearAndSetSemantics` now exposes one adjustable control without decorative child
nodes. The accessible centre-meter command reaches the camera and the five-second
stationary-contact/release-expiry test passes locally. This is accessibility-node
and injected-touch evidence, not spoken TalkBack or physical ergonomics acceptance.
Final executed checks: [P1.10 report](P1_10_RESOLUTION_PERFORMANCE_REPORT.md).

| Finding / proposal | Disposition and technical reason |
| --- | --- |
| Reticle disappears under a stationary finger | **Implemented** 4.5s inactivity timer paused throughout native preview or contextual EV contact; generation invalidation resets it. Removed per-move timer restarts; native hold/release regression added |
| Bottom HUD collisions | **Partially resolved**: non-urgent transient notices moved to the top. Persistent capture/storage failures remain prominent. Zoom and the existing accessible EV tray remain independently usable |
| Remove bottom EV drawer | **Deferred** pending equivalent accessible discovery/keyboard/TalkBack path. Contextual EV currently needs qualified metering first; removing the alternative could remove exposure access. No fixed +/-2 EV range: use verified rational step/range |
| Telemetry capsule, PHOTO styling, thumbnail choreography, glass dialogs, tablet/fold posture | **Deferred** visual polish, not needed for the bounded performance/runtime increment. No decorative animation or rebind added; physical ergonomics/owner acceptance pending |
| 36/44dp interactive targets in some examples | **Rejected** where they conflict with the 48dp minimum. Keep existing measured targets; font200% and TalkBack voice are not certified by a default-scale accessibility-node test |
| Truthful resolution/latency disclosure | **Implemented foundation**: advertised/requested/negotiated/acquired/saved dimensions plus independent timings. No marketed sensor MP, assumed binning, unsupported optical detent, AUTO flash or high-resolution toggle |
| RAM/core-count animation tiers or 180 MB high-resolution admission | **Rejected as qualification**. Those heuristics cannot establish measured buffer cost, thermal safety, driver/session support or fluidity; use measured workload/device budgets |
| Natural universal/instant/pure sensor output, zero thermal strain | **Rejected factual guarantees**. Natural means no app enhancement; OEM ISP/JPEG processing remains. Capture can be unavailable, slow, thermal-blocked or retained. No phone latency/quality/energy measurement in this iteration |
| Advanced profile selectable whenever PhotoDecision.Available | **Rejected condition**: Available can be a Natural fallback. Require actual qualified planned profile/pipeline/recipe; new single-frame plans also require exact triple/session and physical qualification. No advanced profile is exposed now |
| Always capture on thermal fallback / automatically restore processing | **Rejected unconditional behaviour**: permission, critical thermal, recording and output verification gates can deny capture. Recovery/profile re-admission needs the actual current gates; UNKNOWN is not safe enhancement evidence |
| Five latency domains and fixed 30fps/16.6ms/120ms/150ms/200ms limits | **Useful target taxonomy, NOT measured PASS**. UI touch response, UI cadence, buffer presentation, sensor exposure/readout, app processing, storage and thumbnail decode are distinct. ExposureTime is not shutter-to-exposure lag; Camera2 timestamps are not displayed-buffer timestamps. Current data does not meet or establish every target |
| QA matrix marks API28 camera, 200% font, spoken TalkBack, sunlight contrast as PASS | **Not adopted as executed evidence**. API28 camera remains BLOCKED/OPEN; only storage/feedback fixtures passed. Font200%, voice, sunlight/physical contrast and owner acceptance are NOT RUN or pending here. No synthetic contrast calculation certifies readability in sunlight |
| Eight guided feedback categories | **Deferred** controlled UX extension; current voluntary allowlist and explicit Sharesheet preserved. Proposed ERR_* categories are not existing exported Kotlin error names |
| Private retention described as cache/re-encoding | **Corrected technical reference**: durable app-private files/journal, not disposable cache. Retry publishes a verified derived JPEG; no production bitmap recompression is introduced. Uninstall/clear-data loss warning remains |

## Canonical API and evidence references for supporting alignment

- Module `:core:contracts`; `PhotoPolicy.select(camera, current, permissionGranted,
  output, profile, budget, recipes, runtime)`. `CameraState.preview` is the
  viewfinder lifecycle; exposure, processing, saving and video have separate state.
- Existing `FallbackReason`: `MEMORY_LIMIT`, `TIME_LIMIT`, `FRAME_LIMIT`,
  `THERMAL_UNKNOWN`, `THERMAL_UNQUALIFIED`, `THERMAL_THROTTLED`,
  `PROFILE_NOT_QUALIFIED`, `PIPELINE_NOT_IMPLEMENTED`, `ENGINE_UNAVAILABLE`,
  `RUNTIME_UNAVAILABLE`, `RAW_BYPASSES_PROCESSING` and the other actual source enums.
  `THERMAL_LIMIT` is a CameraError, not that fallback enum. `BUDGET_EXCEEDED`,
  `UNQUALIFIED_RECIPE`, `UNSUPPORTED_PROCESSOR_BACKEND` and `HARDWARE_STREAM_OVERRIDE`
  are not existing PhotoPolicy fallback identifiers; do not invent them for prose.
- `SingleFrameGovernor` has its own typed planning fallbacks. It is not registered
  with the camera or a licence to display AppliedProcessing for an initialized engine.
- Current ordinary ceiling **12.9 MP**, not 12.5. Actual output can be much lower.
  Sensor array dimensions/default pixel mode alone do not prove binning state.
  Maximum sensor maps/capability flags remain advertised discovery, not route execution.
- Canonical P1.9 screenshots/evidence are in `docs/coordination/evidence/p19-emulator/`;
  current text evidence is in `docs/coordination/evidence/p110-p111/`. Refer to their
  exact source SHA/platform/result, not an assumed `.verification/evidence/` location.
- Frame timing instrumentation does not certify presentation FPS. Sensor timestamps
  on the local emulator were implausible; no FPS badge or timing guarantee follows.
  TextureView presentation can interact with the UI/render pipeline; measure both.

No supporting branch is merged, messaged or rewritten by this alignment. Antigravity
can update its own documents after reviewing these code/evidence references. Owner
and ChatGPT remain the independent reviewers; release scope/all 13 modes are intact.

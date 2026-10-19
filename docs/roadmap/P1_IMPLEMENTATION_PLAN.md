# P1 implementation plan

2026-10-19. Planned, not authorized. Objective: reliable real preview and JPEG
capture with truthful per-camera discovery. Begin only after owner approves P0
integration and Antigravity/independent review. No advanced image pipeline in P1.

| Order | Small deliverable / owner | Acceptance and verification |
| --- | --- | --- |
| 0 | Resolve P0 gate / owner, reviewer, Codex | Review Prompt A commits plus Antigravity docs; decide scope, API cohort, package ID and build-version patch plan. Explicit owner authorization recorded |
| 1 | Reproduce foundation / Codex | Clean checkout on supported JDK, install base SDK; wrapper core tests, debug assemble and lint pass. Resolve any documented limitations first |
| 2 | Android device adapter / Codex | Add CameraX 1.6.2 only where used; enumerate accessible IDs, Camera2 evidence/ranges, feature UNKNOWN handling. Permission-denied/no-camera tests; no assumptions from brand or ID order |
| 3 | Permission/lifecycle coordinator / Codex | Add CAMERA, optional features; correct denial/settings/revoke/resume behavior. Serialize bind/close; unit transition tests plus API 23/latest emulator |
| 4 | Real baseline viewfinder / Codex | Preview + ImageCapture JPEG at negotiated supported size. Bind then mark exact generation VERIFIED; first frame drives readiness. Front/rear only when accessible. Physical first-frame evidence |
| 5 | Capture and orientation / Codex | Single in-flight shutter, actual JPEG callback, focus/AE defaults, 0/90/180/270 saved orientation and intentional front mirroring. Failure closes buffers and recovers |
| 6 | Media repository / Codex | API 29+ owned pending MediaStore transaction; API 23–28 legacy WRITE maxSdk 28 with denial/SAF alternative. Valid publication URI only after close/verification. Storage-full, process-death and retry tests |
| 7 | Minimal camera UI integration / exclusive assignee after written agreement | Consume immutable capability/state/reason contracts, accessible shutter/gallery and recoverable errors. Adopt approved Antigravity states/tokens; assign feature/camera-ui exclusively before editing |
| 8 | Per-camera/lens selection / Codex + reviewed UX | Preserve only supported selection; invalidate bind evidence on switch. No simultaneous camera assumption, repeated-switch resource test and front feature independence |
| 9 | Performance and physical acceptance / Codex + QA | Measure warm/cold launch, shutter/publication, memory/lease counts; front/rear capture on older low-memory and modern device plus API splits. Populate reports with exact sample sizes |
| 10 | Handoff / owner/reviewer | Review against QUALITY_GATES and approved scope. No video/RAW/AI badge without implementation/evidence. Decide MVP recording as a later milestone |

Android-specific contracts may need richer Camera2 metadata and generation tokens;
change core types with tests and ADR notes before UI assumes them. State enum is
a planned protocol; implement and test the real reducer/coordinator in task 3.
Do not treat P0's synthetic policy tests as probe or lifecycle tests.

Antigravity inputs: UX/design tokens, screen/state maps, full mode specification,
device acceptance matrix, controlled quality protocol and prioritized P0 findings.
These remain under docs/ux, docs/modes and docs/qa on its own branch. Codex reviews
findings; disagreement is resolved through an ADR, never concurrent file editing.

Definition of P1 done: actual supported camera preview/JPEG save; truthful runtime
feature state; denied/revoked permission and no-camera recovery; lifecycle and
orientation correctness; tested storage API split; observed physical-device
results; build/unit/lint evidence; owner review. A shell, mock image or emulator-only
capture is insufficient. Recording, neural runtime, native code, custom HDR and
release/store publication are outside P1.

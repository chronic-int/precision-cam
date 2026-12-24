# P1 implementation plan

2026-10-19. P1 is explicitly authorized by the owner's camera-runtime assignment,
from approved P0 SHA 5030c2648eedda8e81121e0ebd9c9cfcb7878990. Objective: reliable
real preview and JPEG capture with truthful per-camera discovery. Implementation
and evidence are tracked in ../coordination/P1_CODEX_IMPLEMENTATION_REPORT.md;
this plan's acceptance criteria still require physical testing and owner review.
No advanced image pipeline in P1.

| Order | Small deliverable / owner | Acceptance and verification |
| --- | --- | --- |
| 0 | Resolve P0 gate / owner, reviewer, Codex | Review Prompt A commits plus Antigravity docs; decide scope, API cohort, package ID and build-version patch plan. Explicit owner authorization recorded |
| 1 | Reproduce foundation / Codex | Clean checkout on supported JDK, install base SDK; wrapper core tests, debug assemble and lint pass. Resolve any documented limitations first |
| 2 | Android device adapter / Codex | Implement 0.2 generation/provenance/exact-session/control contracts; add CameraX 1.6.2 only where used. Inspect IDs and Camera2 ranges, not brand/level tiers. Unknown/synthetic reports grant nothing; physical route access is separate from zoom |
| 3 | Permission/lifecycle coordinator / Codex | Add CAMERA and optional features. Execute tested CameraReducer effects through serialized Android operations, recheck proof before shutter, add bounded bind/finalization timeouts and real permission/recovery emulator tests |
| 4 | Real baseline viewfinder / Codex | Preview + ImageCapture JPEG at negotiated supported size. Bind then mark exact generation VERIFIED; first frame drives readiness. Front/rear only when accessible. Physical first-frame evidence |
| 5 | Capture and orientation / Codex | Actual acquisition-complete event separate from processing/publication; preserve preview while saving. Test targetRotation/display updates, surface recreation, fold/unfold/multi-window and 0/90/180/270 saved orientation without portrait locks or invented blackout targets |
| 6 | Media repository / Codex | API 29+ pending MediaStore; API 23–28 bounded WRITE and implied READ runtime grants/SAF. Durable private retention journal/count/uninstall warning, typed retained versus published outcomes, safe EXIF preservation and sanitized diagnostic derivatives. Test partial permissions, storage-full, process-death and partial output recovery |
| 7 | Minimal camera UI integration / Codex, explicitly assigned by owner | Consume immutable capability/state/reason contracts, accessible shutter/gallery and recoverable errors. Adopt approved Antigravity states/tokens. Native production Compose belongs to Codex; supporting UX/QA/site remain exclusively Antigravity-owned |
| 8 | Per-camera/lens selection / Codex + reviewed UX | Preserve only supported selection; invalidate bind evidence on switch. No simultaneous camera assumption, repeated-switch resource test and front feature independence |
| 9 | Performance and physical acceptance / Codex + QA | Measure warm/cold launch, shutter/publication, memory/lease counts; front/rear capture on older low-memory and modern device plus API splits. Populate reports with exact sample sizes |
| 10 | Handoff / owner/reviewer | Review against QUALITY_GATES and approved scope. No video/RAW/AI badge without implementation/evidence. Decide MVP recording as a later milestone |

Version 0.2 includes generation tokens, control descriptors and a tested pure
reducer. Implement their Android observation/coordinator boundaries, do not replace
them with flat UI enums or restore exported evidence as live proof. Add full RAW
calibration later, before a RAW pipeline uses it. Unit simulations are not actual
probe/lifecycle, ISP, thermal or image-quality results.

MASTER_PRODUCT_ROADMAP.md retains all 13 modes and distinguishes internal alpha,
MVP, public 1.0 target and full vision. No P1 task removes a public scope commitment.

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

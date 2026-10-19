# ADR 0006: Evidence scope, qualified adaptation and orthogonal camera state

Date: 2026-10-19. Accepted technical P0 refinement; no P0 acceptance or P1 approval.
Review input: Antigravity C-01 through C-08 at 48db4c74cf8f2a1e6d27a8c4c9b6e7174e857cc8.
Read the updated review at 7702a3a51f9f5f323aacef7ce30372ba8e0ee837 as the supporting
branch advanced independently. Adopt C-10's explicit RAW processing-bypass reason;
defer C-09 overlapping save queues until measured, bounded admission is designed.

Choose exact immutable session configurations plus independently scoped observations.
Session generations include camera ID, process nonce and monotonic process-wide
number. Reject synthetic/imported/stale proof. Add typed optional control ranges
without deriving physical lenses from logical zoom or hardware levels. Preserve
the simple two-output fallback while supporting explicitly verified larger sets.

Replace the free BurstCandidate with per-profile recipe/implementation/runtime
qualification. Match the exact tested recipe and device software/runtime tuple,
baseline encoding fallback, correctness, local model hash and thermal coverage.
Natural stays baseline; plan versus actual applied processing are separate values.
Maximum cannot just rename the same Adaptive execution. No engine/model is supplied.

Report memory, time, frame, thermal and unsupported-implementation causes separately.
Allow a measured reduced recipe at LIGHT/MODERATE only inside the live allowance.
Reject unmeasured warmth, UNKNOWN and SEVERE/CRITICAL overrides. The review's example
outdoor heating duration and universal frame-count reduction are not measurements
for this product and are not adopted as policy.

Replace the flat CameraState with viewfinder, exposure, processing, saving, video
and recovery axes. A pure reducer validates ordering/IDs/generations and describes
effects. Preview ACTIVE may coexist with processing/saving. Typed media distinguishes
private retention from publication. Finalization owns surfaces until terminal result;
photo work/retry cannot race it. The Android actor, IO durability and timing remain P1.

Use typed recording causes separately from output preservation. Document uninstall/
cache risks and diagnostic sanitization without destructive default metadata loss.
Do not copy unsupported timing/OEM claims into release evidence. Large-screen and
rotation behavior is specified as a P1 validation obligation, not a universal blackout.

Trade-offs: these are breaking P0 API changes (0.1 -> 0.2); supporting UX/QA documents
need owner/Antigravity reconciliation before integration. Public trusted-observer
types are not cryptographic attestation. Exact matching is deliberately conservative;
new session parameters must be added before feature use. Physical checks remain NOT RUN.

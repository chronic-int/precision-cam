# ADR 0005: Independent video ownership and conservative enhancement

Date: 2026-10-19. Status: accepted for P0 contracts.

Choose direct Recorder encoder-surface delivery for video, with its own event,
IO and finalization path. Photo fusion and inference never sit in that path.
During recording, freeze mode/lens/stream changes and refuse still session
rebinding until a concurrent route is independently qualified. Optional analysis
is bounded/latest-frame and disabled when its combination or budget is uncertain.

Every advanced photo route requires a validated simple capture/encoding fallback.
Unknown thermal status permits baseline photography but disables speculative
multi-frame work. Severe thermal suppresses advanced work; critical thermal
triggers recorder finalization and release. Maximum Quality cannot override limits.
No background recording is implemented or promised; foreground loss finalizes.

Reason: still-image latency/memory bursts are incompatible with uninterrupted
timestamped encoder delivery. Implicit shared executors and unbounded frame queues
can corrupt recordings or cause ANRs/OOMs. A recording profile cannot be reduced
mid-file by rebinding and still be called uninterrupted.

Cost: fewer simultaneous features initially; no record-time lens switch or still
photo. These restrictions are visible product behavior until devices and sessions
demonstrate a safe alternative. References: SYSTEM_ARCHITECTURE.md and R14/R18.

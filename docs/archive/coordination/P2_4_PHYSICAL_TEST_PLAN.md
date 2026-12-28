# P2.4 supervised physical validation plan

Status: **NOT RUN**. This plan does not reuse P2.3 physical PASS as P2.4 evidence.
No device is selected or installed by this document. Baseline physical Camera
source was `6ae8b646eb2433575690654b5382a8bd0d09519e`; future candidate identity,
source SHA, version, APK hash and certificate must be registered anew.

## Prerequisites

- Owner authorizes a new supervised session, exact signature-compatible install,
  neutral rear/front scenes, optional private screenshots and any audio test.
- Run the read-only Lab preflight against the explicitly selected physical device.
  Preserve all five coexistence identities and old journal files. Do not uninstall,
  clear data, grant/revoke sensitive permissions through an automated harness, or
  bypass the device lock. Owner approves Android permission prompts.
- Keep the actual P2.3 retained MP4 untouched unless the owner explicitly authorizes
  that exact recovery operation. Prefer a newly created disposable neutral clip.
- Snapshot RAM/disk/battery/thermal state; avoid thermal stress or storage filling.
  Do not infer sustained safety from one nominal thermal sample.

## Test matrix

| Case | Procedure | Evidence / acceptance |
| --- | --- | --- |
| Front Video | Neutral scene confirmed for front; switch from Photo to Video, record a short silent clip, finalize, return to Photo | New generation and negotiated quality, actual encoded dimensions/tracks/rotation, decode, live preview and real post-Video JPEG. No inference from rear support |
| Physical rotation | Start a new disposable silent clip; owner rotates portrait→landscape and back while recording, then stops | Recorder state, fixed/changed target rotation policy, actual MP4 matrix, decoded orientation and no false rebind/saved state. Forced display rotation alone is insufficient |
| Pinch | Owner performs actual two-finger zoom on the new build, then resets | Applied ratio, truthful rounded telemetry, continuously updating preview, no invented optical lens |
| Permissions / background | Owner handles permission choices; test denial before start, explicit background interruption and foreground recovery using a new clip | Exact error, generation invalidation, native Finalize, no unsolicited restart, valid retained versus published distinction. Mid-recording revocation only after separate owner agreement |
| Retained recovery | Prefer a new interrupted neutral clip; read-only verify journal/original, invoke explicit retry, inspect resulting Gallery file | Source/readback SHA-256 equality, closed container/tracks, pending-row commit, durable journal acknowledgement before original deletion. Preserve original on any failure. Original P2.3 clip needs specific approval |
| A/V synchronization | Explicit neutral audio authorization; use a registered visible tap/clap or other reproducible audiovisual event | Actual AAC/video tracks, timestamp/event offset with declared measurement uncertainty. Subjective playback remains separate from quantitative sync |
| Startup / switch | Register cold/warm conditions and screen-recording overhead; repeat a bounded count for permission-free launch and rear/front switching | Monotonic request, session generation/readiness and observed changing scene. `am start -W` permission-page time is not time-to-preview |
| TalkBack | Owner-led navigation through Photo, Video, Stop, sheets and recovery at normal/large text | Focus order, live announcements, correct enabled/disabled semantics and reachable controls; no source-only physical accessibility PASS |

## Publication and responsiveness profiling

Use the new numeric stage diagnostics: Stop→Finalize, worker queue, private sync
and inspection, source hash, copy/sync, readback hash, destination inspection,
provider commit, durable journal acknowledgement, retained inventory, main delivery
and saved-result composition. Composition is a UI commit proxy, not a displayed
pixel timestamp. Missing stages stay unknown rather than zero.

Preview callback gaps remain distinct from sensor-result cadence. The diagnostic
also correlates the worst callback gap with main-thread CPU consumed and callback
dispatch lag in the correct clock domain. These measurements narrow hypotheses;
they do not by themselves identify a blocking Binder call, prove frame presentation
or attribute a HAL/OS delay to the application. Register comparable clips, size,
quality, thermal/storage conditions and mirroring overhead before a before/after
claim. An emulator number is never smartphone performance.

Keep screenshots, photographs, videos and raw working logs private. Commit only
allowlisted numeric/error evidence, source provenance and test results. Restore
temporary display/font settings and stop only session-owned tooling. Record PASS,
FAIL, BLOCKED or NOT RUN per case; owner/ChatGPT retain independent acceptance.

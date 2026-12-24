# P2.3 stabilization backlog

Physical Camera source: `6ae8b646eb2433575690654b5382a8bd0d09519e`. Physical Denoiser source: `1a2f4bff47bc9481afb4f0f9c7f1078ed0c678bb`. Follow-up tooling/CI: `6fe16bb818157b3ea94cace764af466d61906a08`. Session 21–22 October 2026, one Infinix X6840 API36. See [full report](P2_3_PHYSICAL_VALIDATION_REPORT.md) for source-bound checks and limitations.

No critical or high-severity runtime/data-loss defect was established in the operations performed. This does not close untested failure cases. Recommendation stays **READY_FOR_MORE_PHYSICAL_TESTING**.

## Completed corrections

| ID | Finding and cause | Correction / evidence |
| --- | --- | --- |
| S-01 | Real installed Camera/CPU certificates differ from current CI candidates; updating would violate signing compatibility | Preserved both old apps; old updates remain BLOCKED. Owner-approved separate `.lab.p23` identity installed after exact preflight. Final executable hashes unchanged for normal app/old labs; five old Lab journal files unchanged |
| S-02 | Existing `.endsWith(".lab")` album test would misclassify the approved `.lab.p23` build | Explicit experimental build flag plus variant `MEDIA_ALBUM`; separate new-package storage/provider/album. Configuration, policy, native variant regression compilation and seven actual photo/three video publications passed |
| S-03 | Failed CI case had no actionable sanitized source location | Allowlisted project source-frame extraction plus privacy tests in 6fe16bb; 48 Python policies passed. Actual original UI failure cause remains open |

## Open issues and qualification gaps

| ID / severity | Status and evidence | Next action / acceptance |
| --- | --- | --- |
| S-04 **MEDIUM** CI visual instability | **OPEN**. Source-6ae camera suite had one carousel/sheets failure. Source-6fe passes 27/28 with legacy-only skip; Android code unchanged. No observed assertion location from original run | Reproduce on the same pinned API29 fixture, capture the new sanitized failure site and a private virtual-scene screenshot at the failed step. Distinguish app state race, test selector and emulator/HAL issue before fixing. Never remove assertions or relabel as a proven flake |
| S-05 **MEDIUM** publication latency / UI tail stalls | **INVESTIGATE**. Real FHD finalize→storage 3501.001 ms; Video UI callback maximum 473.126 ms, p95 21.160 ms in a 240-interval window; sensor-result cadence separately 33.774 ms | Register equivalent short clips and trace worker/I/O/main-thread stages. Keep finalization truth, private retention and integrity checks. No improvement claim without comparable before/after data |
| S-06 **MEDIUM** CPU Control Lab physical gate | **BLOCKED — SIGNING_MISMATCH_OWNER_DECISION_REQUIRED**. Existing old CPU APK preserved; new identity/Gaussian physical tests not run | Owner selects a non-destructive signing/identity strategy. Prepare exact compatible candidate and read-only preflight, then explicit install approval. Do not uninstall to make tests possible |
| S-07 **MEDIUM** remaining physical state cases | **NOT RUN** current-APK pinch, front Video, physical rotation during recording, permission denial/revocation/disconnect paths, quantitative A/V sync, exact startup/switch timings | Short supervised tests with neutral scenes; approved permissions only. Correlate UI/Recorder/media journal and decode output. Do not fill storage or force thermal stress |
| S-08 **MEDIUM** legacy Android | **OPEN / UNVERIFIED**. No physical old device; historical Windows API28 System UI/camera-service instability unlocalized; current CI API29 legacy publication case skipped | Preserve minSdk23. Reproduce with emulator/system/app evidence or use a separately authorized old physical device. Never infer Android6–9 compatibility from compilation/API36 success |
| S-09 **MEDIUM** photographic qualification | **NOT RUN** matched native-camera benchmark, moving/text/fine-detail/low-light protocol; rear indoor exposure ~40 ms at ISO1552 | Owner-controlled matched scenes and stable framing/lighting; compare acquired/saved dimensions, exposure, noise, detail and motion. No superiority claim or inferred cause from a JPEG quality integer |
| S-10 **MEDIUM** neural photographic qualification | **EXPERIMENTAL / ISOLATED**. DnCNN synthetic chart reference passes, ~5.26s inference/256² grayscale on ARM64; chart texture contrast ratio 0.8884. Peak, RGB color, full-resolution tiling, energy/thermal and real-photo benefit unqualified | Keep out of PhotoPolicy/UI. Qualify licensed real imagery, text/texture/color and bounded tiling/deadlines/peak memory with a registered CPU reference before considering a camera route. GPU/NPU not enabled |
| S-11 **LOW** catalog readiness wording | **OBSERVED** Photo/Video cards always say `Session required` even with active working Photo | Antigravity aligns copy/state mapping; Codex implements after agreement. Preserve planned modes and truthful unsupported states |
| S-12 **LOW** 200% text capsule | **OBSERVED** P2.3 LAB wraps tightly at left capsule border; essential actions remain reachable | Responsive badge sizing/wrapping per design, screenshots in both orientations at 100/200%; do not truncate experimental identity |
| S-13 **LOW** technical settings/semantics | **OBSERVED** raw `EXPLICIT` quality reason and long zoom float in accessibility description | Translate selection reason into truthful human copy; format applied zoom to meaningful precision. Unit/Compose semantic regression; no invented optical-lens mapping |
| S-14 **LOW** Video Gallery design gap | **OBSERVED** generic accessible gallery icon, no actual last-video thumbnail | Agree whether to add a bounded asynchronous video thumbnail. Must use published/explicitly recoverable output correctly, never label recording/finalizing as saved |
| S-15 **MEDIUM** accessibility qualification | **PARTIAL** physical layouts/200% text/observed 48dp hit parents passed; owner-led TalkBack, focus order/status announcements and calibrated contrast not run | Owner-led TalkBack script in Photo/Video, settings and recovery. Review numerical contrast separately. Smaller visual switch tracks are not automatically smaller hit targets |
| S-16 **LOW** diagnostic context | **OBSERVED** TechnicalPanel can show the previous front Photo measurement while the current session is rear Video; JSON itself explicitly retains `facing: FRONT` | Label capture history as last-photo evidence distinct from current session. Do not mutate provenance to make it appear current |

No proposed fix requires deleting retained media. Current new Lab still holds the valid interrupted private MP4; its retry/recovery path has not been exercised physically. Original Lab recovery contents remain UNKNOWN because only fixed-directory counts were authorized for inspection.

## P2.4 sequence and owner decisions

1. Independently review source-bound physical/CI reports and the private screenshot inventory. Antigravity owns visual decisions; Codex owns production Compose/runtime changes.
2. Diagnose S-04 before treating the CI visual gate as repeatably stable. Keep the original failed run in evidence even if subsequent runs pass.
3. Run a bounded physical matrix for S-07/S-15 and actual retained-media recovery. Record rotation/permission interruption honestly; do not use emulator results as physical passes.
4. Profile S-05 under comparable conditions, then apply a minimal measured fix if needed.
5. Obtain owner decision for future stable internal signing or a separate CPU Lab identity; do not create production credentials without authorization.
6. Keep DnCNN, extensions, RAW, Pro and high-resolution routes isolated/discovery-only until their own gates pass. Preserve all 13 planned modes.

No merge, release, new public downloads or production-readiness claim is authorized by this backlog. Documentation commits do not constitute a newly tested Android executable.

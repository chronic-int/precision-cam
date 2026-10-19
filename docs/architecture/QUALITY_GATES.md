# Quality gates and benchmark plan

Proposed 2026-10-19; numeric thresholds require owner/device-cohort approval.
These are targets, not achieved results. Antigravity owns the detailed QA test
cases and device matrix, now preserved in integration/p0; this lead document
defines the technical measurement contract. Earlier evidence is retained in
coordination/BUILD_AND_TEST_RESULTS.md; current alignment evidence belongs to the
[final technical handoff](../coordination/P0_CODEX_FINAL_HANDOFF.md).

## Release acceptance targets

| Area | Proposed gate and denominator | Required evidence |
| --- | --- | --- |
| Supported JPEG capture | >=99% valid published outputs across >=1,000 attempted shutters per release device/configuration, excluding only documented user cancellations | Attempt IDs, selected tuple, callback/publication result, decode/EXIF checks and failures |
| Lifecycle recovery | 100/100 foreground-background/rotation/permission-recovery sequences recover or show actionable unavailability; no stale recording | State/event traces; physical + emulator, process death and permission revoke included |
| Crash-free capture sessions | >=99.9% sessions across >=10,000 aggregate pre-release physical sessions; session = camera entry through exit | Local test harness crash/ANR/OOM counts, denominator and cohort. Small samples cannot certify the rate |
| Preview start | Baseline warm p95 <=1 s, cold p95 <=2 s on agreed release cohorts | At least 30 warm/10 cold launches; monotonic entry/bind/first-frame timestamps |
| Shutter latency | Baseline warm p95 <=500 ms from accepted tap to sensor capture; report save latency separately (proposed p95 <=1.5 s) | >=100 captures, exposure/scene fixed; tap, capture, callback, encode and publication timing |
| Viewfinder | Sustained negotiated 30 fps where supported; <=1% frame gaps >100 ms in a 60 s baseline session | Frame timestamps and UI jank traces; do not mistake display refresh rate for camera FPS |
| Video | For verified 1080p/30 SDR: ten-minute clip, no crash/ANR/corrupt output, <=1% dropped frames, absolute A/V drift <=100 ms | Decode and presentation timestamps, audio sync marker, encoder statistics, ten-minute thermal trace |
| Memory | No OOM/ANR in the run; measured peak stays within reserved managed/native/GPU budget and does not grow across 100 capture cycles | Process PSS plus allocator/native/GPU evidence and outstanding lease counts; total RAM alone is insufficient |
| Thermal/fallback | Every forced budget/thermal/unknown transition selects the documented path; no recording interrupted by optional enhancement | Unit policy cases + physical stress. Severe drops optional work, critical finalizes/releases; recovery hysteresis measured |
| Formats | Every verified JPEG/YUV/RAW route yields correct size/stride/color/orientation/metadata; unsupported formats never appear as working | At least 20 outputs per supported route, independent decoders and DNG validators where applicable |
| Accessibility | Meaningful TalkBack labels/state announcements, >=48 dp future touch targets, contrast >=4.5:1 normal text, 200% font usable | Screen reader, contrast tooling, portrait/landscape/cutout and switch/touch checks |
| Privacy/denial | No capture before grant; microphone denial preserves Photo; no network needed, no location by default, no personal data in logs | Permission/airplane-mode tests, merged manifest review, local network/log inspection |

If a baseline cohort cannot meet a latency/FPS target, report the measured result,
supported negotiated configuration and product trade-off; do not silently relabel
a miss as PASS. Future enhanced processing has its own user-visible p95 deadline
from the qualified recipe; no blanket latency claim for Night or Maximum Quality.

## Test layers and cohort coverage

| Layer | P0/P1 use | What it cannot prove |
| --- | --- | --- |
| JVM unit | Provenance/generation and exact combination matching, per-camera controls, RAW/refusal/bypass, qualified profile/resource admission, overflow, orthogonal state ordering and record/finalization isolation | Real sensor timing, Android lifecycle callbacks, HAL/encoder correctness, JPEG quality, lens behavior or actual thermal safety |
| Android build/lint | SDK/dependency/resource/manifest and static API validation | Runtime UI/camera behavior or permission results |
| Emulator API 23, 28, 29, latest stable | Launch, permission states, navigation shell, rotation, process death, MediaStore API split and basic simulated camera plumbing | Actual RAW/manual/lenses, image quality, sustained encoder/thermal/energy |
| Physical low-memory/older API | Simple rear/front JPEG, legacy publication/SAF, lifecycle, memory/unknown thermal | Other OEM/device feature behavior |
| Physical API 29+ budget/mid-range | Thermal callbacks, supported SDR video, fallback correctness, storage loss | Higher-end feature availability |
| Physical recent high capability, >=3 OEM families across fleet | Per-lens RAW/manual/extensions/high speed when exposed; quality and sustained load | Private/OEM feature access; model name alone verifies nothing |
| Physical front-only/no-camera/external where feasible | Optional feature declarations and graceful absence, front-camera feature independence | Rear capabilities |

Do not promise a named model's features without its collected report. Include
minimum/latest APIs and software updates. API 23 installability requires actual
runtime tests despite minSdk/manifest merger accepting it. Camera-less emulator
is a useful error case, not a replacement for a physical device.

## Reproducible benchmark procedure

Record app commit, runtime/OS/API, anonymized device class/software version,
camera ID alias/lens, exact session/profile/size/FPS/color settings, battery/charging,
ambient illumination and temperature, free space, thermal state and process budget.
Allow a documented cool-down; randomize app order. Use fixed scene, tripod, matching
FOV, focus/exposure and lighting; separately include moving subjects/handheld.
Keep originals/RAW and encoded outputs with private test IDs and timestamps.

Compare to the built-in camera with matching modes/settings where possible, but
record unmatched OEM processing/FOV/exposure instead of claiming equivalence.
Use blind randomized viewing for detail, noise, dynamic range, skin tones, motion,
ghosting, halos, false texture and text integrity. Where credible use a calibrated
chart/ground truth for color error, resolution, noise and dynamic range. PSNR/SSIM
without registered ground truth is not an absolute quality score. Report both
subjective preferences and artifact failures, timing, battery/energy and heat.
No stock-camera superiority claim without repeatable controlled evidence.

Reports use PASS / FAIL / BLOCKED / NOT RUN, with sample sizes, failures and raw
trace links. BLOCKED means a named prerequisite prevented an attempted check;
NOT RUN means no execution. All hardware/quality/energy results for P0 are NOT RUN.

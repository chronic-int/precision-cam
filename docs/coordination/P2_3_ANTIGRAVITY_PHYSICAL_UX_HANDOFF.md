# P2.3 physical UX handoff to Antigravity

Prepared for independent review; no message, merge or edit was made to Antigravity's branch. Design authority remains Antigravity; production Compose/runtime authority remains Codex.

Tested Camera source **`6ae8b646eb2433575690654b5382a8bd0d09519e`**, package `com.precisioncam.app.lab.p23`, version `0.2.3-p2-lab-p23-dev` / code8. Referenced design **`ffb64e6f1eae4d339e3c2b519fe83b0b2a24c8a1`**: `docs/ux/P2_2_FINAL_VISUAL_DIRECTION.md`, `docs/coordination/P2_2_DESIGN_EXECUTION_HANDOFF.md`, `docs/qa/P2_2_IMPLEMENTATION_VISUAL_GATE.md`. Later tooling source **6fe16bb818157b3ea94cace764af466d61906a08** changes no Compose code.

Physical display: Infinix X6840 Android16, 720×1576, density280 (1.75). Tests cover portrait, forced-display landscape and 200% system text. Device settings were restored. This does not qualify hand posture, TalkBack or rotation while recording.

## Actual implemented experience

| Flow | Physical observation |
| --- | --- |
| Photo | Compact top capsule; dominant FIT_CENTER 4:3 portrait stage; actual last-photo thumbnail; responsive shutter; camera switch; zoom/EV panels and center/edge focus reticle |
| Focus | Rear feedback says autofocus reported success and sharpness was not measured. Fixed-focus front says metering request completed. No fake sharpness confidence |
| Video | Dedicated red Record/Stop; real REC/timecode; Pause/Resume; FHD came from actual capabilities and resulting 1920×1080 files; microphone off by default and explicit permission/opt-in for sound |
| Finalization | Not-yet-saved feedback before publication; interrupted output shown as private retained output, not saved. The real interrupted MP4 remains intact |
| Busy safety | Photo attempt did not leave recording; no still shutter/camera switch; Gallery disabled. Navigation cannot disguise an active recorder as Photo |
| Modes library | All 13 entries present; only Photo and Video execute. Planned modes inactive; Portrait/Night state reflects unsupported extension queries |
| Landscape / sheets | Capture and primary navigation remained reachable; Close visible and clickable after partial scroll in settings/library |
| Large text | Essential actions remain accessible in both orientations at 200%; responsive primary-navigation layout observed |
| Targets | 80dp shutter and observed 48dp actionable parents for icons, quality chips and switches. The smaller track/text visual bounds are not their hit target |

The owner's Gallery review confirmed the neutral photo opens/orients correctly and the audio clip plays image/sound without obvious desynchronization. This is owner feedback, not a controlled quality or A/V latency measurement.

## Actionable discrepancies

| ID | Severity / source | Evidence and recommended acceptance |
| --- | --- | --- |
| UX-01 | LOW — `ui/ObsidianChrome.kt`, mode-card status | Working Photo/Video cards still say `Session required`. Agree an active/available/unbound distinction based on actual mode/session state. Keep other modes `Planned · not active`; never label unsupported OEM capture ready |
| UX-02 | LOW — `ui/ObsidianChrome.kt`, instrument capsule | At 200% text the P2.3 LAB badge wraps against the left capsule border. Preserve the full experimental identity; agree padding/wrapping and compare 100/200% screenshots in both orientations |
| UX-03 | LOW — Video settings in `ui/ObsidianChrome.kt` | Raw reason `EXPLICIT` appears after configured-quality rebinding even without a fresh owner selection. Display accurate human copy; do not claim that this establishes sustainable FPS or stabilization |
| UX-04 | LOW — zoom control semantics in `ui/CameraScreen.kt:132` | Display rounds to 2.1x, but accessible text can carry the long applied floating-point ratio. Format useful precision without inventing a physical-lens badge |
| UX-05 | LOW — `ui/VideoControls.kt` Gallery | Generic accessible gallery icon rather than a real last-video thumbnail. Agree priority; any implementation must decode bounded/async and distinguish published versus retained media |
| UX-06 | LOW — `ui/CameraScreen.kt:209` TechnicalPanel | Last captured front Photo metrics remain visible when current camera is rear Video. JSON says FRONT correctly. Label previous capture provenance separately from current binding, rather than rewriting it |

The full implementation remains usable with these minor visual/copy issues; no inaccessible essential physical action was established. TalkBack, complete focus-order/status-announcement behavior, calibrated contrast, one-handed reach and current-APK pinch are **NOT RUN**. Do not treat source semantics or historical emulator screenshots as physical accessibility acceptance.

## Private visual evidence map

Images remain in ignored `.verification/p23-physical/screenshots-private/` for a supervised local review. **No physical screenshot or media is attached to Git, publicly uploaded or embedded in these reports.** Sanitized [UI inventory](evidence/p23-physical/ui-observations.json) records exact dimensions and SHA-256 values; it also distinguishes evidence from findings.

| Private filename(s) | Review purpose |
| --- | --- |
| `02-rear-preview.png`, `03-rear-captured.png` | Actual Photo chrome/viewfinder/thumbnail |
| `05-center-focus.png`, `07-zoom-applied.png`, `09-ev-applied.png` | Real focus, zoom and EV interaction |
| `11-front-live-neutral.png`, `12-front-captured.png` | Neutral front scene; preview mirrored relative to saved JPEG |
| `13-video-idle.png` through `18-video-audio-recording.png` | Idle/recording/pause/finalization/settings/audio-request states |
| `22-recording-lockouts.png`, `24-lifecycle-interrupted-retained.png` | Navigation lockout and truthful retained-media recovery |
| `25-photo-after-video.png`, `26-photo-landscape.png`, `29-video-landscape.png` | Successful post-Video Photo and landscape layouts |
| `27-mode-library-landscape.png`, `28-library-partially-scrolled.png` | Catalog and pinned Close behavior |
| `30-settings-landscape.png`, `31-settings-landscape-scrolled.png` | Settings at partial scroll with Close accessible |
| `32-landscape-large-text.png` through `35-portrait-large-settings.png` | 200% text, badge wrap, essential actions and sheets |

System status icons are incidental to private test captures, not diagnostic report fields. No notification content or Gallery screenshots were exported. Test media stays private and all originals on the phone are preserved. New screenshot collection still requires a neutral authorized scene and unlocked device; authentication is handled by the owner.

## Runtime truth to preserve in design and QA

- Actual OEM extension identifier is **BOKEH**, not `PORTRAIT`. BOKEH/NIGHT/HDR queries returned **UNSUPPORTED on both cameras** here; there was no extension binding/capture. Do not offer blur strength or ordinary JPEG disguised as an extension result.
- Actual Photo output on both cameras was **7,990,272 pixels**, not sensor-marketing 50/108/200MP. The 12.9MP limit is an exploration ceiling. No high-resolution adapter is enabled.
- FHD is supported by these actual files. No 60fps, stabilization, fixed frame-rate or codec menu should be inferred from design examples. Unknown telemetry remains unknown, never a fallback fake badge.
- Manual exposure, RAW and focus bounds are **advertised characteristics**, not applied Pro settings or working DNG. UI must not expose decorative ISO/shutter dials as functioning controls.
- Audio permission does not start a recorder or prove an active audio track. Keep explicit opt-in and truthful `Audio requested`; no fabricated VU meter.
- Finalize callback is not publication completion. A 3.5s finalize-to-storage result was measured; retain the not-yet-saved state and recovery visibility.
- DnCNN passed a synthetic grayscale reference in the isolated Lab, taking ~5.26s inference. It is not qualified camera enhancement; Natural JPEG remains independent.
- Keep all 13 planned modes: Photo, Portrait, Video, Pro Photo, Pro Video, Night, Panorama, Time-lapse, Slow Motion, Macro, High Resolution, RAW, Document.

## Gate and next review

Fresh source-6fe API29 CI: Camera 27 pass / 1 legacy-only not run, CPU Control 5 pass, Denoiser 3 pass. Source-6ae had one earlier carousel/sheets CI failure with an unlocalized cause. The later pass and physical observations do **not** close that failure; [backlog S-04](P2_3_STABILIZATION_BACKLOG.md) requires a reproducible diagnosis.

Request design alignment for UX-01 through UX-06 and an owner-led TalkBack/physical-ergonomics session. Codex should implement agreed targeted refinements with semantic/layout regression tests, preserving current capture/recovery state. Independent owner/ChatGPT review remains required; this handoff is not final design, P2 or release acceptance.

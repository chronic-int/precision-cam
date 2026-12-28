# Product requirements

P0 hardening, 2026-10-19. Owner approval pending. This is not a release
feature list. Detailed UX, mode interactions and device QA belong to Antigravity.

## Purpose and users

Precision Cam is a native, local-first Android camera for everyday photographers
who want dependable capture and natural images, and enthusiasts who want honest
manual controls and original data when a camera exposes them. Device branding,
purchase price and marketing names must not determine available features.

Support baseline: Android 6 / API 23 and later, with an accessible camera and
usable runtime session. This is an installation/API baseline, not a claim that
every mode works on every device. No camera is a supported empty/error state.

## Milestones

| Stage | Deliverable | Explicit limits |
| --- | --- | --- |
| P0 | Architecture, contracts, capability/fallback unit tests, labelled Compose shell | No live viewfinder, shutter, recording, hardware probing or image enhancement |
| Internal alpha / P1 | Actual CameraX preview and JPEG capture, camera permission recovery, per-camera probe, lifecycle, orientation, reliable media saving | Owner must authorize P1 after P0 review; this hardening task implements no Android camera adapter |
| MVP after P1 | Daily-use Photo plus supported SDR Video; front/rear selection, exposed lens selection, tap focus, AE compensation, zoom, gallery entry and settings | Each control needs runtime support and physical-device evidence; microphone optional |
| Public 1.0 target | Existing proposal: Photo/Video plus Pro Photo, RAW/DNG, supported Portrait/Night and qualified processing where available | This is not an owner-approved freeze. Any change to committed public 1.0 scope requires explicit owner approval; technical leads cannot silently remove modes |
| Full product vision | Photo, Portrait, Video, Pro Photo, Pro Video, Night, Panorama, Time-lapse, Slow Motion, Macro, High Resolution, RAW/DNG and Document; measured computational photography | All 13 modes stay on the master roadmap. Engineering order does not assign or remove a public release promise |

P1 completion does not itself complete MVP. MVP excludes custom neural inference.
Offline core capture must work on first launch with airplane mode and no account.
The master milestone/mode matrix and owner scope-change rule are in
`docs/roadmap/MASTER_PRODUCT_ROADMAP.md`. Modes outside the current 1.0 proposal
remain planned with release slot requiring owner decision, rather than silently
being excluded from a committed public target. No unilateral scope shrink is authorized.

## Mode inventory and capability gates

These are engineering scope gates. Antigravity's independently authored mode
specifications are preserved under docs/modes/; runtime mode contracts and any
unresolved release assignments still need reviewed implementation/owner decisions.

| Mode | Proposed stage | Required evidence / fallback |
| --- | --- | --- |
| Photo | P1/MVP | Exact Preview + JPEG route binds; supported size. Keep simple auto capture when enhancements cannot run |
| Video | MVP | Recorder + preview combination, encoder/profile, resolution/FPS/dynamic range. Try supported lower quality explicitly; never stall on photo processing |
| Portrait | 1.0 candidate | Available portrait extension on this camera/session, or separately validated segmentation; otherwise unavailable |
| Pro Photo | 1.0 candidate | Manual exposure/focus keys and valid ranges; omit individual unsupported controls |
| Pro Video | Full vision; owner assigns release | Manual controls must survive recording with correct timestamps and encoder configuration; auto video is a separately labelled option |
| Night | 1.0 candidate | OEM extension or measured multi-frame pipeline; baseline Photo is offered explicitly |
| Panorama | Full vision; owner assigns release | Alignment, seam/motion handling and capture guidance validated; no pretend panorama from one crop |
| Time-lapse | Full vision; owner assigns release | Stable timed capture, storage and timestamp encoding; interrupted session recoverability |
| Slow Motion | Full vision; owner assigns release | Exposed high-speed size/FPS plus constrained-session and encoder compatibility; playback metadata checked |
| Macro | Full vision; owner assigns release | Actual close-focus capability or accessible macro lens with measured focus distance; digital crop is labelled crop |
| High Resolution | Full vision; owner assigns release | Exposed full-resolution output/maximum-resolution sensor mode and supported session; no interpolated resolution claim |
| RAW/DNG | 1.0 candidate | RAW capability, RAW output/session and matching capture result/DNG metadata; never substitute JPEG silently |
| Document | Full vision; owner assigns release | Perspective/legibility processing and user review; never invent missing characters |

All modes start UNKNOWN until their adapter probes the selected camera. Runtime
support and implementation readiness are independent: a supported sensor does
not make an unimplemented feature available. Never advertise future modes as
buttons that appear to work in a release.

## Required product behavior

- Preserve real scene information, natural texture and predictable skin tones.
  User-facing processing names describe what actually ran. No invented text,
  faces, moon detail or generative replacement in the photography pipeline.
- Natural uses the simple camera route. Precision Adaptive can choose only
  qualified processing. Maximum Quality remains inside memory/thermal limits;
  it is a preference, never permission to block the viewfinder indefinitely.
- Exposure completion, processing and successful publication are distinct states.
  Never celebrate a saved photo until its media write is complete.
- No flash, manual control, stabilization or physical-lens promise without the
  specific feature and combination being exposed and validated.
- Do not request microphone for photography. A denied microphone allows Photo;
  Video may proceed silently only after clear acknowledgement.
- Capture artifacts remain local. No account, ad SDK, cloud photo upload or
  undisclosed telemetry dependency. Optional diagnostic exports require action
  by the user, redaction and no embedded photo data.
- Save orientation deliberately; front preview mirroring and saved-image
  mirroring are separate choices. Geotagging is off by default and out of P1.
- On storage failure preserve recoverable data, show an actionable error and do
  not publish corrupt or empty media. Do not delete unrelated media.

## Success measures and non-goals

Release targets and evidence collection are specified in
`docs/architecture/QUALITY_GATES.md`. Capture success, lifecycle recovery, latency,
frame delivery, memory/thermal behavior and output validity are per device and
per configuration. P0 does not meet these targets through unit tests alone.

Non-goals: support for every Android version; access to OEM-private cameras or
processing; a production camera in P0; stock-camera superiority claims; automatic
cloud backups; social features; generative detail; model downloads in this phase.
Model quality, licenses, native workload choice and public store identity remain
separate decisions with measurable evidence.

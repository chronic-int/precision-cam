# P2 Antigravity / runtime alignment

Historical P2.1 read-only design reference: p1/antigravity-camera-ux at **656cf4313ed80893d65b76901d5050a16c886ee8**, fetched21October2026.
Read P2_ANTIGRAVITY_IMPLEMENTATION_HANDOFF, P2_MULTI_MODE_NAVIGATION,
P2_VIDEO_PORTRAIT_PRO_UX and the responsive-layout reference using Git. No design
branch merge or Antigravity-owned file edit is made in this checkpoint.

The owner prioritizes working Video before later design/professional/processing
checkpoints. P2.1 implements functional Photo/Video navigation, a labelled13-mode
build library, actual record/pause/resume/stop/status, device qualities, microphone
opt-in and private recovery/export. This is not a claim that the full Obsidian Optics
2.0 visual redesign is already delivered or that other planned modes are operational.

Required runtime-truth corrections for the supporting design handoff:

| Design request/example | Engineering disposition |
| --- | --- |
| Still snapshot during recording | Not implemented: the owner's directive explicitly prevents still capture during recording. A future verified3-stream route needs separate scope/session/resource qualification. |
| Portrait ordinary-JPEG fallback under Portrait label | Rejected as a silent fallback. Until a real OEM/qualified processing route exists, show planned/unavailable and offer explicit Photo. |
| Simulated f/1.4–f/16, depth/distance-ready guidance | Requires actual adjustable extension/depth evidence; no decorative aperture, face/distance claim or synthetic success. |
| Fixed ISO/shutter/WB/EV ranges | Reference examples only. Future controls must use each camera/session's real verified limits; no fixed50–6400 ISO or30s promise. |
| Stereo calibrated dB meters | Deferred: no calibrated stereo amplitude source exists in this checkpoint. Audio request and actual encoded track are separately verified. |
| 1080p30,120/240fps,0.6×/2× optical routes, ISP thermal-shutdown explanation | Never assumed. Use discovered/current evidence; absence of a third-party high-speed route does not prove an ISP's thermal capability. |
| Time remaining from example bitrate | Deferred until measured recorder bitrate/headroom and uncertainty can be presented truthfully. Native elapsed time is implemented. |
| Freeze last preview texture while rebinding | Deferred pending allocation/privacy/latency review. An interrupted preview must not look live; no bitmap snapshot/rebind is added for decoration. |
| 40/44dp visual chrome | A48dp accessible interaction target must surround it. Native state remains the source of Record/Pause/Finalize feedback. |
| Automatic Document capture / GPU overlays / trained enhancement | Not present in P2.1. These require independently implemented and qualified later routes, not controls in a falsely complete mode strip. |

The13-mode vision and committed public release scope remain intact. Planned here
means unavailable in this build, not removed or rescheduled from the product roadmap.
Native P2 tests and the checkpoint report, not the design's target language, determine
what is tested. Physical sign-off of this P2 revision requires a new owner-authorized
session; earlier Infinix results are historical. Supporting UX/QA can align against
CameraMode, ModePolicy, PAUSED/busy recording phases and actual MP4 publication/retention
semantics in P2_MODE_AND_VIDEO_ARCHITECTURE.md. Final promotion remains independent.

## P2.2 implementation alignment — 21 October 2026

Read the later execution/visual handoff at Antigravity commit
`ffb64e6f1eae4d339e3c2b519fe83b0b2a24c8a1` through Git, without merging or editing
its owned files. The initial paragraph above describes P2.1 history. The new
[implementation report](P2_2_COMPOSE_IMPLEMENTATION_REPORT.md) records the actual
Obsidian Optics 2 delivery and source-bound screenshots.

Canonical components: `TopInstrumentCapsule`, `ModeCarousel` (Photo/Video/Modes),
`ModeLibrarySheet`, `UnifiedSettingsSheet`, `VideoCaptureDeck` and `VideoShutter`.
Portrait and landscape expose the same destinations; landscape navigation has
full header width. A fixed sheet Close stays above partially scrolled content,
including accessibility paint order. Targets remain at least48dp; native tests
cover both orientations and200% text. Actual TalkBack and OEM cutouts remain
physically unverified.

Telemetry uses actual negotiated JPEG dimensions or selected SDR candidates.
Unknown stays unknown: no illustrative8MP/FHD fallback, WIDE/optical badge, ISO,
f-stop, stabilization, depth, VU or storage-health claim. Recording shows native
elapsed time and real phases; audio requested is not proof of encoded audio.
Generation changes follow functional mode/camera/quality requests, not animation.

All13 modes remain represented. The11 unavailable modes open read-only Planned
information, without a fake session or silent ordinary-JPEG fallback. OEM BOKEH/
NIGHT/HDR discovery and bounded Pro proposals are foundations only. The trained
DnCNN application is separate from camera profiles. Supporting UX/QA should align
against the exact candidate's [advanced-mode status](P2_3_ADVANCED_MODES_REPORT.md),
not treat a model run or advertised capability as operational photography.

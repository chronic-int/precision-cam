# Master product roadmap and scope control

2026-10-19. Full vision is retained. This is an engineering plan, not a claim that
the modes exist or have passed physical testing. Overall P0 acceptance and P1
authorization remain with the owner after independent review/integration.

| Milestone | Purpose | Exit / authority |
| --- | --- | --- |
| P0 foundation/hardening | Credible architecture, contracts, tests, build/CI and UX/QA proposals | Owner acceptance after integrated independent review; current assignment does not declare it complete |
| Internal alpha (P1) | Actual CameraX preview/JPEG and truthful capabilities, lifecycle and saving | Separate owner authorization; physical capture evidence, no mock camera |
| MVP | Dependable everyday Photo/SDR Video and supported controls | Per-device acceptance, privacy, accessibility and recovery gates |
| Public 1.0 target | Existing proposal expands MVP with Pro Photo, RAW/DNG, supported Portrait/Night and qualified processing | Owner approves/finalizes scope. Any change to an already committed 1.0 requirement needs explicit owner decision |
| Full product vision | Complete camera experience, all modes below, measured adaptive Precision Engine | Mode-by-mode feasibility/quality/compatibility evidence; no silent removals |

## Mode matrix

An em dash means not included in that engineering milestone, not cancelled. Target
means conditional implementation on supported configurations, never universal
hardware support. Release slot TBD means owner decision, not an automatic post-1.0
exclusion. No existing owner-approved mode is removed by this matrix.

| Mode | Internal alpha | MVP | Existing public 1.0 proposal | Full vision / release scheduling |
| --- | --- | --- | --- | --- |
| Photo | Actual preview/JPEG | Full everyday controls | Target | Retained |
| Portrait | — | — | Target where qualified | Retained |
| Video | — | SDR recording | Target | Retained |
| Pro Photo | — | — | Target where controls qualify | Retained |
| Pro Video | — | — | Owner release decision required | Retained, release slot TBD |
| Night | — | — | Target where qualified | Retained |
| Panorama | — | — | Owner release decision required | Retained, release slot TBD |
| Time-lapse | — | — | Owner release decision required | Retained, release slot TBD |
| Slow Motion | — | — | Owner release decision required | Retained, release slot TBD |
| Macro | — | — | Owner release decision required | Retained, release slot TBD |
| High Resolution | — | — | Owner release decision required | Retained, release slot TBD |
| RAW/DNG | — | — | Target where qualified | Retained |
| Document | — | — | Owner release decision required | Retained, release slot TBD |

Natural is the supported baseline profile. Adaptive and Maximum are optional
qualified recipes with truthful requested/planned/applied state. They are not
active simply because a selector exists. Custom HDR/fusion, segmentation, native
acceleration and neural reconstruction are engineering tracks supporting the
vision; none is simulated or a dependency of basic capture.

## Scope change record

Before changing committed public 1.0 scope, record the requirement/mode, feasibility
evidence, proposed change, compatibility/quality consequence and explicit owner
decision/date. Reviewers/agents recommend; they do not self-approve reductions.
When scheduling is unknown, keep the mode visible here and mark the release
decision unresolved. Preserve Antigravity's independently authored documents;
reconcile any older tier labels through the authorized integration review.

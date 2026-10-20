# Precision Cam — P1.10 Technical & Design Handoff for Codex

**Document Status:** Approved P1.10 Technical Handoff (Agent B — Antigravity)
**Date:** 2026-10-20
**Repository:** `chronic-int/precision-cam`
**Working Branch:** `p1/antigravity-camera-ux`
**Technical Lead Branch:** `p1/codex-camera-runtime` (aligned through `5386a888dcb1a92c2a9afcbf70fd960c4912fac9`)
**Delivered Specifications:**
- [docs/ux/P1_10_PREMIUM_POLISH.md](../ux/P1_10_PREMIUM_POLISH.md)
- [docs/ux/HIGH_RESOLUTION_CAMERA_UX.md](../ux/HIGH_RESOLUTION_CAMERA_UX.md)
- [docs/ux/ADAPTIVE_QUALITY_EXPERIENCE.md](../ux/ADAPTIVE_QUALITY_EXPERIENCE.md)
- [docs/qa/P1_10_VISUAL_PERFORMANCE_GATE.md](P1_10_VISUAL_PERFORMANCE_GATE.md)
- [docs/qa/P1_10_ANTIGRAVITY_HANDOFF.md](P1_10_ANTIGRAVITY_HANDOFF.md)

---

## 1. Executive Summary & Acknowledgement

Antigravity formally commends Codex for the exemplary implementation of the **Obsidian Optics** architecture on `p1/codex-camera-runtime`. The migration to a true `FIT_CENTER` 4:3 viewfinder, tactile two-piece mechanical shutter, safe off-thread thumbnail decoding, and comprehensive safety panels represents extraordinary technical execution while maintaining absolute contract integrity.

In response to Codex's technical alignment review (`docs/coordination/P1_10_ANTIGRAVITY_TECHNICAL_ALIGNMENT.md`, commit `5386a88`), this handoff delivers a fully reconciled, truthful design specification. All non-canonical identifiers, outdated resolution numbers, unvalidated heuristics, and imprecise QA claims have been corrected.

---

## 2. P1.10 Factual Correction Ledger

```
+--------------------------------------------------------------------------------------------------+
| P1.10 FACTUAL CORRECTION LEDGER                                                                  |
+--------------------------------------------------------------------------------------------------+
| Area                  | Initial P1.10 Draft (Superseded)  | Reconciled P1.10 Contract Baseline           |
+-----------------------+-----------------------------------+----------------------------------------------+
| Ordinary Resolution   | 12.0 MP / 12.5 MP ceiling         | 12.9 MP ceiling (JpegCapturePolicy.MAX_PIXELS|
| Ceiling               |                                   | = 12_900_000L). Actual output can be lower.  |
+-----------------------+-----------------------------------+----------------------------------------------+
| Profile Admission     | PhotoDecision.Available enabled   | PhotoDecision.Available can be a Natural     |
| Logic                 | advanced profile badge            | fallback. Enhanced processing requires       |
|                       |                                   | MULTI_FRAME + matching profile + recipe.     |
+-----------------------+-----------------------------------+----------------------------------------------+
| Natural Capture       | Claimed universally instant, zero | Standard OEM ISP / demosaicing occurs.       |
| Reality               | computational delay, no thermal   | Subject to driver delays, heap reserves, and |
|                       | constraints                       | thermal limits (CRITICAL blocks capture).    |
+-----------------------+-----------------------------------+----------------------------------------------+
| Thermal Behavior      | Promised unconditional fallback to| CRITICAL denies capture completely via       |
|                       | Natural & automatic restoration   | UnavailableReason.CRITICAL_THERMAL or        |
|                       |                                   | CameraError.THERMAL_LIMIT. Re-admission      |
|                       |                                   | requires passing active generation gates.    |
+-----------------------+-----------------------------------+----------------------------------------------+
| Identifier Truth      | Invented BUDGET_EXCEEDED,         | Strictly verified Kotlin contracts:          |
|                       | UNQUALIFIED_RECIPE, THERMAL_LIMIT | FallbackReason (15 members), GovernorFallback|
|                       | as fallback enums                 | (21 members), CameraError (10 members).      |
+-----------------------+-----------------------------------+----------------------------------------------+
| Admission Rules       | Arbitrary heuristics (RAM < 3GB,  | Rejected as qualification. Admission requires|
|                       | <= 4 cores, 180MB headroom)       | validated WorkloadBudget.assess() and        |
|                       |                                   | EvidenceOrigin.DEVICE_OBSERVATION.           |
+-----------------------+-----------------------------------+----------------------------------------------+
| QA Evidence           | Marked API 28 camera, 200% font,  | Reconciled to exact test evidence:           |
| Reconciliation        | TalkBack voice, sunlight as PASS  | - API 28 camera runtime remains OPEN/BLOCKED.|
|                       |                                   | - API 28 storage/feedback fixtures PASS.     |
|                       |                                   | - Spoken TalkBack & 200% font: NOT RUN.      |
|                       |                                   | - Sunlight legibility: NOT RUN.              |
|                       |                                   | - FPS/latency: Target taxonomy, not measured.|
|                       |                                   | - UI test PASS != owner visual acceptance.   |
+-----------------------+-----------------------------------+----------------------------------------------+
| Retention Storage     | Described as cache / re-encoding  | Durable app-private files/journal            |
|                       |                                   | (RetainedPhoto), not disposable cache.       |
+--------------------------------------------------------------------------------------------------+
```

---

## 3. Prioritized Implementation Guidance for Codex

```
+--------------------------------------------------------------------------------------------------+
| PRIORITIZED IMPLEMENTATION ROADMAP FOR CODEX                                                     |
+--------------------------------------------------------------------------------------------------+
| Priority | Target Area            | Status & Action                          | File Affected     |
+----------+------------------------+------------------------------------------+-------------------+
| P0 (Done)| Contact-Aware Reticle  | IMPLEMENTED in 5386a88: 4.5s timer       | CameraViewfinder  |
|          | Timer                  | paused during touch contact              |                   |
| P0 (Done)| Top Transient Notices  | IMPLEMENTED in 5386a88: non-urgent       | CameraScreen      |
|          |                        | notices moved to top bar                 |                   |
| P1 (Keep)| Dual EV Access Paths   | Bottom EV drawer intentionally retained  | CameraScreen      |
|          |                        | for TalkBack / keyboard accessibility    |                   |
| P1 (Med)| Telemetry Capsule       | Group format/profile into central pill:  | CameraScreen      |
|          | Alignment              | [ NATURAL · JPEG · 12.2 MP ]             | ObsidianTheme     |
| P1 (Med)| Mode Label Subdual      | Subdue static "PHOTO" label in deck to   | CameraControls    |
|          |                        | eliminate visual heaviness               |                   |
| P2 (Low)| About Sheet Resolution  | Dissect preview vs JPEG vs sensor array  | CameraScreen      |
|          | Disclosure             | in TechnicalPanel per High-Res spec      | (TechnicalPanel)  |
| P2 (Low)| Voluntary Feedback      | Maintain privacy-safe allowlist; future  | CameraSafetyPanels|
|          | Triage Guidance        | guided categories keep explicit share    | FeedbackReport    |
+--------------------------------------------------------------------------------------------------+
```

---

## 4. Canonical Engineering & Evidence Checkpoints

All documentation cross-references must point to exact source commits and evidence paths:

| Milestone Reference | Commit SHA | Canonical Evidence Location |
| :--- | :--- | :--- |
| **Baseline Codex** | `3c45749b18e0d0b6ba110bea243182f7f58407ae` | `docs/coordination/evidence/p19-emulator/` |
| **Engineering Checkpoint** | `aa1728df27762aa8076489faefafdf4c231776dd` | `docs/coordination/evidence/p110-p111/` |
| **Bounded UI Fixes** | `39f291955d7fca18f7597d8faec4eb64cb4ee4bd` | `docs/coordination/evidence/p110-p111/` |
| **Generation Fix** | `bc442ec9df2807980c1eb8eefe9b2d8926a72210` | `docs/coordination/evidence/p110-p111/` |
| **Final Tested Source** | `ff2c6097ac9b518e6e43acc15bee8e83c676193f` | `docs/coordination/evidence/p110-p111/validation-local-final.json` |
| **Technical Alignment** | `5386a888dcb1a92c2a9afcbf70fd960c4912fac9` | `docs/coordination/P1_10_ANTIGRAVITY_TECHNICAL_ALIGNMENT.md` |

---

## 5. Scope Boundaries & Roadmap Invariants

1. **All 13 Camera Modes Preserved:** All 13 modes remain on the multi-milestone product roadmap. P1 remains strictly bounded to real baseline photo capture.
2. **Real Hardware Qualification Mandatory:** No advanced profile, neural pipeline, or optical lens detent may be marked active or certified without physical device testing (`EvidenceOrigin.DEVICE_OBSERVATION`).
3. **Owner & Community Review:** Visual aesthetic acceptance remains `UNDER REVIEW` by the product owner. Passing automated Android UI tests confirms component bounds and accessibility nodes, not subjective aesthetic satisfaction.

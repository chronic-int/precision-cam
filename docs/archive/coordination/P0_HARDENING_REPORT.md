# P0 final hardening report

Date: 2026-10-19 (Africa/Johannesburg). Technical P0 work, not overall acceptance.
Working branch: p0/codex-foundation. No P1 camera implementation, integration/p0
branch, Antigravity merge, force push or main update occurred.

## Baselines, ownership and commits

Starting tree was clean on a4398cb479e50999eae0c5d3557c7dff0c1c8e1b. Actual remote
heads were inspected before edits, then fetched without merging. Antigravity was
48db4c74cf8f2a1e6d27a8c4c9b6e7174e857cc8 at initial inspection. Its separate branch
advanced during this task to 7702a3a51f9f5f323aacef7ce30372ba8e0ee837; the updated
review was read directly with git show/diff and its C-09/C-10 follow-ups considered.
The actual merge base is a4398cb479e50999eae0c5d3557c7dff0c1c8e1b.

| Commit | Coherent change |
| --- | --- |
| 10c25c547ad12af4d58a5ade53c0cf65e8d6276a | Evidence/control/session, qualified processing, reducer, media/video contracts and tests |
| 9158765ca87483b73d00fbd86a2348d8f35e7bec | Pinned verification workflow, configuration task, lint warnings as errors |
| e58d0d791936b134dee4bf6c3f74af4ad76d6c1c | C-10 explicit RAW processing-bypass reason and regression test |
| fc7afc8104e7feddebe59394a83e3393490fe8e9 | Generic adapter permission/thermal failures take the same conservative state paths; regression tests |

The final documentation commit is reported in the final response; it does not alter
source/build/workflow inputs from fc7afc8. Every commit/push is on the working branch.
No Antigravity-owned path differs from the previously reviewed lead baseline.

## Findings triage

Resolved means contract/code/design resolution, not physical runtime validation.

| Finding | Disposition and reason | Deferred implementation |
| --- | --- | --- |
| C-01 thermal/resource conflation | RESOLVED: separate memory/time/frame/thermal/implementation reasons; fixed-overhead overflow-safe admission. LIGHT/MODERATE require exact measured recipe coverage and live limits | Actual thermal observation, qualification, governor/hysteresis and physical stress tests |
| C-02 profile placebo risk | RESOLVED: per-profile recipes, implemented/installed/runtime/model/correctness/fallback qualification, identical-execution guard, requested/planned/applied distinction | Engines, models and profile UI; none is active in P0 |
| C-03 fixed two-stream model | RESOLVED: immutable exact configurations and separate observed proof support explicitly verified larger sets without subset/superset inheritance | Actual binding and stream-combination tests |
| C-04 flat camera state | RESOLVED: orthogonal axes and pure tested reducer, acquisition event, unique IDs/scoped bind callbacks, finalization ownership, bounded recovery | Android actor, callback timing, workers, persistence and timeouts in P1 |
| C-05 missing controls | RESOLVED: scoped typed zoom/focus/EV/manual descriptors and separately verified physical routes; no optical inference from ratios | Populate descriptors and bind controls to real CameraX/Camera2 behavior |
| C-06 string video errors | RESOLVED: typed causes separately from None/Recoverable/Published media; photo and retry blocked during recording/finalization | Recorder/encoder/media adapter and actual interrupted-file recovery |
| C-07 private media/EXIF | CONTRACT/DESIGN RESOLVED: retained-vs-published types, uninstall/cache risks/count, durable recovery plan, targeted GPS/identifier handling and sanitized diagnostics while preserving useful metadata | Repository/journal, EXIF parser/rewriter and diagnostic exporter are P1 work, not claimed implemented |
| C-08 rotation/large screens | DESIGN RESOLVED; runtime deferred: adaptive layouts and target-rotation updates separate from changed surfaces; no portrait lock or fixed blackout claim | Fold/unfold/multi-window/display and capture-orientation device tests |
| C-09 rapid sequential shooting | DEFERRED deliberately: one in-flight photo operation remains bounded and deterministic. Keep preview active while processing/saving | Measure cadence, then design a memory-reserved bounded queue; do not assume a universal two-save allowance |
| C-10 RAW advanced-profile ambiguity | RESOLVED: RAW_BYPASSES_PROCESSING explains non-Natural preference while preserving original RAW route; no silent JPEG conversion | RAW adapter/metadata validation and user-facing localization later |

Rejected interpretations: unconditional MODERATE admission or a universal frame
reduction; deriving physical lenses/features from zoom/hardware level; treating
synthetic reports as device proof; activating unimplemented neural features;
blanket destructive metadata stripping; adopting example heating, save or blackout
timings as measured product evidence. These would contradict truthful adaptation.

## Architecture decisions

- Keep app + core:contracts and the existing Kotlin/Compose/CameraX direction.
  No camera backend, neural engine, NDK workload or release feature was added.
- Contract 0.2 binds verification to immutable configuration plus camera/process/
  generation. Source/data fixtures are not trusted live device evidence.
- Use exact recipe snapshots, real installed implementation identity and current
  runtime/model/resource context; measured reduced recipes can fit warmth without
  assuming thermal safety. UNKNOWN and severe/critical conditions stay conservative.
- Model viewfinder, exposure, processing, saving, recording and recovery separately;
  pure effects describe work that P1 adapters still must execute correctly.
- Media publication, recoverable bytes and interrupted operation causes are separate
  facts. Preserve useful EXIF/DNG data; diagnostics are allowlisted derivatives.
- Retain the tested build versions; CI pins actions/tool archive/checksum and JDK,
  verifies wrapper/direct version policy, compiles Android and treats lint warnings
  as errors. This is not transitive dependency locking or runtime-camera validation.
- Retain all 13 modes in the master roadmap. Engineering stages distinguish
  internal alpha/MVP/public 1.0/full vision; committed 1.0 changes require the owner.

## Validation and actual evidence

Local host: Windows 11/PowerShell, Temurin 25.0.1, wrapper Gradle 9.6.1,
AGP 9.3.1, Kotlin/Compose compiler 2.4.21, Compose BOM 2026.09.00, SDK 37.0 base,
Build Tools 36.0.0. No dependency versions were silently upgraded.

| Status | Exact check | Observed result |
| --- | --- | --- |
| PASS | `.\gradlew.bat -PcoreOnly=true verifyFoundationConfiguration :core:contracts:test --console=plain --max-workers=2` | Core-only mode/configuration passed; pre-C-10 suite 95 tests executed successfully |
| PASS | `.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:lintDebug --console=plain --max-workers=2` | Final source: BUILD SUCCESSFUL in 10s; 51 actionable tasks, 15 executed/36 up-to-date; 98 tests, 0 failures/errors/skips; final lint SARIF has 0 issues |
| PASS | `.\.tooling\actionlint.exe -shellcheck= .github\workflows\p0-verification.yml` | actionlint 1.7.12 syntax validation, exit 0; shellcheck unavailable locally |
| PASS | `git diff --check` and final staged whitespace checks | No whitespace errors; ownership and documentation links checked separately |
| PASS | Hosted [run 39215530949](https://github.com/chronic-int/precision-cam/actions/runs/39215530949) at 9158765 | Both contracts and Android jobs completed successfully; superseded source by C-10, not final-source evidence |
| NOT RUN to completion (superseded) | Hosted [run 39216408282](https://github.com/chronic-int/precision-cam/actions/runs/39216408282) at e58d0d7 | Contracts passed; Android job was cancelled by the newer final-source push through the workflow concurrency policy. Not counted as final-source PASS |
| PASS | Hosted [run 39216799300](https://github.com/chronic-int/precision-cam/actions/runs/39216799300) at fc7afc8104e7feddebe59394a83e3393490fe8e9 | Final-source contracts and Android jobs both completed successfully on Ubuntu 24.04 / Temurin 25.0.1; wrapper validation, configuration, JVM tests, debug compile and lint ran. No emulator/device test |
| NOT RUN | Physical camera/ISP, RAW/YUV/lenses, thermal/energy, neural, quality/stock-camera comparison | No connected-device measurement or engine implementation; unit fixtures and CI prove none of these |
| NOT RUN | Emulator install/launch, runtime accessibility/permissions/lifecycle, actual EXIF/MediaStore/legacy export recovery, release shrinking/signing | Outside implemented P0 shell; no fabricated results |

Earlier local attempts were FAIL due to warnings-as-errors for an unnecessary safe
call and a redundant test non-null assertion; both corrected. The retained final
commands above passed after those corrections. No failed/unfinished check is counted
as PASS. BLOCKED: none for required local build/unit/static checks; hardware is
NOT RUN rather than invented evidence. Hosted status is tracked independently.

Final suite distribution: CameraStateTest 27, PhotoPolicyTest 28, CapabilitiesTest
19, MediaOutcomeTest 11, WorkloadBudgetTest 9, RecipeQualificationTest 4 (98 total).
Tests cover old baseline invariants plus generation/provenance, exact multi-output
and mutable-alias resistance, controls, recipe/correctness/model/profile matching,
independent resource reasons and overflow, warmth qualifications, event ordering,
preview continuity, revocation, thermal-block preservation, bounded retry and
recorder-finalization isolation. Test helpers emulate trusted boundary values
solely inside tests; they are labelled unit simulations, not device reports.

Artifacts remain local/ignored: JUnit XML/HTML under core/contracts/build,
lint HTML/SARIF and debug APK under app/build. CI uploads reports only. SDK/cache,
local paths, credentials, images and signing material are not committed.

## Remaining risks and owner decisions

The Android observer/coordinator, exact acquisition timing, MediaStore/legacy
durability, encoder shutdown/timeouts, EXIF sanitization and actual UI state
consumption still need implementation. Do not treat constructors/flags as hostile-
code attestation or a successful media write. The trusted probe/registry must not
accept imported reports as live evidence. No physical thermal envelope or qualified
engine exists. Numeric performance thresholds remain proposed, not achieved.

Review AGP patch fixes and release shrinking/Windows risks before production;
debug CI is insufficient for release R8 behavior. Hosted image/SDK package revisions
and absent transitive lock/checksum metadata limit stronger reproducibility. Minimum
API 23 compilation is not proof of runtime compatibility on that API.

Owner decisions still required: reconcile/freeze public 1.0 scope, approve the P0
integration step and final acceptance after independent review, and authorize P1
with a physical-device cohort. None is self-approved here. Reconcile Antigravity's
updated review/status with C-10 and contract 0.2 without rewriting its branch.

## Exact integration handoff

Technical source/CI base: fc7afc8104e7feddebe59394a83e3393490fe8e9; final lead docs
commit is the pushed head reported by Codex. Supporting head reviewed:
7702a3a51f9f5f323aacef7ce30372ba8e0ee837. Shared ancestor:
a4398cb479e50999eae0c5d3557c7dff0c1c8e1b. Re-fetch/pin both heads in the separately
authorized integration task. Compare ownership-only diffs; combine the lead's final
documentation head with the agreed supporting commit, then review and rerun checks.
No integration branch or merge exists from this assignment. Main was untouched.

## Exact files changed from the reviewed baseline

<!-- HARDENING_FILES_START -->
```text
.github/workflows/p0-verification.yml
README.md
app/build.gradle.kts
build.gradle.kts
core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt
core/contracts/src/main/kotlin/com/precisioncam/core/camera/CaptureSession.kt
core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt
core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt
core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt
core/contracts/src/main/kotlin/com/precisioncam/core/media/MediaOutcome.kt
core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt
core/contracts/src/main/kotlin/com/precisioncam/core/processing/RecipeQualification.kt
core/contracts/src/main/kotlin/com/precisioncam/core/video/RecordingSession.kt
core/contracts/src/test/kotlin/com/precisioncam/core/ContractFixtures.kt
core/contracts/src/test/kotlin/com/precisioncam/core/camera/CameraStateTest.kt
core/contracts/src/test/kotlin/com/precisioncam/core/camera/PhotoPolicyTest.kt
core/contracts/src/test/kotlin/com/precisioncam/core/device/CapabilitiesTest.kt
core/contracts/src/test/kotlin/com/precisioncam/core/media/MediaOutcomeTest.kt
core/contracts/src/test/kotlin/com/precisioncam/core/performance/WorkloadBudgetTest.kt
core/contracts/src/test/kotlin/com/precisioncam/core/processing/RecipeQualificationTest.kt
docs/architecture/ADRs/0006-p0-contract-hardening.md
docs/architecture/ADRs/0007-reproducible-p0-ci.md
docs/architecture/CAPABILITY_CONTRACT.md
docs/architecture/MEDIA_AND_PRIVACY_CONTRACT.md
docs/architecture/PRECISION_ENGINE_CONTRACT.md
docs/architecture/QUALITY_GATES.md
docs/architecture/RESEARCH.md
docs/architecture/SYSTEM_ARCHITECTURE.md
docs/coordination/BUILD_AND_TEST_RESULTS.md
docs/coordination/FILES_CHANGED.md
docs/coordination/P0_CONTRACT.md
docs/coordination/P0_HARDENING_REPORT.md
docs/coordination/P0_STATUS_AND_HANDOFF.md
docs/product/EXPERIENCE_REQUIREMENTS.md
docs/product/PRODUCT_REQUIREMENTS.md
docs/roadmap/MASTER_PRODUCT_ROADMAP.md
docs/roadmap/P1_IMPLEMENTATION_PLAN.md
```
<!-- HARDENING_FILES_END -->

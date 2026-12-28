# P0 coordination contract

Status: initial technical contract; owner approval and independent review pending.
Prepared 2026-10-19 (Africa/Johannesburg). Scope: Prompt A and the shared product brief only.

## Inspection

`D:\PRECISION CAM` was empty, including hidden files, and was not a Git repository.
No applicable AGENTS.md was found in the workspace or its drive root. No existing
application, branches, remote, build conventions or user changes were present.
Git and Git Credential Manager are installed. Git author identity is configured.
JAVA_HOME points to Temurin 25.0.1; bare java on PATH points to Java 8, so builds
must use JAVA_HOME explicitly. Gradle 9.6.1 is installed. Android SDK environment
variables are unset; the usual local SDK directory is absent. Further build
verification and version research are pending. GitHub destination is requested
from the owner because there is no remote and connected repository search found
no Precision Cam repository. No hardware validation has run.

## Ownership and dependency boundaries

| Owner | Exclusive P0 paths | Responsibility |
| --- | --- | --- |
| Codex | app/, core/, root build/config files, README.md, docs/product/, docs/architecture/, docs/roadmap/, docs/coordination/ | Technical foundation, contracts, research, build and unit verification |
| Antigravity (owner starts separately) | docs/ux/, docs/modes/, docs/qa/ | UX/design specifications, complete mode behavior, device acceptance and image quality protocols |
| Reserved | feature/camera-ui/ | No modifications until a written ownership assignment and agreed UI integration contract |

Prompt B is not being executed here. The following is the written delegation for
the owner's Antigravity session: produce the Prompt B documents exclusively in
your assigned paths, review the lead contracts, and return findings rather than
editing architecture. Do not start from an assumed commit; use the handoff SHA.

Start with the smallest useful physical layout: app and a platform-independent
core contract module, subject to build verification. Preserve logical boundaries
for device discovery, capture, processing, neural execution, performance and video
in separate packages. Split into physical modules when implementation demands it.
App assembles core; core never depends on Android UI or app. Photo processing must
never block recording. A supported baseline capture route is always the fallback.

## Branch policy and sequence

1. Codex creates p0/codex-foundation and commits this starting contract.
2. Report its exact SHA in the initial handoff. Continue research and lead-owned
   deliverables on this branch; subsequent decisions are documented in ADRs.
3. Antigravity creates p0/antigravity-ux-qa in a separate checkout/worktree from the
   agreed initial SHA. Example (after fetching that SHA):
   `git worktree add ../precision-cam-antigravity -b p0/antigravity-ux-qa <SHA>`.
4. Antigravity reads later lead commits as needed through git show or a separate
   checkout. Refresh its base only through an agreed, clean fast-forward/rebase;
   never share a working directory or silently rewrite technical decisions.
5. Codex verifies and commits related units, then pushes only its feature branch
   to the owner's specified GitHub repository. Never force-push or update main.
6. Exchange diffs, commit IDs and observed build/test evidence. Resolve disagreements
   with a short decision record. Owner reviews and approves integration and P0.
7. P1 is a separate owner-authorized milestone. No P0 status implies its approval.

## Initial decisions and integration expectations

- Kotlin/Compose UI, CameraX mainstream capture, documented Camera2 needs only.
- Hardware level is evidence, not a feature tier. Unknown means disabled pending
  probing; individual formats and simultaneous stream combinations need evidence.
- Advanced modes and neural processing are unimplemented, never simulated.
- No model downloads, cloud capture dependency, accounts, ads or telemetry SDKs.
- UI consumes immutable capability/availability state and structured error reasons;
  capability claims must include operational/session evidence before offering them.
- Antigravity proposes UX and tests; Codex owns feasibility and release scoping.
- Lead quality gates are under docs/architecture/ so Antigravity's QA paths remain
  exclusive. Approval, actual device results and product thresholds stay distinct.

## Handoff template

Record repository URL/path, branch, exact base/head SHAs, files changed, commands
and observed results, NOT RUN hardware tests, blockers, outstanding decisions,
ownership changes (if any), and the next person's precise tasks. Never include
credentials, image content or personal device identifiers in reports.

## Lead implementation update (2026-10-19)

Initial handoff SHA: 92ec8a7ef7adbe8e933ef9a08cafdcaa318b5985. The owner subsequently
asked to create a GitHub repository; a private chronic-int/precision-cam repository
was created and configured as origin. Only p0/codex-foundation is to be pushed.
No main/protected branch or merge is part of this task.

The selected physical layout is app + core:contracts. Its six logical packages
preserve the initial ownership boundaries; ADR 0003 explains the smaller layout.
feature/camera-ui and all Antigravity documentation paths remain untouched.
Build versions, capability rules, local SDK provisioning and observed results
are recorded in the architecture and BUILD_AND_TEST_RESULTS documents. The original
inspection above describes starting conditions; it is not the final SDK state.
The local SDK/cache/build outputs are ignored and are not repository deliverables.

Overall P0 remains partial until Antigravity's documents, independent review and
owner approval exist. Prompt A's delivered scope is listed in FILES_CHANGED.md.

## Final hardening assignment (2026-10-19)

Continue the existing foundation at reviewed a4398cb; do not restart or implement
P1. Codex additionally owns .github/workflows/. Antigravity work was read using
Git at initial 48db4c7 and updated 7702a3a as its separate branch advanced; no
supporting files were changed or merged. Current review response, validated SHAs
and file list are in P0_HARDENING_REPORT.md.

Only p0/codex-foundation may be committed/pushed by this assignment. No main,
force push, merge or integration/p0 creation. The owner will separately authorize
integration after both agents finish. Supporting work exists but independent
integration review and acceptance are outstanding; overall P0 is not declared done.
Contract 0.2 introduces breaking typed APIs; reconcile those in the authorized
integration review while preserving each owner's independent commits.

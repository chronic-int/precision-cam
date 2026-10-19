# P0 controlled integration report

2026-10-19. Prepared under the owner's controlled-integration request. This is a
temporary staging integration for independent review, not final P0 acceptance,
main promotion, release approval or authorization to begin P1.

## Pinned inputs and merge

Repository: https://github.com/chronic-int/precision-cam (private).

| Reference | Exact SHA / recorded state |
| --- | --- |
| p0/codex-foundation | 03201ddb2c21925d0980c8c531b43305384a23b2 |
| p0/antigravity-ux-qa | 7702a3a51f9f5f323aacef7ce30372ba8e0ee837 |
| Common ancestor | a4398cb479e50999eae0c5d3557c7dff0c1c8e1b |
| integration/p0 merge commit | 7bbad750918299c8d773c143bb41bdc9cb8cb22b |
| Merge first parent | 03201ddb2c21925d0980c8c531b43305384a23b2 |
| Merge second parent | 7702a3a51f9f5f323aacef7ce30372ba8e0ee837 |
| Official main | Absent before integration; must remain absent pending explicit approval |
| Repository default branch | p0/codex-foundation; unchanged by this assignment |

Fetched origin with pruning before creating the integration branch. Both source
branches existed locally and remotely at the SHAs above, and both source
worktrees had empty `git status --porcelain=v1` output. They contained five
Codex-only and six Antigravity-only commits since their shared ancestor. Source
ownership diffs contained 37 Codex paths and eight Antigravity paths, with zero
overlap. Neither agent's worktree was used for integration edits.

Created an isolated managed worktree from the exact Codex head, created
integration/p0 there, and merged the exact Antigravity head with `git merge
--no-ff`. Git's ordinary merge succeeded without conflicts. No conflict
resolution, cherry-picking, squash, reset, history rewrite or force-push was
performed. Both complete source histories remain ancestors of the merge.

The integration branch contains this merge plus a documentation-only commit
adding this report. The final report commit / pushed branch head is identified
in the integration handoff response and Git history; the immutable merge SHA
above is the source/build/workflow revision validated below. The report's
addition does not alter any of those inputs.

Historical source handoff documents describe the earlier assignments, when
integration was not yet authorized. This report records the subsequent explicit
authorization and its staging result; it does not rewrite those historical
documents or infer permission to promote main.

## Files and commits preserved

Compared `git ls-tree -r` path, mode and blob identities against each exact
source commit, not just filenames. All 60 tracked Codex files are retained
unchanged. All eight changed Antigravity documents are retained unchanged. Their
union is exactly the 68-file merge tree, with no unexpected additions or
deletions. Both source SHAs pass `git merge-base --is-ancestor <source> <merge>`.
The merge adds eight documents and 1,650 lines relative to the Codex parent.
This report is the only subsequent file addition, making 69 tracked files.

Antigravity documents preserved verbatim:

- docs/ux/UX_FOUNDATION.md
- docs/ux/DESIGN_SYSTEM.md
- docs/modes/MODE_SPECIFICATIONS.md
- docs/qa/DEVICE_TEST_MATRIX.md
- docs/qa/ACCEPTANCE_TESTS.md
- docs/qa/IMAGE_QUALITY_PROTOCOL.md
- docs/qa/RISK_REGISTER.md
- docs/qa/P0_REVIEW_FOR_CODEX.md

The existing [hardening report](P0_HARDENING_REPORT.md) lists the 37 lead changes.
Preserved work includes the Android shell, root/module configuration and wrapper,
pinned CI, all Kotlin contracts and six test classes, architecture/ADRs, product
requirements and the master roadmap. The integration introduces no camera,
recorder, media repository, neural engine or other P1 implementation.

The resulting foundation combines scoped per-camera/session/control evidence;
overflow-safe resource admission and measured thermal qualification; truthful
profile/recipe/fallback selection; independent preview, exposure, processing,
saving, video and recovery state; typed recoverable/published media and video
errors; and independently authored UX, 13 mode specifications, compatibility
cohorts, acceptance proposals and image-quality protocols.

## Validation evidence

Tested from the isolated integration worktree at merge SHA
7bbad750918299c8d773c143bb41bdc9cb8cb22b. Local environment: Windows/PowerShell,
Temurin 25.0.1, Gradle wrapper 9.6.1, AGP 9.3.1, Kotlin/Compose compiler 2.4.21,
Compose BOM 2026.09.00, compile/target SDK 37, minSdk 23 and Build Tools 36.0.0.
Reused the ignored SDK installation through ANDROID_HOME/ANDROID_SDK_ROOT; no
SDK, credentials, host paths, local.properties or build products were committed.

| Status | Check | Observed evidence |
| --- | --- | --- |
| PASS | Ancestry, ownership and complete tree preservation | Two expected merge parents; both source heads ancestral; all 68 input files retain expected modes/blobs; zero source-path overlap |
| PASS | Full local P0 verification | Command below: BUILD SUCCESSFUL in 1m 28s, all 51 actionable tasks executed in the new worktree |
| PASS | JVM contracts | JUnit XML: 98 tests, zero failures, errors or skipped tests |
| PASS | Android debug compilation | app/build/outputs/apk/debug/app-debug.apk produced (11,660,645 bytes) |
| PASS | Android Lint | lint-results-debug.sarif contains zero issues; warnings-as-errors enabled |
| PASS | Core-only configuration and freshly rerun JVM tests | Command below: BUILD SUCCESSFUL in 23s, all five actionable tasks executed, 98 tests |
| PASS | Dependency/build configuration policy | verifyFoundationConfiguration ran in full and core-only modes; checks pinned direct versions, wrapper URL/digest, SDK policy and Android-free core boundary |
| PASS | Workflow syntax | actionlint 1.7.12, exit 0; shellcheck integration disabled because shellcheck is unavailable locally |
| PASS | Whitespace and merge index | git diff --check clean; git ls-files -u empty |
| PASS with documented limitation | Relative Markdown file links | No missing relative Markdown file links; 14 machine-specific file:/// links remain in the preserved independent review (see I-04) |
| PASS | Hosted integration verification | [Run 39219337990](https://github.com/chronic-int/precision-cam/actions/runs/39219337990) at exact merge SHA: completed/success; both contracts and Android jobs completed successfully, including wrapper validation, configuration, JVM tests, debug build and Lint |
| NOT RUN | Physical camera/ISP, per-lens stream binds, RAW/DNG, thermal/energy, neural or image quality | No physical-device evidence or implemented camera/engine; unit fixtures and CI are not such evidence |
| NOT RUN | Emulator install/launch, runtime UI/permissions/accessibility, actual MediaStore/EXIF/legacy export recovery | Build/static/contract evidence only; runtime implementation and execution remain separate work |
| NOT RUN | Release signing/shrinking and production deployment | Only a debug shell APK was built; no release/publishing action authorized |

Full local command:

```powershell
.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:lintDebug --no-daemon --console=plain --max-workers=2
```

Independent Android-free mode with test execution forced:

```powershell
.\gradlew.bat -PcoreOnly=true verifyFoundationConfiguration :core:contracts:test --rerun-tasks --no-daemon --console=plain --max-workers=2
```

Tests by class: CameraStateTest 27; PhotoPolicyTest 28; CapabilitiesTest 19;
MediaOutcomeTest 11; WorkloadBudgetTest 9; RecipeQualificationTest 4. Coverage
includes permission denial, independent cameras, exact session matching,
generation invalidation and synthetic provenance refusal, overflow and distinct
resource/thermal reasons, qualified processing and RAW fallback truthfulness,
preview continuity, recovery and video finalization isolation. These are pure
contract simulations, not executed Android camera scenarios.

Debug APK SHA-256:
467346045b365530ad493e3a8bc51ea3101679b3428634eb6313ad956d354f35.
This identifies the local artifact only; byte-identical cross-host APKs are not
claimed. The Compose transitive native library libandroidx.graphics.path.so was
packaged without symbol stripping; the build succeeded and no custom native
processing was introduced.

The unchanged workflow's push filter includes only p0/codex-foundation and skips
documentation-only changes. Therefore the merge was first pushed only to
integration/p0 so the existing workflow_dispatch entry point could validate that
remote ref. Both jobs use pinned actions, wrapper validation, Ubuntu 24.04 and
Temurin 25.0.1. Contracts run the core-only configuration/tests; Android installs
the checksum-pinned official tools and runs configuration, assembleDebug and
lintDebug. Hosted status is distinct from local results; final report-only push
does not automatically trigger another run under the preserved workflow.

Hosted contracts ran 07:57:11-07:57:55 UTC; Android ran 07:57:11-08:01:11 UTC on
2026-10-19. GitHub's API confirmed the exact merge head, overall success and both
successful jobs after completion. contract-reports and android-lint-reports
artifacts were uploaded successfully and were not expired at verification.

FAIL: none. BLOCKED: none for required local/hosted P0 checks. Unexecuted
runtime/release tests are explicitly NOT RUN, rather than reported as PASS or
physical verification.

## Unresolved findings and interpretation for independent review

Successful Git integration does not mean every independently authored proposal
is reconciled. The following items are preserved and exposed for review; no
architectural disagreement or release-scope change was silently resolved.

| ID | Finding and evidence | Disposition / required follow-up |
| --- | --- | --- |
| I-01 | MODE_SPECIFICATIONS sections 5, 7-11 and 13 label Pro Video, Panorama, Time-lapse, Slow Motion, Macro, High Resolution and Document as post-1.0; the master roadmap retains all 13 modes and leaves those release slots to the owner | OPEN OWNER DECISION. Those labels are proposals, not evidence of owner-approved exclusions. Review/freeze public 1.0 scope before accepting release commitments; do not delete modes or infer scope approval from this merge |
| I-02 | ACCEPTANCE_TESTS section 2 records the older 0.1 ledger and references removed permitsBurst, BUDGET_LIMIT, earlier test names and unconditional non-nominal fallback. Mode/UX/QA examples also use flat CameraState and CaptureOutcome.Saved | DOCUMENTATION FOLLOW-UP. Preserve the historical ledger; use the current source/0.2 architecture and actual 98-test evidence above for this integration. Map conceptual lifecycle labels to the orthogonal reducer, Published/Retained outcomes and typed reasons before P1 implementation |
| I-03 | AT-PERF-02 describes baseline at MODERATE/SEVERE; R-PERF-03 proposes reduced 2-3 frame work when memory/time permit | OPEN QA ALIGNMENT. Contract 0.2 permits optional work only with an implemented, exact camera/runtime-qualified recipe, measured thermal coverage and current resource allowance. UNKNOWN stays conservative and severe/critical deny enhancement. Neither an override nor a frame count proves thermal safety. Future acceptance cases must cover qualified and unqualified MODERATE paths separately |
| I-04 | P0_REVIEW_FOR_CODEX has 14 file:/// links into the author's local worktree; DEVICE_TEST_MATRIX section 3.2 describes a 0.1-measured export without the complete 0.2 evidence scope | DOCUMENTATION FOLLOW-UP. Replace links and align the future report schema in a reviewed supporting update. Source paths and heading references remain readable here; imported diagnostic JSON must never become trusted current-generation device evidence |
| I-05 | Independent review lists C-10 as a later enhancement; Codex subsequently added RAW_BYPASSES_PROCESSING and a regression test | RESOLVED IN MERGED SOURCE by e58d0d791936b134dee4bf6c3f74af4ad76d6c1c. Preserved review is historical, not a current missing-code claim. RAW never silently becomes JPEG |
| I-06 | C-09 rapid sequential shooting remains serialized through save completion | DEFERRED. One in-flight operation is deliberate for initial safety; a measured, resource-reserved bounded queue is later work, not introduced during integration |
| I-07 | C-08 orientation, C-07 actual EXIF/private-media durability and other Android adapter responsibilities are specified but unimplemented | DEFERRED RUNTIME WORK. No claim of execution, EXIF sanitization, media publication, camera access or device compatibility follows from pure contracts |

The source [hardening triage](P0_HARDENING_REPORT.md) records C-01 through C-10
and design decisions. C-01 through C-07 have contract/design resolutions, with
their runtime portions still deferred. C-08 has design guidance and C-09 remains
a deliberate later enhancement. This staging task changes none of those code
decisions and does not implement the neural engine.

## Readiness, remaining risks and next authority

Staging is prepared for independent owner/ChatGPT review, with source preservation
and executable P0 checks evidenced above. Production deployment is NOT READY:
the application remains a labelled foundation shell, and the physical/runtime
gates have not been executed. Overall P0 approval is pending the owner.

Review I-01's scope discrepancy and I-02/I-03/I-04's documentation alignment
explicitly before final acceptance. Retained photographic EXIF and strict
diagnostic redaction remain separate contracts; a future media implementation
must not implement blanket destructive stripping from normal captures.
API 23-28 private media can be lost on uninstall (and cache eviction); actual
durable retention, warnings and SAF recovery remain to be built and tested.
Untrusted imports must not grant live capability/recipe proof. Actual sensor,
ISP, controls, encoder, thermal, performance and quality behavior remain unknown.

Build reproducibility is limited to the pinned direct/tool inputs and executed
checks: transitive dependency locks/checksum verification, hosted image/package
immutability and release R8 behavior are not established. CI report artifacts
have seven-day retention; durable Git history and this report retain the result
and run reference, not the uploaded binary reports.

Exact next action: independently review the final integration/p0 SHA supplied in
the handoff (including this report), address or explicitly disposition the open
findings, then give explicit owner approval naming that SHA for promotion to
main. Any change after review requires approval of the revised SHA. Until that
authorization, leave main absent and the default branch unchanged. P1 requires
separate authorization after the approved promotion; it has not begun here.

The isolated integration worktree is retained for review. Source branches and
worktrees remain independent. No PR merge, main push, default-branch update or
production publication is part of this staging assignment.

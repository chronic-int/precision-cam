# Final P0 staging update

2026-10-19. Current integration record. Prepared for independent ChatGPT/owner
review, not final P0 acceptance, main promotion, public distribution or P1.
The original integration report is retained in the historical section below.

## Exact source and destination record

| Reference | Exact SHA |
| --- | --- |
| Starting origin/integration/p0 | cf53586f2ecd740c9ed9481c218a6aab0b835416 |
| Approved p0/codex-foundation | 02428d5eafe1945822d329ba0e935d1caf9c5ea3 |
| Approved p0/antigravity-ux-qa | fa66dfe426aaccf458af8c6114b42c17a26ec53c |
| Common source ancestor | a4398cb479e50999eae0c5d3557c7dff0c1c8e1b |
| Merge Codex into existing staging | ae2c678fec43000dec1f75d7867ee1febe652a0f |
| Merge Antigravity; combined source candidate | 8f8458580b0a8eb1e60676dd72da84b092110ce6 |

First new merge parents: cf53586f2ecd740c9ed9481c218a6aab0b835416 and
02428d5eafe1945822d329ba0e935d1caf9c5ea3. Second new merge parents:
ae2c678fec43000dec1f75d7867ee1febe652a0f and
fa66dfe426aaccf458af8c6114b42c17a26ec53c. Both ordinary --no-ff merges succeeded
without Git conflicts; no resolution, reset, squash, rebase or force-push occurred.

Fetched before edits and verified the local/remote source heads and all three
clean worktrees. Reused the attached isolated integration worktree, already on
integration/p0; did not recreate it from a source head or lose earlier integration
commits. Pushed only integration/p0. Neither source worktree/branch was edited.

The final report commit changes only this file after the combined source
candidate. Its exact SHA is given in the final handoff. Hosted verification must
also run on that final report commit, not just on the earlier candidate: its
private APK's build-metadata.json and artifact name must identify that exact SHA.
The final run/asset receipt is reported in the handoff after execution; this
document cannot contain its own Git object ID. No build, source, site or workflow
input changes between the candidate and that final report commit.

## Ownership, history and files preserved

Checked both net diffs and every commit's changed paths since the common source
ancestor. Antigravity touched only docs/ux/, docs/modes/, docs/qa/ and its exclusive
distribution/site/. Codex touched none of those paths. There are no overlapping
source change paths. Codex has 45 net changed paths since the common ancestor;
Antigravity has 16. Since the previous integration, three new Codex commits change
12 paths and one Antigravity commit changes 16 paths: 28 changed paths in total.

Compared git ls-tree modes/blob IDs: all 66 current Codex files and all 16
Antigravity-owned files are preserved exactly. The earlier integration report was
also preserved in the merge, giving 83 tracked files. This report update is the
only integration-authored content change. Both approved source SHAs and the
previous staging SHA are ancestors of the resulting branch; full histories remain.

The update brings together private APK build/artifact/signing documentation,
development/internal-testing variants and 14 artifact-policy tests with the
aligned eight UX/mode/QA documents and eight static website files. All existing
98 Kotlin contract tests and Android foundation sources remain present. No camera,
ISP, media repository, neural engine or other P1 runtime was implemented here.

## Current validation evidence

Local source candidate: 8f8458580b0a8eb1e60676dd72da84b092110ce6. Windows/PowerShell,
Temurin 25.0.1, Gradle 9.6.1, AGP 9.3.1, Kotlin/Compose compiler 2.4.21, SDK 37.0,
Build Tools 36.0.0. The ignored SDK was reused through environment variables.

| Status | Check | Observed evidence |
| --- | --- | --- |
| PASS | Complete local P0 command | verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:lintDebug --rerun-tasks --no-daemon --console=plain --max-workers=2; BUILD SUCCESSFUL in 59s; all 51 actionable tasks executed |
| PASS | Contract tests | 98 tests in six suites; zero failures/errors/skips, confirmed from JUnit XML |
| PASS | APK policy tests | python -m unittest discover -s tools -p 'test_*.py': 14 passing tests |
| PASS | Debug compilation and Lint | APK built; debug SARIF zero issues; existing warnings-as-errors policy retained |
| PASS | Core-only mode | -PcoreOnly=true verifyFoundationConfiguration :core:contracts:test --rerun-tasks: five tasks executed, 14s, 98 passing tests |
| PASS | Internal-testing candidate and Lint | :app:assembleInternalTesting :app:lintInternalTesting -PprecisionVersionCode=2: BUILD SUCCESSFUL in 57s; 49/52 tasks executed; SARIF zero issues. Code 2 is a local unsigned test allocation, not a published release |
| PASS | Local compiled-APK verification | apk_bundle.py at exact candidate SHA, clean source: expected ID/version/API/label/permissions, apksigner API 23+ v1/v2 and zipalign 16 KiB alignment checks succeeded |
| PASS | Site validator | distribution/site/validate-site.ps1: all eight files, ten sections, JSON preview gate, anchors/assets and static disabled-download fallback passed |
| PASS | Browser smoke test | Local loopback site: P0/no-camera disclosure, disabled Download, menu open/close navigation, labelled ADP simulation and UNKNOWN/CRITICAL outcomes observed. This was a website UI test, not a camera or thermal test |
| PASS | Workflow / tree / document checks | actionlint 1.7.12 exit 0 (shellcheck unavailable); whitespace/index clean; all Markdown relative file links resolve; no remaining file:/// links |
| PASS | Hosted combined-source CI | [Run 39240686311](https://github.com/chronic-int/precision-cam/actions/runs/39240686311) at exact candidate SHA: completed/success; both contracts and Android jobs passed, including wrapper/configuration checks, tests, debug build, Lint and private APK upload |
| PASS | Downloaded candidate artifact | Private APK/checksum/metadata matched exact staging SHA, run and ref; APK hash, manifest, certificate, v1/v2 signature and alignment independently reverified locally. Downloaded test reports contain 98 passing JUnit and 14 policy tests; hosted SARIF has zero issues |
| BLOCKED | Persistent controlled signing | Owner-supplied stable key, custody and approved certificate fingerprint are still absent. No internal or production credential generated/rotated |
| NOT RUN | Physical/emulator installation, updates, camera/ISP, RAW, actual thermal, neural, quality, release shrinking/signing and public delivery | Debug compilation, contract simulations and website interactions prove none of these |

Local APK SHA-256: 1646c8243660b7caf328d7abf6781540762f938ec3e9f98e422c17f6b19736f0.
Local debug certificate SHA-256:
80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04.
Bundle: app/build/distributions/staging-8f84585/. This is a local debug identity,
not the stable internal-testing identity and not a public release. Certificates
and APK hashes may differ on ephemeral CI runners. Build Tools reported the
known 58 AndroidX META-INF v1 warnings with successful v1/v2 verification; no
zero-warning or byte-identical cross-host reproduction claim is made.

Combined-source candidate artifact:
[precision-cam-debug-8f8458580b0a8eb1e60676dd72da84b092110ce6-39240686311-1](https://github.com/chronic-int/precision-cam/actions/runs/39240686311/artifacts/12181316974).
APK SHA-256: 4ade8c8735f1268ba240c6c00a7daad178358602c4a1dcb56e09d536a14f03bb.
Ephemeral CI certificate SHA-256:
0e8b77600410c56cf459c364abea4f8a33ac112b0e51fdb81008e76a26e27f42.
SHA256SUMS and build-metadata.json accompany the APK. Metadata explicitly records
clean source, publication_approved=false and no physical installation. Artifact
expires 2026-11-02T10:58:25Z. It has no keystore/private-key/history entries.
This is evidence for the candidate, not a substitute for the required separate
final-head run after committing this report. The final handoff gives that final
commit, run, private artifact, APK hash and certificate fingerprint; its receipt
is also retained locally under .verification/ci-<run-id>/receipt.json.

## Public distribution and information boundary

Current source repository remains PRIVATE; default branch p0/codex-foundation.
Main is absent. GitHub API checks found no source Pages site (404), no source
Releases, and no proposed precision-cam-downloads repository (404). No creation,
visibility/default change, public APK upload, Pages deployment or release action
was performed. The temporary test server bound only 127.0.0.1, served only the site
directory, and was stopped after browser checks; its temporary tab was closed.

The shipped site config is DEVELOPMENT_PREVIEW. APK URL, filename, size, hash and
certificate are all null. Static and runtime Download are disabled, with no href.
HTML has no external dependencies or forms; the controller fetches only its
relative release-config.json. Known token/private-key patterns and credential/APK
filenames were absent from the tracked tree (a scoped check, not a complete
security audit). No private source/history or signing secrets are served by the
site. The simulator is explicitly labelled non-live and does not invoke Android.

The existing workflow has contents:read and no publisher, Pages deploy, signing
secret or cross-repository credential. Uploads require this exact private source
repository; APK uploads additionally exclude PRs and follow successful contract,
Android, Lint and signature/policy checks. Artifacts retain exact SHA/run/attempt
names and checksum/certificate metadata for 14 days. They require repository
access and are not public Releases. Public delivery remains a separately approved
manual procedure described in APK_DISTRIBUTION.md; a JSON approval flag is a
configuration convention, not cryptographic evidence or owner authorization.

## Reconciliation and remaining findings

The old I-01 through I-04 documentation gaps have substantially improved: all
13 modes remain with unresolved release slots explicitly assigned to the owner;
the 98-test v0.2 ledger is separate from history; qualified/unqualified MODERATE
paths are distinguished; local links are removed and diagnostic exports remain
non-reusable as live proof. C-10 is acknowledged as resolved, C-09 is deliberately
deferred, and runtime media/privacy/orientation work remains unimplemented.

No Git merge conflict required resolution. Review found the following semantic
discrepancies; they are preserved and reported, not silently overwritten or used
to change either agent's architecture. They need owner/reviewer disposition before
unqualified P0 acceptance and correction before any public site/release delivery.

| Finding | Evidence | Required follow-up |
| --- | --- | --- |
| F-01 Website/source API drift | Site README/index claim core:cameraruntime, which does not exist; settings include app and core:contracts. Index lists EvidenceOrigin values NONE/DECLARED_CAPABILITY/SIMULATED/IMPORTED_DIAGNOSTIC, but source defines only SYNTHETIC and DEVICE_OBSERVATION. BUDGET_CONSTRAINED and PhotoPolicy.evaluate are also absent | Supporting owner should align copy with the actual Kotlin API; do not invent modules/enums or modify working contracts to match website prose |
| F-02 Version/build identity drift | Site config/index report versionName 0.2.0-p0-preview, while the built APK is 0.0.1-p0-dev / code 1. The site still shows the historical 467346... debug checksum and omits the newer artifact-policy suite | Clearly separate architecture/site revision from APK version, identify historical hashes by source SHA, and use only approved exact artifact metadata when enabling download. Current download remains safely unavailable |
| F-03 Diagnostic privacy wording | Site feedback requests a full build fingerprint, whereas the architecture and updated QA envelope forbid raw build fingerprints and require allowlisted/redacted context | Change the future public feedback instructions to sanitized OS/API/driver/device-class context; no actual data submission or exposure occurred in this local static test |
| F-04 Milestone/authority wording | Site introduces P1-P4 labels and groups Video into P1; committed master roadmap/P1 plan distinguish still-photo alpha from MVP video | Treat the master roadmap as the current engineering plan; reconcile proposed site stage names and obtain owner approval for release-scope decisions. All 13 modes remain retained |
| F-05 Runtime and update evidence absent | Application remains a P0 shell; stable internal signing, physical install/update, HAL/ISP and thermal/quality behavior are unverified | Keep BLOCKED/NOT RUN explicit; allocate a real device cohort and stable key under separate owner authorization |

The site validator and browser checks verify current gating and observed UI
behavior, not every technical claim in the page. Website examples are JavaScript
illustrations, not execution or complete equivalence tests of the Kotlin policy.
No supporting docs/site file was edited to resolve the findings in this update.

## Approval readiness and exact next action

The merged technical foundation is prepared for independent review, with the
open findings above clearly separated from passing executable checks. It is not
a production camera or a self-approved P0. Owner/ChatGPT review must disposition
the website discrepancies and remaining scope/key/runtime decisions, then name
the exact final tested integration/p0 SHA if authorizing promotion to main.
Any later change requires review of the revised SHA. Main remains absent until
that separate explicit approval; P1 requires separate authorization afterward.

<details>
<summary>Historical first integration record (superseded by the update above)</summary>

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

</details>

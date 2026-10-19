# APK test-distribution foundation report

2026-10-19. Working branch p0/codex-foundation. P0 is still a foundation shell.
This task does not approve P0, main promotion, P1 implementation or public release.

## Branch and ownership record

Fetched origin before editing; source worktree was clean. Starting lead SHA:
03201ddb2c21925d0980c8c531b43305384a23b2. Integration was pinned at
cf53586f2ecd740c9ed9481c218a6aab0b835416 and Antigravity at
7702a3a51f9f5f323aacef7ce30372ba8e0ee837. Main was absent. Repository was private
and its default branch p0/codex-foundation. No merge, integration/main write,
visibility/default-branch change, public repository creation or publication is
part of this assignment. Source/build/workflow commit:
8287d0ae92998da28654796772020fa79541582a. The final handoff commit adds only this
report's observed CI/artifact evidence; no build inputs change after that tested
commit. Its exact SHA is recorded in the handoff response and Git history.

## Changes

- Retain com.precisioncam.app, minSdk 23 and targetSdk 37; label the debug APK
  Precision Cam Dev Preview with versionName 0.0.1-p0-dev / versionCode 1.
- Add a non-debuggable, unsigned internalTesting candidate, a separate label and
  version suffix, and an explicit versionCode guard. No signing secrets are read
  by Gradle or CI, and no debug signing identity is inherited by this candidate.
- Preserve the pinned two-job verification workflow and its wrapper, tests,
  configuration, debug build and Lint checks. Cover lead/integration/future main
  pushes once that workflow revision reaches each branch. Gate Android/APK upload
  on successful contracts and add compiled-APK policy/signature/alignment checks.
- Upload only private validated branch APK bundles, with source SHA/run/attempt
  artifact names, APK SHA-256, signing certificate SHA-256 and metadata. PRs do
  not upload installable APKs. Retain APKs and reports for 14 days. Unit HTML/XML
  and policy-test provenance/logs are retained, including available failure reports.
- Add 14 dependency-free Python policy tests and installation/signing/distribution
  documentation. Existing core contracts and their 98 tests are unchanged.

Exact changed files:

```text
.github/workflows/p0-verification.yml
.gitignore
README.md
app/build.gradle.kts
app/src/main/res/values/strings.xml
app/src/internalTesting/res/values/strings.xml
build.gradle.kts
tools/apk_bundle.py
tools/test_apk_bundle.py
docs/architecture/APK_DISTRIBUTION.md
docs/coordination/APK_BUILD_AND_INSTALL.md
docs/coordination/APK_DISTRIBUTION_REPORT.md
```

No distribution/site/, docs/ux/, docs/modes/ or docs/qa/ file was edited.
No camera behavior or permissions were introduced. The compiled manifest retains
only AndroidX's signature-protected app-internal receiver uses-permission; no
camera, microphone, storage, location or network permission is requested.

## Validation ledger

Local host: Windows/PowerShell, Temurin 25.0.1, Gradle 9.6.1, AGP 9.3.1,
Kotlin/Compose compiler 2.4.21, SDK platform 37.0 / Build Tools 36.0.0.

| Status | Check | Actual evidence |
| --- | --- | --- |
| PASS | Documented standalone debug build | Windows equivalent .\gradlew.bat :app:assembleDebug; BUILD SUCCESSFUL, 38 tasks (13 executed, 25 up-to-date) |
| PASS | Full configuration/unit/debug/Lint command | BUILD SUCCESSFUL, 51 tasks; debug Lint SARIF zero issues |
| PASS | Fresh Android-free contract execution | -PcoreOnly=true verifyFoundationConfiguration :core:contracts:test --rerun-tasks; all five tasks executed; 98 tests, zero failures/errors/skips |
| PASS | New artifact policies | python -m unittest discover -s tools -p 'test_*.py'; 14 tests, all pass |
| PASS | Real debug APK verification | Build Tools apksigner verifies API 23+ v1/v2 signatures; zipalign -c -P 16 4 passes; compiled identity/version/SDK/label/permission checks pass |
| PASS | Negative artifact checks | Modified APK fails actual Android signature verification with no distribution bundle created; dirty source rejected without explicit local-experiment flag |
| PASS | Controlled variant configuration | assembleInternalTesting :app:lintInternalTesting -PprecisionVersionCode=2; BUILD SUCCESSFUL in 1m 39s; Lint zero issues; non-debuggable preview label/version verified; apksigner rejects the unsigned candidate as expected |
| PASS | Missing controlled version guard | assembleInternalTesting without explicit code fails with the expected guard message; no fallback signing |
| PASS | Workflow syntax | actionlint 1.7.12 exit 0; shellcheck unavailable locally |
| PASS | Hosted verification and private artifact | [Run 39231821490](https://github.com/chronic-int/precision-cam/actions/runs/39231821490), push at exact source SHA 8287d0ae92998da28654796772020fa79541582a: both jobs completed successfully, including wrapper/configuration, tests, Android build, Lint, APK checks and artifact uploads |
| PASS | Uploaded artifact contents independently checked | Downloaded private test ZIP: 98 passing JUnit tests, 14 passing policy tests and exact source provenance. Hosted Lint SARIF: zero issues. Downloaded APK checksum, certificate, manifest and alignment reverified locally with Android Build Tools |
| BLOCKED | Persistent internal-testing signing | No owner-supplied keystore, credential custody or approved public certificate fingerprint. No key invented/generated/rotated; no signed internal artifact claimed |
| NOT RUN | Physical or emulator installation, in-place updates, Chrome delivery | No device install/launch or production delivery executed |
| NOT RUN | Camera/ISP, RAW, thermal, neural, photographic quality and all P1 functionality | No implementation or physical evidence; APK build does not demonstrate a camera |

FAIL: none for required positive checks. Expected negative cases reject invalid
inputs as described above; they are not unexplained build failures. BLOCKED and
NOT RUN items remain explicit and are not counted as success.

## Exact internal APK and signing evidence

Private GitHub artifact (sign-in/read access required; 14-day retention):
[precision-cam-debug-8287d0ae92998da28654796772020fa79541582a-39231821490-1](https://github.com/chronic-int/precision-cam/actions/runs/39231821490/artifacts/12177286662).
It contains these three files at the ZIP root:

```text
precision-cam-0.0.1-p0-dev-vc1-8287d0ae92998da28654796772020fa79541582a-debug.apk
SHA256SUMS
build-metadata.json
```

| Observed value | Exact SHA-256 |
| --- | --- |
| Hosted APK bytes | d8b8e0b1536ec58d433ff424066a2f9c40e54686560e89f08215349cbc49ca61 |
| Hosted ephemeral debug certificate | 88276c6ee7647daee50044c6aa3e0aa5f17873c2ddf1b123b77dce324ffdf5f6 |
| Local debug APK bytes | 1646c8243660b7caf328d7abf6781540762f938ec3e9f98e422c17f6b19736f0 |
| Local development debug certificate | 80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04 |

Neither certificate is an approved persistent internal or production identity.
The different local/hosted certificates demonstrate why cross-run in-place
updates cannot be assumed. Metadata records source_dirty=false, version/code,
source SHA, run 39231821490/attempt 1, permissions, ABIs, signature schemes,
camera functionality not implemented, physical installation not tested and
publication_approved=false. The public certificate fingerprint is not a password.

Local raw debug output: app/build/outputs/apk/debug/app-debug.apk. Clean local
bundle: app/build/distributions/debug-clean-8287d0a/. The downloaded hosted bundle
is under .verification/ci-apk-39231821490/; its independently reverified copy is
under app/build/distributions/ci-verified-39231821490/, with the hosted filename
above. These are ignored local artifacts, not Git-tracked binaries or public URLs.
Earlier local experiment metadata explicitly records dirty source; it is not
used as evidence that uncommitted changes existed in the old baseline commit.

Build Tools reports 58 AndroidX META-INF v1-signature warnings for the local debug
APK while verification exits successfully; v2 verification and full-APK SHA-256
are recorded separately. This is not zero-warning signing, byte-identical
cross-host reproduction or universal installation proof. Native Compose symbols
remain unstripped when no NDK is present; no custom native processing was added.

## Signing, release architecture and remaining owner decisions

Development uses local/ephemeral debug signing. Such independently generated keys
must not be assumed to support in-place upgrades. The prepared internal path
builds an unsigned, non-debuggable candidate and uses owner-controlled Build Tools
signing with passwords read from the operator environment, then an independently
pinned certificate check. No passwords or keystores are committed, logged or
uploaded, and no signing credential is consumed by default push/PR CI.

The proposed delivery is private source -> verified build -> controlled signature
and device tests -> explicit owner approval -> versioned APK Release asset in
chronic-int/precision-cam-downloads -> Pages website's pinned download button ->
Android Chrome/OS installer. Pages hosts the website; Releases hold APK binaries.
The [architecture](../architecture/APK_DISTRIBUTION.md) defines tags, filenames,
versionCode allocation, hashes, public metadata, manual approval/publication,
forward-fix rollback and separately approved future automation. Nothing was
published and the downloads repository was not created.

Owner decisions: provide/designate the persistent internal-testing key and
trusted certificate fingerprint; allocate the first controlled code/version and
device cohort; decide its relation to future production identity; authorize
public repository creation, exact APK publication and website deployment later.
Developer registration/distribution policy for target regions also needs review
before public delivery. No approval of those actions is inferred here.

Integration readiness: reviewable lead-only change, intended for a later
separately authorized integration step. Current integration/p0 does not receive
these commits or the new workflow automatically. Main remains absent. A future
integration must preserve the existing UX/mode/QA work, rerun checks and retain
the new exact build/artifact SHA. P0 acceptance and P1 remain owner decisions.

Final-fetch coordination note: Antigravity independently advanced its branch to
fa66dfe426aaccf458af8c6114b42c17a26ec53c (UX/mode/QA alignment and a static
distribution site) while this task ran. Its branch/worktree was not edited or
merged by this assignment. The initial SHA above is historical; a later authorized
integration must fetch/pin both then-current agent heads rather than reuse that
old supporting SHA. Integration/p0 remained cf53586f2ecd740c9ed9481c218a6aab0b835416.

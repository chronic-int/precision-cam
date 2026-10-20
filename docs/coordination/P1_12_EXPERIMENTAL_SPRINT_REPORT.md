# P1.12 experimental implementation sprint

2026-10-20. Technical recommendation: isolated experiments are ready for independent
review and owner-directed physical validation. All three CI gates below passed.
This report does not approve a public alpha, P1 completion, higher-resolution
photography or enhanced processing. Physical validation of this revision: **NOT RUN**.

## Source and baseline protection

Tested source: **437200c4e9f8ac8923cd3e3e3ff46e7d46030576**, branch
`p1/codex-camera-runtime`. Implementation commit:
`2c101423905d727c964798a2404de52c517ddce4`; the subsequent commit changes only
signature verification tooling. Android inputs are identical between them.
The later report/evidence commit contains documentation only; it is not a new
tested APK source. Obtain its exact SHA using `git log -1 --format=%H -- docs/coordination/P1_12_EXPERIMENTAL_SPRINT_REPORT.md`.

Before edits, fetched and inspected the existing clean feature worktree. GitHub PR3
(Codex) was merged at `fc29cf2a8b603dceffa6372483934d36c4bf191e`; PR4 (Antigravity)
at the approved integration SHA **f816d8bd8882da40a003a1a387883fffa99fbf71**.
The feature branch was an ancestor, so normal `git merge --ff-only origin/integration/p0`
preserved all commits without conflict. No history was rewritten. Integration
remained f816d8b and main remained `5030c2648eedda8e81121e0ebd9c9cfcb7878990`.
The repository remains private with default branch main. No branch was created or
deleted; only the feature branch was pushed. No Antigravity-owned path was edited.

## Implementations and honest status

| Increment | Status | Actual behavior |
| --- | --- | --- |
| Independent Natural JPEG | IMPLEMENTED AND TESTED on emulator | Default module graph/minSdk23, baseline ByteArray limit32MiB and ordinary exploration ceiling12.9MP preserved |
| Co-installable camera Lab | EXPERIMENTAL / ISOLATED; emulator tested | com.precisioncam.app.lab, code5, 0.1.12-p1-lab-dev, own storage/provider/album, internal settings, session opt-in off by default |
| Android CPU controls | EXPERIMENTAL / ISOLATED; API28/29 x86_64 tested | Separate com.precisioncam.neurallab, code1, 0.1.12-cpu-lab-dev, API24 only, real LiteRT CPU execution |
| High-resolution discovery/admission | IMPLEMENTED AND TESTED contracts | Actual catalog sources, generation matching, exact session/resource/thermal gates and typed blockers |
| File-first media ingress | EXPERIMENTAL / ISOLATED; native fixture tested | Bounded transfer, private durable original, schema2 recovery, metadata/integrity/publication checks |
| High-resolution CameraX acquisition adapter | NOT IMPLEMENTED | No capture action, rebind or high-MP claim; no native resource/thermal qualification exists |
| Trained denoiser / GPU / NPU | NOT IMPLEMENTED | No trained weights, accelerated delegates, qualified PhotoPolicy recipes or camera inference |
| Physical camera/UI/thermal/quality tests | NOT RUN | No phone was accessed or installed during this sprint |

Camera Lab labels itself LAB and uses `PCLAB_` filenames and Pictures/Precision Cam Lab album.
Package-private journals and `${applicationId}.retained` providers stay separate.
There is no migration or reading of the installed normal app's retained photographs.
The optional CPU application has no runtime permissions, camera/gallery access,
network permission, model delivery, telemetry or automatic inference on launch.
Enable controls and explicitly Run a control; recreation clears that session opt-in.

## Genuine Android CPU execution

`lab/neural` is absent from default settings and included only by
`-PincludeNeuralLab=true`. Neither app nor core depends on it. It uses inspected
official `com.google.ai.edge.litert:litert:2.3.0` and `CompiledModel` with CPU only,
one thread, on a dedicated executor. Unused Play ai-delivery is excluded. Camera
dependency and packaged-payload checks reject LiteRT/TensorFlow/models in both
camera APKs. No baseline minSdk increase is made.

The runtime/API AAR manifests require API24; packaged ABIs are arm64-v8a,
armeabi-v7a and x86_64, with x86 absent. Only x86_64 API28/29 execution was tested;
API24 and ARM physical runtime compatibility remain NOT RUN. Runtime/API AAR hashes:

- litert2.3.0: `9508c6e9142646f0f2bc1fe68b3925fb470ee7ddd29114540339a04a8ab189dc` (7,640,140bytes).
- litert-api2.3.0: `20f630e9ed0b4f0564da616fd3d6406f3013cacad7d492cbe2963330f519256b` (945,619bytes).

Both official POMs identify Apache2.0; dependency licences remain separate from
the authored CC0 analytic model/fixture licence packaged with the controls.
No third-party trained model, training data or private image was downloaded.
Local camera Lab APK is16,792,201bytes; separate CPU Lab is21,243,813bytes.
No promise of byte-identical independently signed CI APKs is made.

The two existing deterministic 1000-byte graphs are verified before native creation,
against both the trusted manifest and pinned Kotlin hashes:

- identity: `c2ae61af8b9081ea1707608e8cd4bbffbd733cab4183f8b2e57c6dfaa6597c7a`.
- Gaussian control: `c6b5543e0841fe5ee10f06fa59b1ed6b9594e335ea22ffe7e642a231fd30ce23`.

Android inference matched the independent Kotlin reference exactly in the recorded
API29 run. Identity changed no input pixels. Gaussian changed the checkerboard by
0.5 and deliberately **FAILED texture qualification**. These are not learned
photographic enhancement models; initialized engines and reference PASS do not
qualify a photographic stage or register applied processing provenance.

Inputs are bounded to16384pixels, 32x32tiles with1pixel halo, 26160 tensor I/O bytes,
iterations1..10, and a soft32MiB budget including a declared16MiB native reserve.
The reserve is not a measured peak. Model/hash/size/budget/deadline/cancellation
failures are controlled results, with buffer/model/temp-file cleanup. Main-thread
execution is rejected. Native invocation is not forcibly interruptible: checkpoints
surround tile work and initialization, and cleanup follows every exit.

## High resolution and durable file handling

`HighResolutionPolicy` chooses real normal/slow Camera2 catalog entries strictly
above12.9MP, preferring4:3 and the least expensive eligible probe. Maximum-sensor
maps stay separate; CameraX is not assumed to expose all remosaic sensor modes.
Admission requires an implemented file-capture adapter, current exact Preview+JPEG
session/default sensor settings, camera/dimension/route-matched physical cost
qualification, permission, no recording/cancellation, memory/disk/deadline and
covered thermal conditions. UNKNOWN thermal and unmeasured resources deny admission.
No Android caller supplies the absent adapter/qualification. The internal action
is disabled and reports blockers; normal capture never enters this route.

`PhotoRepository.importLabJpeg` requires an actual Lab application context and a
worker, an expected length/hash, at most128MiB, four-file disk reservation plus16MiB,
and cooperative deadline/cancellation checks. One64KiB buffer streams into an
AtomicFile original with exact length/hash and fsync. Caller must retain its source
until durable acknowledgement. New Lab streamed records use schema2; existing
Natural schema1 is not migrated. Strict original boundaries prevent a matching
truncated prefix from being recovered as complete. Cancelled/partial data is owned
and recoverable as incomplete, never falsely published.

Existing EXIF privacy, orientation, photographic tag checks, coded-JPEG comparison,
pending MediaStore validation and verified commit semantics are reused. API23-28
experimental ingress publication is blocked; private retention remains possible.
The ordinary32MiB ByteArray admission limit is untouched. A file route does not
bound HAL/encoder/EXIF native allocation automatically; no high-resolution capture
can be enabled based on this ingress test alone.

The native large fixture is **an authored8x8 JPEG padded with APP15 metadata**,
34,080,079bytes, not a high-resolution camera sample. It was streamed, durably
retained, reopened after repository restart, orientation checked and published
without changing the compressed JPEG payload. Maximum source read was65536bytes.
Cancelled, oversized, expired and truncated fixtures were rejected safely.

## Performance and UI findings

Low-risk changes use64KiB publication copy chunks, retain fsync/readback/integrity
gates, and keep file/neural work on workers. Bound-resolution Compose telemetry
uses primitive inputs and remembered formatting; enabling it does not rebind the
camera. No shutter serialization, CameraX executor or capture logic was changed
for appearance. There is **no controlled before/after latency or frame-rate claim**.

Recorded Windows/WHPX API29 emulator observations while the host also compiled and
booted another test AVD are shown only as execution evidence:

| Control / fixture | Observed result |
| --- | --- |
| Identity initialization / total | 369.020321ms / 708.414827ms |
| Identity native invokes, three iterations | 10.805661 / 0.698455 / 1.735748ms |
| Gaussian initialization / total | 334.646911ms / 678.807488ms |
| Gaussian native invokes, three iterations | 0.939662 / 0.772345 / 0.703121ms |
| Large synthetic file retention/restart/publication test | 13924ms total; not isolated publication latency |

Before/after heap snapshots and tile/transfer timings are retained in the sanitized
JSON evidence. They are not peaks, energy/thermal qualification, production-size
benchmarks or phone performance. Different runs/AVDs are not comparable baselines.
Existing separate preview/acquisition/publication instrumentation remains intact.

UI corrections pin Close outside the scrolling settings body, provide accessible
56dp experimental toggle rows and discrete EV progress semantics. Lab has a compact
opt-in **Bound JPEG** overlay, disabled high-resolution action and truthful CPU
disclosure. Bound resolution is distinguished from acquired and saved dimensions.
Native tests cover settings and Lab controls in portrait/landscape with live preview.
No screenshots, private photographs or new physical aesthetic acceptance were recorded.

## Antigravity coordination and corrections needed

Fetched and read `p1/antigravity-camera-ux` at
**e22fd1b86ae2f41e5c3ba045a8cc16622b430321** via Git, including
P1_12_VISUAL_POLISH_HANDOFF.md, P1_12_EXPERIMENTAL_ACCEPTANCE_MATRIX.md and
P1_12_PHYSICAL_TEST_SCRIPT.md. They were unavailable at sprint start and arrived
during verification. No source branch merge or owned-document edit was made.

The five proposed ornamental refinements (capsule, subdued label, thumbnail scale,
vernier treatment and notification relocation) are NOT implemented in this sprint.
The bounded telemetry/settings/accessibility increment above is implemented. The
capsule snippet's invented12.9MP fallback must not become displayed live telemetry;
unknown dimensions remain negotiating. Future adaptation must keep48dp actions,
bounded formatting, rational EV steps and current generation/reducer contracts.

The QA documents need supporting alignment before being used for this build:

- Their code4/0.1.10/main-package target is historical. Use the Lab identities and
  version table in the laboratory guide; never automatically upgrade the normal app.
- versionCode alone does not guarantee install/update: certificate must match.
  Independently generated CI debug certificates are unstable across runs.
- Host8.6ms/control and old163-test results are historical, not Android CPU or new
  revision evidence. Fresh contracts total173; use this report's environment labels.
- "READY/Verified" script entries describe expectations, not physical PASS. No
  new sensor, timing, ergonomics, sunlight or zero-blackout claim is established.
- Supported aspect ratios may fall back; FIT_CENTER does not guarantee all devices
  negotiate4:3. Exposure/camera timestamps and gallery EXIF absence need measurement.
- Bounded legacy read/write permissions can be required for explicit API23-28
  gallery saving; scoped-storage-only instructions do not cover those OS versions.
- Capture remains serialized by admission. Three taps at1.5s spacing are not a
  promised burst queue or universal capture deadline.
- CPU Lab failures cannot change a camera frame: it has no camera integration.
  SingleFrameGovernor remains a planning contract, not an installed enhancement.

## Validation ledger

Evidence records exact tested source, statuses and environment. Native assumption
skips are **NOT RUN**, never PASS. Historical results were not relabelled fresh.

| Check | Status | Evidence |
| --- | --- | --- |
| Pre-change f816 configuration/JVM/debug/test-APK/Lint | PASS | 163JVM tests,85tasks executed,2m15s |
| Pre-change API29 environment camera, full suite / isolated capture | FAIL | 11PASS1FAIL1NOTRUN / isolated capture FAIL; JPEG callback watchdog; negative/repeated emulated sensor timestamps observed, cause unresolved |
| Same pre-change APK, emulated camera, full suite | FAIL | 11PASS1FAIL1NOTRUN; capture passed but settings Close not found by accessibility assertion; isolated capture1PASS |
| New source normal graph, fresh config/isolation/JVM/debug/test-APK/Lint | PASS | --rerun-tasks;91tasks executed,5m35s;173JVM tests; neural module excluded |
| Optional graph, both Lab APKs/test APKs/Lint | PASS | 215tasks,60executed155up-to-date;2m14s; executed checks distinguished from cached tasks |
| Python APK/harness policies | PASS | 31tests, fresh execution |
| Host CPU reference controls | PASS | 10tests, pinned Python environment; separate from Android |
| API29 normal native suite | PASS | 13PASS0FAIL6NOTRUN,54.1s; actual CameraX JPEG, settings, publication/switch/lifecycle |
| API29 Camera Lab native suite | PASS | 18PASS0FAIL1NOTRUN; includes file recovery and opt-in controls in both orientations |
| API29 CPU Lab native suite | PASS | 5PASS, real CPU controls and UI opt-in |
| API29 permission/OS thermal-override smoke | PASS | 8checks; real permission dialogs and settings; simulated OS category, not measured thermals |
| API28 Lab storage/diagnostic-only suite | PASS | 12PASS0FAIL3NOTRUN; no camera opened |
| API28 CPU Lab native suite | PASS | 5PASS; reference errors0 |
| API28 camera / physical legacy compatibility | NOT RUN / UNVERIFIED | Historical camera problem remains OPEN; fixture successes do not resolve it |
| APK manifests/signing/alignment/payload | PASS locally | Both private bundles; v1/v2 verified explicitly at cryptographic API23 floor; CPU manifest remains API24 |
| Workflow definitions | PASS | actionlint across all3workflows; ShellCheck NOT RUN (unavailable) |
| Current GitHub Actions | PASS | All3pipelines at source437200c; native suites, contracts, Lint, policies, APK/signing gates passed |
| Physical smartphone / photographic benchmark / thermal / ARM / API24 CPU | NOT RUN | No physical installation or measurement claimed |

An earlier new-Lab UI run failed its enable-control accessibility assertion; unified
switch semantics fixed it and the complete source-clean suite passed. Early Gradle
DSL/Lint configuration errors were corrected before successful builds. Initial CPU
bundle verification reported missing v1 because minSdk24 verification omitted that
scheme; verification at the explicit API23 floor confirmed both existing schemes.
Nothing was signed again to mask that issue. A local permission-smoke attempt also
failed its fresh-install precondition because native tests had already granted
Camera; after revoking only that permission on the owned emulator, all8checks
passed. No application code change was needed. Superseded/cancelled CI runs are not PASS.

Commands executed include the baseline/default Gradle commands and the full optional
command in [the laboratory guide](P1_12_LABORATORY_GUIDE.md), Python policy/reference
unittest discovery, actionlint, explicit-emulator instrumentation, the safe laboratory
harness, Build Tools manifest/signing/alignment inspection, Git fetch/ancestry/merge
checks and private GitHub workflow dispatch/status/artifact verification.

Full implementation path summary: [source changes](evidence/p112-source-changes.json).
Sanitized native results: [normal API29](evidence/p112-normal-api29.json),
[Lab API29](evidence/p112-android-api29.json), [API28 storage/CPU](evidence/p112-android-api28-storage-cpu.json),
[permissions](evidence/p112-permissions-api29.json). Raw logs and synthetic images
remain outside Git.

## Verified GitHub Actions and private artifact evidence

All three runs completed successfully for exact source
437200c4e9f8ac8923cd3e3e3ff46e7d46030576, with source_dirty=false:

- [Normal verification39469498724](https://github.com/chronic-int/precision-cam/actions/runs/39469498724): contracts173PASS, Python31PASS, Android compile/Lint PASS, normal native13PASS6NOTRUN, permission/OS override8PASS.
- [Isolated Android laboratories39469496437](https://github.com/chronic-int/precision-cam/actions/runs/39469496437): configuration/isolation/build/Lint PASS, Camera Lab18PASS1NOTRUN, CPU Lab5PASS. Private APK upload followed these gates.
- [Host CPU reference39469774485](https://github.com/chronic-int/precision-cam/actions/runs/39469774485):10PASS and separately labelled synthetic host benchmark.

The exact private APK artifact is
`p112-lab-apks-437200c4e9f8ac8923cd3e3e3ff46e7d46030576-39469496437-1`,
artifactID **12285769371**, retained14days. Its downloaded ZIP SHA256 matched the
GitHub artifact digest `987c88511117e9285931cb56ffe2f8cd5b917e6644a9eba6dd679caed7d2e0dd`.
The archive contains camera/ and cpu/ bundles, each with APK, checksum and metadata.

| CI APK | SHA256 |
| --- | --- |
| Camera Lab, code5, min23 | 2bc90f9245074bcaa63f8f32ab5be2b43b7539b27e5dda29015e929c1b1c1cc4 |
| CPU control Lab, code1, min24 | a92f78c5f6bb3b6b502c32f301e72e61944b8231a1f09f95ecd52dd0b7089246 |

Both use this run's debug certificate SHA256
`0fc0c53de3af1804e94cb36d3fc242e6ed1d82cb11fc0a7e18f531c7237325c2`.
Downloaded APK hashes, actual manifests/payloads, signing certificates/v1/v2 and
16KiB alignment were independently verified locally. No APK was installed on a
phone. These CI APKs are not interchangeable updates with the differently signed
local bundles below.

[CI status/artifact snapshot](evidence/p112-ci-status.json),
[native laboratory results](evidence/p112-ci-android-laboratories.json),
[normal native results](evidence/p112-ci-normal-native.json),
[host CPU reference](evidence/p112-ci-host-cpu-reference.json) and
[independent APK verification](evidence/p112-ci-apk-independent-verification.json)
retain the source/run association and actual measurements. The CI file fixture took
4033ms; identity init/total70.86508/235.8011ms, Gaussian7.40102/101.13598ms, both
reference errors0. Different hosts, loading states and fixture sizes prohibit
before/after or smartphone performance conclusions. Gaussian texture still FAILS.

## Private APKs and signing

Local clean-source bundles are in ignored `.verification/p112-camera-437200c` and
`.verification/p112-cpu-437200c` under the feature worktree. Each includes the APK,
SHA256SUMS and build-metadata.json for source437200c, source_dirty=false.

| Local bundle | APK SHA256 |
| --- | --- |
| precision-cam-0.1.12-p1-lab-dev-vc5-437200c4e9f8ac8923cd3e3e3ff46e7d46030576-lab.apk | d118c00dd4ff199c1a8fa6a24265cf82f8c6e3ff651b5b6567730ff5fe5e1bdd |
| precision-cam-0.1.12-cpu-lab-dev-vc1-437200c4e9f8ac8923cd3e3e3ff46e7d46030576-neuralLab.apk | 2e21dbbf232cfd2f252ee2a6ef6e76189efda1da9672c36c7ec76879ecc1eb66 |

Both local APKs use the existing developer debug certificate SHA256
`80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04`.
No production or persistent release key was created. Stable internal signing remains
BLOCKED pending an owner-provided approved certificate/key custody decision.
CI hashes/certificates are independent and must be read from their own metadata.
All test APKs/artifacts remain private; no Release, public repository or Pages deployment.

## Remaining risks and next physical validation

- HIGH: no current physical-device validation, native peak-memory or sustained thermal
  qualification; real high-resolution capture and photographic enhancement remain disabled.
- HIGH: the pre-change environment-camera JPEG callback failure/timestamp anomalies
  remain unresolved. Emulated-source and Linux CI success cannot establish its cause.
- MEDIUM: API28 camera binding remains OPEN; physical API23-28 and ARM CPU testing
  are unverified. API23 cannot install the separate CPU Lab.
- MEDIUM: file transfer is bounded but native EXIF/codec/provider costs and blocking
  calls are not hard-preemptible. Strict experimental JPEG boundaries may reject
  vendor files with trailing data; originals remain retained.
- MEDIUM: ephemeral CI signing can prevent updates of an already installed Lab.
  Preserve data and stop on a certificate mismatch; never uninstall automatically.
- LOW: the five later visual-polish proposals and physical aesthetic review remain
  outstanding; no source-changing cosmetic work was added after verification.

Use [the laboratory guide](P1_12_LABORATORY_GUIDE.md#later-physical-validation-by-the-owner)
for explicit, non-destructive later installation of only the two separate packages,
checksums/certificates, Natural capture/review/switch/orientation, internal telemetry,
CPU opt-in/cancel/reference checks and confirmation that the normal app remains intact.
Run the controlled native-camera comparison on non-private test scenes separately.
The suggested17:00 window did not establish device availability or authorize automatic
installation. All physical cases remain NOT RUN until the owner executes them.

No product mode or release scope was removed; all13planned modes remain on the master
roadmap. Video, RAW and neural photographic integration were not started. Next actions
are owner/ChatGPT review, Antigravity supporting-document alignment, physical evidence,
then a separately authorized integration decision. No main/integration promotion is made.

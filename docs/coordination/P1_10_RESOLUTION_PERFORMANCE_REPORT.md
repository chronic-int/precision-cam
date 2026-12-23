# P1.10 — Resolution and performance report

Date: 2026-10-20 (Africa/Johannesburg). Branch: `p1/codex-camera-runtime`.
Delivery for independent review, not release, integration or final P1 acceptance.

## Exact source and scope

| Reference | SHA |
| --- | --- |
| Reviewed baseline | `61662908d8e437bc628d57d51885856229a3f1fb` |
| Ordinary resolution, discovery, performance and UI increment | `f1cfe6492abee79fae49b65dc5f2017fdfdd3fcc` |
| Single-frame planning contracts | `c3cbb1dd33312134a9670ae8019ed13db37c00a0` |
| Engineering/CPU checkpoint, before late UX audit | `aa1728df27762aa8076489faefafdf4c231776dd` |
| Contact timeout and HUD fix | `39f291955d7fca18f7597d8faec4eb64cb4ee4bd` |
| Generation-stamped visual metering state | `bc442ec9df2807980c1eb8eefe9b2d8926a72210` |
| Final accessibility fix / tested source | `ff2c6097ac9b518e6e43acc15bee8e83c676193f` |
| Antigravity published UX reference | `b248e019de25ead5aa7732f5096cdef7df33cd68` |
| main / integration/p0, read-only reference | `5030c2648eedda8e81121e0ebd9c9cfcb7878990` |

An existing isolated worktree was reused. Fetch/history/heads/worktrees were
inspected before edits; the reviewed source was clean and matched origin. Only
the working branch is pushed. No new branch, merge, history rewrite, source/APK
publication, release credentials or phone installation. All 13 planned modes remain.
No Antigravity-owned UX/QA/modes/site file is edited. The owner confirmed the audit
was developing at the start. It was published during final checks and read directly
from its branch before the final bounded UI fixes. See the explicit
[technical alignment/dispositions](P1_10_ANTIGRAVITY_TECHNICAL_ALIGNMENT.md).
Production Compose ownership remains Codex.

The later report/evidence commit is documentation only. Obtain its exact SHA with
`git log -1 --format=%H -- docs/coordination/P1_10_RESOLUTION_PERFORMANCE_REPORT.md`.
Do not call that a new tested APK: the tested source identity is the final source
SHA ff2c609 above. Final architecture/test evidence does not reuse old physical results.

## Implemented changes and audit

| Path / concern | Implemented result / limit |
| --- | --- |
| `PhotographicQuality.kt` / `JpegAdmission` | 12,900,000 ordinary pixels; real sizes only, 4:3 preference/fallback. The 32 MiB and one-third-free-heap payload limits remain independent |
| `ResolutionDiscovery.kt` / `AndroidCapabilityProbe.kt` | Immutable per-generation normal, slow and API31+ maximum-map JPEG lists. Advertised is not verified. Characteristics discovery is moved to IO and rejects main-thread calls |
| `CameraCoordinator.kt` / `CaptureMeasurements.kt` | Requested, negotiated, acquired and saved sizes independently recorded; normal CameraX resolution mode explicit; fresh generations and strict pair verification preserved |
| Acquisition and serialization | One capture/media worker and one memory permit retained. Byte allocation/copy stays off main. Callback-entry time now excludes JPEG copying; old P1.9 callback measurements included that work and are not directly comparable |
| `PreviewResponsiveness.kt` / `FrameCadence.kt` | Bounded 240-interval windows for UI callback arrivals and preview sensor-result timestamps. Independent idle-preview query/test; no per-frame Compose state writes |
| `PhotoRepository.kt` | Lazy directory creation on worker access; timings for private preparation/write, render/EXIF/validation, publication and total. Exact journal/fsync/hash/pending-row/retention checks preserved |
| `JpegPayload.kt` | Header segments processed in fixed chunks rather than byte-at-a-time; coded-payload hash semantics and truncation rejection preserved |
| Bitmap/EXIF/publication | Bounded sample decode and 256px thumbnail remain off main; no production bitmap recompression. EXIF photographic fields and privacy checks retained |
| `CameraScreen.kt` | Cache diagnostic JSON by relevant state; technical snapshot available without shutter. No new decorative animation, normal camera UI mode or gesture-induced rebind |
| `SingleFrameGovernor.kt` | Additive qualified planning contracts only; see P1.11 report. Camera still calls Natural `PhotoPolicy.select` |
| Current build/install/signing references | Updated README and current APK/runtime guides to 0.1.10-p1-dev / code4 / 12.9 MP; illustrative controlled code5 is not an allocation or approval. Historical reports retain their original identities |
| APK/version/policies | `com.precisioncam.app`, `0.1.10-p1-dev`, versionCode 4, minSdk23/target37. Internal candidates require an allocated code above 4. No new production dependency |

Remaining main-thread work includes required CameraX binding, reducer/Compose work
and existing permission/preferences/framework interactions. This is not a blanket
claim that Android/vendor calls cannot block. No physical frame-presentation trace,
CPU energy benchmark or native/HAL peak-memory qualification was executed.

## High-resolution architecture decision

Read [ADR HR-01](../architecture/PRECISION_HIGH_RESOLUTION_ARCHITECTURE.md). CameraX
ordinary output remains the verified baseline. Slow high-resolution CameraX and
maximum-sensor-mode Camera2 execution are **NOT IMPLEMENTED**. The ADR compares
ownership, rebind/evidence, preview interruption and file-first journal migration
before any adapter implementation. Discovery of a 48/50/64/108/200 MP size is not
session/capture proof; no such physical capture or display badge is claimed.

## Final source verification (ff2c609)

The late UI audit was incorporated after the engineering checkpoint. Contact
inactivity is 4.5 seconds and pauses while a finger is down; visual metering state
uses stable listener references and a current-generation point. Contextual EV
now exposes its name, range and adjustment action as one accessibility node.
Non-urgent notices move to the upper preview area; persistent storage/failure
notices and the accessible EV alternative remain. This does not certify spoken
TalkBack, large text, physical ergonomics or owner acceptance.

Fresh local results for `ff2c6097ac9b518e6e43acc15bee8e83c676193f`:

| Check | Executed result |
| --- | --- |
| Configuration, JVM, debug/test APK, Lint with `--rerun-tasks` | **PASS**, 85 tasks executed, 2m26s; 163 JVM tests, no failures/errors/skips; Lint zero issues |
| APK policy Python | **PASS**, 23 tests, rerun at final source |
| Isolated host CPU tests | **PASS**, 10 tests, rerun at final source |
| Workflow definitions | **PASS** actionlint for both; ShellCheck **NOT RUN** |
| API29 complete native suite | **PASS**, 12 passed, one API<=28 assumption exclusion, 46.148s |
| Accessible centre-meter/contact regression | **PASS**: command completed, EV name/range available, retained during five seconds of stationary contact, dismissed after release/inactivity. Portrait/landscape geometry and existing EV acknowledgement/reset also passed |
| API28 camera | **BLOCKED/OPEN**, previous aa1728d attempt below; not rerun for this UI-only increment |
| Current physical device / photographic comparison | **NOT RUN** |

[Final local evidence](evidence/p110-p111/validation-local-final.json). All tracked
source matched HEAD. Only the report/evidence files were untracked during local
validation; no dirty APK is passed off as a clean controlled artifact. The
canonical clean CI build is identified separately. The owned local emulator was
stopped after the suite. No phone access or screenshot collection occurred.

[Final virtual-scene samples](evidence/p110-p111/android-api29-observations-final.json)
separately record rear and front sizes, both requested/negotiated/acquired/saved
1280x960, coded JPEG preserved. Two observations only:

| Milliseconds | Rear/portrait | Front/landscape |
| --- | ---: | ---: |
| Shutter admission -> callback entry | 1148.50 | 422.97 |
| Managed JPEG allocation/copy | 0.432 | 0.186 |
| Private preparation/write | 139.37 | 38.09 |
| Render/EXIF/validation | 167.21 | 208.82 |
| Publication | 1069.55 | 575.41 |
| Repository total | 1383.99 | 823.45 |
| Shutter admission -> delivered storage result | 2732.88 | 1332.52 |

No-shutter UI callbacks: 91 intervals, median 18.97 ms, p95 43.41 ms, max 64.61 ms.
Sensor intervals again implausibly short, with rejected timestamps: not camera FPS.
No physical speed/quality improvement follows from these small emulator samples.
The varied timings and earlier acquisition failures remain visible. The final
[paired header microbenchmark](evidence/p110-p111/jpeg-header-microbenchmark-final.json)
measured median 38.4093 ms previous versus 0.6631 ms chunked, identical digest,
1,179,677-byte structural fixture, ten pairs. This is host/JVM parsing evidence only.

Final clean CI: [Android run 39387795072](https://github.com/chronic-int/precision-cam/actions/runs/39387795072),
source ff2c609, attempt 1, manual emulator opt-in. **PASS**: 12 native tests passed, one legacy-only exclusion; eight permission/critical-latch/recovery checks passed.
Contracts job 118511745222 includes 163 JVM tests and 23 policy tests, zero failures;
Android job 118512012418 builds/Lints/checks the APK. The independent
[CPU run 39387789151](https://github.com/chronic-int/precision-cam/actions/runs/39387789151)
passed ten tests and executed the reference controls on the same clean source.

Canonical private APK: [artifact 12249120184](https://github.com/chronic-int/precision-cam/actions/runs/39387795072/artifacts/12249120184),
`precision-cam-debug-ff2c6097ac9b518e6e43acc15bee8e83c676193f-39387795072-1`.
Authenticated access, 14-day retention; no public distribution.

```text
precision-cam-0.1.10-p1-dev-vc4-ff2c6097ac9b518e6e43acc15bee8e83c676193f-debug.apk
APK SHA-256: 322a91b3dc572684879c89e4d030c80ff35f2a2226c6ce1210e24d613a2abe6c
CI certificate SHA-256: 782cb714e38f5daa5ca1f457cba17ec753dbf49a2132e8b8446b2c057a236665
Artifact ZIP SHA-256: b5ac785bbdba41357a43ca950b10def308b3b18a1aa8ca0f817992a9bd191477
```

Downloaded bytes, SHA256SUMS and metadata agree. Independent local Android Build
Tools verification passed manifest policy, v1/v2 signing and 16KiB zip alignment.
[Clean metadata](evidence/p110-p111/ci-apk-build-metadata-final.json) records the
source/ref/run, preview identity, permissions and publication_approved=false.
[Packaging check](evidence/p110-p111/apk-packaging-check-final.json): 16,637,816
bytes; no model assets; no LiteRT dependency; 12 native libraries byte-identical
to the P1.9 baseline. Build-tools report 83 existing META-INF/v1 warnings.
This ephemeral certificate differs from aa1728d and the local debug certificate;
never assume in-place phone updates. Persistent controlled signing stays BLOCKED
pending owner-approved custody/key/pin. No production credentials were created.

Contract artifact 12247174476 was downloaded: provenance matches ff2c609 and the
163-test XML suite has zero failures/errors/skips. Runtime artifact **12248976519** and Lint artifact **12249066304** were downloaded
and checked. Runtime provenance matches ff2c609; it contains three text summaries,
no screenshots or photos. Lint reports zero issues. The safety tests inject a
critical thermal latch; they are not physical thermal/workload qualification..
[Final CI evidence](evidence/p110-p111/validation-ci-final.json).
The final README/documentation/evidence-only commit is not another tested APK;
workflow path filters intentionally ignore it.

## Engineering checkpoint checks (aa1728d)

```powershell
.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug --rerun-tasks --no-daemon --console=plain --max-workers=2
.\gradlew.bat :app:dependencies --configuration debugRuntimeClasspath --no-daemon --console=plain --max-workers=2
python -m unittest discover -s tools -p "test_*.py"
actionlint -shellcheck= .github/workflows/p0-verification.yml .github/workflows/neural-experiment.yml
adb -s emulator-5580 shell am instrument -w -r com.precisioncam.app.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5582 shell am instrument -w -r -e class com.precisioncam.app.PhotoRepositoryTest,com.precisioncam.app.FeedbackReportTest com.precisioncam.app.test/androidx.test.runner.AndroidJUnitRunner
```

| Check | Actual result for engineering checkpoint aa1728d |
| --- | --- |
| JVM | **PASS** 163 tests, 0 failures/errors/skips; includes seeded 20,000-size exploration, exact boundary/overflow/heap tests and governor regressions |
| APK policy Python | **PASS** 23 tests |
| Configuration/build/test APK/Lint | **PASS**, 85 tasks executed with rerun, 2m41s; no Lint issues |
| Dependencies | **PASS** resolved debug runtime; no LiteRT/model/delegate dependency added |
| Workflow syntax | **PASS** actionlint; ShellCheck **NOT RUN**, unavailable |
| API29 Windows/WHPX | **PASS** 12 tests, 1 legacy exclusion, 40.373s; preview/UI, actual virtual-scene JPEG/publication/switch/lifecycle, metadata, privacy and independent preview observations |
| API28 full UI/camera | **BLOCKED**: first UI test stalled; zero cases completed. DataSpace override rejected for JPEG format 0x21 in Camera3 logs. Run intentionally interrupted; subsequent 'Process crashed' was emitted after force-stop, not evidence of a spontaneous crash |
| API28 isolated storage/feedback | **PASS** 8 tests, 2 modern-API exclusions, 0.997s after revoking READ/WRITE. Synthetic JPEG fixtures; not sensor evidence |
| Current phone / API23 hardware / physical high resolution | **NOT RUN**; no smartphone available |

The supervised local emulator launch was permitted; an earlier hidden-process
launch was rejected automatically. No device permission question or phone access
was required. Only explicit owned emulator serials were used; they were stopped
after validation. No screenshots/private photographs were collected in this iteration.

## Measurements and interpretation

[Sanitized observations](evidence/p110-p111/android-api29-observations.json) contain
two successful virtual-scene samples, rear/portrait and front/landscape. Both
requested/negotiated/acquired/saved **1280×960**, independently, without upsampling.
The emulator does not demonstrate 12.9 MP capture.

| Milliseconds | Rear/portrait | Front/landscape |
| --- | ---: | ---: |
| Shutter admission → callback entry | 779.56 | 838.41 |
| JPEG managed allocation/copy | 0.187 | 0.122 |
| Repository private preparation/write | 110.96 | 154.35 |
| Derived copy/EXIF/validation | 302.48 | 503.03 |
| Publication | 703.33 | 504.57 |
| Entire repository | 1119.52 | 1164.29 |
| Shutter admission → delivered storage result | 2003.51 | 2109.69 |

Private preparation includes hashing/journal work, not just a write syscall.
Metadata measurement, worker queues and main delivery account for other gaps;
rows are not falsely presented as a complete disjoint decomposition. After-copy
managed/native allocations were 9.16/22.89 MB and 7.94/23.48 MB: snapshots, **not
peaks**, and not total HAL/GPU/graphics memory. Host build/emulator load is a
confounder. Two samples do not establish capture p95 or a phone speed improvement.

The independent no-shutter UI callback window had median 19.70 ms, p95 52.34 ms,
maximum 90.07 ms (88 intervals). This is scheduling responsiveness, not displayed
camera FPS or a smoothness guarantee. Sensor timestamps had rejected values and
implausibly short positive intervals; those statistics are **unusable as physical
frame-rate evidence**. Presentation/frame drops need separate device traces.

[Header microbenchmark](evidence/p110-p111/jpeg-header-microbenchmark.json): ten
paired host JVM observations on a 1,179,677-byte structural, metadata-heavy fixture;
median previous 36.1894 ms versus chunked 0.59005 ms, identical coded-content digest.
This is a narrow CPU improvement, **not** a 61× faster camera claim. Typical EXIF,
storage latency, power and physical preview benefit remain unmeasured.

An earlier dirty development build had one API29 capture timeout (10 PASS, 1 FAIL,
1 exclusion); engineering checkpoint aa1728d passed. The first post-audit run on
39f2919 failed two cases: contextual EV accessibility and another JPEG timeout;
bc442ec still failed the targeted EV test. These are recorded in
[regression history](evidence/p110-p111/ui-regression-history.json). P1.9 also recorded intermittent timeouts. The
cause remains **OPEN**; no failed attempt is erased or attributed automatically
to the app/emulator. API28 camera/HAL/System UI compatibility also remains **OPEN**.

## Engineering checkpoint CI, APK and provenance (aa1728d)

**PASS**, [Android workflow 39382642940](https://github.com/chronic-int/precision-cam/actions/runs/39382642940),
manual emulator opt-in, engineering checkpoint SHA aa1728d, attempt 1. Contracts and Android jobs
passed. Fresh reports contain 163 JVM tests, 23 APK-policy tests, no Lint issues,
eight permission/critical-latch/recovery checks and 12 Android tests passed with
one legacy case NOT RUN in API29. A thermal latch injected for a safety test is
not measured physical temperature or workload qualification. The parallel
[CPU workflow 39382642369](https://github.com/chronic-int/precision-cam/actions/runs/39382642369)
also passed its ten tests and reference benchmark. Superseded/cancelled runs are
not counted as PASS. [CI evidence](evidence/p110-p111/validation-ci.json).

Private APK artifact:
[12246163087](https://github.com/chronic-int/precision-cam/actions/runs/39382642940/artifacts/12246163087),
`precision-cam-debug-aa1728df27762aa8076489faefafdf4c231776dd-39382642940-1`.
The archive contains the versioned APK, SHA256SUMS and clean-source metadata;
configured retention is 14 days, authenticated private-repository access only.

```text
precision-cam-0.1.10-p1-dev-vc4-aa1728df27762aa8076489faefafdf4c231776dd-debug.apk
APK SHA-256: 2fd8d0b457cc7974345530bb0cc7539a38df56f860336f615bb348ed4c0676e3
CI certificate SHA-256: 4bd5feac8cf9345fc018880f38bdecc3cedbcacdf48f4f819e3aaa835f149b3d
Artifact ZIP SHA-256: 88ee987332b5a0063a65922a4bad4649b9da69df94ec1df912a158b134feae07
```

Downloaded bytes matched the APK checksum and metadata; local apksigner and
zipalign independently verified the CI APK. This ephemeral CI certificate differs
from the local debug certificate below; it is not assumed suitable for an in-place
phone update. Persistent internal signing remains owner-gated. No release signing
credential was generated or rotated.

Runtime artifact **12246232616**, contracts **12246180957**, Lint **12245674318**
were downloaded and checked. The runtime archive contains only three sanitized
report/provenance files, no screenshot. Metadata explicitly says publication is not
approved. [APK packaging evidence](evidence/p110-p111/apk-packaging-check.json):
16,637,813 bytes, no model assets, no LiteRT dependency and all 12 native libraries
byte-identical to the P1.9 baseline CI APK. Application/contract code changed;
no inference-runtime or model payload was added.
The final documentation-only commit is ignored by the workflows' path filters;
it is not presented as a new execution or a different APK.

Checkpoint local APK generation/signature/alignment policy: **PASS**, source clean,
engineering checkpoint SHA aa1728d (before final UI fixes). Filename `precision-cam-0.1.10-p1-dev-vc4-aa1728df27762aa8076489faefafdf4c231776dd-debug.apk`.
SHA-256 `ce4bc9aea45568dcd1e80db0c6c42924fe4ed1ed6047492c090b7e76acb9290e`;
local certificate `80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04`.
[Original metadata](evidence/p110-p111/local-apk-build-metadata.json) records v1/v2,
alignment and 83 existing META-INF/v1 signing warnings. No installation on the
owner's unavailable phone or controlled persistent signing was performed.

## Remaining issues, decisions and next actions

| Priority | Remaining work |
| --- | --- |
| HIGH | Physical resolution/memory/latency/thermal/quality and front/rear/framing/orientation validation: NOT RUN |
| HIGH | Investigate API28 blocking configuration and API29 intermittent acquisition; do not promise universal Android 6–9 compatibility |
| HIGH | No large-JPEG native buffer/peak qualification or file-first journal migration. Keep the 32 MiB payload gate |
| MEDIUM | Frame presentation/jank, full-resolution memory peaks, disk-full/kill/recovery and energy measurements |
| MEDIUM | Supporting documents must adopt the canonical API/evidence dispositions; owner/ChatGPT UI acceptance remains pending |
| MEDIUM | Physical flash finding and previous redesign acceptance remain unverified |

Next: execute the existing [seven-scene owner protocol](P1_IMAGE_QUALITY_INVESTIGATION.md)
using this exact APK identity; extend records with size catalogs, stages, independent
preview observations and failure counts. Compare native camera at matched framing,
lighting, orientation and settings. Obtain actual normal/slow/max catalogs before
choosing a CameraX slow-mode spike or Camera2 adapter. Neither route nor any release
scope is unilaterally approved. Public distribution/signing remains gated by owner
approval and a persistent certificate. **Recommendation: independent review of this
bounded increment; no final P1 or public-release acceptance.**

Complete file inventory: [changed-files.json](evidence/p110-p111/changed-files.json).
Raw emulator logs/identifiers, photographs and signing secrets are not included.

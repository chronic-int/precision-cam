# P2.4-A stability engineering

Engineering branch: `p1/codex-camera-runtime`.

Starting documentation HEAD: `eecca3f8e69072e18dba2a84ec8096c0e142e1f5`.

Historical physical Camera source: `6ae8b646eb2433575690654b5382a8bd0d09519e`.

This assignment performs no physical-device installation, permission action, capture or retained-media access. P2.3 physical results are historical evidence only.

## Implementation plan and source checkpoints

The code-grounded sequence was: reproduce the existing visual gate before changing runtime; add bounded transition/storage diagnostics; correct closure/export and framework-error contracts supported by the audit; exercise authored-media recovery in disposable APIs28/29; run the existing whole-project/isolated-lab gates; preserve unresolved device and signing decisions. UI design and advanced capture routes were outside this plan.

- `40e9a976738325676e3c4cd5ff60d9b2ff04fe23`: bounded repeat harness and pinned API29 CI invocation; Android runtime unchanged.

- `cb897779e0372fa3757e34d9405129e7b31182ea`: closed-original recovery guards, scoped validation reuse, storage/UI timing, callback diagnostics, controlled fixtures and failure-state evidence.

- `8480bf61aa8a192fb6479ba839a779f5eda1e9f0`: bounded framework recovery/error classification and callback-point diagnostics.

- `bcf9f4e8d766e2bb022ec37f9b6a9ac8f7f32025`: export destination/result ordering fix and same-certificate test-only document fixture. This is the final executable source for this report.

- Final report commit is documentation, not a different physically tested executable. Resolve its SHA with `git log -1 --format=%H -- docs/coordination/P2_4_STABILITY_ENGINEERING_REPORT.md`.

## Initial audit and established causes

Fetched and inspected the clean existing worktree; local and remote engineering HEAD matched eecca3f. There were no newer unrelated commits to preserve. Protected heads were main `5030c2648eedda8e81121e0ebd9c9cfcb7878990`, integration/p0 `cd289e99a07afb5b1033da25ce60b588ec0e98a4`, and Antigravity `ffb64e6f1eae4d339e3c2b519fe83b0b2a24c8a1`. A later fetch observed Antigravity independently advance to `b43054bb936966aa5ab90f56b7e538d8f1a0a914`; it was not merged or edited here. Main/integration heads stayed unchanged. No branch merge, history rewrite, default-branch change or public publication was performed.

Actual code, P2 architecture, advanced-mode report, P2.3 physical report/backlog and sanitized evidence were reviewed. The 3501ms physical finalize-to-storage figure included serial worker waiting, repository work, retained inventory and delivery to main. It did not identify the cost of any one substage. Preview callback intervals were also not frame presentation times.

Established source issues:

1. `VideoRepository.retained()` could mark an unfinalized writer decodable merely because its current MP4 header inspected successfully. `export()` did not independently require the journal's finalized flag. A decodable header is not closure evidence. Review availability, publication and export now require a closed finalized entry; bytes are preserved on rejection. Previous-process reconciliation still has to validate a closed original before setting that flag.

2. Normal `finish()` inspected the closed private original and immediately called public `publish()`, which inspected it again. The same operation now passes that ephemeral measurement into a private publication function. Public retry still inspects anew; no persistent metadata validity cache is introduced.

3. The API28 `file://` fixture exposed an export ordering defect: the content-only `MediaUri` was constructed after journal acknowledgement and private-original deletion. A rejected typed URI could therefore return a misleading recoverable failure after consuming that copy. The test copy existed, but the repository's retention/result guarantee was violated. This was an unsupported repository-destination fixture, not evidence of loss on an executed phone/UI path. Export now validates a SAF content document and preconstructs its typed result before opening any sink; its own retained provider is rejected. Streamed output is flushed/synced, source/readback hashes and metadata comparison precede the journal acknowledgement, and only then may the original be removed. Normal MediaStore publication likewise preconstructs the typed result before acknowledgement/cleanup. A new regression rejects file URIs and both own-provider paths while asserting exact original bytes and no publication acknowledgement. No real retained media was accessed.

4. Publication timing previously set publication time at main-thread delivery after retained inventory scanning. It now records actual durable journal acknowledgement separately from worker queue, repository, inventory, main delivery and Compose commit. Historical timing labels are not silently rewritten.

Neither the original 3.5s phone latency nor the intermittent UI failure is declared fixed by code inspection.

## A — Obsidian stability

Pinned fixture: CI `precision_p112`, API29 default x86_64 virtual cameras, existing SDK/CameraX/Gradle configuration. Existing full assertions and per-state 40s deadline remain. Each additional full two-orientation scenario has a bounded 240s instrumentation deadline, with exactly three requested repetitions and individual JUnit results. A skip, incomplete result or different test cannot count as a pass.

Baseline run [39736017262](https://github.com/chronic-int/precision-cam/actions/runs/39736017262), source 40e9a97: the complete Camera suite passed 27 cases with one legacy-only skip; the targeted scenario passed there, then additional repetitions were PASS / FAIL / PASS (166503 / 139410 / 184803ms). Failure site: `ObsidianUiTest.await`, line34. This reproduces S-04 but does not localize the failed transition. CPU controls passed5; trained denoiser was not run because that older workflow stopped after the camera gate failed. Evidence artifact12408112653 ZIP SHA-256 `fe4926e86338e012d54eb8bdf91643d444e6c1ecfc46b358d1b6ab3baa89625b`.

New fixed phase markers and a strict enum/boolean/numeric runtime snapshot identify a subsequent failed transition without raw stacks, UI labels, paths, tokens or device IDs. Only the fixed private virtual-scene CI fixture can capture a failure screenshot, and only while the test app owns the active window. Stale generated failure images are removed from that disposable fixture before a repeat. Unavailable/foreign-window screenshots are not invented.

Updated workflow runs the independent denoiser even if a camera gate fails, retains a failing exit status, and withholds APK upload on failure. No assertion, media gate or app resource limit was relaxed.

Runtime/profiling run [39740725079](https://github.com/chronic-int/precision-cam/actions/runs/39740725079), source cb89777: Camera32 pass /1 legacy-only not run; CPU5 pass; Denoiser3 pass. Additional scenario repetitions were PASS / FAIL / PASS (177173 /69983 /197740ms), so the workflow correctly FAILED and did not upload the native-gated APK bundle. On the failed repeat the phase was `portrait:video_bind`, runtime modeVIDEO, previewERROR, recordingIDLE, foregroundtrue, permissiontrue, all I/O/control busy flagsfalse, elapsed0, no recording result. The private virtual-scene screenshot shows Camera unavailable and Retry, not just a stale semantics selector. This localizes a real binding-path failure in this reproduction, while its original lower-level callback cause remains unestablished. Evidence artifact12410218088 ZIP SHA-256 `09618820111ad0c7bb0cfd8c2028f615616a706021052bba8a528f2f247b4dcc`.

The audit also established incorrect framework-error handling: every CameraX error previously caused an immediate disconnect, including recoverable opening errors; stream-configuration rejection was not classified as a bind failure for scoped quality fallback. The correction waits only while BINDING for an explicitly RECOVERABLE framework error, under the unchanged12s deadline. Critical errors and active-preview/recording interruptions still fail immediately. ERROR_STREAM_CONFIG maps to BIND_FAILED, allowing the existing camera-scoped bounded candidate fallback. CameraX1.6.2 StateError.getType/ErrorType were verified in the actual cached artifact and [official API documentation](https://developer.android.com/reference/androidx/camera/core/CameraState.StateError). No capability is qualified by waiting. A bounded8-entry callback-point/code history supplies additional causal evidence; it omits causes, device/camera IDs and clocks.

Run [39746958677](https://github.com/chronic-int/precision-cam/actions/runs/39746958677), source8480bf6: Camera32 pass /1 legacy-only not run, CPU5 pass, Denoiser3 pass. Additional repetitions again PASS / FAIL / PASS (146588 /113567 /138964ms). This time the failed transition was `landscape:layout`, runtime Photo/previewERROR after the earlier Video had actually reached PUBLISHED. The bounded history contains two `NATIVE_ERROR` / Photo / BINDING / code6 entries. The actual CameraX1.6.2 constant maps6 to `ERROR_CAMERA_FATAL_ERROR`; this is critical, so it is deliberately not swallowed by the recoverable-opening correction. The inspected private screenshot also shows the actual Camera unavailable / Retry state in Photo landscape, consistent with the callback snapshot. Screenshot1920x1080 SHA-256 `dd44aea6cf22eb0a407c8996e9b12e59aefc67d127e5285c994dc46dff66c338` remains in the private evidence artifact12412449171, ZIP SHA-256 `b65cd2e89410f9363946ee73872974eed0d81ff9844956d8aa6377805fe9e714`.

Across those three checkpoints, the same additional scenario failed one of three repetitions on each run (9 executed repetitions,6 PASS /3 FAIL), although the initial full suites passed. Phase and callback evidence rule out classifying these observations merely as stale semantics or generic Compose idleness. They do not distinguish an app lifecycle/rebind interaction from CameraX/device-service/emulator failure. No fatal-error retry, assertion deletion, deadline enlargement or CI-failure suppression was introduced. **S-04 remains OPEN**, including if a subsequent three-run sample passes.

Final-source run [39750221587](https://github.com/chronic-int/precision-cam/actions/runs/39750221587), `bcf9f4e8d766e2bb022ec37f9b6a9ac8f7f32025`: complete Camera suite33 PASS /1 legacy-only NOT RUN, CPU5 PASS, Denoiser3 PASS. Additional scenario repetitions were **FAIL / PASS / PASS**,62645 /159487 /155755ms. The failure was `portrait:video_bind`, Video/previewERROR/recordingIDLE, foreground and permission true, no I/O/control work pending. History showed `NATIVE_ERROR` code4 (`ERROR_STREAM_CONFIG`) followed by `BIND_EXCEPTION`, showing a stream-configuration rejection followed by a binding exception, not a proven Compose selector problem. The fixed history alone does not identify the attempted candidate dimensions or establish the lower-level cause; fallback eligibility follows the inspected existing policy, not an assertion that the fallback succeeded. The third passing repetition observed Photo/BINDING `NATIVE_RECOVERABLE_WAIT` code1 (`ERROR_MAX_CAMERAS_IN_USE`), supplying native evidence that the explicit recoverable-opening policy can recover under the unchanged deadline. It does not qualify a failed session or cure the critical/configuration cases.

Overall additional repetitions across four checkpoints: **12 executed,8 PASS /4 FAIL**; none were skipped or retried until green. All four initial full-suite executions passed their applicable cases, but the laboratory workflow correctly remains FAIL because one additional final-source repetition failed. Its native-gated APK bundle was not uploaded. Private evidence artifact12414423460 ZIP SHA-256 `041cd5487d3f9fd76388bc8d32218cdf41dc96cf79eb876437acaf4e9754d1c3` matched the authenticated download. Final failure screenshot1080x1920 SHA-256 `0cd914d802c5e091b31d91ed021fb2e68f7dff6483fde33d75d3f6c2fdd17099` stays in that private artifact, not Git. Source-bound numeric reports and artifact provenance are retained under [evidence/p24](evidence/p24/ci-provenance.json).

## B — Publication and integrity

Every source SHA-256, destination readback SHA-256, destination container/track comparison, pending-row commit observation and durable AtomicFile acknowledgement is preserved. The private original is still deleted only after acknowledgement. A committed row with a lost response is revalidated on explicit retry; a changed committed row and the original are both preserved rather than blindly deleted or acknowledged.

Numeric fixed stages: private sync, private inspection, source hash, copy/sync, readback hash, destination inspection, provider commit, journal acknowledgement and original cleanup. Additional timestamps separate storage queue, repository completion, retained inventory completion, main delivery and saved composition. Compose commit is a proxy, not proof that a pixel reached the display. The worker fallback clears pending UI storage state after unexpected failures without claiming publication.

A/B source-operation count: normal completion previously inspected the private original twice; now once. Explicit retry still inspects once per operation. Both SHA-256 passes and copied-byte/container verification remain. No full-path smartphone before/after measurement is available. Historical physical102,044,806bytes/3501.001ms and baseline CI1.39MB/838ms are different environments and inputs and must not be used to advertise a speedup.

Actual controlled padded-container bytes:16,778,409. Windows API29 fixture total2089.533ms: sync181.126, private inspection59.776, source hash342.054, copy/sync306.404, readback hash428.853, destination inspection392.230, provider commit170.161, journal acknowledgement27.006, cleanup13.280ms. All9 local storage/privacy cases passed at cb89777. Corresponding Linux CI fixture total1161.500ms; different host conditions prohibit treating that difference as an application speedup. The final-source Windows fixture measured215.517ms with the same byte count and required operations, but no host-load/cache equivalence was registered, so this is another observation, not a before/after speedup.

Real CameraX virtual-camera recording in source-cb89777 CI:1280x720,28.598s,952,050bytes, no audio. Stop-to-Finalize1473.748ms; Finalize-to-storage1795.095ms. Queue3.506, repository1670.432, retained inventory1.134 and main delivery119.889ms. Ack-to-Compose168.067ms. The repository profile reported source hash155.651, readback165.549, private inspection186.425, copy/sync193.802, destination inspection286.880 and provider commit227.787ms. Unlabelled provider insertion/open/pending-journal overhead remains in the repository total; stage sums are not misrepresented as exhaustive. This is measured decomposition, not proof the physical3.5s issue is fixed.

The preview diagnostic sample on that CI source had a128.166ms maximum callback gap with51.129ms main CPU during that same interval and7.870ms dispatch lag; p95 dispatch lag15.747ms. This supports distinguishing callback/CPU/scheduling observations without calling them rendered frames or attributing them to a particular method.

## C — Reliability and controlled recovery

Existing reducer/Android tests cover Stop during preparation, repeated controls, stale IDs/events, invalid generations, permission denial, lifecycle interruption, thermal admission and Photo return. No new reducer race was established that justified an architectural rewrite.

Six added Android storage cases (including unsupported export preservation) exercise a playable but unfinalized header, valid interrupted-media retry after a fresh repository instance, lost provider-commit acknowledgement, changed committed output, and a padded large container with both hashes and one private inspection. The legacy positive export uses a same-certificate Java/framework-only provider in the instrumentation APK sandbox, with strict UUID fixture names and a document-shaped content URI; it is not a complete SAF picker/provider qualification. The provider and control asset were verified absent from debug, Lab and LabP23 production APK manifests/dex/assets. Fixtures use a locally authored 64x64 gray MPEG-4 control (1185bytes, SHA-256 `70f75dd5a34db9a5cb3ead9fd5de5ae0d336c10c83330bddba5307ec818e9726`). The large case appends a legal16MiB free box with a64KiB buffer. It is not a high-resolution camera sample. Test assets stay outside the production APK. These are state/container fixtures, not a physical power-loss test.

No real Infinix journal or retained MP4 was read, modified, retried or deleted. Original five old-Lab journal-file contents remain UNKNOWN. The new physical plan requires separate owner authorization and uses a new disposable neutral clip unless the owner explicitly selects an existing retained file.

## D — Callback and resource diagnostics

The monitor correlates the worst callback wall interval with main-thread CPU consumed over that interval and dispatch lag measured in the Choreographer/System.nanoTime clock domain. A bounded240-sample lag window is separate from worst-gap-since-reset fields; the scope is explicit. Sensor capture-result cadence remains separate. No per-frame Compose state or logs are written. Negative/backward clocks yield rejected/unknown data.

A long wall gap with low CPU can narrow hypotheses toward waiting/scheduling, while larger main CPU suggests execution work. It cannot identify the blocking call or prove rendered-frame cadence. The API timebase reference is [Choreographer.FrameCallback](https://developer.android.com/reference/android/view/Choreographer.FrameCallback) and [AOSP Choreographer](https://android.googlesource.com/platform/frameworks/base/+/HEAD/core/java/android/view/Choreographer.java). No physical overhead, Perfetto cause attribution or new smartphone p95 is claimed.

Thermal, disk, heap, recording-size/duration and JPEG32MiB limits are unchanged. No inference runtime/model, advanced capture adapter, new permission or telemetry was added. Feedback measurements remain opt-in and omit absolute clocks, URIs, camera IDs, media hashes and raw logs.

## E — Signing and next physical session

[Signing decision proposal](../architecture/EXPERIMENTAL_SIGNING_DECISION.md) covers all five current identities, local certificate continuity, ephemeral CI keys, owner-supplied persistent internal signing, version allocation above installed code8, coexistence limitations, preflight and recovery risks. No identity or certificate strategy was selected on the owner's behalf; no credentials were generated. Old CPU Lab update remains BLOCKED by its certificate mismatch.

[Supervised physical plan](P2_4_PHYSICAL_TEST_PLAN.md) covers front Video, real rotation, pinch, permissions/background, explicitly authorized retained-video recovery, registered A/V sync, startup/switch latency and TalkBack. These P2.4 physical cases are NOT RUN. Legacy physical Android6-9 remains UNVERIFIED; historical Windows System UI/HAL instability is not declared solved.

## Verification and remaining disposition

Local build/test results for code committed as `bcf9f4e8d766e2bb022ec37f9b6a9ac8f7f32025`: the full build ran before that commit; the following packaging verification and both native fixture runs used its clean checkout. The exact-commit CI contract artifact independently contains205 passing tests in23 reports (artifact12412309935, verified ZIP SHA-256 `d82c3112b8bae2407327a922daaab0cc8f2d357b83ff61b971f94191a865d4fa`).

| Check | Result | Evidence / limits |
| --- | --- | --- |
| Foundation / experimental isolation | PASS | Existing Gradle tasks; no permission or capability inflation |
| Kotlin/JVM | PASS —205 tests in23 reports;0 failed/errored/skipped | Fresh `cleanTest :test`; previous reference197. Eight added cases cover binding classification, stage timing, callback clocks and queue/UI timing |
| Python policy / harness | PASS —56 tests | Previous reference48; strict diagnostic allowlist, repetition count/result and failed gate tests |
| Debug / Lab / LabP23 / LabAndroidTest | PASS | Full local build177 tasks,32 executed145 up-to-date; the fresh JVM tests above are not relabelled cached execution. Post-commit packaging verification119 tasks8 executed111 up-to-date |
| Android Lint debug / Lab / LabP23 | PASS | No issues in corresponding reports; this does not claim warning-free Kotlin/apksigner output |
| Owned Windows API29 storage/privacy fixtures | PASS —10/10 | New export guard, exact-byte interrupted retry, live-writer rejection, commit-response loss, changed-row preservation, bounded large container, privacy/generation cases |
| Owned Windows API28 storage/privacy fixtures | PASS —7;3 API29-only NOT RUN | Controlled document export with exact bytes and unsupported destination rejection; no camera or complete SAF UI/legacy physical qualification |
| APK identity/signature/alignment/payload | PASS | `tools/apk_bundle.py`, separate Lab/LabP23, minSdk23, API23-compatible v1 and v2 signatures, no model/runtime/test-provider leakage |
| Workflow definitions | PASS | Local actionlint and unchanged wrapper/dependency isolation checks |
| Diff whitespace | PASS | `git diff --check` |
| New physical installation/camera/thermal/accessibility tests | NOT RUN | Separate owner session required |

| Exact source CI | Result | Evidence |
| --- | --- | --- |
| [Foundation39750221586](https://github.com/chronic-int/precision-cam/actions/runs/39750221586) | PASS | Contracts205, Python56, configuration, Debug/LabP23 build/Lint and private APK policy/signing gates |
| [Laboratories39750221587](https://github.com/chronic-int/precision-cam/actions/runs/39750221587) compile/Lint/isolation | PASS | Optional CPU/Denoiser graph remained separate from camera |
| Same run, full API29 Camera suite | PASS —33,1 legacy-only NOT RUN | Includes actual virtual Photo/JPEG/MP4 decode, lifecycle, audio/permissions, mode return, 200% text, both orientations and new recovery/export guards |
| Same run, CPU / Denoiser suites | PASS —5 /3 | Isolated Android CPU reference and cancellation/integrity gates; not real-photo enhancement qualification |
| Same run, additional Obsidian repetitions | FAIL / PASS / PASS | 12 total sprint repetitions,8 PASS /4 FAIL. S-04 stays OPEN; whole laboratory workflow FAIL; native-gated APK bundle withheld |

Commands used from the authorized worktree (normal environment points to installed SDK and documented JDK25):

```powershell
.\gradlew.bat verifyFoundationConfiguration verifyExperimentalIsolation :core:contracts:cleanTest :core:contracts:test :app:assembleDebug :app:assembleLab :app:assembleLabP23 :app:assembleLabAndroidTest :app:lintDebug :app:lintLab :app:lintLabP23 -PcameraTestBuildType=lab --no-daemon --console=plain --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx768m -XX:MaxMetaspaceSize=768m' '-Pkotlin.compiler.execution.strategy=in-process'
python -m unittest discover -s tools -p "test_*.py"
actionlint
git diff --check
```

The private CI uses the established workflow's additional optional-laboratory Gradle arguments, `tools/run_android_laboratories.py --phase p2 --serial emulator-5554 --expected-avd precision_p112 --camera-source emulated --capture-ui --ui-stability-repetitions 3` and the independent denoiser harness. Local targeted instrumentation invoked `am instrument -w -r -e class com.precisioncam.app.VideoRepositoryTest,com.precisioncam.app.FeedbackReportTest com.precisioncam.app.lab.test/androidx.test.runner.AndroidJUnitRunner` after verifying the explicit disposable AVD, source, package and matching certificates. It was not used on a phone.

Preserved failure evidence: the first API28 storage attempt at cb89777 had5 PASS /1 FAIL /3 API29-only NOT RUN at the positive `file://` export fixture. A subsequent raw copy/readback/metadata probe passed, narrowing the cause to repository result ordering, not general legacy I/O. Source8480bf6's temporary retained-provider sink passed6 /3 NOT RUN, but that is not a supported export destination and was replaced with the isolated document fixture plus the actual product guard above. Both initial results remain historical evidence. The first new fixture compilation also FAILED for a nullable ProviderInfo array; correcting the fixture's `orEmpty()` call and rerunning the full build passed. Neither failure is suppressed or counted as a PASS.

Local initial combined Gradle/emulator attempt FAILED: JVM native allocation of13985112bytes failed under host commit pressure; raw crash/replay logs remain ignored. Stopping only the session-owned emulator and building sequentially passed with the same host JVM limits. Camera memory/thermal policies were not enlarged. This is documented host failure evidence, not a Kotlin compile error or physical app crash.

## Build handoff and changed files

Local, private, not installed: LabP23 applicationId `com.precisioncam.app.lab.p23`, version `0.2.3-p2-lab-p23-dev`, code8, minSdk23. Source `bcf9f4e8d766e2bb022ec37f9b6a9ac8f7f32025`, APK SHA-256 `6ec91abbae2316de8501443da6541177d3f29bbcdcf4c793f60c477160a8125c`, existing local certificate SHA-256 `80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04`. Lab APK SHA-256 `e02955115f011a4493e997f63a4fc69837a67dff357cb48db6cee80d5cb447a1`; instrumentation APK SHA-256 `b356bd43c2befd770f1e476b9680adc6f01a09e6e540cc21c6f6be4c9fe7266f`.

The local APKs and metadata are in ignored `.verification/p24/export-apks/{camera-lab,lab-p23}/`. They are provenance records, not authorization for installation/distribution. A future install needs a newly allocated versionCode above8 and an exact new candidate preflight/owner approval; signing continuity alone does not authorize an upgrade. No new key was generated. Native-gated private CI artifacts are withheld on any failed suite/repetition, even when the separate Foundation workflow can build a debug artifact.

Separate Foundation-CI LabP23 build: [private artifact12413726389](https://github.com/chronic-int/precision-cam/actions/runs/39750221586/artifacts/12413726389), same source and package/version, APK SHA-256 `4beaadd528fa4805456b2445bb8a0e9e45848b4b2c97a7f394161548b6c409eb`, certificate `632c25a34ee2f631b431ddc582618f3b5e6e4bbf9897cdb764375bee1b7a49bf`. Authenticated artifact ZIP SHA-256 `091e00df1708c52a2d24616280a545c4e514e04c43524ae7678cfe90954eb88e` matched the download; offline inspection independently checked the actual APK hash/package/minSdk/certificate and zip alignment. This ephemeral CI certificate differs from the last-known installed LabP23 certificate: **its in-place installation is BLOCKED**, not authorized by a successful build. No new physical preflight/installation occurred. The Foundation artifact is build-verified, not a substitute for the separate native laboratory gate.

Changed runtime: `CameraCoordinator`, `VideoFeatureController`, `VideoRepository`, `PreviewResponsiveness`, opt-in feedback/`VideoDiagnostics`, two Compose timing hooks (no design changes), core `BindingErrorPolicy`, `FrameDelivery`, `RecordingTimings`, `VideoStorageProfile`. Tests/tooling: targeted core and native regressions, authored MP4/test-only provider, Obsidian phases/runtime diagnostics, bounded repeat harness/privacy tests and CI independent denoiser execution. Documentation: this report, signing decision, supervised physical plan, architecture update and sanitized numeric evidence. Exact repository-relative paths are recorded in [changed-files.json](evidence/p24/changed-files.json). No Antigravity-owned path was edited. The new P2.4-B handoff at `b43054bb936966aa5ab90f56b7e538d8f1a0a914` was inspected read-only with Git. Its UX-01–UX-06 blueprints target the earlier physical baseline; they are design input for a separate implementation/reconciliation checkpoint, not implemented or validated by this stability assignment. S-11–S-16 are not marked resolved merely because design documents now exist. Thumbnail work must also avoid contention with the newly measured critical publication queue.

## Remaining risks and recommendation

| Priority / finding | Disposition | Next checkpoint |
| --- | --- | --- |
| HIGH — export result/retention ordering | IMPLEMENTED AND TESTED in controlled fixtures; not a demonstrated phone data-loss event | Independent review of source-before-ack ordering and destination rejection; later explicit SAF physical export |
| MEDIUM — S-04 CameraX critical/configuration bind on virtual fixture | OPEN; reproduced and localized, lower-level cause unresolved | Focused sanitized CameraX/camera-service trace around critical code6 and stream-config code4/fallback during rotation/mode rebind on the same pinned emulator; compare lifecycle/disposal ordering before changing runtime recovery |
| MEDIUM — S-05 physical3.5s publication | PARTIALLY INVESTIGATED; stage instrumentation and duplicate inspection correction tested | Registered equivalent new phone clips with profile; compare queue/hash/provider/commit/UI separately. No measured phone speedup yet |
| MEDIUM — S-06 signing | BLOCKED OWNER DECISION | Select continuity/coexistence strategy; protect matching internal key; no uninstall/migration shortcuts |
| MEDIUM — S-07/S-08/S-15 | NOT RUN / PARTIAL / UNVERIFIED | Separate approved physical matrix, older-device qualification and owner-led TalkBack |
| LOW — diagnostic residual | OPEN | Stage totals omit individually named insert/open/pending-journal overhead; CPU/lag data cannot attribute a specific method or displayed frame |
| Existing advanced modes / neural qualification | UNCHANGED, isolated or discovery-only | Separate qualification; all13 modes retained in catalog |

**Recommendation: ENGINEERING REVIEW WITH S-04 OPEN; NOT A RELEASE OR PRODUCTION-QUALIFICATION RECOMMENDATION.** Implemented and automated-tested corrections are independently reviewable, while repeatable UI binding stability and current physical behavior remain unqualified. Next checkpoint should investigate critical bind code6 and stream-configuration code4/fallback failures, and perform the registered profile/recovery/state physical matrix only after separate authorization. No promotion, merge, public APK or source publication is included.

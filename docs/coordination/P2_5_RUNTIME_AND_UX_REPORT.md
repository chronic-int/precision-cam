# P2.5-A runtime and UX engineering

Branch: `p1/codex-camera-runtime`. Baseline documentation `f2e40a73cfd6b67719420b5716a83e7b921fa142`; prior executable `bcf9f4e8d766e2bb022ec37f9b6a9ac8f7f32025`. Design reconciled from Antigravity `b43054bb936966aa5ab90f56b7e538d8f1a0a914` using Git only. No merge or physical-device operation is authorized/performed.

## Predeclared automated matrix

Checkpoint A: pinned API29 full Camera/CPU/Denoiser suites and exactly three additional complete two-orientation Obsidian scenarios. Final executable checkpoint: the same full suites and exactly three additional scenarios. Every result, including failures, is retained. Existing12s binding/40s readiness/240s repetition/600s suite deadlines remain. No rerun-until-green. API28 storage subset once. Isolated advanced Camera2 harness once per eligible camera; unsupported RAW is NOT RUN, never simulated success. Native fixtures may install only onto explicitly verified disposable emulators.

## Checkpoint A

Source inspection established that generic `fail` could automatically retry critical native errors, and that a synchronous observer failure during `bindToLifecycle` setup could be followed by an enclosing exception reported against an already released generation. Native critical errors now receive no generic retry; stream rejection can use only an independent eligible alternative and the existing bounded budget. Stale enclosing failures are discarded. No delay or capability gate was weakened. Root cause of historical code4/code6 at the camera service remains OPEN pending detailed trace evidence.

The bounded trace records process-local attempt/generation ordinals, requested/negotiated dimensions, candidate index, native errors, surface requests/cancellation, logical unbind return and actual Camera2 session/device closure separately. It contains no persistent camera/device identifier, absolute clock, exception message or raw log. Unbind return is never described as physical release completion.

Automatic selected video quality no longer becomes a requested preference merely because a session rebinds; only the explicit selection command records that intent. This prepares truthful UX-03 wording.

Local: configuration/isolation,206 JVM tests,57 Python tests, Lab + instrumentation compilation and Lab Lint PASS. Native CI for this checkpoint is pending execution; no physical or production qualification is implied.

## Checkpoints B/C/D

Implementation and final source-bound evidence will be appended after the independently verified increments. All current P2.4 physical gaps remain unqualified.

## Checkpoint B — Obsidian Optics2.1

Implemented six refinements in production Compose: runtime-derived mode readiness, width-adaptive identity capsule, resource/localized video-quality provenance, rounded ratio-only zoom semantics, separate live/historical telemetry, and a lifecycle-aware published-video thumbnail with independent retained-media recovery. OEM extension absence does not declare computational modes impossible. Idle Video never says REC. The failed-camera capsule has priority over recording/loading decoration.

Thumbnail work uses a dedicated single decoder with one pending slot,128px output,32MiB managed headroom admission, a2.1MP codec input ceiling and5s cooperative deadline. It requires an app-private publication receipt and never enumerates Gallery. There is no global/disk bitmap cache. API23–26 retains an honest review icon because bounded scaled frame extraction is unavailable. API27–28 native decode cannot be forcibly preempted; late results are discarded and another decoder cannot overlap. Current published and retained media expose separate actions.

Local configuration/isolation,208 JVM tests,57 Python tests and all three camera APK variants plus instrumentation compilation PASS. The first UI compile failed on a mistaken icon helper name and was corrected. A local Lint invocation on a superseded working snapshot was deliberately interrupted after prolonged analysis under host memory pressure (less than400MiB physical RAM free); that invocation is NOT a PASS or proof of an application defect. Subsequent current-source compilation passed. Exact-source CI Lint and native layout/thumbnail gates remain pending; design completion is not qualification.

## Checkpoint C — isolated manual Camera2 foundation

Added camera-scoped admission/observed-control contracts and a test-APK-only Camera2 session adapter. Auto→Manual→Auto requests use actual sensor ranges and fresh request builders, with matched TotalCaptureResult tags, generation checks and explicit adjustment classification. No public Pro controls or CameraX interop were enabled. The dedicated emulator-only harness filters observations by a disposable run token and exports no identifiers or absolute timestamps. Manual/RAW experiments are excluded from the baseline Camera suite and executed by their independent gate; existing Camera assertions are retained.

Local212 JVM tests,59 Python policies and Lab instrumentation compilation PASS. Native manual execution and exact-source CI Lint remain pending; unsupported sensor capabilities will be reported NOT RUN rather than simulated.

## Checkpoint D — RAW and private-original fixtures

Implemented generation/timestamp/row-stride/memory admission, bounded DNG header inspection, a test-only real Camera2 RAW/DngCreator path and an atomic original-first private store. An authored-byte failure fixture tests retention without pretending those bytes are RAW pixels. No public RAW route, JPEG+RAW combination, gallery publication or production DNG recovery is claimed. Local216 JVM and59 Python tests plus Debug/Lab/LabP23/instrumentation compilation PASS. Missing imports, strict compiler warnings and a nullable IntArray helper error were corrected without weakening compiler settings. Actual RAW acquisition remains pending/unsupported until native discovery executes.

Checkpoint A CI39900669567/39900669576 at `9f4668f5be0b7c33138af7b7093dcbecfb75b485` passed:33 Camera cases plus1 legacy exclusion,5 CPU controls,3 Denoiser cases and3/3 additional Obsidian scenarios. This small passing sample does not establish the historical camera-service cause or close S-04. Private evidence artifact12479271889 ZIP SHA256250d75fc0f45d532be49d5d74e91898bff3a9028a1c50af4d4764e287a2005cc matched the authenticated download.

The final advanced harness is predeclared once per eligible camera in each available environment: owned Windows API29 and the pinned Linux API29 CI fixture. API28 storage subset runs once. These are additional independent environments, not retries until green. Every failed/unsupported result is retained. Physical testing remains NOT RUN.

## Final executable follow-up

A code review found that the initial thumbnail ownership lookup opened AtomicFile journals from the decoder worker. That could race the serialized publication writer. Ownership now uses a bounded process-local receipt set, registered only after durable journal completion (or serialized last-publication restoration); decoding never opens a journal. An instrumentation regression keeps an authored journal .new sentinel intact during thumbnail lookup. Published review and retained recovery also have an independent production-component accessibility test.

Session diagnostics now retain camera ordinal, original mode, selected preview/output sizes and actual native state; failed unbind is distinguished from successful return. RAW admission additionally bounds the acquired padded buffer. Local fresh216 JVM tests,59 Python tests, configuration/isolation, Debug/Lab/LabP23 and instrumentation compilation PASS. actionlint and git diff --check PASS. Final exact-source CI/native results remain pending.

## Corrective localization checkpoint and revised final matrix

Source ec9e6cf failed local/CI Lint with78 MissingTranslation and6 UnusedResources errors; CI39905296337 and39905296310 are preserved as FAIL. Native CI scenarios at that source are NOT RUN because the build gate stopped them. The first local translation correction exposed one MissingQuantity error; adding the Portuguese many plural fixed it. No Lint suppression, baseline, assertion or threshold was changed. Complete Portuguese default resources and per-variant laboratory labels now preserve identity; obsolete unused resources were removed. APK policy additionally rejects a localized laboratory label inherited from the normal app.

Configuration/isolation, all three camera variants, test compilation and all three camera Lint variants passed locally after the resource corrections. JVM216 and Python60 pass. The final corrected source will execute the same predeclared full suites and exactly3 additional Obsidian scenarios once. This is validation of an identified resource fix, not a rerun of unchanged failing camera tests. Isolated advanced native tests run once in final CI; Windows API29 manual/storage fixtures already executed at ec9e6cf (two manual-camera MATCHED observations, RAW unavailable, authored RAW-writer failure PASS). API28 storage at ec9e6cf passed7 cases with3 API29-only NOT RUN. These results retain their original SHA and are not relabelled as final-source execution.

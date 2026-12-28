# P2.5 automated qualification matrix

This exact new QA deliverable is explicitly authorized for Codex; other Antigravity QA/UX/mode/site documents remain unchanged. The authoritative design reference is b43054bb936966aa5ab90f56b7e538d8f1a0a914. A design specification is not an implementation PASS.

Final executable source: ecbe626804974621cb32f7538108371c5e927d03, p1/codex-camera-runtime. Final CI: foundation40028721350 PASS; laboratory40028721313 FAIL (third additional Obsidian repetition BLOCKED at 240s).

| Gate | Actual evidence and boundary | Classification |
| --- | --- | --- |
| Kotlin contracts |217 freshly executed local JVM tests, including missing manual-result fields, locks, frame duration and EV | PASS local; final-source CI recorded in runtime report |
| Python policies |64 local cases; artifact identity, privacy, strict repetition selection, partial checkpoint and screenshot rules | PASS local and final laboratory CI |
| Android build/configuration | Debug/Lab/LabP23/test APKs, dependency isolation and all camera Lint variants | PASS local and final CI build gates; fresh foundation 217 JVM and clean Debug/LabP23 Lint verified |
| S-04 checkpoint A |9f4668f: full 33 camera PASS/1 legacy NOT RUN;3/3 additional scenarios | TESTED; historical cause OPEN |
| Resource correction CI | ec9e6cf: both workflows FAIL on 78 missing translations/6 unused resources; native CI NOT RUN | FAIL preserved; actual resource defects corrected |
| Combined runtime at 08b439f |32 PASS/1 NOT RUN of 37 declared,600s timeout in silent Video case;3 additional 240s deadlines with no completed cases | BLOCKED; workflow FAIL; no native-gated APK |
| Diagnostic checkpoint 44a1fb0 | Camera 36 PASS/1 NOT RUN,3/3 additional Obsidian PASS; CPU 5 PASS; Denoiser 3 PASS; advanced 2 PASS/1 RAW NOT RUN | TESTED in pinned Linux API29; not physical qualification |
| Final-source Linux native gate | Camera 37 PASS/1 legacy NOT RUN; CPU 5 PASS; Denoiser 3 PASS; advanced 2 PASS/1 RAW NOT RUN. Repeats PASS/PASS/BLOCKED at 240s, last step landscape:resume | FAIL workflow; no native-gated APK; no fourth replay |
| Thread/session diagnostics | Original release generation correlation corrected; fixed phase/role/code-frame probe; progress events no longer erase in-flight case | IMPLEMENTED AND TESTED; bounded tails can omit earlier events |
| Obsidian2.1 | Runtime readiness, adaptive capsule, quality provenance, ratio semantics, independent recovery/review, live/history separation | Final native semantics/bounds and 200% font case PASS; 13 screenshot hashes verified; 3 representative virtual screenshots reviewed; repetition gate still FAIL |
| Video thumbnail | Single owned FD/retriever,128px cap,32MiB headroom, one worker/one pending job,5s UI deadline; API23-26 icon fallback | Final native owned/deleted/unowned URI and journal-sentinel cases PASS; native hard preemption/peak memory unqualified |
| Local video UI fixtures |5e479f4:3/3 Gallery/thumbnail cases;0b8b523: focused full Video case PASS | TESTED on Windows API29, exact original SHA retained |
| First FD sequence |2a135e2:5 completed cases,1 PASS/4 FAIL; observed 16MiB heap; missing-URI cleanup attempted duplicate delete | FAIL preserved; resource difference not a proven emulator or application cause |
| Final Windows sequence | ecbe626:1 PASS/4 FAIL, observed 16MiB process heap versus 512m property, publication failures;2GiB guest profile | FAIL preserved; no automatic emulator/app attribution; final Linux gate separate |
| Camera-free component host | Existing ComponentActivity, private in Lab/LabP23 only, absent from Debug; real integration cases still use MainActivity | IMPLEMENTED; actual merged manifests inspected; no camera initialization in the component fixture |
| Manual native control | Earlier Windows/Linux virtual cameras requested/observed ISO100 and 1ms, with AE restored; final stricter confirmation includes frame duration and missing fields | Final native MATCHED on both virtual cameras, including 33,333,333ns frame duration and confirmed Auto restoration; EXPERIMENTAL; physical NOT RUN |
| RAW capability/admission/header | Generation/timestamp/stride/memory checks and malicious-header/renamed-JPEG JVM fixtures | PASS contracts; header fixtures are not RAW photographs |
| Actual RAW/DngCreator | Both virtual-camera inventories expose zero RAW sizes | NOT RUN; no Infinix/other physical RAW claim |
| RAW writer failure | Authored bytes retain original/partial output without publication | PASS fixture; not DNG decode or production recovery qualification |
| API28 storage | ec9e6cf:7 PASS/3 API29-only NOT RUN, exact copied bytes/metadata probe COMPLETE | TESTED storage subset only; existing API28 camera issue OPEN |
| Packaging/signature/inference isolation | Version/code/package, v1/v2 signing, alignment, no models/runtime or native Camera2 test adapters in camera APKs | PASS inspected artifacts; signing continuity for phone install requires owner decision/preflight |
| Physical/legacy camera/TalkBack/quality/thermal | No authorized phone access in this task | NOT RUN / UNVERIFIED |

No test assertion, binding/readiness/instrumentation deadline, safety limit or Lint rule was relaxed. Complete failed results and authenticated artifact digests are retained under docs/coordination/evidence/p25; PNGs and media remain private ignored artifacts. Passing a short sample does not close S-04 or approve P2/release. Recommendation: NEEDS TECHNICAL REVISION at the S-04 gate. Final exact commands/APK provenance are in P2_5_RUNTIME_AND_UX_REPORT.md.

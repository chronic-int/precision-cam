# P2.2 — Compose implementation and P2.1 hardening

21 October 2026. Branch `p1/codex-camera-runtime`.
Tested executable source: **`1a2f4bff47bc9481afb4f0f9c7f1078ed0c678bb`**, clean at execution.
Starting head: `a149b07eaa3f08483a90893e0a71892b230f53bf`;
historical P2.1 tested source: `f1f359984f9d0eb07f1e6c035a1407d16505c815`.

Photo/Video, the Obsidian Optics 2 interface and isolated CPU experiments are
implemented and tested in disposable API 29 emulators. **This revision has no
physical-device validation.** It is a private review/test candidate, not P2
acceptance, a public release or permission to update an owner's installed app.

## Delivered changes

| Area | Implemented behavior |
| --- | --- |
| Primary navigation | Photo / Video / Modes; real mode dispatch, busy lockout, snapping on constrained widths and TalkBack alternatives. Landscape gives navigation its own header width, rather than hiding destinations in the grip. |
| Mode library | Tactical two-column sheet containing all 13 canonical modes. Photo/Video select actual sessions; the other 11 open read-only Planned information and cannot dispatch capture. |
| Instrument capsule | Actual negotiated JPEG megapixels or selected SDR profile; unavailable values stay unknown. Recording HUD uses native elapsed time and actual Recorder phase. |
| Capture deck | 80dp shutter, actual saved-image thumbnail, camera switch, gallery access, icon Pause/Resume and 32dp Stop square. Preparing exposes Cancel; finalization/publication stay distinct. |
| Settings | One scrollable sheet for supported flash/EV, grid, actual Video candidates, microphone opt-in, technical information, voluntary feedback, private recovery and internal experiments. |
| Responsive layout | Safe drawing/system-bar insets, portrait capture deck, landscape grip and large-text layout. Fixed Close remains above partially scrolled content in both drawing and accessibility order. |
| Focus/zoom | Existing frame-mapped metering/reticle and acknowledged EV/zoom controls preserved, including accessible alternatives. Logical zoom is not a verified physical-lens badge. |
| Motion/performance | Shutter press and camera-switch feedback; recording dot animates a small graphics layer. Decoration does not issue a camera rebind or per-frame camera-state update. |

The screen orchestration remains in `ui/CameraScreen.kt`; reusable components are
in `ObsidianChrome.kt`, `CameraControls.kt`, `VideoControls.kt`, `CameraViewfinder.kt`
and `ObsidianTheme.kt` under `app/src/main/kotlin/com/precisioncam/app/`.
The old header/mode text controls were replaced, not retained as a second UI.

## Antigravity alignment

Read-only design snapshots: initial `656cf4313ed80893d65b76901d5050a16c886ee8`,
then latest execution handoff **`ffb64e6f1eae4d339e3c2b519fe83b0b2a24c8a1`**.
Read P2.2 final visual direction, execution handoff, visual gate and the SVG Photo,
recording and library references through Git. No supporting branch was merged and
no Antigravity-owned path was edited.

Implemented palette, capsule, amber selection pip, primary three-mode navigation,
library cards, shutter/Stop geometry, native timer, icon controls and lightweight
feedback. Engineering corrections to illustrative design values are intentional:

- No fallback `8.0 MP` or `FHD` value when measurements/candidates are absent.
- No WIDE/optical, f-stop, ISO, depth, stabilization, VU or STORAGE OK decoration
  without the corresponding evidence. Microphone permission is shown as a request,
  not proof of live audio or calibrated level.
- Interaction targets are at least 48dp. Large text and actual framing take
  precedence over a fixed 40dp capsule or reference-device proportions.
- FIT_CENTER preserves the negotiated preview's aspect; Photo prefers 4:3 and
  Video requests a real 16:9 preview candidate. Identical sensor framing between
  preview and saved media still requires a physical comparison.
- Planned does not assign a mode to a later release. Public scope remains an
  owner decision; all 13 modes remain in the roadmap.

Canonical runtime names are `TopInstrumentCapsule`, `ModeCarousel`,
`ModeLibrarySheet`, `UnifiedSettingsSheet`, `VideoCaptureDeck`, `VideoShutter` and
`RecordingState`. Illustrative design component names are not new exported APIs.

## P2.1 corrections

**Start/stop race:** STARTING and the recording ID are reserved synchronously
before disk I/O. Stop during preparation moves to finalization and prevents a
late start; repeated taps and stale callbacks cannot start a second recording.
Pause/Resume acknowledge native callbacks, reject inappropriate phases and retain
the first interruption cause. Audio permission is checked before native start and
during status/permission changes. Photo execution remains locked while video is busy.

**Quality:** `VideoQualityPolicy.select` uses CameraX's actual advertised SDR
profiles. Known nominal/light thermal information and at least 48MiB managed
headroom allow an FHD candidate, then HD/SD. Unknown/moderate information or less
headroom restricts selection to HD/SD; severe/critical or less than 16MiB admits
none. QHD/UHD require explicit selection, advertising and at least 96MiB headroom;
they are never selected automatically. Rejected binding candidates are scoped to
the camera, with bounded fallback. Admission is checked again at Record.
These thresholds are conservative experimental policies, **not measured encoder
peak memory or sustained physical thermal qualification**. Existing duration,
disk reserve, JPEG payload and publication safeguards remain intact.

**Lifecycle/recovery:** native tests cover cancellation, pause/resume, background
interruption, recreation after finalization, returning to Photo and reopening
Video. An earlier manual emulator rotation at source0b0a1f4 produced
`LIFECYCLE_INTERRUPTED`, restored preview and retained private output without a
new Saved claim; that observation is historical. Current-source CI verifies
background/lifecycle interruption and restored preview independently; its recovery
screenshot is labelled lifecycle recovery, not a fresh manual rotation result. Previously published gallery history is preserved in assertions.
Native disconnect, microphone revocation during a running physical recording and
real thermal escalation remain physically unverified.

**Earlier regressions:** the null-candidate high-resolution diagnostic policy,
CPU Lab insets/visible Cancel, Natural JPEG and generation/evidence gates remain
covered by the JVM/native suites. High-resolution capture stays disabled.

## Validation at the executable SHA

| Check | Actual result / source scope |
| --- | --- |
| Configuration / isolation / dependency and wrapper policies | PASS locally and CI |
| JVM contracts | PASS — 197 tests; local cleanTest forced |
| Python APK/harness policies | PASS — 44 tests |
| Debug / Camera Lab / CPU control / trained Lab compilation | PASS |
| Lint: Debug / Camera Lab / CPU control / trained Lab | PASS — zero issues in each local XML; CI gates passed |
| Final-source local Android/manual UI | NOT RUN — unhealthy test target stopped; independent current CI evidence below |
| Earlier full local suites at 1f1163d | BLOCKED — two 600 s deadlines,25 / 12 completed passes; no full PASS |
| Earlier targeted local suite at 1338061 | FAIL — normal UI: 1 failure; Lab: 3 UI failures and 3 Photo/Video passes; CPU: 5 passes. Blocking System UI ANR observed; cause OPEN |
| Current CI Camera Lab | PASS — 27 PASS; 1 skipped; 0 failed |
| Current CI CPU controls / trained DnCNN | PASS — 5 / 3 native tests |
| Current CI normal Debug native / permission and thermal fixture | PASS — 22 PASS; 6 skipped; 0 failed; all permission/thermal checks passed |
| Current CI visual evidence | PASS — 13 virtual-scene PNGs linked to source and APK hashes |
| APK policy, signature and 16 KiB alignment | PASS — three local and three independently downloaded CI APKs |
| Physical P2 / API23–28 physical / real TalkBack | NOT RUN / UNVERIFIED |
| Prior API28 camera/HAL issue and historical physical blank-preview cause | OPEN |
| Owner Lab in-place update / persistent controlled signing | BLOCKED pending new authorized preflight and signing decision |

The final local Gradle invocation ran the complete task set: 24 executed and 275 up-to-date. JVM tests were
forced through `cleanTest`; unchanged Android outputs were reused where Gradle
reported them up-to-date. Complete current-source native suites were executed in CI. Current-source local Android/manual checks are NOT RUN after the separately recorded Windows fixture failures; none is inferred from historical results. The two incomplete earlier full local attempts are separately recorded as BLOCKED. JDK 25.0.1, Gradle 9.6.1, AGP 9.3.1, Kotlin 2.4.21, CameraX
1.6.2, SDK base 37.0 and Build Tools 36.0.0 were retained.

Commands with explicit execution scope (Gradle arguments forwarded as an argument array):

```powershell
python -m unittest discover -s tools -p 'test_*.py'
.\gradlew.bat '-Dorg.gradle.jvmargs=-Xmx768m -Dfile.encoding=UTF-8' '-Pkotlin.compiler.execution.strategy=in-process' -PincludeNeuralLab=true -PincludeDenoiseLab=true -PcameraTestBuildType=lab verifyFoundationConfiguration verifyExperimentalIsolation :core:contracts:cleanTest :core:contracts:test :app:assembleDebug :app:assembleLab :app:assembleLabAndroidTest :app:lintDebug :app:lintLab :lab:neural:assembleDebug :lab:neural:assembleDebugAndroidTest :lab:neural:lintDebug :lab:denoise:assembleDebug :lab:denoise:assembleDebugAndroidTest :lab:denoise:lintDebug --no-daemon --console=plain --max-workers=1
# Executed on private CI at the final source SHA, not on the owner phone:
python tools/run_android_laboratories.py --phase p2 --serial emulator-5554 --expected-avd precision_p112 --camera-source emulated --capture-ui --output .verification/p112-evidence/android-laboratories.json
python tools/run_denoise_laboratory.py --serial emulator-5554 --expected-avd precision_p112 --output .verification/p112-evidence/denoiser-laboratory.json
```

CI retains its two-worker build configuration. All native harnesses explicitly
guard a disposable emulator; these commands do not authorize a physical session.
The legacy-only storage case is skipped on API 29. Conditional EV/AF branches do
not establish execution on hardware that lacks those controls. Real TalkBack
usability and cutouts/OEM navigation behavior still need physical review.

## Performance observations

| Observer | Current CI emulator observation |
| --- | --- |
| UI callback cadence | n=71; median 19.370ms; p95 77.108ms; max 104.140ms |
| Camera-result cadence | n=34; median 37.571ms; p95 139.962ms; max 146.132ms |
| Record request → native Start | 232.521ms |
| Stop → native Finalize | 1272.033ms |
| Finalize → validated storage result | 1272.654ms |
| Decoded silent MP4 | 1280×720; 68550ms; rotation 90°; 1784774bytes |

These are current GitHub Actions API29 x86_64 Linux-emulator observations, with sample counts in
[measurements.json](evidence/p23/measurements.json). UI callback and camera-result
cadence are separate observers, not proof of displayed frame rate or physical
exposure timing. No comparable before/after benchmark or smartphone speedup is
claimed. Camera rebind/thumbnail tail latency and sustained recording still need
a registered physical workload. Private storage/finalization workers remain
separate from JPEG acquisition and the UI thread.

## Failures investigated

| Finding | Disposition |
| --- | --- |
| Earlier interruption test assumed an empty gallery history | Fixed to compare prior publication; never delete unrelated media to satisfy a test. |
| Static label/stale accessibility node described an old action | Tests refresh the provider and inspect the actual action ancestor; stateful shutter actions are keyed to Recorder phases. |
| Partially scrolled row reduced the fixed Close accessibility region | Body clipping plus explicit fixed-header paint priority; regression injects a real partial scroll into the shared 13-mode sheet in both variants, retaining the full 48dp assertion. Settings in the normal build can legitimately fit without scrolling. |
| Primary modes were almost hidden in the landscape grip | Moved to an appropriately sized header; all three pointer targets are asserted in both orientations, including 200% text. |
| CI `474e0a3`, run `39599242145`, exceeded the old 300s suite deadline | Recorded BLOCKED, no Lab APK uploaded. Expanded P2 suite now has a bounded 600s orchestration budget, unchanged per-case/capture limits and sanitized partial progress. The subsequent `0b0a1f4` run completed all Camera Lab cases in 442.6s. |
| Local JVM native allocation failures during Lint | JRE reported insufficient host memory; raw dumps moved to ignored local diagnostics. Stopped only the owned AVD for compilation, used one worker/768MiB build heap for the final retry, then restarted the same AVD without wiping data. Final build/Lint passed independently. Two subsequent 600s local full-suite attempts on source1f1163d remained BLOCKED at different cases, with25 and12 completed passes respectively; reducing owned-AVD RAM did not resolve completion. No root cause or application PASS is inferred from those timeouts. Later source1338061 local targeted UI failures and independent full CI outcomes are recorded separately. |
| Supplementary timing attempt retained prior microphone permission | Fixture rejected it before recording. Reset the permission outside instrumentation on the owned emulator, then reran; no application permission rule was weakened. |

Development compile/Lint errors were corrected before their tested checkpoints;
no lint baseline suppression or reduced safety threshold was used. A command-line
quoting failure in a local build retry was also corrected. Earlier Windows cold
starts required test-AVD camera-provider/runtime recovery; this does not diagnose
the historical physical blank-preview issue or the open API 28 camera failure.

The initial current-source predecessor1f1163d normal-Debug CI run39628127296
failed the new partial-scroll regression because its smaller Settings sheet did
not expose a scrollable body. Its21 passes,1 failure and6 skips, plus passing
permission checks, remain historical evidence. Commit1338061 exercises the same
fixed-header regression on the always-overflowing13-mode library in both variants;
it preserves the actual gesture and48dp assertion instead of skipping the check.

The later Windows targeted run at 1338061 failed one normal-Debug UI case and
three Lab UI cases; its real Photo and Video regressions passed3cases and CPU
controls passed5. The failing provider reported `root=android` with no application
controls. An unedited screenshot recorded an obstructing **System UI is not
responding** dialog. This establishes an OS-modal obstruction during that attempt,
not its root cause or a physical-camera diagnosis. A stock cold restart also failed
to provide a healthy camera service in time. The owned AVD was stopped without a
wipe. These failures remain OPEN, with source-labelled evidence; they are not
converted to PASS because independent CI is green.

Final-source visual proof is captured by an opt-in **test-APK-only** helper on the
fixed private CI virtual-camera fixture. It rejects physical hardware and foreign
foreground windows, requires all 13 expected PNGs, checks hashes/dimensions and binds
them to source, App APK and Test APK. Native tests capture actual JPEGs before Video,
record/pause/resume/finalize in both orientations, and keep all 48 dp assertions.
The same suite streams bounded allowlisted cadence/Recorder observations instead of
losing earlier measurements to Android's shared log buffer. No production camera
code, capture deadline or admission threshold changed for this evidence increment.

## Evidence and review

| Current-source virtual-scene capture | Evidence |
| --- | --- |
| photo portrait | [PNG](evidence/p23/photo-portrait.png) |
| photo landscape | [PNG](evidence/p23/photo-landscape.png) |
| video recording portrait | [PNG](evidence/p23/video-recording-portrait.png) |
| video recording landscape | [PNG](evidence/p23/video-recording-landscape.png) |
| video paused portrait | [PNG](evidence/p23/video-paused-portrait.png) |
| video paused landscape | [PNG](evidence/p23/video-paused-landscape.png) |
| video finalized portrait | [PNG](evidence/p23/video-finalized-portrait.png) |
| video finalized landscape | [PNG](evidence/p23/video-finalized-landscape.png) |
| mode library portrait | [PNG](evidence/p23/mode-library-portrait.png) |
| mode library landscape | [PNG](evidence/p23/mode-library-landscape.png) |
| settings landscape scrolled | [PNG](evidence/p23/settings-landscape-scrolled.png) |
| mode library landscape scrolled | [PNG](evidence/p23/mode-library-landscape-scrolled.png) |
| video lifecycle recovery | [PNG](evidence/p23/video-lifecycle-recovery.png) |

Screenshots are unedited Android UiAutomation captures of the authorized private CI emulator's virtual scene,
with source/APK hashes in [build and APK evidence](evidence/p23/build-and-apk-verification.json).
They are not smartphone photographs or photographic-quality evidence.
The complete executable file list and coherent commit chain are in
[source changes](evidence/p23/source-changes.json); the handoff adds only the
listed Codex-owned documentation/evidence.

Exact-source CI: [private laboratories](https://github.com/chronic-int/precision-cam/actions/runs/39638340073) and [foundation + native/permission suite](https://github.com/chronic-int/precision-cam/actions/runs/39638347185). Both completed successfully. [ci-status.json](evidence/p23/ci-status.json) records exact jobs/artifacts. The superseded automatic foundation run is cancelled, not counted as PASS.

See [advanced mode status](P2_3_ADVANCED_MODES_REPORT.md) and
[physical test candidate](P2_PHYSICAL_TEST_CANDIDATE.md). Recommendation:
**ready for independent private technical review; alpha/physical acceptance remains pending, including the local System UI investigation and signing/retention preflight**. No protected-branch promotion
or overall P2 approval is declared.

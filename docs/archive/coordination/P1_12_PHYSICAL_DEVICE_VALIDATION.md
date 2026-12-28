# P1.12 physical-device validation

Test session: 20–21 October 2026, UTC+02:00. Testing only; no application source
changes, rebuild, merge or publication. The owner separately authorized committing
and pushing only this report on 21 October 2026. Recommendation: **READY FOR
INDEPENDENT REVIEW OF THE LIMITED PHYSICAL SMOKE RESULTS**. This is not P1
completion, a public-alpha approval, photographic enhancement qualification or
universal Android compatibility acceptance.

## A. Environment, provenance and safety

### Exact revision identities

| Identity | SHA / value |
| --- | --- |
| Installed and tested APK source | `437200c4e9f8ac8923cd3e3e3ff46e7d46030576` |
| Requested integrated baseline, ancestry checked at preflight | `cd289e99a07afb5b1033da25ce60b588ec0e98a4` |
| Clean report worktree HEAD before this local report | `32af956647cb620399713e288debe4ebea962498` |
| Report worktree branch | `p1/codex-camera-runtime` |
| Protected main observed at preflight | `5030c2648eedda8e81121e0ebd9c9cfcb7878990` |

The APK source is preserved in the integrated history; a later documentation/merge
SHA does not relabel these APKs. No branch was merged, rewritten or pushed during
validation. This report was saved locally before the owner explicitly authorized
its report-only commit and push. Antigravity-owned paths were not edited.

The selected USB-debugging-authorized physical device was **INFINIX Infinix X6840,
Android 16 / API 36, arm64-v8a**. Exactly one authorized target was selected. Every
installation/device operation used its explicit ADB target; serial numbers and
persistent identifiers are excluded from this report. No emulator is represented
as a physical result.

Initial `/data` available space was 20,838,056 KiB of 49,910,752 KiB. System memory
snapshots: MemTotal 3,831,080 KiB, MemAvailable 495,140 KiB; swap total 2,873,304 KiB,
free 757,584 KiB. These are observations, not native-memory admission qualification.
The phone initially had only 4%, later 3%, battery while USB charging. After the
session resumed on 21 October, it reported 100%, USB powered, battery temperature
33.0 °C (initially 37.0 °C). Battery temperature is not a camera/SoC thermal safety
measurement. No sustained thermal or energy stress was performed.

The original system rotation setting was `lock 0`, restored after temporary
`lock 1` layout tests. Screen timeout remained 30,000 ms; no sleep, security,
permission or battery setting was weakened. The owner manually approved Camera
Lab's Android camera permission. No ADB permission grant/revoke was used.

### Windows tools and artifact checks

- PowerShell 7.6.5, Git, SDK Platform-Tools ADB 1.0.41 / build
  37.0.1-15733141, Build Tools 36.0.0 and apksigner 0.9 were available.
  JDK: Eclipse Adoptium 25.0.1.8. GitHub CLI was unavailable; authenticated GitHub
  API access was used without printing credentials.
- scrcpy was absent. Portable **Genymobile scrcpy 5.0.1** was obtained from its
  [official release](https://github.com/Genymobile/scrcpy/releases/tag/v5.0.1).
  ZIP SHA-256 `b12a2c4ee8be317422451fc7dcf8ee20a71b5ea7ef9ad73ddd825a25316227a5`
  matched the release API digest and official checksum file. A separate GPG
  signature verification was NOT RUN.
- scrcpy displayed the selected phone with audio, clipboard autosync and recording
  disabled; capped at 1280 pixels / 30 fps. Its Windows native-control bridge failed
  initialization with an OS path error, so direct inspection/interaction used the
  authorized ADB accessibility and test-screen capture route. The scrcpy process
  owned by this session was stopped to reduce load during the low-battery phase.
  Direct3D video decoding was not neural GPU execution.
- Private Actions run [39469496437](https://github.com/chronic-int/precision-cam/actions/runs/39469496437),
  artifact **12285769371**,
  `p112-lab-apks-437200c4e9f8ac8923cd3e3e3ff46e7d46030576-39469496437-1`.
  Downloaded ZIP SHA-256
  `987c88511117e9285931cb56ffe2f8cd5b917e6644a9eba6dd679caed7d2e0dd`
  matched GitHub's artifact digest and the exact source/run association.

| Installed package | Version / code | min / target API | APK SHA-256 |
| --- | --- | --- | --- |
| `com.precisioncam.app.lab` | `0.1.12-p1-lab-dev` / 5 | 23 / 37 | `2bc90f9245074bcaa63f8f32ab5be2b43b7539b27e5dda29015e929c1b1c1cc4` |
| `com.precisioncam.neurallab` | `0.1.12-cpu-lab-dev` / 1 | 24 / 37 | `a92f78c5f6bb3b6b502c32f301e72e61944b8231a1f09f95ecd52dd0b7089246` |

Both APK certificates matched the expected CI debug certificate SHA-256
`0fc0c53de3af1804e94cb36d3fc242e6ed1d82cb11fc0a7e18f531c7237325c2`.
Actual manifests, payload policy, ABI compatibility and signatures were checked
before fresh installation. v1/v2 were verified at the explicit cryptographic API23
floor; the separate CPU application's manifest minimum remains API24. No signing
credential was generated and no check was bypassed. CPU Lab has no permissions;
Camera Lab contains no inference runtime/model payload. Legacy storage declarations
are bounded by the existing manifest policy, not grants made on this API36 phone.

Both laboratories were absent initially, so fresh installs required no replacement
or data removal. ADB installation wall times were 12,133.181 ms (camera) and
8,659.252 ms (CPU); these are not launch measurements. Both labs, the existing
normal application and its existing test package coexist. No normal-app install,
update, uninstall, downgrade, data clear or private-photo migration occurred.
Ephemeral CI debug signing remains unsuitable as a stable future update guarantee.

## B. Camera Lab: physical test ledger

Each PASS below covers its stated observation only. Incomplete subcases are listed
separately instead of inheriting an aggregate PASS.

| Case / subcase | Status | Physical evidence and limit |
| --- | --- | --- |
| CAM-01 launch, identity, permission, default opt-in | PASS | LAB identity and version5 visible; disclosure states separate storage/no upload; local experiments unchecked. Owner approved the native camera permission dialog manually. |
| CAM-02 rear/front/rear binding and preview | PASS | Real scene visible in inspected test screens; both bindings produced distinct AF/exposure results and saved JPEGs; returning rear succeeded. Front scene was partly occluded, limiting framing/quality acceptance. |
| CAM-02 geometry in observed samples | PASS | Portrait preview720×960; forced-landscape preview756×567, both4:3 FIT_CENTER. No distortion seen in the inspected neutral portrait samples. |
| CAM-02 universal no-black-frame guarantee | NOT RUN | Some ADB captures/hierarchies were black/empty or temporarily lacked controls; power/capture timing was not sufficiently correlated to assign a camera/HAL cause. See E. |
| CAM-03 rear and front Natural JPEG, thumbnail, publication | PASS | Two spaced captures; saved notices/thumbnail; two committed MediaStore rows owned by Lab. Review reached the OEM application lock, which the owner unlocked. Owner confirmed the last test photo opens with correct orientation on21October. No JPEG extraction. |
| CAM-04 center focus/reticle and EV | PASS | Center reticle at the observed tap point; truthful AF callback text; EV slider reached+1.0; preview continued in observed samples. |
| CAM-04 contact-aware reticle dismissal | PASS | Reticle/EV remained during a7s stationary touch, then disappeared after release; ADB/screenshot timing is not precision touch telemetry. |
| CAM-04 edge placement, front metering, all stale-command cases | NOT RUN | Earlier edge attempts were inconclusive; no valid edge-reticle assertion or dedicated front-metering result was obtained. Switching reset zoom/EV observations, but this is not exhaustive stale-result qualification. |
| CAM-05 pinch and accessible zoom endpoints/reset | PASS | Owner confirmed physical pinch changed zoom and preview remained active. Later observed slider endpoints10.0× and1.0×; after switches ratio1.0×. Optical lens routing remains unverified. |
| CAM-05 command-flood/driver stress | NOT RUN | No queue instrumentation or prolonged gesture stress was performed; no supported-rate/no-flood guarantee is inferred. |
| CAM-06 resolution/exposure/storage diagnostics | PASS | Requested, bound, acquired, saved dimensions, file size, exact frame match, exposure/ISO and timing independently recorded below; MediaStore dimensions/size agree. |
| CAM-07 discovery and disabled admission | PASS | Explicit opt-in exposed real catalogs/blockers. Button's clickable parent had enabled=false. Compact telemetry read Bound JPEG7.99MP/3264×2448. No high-MP capture or badge was enabled. |
| CAM-07 blocker diagnostic precision | FAIL | With no candidate, the panel also reports STALE_GENERATION; the nullable candidate comparison conflates absence with stale evidence. Safe denial remains in effect; no code changed. |
| CAM-08 portrait / landscape layout and settings | PASS | Portrait test-screen inspection; physical OS-forced landscape hierarchy showed enabled reachable shutter/review/switch/zoom and correct4:3 preview bounds. Settings/Close/opt-in respond. |
| CAM-08 full landscape aesthetics, accessibility and hand-rotation acceptance | NOT RUN | Forced OS rotation is not a user physically rotating a labelled test scene. No TalkBack, font-scale, sunlight or comprehensive aesthetic acceptance was performed. No fresh landscape camera screenshot was taken after the overnight pause. |
| CAM-09 foreground/background, reopen, rotation, switching | PASS | Returning from CPU Lab and Home restored camera controls; rotation recreated the screen and cleared session opt-in; original rotation restored. Two spaced saves succeeded. |
| CAM-09 burst/consecutive rapid taps, recovery fault injection, low storage | NOT RUN | No burst guarantee, forced crash, disk exhaustion, journal corruption or data-loss simulation on the owner's phone. Two isolated saves do not establish sustained reliability. |

### Startup, switching and preview responsiveness

Initial Camera Lab Activity cold launch: Android `TotalTime`2678 ms, `WaitTime`2695 ms;
ADB command wall time3023.831 ms. Manual permission approval prevents treating this
as first-preview latency. A hot return from CPU Lab recorded535/542 ms Android
Total/Wait and732.286 ms ADB wall time. Later diagnostic launches can overwrite the
helper's latest-launch file; these values are the original executed observations.

Two later switch/readiness observations were **3301.962 ms** and **6673.624 ms**.
They include ADB injection and UIAutomator hierarchy latency and are upper bounds
on observed ready controls/preview, not isolated rebind latency or design limits.
No before/after improvement or arbitrary pass threshold is claimed.

| Capture-bound preview sample | Intervals | UI callback gap median / p95 / max (ms) | Camera-result gap median / p95 / max (ms) |
| --- | --- | --- | --- |
| Rear | 240 each | 16.540307 /17.307077 /55.405230 | 60.190 /60.190 /120.380 |
| Front | 240 each | 16.512000 /17.045154 /37.831385 | 33.774 /33.774 /67.548 |

Rejected timestamps were0 in these samples. UI callbacks and Camera2 result cadence
are separate signals, not measured displayed-frame FPS. Scenes, exposure, thermal
state and mirroring load were not controlled for comparison. A later rear sample
had a169.470462 ms maximum UI gap; no zero-jank claim is justified.

### Natural JPEG measurements

Both captures used requested JPEG quality95 and `MINIMIZE_LATENCY`. Quality95 is a
configuration request, not independent reverse estimation of encoder quality.

| Observation | Rear1 | Front1 |
| --- | --- | --- |
| Requested JPEG | 3264×2448 | 3264×2448 |
| Negotiated/bound JPEG | 3264×2448 | 3264×2448 |
| Acquired encoded JPEG | 2448×3264 | 2448×3264 |
| Saved JPEG / pixel count | 2448×3264 /7,990,272 | 2448×3264 /7,990,272 |
| Saved bytes, independently matched in MediaStore | 1,992,334 | 1,863,399 |
| Encoded rotation degrees / EXIF orientation | 0 /1(normal) | 0 /1(normal) |
| Exposure / ISO, sensor and saved EXIF agree | 59,995,000ns /3055 | 20,004,000ns /267 |
| AF / AE | PASSIVE_FOCUSED /CONVERGED | INACTIVE /CONVERGED |
| Result matching | exact sensor timestamp + generation | exact sensor timestamp + generation |
| Shutter → callback (ms) | 718.305539 | 376.674462 |
| Shutter → storage result (ms) | 2169.339385 | 1263.987154 |
| Shutter → exposure | unavailable(null) | unavailable(null) |
| JPEG copy (ms) | 4.224308 | 6.614231 |
| Private write (ms) | 69.925769 | 39.158231 |
| Render/validate (ms) | 289.900385 | 349.721615 |
| Publication (ms) | 1053.504308 | 456.704308 |
| Repository total (ms) | 1421.597769 | 851.244616 |
| App coded-JPEG preservation check | true | true |

Portrait encoded width/height are swapped relative to the landscape requested
size while preserving the real pixel count. MediaStore reports orientation0 and
`is_pending=0` for both rows in **Pictures/Precision Cam Lab/**, owned by
`com.precisioncam.app.lab`. Only Lab-owned metadata was queried; no full-gallery
scan or image-byte transfer occurred. Coded-JPEG/EXIF integrity values come from
the app's executed validation; an independent host JPEG-content audit was NOT RUN.

Each selected camera reported30 normal JPEG entries (largest3264×2448), an empty
slow/high-resolution list, no maximum-sensor JPEG map, and maximum-sensor capability
advertised=false. The catalog included square,4:3 and wide sizes; the complete list
is retained locally with each capture. This does not prove the sensor/OEM has no
other exclusive mode. **12.9MP is an exploration ceiling, not this phone's output.**

The enabled laboratory panel displayed:
`NO_CANDIDATE, STALE_GENERATION, NO_FILE_CAPTURE_ADAPTER, SESSION_UNVERIFIED,
UNQUALIFIED_RESOURCES, THERMAL`. Capture remained disabled. The STALE_GENERATION
wording has the diagnostic ambiguity recorded in E. No high-resolution session,
file-first camera acquisition,50/108/200MP capture or thermal qualification was run.

## C. Neural CPU Lab: genuine ARM64 execution

The independently installed CPU Lab initially disabled its controls and disclosed
that these are authored identity/blur controls. Explicit session opt-in and Run
were required. Runtime: **LiteRT2.3.0 CompiledModel, CPU only, one thread**, API36,
arm64-v8a. No camera frame, trained denoiser, GPU/NPU delegate, network delivery or
production PhotoPolicy recipe was involved.

Trusted1000-byte model hashes checked by the executed laboratory:

- Identity: `c2ae61af8b9081ea1707608e8cd4bbffbd733cab4183f8b2e57c6dfaa6597c7a`.
- Gaussian: `c6b5543e0841fe5ee10f06fa59b1ed6b9594e335ea22ffe7e642a231fd30ce23`.

| Physical execution | Status | Init (ms) | Native invokes (ms) | Total / cleanup (ms) | Reference / input change |
| --- | --- | --- | --- | --- | --- |
| Identity1 | PASS_CONTROL | 88.972923 | 2.129770 /.881385 /.756538 | 257.381539 /1.507000 | error0 /change0 |
| Gaussian1 | PASS_CONTROL | 15.142461 | .650769 /.395923 /.340231 | 35.179692 /.533230 | error0 /change.5 |
| Identity cancelled | CANCELLED(expected) | 18.061000 | none reported | 26.989538 /.557153 | no result promoted |
| Identity2 after cancellation | PASS_CONTROL | 13.908385 | .610231 /.425923 /.389923 | 29.406384 /.904077 | error0 /change0 |

Both completed controls used an authored37×35 RGB checkerboard/ramp fixture,
26,160 tensor I/O bytes and declared policy16,854,092 bytes. Gaussian's texture
qualification was **FAIL: blur destroys checker texture**, as expected. Its exact
reference match is a runtime PASS, not successful photographic enhancement.
`physical_qualification=false` remains truthful: these physical executions do not
qualify a photographic model, native memory peak or processing recipe.

Cancellation was exercised through accessible keyboard activation of Run then
Cancel, yielding the actual controlled CANCELLED result. A subsequent execution
passed. This verifies cooperative checkpoint cancellation, not forcibly aborting
a native invocation. Activity recreation cleared opt-in and disabled controls
again. Owned temporary `cpu-control-*` model files remaining in Lab cache:0.
No normal-application data was accessed for cleanup.

| Execution | Managed before → after (bytes) | Native allocated before → after (bytes) |
| --- | --- | --- |
| Identity1 | 2,634,512 →3,101,456 | 15,165,568 →15,283,696 |
| Gaussian1 | 3,592,976 →3,928,848 | 15,871,696 →15,826,944 |
| Cancelled | 4,158,224 →4,330,256 | 15,948,048 →16,255,728 |
| Identity2 | 4,428,560 →4,805,392 | 16,551,552 →16,514,272 |

These are process snapshots with allocation/GC/runtime effects, not peak memory,
leak-freedom, the16MiB reserve measured in hardware, or full-image32MiB qualification.
Separate app-specific meminfo snapshots were Camera Lab PSS124,165KiB /RSS150,253KiB
and CPU Lab PSS38,938KiB /RSS69,600KiB; sampling context differs from the table.

Historical Windows/WHPX API29 x86_64 results at the same source recorded identity
init369.020321/total708.414827ms and Gaussian334.646911/678.807488ms, both error0.
Those are **historical emulator evidence**, not rerun here. The physical Gaussian
fixture37×35 differs from the emulator's41×33; load, ABI, startup state and timing
context differ. No speedup ratio or device-performance comparison is valid.
See [registered emulator observations](evidence/p112-android-api29.json).

Missing/corrupt runtime/model, unsupported API/ABI, oversized tensors and deadline
failure paths were NOT fault-injected on this phone. Their existing contract/native
emulator results remain historical. API24 runtime execution, other physical ABIs,
GPU/NPU and trained photographic enhancement remain NOT RUN / NOT IMPLEMENTED.

## D. Photographic quality: what this session establishes

Two genuine approximately7.99MP JPEGs were captured and published without an app-
reported change to the coded JPEG. Sensor exposure/ISO were matched exactly to the
capture and preserved in EXIF. Rear focus capability reported VARIABLE, advertised
minimum-focus distance12.5diopters; front reported FIXED/0.0diopters. These metadata
values do not independently measure subject distance or sharpness.

Observed rear feedback was **“Autofocus reported success — sharpness not measured”**.
Front AF INACTIVE is consistent with its reported fixed-focus lens; it does not
prove a failed photograph. No “Focus confirmed means sharp” inference is made.

Rear exposure was approximately1/16.67s at ISO3055, a setting that can be vulnerable
to motion/noise in an uncontrolled scene. Front exposure was approximately1/49.99s
at ISO267 under different conditions. Actual blur, fine detail, noise, colour,
text fidelity and comparative image quality were **NOT assessed** from extracted
photographs. The partly occluded front preview further limits quality conclusions.
No matched native-camera benchmark, PSNR/SSIM ground truth or superiority claim.
The owner confirmed opening/orientation of the last test photo; this does not
establish orientation for every camera/physical rotation or quality of both photos.

## E. UI/UX, regression and unresolved observations

| Finding | Status / priority | Evidence and consequence |
| --- | --- | --- |
| CPU Lab system-bar insets | OPEN / MEDIUM | Physical API36 result text starts beneath the status bar in the inspected CPU-only test screenshot. Native lab Activity needs inset handling in a later implementation assignment. |
| CPU cancellation discoverability | OPEN / MEDIUM | Long JSON can push Cancel below the visible fold; scrolling/keyboard access worked. Pin a usable cancellation action without affecting worker cleanup. |
| No-candidate diagnostic labelled stale | OPEN / LOW | `HighResolutionPolicy.assess` tests `candidate?.generation != current`; null candidate therefore adds STALE_GENERATION. Do not interpret this as observed cross-generation evidence leakage. Improve wording/condition and tests later; admission remains conservative. |
| Intermittent black/empty ADB captures | UNRESOLVED / MEDIUM | Several idle/transition attempts were inconclusive; the phone's30s timeout and later wake/recreation are known, but no exact sleep-vs-render-vs-camera correlation proves a cause. Other snapshots show preview without all controls. Do not assign blame to HAL, emulator or app without reproduction. |
| Landscape validation depth | NOT RUN / MEDIUM | Forced-rotation geometry/recreation passed; physical hand rotation, new landscape photo and full visual acceptance remain pending. |
| High-resolution and enhancement readiness | BLOCKED / HIGH | Missing acquisition adapter, qualified session/resources/thermal costs and photographic model. Their UI stays disabled/outside Natural capture. |

Observed portrait touch targets included84×84px actions and a133×133px shutter;
landscape equivalents remained reachable in the hierarchy. This is not a complete
accessibility audit. Portrait viewfinder is4:3 with deliberate letterboxing;
landscape places capture/review/switch on the right. No decorative redesign,
source fix or camera-rebinding optimization was made in this validation assignment.

The existing normal application **`com.precisioncam.app`** opened with
`Ready · Natural JPEG`, rear-camera and live-preview accessibility nodes, Review
and capture controls. Android Activity cold `TotalTime`1985ms /`WaitTime`2142ms;
the helper's3765.083ms wall sample also includes its deliberate1s observation wait,
so it is not comparable to the Camera Lab startup command measurement.
Normal-preview pixel inspection was not captured to avoid unrelated/private content;
its UI readiness is verified, but fresh visual liveness acceptance is **NOT RUN**.

Normal version remained **0.1.0-p1-dev/code2**, min23/target37. First install and last
update remained19October2026 23:44:46 on the device clock. Installed APK SHA-256
before/after regression remained
`51c24760a3de2660710d076d7e0cb5cb237c549bfb56006953d5c604d26b6620`.
Normal-owned MediaStore row count remained **7**. No private JPEGs were opened,
read or extracted. This establishes installation/row-count preservation, not a
byte-for-byte audit of existing photos or proof of unchanged private recovery
journal contents. Private-retention/recovery-content verification is **NOT RUN**;
no fault injection or clearing of the normal application's state was performed.

Bounded crash-buffer queries scoped only to current camera/CPU/normal PIDs found
0 fatal-exception/native-abort markers. This does not prove no previous-process
crash occurred during the whole session. Device-wide logs, account data and raw
hardware identifiers were not exported. No screenshot of the external gallery
or normal app was taken. Consented neutral Lab/CPU screenshots remain local and
ignored; none is embedded in this report or uploaded.

## F. Evidence, remaining work and recommendation

Private local evidence is under the feature worktree's ignored
`.verification/p112-physical/`: exact APK manifests/checks, environment, capture
JSONs, preview/switch/zoom/contact observations, CPU execution/cancellation/cleanup,
Lab-owned MediaStore metadata, normal-app before/after invariants, hierarchy bounds,
crash-marker counts and owner review confirmation. These are not CI artifacts or
public downloads. Device-target files, raw local diagnostics and screenshots must
not be added to Git. Preflight/CI metadata saying physical_installation=not tested
is historical build metadata; the executed physical results are recorded here.

Representative executed commands used explicit targeting (placeholder below hides
the private serial):

```text
adb devices -l
adb -s <selected-phone> shell getprop <allowlisted-model/API/ABI-property>
apksigner verify --verbose --print-certs --min-sdk-version 23 <verified-lab.apk>
adb -s <selected-phone> install <verified-lab.apk>
adb -s <selected-phone> shell am start -W -n com.precisioncam.app.lab/com.precisioncam.app.MainActivity
adb -s <selected-phone> exec-out uiautomator dump /dev/tty
adb -s <selected-phone> exec-out screencap -p
adb -s <selected-phone> shell wm user-rotation lock 1
adb -s <selected-phone> shell wm user-rotation lock 0
adb -s <selected-phone> shell content query <Lab-owner-restricted projection/filter>
adb -s <selected-phone> shell dumpsys meminfo <laboratory-package>
adb -s <selected-phone> logcat -b crash --pid <current-app-pid> -d -t 100
```

No APK was rebuilt, and Gradle/JVM/Python/Lint/emulator instrumentation/CI were
**NOT RUN afresh in this physical testing session**. The successful exact-source
CI artifact gates remain historical, linked from the
[experimental sprint report](P1_12_EXPERIMENTAL_SPRINT_REPORT.md).
The measurements above came from physical UI-driven runs and app diagnostics,
not a newly executed full Android instrumentation suite.

Next actions, in priority order:

1. Independent owner/ChatGPT review of this limited physical evidence. No critical
   data-loss defect was established in the tested paths, but open/unexecuted cases
   prevent broad acceptance or release readiness.
2. Reproduce the transient black/empty capture/idle behaviour with synchronized
   display-power, lifecycle, result-cadence and surface timestamps; separate it from
   accessibility/screenshot failures. Do not disable safety gates to mask it.
3. In a separately authorized implementation change, fix CPU Lab insets/persistent
   Cancel visibility and no-candidate blocker wording, with targeted regression tests.
4. Complete edge/front metering, physical landscape capture/orientation, controlled
   spaced captures, normal visual-liveness and privacy-preserving retained-state
   checks. Never use the owner's normal photos as disposable fixtures.
5. Execute the already prepared neutral-scene/native-camera quality protocol under
   matched lighting/framing; measure exposure/blur/detail rather than inferring
   sharpness from AF callbacks. Do not publish photos without separate approval.
6. Keep high-resolution acquisition, trained enhancement, GPU/NPU and production
   processing disabled until their independent session/resource/model/quality gates
   pass. API23–28 physical camera compatibility remains unverified; old API28 camera
   issues remain OPEN. Plan stable internal signing before updates to these CI labs.

Final Lab-only directory inventory contained0 entries in captures,0 in
capture-originals and2 journal entries; no image bytes or journal contents were
read. Together with the two committed MediaStore rows this is consistent with
completed publication/cleanup, not a simulated interrupted-save recovery test.
The four expected package identities/codes still coexisted, rotation was confirmed
restored to lock0, and the phone was left on Home to stop foreground camera use.

The laboratories remain installed separately; the normal installation and its data
were not replaced or cleared. No public APK, source, release or website download
was published. Final milestone acceptance and any future code/integration/release
work remain with the owner and independent reviewers.

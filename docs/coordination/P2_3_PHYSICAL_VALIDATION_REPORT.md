# P2.3 physical validation and stabilization

Recommendation: **READY_FOR_MORE_PHYSICAL_TESTING**. Natural Photo and FHD Video worked in this supervised session on one Infinix X6840. This is not production approval, universal Android compatibility, photographic superiority, or permission to integrate/release.

Session: 21 October 2026 23:08 through 22 October 2026 00:41 Africa/Maputo (UTC+2); final reporting followed on 22 October. Commands ran from the existing isolated engineering worktree on `p1/codex-camera-runtime`. No merge, reset, force-push, public release, or protected-branch change was performed.

## A. Device, executable provenance and installation safety

| Identity | Exact source / result |
| --- | --- |
| Reviewed starting HEAD | `4f4c19390792ff57d4b6e9ab3e5245ccf839b344` |
| Original authenticated CI bundle | source `1a2f4bff47bc9481afb4f0f9c7f1078ed0c678bb`; run `39638340073`; artifact `12365467983` |
| Camera APK actually installed and physically tested | source **`6ae8b646eb2433575690654b5382a8bd0d09519e`**, clean source at packaging; local `labP23` build |
| Denoiser APK actually installed and physically tested | original CI source **`1a2f4bff47bc9481afb4f0f9c7f1078ed0c678bb`**, unchanged authenticated CI bytes |
| Subsequent CI tooling revision | **`6fe16bb818157b3ea94cace764af466d61906a08`**; only failure-location sanitizer and its Python tests changed; not installed as a new phone APK |
| Documentation revision | Resolve with `git log -1 --format=%H -- docs/coordination/P2_3_PHYSICAL_VALIDATION_REPORT.md`. A later report commit does not relabel either tested APK. |

The physical target was explicitly selected: INFINIX Infinix X6840, Android 16 / API 36, ARM64 only. Reports omit its serial, persistent identifiers and raw build fingerprint. SDK Build Tools 36.0.0, ADB 37.0.1, scrcpy 3.3.4, Java 25.0.1 and Python were found. GitHub CLI was unavailable; authenticated GitHub REST using the existing credential manager retrieved private artifacts without printing credentials. Native Windows UI automation initialization failed; scrcpy mirrored the test app and scoped ADB input/UIAutomator/screencap supplied the physical interaction/evidence. No authentication screen was automated.

### Mandatory preflight and owner decisions

`tools/apk_install_preflight.py` was executed in its explicit authorized-device read-only mode. The original Camera Lab and CPU Control Lab CI candidates were **BLOCKED — SIGNING_MISMATCH_OWNER_DECISION_REQUIRED**. Higher version codes did not override the certificate checks.

| Package / candidate | Version and code | APK SHA-256 | Certificate SHA-256 | Decision |
| --- | --- | --- | --- | --- |
| Original CI `com.precisioncam.app.lab` | `0.2.3-p2-lab-dev` / 8 | `79c76c1952de0b6c18fb935cee3973e52888e143e5eecd5b88c0e871cf00dc6c` | `35e527ba0d5b10e97665692d38b3dc39890b9dc14b8a403e41a3dd2e85606ffd` | **BLOCKED**, not installed |
| Original CI `com.precisioncam.neurallab` | `0.2.1-cpu-lab-dev` / 2 | `915a0b0bf03e42fcb5269113ef6277a989179cb22c00cbe1797d107fbbd0e4d9` | same CI certificate above | **BLOCKED**, not installed |
| New local `com.precisioncam.app.lab.p23` | `0.2.3-p2-lab-p23-dev` / 8 | **`bcff02b8db6c56e2db39615208fda9639af880bfdd3c2b7849bfbfbb11aaf659`** | **`80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04`** | **PASS**, new absent identity, approved exact APK after preflight |
| Original CI `com.precisioncam.denoiselab` | `0.2.3-denoise-lab-dev` / 1 | **`f6158f6c79f0677b1db6f441552e5e6aa84a5d534e94a9d21e15b87097a75a53`** | **`35e527ba0d5b10e97665692d38b3dc39890b9dc14b8a403e41a3dd2e85606ffd`** | **PASS**, absent identity, separately approved exact APK |

The old Lab remains `0.1.12-p1-lab-dev` / code 5 and old CPU Lab remains `0.1.12-cpu-lab-dev` / code 1, both certificate `0fc0c53de3af1804e94cb36d3fc242e6ed1d82cb11fc0a7e18f531c7237325c2`. Final executable hashes/certificates matched initial inspection. The old Lab had five **journal files**, unchanged at final inspection; their contents were not opened. This is not proof of five retained photographs. Their recovery/publication status remains **UNKNOWN**.

The normal `com.precisioncam.app` executable stayed unchanged (`0.1.0-p1-dev` / code 2; exact hash in installation evidence). It was not launched, replaced or cleared. No existing application was uninstalled, no data was cleared, and no signing key was generated. The new package has independent private storage/provider identity and the dedicated `Precision Cam P2.3 Lab` photo/video album. No old retained media was migrated or scanned.

All four authenticated candidates passed the relevant manifest, hash, v1/v2 signature, ABI/payload and 16 KiB alignment checks (three original CI packages plus the local coexistence APK). Camera minSdk stays 23; the separate inference labs require 24. No neural runtime/model is present in the Camera APK. Build-time metadata saying `physical_installation: not tested` is preserved as build-time evidence; this report records the later approved installation separately.

Private installed Camera artifact: `.verification/p23-physical/candidate/precision-cam-0.2.3-p2-lab-p23-dev-vc8-6ae8b646eb2433575690654b5382a8bd0d09519e-labP23.apk`. CI-produced APKs can have different ephemeral signing certificates; none is interchangeable with this local installed APK without another preflight and explicit approval.

## B. Natural Photo

The owner approved neutral rear/front scenes, capture and analysis of these test files, and private test-screen screenshots. Camera permission was granted manually on Android. A front scene that still contained a person was not photographed; testing resumed after the owner confirmed it had been repositioned. No private Gallery browsing was performed.

| Test | Result | Actual evidence / limit |
| --- | --- | --- |
| PHOTO-01 rear | **PASS** | Five consecutive unique, complete, published JPEGs; host Pillow full RGB decode; real latest-photo thumbnail |
| PHOTO-02 front | **PASS** | One complete published JPEG after neutral-scene confirmation; full decode; fixed-focus camera |
| PHOTO-03 focus/EV | **PASS**, bounded observation | Center/edge reticles and rear `Autofocus reported success · sharpness not measured`; front `Metering request completed`; +0.4 EV applied/reset. No measured subject-sharpness or photometric-accuracy claim |
| PHOTO-04 zoom | **PASS**, slider | Actual ratio 2.0593562 displayed as 2.1x; preview stayed live, reset to 1x. Current-APK two-finger pinch **NOT RUN**; historical pinch results are not substituted |
| PHOTO-05 series / recovery | **PASS** | Five rear photos without observed duplicate/missing records; seventh total photo after Video/lifecycle/cancellation also published and decoded |
| Review/orientation | **PASS — OWNER CONFIRMED** | Owner opened the last neutral photo through Review and confirmed correct orientation |
| Native camera quality comparison | **NOT RUN** | No controlled matched native-app benchmark or photographic superiority claim |

All seven files are **2448 × 3264 = 7,990,272 actual pixels**, EXIF orientation 1, no GPS IFD. The cameras advertised/requested/negotiated 3264 × 2448; acquired and saved JPEGs are portrait 2448 × 3264. This is recorded independently, not treated as upscaling or a 12.9 MP capture. Rear files were 1,607,605–1,742,917 bytes; front 1,785,443 bytes. The requested JPEG quality is 95, which is not a universal vendor compression-quality measurement.

The neutral front preview placed the test cup on the left; the saved unmirrored JPEG places it on the right. The observed mirroring difference is expected and orientation remained valid. Exact optical field-of-view equivalence was not calibrated.

### Actual application timings and metadata

| Measurement | Rear 05 | Front 01 |
| --- | ---: | ---: |
| Shutter → ImageCapture callback | 520.595 ms | 523.087 ms |
| Shutter → storage result | 1173.757 ms | 1471.289 ms |
| JPEG byte copy | 3.081 ms | 3.107 ms |
| Private write | 23.702 ms | 34.157 ms |
| Render validation | 203.033 ms | 227.166 ms |
| Publication stage | 405.062 ms | 673.553 ms |
| Repository total | 636.416 ms | 938.195 ms |
| Sensor exposure / EXIF exposure | 40,001,000 ns / 0.040001 s | 30,005,000 ns / 0.030005 s |
| Sensor ISO / EXIF ISO | 1552 / 1552 | 700 / 700 |
| Matched AF / AE | PASSIVE_FOCUSED / CONVERGED | INACTIVE / CONVERGED |

Capture-result association reported an exact sensor-timestamp **and generation** match. Shutter-to-exposure stays null because the clock relationship is not qualified; callback latency is not exposure latency. About 40 ms exposure in this indoor scene can permit motion blur; blur causation and fine-detail performance were not established by a controlled benchmark.

The app's `encoded_jpeg_preserved` integrity guard passed. Saved pixels decoded correctly and exposure/orientation metadata agreed with matched results. An independent retained-original versus published-byte comparison is **NOT RUN**: successful ordinary publication removes its private working copies by design. Do not turn the guard result into a claim that the host independently compared the original sensor JPEG byte-for-byte.

## C. Video

CameraX advertised FHD, HD and SD; the balanced policy selected FHD. Actual encoded output, rather than that label, establishes the following results. No fixed FPS, 4K, stabilization, optical lens or audio-meter capability is claimed.

| Clip | Actual output | Publication / result |
| --- | --- | --- |
| video-01 | H.264 1920×1080; 41.240 s; 102,044,806 bytes; **no audio track** | **PASS** pause/resume, stop, valid finalization, publication and full host decode |
| video-02 | H.264 1920×1080; video 9.086 s; 23,566,500 bytes; AAC LC 48 kHz mono, audio 9.091 s | **PASS**, separately authorized microphone/test sound; full video/audio decode; owner confirmed image/sound and no obvious desynchronization |
| video-03 | H.264 1920×1080; 94.139 s; 232,647,585 bytes; no audio | Valid and published. Initial brief Home/return did **not establish background**; recording continued until manually stopped. This is not evidence of a lifecycle defect or a deliberate thermal-stress qualification |
| video-04 | H.264 1920×1080; 4.357 s; 11,222,742 bytes; no audio | **PASS recovery** after confirmed background: `LIFECYCLE_INTERRUPTED`, valid private MP4 retained, **not published** |
| video-05 | No valid MP4 created | **PASS cancellation**: Record/Stop command gap 213.734 ms, one cancelled journal entry, idle restored, no publication or extra Stop required. The STARTING phase itself was not directly observed |

All four actual MP4s fully decoded on the Windows host with the pre-existing FFmpeg `20.5.0-f2bcd19d3f`; no decode error markers were reported. Android metadata gives rotation 90°; FFmpeg represents the display matrix as −90° and renders 1080×1920. These are different conventions, not conflicting encoded dimensions.

MP4 `mdhd/stts` inspection found 1218 / 269 / 2787 / 129 video samples respectively. Mean encoded rates are approximately 29.534 / 29.605 / 29.605 / 29.605 samples/s. Typical decode intervals are 33.778 ms. The pause/resume clip includes a 132.456 ms interval; attribution requires timestamp analysis around pause/resume. These observations do not guarantee 30 displayed FPS or qualify motion quality. Audio/video duration similarity and owner playback feedback are not quantitative audiovisual synchronization measurement; a registered timing fixture is **NOT RUN**.

For video-01 the app measured request→native Start **291.754 ms**, Stop→native Finalize **198.737 ms**, Finalize→storage result **3501.001 ms**. This last delay deserves profiling; the UI correctly said the clip was not yet saved while finalization/publication was pending.

During recording, the Photo attempt left recording active; the still shutter and camera switch were absent, Gallery disabled, and photo count unchanged. Pause/resume state and timer were visible. After a second background test verified the app was not resumed in five observations, return showed a stopped recorder and retained-media error, with no false Saved message. Video could be reopened after Photo, and a real post-Video photo succeeded.

Mic permission was approved manually; actual audio track/decode and owner audibility supplied stronger evidence than the UI's truthful `Audio requested` label. The mic option was switched off afterwards. Storage filling, thermal escalation, camera disconnect, physical rotation during recording, and mid-recording microphone revocation were **NOT RUN**. No destructive stress or sensitive-permission manipulation was attempted.

## D. Physical UI and design comparison

Compared the installed Compose UI with Antigravity design/handoff/gate at **`ffb64e6f1eae4d339e3c2b519fe83b0b2a24c8a1`**, read through Git without merging or editing its files. The private test-screen evidence contains portrait/landscape Photo, Video, recording, pause, recovery, sheets, and 200% text. Images stay ignored and private; only dimensions/hashes and findings are committed.

Observed: compact capsule, dominant FIT_CENTER viewfinder, actual photo thumbnail, accessible camera/gallery/shutter controls, real REC/timer/pause/resume/finalization states, and all 13 catalog entries. Only Photo/Video execute. Portrait and forced-display landscape preserved essential actions and safe-region spacing. Close stayed visible and clickable after partially scrolling both sheets. At density 1.75, the shutter was 140px (80dp); observed icon, switch and quality-chip **clickable parent** bounds were 84px (48dp). The smaller switch track/text bounds alone were not treated as target failures.

200% text retained essential controls in both layouts; the P2.3 LAB badge wraps tightly against its capsule border. Further low-severity discrepancies: active Photo/Video library cards say `Session required`; Video Gallery is a generic icon rather than a real thumbnail; `EXPLICIT` selection reason leaks into settings; zoom semantics contain an unnecessarily long float. These are handed to Antigravity, not silently redesigned during validation. See the separate UX handoff for source locations and acceptance criteria.

**NOT RUN:** owner-led TalkBack/focus-order/announcement testing, calibrated contrast measurement, physical one-handed reach/posture, current-APK pinch, actual sensor posture transitions. Forced display rotation is not a substitute for recording through physical rotation. The original rotation settings and font scale were restored and verified. No Gallery, lock-screen or notification-content screenshot is included in Git. Two unintended local captures were discarded and not used as evidence; no phone photograph was deleted.

## E. Advanced per-camera inventory

| Advertised characteristic | Rear / local camera 0 | Front / local camera 1 |
| --- | --- | --- |
| Hardware level | FULL | LIMITED |
| ISO range | 100–16000 | 100–2400 |
| Exposure range | 100,000–6,000,000,000 ns | 100,000–200,000,000 ns |
| Max frame duration | 6,000,000,000 ns | 200,000,000 ns |
| Focus limit | 12.5 diopters; uncalibrated | 0 diopters; fixed |
| Zoom ratio range | 1–10 | 1–4 |
| RAW | Advertised; one RAW_SENSOR size | Advertised; one RAW_SENSOR size |
| Largest advertised ordinary JPEG | 3264×2448 | 3264×2448 |
| CameraX extension runtime queries | BOKEH/NIGHT/HDR **UNSUPPORTED** | BOKEH/NIGHT/HDR **UNSUPPORTED** |

Actual Android queries also report AE OFF/manual request keys and AWB presets/AE-AWB locks. No manual request, RAW/DNG adapter, extension session, or high-resolution capture was activated. Advertising does not qualify a supported stream combination or successful control application. Slow high-resolution JPEG lists were empty; maximum-resolution map unavailable and maximum-sensor capability not advertised. No >12.9 MP route or sensor-marketing inference was enabled.

## F. Isolated neural laboratories

CPU identity/Gaussian **physical execution is BLOCKED** by its installed-certificate mismatch. The old CPU Lab was preserved. New CI emulator results are reported separately below and do not fill this physical gap.

The approved Denoiser CI APK executed on physical ARM64, LiteRT 2.3.0 CompiledModel **CPU only, one thread**. Model SHA-256 `59bc280342afd08357282232784d135c29a4ec64cd61b5172921e4d3d881d9fd`; reference SHA-256 `710804c0a2c6beb965bf74ba5e7a990f3b5085744cd434967cef71eb063ad9da`. Model is the existing trained grayscale sigma25 DnCNN, not an RGB camera enhancement. It uses only the authored registered synthetic 256×256 chart, no Gallery input and no camera/network permissions.

| Physical result | Observed value |
| --- | ---: |
| Integrity/reference/chart result | **PASS_REFERENCE** |
| Initialization | 111.718 ms |
| CPU inference | **5260.472 ms** |
| Total | 5641.509 ms |
| Maximum reference error | 1.4305115e−6 |
| Ground-truth input/output PSNR | 20.233607 / 30.107945 dB |
| Texture contrast ratio | 0.888428 (about 11.16% contrast loss on this chart) |
| Flat patch mean shift | 0.000439139 |
| Tensor I/O | 524,288 bytes |
| Native before / after inference / cleanup | 15,003,312 / 131,544,704 / 14,697,056 bytes |
| Managed before / after | 2,614,032 / 5,673,744 bytes |
| Separate cooperative cancellation run | **CANCELLED**, total 5389.867 ms; native cleanup 15,077,264 bytes |

These are process snapshots, not measured peak/mapped memory, energy or thermal qualification. Cancellation is cooperative around a CPU invocation, not immediate kernel preemption. The first successful UI JSON was observed live and checked against the private result screenshot; an earlier collection made while Running was not used as successful output. Reference values are preserved with that provenance in the sanitized JSON.

Fresh API29 CI emulator DnCNN inference was 2928.399 ms with max error 1.5497208e−6 and the same chart gates. Numerical agreement supports reference correctness across the observed backends; different devices/builds/conditions prohibit a performance-improvement claim. Neither chart PSNR nor initialized/executed inference establishes real photographic benefit. Production camera pipeline and enhanced profiles remain disabled.

## G. Reliability and performance limits

Initial/final snapshots: available RAM 757,752 / 622,584 KiB; free data storage 20,973,260 / 20,525,168 KiB; battery 24% / 25% while charging, battery temperature 34.0°C both times. Thermal HAL was ready with observed overall status 0 and no override. These snapshots do **not** prove sustained safety or isolate app battery consumption.

Rear pre-shutter 240-interval window: UI callbacks median 16.518 ms, p95 17.088 ms; camera-result median/p95 40.196 ms. The independent Video diagnostic window had UI p95 21.160 ms and maximum 473.126 ms while sensor-result median/p95 remained 33.774 ms. These proxies are not displayed FPS or a main-thread trace. Tail stalls and 3.5s publication warrant measurement before optimization. No comparable before/after run was registered.

Initial Camera `am start -W` cold-launch result was 3759 ms (wait 3777 ms), ending at the permission page: it is **not** time-to-live-preview. Exact camera-switch and permission-free startup timing are **NOT RUN**; functional switching/live scenes were observed. Bounded app-UID log/exit-info inspection found zero fatal-exception markers, crash or ANR exit records; buffers can evict messages, so this is not a universal absence-of-crashes claim. The historical Windows emulator System UI/camera-service failure remains **OPEN**, not attributed to the phone app or declared fixed.

Final new-package state: seven complete published photo journals; five video journals containing three published clips, one valid private interrupted MP4, and one cancelled entry with no valid MP4. The retained MP4 is deliberately left intact. All owner applications and test media remain installed/preserved. Only the verified session-owned scrcpy process was stopped; ADB and unrelated processes were left alone.

## H. Corrections, fresh checks and CI

### Source changes

1. **`6ae8b646eb2433575690654b5382a8bd0d09519e`**: owner-approved `labP23` identity/label/version, independent album and provider/private isolation, exact experimental package gates, preflight allowlist and policy tests, native variant regression, root checks and private CI build/artifact coverage. The old suffix-based video album classification would misclassify `.lab.p23`; changed to the explicit build flag/album before installation. This was an inspected integration hazard, not a claimed physical data-loss incident.
2. **`6fe16bb818157b3ea94cace764af466d61906a08`**: CI failure summaries can retain an allowlisted project class/method/source line while excluding assertion messages, raw stacks, paths, IDs and UI text; two privacy regression tests. No camera, Recorder, Compose or media-state logic changed in this commit.
3. This report, stabilization backlog, UX handoff and seven sanitized evidence files document the completed session. No speculative Photo/Video fix or safety relaxation was made to hide an unlocalized CI failure.

Complete implementation file changes: `.github/workflows/p0-verification.yml`, `app/build.gradle.kts`, `app/src/labP23/res/values/strings.xml`, `app/src/androidTest/kotlin/com/precisioncam/app/LabFileFirstTest.kt`, both media repositories, root `build.gradle.kts`, `docs/coordination/LAB_INSTALL_PREFLIGHT.md`, `tools/apk_bundle.py`, `tools/apk_install_preflight.py`, `tools/test_apk_bundle.py`, `tools/test_install_preflight.py`, `tools/run_android_laboratories.py`, `tools/test_laboratory_harness.py`.

### Executed validation

```powershell
# JAVA_HOME points to the installed JDK 25.0.1; Android SDK is explicitly configured.
.\gradlew.bat verifyFoundationConfiguration verifyExperimentalIsolation :core:contracts:cleanTest :core:contracts:test :app:assembleDebug :app:assembleLab :app:assembleLabP23 :app:lintDebug :app:lintLab :app:lintLabP23 :app:assembleLabP23AndroidTest -PcameraTestBuildType=labP23 --no-daemon --console=plain --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx768m -XX:MaxMetaspaceSize=768m' '-Pkotlin.compiler.execution.strategy=in-process'
python -m unittest discover -s tools -p "test_*.py"
git diff --check
```

| Check | Result / exact scope |
| --- | --- |
| Local configuration/isolation, debug/Lab/labP23 compilation | **PASS**, source 6ae8b64, 7m38s, 177 tasks / 84 executed / 93 up-to-date; not all tasks claimed fresh |
| JVM contracts | **PASS 197**, 20 reports, zero failures/errors/skips; `cleanTest` forced fresh execution |
| Python policies | **PASS 46** at 6ae8b64; **PASS 48** after sanitizer regression additions at 6fe16bb |
| Android Lint debug/Lab/labP23 | **PASS**, zero issues in all three reports |
| First local build attempt | **FAIL**, host Metaspace at 384 MiB in `lintAnalyzeLabP23`; preserved failure, rerun with 768 MiB passed. No camera constraint weakened |
| labP23 native test APK | Compilation **PASS**; test-APK execution **NOT RUN** on phone. Physical session used approved manual UI/tests, not emulator harness installs/revocations |
| APK manifests/signing/alignment/payload/preflight | **PASS** verification; old Lab/CPU update decisions remain **BLOCKED** |
| actionlint / diff whitespace | **PASS** |
| First source-6ae CI foundation [39678314683](https://github.com/chronic-int/precision-cam/actions/runs/39678314683) | **PASS** |
| First source-6ae laboratory [39678314715](https://github.com/chronic-int/precision-cam/actions/runs/39678314715) | **FAIL**: Camera 26 pass / 1 failure / 1 not run; CPU 5 pass; denoiser step not run after failure |
| Source-6fe CI foundation [39682702725](https://github.com/chronic-int/precision-cam/actions/runs/39682702725) | **PASS**, contracts, policy, Android build/Lint and private artifacts |
| Source-6fe laboratory [39682702650](https://github.com/chronic-int/precision-cam/actions/runs/39682702650) | **PASS**: Camera **27 pass / 1 not run**, CPU **5 pass**, trained denoiser **3 pass**, API29 virtual camera |
| Physical legacy Android 6–9 | **NOT RUN / UNVERIFIED**; API29 skipped the legacy-only publication test, not a legacy PASS |

Physical command forms used `adb -s <authorized-device>` consistently, with the serial held only in ignored private context. Read-only preflight used `python tools/apk_install_preflight.py --candidate <exact-apk> --serial <authorized-device> --authorized-device-read --sdk <sdk> --output <private-report>`; the new identity added `--expected-package com.precisioncam.app.lab.p23`. Installs were fresh absent-package installs only after owner approval. Runtime permissions were approved on the phone, never via `pm grant`. UI tests used scoped input/UIAutomator and private screenshots, not the disposable-emulator test runner. Host full decoding used `ffmpeg -hide_banner -nostdin -i <authorized-test.mp4> -map 0:v:0 -map 0:a? -f null NUL`; Pillow `Image.open(...).load()` decoded each authorized JPEG. MP4 `mdhd/stts` tables supplied encoded sample timing. These commands did not alter phone originals or MediaStore rows.

The failed `ObsidianUiTest.carouselCapsuleRecordingAndSheetsStayTruthfulInBothOrientations` passed on follow-up with unchanged Android code. Its original cause is **STILL OPEN**; a subsequent pass does not identify or fix it. New sanitizer diagnostics prepare the next failure without exporting sensitive logs. The successful CI camera suite took 489,682 ms under its existing 600s suite deadline; no readiness or resource safety gates were weakened.

Authenticated follow-up evidence artifact: [12386840225](https://github.com/chronic-int/precision-cam/actions/runs/39682702650/artifacts/12386840225), ZIP SHA-256 `77355286b7ce9a8a757af9422315105a75f020051e8c5b466059b6ca5b6b6aa5`. Private APK artifact `12386810211` is bound to **6fe16bb**, not to the installed local APK. Foundation labP23 artifact `12385028259` is also **6fe16bb** and not installed. The workflows gate uploads on the private source repository, do not deploy Pages or create Releases, and preserve public-distribution approval gates. Documentation-only commits are excluded by existing workflow path filters; these CI results belong to their recorded source, not a later unexecuted documentation SHA.

## I. Handoff and remaining decisions

See [stabilization backlog](P2_3_STABILIZATION_BACKLOG.md) and [physical UX handoff](P2_3_ANTIGRAVITY_PHYSICAL_UX_HANDOFF.md). Sanitized numerical evidence: [installation](evidence/p23-physical/installation.json), [device/capabilities](evidence/p23-physical/device-and-capabilities.json), [Photo](evidence/p23-physical/photo-observations.json), [Video](evidence/p23-physical/video-observations.json), [neural](evidence/p23-physical/neural-observations.json), [UI](evidence/p23-physical/ui-observations.json), [build/CI](evidence/p23-physical/ci-and-build.json). Private images/media/raw working data remain outside Git; image inventory hashes allow a supervised local review without publishing pixels.

Next: independent owner/ChatGPT review, then a scoped physical session for remaining gestures, front Video, rotation during recording, TalkBack, controlled quality comparison and permissions/lifecycle cases. Owner must decide a durable internal signing strategy or another approved separate identity before current CPU Control Lab physical installation. Any new APK requires exact identity/hash/certificate preflight and installation approval. No deletion of old applications or recovery data is proposed. Production photographic processing, advanced capture modes and release acceptance remain unqualified.

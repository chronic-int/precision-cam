# P2 private physical-test candidate

21 October 2026. Branch **`p1/codex-camera-runtime`**.
Exact tested executable source: **`1a2f4bff47bc9481afb4f0f9c7f1078ed0c678bb`**.
The later evidence/documentation commit does not rebuild or relabel these APKs;
obtain its SHA with `git log -1 --format=%H -- docs/coordination/P2_PHYSICAL_TEST_CANDIDATE.md`.

**Engineering candidate built for independent private review. Local test-environment findings remain open; alpha readiness, physical installation and P2 acceptance are not approved by this report.** No owner phone was accessed in
this sprint. New physical-session authorization and installation preflight are
required before any device action.

## Build identities and exact bytes

| App | Package / versionCode / minimum API | APK SHA-256 |
| --- | --- | --- |
| lab: 0.2.3-p2-lab-dev | `com.precisioncam.app.lab` / 8 / 23 | `25c8224bacd006f362e96269499db4c60dd660c018f8c2b7c3fe1b3cce410dcf` |
| neuralLab: 0.2.1-cpu-lab-dev | `com.precisioncam.neurallab` / 2 / 24 | `3c2d485cc34b23a93e2a2c5098285334a6382513320256cb276b5fbbad142510` |
| denoiseLab: 0.2.3-denoise-lab-dev | `com.precisioncam.denoiselab` / 1 / 24 | `2ae842777f02c5e8d41d16db755579f432790fda672fdc0c8c817f5656563a3b` |


Local development certificate SHA-256:

```text
80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04
```

All listed APKs passed manifest/payload policy, `apksigner` v1/v2 verification
and 16KiB alignment checks. Actual signing-warning counts are preserved in the
metadata: auxiliary META-INF/JAR entries generate warnings; they were not silently
removed, and the whole-APK v2 signature also verified. No claim of a warning-free
signing log or physical installation is made. CI debug keys are ephemeral and
different from the local development certificate; exact CI fingerprints are below.

CI APKs independently reverified after private download:

| App | Package / versionCode / minimum API | APK SHA-256 |
| --- | --- | --- |
| lab: 0.2.3-p2-lab-dev | `com.precisioncam.app.lab` / 8 / 23 | `79c76c1952de0b6c18fb935cee3973e52888e143e5eecd5b88c0e871cf00dc6c` |
| neuralLab: 0.2.1-cpu-lab-dev | `com.precisioncam.neurallab` / 2 / 24 | `915a0b0bf03e42fcb5269113ef6277a989179cb22c00cbe1797d107fbbd0e4d9` |
| denoiseLab: 0.2.3-denoise-lab-dev | `com.precisioncam.denoiselab` / 1 / 24 | `f6158f6c79f0677b1db6f441552e5e6aa84a5d534e94a9d21e15b87097a75a53` |

CI certificate SHA-256: `35e527ba0d5b10e97665692d38b3dc39890b9dc14b8a403e41a3dd2e85606ffd`. These are different bytes/signatures from the local development APKs.


Full package/version/minSdk/native-ABI/signature data and independent downloaded-
byte verification are in [build and APK evidence](evidence/p23/build-and-apk-verification.json).
The source/commit list is [source-changes.json](evidence/p23/source-changes.json).

## Private artifact location

Run **39638340073**, artifact **12365467983**:
`p23-lab-apks-1a2f4bff47bc9481afb4f0f9c7f1078ed0c678bb-39638340073-1`.

[Private artifact](https://github.com/chronic-int/precision-cam/actions/runs/39638340073/artifacts/12365467983). ZIP digest: `sha256:4c71c14880b95d86503136713c8424cf3724337e412a8811298e546a4d891826`.

Local bundles: `.verification/p23-1a2f4bf-camera/`, `.verification/p23-1a2f4bf-cpu/`, `.verification/p23-1a2f4bf-denoiser/`. Full filenames and exact metadata are in the evidence JSON. Source-bound screenshots are in the private evidence artifact, not the APK artifact.

Sign into GitHub with repository read access, confirm the run's exact `head_sha`
and successful gates, then download/extract the artifact ZIP. The `camera/`,
`cpu/` and `denoiser/` folders each contain APK, `SHA256SUMS` and
`build-metadata.json`. Install an APK only after the checks below, never the ZIP.
Artifact ZIP SHA-256 is distinct from the contained APK hashes. Artifacts expire
after 14 days; presence alone never substitutes for reading native results.

The Lab artifact gate requires complete native suites and passing build/Lint/
policy/signature checks. The preserved normal Debug workflow separately retains a
build-verified APK before its optional native suite; check that suite's outcome
before using that artifact. Repository privacy, default branch and protected heads
were verified. No public repository, Release, Pages deployment, telemetry, release
credential or public download was created.

## Installation blocker and preflight

**BLOCKED: the owner's currently installed Lab certificate and retained-media
status have not been observed in a new authorized session.** Historical P1.12/CI
signing evidence differs from the local key and later ephemeral CI keys. A higher
versionCode cannot repair a signing mismatch; the original private key or an
already-authorized valid signing lineage is needed for an in-place update.
Historical certificate evidence must not be described as a fresh phone read.

Use [LAB_INSTALL_PREFLIGHT.md](LAB_INSTALL_PREFLIGHT.md). The new
`tools/apk_install_preflight.py` only inspects: exact Lab package, Android minimum,
installed and candidate certificates, versionCode and counts in fixed private
media/journal directories. It never installs, uninstalls, clears data or copies a
photograph. UNKNOWN retention or incompatible identity blocks the update.

An offline comparison may use previously obtained APKs:

```powershell
python tools/apk_install_preflight.py --candidate '<Lab APK>' --installed-apk '<previously obtained installed base APK>' --retained-media-status UNKNOWN --output <private-preflight.json>
```

Only after a new owner-authorized session may an explicitly selected physical
target be inspected with `--serial <authorized-target> --authorized-device-read`.
That CLI flag does not itself grant permission. READY_FOR_OWNER_INSTALL is only a
compatibility result and performs no installation.

Do not uninstall the existing Lab, clear data, overwrite the normal app, migrate
private media or weaken Android signature checks. If the old key is unavailable,
the owner must approve a separate future installation/signing strategy that
preserves the existing Lab. No replacement or persistent key is invented here.
Each already-installed CPU-control or trained-Lab package also needs its own
certificate/version check before an update. The new preflight helper deliberately
accepts only the Camera Lab package; it does not qualify those other packages. A
new package name does not prove that package is absent on a phone. No phone package
inventory was read in this sprint.

Controlled `internalTesting` signing remains BLOCKED pending an approved key and
an explicitly allocated versionCode above 8. No production credential was generated.

## What the candidate does

- Real Natural CameraX JPEG and SDR Recorder Video, optional microphone permission,
  native pause/resume/stop, resource admission, lifecycle interruption and durable
  private recovery/publication.
- Obsidian Optics 2 capsule, real primary navigation, 13-mode information library,
  compact capture controls, true thumbnail, settings, metering/EV/zoom alternatives
  and responsive portrait/landscape layouts.
- Per-camera OEM and professional capability discovery, with advertising separated
  from operational evidence. No fake Portrait/Night/Pro/RAW controls.
- Separately installable identity/Gaussian CPU controls and trained DnCNN chart
  experiment; both remain outside the camera APK and require explicit entry.

Not implemented: operational OEM extension capture, applied manual sensor controls,
RAW, Document, Time-lapse, remaining planned modes, full-size/color neural processing,
GPU/NPU and qualified high-resolution capture. All 13 modes remain in the master
roadmap; unresolved public-release assignment remains an owner decision.

## Test evidence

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

Exact-source CI: [private laboratories](https://github.com/chronic-int/precision-cam/actions/runs/39638340073) and [foundation + native/permission suite](https://github.com/chronic-int/precision-cam/actions/runs/39638347185). Both completed successfully. [ci-status.json](evidence/p23/ci-status.json) records exact jobs/artifacts. The superseded automatic foundation run is cancelled, not counted as PASS.

Full [Compose/hardening report](P2_2_COMPOSE_IMPLEMENTATION_REPORT.md),
[advanced-mode report](P2_3_ADVANCED_MODES_REPORT.md),
[current CI native evidence](evidence/p23/ci-android-laboratories.json),
[current CI denoiser evidence](evidence/p23/ci-denoiser.json) and
[measurements](evidence/p23/measurements.json) distinguish observations from
qualification. Screenshots show only the consented CI virtual scene. Final-source local Android/manual checks are NOT RUN; earlier source-labelled local FAIL/BLOCKED outcomes remain visible in the reports.
Earlier physical Photo results are historical; they do not validate this build.

## Priorities for a later authorized physical session

1. Read-only installation preflight and retained-media status; stop on any blocker.
   Owner resolves signing before an installation. Preserve the currently installed
   normal app and Lab and their originals.
2. Photo preview/readiness, rear/front switch on a prepared neutral scene, shutter,
   saved dimensions, EXIF/orientation, exact JPEG payload preservation and Review.
3. Portrait/landscape and large text: all primary targets, shutter, settings Close
   after partial scrolling, focus/EV/zoom where actually available and TalkBack.
4. Short silent Video: Record → Pause → Resume → Stop → finalization → publication
   → Review. Record actual quality/dimensions/rotation/audio-track status and timings;
   do not infer FPS or stabilization from a profile name.
5. Explicit microphone opt-in/denial, repeated taps, Photo/Video re-entry and camera
   switching while idle. Check that capture/mode navigation remain disabled during
   recording and storage work.
6. Controlled rotation/background interruption: preview recovery, typed failure,
   private retained MP4 and explicit recovery. Do not treat Stop/Finalize alone as
   media publication, and do not delete an interrupted original.
7. Read OEM/Pro inventories as advertising only. Keep unsupported modes unavailable.
   Observe thermal/resource gates without inducing unsafe heat or filling storage.
8. Optional separate CPU Labs, only after device/API/memory admission: registered
   chart/reference correctness, latency, snapshots and cancellation. This does not
   enable AI photography or use private gallery photographs.

Use the existing controlled photographic comparison protocol later with the native
camera and equivalent non-private scenes. No quality superiority, universal Android
6–9 compatibility or flagship capability is claimed.

## Remaining risks and owner decisions

| Severity | Remaining item |
| --- | --- |
| BLOCKER for existing Lab update | New installed-certificate/retention preflight and an owner-approved compatible signing/install plan. |
| HIGH | Local Windows System UI ANR, obstructed UI tests and camera-service startup instability remain OPEN; independent fresh CI passed, but does not erase local failures. |
| HIGH | No physical validation of this UI/Photo/Video revision, real encoder sustainability, thermal limits, camera disconnect or mid-recording microphone revocation. Historical blank-preview root cause remains open. |
| HIGH | API 23–28 physical camera/Video support unverified; prior API 28 camera/HAL issue remains OPEN. minSdk23 compilation is not universal compatibility. |
| HIGH for neural promotion | Trained Lab is fixed-size grayscale/synthetic-reference only; native peak memory, real-noise/color behavior, tiled boundaries, energy and hard inference preemption are unqualified. |
| MEDIUM | OEM selectors/plans and Pro proposal bounds are foundations; no operational extension/manual adapter. Need supported hardware, applied-request evidence and independent review. |
| MEDIUM | CI and Windows host resource variability. Full suite has bounded orchestration and retained progress; application safety deadlines remain unchanged. |
| LOW / review | Actual TalkBack experience, device cutouts/navigation, EV/AF branches unavailable on emulator and visual preference require owner/device review. |

Owner decisions remain: new physical-session authorization; persistent internal
signing/key custody or a separately approved non-destructive installation path;
future color/noise data/model qualification; unresolved public 1.0 mode scope.
No merge into `integration/p0` or `main`, branch deletion or release promotion is
authorized or performed. Independent owner/ChatGPT review is the next gate.

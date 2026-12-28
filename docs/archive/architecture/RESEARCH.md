# Research and dependency verification

Retrieved 2026-10-19 (Africa/Johannesburg). Official documentation and artifact
metadata were accessible. These establish API/tooling facts, not device behavior.
All policies, numeric targets and architectural choices elsewhere are our proposed
engineering decisions, not guarantees made by the sources.

| ID | Official source | Verified fact / decision input |
| --- | --- | --- |
| R1 | [AGP 9.3 release notes](https://developer.android.com/build/releases/agp-9-3-0-release-notes) | API 37 support; Gradle 9.5.0 minimum; Build Tools 36.0.0; JDK 17 minimum. Patch notes expose later lint/R8 fixes |
| R2 | [Kotlin Gradle compatibility](https://kotlinlang.org/docs/gradle-configure-project.html) | KGP 2.4.20–2.4.21: Gradle 7.6.3–9.7.0 and AGP 8.5.2–9.3.1 fully supported range |
| R3 | [Gradle compatibility](https://docs.gradle.org/current/userguide/compatibility.html) | Build JVM compatibility must be separate from source target; local Java 25 runtime verified with Gradle --version |
| R4 | [Built-in Kotlin migration](https://developer.android.com/build/migrate-to-built-in-kotlin) and [AGP runtime KGP](https://developer.android.com/build/releases/agp-9-0-0-release-notes#runtime-dependency-on-the-kotlin-gradle-plugin) | AGP 9 uses built-in Kotlin; no kotlin-android plugin; higher KGP can be supplied on build classpath |
| R5 | [Compose compiler compatibility](https://developer.android.com/jetpack/androidx/releases/compose-kotlin) | Kotlin 2+ uses Compose compiler Gradle plugin; match its Kotlin version |
| R6 | [Compose BOM mapping](https://developer.android.com/develop/ui/compose/bom/bom-mapping) and [actual BOM POM](https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/2026.09.00/compose-bom-2026.09.00.pom) | Maven stable BOM 2026.09.00 maps UI/foundation 1.12.1, Material3 1.4.0; UI AAR requires API 37, AGP >=9.1.0 |
| R7 | [Activity release notes](https://developer.android.com/jetpack/androidx/releases/activity) and [Activity metadata](https://dl.google.com/dl/android/maven2/androidx/activity/activity-compose/maven-metadata.xml) | Stable 1.13.0 exists; activity AAR metadata requires compileSdk >=36 |
| R8 | [Android 17 SDK setup](https://developer.android.com/about/versions/17/setup-sdk) and [SDK package repository](https://dl.google.com/android/repository/repository2-3.xml) | Base API 37 tooling is available as platforms;android-37.0. SDK metadata is used to resolve exact packages; some documentation still refers to preview/codename packages |
| R9 | [CameraX releases](https://developer.android.com/jetpack/androidx/releases/camera) | Stable 1.6.2 released 2026-08-26; use stable APIs, not alpha example declarations |
| R10 | [CameraX architecture](https://developer.android.com/media/camera/camerax/architecture) | Use cases, lifecycle and Camera2-backed integration inform the default adapter |
| R11 | [CameraCharacteristics](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics) | Per-key capabilities, ranges, formats, physical/logical cameras and hardware-level evidence |
| R12 | [CameraDevice session/stream rules](https://developer.android.com/reference/android/hardware/camera2/CameraDevice) and [StreamConfigurationMap](https://developer.android.com/reference/android/hardware/camera2/params/StreamConfigurationMap) | Output support and simultaneous sessions are distinct; exact stream combinations and high-speed size/FPS need checks |
| R13 | [CameraX extensions](https://developer.android.com/media/camera/camerax/extensions-api) | Explicit warning: some devices lose extension support for CameraX <=1.5 starting 2026-11-01; 1.6+ continues support. Availability remains per device/camera/mode |
| R14 | [CameraX video architecture](https://developer.android.com/media/camera/camerax/video-capture) | Recorder/use-case separation and recording lifecycle inform the video boundary |
| R15 | [Request runtime permissions](https://developer.android.com/training/permissions/requesting) | Runtime grants, contextual rationale/denial and revocation are necessary behavior |
| R16 | [MediaStore](https://developer.android.com/training/data-storage/shared/media) | Own media on API 29+ does not require storage permission; pending publication and legacy storage differ |
| R17 | [Optional hardware features](https://developer.android.com/guide/topics/manifest/uses-feature-element) | uses-feature required=false prevents unintended hardware filtering; permission implications require review |
| R18 | [PowerManager](https://developer.android.com/reference/android/os/PowerManager) | Thermal status starts at API 29; headroom at API 30 may be unavailable/NaN and must be rate limited |
| R19 | [LiteRT Android guide](https://developers.google.com/edge/litert/android) | Current guide lists 2.3.0, API 23, CompiledModel acceleration and Interpreter compatibility. No model is evaluated here |
| R20 | [LiteRT inference](https://developers.google.com/edge/litert/inference) | CompiledModel unifies backend execution; supported operators vary by accelerator, requiring qualification |
| R21 | [LiteRT NPU acceleration](https://developers.google.com/edge/litert/next/npu) | NPU support is runtime/provider/device/model dependent; consult current distribution and compilation guidance before implementation |
| R22 | [AGP 9.4 release notes](https://developer.android.com/build/releases/agp-9-4-0-release-notes) and [AGP Maven metadata](https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/maven-metadata.xml) | Newer stable 9.4.1 exists; P0 deliberately selects the published Kotlin compatibility intersection rather than asserting latest means validated |
| R23 | [Android backup rules](https://developer.android.com/identity/data/autobackup) | allowBackup=false alone can leave device transfer enabled on some API 31+ devices. Explicit cloud/device-transfer exclusions complement disabled legacy backup; external user-published gallery media has a separate lifecycle |

Artifact inspection also retrieved the official Kotlin plugin metadata, Compose UI
1.12.1 AAR, Activity 1.13.0 AAR, CameraX 1.6.2 POM and Gradle distribution checksum.
The version catalog is pinned; no dynamic '+' versions. Android camera and LiteRT
artifacts are not dependencies of the foundation shell. Dependency downloads for
building are distinct from a deployed app's offline behavior.

The supplied `https://ai.google.dev/edge/litert/android/npu` did not load. The
official Android quickstart redirected to developers.google.com/edge/litert/android;
follow its current inference/NPU references. Do not treat a failed old URL as
verified support for a device or vendor. Hardware-level, NPU, high-speed and
manufacturer-extension support remain NOT RUN on actual hardware.

Recheck releases/compatibility before production, then record upgrades in a new
ADR with a clean build and regression results. Numeric performance targets require
device measurements and owner approval, not source citations alone.

## P0 hardening retrieval, 2026-10-19

- Re-read official AGP 9.3 notes and Kotlin Gradle compatibility: keep the tested
  intersection in ADR 0001 and record outstanding patch/release-shrinking risks.
- [PowerManager thermal status](https://developer.android.com/reference/android/os/PowerManager):
  LIGHT/MODERATE are reported throttling categories, not Celsius, safe-workload
  certificates or a measured time-to-overheat. Require recipe-specific coverage.
- [Android 17 behavior changes](https://developer.android.com/about/versions/17/behavior-changes-17):
  large-screen orientation/resizability restrictions cannot be restored with the
  old opt-out at target 37. Preserve adaptive layouts and test actual rebind behavior.
- [App-specific storage](https://developer.android.com/training/data-storage/app-specific)
  and [ExifInterface](https://developer.android.com/reference/androidx/exifinterface/media/ExifInterface):
  private media uninstall/cache lifecycle and metadata handling inform the new
  MEDIA_AND_PRIVACY_CONTRACT. No OEM tag injection was measured here.
- Official action repositories: [checkout](https://github.com/actions/checkout),
  [setup-java](https://github.com/actions/setup-java), [Gradle actions](https://github.com/gradle/actions),
  [upload-artifact](https://github.com/actions/upload-artifact). Resolved current
  v7/v6/v5/v6 tags through GitHub API to full commit SHAs used in the workflow.
- [GitHub secure action use](https://docs.github.com/en/actions/reference/security/secure-use)
  informs immutable revision pins and read-only repository permissions.
- [Android CLI](https://developer.android.com/tools/agents/android-cli) and official
  repository metadata establish current slash-delimited package installation.
  Downloaded Linux tools 23.0, checked official metadata SHA-1 and calculated the
  pinned SHA-256 0877a1d048fe4a24efe2eff536ca4223f7adeb58648bb81909d33c446918cfa8.
- [actionlint](https://github.com/rhysd/actionlint) v1.7.12 Windows binary was checked
  against its release SHA-256 list. Local workflow syntax passed; shellcheck was
  unavailable. Hosted execution status is separate in P0_HARDENING_REPORT.md.

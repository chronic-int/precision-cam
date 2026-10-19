# ADR 0001: API baseline and build versions

Date: 2026-10-19. Status: accepted for P0 technical work; owner release approval pending.

Context: the workspace had Java 25 and Gradle 9.6.1, no Android SDK. Broad camera
compatibility must coexist with current libraries; all Android versions is infeasible.

Decision: minSdk 23 (Android 6), compileSdk/targetSdk 37 (Android 17 base API),
Gradle wrapper 9.6.1 with official SHA-256, AGP 9.3.1, Kotlin/Compose compiler
2.4.21, Compose BOM 2026.09.00 and Activity Compose 1.13.0. CameraX 1.6.2 is
pinned for P1. Source/bytecode target 17. The build host is Temurin 25.0.1.

Rationale: API 23 retains older devices with runtime permissions, while avoiding
API 21/22 support costs and matching current Android library baselines. This is a
product proposal, not a distribution-share claim. Thermal status is API 29+;
older hosts get conservative unknown-thermal fallback. Modern storage is API 29+;
legacy publication requires a tested permission/SAF route.

Version evidence: official Kotlin table fully supports KGP 2.4.21 with Gradle
through 9.7.0 and AGP through 9.3.1. AGP 9.3 requires Gradle >=9.5.0, JDK >=17,
supports API 37 and defaults Build Tools 36.0.0. The installed Gradle 9.6.1 fits.
AGP 9.4.1 and 9.3.3 exist, but exceed that KGP table's fully tested AGP bound;
P0 chooses the documented intersection. Re-evaluate patch fixes before production,
particularly AGP 9.3.2's JDK 17 lint fix and 9.3.3's Windows R8 fixes. Java 17
runtime is not recommended for this pinned AGP; use the verified Java 25 host
until another toolchain is tested. Do not confuse emitted Java 17 bytecode with
the required build-host JDK. P0 does not enable release shrinking.

AGP built-in Kotlin remains enabled; no org.jetbrains.kotlin.android plugin or
old-DSL opt-out. The root Kotlin JVM plugin supplies KGP 2.4.21 on the shared
classpath; Compose compiler uses the same version. Declare Android, Kotlin JVM
and Compose plugins together at the root (apply false) so their shared types are
visible to built-in Kotlin. An initial app-only Android declaration failed with
KotlinAndroidTarget / BaseVariant class loading; the shared root declaration fixes
that layout. P0 has no KSP or kapt.

Compose BOM's actual Maven POM maps UI/foundation to 1.12.1 and Material3 to 1.4.0.
The UI AAR requires compileSdk 37 and AGP >=9.1.0; Activity AAR requires API 36.
Do not downgrade compileSdk to 36 with this BOM. Base platform 37.0 is available
in Google's SDK repository; do not select a canary/37.2 package accidentally.

Alternatives: API 26/29 simplifies storage/thermal but reduces compatibility;
API 21 adds legacy cost; latest AGP outside the published KGP table needs a
separate validation/update. Target API 37 introduces behavior obligations recorded
in P1 tests. Package com.precisioncam.app is provisional; verify store identity
and name availability before publishing. No signing key or release is created.

References and retrieval dates: RESEARCH.md R1–R8. Actual validation, including any
tooling limitations, is in docs/coordination/BUILD_AND_TEST_RESULTS.md.

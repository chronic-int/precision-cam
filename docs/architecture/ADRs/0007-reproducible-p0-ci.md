# ADR 0007: Reproducible P0 verification in GitHub Actions

Date: 2026-10-19. Technical decision; owner still controls P0 acceptance/integration.

Retain the already validated Gradle 9.6.1 / AGP 9.3.1 / Kotlin+Compose compiler
2.4.21 / Compose BOM 2026.09.00 / API 23–37 baseline. Re-read official AGP/Kotlin
compatibility and existing patch risks; no arbitrary major/minor upgrade is needed
to address these contract findings. AGP patch fixes remain a production follow-up,
particularly release shrinking/Windows behavior not exercised by debug builds.

Use Ubuntu 24.04 and Temurin 25.0.1 in CI to align the locally verified Java
runtime, with Java 17 emitted bytecode. One job verifies JVM contracts/core-only
configuration; another independently installs official base API 37.0 and Build
Tools 36.0.0, validates full configuration, compiles debug and runs lint. Warnings
are errors for Kotlin contracts and Android lint.

Pin checkout v7, setup-java v6, gradle/actions wrapper-validation v5 and upload-artifact
v6 to full commit SHAs verified from their official tags on the retrieval date.
Use contents:read, no persisted checkout credential, no deployment/secrets and no
pull_request_target. Reports only, seven-day artifact retention. Docs-only pushes
are skipped; no code validation is claimed for a changed source without a run.

Pin official command-line tools 23.0 archive and its SHA-256. Current Android CLI
uses slash-delimited package names; do not assume deprecated sdkmanager semicolon
forwarding succeeded because its exit code was zero. SDK metadata is still used
to resolve the pinned base platform/tool versions; packages must actually install.
Gradle wrapper-validation verifies the wrapper JAR; distribution SHA-256 is pinned.

verifyFoundationConfiguration rejects direct dynamic/snapshot/range versions,
checks wrapper URL/checksum, SDK bounds, core Android-import isolation and lint
policy. This is not full transitive dependency locking/checksum verification or
byte-for-byte APK reproducibility. Hosted image/OS updates and package revisions
remain external inputs. Dependency verification/locking is a separate follow-up
before production if stronger reproducibility is required.

Local actionlint validates workflow syntax (shellcheck unavailable on this host).
Actual hosted-run status and exact checked SHA are recorded in P0_HARDENING_REPORT.md;
an unexecuted workflow is never a PASS. CI does not run an emulator/physical camera,
prove thermal behavior, exercise a neural engine or certify image quality.

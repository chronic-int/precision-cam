# Prompt A file manifest

Historical initial 44-file manifest. The final hardening assignment's exact changed
paths and current evidence are in [P0_HARDENING_REPORT.md](P0_HARDENING_REPORT.md).

Exact repository-relative paths for this task, including the initial handoff
commit. All are new files in an initially empty directory; .gitignore,
.gitattributes and P0_CONTRACT.md were refined after the initial commit.
No Prompt B or feature/camera-ui paths were created or changed.

```text
.gitattributes
.gitignore
README.md
build.gradle.kts
settings.gradle.kts
gradle.properties
gradle/libs.versions.toml
gradle/wrapper/gradle-wrapper.jar
gradle/wrapper/gradle-wrapper.properties
gradlew
gradlew.bat
app/build.gradle.kts
app/src/main/AndroidManifest.xml
app/src/main/kotlin/com/precisioncam/app/MainActivity.kt
app/src/main/res/values/strings.xml
app/src/main/res/values/themes.xml
app/src/main/res/drawable/ic_launcher.xml
app/src/main/res/xml/data_extraction_rules.xml
core/contracts/build.gradle.kts
core/contracts/src/main/kotlin/com/precisioncam/core/camera/CaptureSession.kt
core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt
core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt
core/contracts/src/main/kotlin/com/precisioncam/core/neural/NeuralRuntime.kt
core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt
core/contracts/src/main/kotlin/com/precisioncam/core/processing/PrecisionEngine.kt
core/contracts/src/main/kotlin/com/precisioncam/core/video/RecordingSession.kt
core/contracts/src/test/kotlin/com/precisioncam/core/camera/PhotoPolicyTest.kt
docs/product/PRODUCT_REQUIREMENTS.md
docs/product/EXPERIENCE_REQUIREMENTS.md
docs/architecture/SYSTEM_ARCHITECTURE.md
docs/architecture/CAPABILITY_CONTRACT.md
docs/architecture/PRECISION_ENGINE_CONTRACT.md
docs/architecture/RESEARCH.md
docs/architecture/QUALITY_GATES.md
docs/architecture/ADRs/0001-android-baseline.md
docs/architecture/ADRs/0002-camera-stack.md
docs/architecture/ADRs/0003-module-and-native-strategy.md
docs/architecture/ADRs/0004-neural-runtime.md
docs/architecture/ADRs/0005-video-and-fallback-isolation.md
docs/coordination/P0_CONTRACT.md
docs/coordination/P0_STATUS_AND_HANDOFF.md
docs/coordination/BUILD_AND_TEST_RESULTS.md
docs/coordination/FILES_CHANGED.md
docs/roadmap/P1_IMPLEMENTATION_PLAN.md
```

Ignored local artifacts: local.properties, .tooling/ SDK/tools, .gradle/ and
.kotlin/ caches, module build/ outputs, APK and HTML/XML test/lint reports. No
credentials, signing material, models, proprietary SDKs or captured media are
repository files. The supplied Downloads brief is an input, not copied/modified.

# P1 first physical-device validation

2026-10-19 UTC. Branch: p1/codex-camera-runtime.

**Basic physical Photo validation PASS on one phone.** This closes the initial
no-device availability blocker for this cohort. P1 acceptance remains the owner's
decision; flash, older Android and the wider physical matrix remain open.

## Device and exact tested build

| Identity | Observed value |
| --- | --- |
| Device alias / model | Device A / Infinix X6840 |
| OS | Android 16, API 36 |
| ABI / memory page size | arm64-v8a / 4096 bytes |
| Tested source | c5525837491c5f9d7615e0d29cb8e6bd807b4a1c |
| Application ID | com.precisioncam.app |
| Version | 0.1.0-p1-dev / versionCode 2 |
| Label / variant | Precision Cam Dev Preview / debug |
| APK SHA-256 | 51c24760a3de2660710d076d7e0cb5cb237c549bfb56006953d5c604d26b6620 |
| App/test certificate SHA-256 | 80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04 |
| Test APK SHA-256 | 47ad96aa1a87b309564fc71f80dbc10708cc3f266d5e60c70592ab5c8fa6b47c |

No Precision Cam app or test package was installed before this run. Both matching
local APKs installed successfully. Existing phone media and app data were preserved;
no uninstall, app-data clearing or signing-key replacement was performed.

The tested source is a documentation-only child of aa9363c, the implementation
verified by hosted run 39327150964. Local assembly completed in 36s with all 69
tasks UP-TO-DATE; this is not a fresh full compilation claim. APK identity, policy,
v1/v2 signature, certificate matching and zipalign verification executed successfully
before installation. The clean-source bundle is at:

app/build/distributions/physical-validation-c552583/precision-cam-0.1.0-p1-dev-vc2-c5525837491c5f9d7615e0d29cb8e6bd807b4a1c-debug.apk.

This physical result applies to that local APK. The earlier CI APK has its own hash
and runner-generated certificate, recorded in [the implementation report](P1_CODEX_IMPLEMENTATION_REPORT.md).
Its bytes were not installed in this run. Local debug signing is not a controlled
release certificate, and no production credentials were created. Build metadata's
physical_installation field remains its original build-time value; this separate
report records the subsequent observed installation and runtime tests.

## Fresh physical execution

The existing AndroidJUnitRunner suite executed on the phone in **108.085s**:
eight cases, **seven PASS, zero FAIL, one NOT RUN**. The skip is the API 23-28-only
legacy-storage case, correctly excluded on API 36.

| Case | Result / evidence |
| --- | --- |
| liveBindingJpegPublicationSwitchAndLifecycleUseFreshEvidence | PASS: actual CameraX preview readiness, generation-bound session evidence, physical JPEG capture and confirmed publication, preview continuity after saving, camera switch, background/foreground, Activity/surface recreation and requested-landscape JPEG |
| retainedCopyRemovesKnownPrivateTagsAndPreservesExposureAndRotation | PASS: synthetic JPEG storage fixture, known-private EXIF removal, exposure/time and rotation preservation |
| restartDiscardsOnlyJournalOwnedPendingRowAndKeepsOriginal | PASS: owned pending-row reconciliation preserves the private original |
| pendingRowIsCommittedBeforePublishedAndPrivateCopiesAreRemoved | PASS: non-pending, nonempty MediaStore row confirmed before private cleanup |
| malformedJpegNeverAcknowledgesPublication | PASS |
| truncatedOriginalCannotBeReclassifiedAsComplete | PASS |
| interruptedSanitizationCanBeRebuiltFromExactOriginal | PASS |
| legacyPrivateRetentionThenExplicitGrantPublishes | NOT RUN: API-specific assumption; physical legacy storage remains unverified |

Only the CameraRuntimeTest case establishes physical sensor/adapter execution.
Repository cases use explicitly synthetic fixtures and establish storage behavior.
Requested landscape tests the Activity/surface path; it does not establish every
physical holding angle, rotation or camera's visual orientation.

Additional checks used the actual app UI, without exporting camera pixels:

| Check | Actual result |
| --- | --- |
| Live viewfinder | PASS: owner confirmed "Live preview looks correct" in response to the live-scene/movement check |
| Saved-photo Review and orientation | PASS: owner confirmed "Photo opens and orientation is correct" for a photo taken/reviewed on the phone |
| Zoom | PASS: a positive command changed the acknowledged displayed ratio, then returned to the initial ratio; no optical-lens claim |
| Exposure compensation | PASS: a positive EV step was acknowledged/displayed and returned to neutral; no photometric benchmark |
| Center focus/metering | PASS: CameraX completion produced "Focus confirmed"; actual sharpness was not measured |
| Viewfinder tap | PASS: a tap from a fresh READY state produced "Focus confirmed"; AF/AE outcomes remain scene dependent |
| Process stop/relaunch | PASS: the app process was stopped without clearing data, reopened, and returned to capture-ready preview |
| Permission revocation | PASS: revoking only this app's CAMERA permission and relaunching showed camera access required |
| Native permission recovery | PASS: the app's request and native foreground-only grant restored capture-ready preview; no broad storage grant on API 36 |
| Flash | NOT RUN: no qualified flash control appeared in the inspected rear-camera UI, including an attempted control-deck scroll; physical LED firing unverified |
| OS thermal status | Observed status 0 during the check. No thermal override, stress workload or measured safety qualification |

The camera service advertised flash availability for a camera while the inspected
rear-camera UI did not expose a qualified flash control. **OPEN / MEDIUM:** investigate
flash qualification/visibility on this device and verify actual firing. An advertised
key alone must not be promoted to operational support to make this check pass.

## Procedure, privacy and retained evidence

ADB selected only the connected phone's transport. Its serial, raw build fingerprint,
accounts, camera pixels and private photos are omitted from committed evidence.
The native suite cleaned up its test-owned captures. Owner-created photographs
after the automated suite were preserved. The app remains installed for the owner.
No source/APK publication, Pages deployment, branch merge or default-branch change
was performed.

Commands used, with the intended transport represented by an alias:

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain --max-workers=2
python tools/apk_bundle.py --apk app/build/outputs/apk/debug/app-debug.apk --variant debug --phase p1 --commit c5525837491c5f9d7615e0d29cb8e6bd807b4a1c --output-dir app/build/distributions/physical-validation-c552583
adb -t <phone-transport> install <verified-local-debug-apk>
adb -t <phone-transport> install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -t <phone-transport> shell am instrument -w -r com.precisioncam.app.test/androidx.test.runner.AndroidJUnitRunner
```

UI checks exercised only this app's controls and native CAMERA permission dialog.
Zoom/EV returned to their starting values. No microphone/location/network permission,
global permission reset, screen-lock setting or thermal override was changed.
Raw native output and sanitized summaries stay in ignored local .verification/:
physical-native.log, physical-native-summary.json and physical-controls.json.
No photographs were copied to the workstation or uploaded.

The existing 124 JVM/23 Python/build/Lint/hosted API 29 results remain the earlier
executed evidence; they were not rerun or relabeled as fresh during this documentation
follow-up. Production source and test code are unchanged in this follow-up commit.

## Remaining acceptance work

- **MEDIUM:** resolve flash exposure/qualification and test LED behavior on this phone.
- **HIGH:** reproduce the API 28 camera/HAL/System UI failures on another image and
  physical API 23-28 hardware; this modern phone does not resolve the older-camera finding.
- **HIGH:** broader OEM/Android/ABI coverage, physical legacy permission/gallery flow,
  storage exhaustion, interrupted writes/process death and external SAF providers.
- **MEDIUM:** measured latency, memory, sustained capture, real thermal interruption/
  recovery, 16 KiB devices and visual/EXIF checks across all camera/rotation combinations.
- **LOW:** accessibility, large text, foldable/multiwindow and prolonged user sessions.
- **BLOCKED for controlled distribution:** owner-managed stable signing identity and
  release approval remain outstanding; debug installation is not public distribution.

Recommendation: the basic physical Photo path is demonstrated on Device A and is
ready for independent review and broader testing. **This report does not grant P1
acceptance, merge approval or release approval.**

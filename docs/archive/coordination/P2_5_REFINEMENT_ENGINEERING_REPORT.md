# P2.5 refinement engineering — checkpoint record

Branch: `p1/codex-camera-runtime`. Start HEAD `028e09939dd18fd19d5e588bebf40aa8051e23ed`; previous executable `ecbe626804974621cb32f7538108371c5e927d03`. The attachment's44a1fb0 reference predates that executable. Its final laboratory40028721313 failed the third predeclared Obsidian repetition at240s, despite the complete camera suite and first two additional repetitions passing. The earlier report already contains that exact result; it must not be rewritten as green.

Remote design was read through Git at `532ab40d0a1d33c9ddaf0421f5bdf3d9ae89cb31`, including P2_5_REFINEMENT_UX_HANDOFF, P2_5_FLUID_ZOOM_EXPERIENCE, P2_5_RESOLUTION_AND_IMAGING_UX and P2_5_REFINEMENT_VISUAL_GATES. No merge or design-owned edit was performed. The exact new QA matrix requested for this assignment is the only authorized QA path.

Public application launch is reserved for **P5**. This work neither changes13 planned modes nor approves a public1.0 scope reduction. No phone, real retained media, installed owner application, public release or protected branch is part of this execution.

## R1 — executable zoom checkpoint

Implemented `ConflatedZoom`, `CameraZoomController` and `FluidZoomControl`; removed the desiredZoom/LaunchedEffect queue and generic busy future from zoom dispatch. One latest target replaces a FIFO; ratio pinch and FOV-linear slider/accessibility requests remain distinct. Only the latest repeating-request acknowledgement updates confirmed feedback; ZoomState alone is observable intent, not sensor confirmation. Session invalidation removes the observer/timer and discards obsolete work. Focus/EV/flash guards remain independent, and still capture checks unsettled zoom before exposure. Acknowledgements after4s fail even if the main timer itself was delayed.

Blueprint reconciliation: no WIDE/OPTICAL/CROP label is inferred from1.0/1.05×; fixed zoom does not imply fixed focus; no60fps, instantaneous shutter, binned sensor, HDR, ZSL, file size or thermal zoom savings are invented. Unknown native resource costs do not authorize processing. Portrait/Night are not declared impossible merely because an OEM extension is absent. The new landscape zoom panel overlays the viewfinder and leaves the shutter rail available.

Privacy-safe aggregate telemetry contains counts and64-sample latency summaries for latest input→submission, submission→ZoomState and submission→repeating acknowledgement, plus separate bounded UI-callback/preview-result gap summaries. No raw gesture coordinates, camera IDs or absolute times are retained. Existing VideoRuntimeTest continues to exercise actual zoom during recording; a new emulator-only ZoomRuntimeTest exercises dense input, reversal, linear/accessibility mapping, exposure guard, camera switching and backgrounding.

Fresh local verification at the R1 source snapshot: **225 JVM PASS,65 Python PASS**. Debug/Lab/LabP23 and the Lab test APK compiled; configuration/dependency isolation and all three camera Lint variants **PASS**. Commands used the established Gradle tasks with Java25 and max-workers1,768MiB heap. Initial development builds failed on an untyped Observer and a cross-module nullable smart cast; subsequent Lint failed on two non-observable locale reads. These were corrected without suppressions/baselines or threshold changes. Superseded compilation logs remain ignored local evidence, not PASS results for later code.

```powershell
.\gradlew.bat verifyFoundationConfiguration verifyExperimentalIsolation :core:contracts:test :app:assembleDebug :app:assembleLab :app:assembleLabP23 :app:assembleLabAndroidTest :app:lintDebug :app:lintLab :app:lintLabP23 -PcameraTestBuildType=lab --no-daemon --console=plain --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx768m -XX:MaxMetaspaceSize=768m' '-Pkotlin.compiler.execution.strategy=in-process'
python -m unittest discover -s tools -p "test_*.py"
```

R1 physical smoothness/phone latency: **NOT RUN**. Native emulator/CI execution is a separate qualification step; local compilation does not imply its success. S-04 remains OPEN. Each distinct eligible source checkpoint uses the existing full suite and exactly3 additional Obsidian repetitions once, preserving every failed result and the12s binding/240s repetition/600s full-suite deadlines.

## Remaining refinement checkpoints

R2 high-resolution acquisition, R3 CPU/GPU execution and R4/R5 benchmarking/adaptation require their own implemented/tested checkpoint evidence. No public high-resolution or processing route is enabled by this R1 checkpoint. Final source SHAs, native counts, private APK provenance and physical checklist will be recorded as those independent checkpoints are verified.

# P2.5-A runtime and UX engineering

Branch: `p1/codex-camera-runtime`. Baseline documentation `f2e40a73cfd6b67719420b5716a83e7b921fa142`; prior executable `bcf9f4e8d766e2bb022ec37f9b6a9ac8f7f32025`. Design reconciled from Antigravity `b43054bb936966aa5ab90f56b7e538d8f1a0a914` using Git only. No merge or physical-device operation is authorized/performed.

## Predeclared automated matrix

Checkpoint A: pinned API29 full Camera/CPU/Denoiser suites and exactly three additional complete two-orientation Obsidian scenarios. Final executable checkpoint: the same full suites and exactly three additional scenarios. Every result, including failures, is retained. Existing12s binding/40s readiness/240s repetition/600s suite deadlines remain. No rerun-until-green. API28 storage subset once. Isolated advanced Camera2 harness once per eligible camera; unsupported RAW is NOT RUN, never simulated success. Native fixtures may install only onto explicitly verified disposable emulators.

## Checkpoint A

Source inspection established that generic `fail` could automatically retry critical native errors, and that a synchronous observer failure during `bindToLifecycle` setup could be followed by an enclosing exception reported against an already released generation. Native critical errors now receive no generic retry; stream rejection can use only an independent eligible alternative and the existing bounded budget. Stale enclosing failures are discarded. No delay or capability gate was weakened. Root cause of historical code4/code6 at the camera service remains OPEN pending detailed trace evidence.

The bounded trace records process-local attempt/generation ordinals, requested/negotiated dimensions, candidate index, native errors, surface requests/cancellation, logical unbind return and actual Camera2 session/device closure separately. It contains no persistent camera/device identifier, absolute clock, exception message or raw log. Unbind return is never described as physical release completion.

Automatic selected video quality no longer becomes a requested preference merely because a session rebinds; only the explicit selection command records that intent. This prepares truthful UX-03 wording.

Local: configuration/isolation,206 JVM tests,57 Python tests, Lab + instrumentation compilation and Lab Lint PASS. Native CI for this checkpoint is pending execution; no physical or production qualification is implied.

## Checkpoints B/C/D

Implementation and final source-bound evidence will be appended after the independently verified increments. All current P2.4 physical gaps remain unqualified.

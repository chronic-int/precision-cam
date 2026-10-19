# ADR 0004: Deferred, optional local inference

Date: 2026-10-19. Status: accepted interface; runtime implementation deferred.

Choose no inference dependency or models in P0/MVP capture. Keep NeuralRuntime
qualification separate from camera and photo engine. Research LiteRT's bundled
CompiledModel API first for later CPU/GPU/NPU work; Interpreter remains a possible
reference/compatibility route when the chosen runtime supports required operators.
The current Android guide lists LiteRT 2.3.0 and API 23 support; this is research
evidence, not a pinned production dependency or a successful model benchmark.

Bundled runtime/model assets are preferred for offline first-run operation. A
Play-services-only runtime or dynamically obtained accelerator package cannot be
a requirement of baseline photography. Do not download models or proprietary
delegate SDKs during P0.

Backend eligibility is per model hash, tensor shapes/dtypes/operators, runtime,
driver/device software and budget. Enumerating a GPU/NPU or creating a delegate
is insufficient. Compile, run known-input correctness tests, detect partial CPU
fallback, measure transfer costs/p95 latency/peak memory/thermal effects, then
qualify. CPU execution also needs model/operator support and budget; it is not
universally guaranteed. A failed accelerator may try a qualified CPU route only
if it fits, otherwise return original capture.

No TOPS-based tiers or neural quality claims. Investigate licenses, reproducible
reference outputs, binary size, availability and natural-detail artifacts before
choosing a runtime release and model. The brief's NPU URL failed retrieval; the
replacement official NPU guide and overview are recorded in RESEARCH.md. No
vendor-specific compatibility claim is made without testing.

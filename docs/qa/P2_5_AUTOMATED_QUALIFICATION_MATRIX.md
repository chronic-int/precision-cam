# P2.5 automated qualification matrix

This exact QA deliverable is explicitly authorized by the owner for Codex. Other Antigravity UX/QA/mode/site documents are unchanged. Design reference is b43054bb936966aa5ab90f56b7e538d8f1a0a914; a specification is not an executed test.

| Gate | Evidence | Current classification |
| --- | --- | --- |
| S-04 baseline checkpoint | CI9f4668f: full Camera suite33 PASS/1 legacy NOT RUN;3/3 additional Obsidian scenarios | TESTED, historical root cause still OPEN |
| Production Obsidian2.1 | Runtime readiness, capsule, quality copy, ratio semantics, independent review/recovery, provenance separation compile | IMPLEMENTED; final native layout/accessibility gate pending |
| Thumbnail safety |128px, one decoder/one pending slot, owned receipt, lifecycle cancellation, no publication executor use | IMPLEMENTED; native decode/interaction pending |
| Manual contracts | Camera/generation/bounds, AE/EV, locks, observed values and invalidation JVM cases | IMPLEMENTED AND JVM TESTED |
| Manual Camera2 execution | Exclusive YUV session, fresh Auto/Manual/Auto requests and real TotalCaptureResult | IMPLEMENTED; emulator execution pending; physical NOT RUN |
| RAW admission and header classifier | Bounds/overflow, exact pairing, malicious TIFF offsets and renamed JPEG JVM cases | IMPLEMENTED AND JVM TESTED; header fixture is not a decoded RAW image |
| RAW/DngCreator execution | Actual RAW capability, admitted sizes, matching metadata, private original/hash/journal | IMPLEMENTED; emulator discovery pending; unsupported means NOT RUN |
| RAW writer failure | Authored byte control preserves original and partial output, never publishes | IMPLEMENTED; native fixture pending |
| Natural JPEG/Video | Existing full suite and media integrity assertions retained | Final source regression gate pending |
| minSdk23 / package / inference isolation | Existing verification tasks and APK policies | Local compile/configuration PASS; final CI/signature checks pending |
| API28 compatibility | Storage subset only; no legacy physical camera | Pending current execution; universal compatibility UNVERIFIED |
| Physical device / TalkBack / quality / thermal / sustained performance | No authorized session in this assignment | NOT RUN |

Final source SHAs, exact counts and CI/native outcomes will replace pending entries in the final engineering report. No gate is signed off from a mock, cache hit, design completion or earlier physical version.

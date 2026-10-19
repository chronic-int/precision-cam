# ADR 0002: CameraX first, scoped Camera2 access

Date: 2026-10-19. Status: accepted for P0 contracts.

Choose CameraX 1.6.2 camera-camera2/lifecycle/core for mainstream preview/photo;
add video/extension dependencies when implemented. Use Camera2 characteristics
through documented access to inspect per-feature support, and Camera2Interop
only for a tested requirement not expressed by the stable CameraX API. Direct
Camera2 owns a separate exclusive session only for a documented unsupported
CameraX requirement; never let two controllers open the same camera concurrently.

Reason: lifecycle/use-case integration and device workarounds reduce capture
orchestration burden. Direct Camera2 everywhere creates compatibility cost;
CameraX everywhere without evidence can overpromise RAW/manual/high-speed streams.
CameraX 1.6.2 is stable at retrieval. The official extension guide warns of lost
extensions support on some devices for CameraX <=1.5 from 2026-11-01; 1.6+ avoids
that compatibility issue but does not guarantee any device exposes an extension.

Use independent feature and simultaneous-stream evidence, never brand tiers or
hardware-level-only gating. Start P1 with Preview + JPEG; qualify advanced and
video combinations independently. Stable 1.6 APIs, not 1.7 alpha examples, govern
implementation. RAW output has CameraX support to evaluate first; a direct
Camera2 implementation is not justified merely by the word RAW.

Trade-offs: no private OEM routes, limited extension/control combinations, and
extra device qualification. P0 pins artifacts but ships none since no adapter
exists. References: RESEARCH.md R9–R13 and CAPABILITY_CONTRACT.md.

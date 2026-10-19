# Experience requirements for UX handoff

2026-10-19. Lead feasibility constraints, not Antigravity's design system or full
mode specifications. Final UX, tokens and state maps remain Prompt B deliverables.
Antigravity's independent deliverables are preserved in integration/p0. Final
supporting alignment uses the canonical APIs and open corrections in the
[technical truth ledger](../coordination/P0_TECHNICAL_TRUTH_LEDGER.md); independent
review and owner acceptance remain outstanding.

- Daily-use Photo should prioritize a real viewfinder and reachable shutter over
  advanced controls. Keep the basic path understandable with autofocus/autoexposure.
- Mode, lens and profile choices must derive from implementation readiness plus
  current per-camera evidence. Explain unavailable requested modes with an action.
- Separate captured, processing and saved feedback. A gallery thumbnail appears
  as a successful output only after publication; failure offers retry/export.
  Read exposure/processing/saving independently from PreviewLifecycle; saving does
  not imply stopped preview. Private retained captures show an unexported count and
  explain uninstall/cache risks until export, rather than a gallery success badge.
- Clearly surface a selected video resolution/FPS and whether audio is enabled.
  During recording explain locked mode/lens changes; Stop remains reachable.
- Natural / Precision Adaptive / Maximum Quality are user preferences, bounded by
  support and performance. Show when a requested advanced profile used the baseline;
  no AI badge when no model/engine ran. Do not imply OEM processing is fully known.
  RAW bypasses enhanced processing with an explicit reason; an advanced preference
  never silently changes RAW into JPEG. Natural is the only baseline path in P1.
- Permission denial, absent camera, camera busy, storage full, overheat and failed
  save are first-class states. Each needs clear text and a viable recovery path.
- Use system insets and cutout-safe areas, portrait/landscape behavior, >=48 dp
  touch targets, readable high-contrast text, TalkBack names/state and 200% text
  scaling. Do not depend on color/haptics alone for capture/saving feedback.
- Front preview mirroring and saved mirror preference are explicit. Lens labels
  describe actual exposed routes; zoom ratios do not imply an optical camera exists.
- Offline behavior and metadata/original retention choices use plain language.
  Location starts off. Optional diagnostics are user-reviewed and local first.

P0 shell: dark neutral surface, restrained muted-green status accent, platform
typography, safe-area padding and static truthful foundation text. It deliberately
has no shutter/viewfinder/mode buttons because none is implemented. These colors
are provisional shell choices for build verification and do not constrain the
future Antigravity design proposal.

Review acceptance: Antigravity maps each requirement to a screen/state, identifies
engineering conflicts as findings, and keeps proposed advanced modes separate from
MVP. Codex resolves implementation feasibility before any UI integration assignment.

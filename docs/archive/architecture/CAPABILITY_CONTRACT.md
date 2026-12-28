# Capability and adaptation contract

Version 0.2, P0 hardening, 2026-10-19. Replaces the 0.1 contract at a4398cb.
Kotlin types under core/contracts are platform-independent protocols, not Android
probes, camera/ISP measurements or implementations. No live evidence exists in P0.

## Evidence and invalidation

CameraCapabilities is one selected accessible camera ID and SessionGeneration:
camera ID, process nonce and process-wide monotonically increasing generation.
Generate the nonce once when a new coordinator/process starts; never restore it
from a capability export. A new process starts a new CameraState. Across camera
switches, use a new generation number, not a per-ID counter that can revive an
earlier observation. Generation exhaustion requires a fresh coordinator/nonce;
it throws rather than wrapping. CameraReducer rejects old/replaced process nonces
and stale probe/bind callbacks in its current coordinator.

| Support | Meaning | Operational admission |
| --- | --- | --- |
| UNKNOWN | Not probed, missing key, failure or stale information | Disabled pending evidence |
| UNSUPPORTED | Reported absent or exact configuration failed | Disabled with accurate reason |
| ADVERTISED | API says a configuration/control may work | Internal probing only |
| VERIFIED | Trusted observer exercised the exact feature/configuration | Still requires current generation and DEVICE_OBSERVATION origin |

CapabilityEvidence defaults to SYNTHETIC. A VERIFIED string/enum alone never enables
capture. isVerifiedFor checks support, origin and complete generation. Synthetic
examples and diagnostic imports are not live observations and cannot be promoted
by the UI. Only the future trusted Android probe/engine registry constructs device
observations after exercising the operation. These types are assertions across a
trusted code boundary, not cryptographic attestations against hostile in-process
code. There is no deserializer that grants trusted status to an imported report.

Tests explicitly emulate the trusted observer with unit-labelled values so they
can exercise positive paths. That does not make their results physical-device
verification. Explicit SYNTHETIC inputs are rejected even when Support is VERIFIED.

Invalidate on permission loss, disconnect, camera/lens route or configuration
change, surface recreation, software/driver change and failed binding. Reducer
interruptions advance the generation and request clearing cached observations;
the P1 coordinator also advances for configuration changes outside the reducer.
Recheck volatile permission, epoch, recording and budget immediately before capture.
Characteristics may be cached as advertised facts, never as a revived live session.

## Exact session combinations

StreamSpec includes format, dimensions, role (preview/still/analysis/video) and
optional physical route ID. SessionConfiguration defensively copies the stream
set and exposes an unmodifiable view. Order is immaterial; contents are exact.
SessionSettings also binds FPS range/auto, SDR/HDR range, stabilization, extension,
high-speed session choice and sensor pixel mode. Future new session-affecting
parameters must enter this key before a feature uses them.

SessionVerification retains the separately observed configuration and scoped
evidence. Copying a SessionCombination with extra streams, new size/role/route or
changed settings cannot reuse its old verification. sessionFor(requested,current)
requires equality against both the declared and independently observed configuration.
Subset/superset matching and a format-only proof are prohibited.

| Example request | Result with only a verified Preview + JPEG observation |
| --- | --- |
| Same preview/JPEG sizes, roles, settings and current epoch | Eligible baseline |
| Preview + JPEG + analysis | Unverified; needs its own exact observation |
| Preview + JPEG + RAW | Unverified; RAW feature and full combination also need evidence |
| Changed output size/FPS/physical ID/stabilization/extension | Unverified |

Explicitly verified three-or-more-output configurations are supported by sessionFor;
they are not rejected by a fixed stream-count rule. baselineStillSession remains
a deliberately simple two-output plain-SDR route: preview plus JPEG/RAW, no
extension, high-speed session or maximum-resolution sensor mode. Negotiated FPS
and stabilization may differ when the complete configuration was verified.
It must not silently select a three-output superset. PhotoPolicy requires this
simple fallback independently of any enhanced session.

VideoProfile describes an advertised codec/FPS configuration plus optional exact
session proof. It is not a video admission API: P1/MVP must validate the recorder,
encoder constraints, dynamic range, audio selection and finalizable media as well
as camera binding before showing Record. No video profile is active in this shell.

## Optional control descriptors

ControlCapabilities has optional VerifiedControl values for zoom, focus, exposure
compensation and manual exposure, plus separately observed physical lens routes.
Each control retains its observed descriptor and current evidence; copied numeric
bounds cannot borrow the old proof. Missing descriptors are unknown, not invented
default ranges. UI availability calls availableFor(current), not support alone.

- ZoomCapability contains finite positive logical min/max ratios. It has no
  optical-lens inference or automatic lens pills. A 0.5x/2x ratio proves no lens.
- FocusCapability distinguishes FIXED from VARIABLE. Fixed focus requires zero
  minimum focus distance and cannot claim tap AF; tap AE can still be available.
  Variable focus uses a positive known distance or null when the range is unknown.
- ExposureCompensation preserves integer min/max indices and a positive rational
  EV step. Convert through Double to avoid integer multiplication overflow. Never
  hard-code +/-2 EV or one-third EV for all cameras.
- ManualExposure carries validated ISO/exposure bounds. Effective request/result
  behavior, frame duration and 3A interactions still require adapter evidence.
- PhysicalLensRoute carries an explicit physical ID and focal length. Membership
  in a logical camera and advertised focal lengths are not openability evidence.
  Its own VerifiedControl proof is required; never inherit features across IDs.

Retain existing per-feature probing requirements: Camera2 RAW/MANUAL_SENSOR keys,
request/result ranges, flash/AF/AE/AWB, output maps, constrained high-speed size/FPS,
stabilization and extension availability. Hardware levels, OEM names and price are
descriptive facts only. Device probing and physical acceptance remain NOT RUN.

## Recipe and resource admission

PhotoPolicy accepts per-profile RecipeRegistrations and the live ProcessingRuntime.
Natural always plans the baseline. Adaptive prefers qualified candidates with
lower measured p95 time; Maximum prefers higher qualified quality rank that fits.
Maximum cannot be a renamed Adaptive execution with identical implementation,
parameters, model, inputs and frame count; changing names/ranks/timing estimates
alone does not create a distinct profile. No recipe is registered by the P0 app.

Admission requires IMPLEMENTED status, matching installed implementation version,
qualification for the exact recipe snapshot/camera/runtime/driver/backend, actual
correctness and baseline-encoding fallback evidence, locally available model hash
when neural, verified exact preview + YUV session, measured thermal coverage and
current resource allowance. Runtime/delegate presence alone is insufficient.
No unknown or synthetic qualification admits an enhanced plan.

ProcessingCost includes fixed overhead, frame count, per-frame bytes and measured
p95 time. WorkloadBudget is incremental memory after camera/encoder/OS reserves.
Its recordingActive flag means the entire VideoState.busy interval (starting,
recording and finalizing), derived from the same serialized coordinator snapshot.
Subtract fixed bytes before dividing remaining bytes by frame count; no unchecked
sum or multiplication can overflow. Frame, time and memory limits are independent.
Return all applicable reasons for qualified candidate failures.

| Condition | Reason / adaptation |
| --- | --- |
| Missing profile/qualification | PROFILE_NOT_QUALIFIED |
| No implementation / installed engine | PIPELINE_NOT_IMPLEMENTED / ENGINE_UNAVAILABLE |
| Synthetic, stale/mismatched recipe or runtime/model | SYNTHETIC_QUALIFICATION / QUALIFICATION_MISMATCH / RUNTIME_UNAVAILABLE |
| No exact enhanced input combination | YUV_SESSION_NOT_VERIFIED |
| Memory / time / frame allowance exceeded | MEMORY_LIMIT / TIME_LIMIT / FRAME_LIMIT |
| Unknown thermal, including unavailable legacy information | THERMAL_UNKNOWN; baseline only, never label it warm |
| NOMINAL/LIGHT/MODERATE without measured coverage | THERMAL_UNQUALIFIED; no automatic admission |
| SEVERE | THERMAL_THROTTLED; baseline only |
| CRITICAL | Unavailable, finalize recorder/release camera and cancel optional work |
| Recording active | Still unavailable; never rebind or introduce blocking photo processing |
| Advanced preference with RAW | RAW_BYPASSES_PROCESSING; original RAW route retained, no JPEG substitution |

MODERATE can use a separately qualified reduced recipe only when its exact
workload/conditions were measured and its reduced live memory/frame/time allowance
fits. Do not extrapolate safety from the word MODERATE or divide frame counts by
an invented universal constant. The governor must verify sustained safe recovery
and qualification operating conditions; no measured envelopes exist in P0.
UNKNOWN/SEVERE/CRITICAL cannot be overridden by a qualification set.

JPEG enhancement failures fall back to the independently verified baseline with
requestedProfile, plannedProfile=NATURAL, recipe=null and typed reasons. A plan
does not claim processing ran: actual outcome carries AppliedProcessing only after
execution. RAW requires its verified feature plus simple RAW session and never
silently becomes JPEG. Acquisition/processing failures must release leases and use
the tested retained-original route before publication; this is an adapter obligation.

Thermal/resource fallback reasons are produced for otherwise qualified enhanced
candidates. Natural JPEG and Natural RAW do not evaluate burst admission and return
no fallback reason for UNKNOWN/SEVERE alone. With no profile recipes, an advanced
JPEG preference returns PROFILE_NOT_QUALIFIED before thermal assessment. CRITICAL
still blocks every output. Do not infer a reason from temperature alone or display
the website's illustrative JavaScript branches as actual Kotlin results.

Proposed diagnostic exports use a versioned 0.2 envelope with explicit synthetic
or measured provenance,
redacted camera alias/software versions, exact configuration and source test
references. Exclude process nonces, serials, raw IDs/fingerprints, image bytes,
location and personal paths. A diagnostic export remains data, never a reusable
live verification token. No diagnostic DTO, schema constant, serializer, importer
or exporter is implemented. This is a design version, distinct from APK versionName
and the website's configuration schema. See MEDIA_AND_PRIVACY_CONTRACT.md for
metadata handling and the truth ledger for exact exported API names.

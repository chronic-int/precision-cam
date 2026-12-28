# Video, media retention and metadata privacy

Version 0.2, 2026-10-19. Types/protocol only; no Android recorder, repository, EXIF
rewriter or diagnostic exporter is implemented. This resolves C-06/C-07 at the
contract boundary; actual persistence, recovery and sanitization need P1 tests.

## Video failure and media status are independent

RecordingError is typed: audio denial, camera permission revocation, storage full,
critical thermal, lifecycle interruption, disconnected/unavailable camera, encoder
failure, finalization failure, cancellation or unknown. Never parse English messages
to decide UX/recovery. Platform error codes are mapped once by the adapter; raw
platform messages are internal, redacted diagnostics only.

RecordingResult.Published contains a validated VIDEO PublishedMedia and hasAudio.
RecordingResult.Failed contains the cause plus MediaOutput.None, Recoverable or
Published. An interruption can therefore report a valid, published shorter clip
without hiding the interruption. A partial file that is not decodable must remain
Recoverable/None; the existence of bytes is not a playable recording guarantee.

Recorder surfaces/events/finalization have independent execution and ownership.
The pure CameraReducer prevents still work/rebinds while video starts, records or
finalizes. A background/revoke/thermal interruption requests one finalization and
defers camera release until its terminal event. P1 must bound that wait, handle
encoder disconnection and close descriptors/surfaces on timeout without publishing
corrupt output. No background recording or mid-file resolution switching is promised.

## Publication and recoverability

MediaUri accepts content URIs, never file paths. PublishedMedia is a repository
assertion after successful write, descriptor close, format/metadata validation and
provider publication. Its constructor is not a substitute for these checks.
CaptureOutcome distinguishes Published, Retained and Failed; a retained original
is not a successful gallery save. The exposure callback emits none of these early.

RecoverableMedia exposes an opaque private repository token, media kind, retention
location and whether decoding was verified. It exposes no private filesystem path.
Locations: APP_PRIVATE_DURABLE, APP_CACHE or PENDING_MEDIASTORE. The repository is
the only component mapping tokens to files/owned pending rows and must validate
ownership before read/delete. Tokens are not credentials or authorization to
arbitrary files; no arbitrary user path resolution is allowed.

On API 29+, use an owned pending MediaStore transaction and publish only after
validation. Pending rows are not gallery output and may be cleaned by the system;
reconcile them on restart. Do not claim indefinite recoverability from a row URI.

On API 23–28, shared publication uses permission-gated WRITE_EXTERNAL_STORAGE
(maxSdkVersion 28). If denied, use durable private/no-backup files and explicit
SAF export. Private files are deleted on uninstall/data clearing; cache additionally
can be evicted at any time. Never silently put the user's only capture in disposable
cache. Show a persistent, accessible unexportedPrivateMediaCount and an Export action
until the repository confirms export/publication. Distinguish recoverable private
capture from saved-to-gallery feedback even if the immediate prompt is dismissed.

Maintain a private durable journal with opaque token, media type, creation state,
ownership, export status and verified decode result. Persist it atomically with
file state, reconcile after crash and never delete unrelated user media. Prompt
before discarding the only retained copy. Specify retention/cleanup behavior before
implementation; automatic deletion is not implied by this P0 contract.

## Ordinary photographs versus diagnostics

Preserve useful photographic information by default: exposure time, ISO, aperture,
focal length, white balance, capture timestamp, color profile, dimensions and correct
orientation. RAW calibration and DNG metadata remain intact. Normalize orientation
once; do not overwrite real capture time with export time or repeatedly re-encode
JPEG pixels merely to change tags. Do not blanket-strip EXIF/MakerNote from all
ordinary captures. Any metadata rewriting requires round-trip decode/color/DNG tests.

New location capture remains off by default; do not invent coordinates. When off,
remove known GPS tags if present in encoder output before publication. Suppress
known serial/owner identifier tags through tested parsing while preserving exposure,
color and calibration metadata; no blanket MakerNote deletion is implied. Before
implementing image saving, inspect actual encoder metadata for known sensitive
fields (GPS, serial/owner identifiers, free-form descriptions). Reports of HAL
MakerNote contents are risks, not proof that every OEM injects serials. MakerNote
can contain useful proprietary photographic data and is opaque without a tested
parser. Offer an explicit sanitized sharing/export path; any blanket deletion or
new default that changes photographic metadata needs a documented product decision.

Diagnostic export defaults to structured, typed, allowlisted measurements: app/probe/
recipe versions, coarse device/software class, camera alias, exact stream parameters,
typed failure/fallback, durations/counts and thermal category. It excludes EXIF blobs,
MakerNote, ImageDescription, GPS, serial/owner identifiers, process nonces, raw build
fingerprints/camera IDs, personal paths, raw exceptions and image content. Export
does not mutate the user's original media. If image samples are explicitly requested
for support, create a separate sanitized derivative with user review/consent and
tests proving sensitive tags are absent. No automatic upload or exporter exists here.

References retrieved 2026-10-19: [shared media/storage](https://developer.android.com/training/data-storage/shared/media),
[app-specific storage lifecycle](https://developer.android.com/training/data-storage/app-specific),
[ExifInterface](https://developer.android.com/reference/androidx/exifinterface/media/ExifInterface),
[Android backup rules](https://developer.android.com/identity/data/autobackup).

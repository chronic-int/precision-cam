# Precision Engine contract

Version 0.7, 2026-12-25. Interfaces and qualification/admission policies exist. Two CPU engines,
`BurstFusion` and `PhotoEnhancer`, now sit behind the main shutter (see "Shutter routes"); no native stage,
qualified recipe or physical-device benchmark exists. One small person-outline model serves Portrait and finds the person whose light matters. The rest of this contract remains the
target for a qualified public route.

## Boundary and stage graph

Photo path: capture -> frame validation -> anchor/motion assessment -> alignment
-> motion rejection -> fusion/HDR -> denoise -> color/tone -> optional qualified
segmentation or reconstruction -> encode -> metadata -> publish. Each stage is
optional and versioned. Only a full, validated route can be advertised. A one-frame
fallback is required before a multi-frame route can be qualified.

Video uses an independent real-time graph and deadlines; it never calls this
blocking photo interface from encoder delivery. Future real-time effects need a
separate interface, bounded frame latency, drop strategy and tested codec surface
integration. A photo-stage implementation is not automatically a video stage.

## Inputs, ownership and metadata

FrameLease exposes dimensions, pixel format, CaptureMetadata and strided planes.
Frames must represent one camera/physical route and compatible exposure/color
calibration; reject mismatched dimensions, lens, timestamps or unavailable required
metadata. Sensors and elapsed clock use documented timebases; timestamps from
unrelated clock domains cannot be compared without calibration.

Caller transfers all input leases on process entry. Engine must close all inputs
except a lease explicitly transferred to the returned outcome. Completed owns an
independent output; UseOriginal may transfer the selected anchor unchanged. The
caller closes returned leases. Throw/cancel closes every input and scratch buffer;
close must be idempotent. No stage retains plane references after close. Android
adapter wraps ImageProxy/Image and releases them promptly, copying only under a
reserved memory budget when processing must outlive the camera buffer queue.

Minimum metadata: camera ID, sensor timestamp, exposure, ISO, rotation and color
encoding. Null exposure/ISO means unknown, never zero exposure or automatic default.
RAW processing additionally requires matching CaptureResult, sensor calibration,
black/white levels, CFA pattern, crop/active array, color transforms/illuminants,
lens shading as applicable and DNG writer compatibility. These Android-specific
records must extend the adapter envelope before a RAW engine is admitted; the
minimal P0 metadata data class is deliberately insufficient for RAW development.

## Formats and color interpretation

| Format | Interpretation and obligations |
| --- | --- |
| YUV_420_888 | Three logical planes, arbitrary row/pixel stride and crop; never assume packed NV21/I420. Carry actual range/matrix/transfer from adapter or verified conversion |
| RAW_SENSOR | Sensor-native Bayer values and calibration, not display RGB; only a matched capture result can produce a truthful DNG |
| LINEAR_RGB_F16 | Defined linear sRGB working space and white point; finite values, explicit gamut/clipping; document any wider-gamut extension |
| SRGB_RGBA_8888 | Display/encoding boundary with explicit transfer and alpha convention; do not fuse gamma-encoded values as linear light |
| JPEG (capture/output) | Baseline encoded original or final sRGB output; orientation and ICC/EXIF coherent, no repeated lossy encode |

UNKNOWN color encoding disables color-sensitive enhancement. BT.601/BT.709 limited
are explicit examples, not the default for Android YUV. Extend the enum with
full-range/wide-gamut encodings only with corresponding converters and tests.
Keep preview's display transform separate from processing's sensor/crop coordinates.
HDR display/Ultra HDR and HDR video are later contracts, not implied by HDR fusion.

## Computational budgets and extension points

RecipeSpec is the admission descriptor: exact input session, profile, implementation
ID/version, parameters version, frame/memory/time cost, quality rank and optional
model hash. RecipeQualification retains the exact tested descriptor, camera ID,
runtime/driver/backend tuple, provenance, correctness, baseline-encoding fallback
and measured thermal coverage. Coverage is defensively copied. Changing a recipe
cannot reuse qualification for its old descriptor. A diagnostic/synthetic report
is never an engine qualification; these are trusted probe/registry assertions.

ProcessingRuntime must reflect actual installed factories and locally validated
model assets. P0 has no factories, recipes or models. PhotoDecision is a plan;
AppliedProcessing describes what actually completed. Natural remains baseline;
unqualified Adaptive/Maximum explicitly fall back. Maximum needs distinct execution
parameters/frame count and separately justified quality ranking, not a renamed
Adaptive plan. Performance estimates alone cannot distinguish profiles.

WorkloadBudget supplies incremental memory, maximum frames, processing deadline,
thermal state and recording activity. A candidate is produced only by an implemented
and qualified engine for the exact input size, model, backend, recipe and device
software tuple. Its peak-memory estimate includes all live planes, native/GPU
allocations, scratch and output. No fitting a burst by counting only compressed
JPEG bytes. As an illustration, 12 MP YUV 4:2:0 is roughly 18 MB before stride and
scratch; four frames plus floating-point working buffers can exceed that greatly.
This arithmetic example is not a device measurement or a fixed allocation rule.

Governor reserves allowance before capture, observes budget changes and can cancel
optional stages. An allowance is not permission to hold camera buffers indefinitely.
Use bounded buffers; do not retry OOM with the same recipe. Decline enhanced work
when thermal is unknown/severe or recording is active. LIGHT/MODERATE require
coverage for this exact recipe/device/runtime; try a separately measured reduced
workload inside a reduced live allowance. No universal safe frame-count reduction
or measured thermal qualification exists in P0. At critical thermal return
control to camera coordinator for shutdown. Recovery/hysteresis belongs to the
Android governor; require sustained safe readings before re-enabling optional work.

Future stages implement a versioned descriptor: accepted formats/color/metadata,
maximum shape/frame count, estimated peak memory/deadline, cancellation behavior,
required native/runtime backend, calibration/quality test references and fallback.
No JNI or LiteRT dependency is required by core. Each native optimization needs
a benchmark against the simpler implementation and equivalent image output.

## Reproducibility, truthfulness and failures

ProcessingRecipe carries stable ID/version and optional model hash. A reproducible
local record also includes ordered input timestamps/hashes (private test corpus
only), settings, calibration version, backend/driver/runtime, stage versions,
random seeds where relevant, actual timings, peak memory and fallback reason.
Compare accelerated output to a reference with a declared numeric tolerance;
do not promise cross-device bit identity. Keep reproducible test inputs outside
public commits unless their license and privacy status permit publication.

No generative synthesis of missing scene content, replacement faces, invented
text or fabricated texture. Neural super-resolution is research until controlled
tests show useful reconstruction and acceptable artifacts; any invented-looking
detail rejects the candidate. Motion/disocclusion uses the anchor rather than
hallucinating. OEM extension internals may be opaque: identify the source and do
not claim captured-only reconstruction without evidence.

On low alignment confidence, moving subjects, unsupported color/calibration,
deadline/budget changes, delegate failure or failed output checks, return a valid
original with reason. Never mark processing complete with an empty frame. A saved
RAW stays a sensor original; enhanced JPEG is a separate labelled derivative.
Optional original preservation must explain storage cost and retention to the user.

A scene is treated as almost dark when its colour noise is more than twice as strong in lit parts as in the quietest places. Noise is
then judged by brightness, single specks are removed and the finest detail is not strengthened. Fine texture in such photos is lost.

## Shutter routes

| Choice | What happens |
| --- | --- |
| Natural | The phone's own JPEG through the live CameraX session. Unchanged. |
| Adaptive (default) | The same photo at once; `PhotoEnhancer` then writes an improved copy in the background. |
| Maximum | Several full-size frames through `SensorCapture`, merged by `BurstFusion`. If this phone cannot do that now, Adaptive. |
| Night | Up to 12 frames within a 15-second processing budget, finished with a look that opens shadows. If that is not possible, one photo with the same look. |
| Portrait | One photo. In the background the person's outline is found (the network sees the picture and its mirror image; near the edge the surrounding colours decide) and what lies behind is blurred. If nobody is found, nothing is blurred and the app says so. |
| Pro | One photo with the photographer's ISO, exposure time, focus and white balance, each offered only if the camera reports it. |
| High Resolution | The largest size of the list below, chosen at once. |
| Macro | Up to 8 frames of a close subject, from the lens that focuses closest. Where that lens cannot come near, 2x zoom gives distance. |
| Document | One photo. `DocumentScan` finds the page's four corners, straightens it and evens the light. Without a clear page the photo keeps its shape. |
| RAW | One exposure stored twice: the sensor's data as DNG and the phone's JPEG. Offered only if the camera gives apps RAW. |
| A larger size | One photo at that size through `SensorCapture`, or a size computed from several frames (see below). |

`ResolutionCatalog` offers the sizes that the phone's own Camera2 tables list, up to 220 MP, including the slow
high-resolution list and the maximum-resolution sensor mode of Android 12. Where the phone's largest JPEG is smaller than
its YUV frames, those frames give a larger photo. Where neither is large, a size can be **computed from several photos** by
`BurstFusion.Reconstruction`: at 1.5 times the frame's width, where a handheld burst really resolves more, and at twice the width, which is
a larger and smoother picture with about the same detail. The limit is 52 MP (8 MP frames give 18 and 32 MP, 12.5 MP frames 28 and 50 MP).
Rows are computed while the file is written, so a larger picture costs time, not memory.
Some phones keep YUV frames small and give their full picture only as a JPEG; there up to 6 finished JPEGs with locked exposure are
decoded and merged instead, for a computed size and also for Maximum and Night. If merging them fails, the first one is kept. Phones often describe
only the reduced size they hand to apps, so their stated sensor size is no limit here. A computed size is not a sensor size and is stored under its own tag. The app cannot unlock a mode that
the maker withholds. A size that is advertised but refused is dropped for the session and the ordinary photo is taken instead.
Some makers mention larger sizes only in their own Camera2 tables or on camera entries that the list of cameras leaves out. `UnlistedSizes` reads both.
Such a size is marked as uncertain, tried when chosen, and remembered as withdrawn if the phone refuses it.
A larger size applies at 1x only.

The live session asks for the largest ordinary JPEG with a viewfinder no larger than the display, because a larger viewfinder
may cost photo pixels. If the phone still delivers less than 80% of the request, the session reopens once with a 640x480
viewfinder; if it cannot open at all, it returns to the ordinary size list. Both outcomes are remembered per camera.

With zoom in Maximum and Night, a camera without a second lens takes whole frames and measures light and focus in the zoomed part.
The engine keeps that part, merges it and only then enlarges it (up to 8x), so noise is averaged away before it can grow.
If the phone could have zoomed by reading more sensor pixels, that gain is not used here.

A burst releases the camera as soon as its frames are copied. Merging and finishing run in the background, one burst at a
time; a photo taken meanwhile is an ordinary one. A press while a photo is being stored is remembered and taken next.

Where the photos of a merged picture have the size of the ordinary JPEG, the running viewfinder session takes them: two requests are always under way,
exposure and white balance are held, and no session is closed. It stops after 1.5 s (2.2 s for a larger picture) once three photos exist. The first photo is
stored at once; it is removed after the finished one is stored unless originals are kept. Up to three such pictures may wait for processing. A camera that
does not deliver the expected photos falls back to one photo and is not asked again in that process. Night, Macro, High resolution and merged zoom still
use a session of their own. Speed on physical phones has not been measured.

A camera that is lost or cannot be opened is opened again after 0.9, 2, 4 and 8 seconds, after a recording has been stored, and when another app releases it.

`SensorCapture` needs the camera to itself, so the viewfinder shows its last frame and then reopens. Its JPEG
goes from the camera buffer to a file and never through the heap.

`PhotoEnhancer` reads a JPEG in bands and writes a new one in strips: measured noise reduction at three scales, edge detail, local light (a guided filter, so edges get no glow), a bounded correction of the
remaining colour cast, and colour that spares skin and what is already strong. Colour noise is judged separately for every brightness.
A photo that digital zoom stretched has coarser grain: it is cleaned at one or two more scales, detail is raised one scale higher, and grains without
support on both sides are flattened. The zoom is known at capture; for other photos the growth of noise with scale tells. Unzoomed photos keep three
scales, because more would smooth skin. `PhotoLook` sets the strength of each step;
every mode and gallery style is one such set. It adds no content. The strip size follows free memory and the work uses the available cores. The
source is only read. It is removed after an automatic improvement only if the user turned originals off and the
improved photo is already published. The gallery offers the same step and an editor with styles, single adjustments and background blur
for any listed photo; the editor always writes a new photo.
The gallery lists the photos still in the app's journal (the newest 128 published ones).

## Burst engine

`BurstFusion` is pure Kotlin on the CPU. It takes 2 to 12 same-exposure 8-bit YUV 4:2:0 frames and:

1. chooses the sharpest of the first three frames as anchor;
2. aligns every other frame to it in tiles, coarse to fine, then to a fraction of a pixel;
3. measures noise from the differences between the burst's own frames;
4. gives each sample a weight that falls to zero where it disagrees with the anchor beyond that noise;
5. averages what is left, or rebuilds a finer grid from it. `PhotoEnhancer` finishes the result directly from its planes.

It returns the untouched anchor when, on average, fewer than 1.25 frames can be used. `BurstPlanner`
chooses resolution, frame count and threads from cores, free heap, temperature and a speed measured by
running the engine on the phone itself.

Known limits: reconstruction gains depend on hand movement between frames, no exposure bracketing (clipped highlights stay
clipped), no RAW input, and averaging happens on gamma-encoded values, which is acceptable only because all
frames share one exposure. Fusion uses `YuvFrame`, not yet the `FrameLease`/`PrecisionEngine` boundary, and
is not registered as a qualified recipe. The Maximum shutter calls it directly.

Unit tests use synthetic scenes with known truth and the emulator uses a virtual camera. Neither is evidence
of photographic quality. The before/after comparison for Maximum is against one frame of the same burst, not against the
manufacturer's finished JPEG; that second comparison is required before any claim to beat the phone's camera.
- Every frame is also compared over a wider area, so that a moving hand of one colour is refused as a whole and shows no tiles. Where few frames agree, the first frame is calmed from its own surroundings instead.

## Light, texture and outline

- Against a bright window the median says nothing about the shadows, so their own share opens them and neither the black point nor the contrast curve closes them again.
- Clipped areas are not counted as light that can be brought back, and receive no colour correction.
- The strong cleaning of almost lightless scenes needs a dark picture, not only dark, noisy parts. Outside such scenes a small share of the finest structure always stays.
- In Portrait, thin things that touch the person before a calm background, such as glasses, stay with the person. If the network is unsure over much of the subject, the blur gets weaker or the photo is stored without it.
- Before a busy background, a small patch of one colour that touches the outline and ends close to it, such as the hinge of a pair of glasses, stays with the person, unless the surroundings are full of such patches.
- Where person and background have the same colour, such as a white shirt before a white window, colours count less and the network's outline more. The edge is refined at the photo's full size.
- The ground at the feet stays sharp and blurs with distance. In the editor the blur can be set; its f-number describes the look and is not measured from a lens.

## The person's light

- `ViewfinderWatch` reads the picture on the screen about three times a second at 256 x 256, needs no further camera stream, and finds a person with the same small network. A slow or warm phone looks less often; one that needs over four seconds three times in a row stops looking for people.
- The more of the picture is already clipped, the lower the level the person is raised to: by up to 35% between 12% and 26% clipped. A photo is raised by at most 0.8 stops, a video by 2.
- `LightGovernor` moves the phone's own exposure compensation until the head can be seen: at most +2 stops in video, +1.4 in photos and -1 down. It never acts against the photographer's own exposure, ISO, touched point or Pro settings, nor in Document, Panorama and RAW.
- A photo that the engine finishes gets more shadow light if the face in it is dark. The editor's own settings are not touched.
- A steadied or slowed recording is opened frame by frame: the head's brightness over the whole recording gives a gain of at most 3.3, smoothed over about a second, and `LightField` keeps bright windows as they are. Light that the camera never recorded cannot come back; very dark faces stay noisy.

## Focus

- An ordinary photo waits at most 0.7 s for a lens that is still moving. If the phone reports that it found nothing sharp, one more search of at most 1.3 s follows.
- Maximum, Night and merged zoom lock the lens before the first frame, at the touched point or face that the viewfinder used.
- Where the camera reports faces, focus and light follow the largest one. A touched point has priority for 8 seconds, and a long press keeps it until another point is touched.

- `FocusWatch` asks for one new search if the viewfinder stays soft for 0.7 s while the camera is still, at most every 6 seconds during a recording. A fixed lens cannot search.

None of this has been measured for sharpness on a physical phone yet.

## Video

- The highest advertised quality is chosen: up to 4K on a cool phone with enough memory, up to 1080p on a warm phone or one that reports no temperature.
- A fixed 30 frames per second is requested where advertised; 60 is an option on phones that advertise a fixed 60.
- The phone's own video stabilization is on where offered, for the viewfinder too if possible. Without it, or when Strong is chosen, the app steadies the stored recording itself (see below).
- The requested data rate is 20 Mbit/s for 1080p at 30 frames and scales with size and rate. The encoder may use less.
- If a session refuses these extras, it opens once more at the same quality without them; the settings say so.
- A recording may last 60 minutes, or 20 on a warm phone, and at most 3.8 GB or a third of the free space, because the gallery needs its own copy.

### Finishing a recording

`VideoFinishQueue` works on stored recordings one after the other, in the background, and goes on after a restart. It waits while the camera records or the
phone is hot. `VideoFinisher` decodes, draws with OpenGL ES 2 and encodes again; the sound of a steadied video is copied unchanged. The source is only read. It is removed after the
result was published and read back, and only if originals are turned off, or if it was merely the means to a time-lapse or panorama.

- **Steadying.** `MotionMeter` follows about a hundred places between small grey pictures and takes the one movement most of them share. No gyroscope is needed.
  `SteadyPath` plans a calm path inside a margin of at most 9% of each side (Normal) or 15% (Strong), less if less is enough, and corrects the skew of the rolling shutter.
  Frames are averaged with the steadied frame before where they agree, which removes noise. A slow graphics processor gets a lighter program.
  What cannot be repaired: blur inside a single frame, and shaking wider than the margin.
- **Time-lapse.** The speed is chosen so that about half a minute remains. Neighbouring frames are averaged.
- **Slow motion.** A high-speed session where CameraX offers one. Otherwise `BetweenFlow` calculates the frames in between, which can go wrong around fast objects.
- **Panorama.** A slow sweep is recorded, `PanoramaPlanner` places its frames and `PanoramaCanvas` joins narrow strips along the least visible seam. Its detail is that of video frames, not of photos.
- **Pro Video.** The Pro controls during a recording session.

The emulator runs a synthetic shaking film through the real codecs and graphics and compares its movement before and after. That proves the calculation, not how a recording looks on a phone.

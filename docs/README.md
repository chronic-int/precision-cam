# Guide to the code

This describes the app as it is. The plans and reports of finished phases are in [archive](archive/README.md); they
explain how things came to be, and are often no longer true.

## From the button to the photo

1. `camera/AndroidCapabilityProbe` reads what each camera of the phone offers. Nothing is assumed from its model.
2. `camera/CameraCoordinator` owns the camera on the main thread: it opens the session, follows light, focus and heat, and
   decides for every photo how it is taken. `CameraUiState` is all that the screen gets to know.
3. The photo is taken by one of several routes: CameraX, several exposures from the running session, or a session of the
   engine's own in `camera/SensorCapture` for sizes that CameraX does not give. `camera/MakerCapture` uses the modes that the
   phone's maker offers. See "Shutter routes" in the [engine contract](architecture/PRECISION_ENGINE_CONTRACT.md).
4. `media/PhotoRepository` stores it first in a private journal and then in the phone's gallery, so that an interruption
   loses nothing.
5. `media/PhotoFinishQueue` improves it afterwards, one photo at a time, also when the app is closed. The work itself is in
   `core/contracts`: `processing/` merges and finishes, and runs in strips so that memory stays bounded.

Videos go the same way through `camera/VideoFeatureController`, `media/VideoRepository` and `media/VideoFinishQueue`.
`media/VideoFinisher` steadies them with shaders on the graphics chip and can go on after an interruption.

## Where to look

| Package in `app` | What it does |
| --- | --- |
| `camera/` | Sessions, modes, metering, focus, instruments of the viewfinder, tests of the phone |
| `burst/` | Several exposures and how they reach the engine |
| `media/` | Storage, queues, editor, album, search, collages, films, moments and the private album |
| `ui/` | Everything on the screen. `CameraScreen`, `MediaGallery` and `SettingsPage` are the three places to begin |
| `feedback/` | The report that an owner may share, and the trail of what went wrong |

| Package in `core/contracts` | What it does |
| --- | --- |
| `processing/` | Merging, noise, light, colour, detail, portraits, panoramas, documents |
| `video/` | What is recorded, how it is steadied, and when there is room for it |
| `library/` | How the gallery sorts, suggests and recognises |
| `neural/` | A small runtime for the gallery's networks and the person outline |
| `camera/`, `device/`, `performance/` | Sizes, lenses, modes, heat and memory |

## Habits

- Decisions that can be made without Android belong in `core/contracts`, with a test. The app only carries them out.
- Every new text exists in English (`values`) and in Portuguese (`values-pt`, spelled as before the agreement of 1990).
- Controls are at least 48 dp large, have a spoken name, and work with letters of twice the size and with the phone turned.
- Something new must not make the shutter slower. Work that can wait goes into a queue.
- Whatever costs battery, room or privacy is off until the owner switches it on.

## Tests

| Workflow | What it proves |
| --- | --- |
| `p0-verification.yml` | The engine's tests, compilation and lint |
| `p112-laboratory.yml` | The app on Android 10: camera, storage, gallery, recordings, and the same screens several times over |
| `recent-android.yml` | The same tests on Android 14 and 15 |
| `download.yml` | The APK of the website: updating from the version before it, a photo and a video, on Android 10 and 15 |
| `start-time.yml` | How long a cold start takes without and with `baseline-prof.txt`, when that file changes |
| `site.yml` | Builds and checks the website, and publishes it from `main` |

An emulator has a drawn scene instead of a lens, so quality, speed and heat can only be judged on phones. The settings hold
"Test this phone", whose report has no photos and no model name in it.

## Decisions

The reasons for the few things that are hard to change are in [architecture/ADRs](architecture/ADRs).

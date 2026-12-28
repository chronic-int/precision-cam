# Precision Cam

[License](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md) · [Contributing](CONTRIBUTING.md) · [Code of conduct](CODE_OF_CONDUCT.md) · [Security](SECURITY.md)

A camera app for Android 6.0 and later that gives better photos and videos than the phone's own processing, on any phone.
It asks each phone what it can do instead of knowing models, takes several exposures where that helps, and does all of
its work on the phone's processor. There are no accounts, no telemetry and no cloud.

[The website](https://chronic-int.github.io/precision-cam/) offers the APK, tells what is new and explains what the app
may access. The app is experimental: the emulator tests say that it works, and only photos from real phones say how well.

## Where things are

| Folder | What it holds |
| --- | --- |
| `app/` | The Android app: camera, gallery, editor and settings, in Kotlin with Jetpack Compose and CameraX |
| `core/contracts/` | Everything that needs no Android: merging, finishing, portraits, video steadying, the gallery's networks, and the rules for sizes, heat and storage |
| `site/` | The website and the APKs that it offers. [How to publish a version](site/README.md) |
| `tools/` | Checks of the APK and the harnesses that drive the emulators |
| `lab/`, `experiments/` | Separate experiments that are not part of the app |
| `docs/` | [The guide to the code](docs/README.md), and an archive of finished phases |

## Build and test

You need a JDK 25, the Android SDK platform 37.0, build tools 36.0.0 and the platform tools, with `ANDROID_HOME` set.
The Gradle wrapper fetches the rest and checks what it fetched.

```sh
./gradlew :app:assembleLab                 # app/build/outputs/apk/lab/app-lab.apk
./gradlew :core:contracts:test             # the engine; about a minute
./gradlew -PcoreOnly=true :core:contracts:test   # the same without an Android SDK
./gradlew -PcameraTestBuildType=lab :app:lintLab verifyFoundationConfiguration verifyExperimentalIsolation
python3 -m unittest discover -s tools -p 'test_*.py'
python3 -m unittest discover -s site
```

The `lab` variant is the one that people install. It has its own application ID, `com.precisioncam.app.lab`, so it never
touches another installation. Releases are built with `-PlabMeasuredSpeed=true -PprecisionVersionName=x.y.z
-PprecisionVersionCode=n`, which shrinks the code and switches debugging off.

Tests on Android itself run in GitHub Actions on emulators; [the guide](docs/README.md#tests) says which workflow does what.
Never run the harnesses in `tools/` against a phone that belongs to somebody: they install, revoke and delete.

## Rules

- Work on a branch and merge into `main` with a pull request. Whatever reaches `main` under `site/` is published.
- No secrets, signing keys, personal photos, device identifiers or location data in the repository. It is public.
- A claim about photo quality or speed needs a measurement, and says on what it was measured.
- The app uses the network for one thing: once a day it reads the number of the newest version from the project's site.

# Website

The public site at <https://chronic-int.github.io/precision-cam/>, in European Portuguese with the
spelling used in Mozambique, and in English under `/en/`. Every page has its pair in the other language
(`pages/` and `pages/en/`), and the words around them are in `build.py`. Python's standard library builds it; there is nothing to install.

    python3 site/build.py --serve                # http://localhost:8000/precision-cam/
    python3 -m unittest discover -s site         # links, SEO, spelling, checksums and signatures

`.github/workflows/site.yml` checks every pull request and publishes `main`. The owner turns this on
once, in the repository settings: Pages, Source, GitHub Actions.

## Publish a new version

1. Build the APK with the same signing key and a higher `versionCode`:
   `./gradlew -PlabMeasuredSpeed=true -PprecisionVersionName=<version> -PprecisionVersionCode=<code> :app:assembleLab`.
   The first property shrinks the file to what the app uses. With another key, Android refuses to
   update the installed application. The tests compare the certificate.
2. Copy it to `site/apk/precision-cam-<version>.apk`.
3. Add an entry at the top of `versions.json`: name, date, file, one-line summary and what changed,
   and the same summary and changes in English under `en`.
4. Run the tests and push. The workflow "Downloadable APK" updates the previous version to this one on
   Android 10 and 15, takes a photo, records a video and looks for both in the gallery.
   The workflow "What Play Protect says" installs every version of the page on an Android with the Play Store and
   fails when Google warns about one. "Installing by hand" opens the file on ten Androids, from 8 to 16, as a person does.
5. Merge to `main`. Size, checksum, sitemap and structured data are generated.

The five newest versions can be downloaded. When a sixth arrives, delete the file of the oldest one, take `file` out of its
entry and write its checksum there as `sha256`: its history stays on the page.

A version that turns out to be harmful to its users, or that Play Protect blocks, is withdrawn in the same way, with the
reason under `withdrawn` in both languages. It does not count among the five.

Each APK adds 4 to 9 MB to the repository for good, also after it has been deleted here. GitHub Pages allows about 1 GB per site.

## Images

The screens are captures of the application's real interface. The photographs come from the HDR+
Burst Photography Dataset (Hasinoff et al., 2016), CC BY-SA, processed with this project's engine;
the derived images keep that licence. The typeface is National Park, SIL OFL (`assets/fonts/OFL.txt`).

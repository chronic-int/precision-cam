# APK signing and proposed test-distribution architecture

2026-10-20. Private source remains chronic-int/precision-cam. Proposed public
delivery repository: chronic-int/precision-cam-downloads, not created by this
assignment. No APK, Release, Pages site, production key or main change is approved
by this document. P1 implements an internal Natural JPEG camera alpha; physical
compatibility and release approval are separate gates.

## Build channels and stable identity

| Channel | Build / label | Certificate and intended use |
| --- | --- | --- |
| Development | assembleDebug; Precision Cam Dev Preview; default 0.1.12-p1-dev / code 5; debuggable | Android debug key local to developer/runner. Private alpha testing only; no cross-run update guarantee |
| Controlled internal testing | assembleInternalTesting; Precision Cam Internal Preview; non-debuggable, unshrunk unsigned candidate; explicit code >5 | Sign separately with an owner-supplied persistent internal-testing key, then require its pinned SHA-256 fingerprint. BLOCKED until that key and pin exist |
| Production | No production distribution pipeline is configured | Owner separately decides identity, signing custody, release gates and any store enrollment. No production credential is generated or rotated here |

Normal debug and controlled internalTesting retain application ID com.precisioncam.app.
They occupy the same package slot; debug and internal certificates do not become
interchangeable. A development APK may require an explicit data-safe reinstall
before a differently signed internal APK. Within a controlled update train keep
the application ID, signing identity and compatible versionCode sequence stable.
Public releases require strictly increasing codes (positive integers up to
2,100,000,000); do not use timestamps/commit hashes as unchecked versionCodes.
Repeated debug builds retaining code 5 are not a promised public update.

Base version defaults to 0.1.12-p1. Gradle properties precisionVersionName and
precisionVersionCode allow reviewed allocations; build types append -dev or
-internal. An internal candidate requires an explicit precisionVersionCode >5;
that check never allocates the next code or proves it exceeds installed releases.
Maintain an owner-approved allocation ledger before distributing actual updates.
Use semantic preview versions; do not imply stable 1.0 or physical compatibility.
See Android's [versioning rules](https://developer.android.com/studio/publish/versioning).

## Persistent internal signing: blocked prerequisite and prepared path

No keystore/password is in this repository. Internal signing does not fall back
to the debug key and is absent from automatic push/PR CI. An unsigned candidate
is never an installable or approved artifact. The owner must designate an existing
internal-testing key or explicitly authorize its creation elsewhere, its custodian,
encrypted backup and access policy. This is not production-key authorization.
Document its public SHA-256 certificate fingerprint from a trusted certificate
export or `keytool -list -v` against the approved keystore (password prompt), then
pin it independently of the produced APK. Do not invent that fingerprint.

For an authorized operator after those prerequisites:

1. Check out the approved clean source SHA. Allocate a new code and record base
   version. Run the full contract/configuration/Lint checks for the candidate.
   For example, code 6 below is illustrative, not a published allocation:

   ```sh
   ./gradlew :app:assembleInternalTesting :app:lintInternalTesting -PprecisionVersionCode=6 -PprecisionVersionName=0.1.12-p1
   ```

2. Candidate: app/build/outputs/apk/internalTesting/app-internalTesting-unsigned.apk.
   Load PRECISION_INTERNAL_KEYSTORE (absolute path outside the checkout),
   PRECISION_INTERNAL_KEY_ALIAS, PRECISION_INTERNAL_STORE_PASSWORD and
   PRECISION_INTERNAL_KEY_PASSWORD through the approved local secret manager.
   PRECISION_INTERNAL_CERT_SHA256 is the independently approved public pin.
   Do not type passwords into shell history or pass values on command lines.
   Do not use shell tracing, Gradle debug logging, build scans, echo or printenv
   around signing. No secret-loading command or secret value is provided here.

3. Verify alignment before signing. Use Build Tools 36.0.0; preserve the unsigned
   input and sign to a different ignored output. Windows example:

   ```powershell
   New-Item -ItemType Directory -Force app/build/private-signing | Out-Null
   & "$env:ANDROID_HOME/build-tools/36.0.0/zipalign.exe" -c -P 16 4 app/build/outputs/apk/internalTesting/app-internalTesting-unsigned.apk
   if ($LASTEXITCODE -ne 0) { throw 'Candidate alignment failed' }
   & "$env:ANDROID_HOME/build-tools/36.0.0/apksigner.bat" sign --ks "$env:PRECISION_INTERNAL_KEYSTORE" --ks-key-alias "$env:PRECISION_INTERNAL_KEY_ALIAS" --ks-pass env:PRECISION_INTERNAL_STORE_PASSWORD --key-pass env:PRECISION_INTERNAL_KEY_PASSWORD --min-sdk-version 23 --v4-signing-enabled false --out app/build/private-signing/internalTesting-signed.apk app/build/outputs/apk/internalTesting/app-internalTesting-unsigned.apk
   if ($LASTEXITCODE -ne 0) { throw 'Signing failed; do not distribute' }
   $sourceCommit = git rev-parse HEAD
   python tools/apk_bundle.py --apk app/build/private-signing/internalTesting-signed.apk --variant internalTesting --phase p1 --commit $sourceCommit --expected-certificate-sha256 "$env:PRECISION_INTERNAL_CERT_SHA256" --output-dir app/build/distributions/internalTesting
   if ($LASTEXITCODE -ne 0) { throw 'Signed artifact verification failed' }
   ```

   On Linux/macOS use the equivalent Build Tools executables and env-variable
   references; keep secrets out of arguments. The helper runs apksigner verification
   for API 23+, checks v1/v2 signatures, matches the pinned certificate and records
   the APK SHA-256. Do not modify APK bytes after signing. Clear secret environment
   variables from the operator process after signing and lock the keystore again.

4. Retain the final APK, SHA256SUMS and build-metadata.json under controlled private
   access. Verify actual install/update on the target device cohort before making
   installation claims. A valid signature alone is not runtime compatibility proof.
   An apksigner certificate digest is public identity, not a password. APK SHA-256
   identifies the particular bytes and is a different value from certificate SHA-256.

The default debug APK's fingerprint is recorded per run in metadata, never treated
as persistent. Build Tools may warn about AndroidX META-INF entries outside v1
protection; record the warning count. v2 protects the whole APK on supported APIs,
and the SHA-256 covers the downloaded bytes. Do not describe this as zero-warning
signing or authenticated update delivery. Android documents [signing](https://developer.android.com/studio/publish/app-signing)
and [apksigner options](https://developer.android.com/tools/apksigner).

## Delivery boundary and public metadata

```text
PRIVATE source at approved commit
  -> tests + configuration + Lint + Android build
  -> owner-controlled signing + certificate/hash verification + actual device tests
  -> explicit owner approval of exact APK hash/certificate/version/source SHA
  -> PUBLIC downloads repository: versioned GitHub Release asset
  -> GitHub Pages website: pinned download link and verification information
  -> Android Chrome download -> OS package installer
```

GitHub Pages serves HTML/assets and download configuration, not the primary APK
archive. Releases store the versioned APK. The public repository contains only
reviewed distribution/site materials, release notes and sanitized public metadata;
no private source/history, keystores, credentials, private reports or embedded tokens.
Do not mirror the private repository or change its visibility.

Proposed Release tag: `v<versionName>-vc<versionCode>`; for example,
`v0.1.12-p1-internal-vc5`. APK:
`precision-cam-<versionName>-vc<versionCode>-<40-character-source-sha>-internalTesting.apk`.
Each Release also has SHA256SUMS and a curated public build record containing
source SHA, version/code, application ID, minSdk, ABI list, APK hash, certificate
fingerprint and actual test status. Public tags point to commits in the downloads
repository, not automatically to the private source commit. Record both separately.

Proposed Pages download configuration, supplied later to its owner:

```json
{
  "available": false,
  "releaseTag": null,
  "versionName": null,
  "versionCode": null,
  "sourceCommitSha": null,
  "applicationId": "com.precisioncam.app",
  "minAndroidApi": 23,
  "apkFilename": null,
  "apkSha256": null,
  "certificateSha256": null,
  "downloadUrl": null,
  "notice": "P1 internal camera alpha; physical compatibility requires device validation."
}
```

Only after publication and verification set available=true and populate a fixed
HTTPS URL:
`https://github.com/chronic-int/precision-cam-downloads/releases/download/<tag>/<apk-filename>`.
Use versioned tags/assets, not a mutable latest URL (especially for prereleases),
private Actions ZIP links, raw-source URLs or expiring authenticated download URLs.
The website shows version, minimum Android 6.0/API 23, checksum, preview limitation
and installation instructions before the user chooses Download. No embedded GitHub
token, silent update/install or APK execution in the website. The site must display
unavailable while configuration is incomplete. No distribution/site files are
edited or created by this task. GitHub documents [Release links](https://docs.github.com/en/repositories/releasing-projects-on-github/linking-to-releases)
and [Pages hosting](https://docs.github.com/en/pages/getting-started-with-github-pages/what-is-github-pages).

## First release: manual publication after explicit approval

1. Owner reviews the implemented alpha and physical validation separately, selects the exact source SHA and
   preview scope, decides persistent signing identity and authorizes public
   repository creation/publication. A technical green build grants none of these.
2. Build/validate/sign the controlled APK privately, test real installation and
   in-place update with that identity, inspect metadata for unintended disclosure,
   and record the final APK hash and certificate fingerprint. If the public preview
   uses the internal certificate under this same app ID, it establishes an update
   identity: the owner must choose its relationship to future production signing
   before publication. Do not silently rotate it later.
3. Obtain approval naming the exact source SHA, APK SHA-256, certificate, version,
   code, target public tag and disclosure text. Rebuilding/re-signing changes the
   reviewed bytes; submit a changed hash for approval again.
4. Only when authorized, create chronic-int/precision-cam-downloads with curated
   files, create a draft Release and its version tag, upload the exact approved APK,
   checksums and public record, and label it a prerelease/development preview.
   Independently download and verify bytes/signature before publishing the draft.
   This is a public release, not a working-camera launch.
5. After publication, verify the versioned asset unauthenticated, update Pages
   configuration to that URL/hash/version, review the button/notice, and deploy
   the website under its separate approval. Test Android Chrome download and
   installation on the recorded cohort; claim only what was observed.

## Rollback, replacement and future automation

Never overwrite an asset or retarget an existing tag after distribution. A fix or
replacement gets a new version/tag and higher versionCode, with the same approved
certificate and app ID. Preserve old metadata and disclose withdrawal reasons.
For a bad build, immediately withdraw the website link/mark unavailable; pointing
to a previous approved APK can help fresh installs but cannot downgrade a newer
installed version. Existing users need a signed forward fix with a higher code.
Key compromise/loss requires an explicit owner incident/recovery decision; do not
generate a substitute certificate or promise transparent rotation, especially
across API 23 devices.

Optional future automation must be separately approved: manual workflow_dispatch,
protected signing/publication environments with reviewer gates, minimal scoped
credentials for the downloads repository, ephemeral secret files outside caches,
fixed artifact digest/source inputs, independent signature verification and
sanitized provenance. Never expose signing secrets to push/PR jobs or fork code,
and do not upload keystores as artifacts or enable password-containing logs/scans.
No cross-repository token, signing environment, publisher job or Pages deploy is
implemented here. Check current Android developer-registration/distribution
requirements and device policy for intended regions before public delivery;
[official guidance](https://developer.android.com/developer-verification) is evolving.

## Isolated P1.12 laboratories

Camera `lab` uses com.precisioncam.app.lab, version 0.1.12-p1-lab-dev / code5,
minSdk23 and its own private journal/provider and Pictures/Precision Cam Lab gallery album.
Optional :lab:neural uses com.precisioncam.neurallab, version 0.1.12-cpu-lab-dev /
code1, minSdk24. Both are debug/internal experiments, independently installed and
not eligible for public distribution. Their signatures are verified in private
bundles; ephemeral CI debug certificates still provide no cross-run update guarantee.
No stable signing key is created. Never uninstall the normal camera to install a Lab.

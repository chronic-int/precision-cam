# Read-only laboratory installation preflight

The P1.12/P2.1 hosted-runner debug certificates differ from each other and from the
local debug certificate. Same application ID plus a higher versionCode is insufficient
for an in-place update. The original installed signing key is required unless an
owner-approved signing lineage exists. No persistent key or lineage is created here.

`tools/apk_install_preflight.py` verifies both APK signatures and checks the exact
Lab identity, certificate, versionCode, minimum API and retained-file status. It
never installs, uninstalls, clears data, exports a photograph or modifies a journal.
The normal `com.precisioncam.app` package is refused as a candidate.

Set JAVA_HOME and ANDROID_HOME to the documented build tools. Offline comparison:

```powershell
python tools/apk_install_preflight.py --candidate '<candidate Lab APK>' --installed-apk '<previously obtained installed base APK>' --retained-media-status UNKNOWN --output .verification/install-preflight.json
```

UNKNOWN retained status blocks an existing-package update. An offline PRESENT/NONE
value is an explicit operator attestation, not a device observation. `--package-absent`
is likewise an operator assertion for a genuinely absent Lab; it is not a workaround
for a signature mismatch. APK copies are executable packages, never private media.

For a **new owner-authorized physical test session only**, or the explicitly selected
disposable emulator, a read-only installed-package observation can be requested:

```powershell
python tools/apk_install_preflight.py --candidate '<candidate Lab APK>' --serial '<explicit authorized target>' --authorized-device-read --output .verification/install-preflight.json
```

The explicit flag records operator intent; it does not replace human authorization.
No phone read or installation is authorized by running this guide alone. The tool
obtains only the installed base APK for signature inspection, Android API and counts
inside fixed Lab private-media/journal directories. It does not copy media contents,
file names or identifiers into the report. Journal counts are conservative: PRESENT
does not necessarily mean every counted file is an unpublished photograph. If the
debuggable-app inventory is inaccessible, status is UNKNOWN and the update is BLOCKED.

BLOCKED exits with code 2 for compatibility decisions. A tooling/inspection failure
also fails visibly. READY_FOR_OWNER_INSTALL means only that observed installation
constraints match; it is not camera qualification and performs no installation.

When signatures differ, stop. Do not uninstall the existing Lab, clear its data,
lower Android signature checks, reuse a different package's data or claim a new key
can update the old certificate. The owner must decide how to preserve/export retained
media and authorize a future installation/signing plan. Persistent internal signing,
if approved, needs controlled key custody and compatible future version codes.

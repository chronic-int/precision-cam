# Precision Cam — Static Distribution & Architectural Status Website (`distribution/site/`)

This directory contains the self-contained, static development-preview and distribution portal for **Precision Cam**.

- **Source Android Repository:** `chronic-int/precision-cam` (**PRIVATE**)
- **Proposed Public Distribution Repository:** `chronic-int/precision-cam-downloads` (**NOT YET CREATED / NOT DEPLOYED IN P0**)
- **Design System Alignment:** Field-Grade Optical Instrument (`docs/archive/ux/DESIGN_SYSTEM.md` v1.3)
- **Contract Alignment:** Contract Schema `v0.2` (`:app` & `:core:contracts` — packages `device`, `camera`, `processing`, `neural`, `performance`, `video`, `media`)
- **APK Identity Alignment:** Default development build `0.0.1-p0-dev` (`versionCode 1`), optional internal candidate `0.0.1-p0-internal` (`versionCode 1`), Website Preview Revision `0.2-preview`

---

## 1. Architecture & Safety Guarantees

1. **No Invented APK Links (`DEVELOPMENT_PREVIEW` Gate):**
   - Both the static HTML (`index.html`) and the runtime controller (`app.js`) default to **`"Download not yet available"`** (`aria-disabled="true"`, no `href` attribute) while `releaseStatus` in [`release-config.json`](./release-config.json) is `"DEVELOPMENT_PREVIEW"`.
   - In `DEVELOPMENT_PREVIEW`, `apkDownloadUrl`, `apkFileName`, `apkSizeBytes`, `apkSha256`, `signingCertSha256`, `versionName`, and `versionCode` remain `null`.
   - The download button only activates when `release-config.json` specifies:
     - `"releaseStatus": "APPROVED_PUBLIC_RELEASE"`
     - `"apkDownloadUrl"` matching `https://github.com/chronic-int/precision-cam-downloads/releases/download/<tag>/<file>.apk`
     - Valid 64-character hex digests for both `"apkSha256"` and `"signingCertSha256"`.
2. **Explicit Illustrative Simulation Disclaimer:**
   - The interactive **Contract v0.2 Policy & State Simulator** clearly identifies itself in both static HTML (`index.html`) and runtime logic (`app.js`) as an **illustrative browser JavaScript simulation** of `:core:contracts` (`PhotoPolicy.select(...)`, `WorkloadBudget.assess(...)`, and `CameraReducer.reduce(...)`).
   - It never implies that the website is operating an Android camera, reading hardware capabilities, executing compiled Kotlin code directly, running a neural engine, or producing real photos.
3. **Authoritative Kotlin Contract & APK Identity Alignment:**
   - Separates `StillOutput` (`JPEG`, `RAW_DNG`), `PhotoProfile` (`NATURAL`, `PRECISION_ADAPTIVE`, `MAXIMUM_QUALITY`), and `Recipe Fixture` (`P0_SHELL_EMPTY`, `FIXTURE_NOMINAL_ONLY`, `FIXTURE_NOMINAL_AND_MODERATE`) to match `PhotoPolicy.select(...)`.
   - Enforces the exact `:core:contracts` types (`EvidenceOrigin { SYNTHETIC, DEVICE_OBSERVATION }`, `Support { UNKNOWN, UNSUPPORTED, ADVERTISED, VERIFIED }`, 15 `FallbackReason` values, 5 `UnavailableReason` values) and eliminates nonexistent module or method names.
   - Separates website preview revision (`0.2-preview`), contract revision (`0.2`), and Android APK `versionName` (`0.0.1-p0-dev`, `versionCode 1`, `applicationId = "com.precisioncam.app"`).
   - Pins historical internal debug APK sizes and SHA-256 digests to their exact source commits (`ba4e9a6fc9090f4c04f0f4051cb6efc20de8abab`, `df5d96697a415c0367fb55450663486f52cd7523`, `8f8458580b0a8eb1e60676dd72da84b092110ce6`, `8287d0ae92998da28654796772020fa79541582a` / `02428d5eafe1945822d329ba0e935d1caf9c5ea3`, and `7bbad750918299c8d773c143bb41bdc9cb8cb22b`) with explicit Android debug keystore warnings (`CN=Android Debug,O=Android,C=US` — never for public distribution).
4. **Zero External Dependencies or Tracking:**
   - 100% static HTML5, CSS3, SVG, and vanilla ES5/ES6 JavaScript.
   - Zero external fonts, CDNs, analytics beacons, cookies, or tracking scripts.
   - Works both when served over HTTP/HTTPS (GitHub Pages) and when opened directly from disk (`file://`).

---

## 2. File Inventory

| File | Purpose |
| :--- | :--- |
| [`index.html`](./index.html) | Main responsive single-page portal containing all 10 required sections and the illustrative Contract v0.2 policy & state simulator. |
| [`styles.css`](./styles.css) | Field-Grade Optical Instrument stylesheet using surface, ink, and semantic tokens from `docs/archive/ux/DESIGN_SYSTEM.md`. |
| [`app.js`](./app.js) | Release configuration loader, URL/SHA-256 validator, illustrative JavaScript simulation of `PhotoPolicy.select(...)` and `CameraReducer.reduce(...)`, mobile menu toggle, and clipboard copy helpers. |
| [`release-config.json`](./release-config.json) | Single source of truth for release status, separated version metadata (`0.2-preview` vs `0.0.1-p0-dev`), commit-pinned historical internal debug artifacts, and future public release fields. |
| [`favicon.svg`](./favicon.svg) | Optical aperture & deterministic reticle SVG icon. |
| [`.nojekyll`](.nojekyll) | Disables Jekyll processing when published to GitHub Pages. |
| [`validate-site.ps1`](./validate-site.ps1) | Automated PowerShell **static text and JSON-shape validation script** verifying required files, JSON schema, internal links, APK button safety, simulator disclaimers, and absence of deprecated/nonexistent API tokens across `index.html`, `app.js`, `release-config.json`, and `README.md`. |

---

## 3. Local Preview Instructions

You can preview the website locally using any static file server (or by opening `index.html` directly in a browser).

### Option A — Python Built-in HTTP Server (Recommended)
```powershell
python -m http.server 8080 --directory distribution/site
```
Then open `http://localhost:8080` in Chrome, Edge, Firefox, or Safari.

### Option B — Node.js `npx serve`
```powershell
npx serve distribution/site -l 8080
```

### Option C — Direct File Open
Open `distribution/site/index.html` directly in your browser. Because `app.js` embeds the fallback `DEFAULT_RELEASE_CONFIG` matching `release-config.json`, all interactive controls and the development preview status work even without an HTTP server.

---

## 4. Verification & Validation (Static Document & JSON Check Only)

Run the included static validation script from PowerShell:

```powershell
pwsh -NoProfile -ExecutionPolicy Bypass -File .\distribution\site\validate-site.ps1
# Or on Windows PowerShell 5.1:
powershell -NoProfile -ExecutionPolicy Bypass -File .\distribution\site\validate-site.ps1
```

> **Scope Disclaimer:** `validate-site.ps1` performs **static text, HTML/link, and JSON-shape checks only**. Passing this validator does **not** prove runtime Kotlin API equivalence or physical Android device compatibility. Runtime contract behavior is verified by the Gradle `:core:contracts:test` JVM suite (`100` unit tests) and `python -m unittest discover -s tools -p "test_*.py"` (`14` APK policy tests in `tools/test_apk_bundle.py`).

The script verifies:
1. Presence of all 8 required files in `distribution/site/`.
2. Schema validity of `release-config.json`, safe `DEVELOPMENT_PREVIEW` state (`null` public APK fields), separated version metadata (`devApkVersionName = "0.0.1-p0-dev"`, `devApkVersionCode = 1`, `sitePreviewRevision = "0.2-preview"`), and commit-pinned historical debug artifact records.
3. Presence of all 10 required sections (`#hero`, `#platform`, `#status`, `#download`, `#install`, `#changelog`, `#limitations`, `#verification`, `#privacy`, `#feedback`).
4. Resolution of every internal `#anchor` and `./relative` asset reference in `index.html` and absence of external URLs/trackers.
5. Enforcement of `"Download not yet available"` (`aria-disabled="true"`) when no public release is approved.
6. Explicit illustrative JavaScript simulation disclaimers and absence of nonexistent or deprecated API tokens, legacy `EvidenceOrigin` names, unverified APK hashes, or unsafe diagnostic collection commands across `index.html`, `app.js`, `release-config.json`, and `README.md`.

---

## 5. Future Publishing Workflow (`chronic-int/precision-cam-downloads`)

> **Important:** Do **not** publish the private Android source repository (`chronic-int/precision-cam`).

When the repository owner approves a public release build after P1+ physical device sign-off:

1. **Publish Signed APK to GitHub Releases:**
   - Upload the production release-key-signed APK to `https://github.com/chronic-int/precision-cam-downloads/releases`.
2. **Compute Cryptographic Digests:**
   - Compute the APK file SHA-256 (`Get-FileHash .\precision-cam-release.apk -Algorithm SHA256`) and verify the production signing certificate SHA-256 (`apksigner verify --print-certs precision-cam-release.apk`).
3. **Update `release-config.json`:**
   - Set `"releaseStatus": "APPROVED_PUBLIC_RELEASE"`.
   - Set `"versionName"` and `"versionCode"` to the approved release build identity.
   - Set `"apkDownloadUrl"` to the exact `https://github.com/chronic-int/precision-cam-downloads/releases/download/<tag>/<file>.apk` asset URL.
   - Populate `"apkFileName"`, `"apkSizeBytes"`, `"apkSha256"`, and `"signingCertSha256"`.
4. **Re-run Validation & Deploy to GitHub Pages:**
   - Run `.\distribution\site\validate-site.ps1` to confirm schema compliance.
   - Copy the contents of `distribution/site/` to the public `chronic-int/precision-cam-downloads` repository's GitHub Pages branch (`main` or `gh-pages`).

# Precision Cam — Static Distribution Website (`distribution/site/`)

This directory contains the self-contained, static distribution and architectural status website for **Precision Cam**.

- **Source Android Repository:** `chronic-int/precision-cam` (**PRIVATE**)
- **Proposed Public Distribution Repository:** `chronic-int/precision-cam-downloads` (**NOT YET CREATED / NOT DEPLOYED IN P0**)
- **Design System Alignment:** Field-Grade Optical Instrument (`docs/ux/DESIGN_SYSTEM.md` v1.2)
- **Contract Alignment:** Contract Schema `v0.2` (`core:contracts` & `core:cameraruntime`)

---

## 1. Architecture & Safety Guarantees

1. **No Invented APK Links:**
   - Both the static HTML (`index.html`) and the runtime controller (`app.js`) default to **`"Download not yet available"`** (`aria-disabled="true"`, no `href` attribute) while `releaseStatus` in [`release-config.json`](./release-config.json) is `"DEVELOPMENT_PREVIEW"`.
   - The download button only activates when `release-config.json` specifies:
     - `"releaseStatus": "APPROVED_PUBLIC_RELEASE"`
     - `"apkDownloadUrl"` matching `https://github.com/chronic-int/precision-cam-downloads/releases/download/<tag>/<file>.apk`
     - Valid 64-character hex digests for both `"apkSha256"` and `"signingCertSha256"`.
2. **Strict P0 Honesty:**
   - The site explicitly states that Precision Cam is currently in **Phase P0 (Foundation & Contract v0.2 Preview)** and that live camera preview, Photo capture, Video recording, Portrait mode, RAW/DNG capture, and multi-frame processing are **not yet implemented**.
   - It never claims AI enhancement or neural processing.
3. **Zero External Dependencies or Tracking:**
   - 100% static HTML5, CSS3, SVG, and vanilla ES5/ES6 JavaScript.
   - Zero external fonts, CDNs, analytics beacons, cookies, or tracking scripts.
   - Works both when served over HTTP/HTTPS (GitHub Pages) and when opened directly from disk (`file://`).

---

## 2. File Inventory

| File | Purpose |
| :--- | :--- |
| [`index.html`](./index.html) | Main responsive single-page portal containing all 10 required sections and the interactive Contract v0.2 policy simulator. |
| [`styles.css`](./styles.css) | Field-Grade Optical Instrument stylesheet using exact surface, ink, and semantic tokens from `docs/ux/DESIGN_SYSTEM.md`. |
| [`app.js`](./app.js) | Release configuration loader, URL/SHA-256 validator, interactive `PhotoPolicy` / `CameraReducer` simulator, mobile menu toggle, and clipboard copy helpers. |
| [`release-config.json`](./release-config.json) | Single source of truth for release status, version metadata, approved GitHub Release APK URL, and SHA-256 digests. |
| [`favicon.svg`](./favicon.svg) | Optical aperture & deterministic reticle SVG icon. |
| [`.nojekyll`](./.nojekyll) | Disables Jekyll processing when published to GitHub Pages. |
| [`validate-site.ps1`](./validate-site.ps1) | Automated PowerShell validation script verifying files, JSON schema, internal links, and APK button safety. |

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

## 4. Verification & Validation

Run the included validation script from PowerShell:

```powershell
pwsh -NoProfile -ExecutionPolicy Bypass -File .\distribution\site\validate-site.ps1
# Or on Windows PowerShell 5.1:
powershell -NoProfile -ExecutionPolicy Bypass -File .\distribution\site\validate-site.ps1
```

The script verifies:
1. Presence of all 8 required files in `distribution/site/`.
2. Schema validity of `release-config.json` and safe `DEVELOPMENT_PREVIEW` state.
3. Presence of all 10 required sections (`#hero`, `#platform`, `#status`, `#download`, `#install`, `#changelog`, `#limitations`, `#verification`, `#privacy`, `#feedback`).
4. Resolution of every internal `#anchor` and `./relative` asset reference in `index.html`.
5. Absence of external URLs/trackers and enforcement of `"Download not yet available"` when no public release is approved.

---

## 5. Future Publishing Workflow (`chronic-int/precision-cam-downloads`)

> **Important:** Do **not** publish the private Android source repository (`chronic-int/precision-cam`).

When the repository owner approves a public release build after P1+ physical device sign-off:

1. **Publish Signed APK to GitHub Releases:**
   - Upload the signed release APK to `https://github.com/chronic-int/precision-cam-downloads/releases`.
2. **Compute Cryptographic Digests:**
   - Compute the APK file SHA-256 (`Get-FileHash .\precision-cam-release.apk -Algorithm SHA256`) and verify the signing certificate SHA-256 (`apksigner verify --print-certs precision-cam-release.apk`).
3. **Update `release-config.json`:**
   - Set `"releaseStatus": "APPROVED_PUBLIC_RELEASE"`.
   - Set `"apkDownloadUrl"` to the exact `https://github.com/chronic-int/precision-cam-downloads/releases/download/<tag>/<file>.apk` asset URL.
   - Populate `"apkFileName"`, `"apkSizeBytes"`, `"apkSha256"`, and `"signingCertSha256"`.
4. **Re-run Validation & Deploy to GitHub Pages:**
   - Run `.\distribution\site\validate-site.ps1` to confirm schema compliance.
   - Copy the contents of `distribution/site/` to the public `chronic-int/precision-cam-downloads` repository's GitHub Pages branch (`main` or `gh-pages`).

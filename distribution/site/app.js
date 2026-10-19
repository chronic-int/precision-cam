/**
 * PRECISION CAM — Static Distribution Site Controller & Illustrative Contract v0.2 Simulator
 * Zero external dependencies, zero tracking.
 *
 * IMPORTANT:
 * 1. Client-side configuration validation checks JSON field shapes only so malformed or
 *    incomplete config never enables the download button. It does NOT fetch APK bytes,
 *    verify cryptographic signatures, or replace offline apksigner / SHA-256 verification
 *    and explicit owner release approval.
 * 2. The interactive policy widget is an ILLUSTRATIVE JAVASCRIPT SIMULATION of the
 *    pure Kotlin rules in PhotoPolicy.select(...) and CameraReducer.reduce(...).
 *    It does NOT operate an Android camera, read hardware capabilities, execute Kotlin
 *    bytecode directly, run a neural engine, or produce image-quality measurements.
 */
(function () {
  "use strict";

  var DEFAULT_RELEASE_CONFIG = {
    schemaVersion: "1.0",
    sitePreviewRevision: "0.2-preview",
    contractRevision: "0.2",
    productName: "Precision Cam",
    applicationId: "com.precisioncam.app",
    publicDistributionRepo: "chronic-int/precision-cam-downloads",
    sourceRepoVisibility: "PRIVATE",
    releaseStatus: "DEVELOPMENT_PREVIEW",
    milestone: "P0 — Foundation, Contract v0.2 & UX/QA Preview (No Camera Implementation Yet)",
    devApkVersionName: "0.0.1-p0-dev",
    devApkVersionCode: 1,
    devApkLabel: "Precision Cam Dev Preview",
    internalCandidateVersionName: "0.0.1-p0-internal",
    versionName: null,
    versionCode: null,
    releaseTag: null,
    sourceCommitSha: null,
    reviewedIntegrationBaselineSha: "d42c19d80ebc751bf5dabdc9f828fa64e653eaf6",
    codexTechnicalTruthSha: "df5d96697a415c0367fb55450663486f52cd7523",
    codexTestedInputSha: "ba4e9a6fc9090f4c04f0f4051cb6efc20de8abab",
    minSdk: 23,
    targetSdk: 37,
    compileSdk: 37,
    updatedDate: "2026-10-19",
    apkDownloadUrl: null,
    apkFileName: null,
    apkSizeBytes: null,
    apkSha256: null,
    signingCertSha256: null,
    signingSubject:
      "BLOCKED — Pending Owner-Supplied Persistent Keystore & Independently Pinned Certificate Fingerprint",
    statusNotice:
      "Download not yet available. Precision Cam is currently in Phase P0 (Architecture, Contract v0.2 & UX/QA Foundation Preview). The Android app module builds a non-functional foundation status shell (0.0.1-p0-dev, versionCode 1) for internal build verification only. No public APK has been released, and live camera capture is not yet implemented."
  };

  var APPROVED_RELEASE_URL_PATTERN =
    /^https:\/\/github\.com\/chronic-int\/precision-cam-downloads\/releases\/download\/[A-Za-z0-9._-]+\/[A-Za-z0-9._-]+\.apk$/;
  var SHA256_HEX_PATTERN = /^[a-f0-9]{64}$/i;
  var GIT_SHA_PATTERN = /^[a-f0-9]{40}$/i;

  // Shape-only guard ensuring malformed, partial, or preview JSON never enables the download button.
  function isApprovedReleaseConfig(cfg) {
    if (!cfg || typeof cfg !== "object") return false;
    if (cfg.releaseStatus !== "APPROVED_PUBLIC_RELEASE") return false;
    if (typeof cfg.versionName !== "string" || cfg.versionName.length === 0) return false;
    if (typeof cfg.versionCode !== "number" || !isFinite(cfg.versionCode) || cfg.versionCode < 1) {
      return false;
    }
    if (typeof cfg.sourceCommitSha !== "string" || !GIT_SHA_PATTERN.test(cfg.sourceCommitSha)) {
      return false;
    }
    if (typeof cfg.apkDownloadUrl !== "string" || !APPROVED_RELEASE_URL_PATTERN.test(cfg.apkDownloadUrl)) {
      return false;
    }
    if (typeof cfg.apkSha256 !== "string" || !SHA256_HEX_PATTERN.test(cfg.apkSha256)) {
      return false;
    }
    if (typeof cfg.signingCertSha256 !== "string" || !SHA256_HEX_PATTERN.test(cfg.signingCertSha256)) {
      return false;
    }
    return true;
  }

  function formatBytes(bytes) {
    if (typeof bytes !== "number" || !isFinite(bytes) || bytes <= 0) return "Pending release";
    var mb = bytes / (1024 * 1024);
    return mb.toFixed(2) + " MB (" + bytes.toLocaleString() + " bytes)";
  }

  function applyReleaseConfig(cfg) {
    var safeCfg = cfg && typeof cfg === "object" ? cfg : DEFAULT_RELEASE_CONFIG;
    var approved = isApprovedReleaseConfig(safeCfg);
    var downloadBtn = document.getElementById("apk-download-btn");
    var downloadStatusBadge = document.getElementById("download-status-badge");
    var downloadStatusText = document.getElementById("download-status-text");
    var metaSiteRevision = document.getElementById("meta-site-revision");
    var metaContractRevision = document.getElementById("meta-contract-revision");
    var metaDevApkVersion = document.getElementById("meta-dev-apk-version");
    var metaPublicVersion = document.getElementById("meta-public-version");
    var metaFileName = document.getElementById("meta-filename");
    var metaFileSize = document.getElementById("meta-filesize");
    var releaseShaEl = document.getElementById("release-apk-sha256");
    var signingCertEl = document.getElementById("release-cert-sha256");

    if (metaSiteRevision) {
      metaSiteRevision.textContent = safeCfg.sitePreviewRevision || DEFAULT_RELEASE_CONFIG.sitePreviewRevision;
    }
    if (metaContractRevision) {
      metaContractRevision.textContent =
        "Contract v" + (safeCfg.contractRevision || DEFAULT_RELEASE_CONFIG.contractRevision);
    }
    if (metaDevApkVersion) {
      var devVer = safeCfg.devApkVersionName || DEFAULT_RELEASE_CONFIG.devApkVersionName;
      var devCode =
        typeof safeCfg.devApkVersionCode === "number"
          ? safeCfg.devApkVersionCode
          : DEFAULT_RELEASE_CONFIG.devApkVersionCode;
      metaDevApkVersion.textContent = devVer + " (versionCode " + devCode + ")";
    }

    if (approved) {
      if (downloadBtn) {
        downloadBtn.setAttribute("href", safeCfg.apkDownloadUrl);
        downloadBtn.removeAttribute("aria-disabled");
        downloadBtn.classList.remove("btn--disabled");
        downloadBtn.classList.add("btn--primary");
        downloadBtn.textContent =
          "Download Signed APK (" + safeCfg.versionName + " · vc" + safeCfg.versionCode + ")";
      }
      if (downloadStatusBadge) {
        downloadStatusBadge.className = "status-pill status-pill--green";
        downloadStatusBadge.textContent = "CONFIGURED PUBLIC RELEASE ASSET";
      }
      if (downloadStatusText) {
        downloadStatusText.textContent =
          "Configured GitHub Release asset in " +
          safeCfg.publicDistributionRepo +
          " (source SHA " +
          safeCfg.sourceCommitSha.substring(0, 12) +
          "). Always verify the APK SHA-256 and independently pinned signing certificate fingerprint before installing.";
      }
      if (metaPublicVersion) {
        metaPublicVersion.textContent = safeCfg.versionName + " (versionCode " + safeCfg.versionCode + ")";
      }
      if (metaFileName) metaFileName.textContent = safeCfg.apkFileName || "precision-cam-release.apk";
      if (metaFileSize) metaFileSize.textContent = formatBytes(safeCfg.apkSizeBytes);
      if (releaseShaEl) releaseShaEl.textContent = safeCfg.apkSha256.toLowerCase();
      if (signingCertEl) signingCertEl.textContent = safeCfg.signingCertSha256.toLowerCase();
    } else {
      // Strictly keep download disabled when not in an approved public release state
      if (downloadBtn) {
        downloadBtn.removeAttribute("href");
        downloadBtn.setAttribute("aria-disabled", "true");
        downloadBtn.classList.remove("btn--primary");
        downloadBtn.classList.add("btn--disabled");
        downloadBtn.textContent = "Download not yet available";
      }
      if (downloadStatusBadge) {
        downloadStatusBadge.className = "status-pill status-pill--amber";
        downloadStatusBadge.textContent = "DEVELOPMENT PREVIEW — NO PUBLIC APK";
      }
      if (downloadStatusText) {
        downloadStatusText.textContent =
          safeCfg.statusNotice || DEFAULT_RELEASE_CONFIG.statusNotice;
      }
      if (metaPublicVersion) metaPublicVersion.textContent = "None (Not yet published)";
      if (metaFileName) metaFileName.textContent = "null (Public download disabled)";
      if (metaFileSize) metaFileSize.textContent = "N/A — No public release artifact";
      if (releaseShaEl) {
        releaseShaEl.textContent = "null — Pending first owner-approved public release APK";
      }
      if (signingCertEl) {
        releaseShaEl &&
          (signingCertEl.textContent =
            "null — BLOCKED on owner-supplied persistent keystore & pinned fingerprint");
      }
    }
  }

  function initReleaseConfig() {
    applyReleaseConfig(DEFAULT_RELEASE_CONFIG);
    if (typeof window.fetch === "function" && window.location.protocol.indexOf("http") === 0) {
      window
        .fetch("./release-config.json", { cache: "no-store" })
        .then(function (res) {
          if (!res.ok) throw new Error("Config fetch status " + res.status);
          return res.json();
        })
        .then(function (json) {
          applyReleaseConfig(json);
        })
        .catch(function () {
          applyReleaseConfig(DEFAULT_RELEASE_CONFIG);
        });
    }
  }

  // Illustrative JavaScript simulation of PhotoPolicy.select(...) evaluation order
  function initPolicySimulator() {
    var state = {
      output: "JPEG",
      profile: "NATURAL",
      scenario: "P0_SHELL_EMPTY",
      thermal: "NOMINAL"
    };

    var outputButtons = document.querySelectorAll("[data-sim-output]");
    var profileButtons = document.querySelectorAll("[data-sim-profile]");
    var scenarioButtons = document.querySelectorAll("[data-sim-scenario]");
    var thermalButtons = document.querySelectorAll("[data-sim-thermal]");
    var hudProfilePill = document.getElementById("hud-profile-pill");
    var hudThermalPill = document.getElementById("hud-thermal-pill");
    var simOutputBox = document.getElementById("sim-decision-output");

    function renderSimulation() {
      if (!simOutputBox) return;

      var out = state.output;
      var prof = state.profile;
      var scen = state.scenario;
      var therm = state.thermal;
      var pillText = "";
      var decisionText = "";
      var boxClass = "sim-output-box";

      if (hudThermalPill) {
        hudThermalPill.textContent = "THERMAL: " + therm;
      }

      if (therm === "CRITICAL") {
        pillText = "UNAVAILABLE · CRITICAL_THERMAL";
        decisionText =
          "[Illustrative JS Simulation] PhotoPolicy.select(...) returns PhotoDecision.Unavailable(reason = UnavailableReason.CRITICAL_THERMAL). Note: PhotoPolicy.select is a pure selector and does not invoke CameraReducer; a future coordinator separately dispatches CameraEvent.CriticalThermal to CameraReducer.reduce(state, event), which sets thermalBlocked = true, RecoveryState.COOLING_DOWN, cancels optional processing, finalizes active video before RELEASE_CAMERA, and blocks Retry/Open even if a later CameraFailed occurs.";
        boxClass = "sim-output-box is-blocked";
      } else if (out === "RAW_DNG") {
        if (prof === "NATURAL") {
          pillText = "RAW_DNG · NAT (NO BYPASS)";
          decisionText =
            "[Illustrative JS Simulation — Assumed verified Feature.RAW + 2-output RAW_SENSOR baseline session] PhotoPolicy.select(...) returns PhotoDecision.Available(pipeline = PhotoPipeline.BASELINE_RAW, requestedProfile = NATURAL, plannedProfile = NATURAL, recipe = null, fallbackReasons = emptySet()). Natural RAW has no RAW_BYPASSES_PROCESSING or thermal fallback reason.";
          boxClass = "sim-output-box";
        } else {
          pillText = "RAW_DNG · " + (prof === "PRECISION_ADAPTIVE" ? "ADP" : "MAX") + " -> NAT";
          decisionText =
            "[Illustrative JS Simulation — Assumed verified Feature.RAW + 2-output RAW_SENSOR baseline session] PhotoPolicy.select(...) returns PhotoDecision.Available(pipeline = PhotoPipeline.BASELINE_RAW, requestedProfile = " +
            prof +
            ", plannedProfile = NATURAL, recipe = null, fallbackReasons = setOf(FallbackReason.RAW_BYPASSES_PROCESSING)). RAW never silently becomes JPEG.";
          boxClass = "sim-output-box is-fallback";
        }
      } else if (prof === "NATURAL") {
        pillText = "JPEG · PROFILE: NAT";
        decisionText =
          "[Illustrative JS Simulation — Assumed verified 2-output JPEG baseline session] PhotoPolicy.select(...) returns PhotoDecision.Available(pipeline = PhotoPipeline.BASELINE_JPEG, requestedProfile = NATURAL, plannedProfile = NATURAL, recipe = null, fallbackReasons = emptySet()). Baseline OEM JPEG route bypasses multi-frame budget/thermal assessment (fallbackReasons is empty even when thermalState is " +
          therm +
          ").";
        boxClass = "sim-output-box";
      } else if (scen === "P0_SHELL_EMPTY") {
        pillText = (prof === "PRECISION_ADAPTIVE" ? "ADP" : "MAX") + " -> NAT (NO RECIPES)";
        decisionText =
          "[Illustrative JS Simulation — Actual P0 App State: recipes = emptyList()] Because no RecipeRegistration candidates exist in P0, PhotoPolicy.select(...) returns PhotoDecision.Available(pipeline = PhotoPipeline.BASELINE_JPEG, requestedProfile = " +
          prof +
          ", plannedProfile = NATURAL, recipe = null, fallbackReasons = setOf(FallbackReason.PROFILE_NOT_QUALIFIED)) BEFORE WorkloadBudget.assess(...) is evaluated.";
        boxClass = "sim-output-box is-fallback";
      } else {
        // Hypothetical fixture with an implemented, DEVICE_OBSERVATION-qualified recipe and verified YUV session
        var qualifiedForCurrentThermal =
          therm === "NOMINAL" ||
          ((therm === "LIGHT" || therm === "MODERATE") && scen === "FIXTURE_NOMINAL_AND_MODERATE");

        if (therm === "UNKNOWN") {
          pillText = (prof === "PRECISION_ADAPTIVE" ? "ADP" : "MAX") + " -> NAT";
          decisionText =
            "[Illustrative JS Simulation — Assumed qualified recipe fixture] WorkloadBudget.assess(...) reports ResourceLimit.THERMAL_UNKNOWN -> PhotoDecision.Available(pipeline = PhotoPipeline.BASELINE_JPEG, requestedProfile = " +
            prof +
            ", plannedProfile = NATURAL, recipe = null, fallbackReasons = setOf(FallbackReason.THERMAL_UNKNOWN)). Never labeled as 'Device warm'.";
          boxClass = "sim-output-box is-fallback";
        } else if (therm === "SEVERE") {
          pillText = (prof === "PRECISION_ADAPTIVE" ? "ADP" : "MAX") + " -> NAT";
          decisionText =
            "[Illustrative JS Simulation — Assumed qualified recipe fixture] WorkloadBudget.assess(...) reports ResourceLimit.THERMAL_THROTTLED -> PhotoDecision.Available(pipeline = PhotoPipeline.BASELINE_JPEG, requestedProfile = " +
            prof +
            ", plannedProfile = NATURAL, recipe = null, fallbackReasons = setOf(FallbackReason.THERMAL_THROTTLED)). SEVERE cannot be overridden by qualification.";
          boxClass = "sim-output-box is-fallback";
        } else if (!qualifiedForCurrentThermal) {
          pillText = (prof === "PRECISION_ADAPTIVE" ? "ADP" : "MAX") + " -> NAT";
          decisionText =
            "[Illustrative JS Simulation — Assumed fixture where measuredThermalStates = setOf(NOMINAL)] Because " +
            therm +
            " is absent from qualification.measuredThermalStates, WorkloadBudget.assess(...) reports ResourceLimit.THERMAL_UNQUALIFIED -> PhotoDecision.Available(pipeline = PhotoPipeline.BASELINE_JPEG, requestedProfile = " +
            prof +
            ", plannedProfile = NATURAL, recipe = null, fallbackReasons = setOf(FallbackReason.THERMAL_UNQUALIFIED)).";
          boxClass = "sim-output-box is-fallback";
        } else {
          pillText = (prof === "PRECISION_ADAPTIVE" ? "ADP" : "MAX") + " · MULTI_FRAME (SIM)";
          decisionText =
            "[Illustrative JS Simulation — Hypothetical future fixture with installed engine, verified PRIVATE_PREVIEW + YUV_420_888 session, DEVICE_OBSERVATION RecipeQualification covering " +
            therm +
            ", and fitting WorkloadBudget] PhotoPolicy.select(...) plans PhotoDecision.Available(pipeline = PhotoPipeline.MULTI_FRAME, requestedProfile = " +
            prof +
            ", plannedProfile = " +
            prof +
            ", recipe = spec, fallbackReasons = emptySet()). Not active in P0.";
          boxClass = "sim-output-box";
        }
      }

      if (hudProfilePill) hudProfilePill.textContent = pillText;
      simOutputBox.className = boxClass;
      simOutputBox.textContent = decisionText;
    }

    function bindGroup(buttons, attrName, stateKey) {
      buttons.forEach(function (btn) {
        btn.addEventListener("click", function () {
          var val = btn.getAttribute(attrName);
          if (val) state[stateKey] = val;
          buttons.forEach(function (b) {
            b.setAttribute("aria-pressed", b === btn ? "true" : "false");
          });
          renderSimulation();
        });
      });
    }

    bindGroup(outputButtons, "data-sim-output", "output");
    bindGroup(profileButtons, "data-sim-profile", "profile");
    bindGroup(scenarioButtons, "data-sim-scenario", "scenario");
    bindGroup(thermalButtons, "data-sim-thermal", "thermal");

    renderSimulation();
  }

  function initMobileNavAndCopyButtons() {
    var navToggle = document.getElementById("mobile-nav-toggle");
    var siteNav = document.getElementById("site-nav");

    if (navToggle && siteNav) {
      navToggle.addEventListener("click", function () {
        var expanded = navToggle.getAttribute("aria-expanded") === "true";
        navToggle.setAttribute("aria-expanded", expanded ? "false" : "true");
        siteNav.classList.toggle("is-open", !expanded);
      });

      siteNav.querySelectorAll("a").forEach(function (link) {
        link.addEventListener("click", function () {
          navToggle.setAttribute("aria-expanded", "false");
          siteNav.classList.remove("is-open");
        });
      });
    }

    var copyButtons = document.querySelectorAll("[data-copy-target]");
    copyButtons.forEach(function (btn) {
      btn.addEventListener("click", function () {
        var targetId = btn.getAttribute("data-copy-target");
        var targetEl = targetId ? document.getElementById(targetId) : null;
        if (!targetEl) return;
        var text = targetEl.textContent.trim();
        if (navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(text).then(function () {
            var original = btn.textContent;
            btn.textContent = "Copied";
            setTimeout(function () {
              btn.textContent = original;
            }, 1800);
          });
        }
      });
    });
  }

  document.addEventListener("DOMContentLoaded", function () {
    initReleaseConfig();
    initPolicySimulator();
    initMobileNavAndCopyButtons();
  });
})();

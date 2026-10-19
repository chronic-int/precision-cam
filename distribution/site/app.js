/**
 * PRECISION CAM — Static Distribution Site Controller & Contract v0.2 Simulator
 * Zero external dependencies, zero tracking, strict release asset verification.
 */
(function () {
  "use strict";

  // Fallback embedded configuration identical to release-config.json so the page
  // works both on GitHub Pages (HTTP/HTTPS) and when opened directly via file://
  var DEFAULT_RELEASE_CONFIG = {
    schemaVersion: "1.0",
    productName: "Precision Cam",
    publicDistributionRepo: "chronic-int/precision-cam-downloads",
    sourceRepoVisibility: "PRIVATE",
    releaseStatus: "DEVELOPMENT_PREVIEW",
    milestone: "P0 — Foundation & Contract v0.2 Architecture Preview",
    versionName: "0.2.0-p0-preview",
    contractSchemaVersion: "0.2",
    minSdk: 23,
    targetSdk: 37,
    compileSdk: 37,
    updatedDate: "2026-10-19",
    apkDownloadUrl: null,
    apkFileName: null,
    apkSizeBytes: null,
    apkSha256: null,
    signingCertSha256: null,
    signingSubject: "Pending Owner-Approved Release Keystore (Not Yet Published)",
    ciVerification: {
      contractUnitTests: "98 / 98 PASS (Pure JVM Contract Simulations)",
      androidDebugBuild: "PASS (:app:assembleDebug)",
      androidLint: "PASS (0 issues in SARIF)",
      runtimeDeviceTests: "NOT RUN (P0 Foundation Shell Only — No Camera Implementation Yet)",
      localDebugReferenceSha256: "467346045b365530ad493e3a8bc51ea3101679b3428634eb6313ad956d354f35"
    },
    statusNotice:
      "Download not yet available. Precision Cam is currently in Phase P0 (Architecture, Contract v0.2 & UX/QA Foundation Preview). No public APK has been released yet, and live camera capture is not yet implemented."
  };

  var APPROVED_RELEASE_URL_PATTERN =
    /^https:\/\/github\.com\/chronic-int\/precision-cam-downloads\/releases\/download\/[A-Za-z0-9._-]+\/[A-Za-z0-9._-]+\.apk$/;
  var SHA256_HEX_PATTERN = /^[a-f0-9]{64}$/i;

  function isApprovedReleaseConfig(cfg) {
    if (!cfg || typeof cfg !== "object") return false;
    if (cfg.releaseStatus !== "APPROVED_PUBLIC_RELEASE") return false;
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
    var approved = isApprovedReleaseConfig(cfg);
    var downloadBtn = document.getElementById("apk-download-btn");
    var downloadStatusBadge = document.getElementById("download-status-badge");
    var downloadStatusText = document.getElementById("download-status-text");
    var metaVersion = document.getElementById("meta-version");
    var metaMilestone = document.getElementById("meta-milestone");
    var metaFileName = document.getElementById("meta-filename");
    var metaFileSize = document.getElementById("meta-filesize");
    var releaseShaEl = document.getElementById("release-apk-sha256");
    var signingCertEl = document.getElementById("release-cert-sha256");

    if (metaVersion && cfg.versionName) metaVersion.textContent = cfg.versionName;
    if (metaMilestone && cfg.milestone) metaMilestone.textContent = cfg.milestone;

    if (approved) {
      if (downloadBtn) {
        downloadBtn.setAttribute("href", cfg.apkDownloadUrl);
        downloadBtn.removeAttribute("aria-disabled");
        downloadBtn.classList.remove("btn--disabled");
        downloadBtn.classList.add("btn--primary");
        downloadBtn.textContent = "Download Signed APK (" + (cfg.versionName || "Release") + ")";
      }
      if (downloadStatusBadge) {
        downloadStatusBadge.className = "status-pill status-pill--green";
        downloadStatusBadge.textContent = "APPROVED PUBLIC RELEASE";
      }
      if (downloadStatusText) {
        downloadStatusText.textContent =
          "Verified GitHub Release asset from " +
          cfg.publicDistributionRepo +
          ". Verify the SHA-256 digest below before installing.";
      }
      if (metaFileName) metaFileName.textContent = cfg.apkFileName || "precision-cam-release.apk";
      if (metaFileSize) metaFileSize.textContent = formatBytes(cfg.apkSizeBytes);
      if (releaseShaEl) releaseShaEl.textContent = cfg.apkSha256.toLowerCase();
      if (signingCertEl) signingCertEl.textContent = cfg.signingCertSha256.toLowerCase();
    } else {
      // Strictly enforce no invented APK link when not approved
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
          cfg.statusNotice || DEFAULT_RELEASE_CONFIG.statusNotice;
      }
      if (metaFileName) metaFileName.textContent = "None (P0 Development Preview)";
      if (metaFileSize) metaFileSize.textContent = "N/A — Not yet published";
      if (releaseShaEl) {
        releaseShaEl.textContent = "Pending first owner-approved public release APK";
      }
      if (signingCertEl) {
        signingCertEl.textContent = "Pending owner release signing certificate publication";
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

  // Interactive Contract v0.2 Policy Simulator in the Hero Instrument Card
  function initPolicySimulator() {
    var state = {
      profile: "NATURAL",
      thermal: "NOMINAL"
    };

    var profileButtons = document.querySelectorAll("[data-sim-profile]");
    var thermalButtons = document.querySelectorAll("[data-sim-thermal]");
    var hudProfilePill = document.getElementById("hud-profile-pill");
    var hudThermalPill = document.getElementById("hud-thermal-pill");
    var simOutputBox = document.getElementById("sim-decision-output");

    function renderSimulation() {
      if (!simOutputBox) return;

      var p = state.profile;
      var t = state.thermal;
      var decisionText = "";
      var pillText = "";
      var boxClass = "sim-output-box";

      if (hudThermalPill) {
        hudThermalPill.textContent = "THERMAL: " + t;
      }

      if (t === "CRITICAL") {
        pillText = "BLOCKED · COOLING_DOWN";
        decisionText =
          "PhotoDecision.Unavailable(CRITICAL_THERMAL) -> CameraReducer sets thermalBlocked = true, RecoveryState.COOLING_DOWN, cancels optional processing, and finalizes active video before RELEASE_CAMERA.";
        boxClass = "sim-output-box is-blocked";
      } else if (p === "RAW_DNG") {
        pillText = "RAW · BASELINE_RAW";
        decisionText =
          "PhotoDecision.Available(pipeline = BASELINE_RAW, plannedProfile = NATURAL, fallbackReasons = [RAW_BYPASSES_PROCESSING]). Requires Support.VERIFIED for Feature.RAW + RAW_SENSOR session; never substitutes JPEG.";
        boxClass = "sim-output-box";
      } else if (p === "NATURAL") {
        pillText = "PROFILE: NAT";
        decisionText =
          "PhotoDecision.Available(pipeline = BASELINE_JPEG, requestedProfile = NATURAL, plannedProfile = NATURAL, fallbackReasons = []). Single-frame verified SDR route.";
        boxClass = "sim-output-box";
      } else if (t === "UNKNOWN") {
        pillText = p === "PRECISION_ADAPTIVE" ? "ADP -> NAT" : "MAX -> NAT";
        decisionText =
          "PhotoDecision.Available(pipeline = BASELINE_JPEG, plannedProfile = NATURAL, fallbackReasons = [THERMAL_UNKNOWN]). Conservative baseline on legacy API 23–28; never labeled as 'Device warm'.";
        boxClass = "sim-output-box is-fallback";
      } else if (t === "MODERATE_UNQUALIFIED") {
        pillText = p === "PRECISION_ADAPTIVE" ? "ADP -> NAT" : "MAX -> NAT";
        decisionText =
          "PhotoDecision.Available(pipeline = BASELINE_JPEG, plannedProfile = NATURAL, fallbackReasons = [THERMAL_UNQUALIFIED]). MODERATE is not in RecipeQualification.measuredThermalStates; falls back to Natural.";
        boxClass = "sim-output-box is-fallback";
      } else if (t === "SEVERE") {
        pillText = p === "PRECISION_ADAPTIVE" ? "ADP -> NAT" : "MAX -> NAT";
        decisionText =
          "PhotoDecision.Available(pipeline = BASELINE_JPEG, plannedProfile = NATURAL, fallbackReasons = [THERMAL_THROTTLED]). Severe thermal status forces single-frame baseline.";
        boxClass = "sim-output-box is-fallback";
      } else {
        // NOMINAL or MODERATE_QUALIFIED in P0 preview (no engine installed in P0 shell)
        pillText = p === "PRECISION_ADAPTIVE" ? "ADP (P0 SIM)" : "MAX (P0 SIM)";
        decisionText =
          "In P0 Shell: fallbackReasons = [PROFILE_NOT_QUALIFIED] (no runtime engine installed yet). In 1.0 when RecipeQualification & YUV session are DEVICE_OBSERVATION verified for " +
          t +
          ": plans PhotoPipeline.MULTI_FRAME.";
        boxClass = "sim-output-box is-fallback";
      }

      if (hudProfilePill) hudProfilePill.textContent = pillText;
      simOutputBox.className = boxClass;
      simOutputBox.textContent = decisionText;
    }

    profileButtons.forEach(function (btn) {
      btn.addEventListener("click", function () {
        state.profile = btn.getAttribute("data-sim-profile") || "NATURAL";
        profileButtons.forEach(function (b) {
          b.setAttribute("aria-pressed", b === btn ? "true" : "false");
        });
        renderSimulation();
      });
    });

    thermalButtons.forEach(function (btn) {
      btn.addEventListener("click", function () {
        state.thermal = btn.getAttribute("data-sim-thermal") || "NOMINAL";
        thermalButtons.forEach(function (b) {
          b.setAttribute("aria-pressed", b === btn ? "true" : "false");
        });
        renderSimulation();
      });
    });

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

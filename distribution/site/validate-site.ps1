<#
.SYNOPSIS
  Validates the Precision Cam static download website in distribution/site/.
.DESCRIPTION
  Verifies required files, JSON release configuration schema, separated APK/site
  version identities (0.0.1-p0-dev vs 0.2-preview), internal HTML anchor and asset
  links, absence of external tracking/CDN dependencies, all 10 required product
  sections, safe "Download not yet available" behavior when no public APK is
  approved, explicit illustrative JavaScript simulation disclaimers, and absence
  of nonexistent/deprecated API symbols or unsafe diagnostic requests.
#>
$ErrorActionPreference = "Stop"
$siteDir = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host "=== Precision Cam Static Site Validator ===" -ForegroundColor Cyan

# 1. Required files check
$requiredFiles = @(
  "index.html",
  "styles.css",
  "app.js",
  "release-config.json",
  "favicon.svg",
  ".nojekyll",
  "README.md",
  "validate-site.ps1"
)

foreach ($file in $requiredFiles) {
  $fullPath = Join-Path $siteDir $file
  if (-not (Test-Path -LiteralPath $fullPath)) {
    throw "Missing required site file: $file"
  }
}
Write-Host "[PASS] All $($requiredFiles.Count) required site files present." -ForegroundColor Green

# 2. Validate release-config.json schema, separated version identities & APK safety rules
$configPath = Join-Path $siteDir "release-config.json"
$config = Get-Content -LiteralPath $configPath -Raw | ConvertFrom-Json

if ($config.publicDistributionRepo -ne "chronic-int/precision-cam-downloads") {
  throw "Invalid publicDistributionRepo in release-config.json: $($config.publicDistributionRepo)"
}
if ($config.sourceRepoVisibility -ne "PRIVATE") {
  throw "sourceRepoVisibility must be PRIVATE."
}
if ($config.devApkVersionName -ne "0.0.1-p0-dev") {
  throw "devApkVersionName must match app/build.gradle.kts ('0.0.1-p0-dev'), found: $($config.devApkVersionName)"
}
if ($config.devApkVersionCode -ne 1) {
  throw "devApkVersionCode must match app/build.gradle.kts (1), found: $($config.devApkVersionCode)"
}
if ($config.internalCandidateVersionName -ne "0.0.1-p0-internal") {
  throw "internalCandidateVersionName must match ('0.0.1-p0-internal'), found: $($config.internalCandidateVersionName)"
}
if ($config.sitePreviewRevision -ne "0.2-preview") {
  throw "sitePreviewRevision must be '0.2-preview', found: $($config.sitePreviewRevision)"
}
if ($config.contractRevision -ne "0.2") {
  throw "contractRevision must be '0.2', found: $($config.contractRevision)"
}

$urlPattern = '^https://github\.com/chronic-int/precision-cam-downloads/releases/download/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+\.apk$'
$shaPattern = '^[a-fA-F0-9]{64}$'

if ($config.releaseStatus -eq "DEVELOPMENT_PREVIEW") {
  if ($null -ne $config.apkDownloadUrl) {
    throw "In DEVELOPMENT_PREVIEW state, apkDownloadUrl must be null."
  }
  if ($null -ne $config.apkFileName -or $null -ne $config.apkSha256 -or $null -ne $config.signingCertSha256) {
    throw "In DEVELOPMENT_PREVIEW state, public apkFileName, apkSha256, and signingCertSha256 must be null."
  }
  if ($null -ne $config.versionName -or $null -ne $config.versionCode) {
    throw "In DEVELOPMENT_PREVIEW state, public release versionName and versionCode must be null."
  }
  Write-Host "[PASS] release-config.json is in safe DEVELOPMENT_PREVIEW state with separated APK/site identities." -ForegroundColor Green
} elseif ($config.releaseStatus -eq "APPROVED_PUBLIC_RELEASE") {
  if ($config.apkDownloadUrl -notmatch $urlPattern) {
    throw "APPROVED_PUBLIC_RELEASE requires a valid GitHub Release APK URL matching $urlPattern"
  }
  if ($config.apkSha256 -notmatch $shaPattern) {
    throw "APPROVED_PUBLIC_RELEASE requires a 64-character hex apkSha256."
  }
  if ($config.signingCertSha256 -notmatch $shaPattern) {
    throw "APPROVED_PUBLIC_RELEASE requires a 64-character hex signingCertSha256."
  }
  Write-Host "[PASS] release-config.json is a valid APPROVED_PUBLIC_RELEASE configuration." -ForegroundColor Green
} else {
  throw "Unsupported releaseStatus: $($config.releaseStatus)"
}

# 3. Validate index.html required sections, links, and zero external dependencies
$htmlPath = Join-Path $siteDir "index.html"
$html = Get-Content -LiteralPath $htmlPath -Raw
$appJsPath = Join-Path $siteDir "app.js"
$appJs = Get-Content -LiteralPath $appJsPath -Raw
$readmePath = Join-Path $siteDir "README.md"
$readme = Get-Content -LiteralPath $readmePath -Raw

$requiredSections = @(
  "hero",
  "platform",
  "status",
  "download",
  "install",
  "changelog",
  "limitations",
  "verification",
  "privacy",
  "feedback"
)

foreach ($sec in $requiredSections) {
  if ($html -notmatch "id=`"$sec`"") {
    throw "Missing required section id='$sec' in index.html"
  }
}
Write-Host "[PASS] All 10 required sections present in index.html." -ForegroundColor Green

# Collect all IDs in index.html
$idMatches = [regex]::Matches($html, 'id="([^"]+)"')
$allIds = @{}
foreach ($m in $idMatches) {
  $allIds[$m.Groups[1].Value] = $true
}

# Check all href="..." and src="..." attributes
$attrMatches = [regex]::Matches($html, '(?:href|src)="([^"]+)"')
foreach ($m in $attrMatches) {
  $target = $m.Groups[1].Value
  if ($target.StartsWith("#")) {
    $anchor = $target.Substring(1)
    if (-not $allIds.ContainsKey($anchor)) {
      throw "Broken internal anchor in index.html: $target"
    }
  } elseif ($target.StartsWith("./")) {
    $relFile = $target.Substring(2)
    $resolved = Join-Path $siteDir $relFile
    if (-not (Test-Path -LiteralPath $resolved)) {
      throw "Broken relative asset link in index.html: $target"
    }
  } elseif ($target -match '^https?://') {
    throw "Unexpected external URL in static HTML attribute (zero external dependency policy): $target"
  }
}
Write-Host "[PASS] All internal anchors and relative asset links in index.html resolve cleanly." -ForegroundColor Green

# 4. Verify default HTML button safety (no href attribute on #apk-download-btn and contains 'Download not yet available')
if ($html -notmatch 'id="apk-download-btn"[\s\S]*?aria-disabled="true"[\s\S]*?>\s*Download not yet available\s*</a>') {
  throw "apk-download-btn must default to aria-disabled='true' with text 'Download not yet available' in index.html."
}
Write-Host "[PASS] Static HTML fallback enforces 'Download not yet available' with aria-disabled='true'." -ForegroundColor Green

# 5. Verify explicit illustrative JavaScript simulation disclaimers and separated controls
if ($html -notmatch 'ILLUSTRATIVE JS SIMULATION' -or $appJs -notmatch 'Illustrative JS Simulation') {
  throw "Simulator must explicitly identify itself as an Illustrative JS Simulation in both index.html and app.js."
}
foreach ($ctrlAttr in @("data-sim-output", "data-sim-profile", "data-sim-scenario", "data-sim-thermal")) {
  if ($html -notmatch [regex]::Escape($ctrlAttr)) {
    throw "Missing required separated simulator control attribute '$ctrlAttr' in index.html."
  }
}
Write-Host "[PASS] Illustrative JavaScript simulation disclaimers and separated StillOutput/PhotoProfile/Recipe/Thermal controls verified." -ForegroundColor Green

# 6. Verify authoritative Kotlin contract symbols and absence of nonexistent/deprecated tokens
$requiredTokens = @(
  "PhotoPolicy.select",
  "CameraReducer.reduce",
  "WorkloadBudget.assess",
  "StillOutput",
  "PhotoProfile",
  "SYNTHETIC",
  "EvidenceOrigin.DEVICE_OBSERVATION",
  "0.0.1-p0-dev"
)
foreach ($tok in $requiredTokens) {
  if ($html -notmatch [regex]::Escape($tok)) {
    throw "Missing required authoritative token '$tok' in index.html."
  }
}
foreach ($jsTok in @("PhotoPolicy.select", "CameraReducer.reduce", "WorkloadBudget.assess", "0.0.1-p0-dev")) {
  if ($appJs -notmatch [regex]::Escape($jsTok)) {
    throw "Missing required authoritative token '$jsTok' in app.js."
  }
}

$forbiddenPatterns = @(
  @{ Pattern = 'core:cameraruntime'; Reason = 'Nonexistent Gradle module (:core:cameraruntime)' },
  @{ Pattern = 'PhotoPolicy\.evaluate'; Reason = 'Nonexistent method PhotoPolicy.evaluate (must be PhotoPolicy.select)' },
  @{ Pattern = 'BUDGET_CONSTRAINED'; Reason = 'Nonexistent FallbackReason BUDGET_CONSTRAINED (use MEMORY_LIMIT, TIME_LIMIT, FRAME_LIMIT)' },
  @{ Pattern = 'BUDGET_LIMIT'; Reason = 'Deprecated FallbackReason BUDGET_LIMIT' },
  @{ Pattern = 'permitsBurst'; Reason = 'Obsolete method permitsBurst()' },
  @{ Pattern = 'EvidenceOrigin\.(NONE|DECLARED_CAPABILITY|SIMULATED|IMPORTED_DIAGNOSTIC|CONTRACT_SIMULATION|NOT_COLLECTED)'; Reason = 'Nonexistent EvidenceOrigin enum value (only SYNTHETIC and DEVICE_OBSERVATION exist)' },
  @{ Pattern = '\bCONTRACT_SIMULATION\b'; Reason = 'Nonexistent EvidenceOrigin value CONTRACT_SIMULATION' },
  @{ Pattern = '\bNOT_COLLECTED\b'; Reason = 'Nonexistent EvidenceOrigin value NOT_COLLECTED' },
  @{ Pattern = 'com\.precisioncam\.debug'; Reason = 'Nonexistent applicationId com.precisioncam.debug (must be com.precisioncam.app)' },
  @{ Pattern = '\bRecoveryAction\b'; Reason = 'Nonexistent enum RecoveryAction (must be RecoveryState)' },
  @{ Pattern = '\bFINALIZE_ACTIVE_RECORDING\b'; Reason = 'Nonexistent CameraEffect FINALIZE_ACTIVE_RECORDING (must be FINALIZE_VIDEO)' },
  @{ Pattern = 'scripts/(prepare_apk_distribution|prepare_release_assets|test_prepare)'; Reason = 'Nonexistent scripts/ path (APK policy tools live in tools/apk_bundle.py and tools/test_apk_bundle.py)' },
  @{ Pattern = '\b(exposureTimeNs|isoRange)\b'; Reason = 'Nonexistent ManualExposure property (must use minIso, maxIso, minExposureNanos, maxExposureNanos)' },
  @{ Pattern = '\bSTREAM_COMBINATION_UNVERIFIED\b'; Reason = 'Nonexistent FallbackReason STREAM_COMBINATION_UNVERIFIED (must be YUV_SESSION_NOT_VERIFIED or OUTPUT_NOT_VERIFIED)' },
  @{ Pattern = '\bPROCESSING_TIME\b'; Reason = 'Nonexistent ResourceLimit PROCESSING_TIME (must be TIME or TIME_LIMIT)' },
  @{ Pattern = '\bTHERMAL_SEVERE\b'; Reason = 'Nonexistent ResourceLimit THERMAL_SEVERE (must be THERMAL_THROTTLED)' },
  @{ Pattern = '(UnavailableReason|ResourceLimit)\.THERMAL_CRITICAL'; Reason = 'Nonexistent enum constant THERMAL_CRITICAL (use UnavailableReason.CRITICAL_THERMAL)' },
  @{ Pattern = '0\.2\.0-p0-preview'; Reason = 'Ambiguous mixed site/APK version string (must separate 0.2-preview and 0.0.1-p0-dev)' },
  @{ Pattern = '(49399090|35bf625e|02428d59a4a9|02428d573068)'; Reason = 'Unverified or mistyped historical SHA / APK hash' },
  @{ Pattern = 'getprop\s+ro\.build\.fingerprint'; Reason = 'Unsafe raw build fingerprint collection instruction' }
)

$siteContentFiles = @(
  @{ Name = "index.html"; Content = $html },
  @{ Name = "app.js"; Content = $appJs },
  @{ Name = "release-config.json"; Content = (Get-Content -LiteralPath $configPath -Raw) },
  @{ Name = "README.md"; Content = $readme }
)

foreach ($entry in $siteContentFiles) {
  foreach ($rule in $forbiddenPatterns) {
    if ($entry.Content -match $rule.Pattern) {
      throw "Forbidden pattern '$($rule.Pattern)' found in $($entry.Name): $($rule.Reason)"
    }
  }
}
Write-Host "[PASS] Static text & JSON check: authoritative contract tokens verified and zero deprecated/nonexistent API claims in index.html, app.js, release-config.json, and README.md." -ForegroundColor Green

Write-Host "=== ALL STATIC SITE VALIDATION CHECKS PASSED (Static text/JSON verification only; not a runtime test) ===" -ForegroundColor Cyan

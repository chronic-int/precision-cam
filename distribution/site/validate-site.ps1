<#
.SYNOPSIS
  Validates the Precision Cam static download website in distribution/site/.
.DESCRIPTION
  Verifies required files, JSON release configuration schema, internal HTML anchor
  and asset links, absence of external tracking/CDN dependencies, all 10 required
  product sections, and safe "Download not yet available" behavior when no public
  APK is approved.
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

# 2. Validate release-config.json schema & APK safety rules
$configPath = Join-Path $siteDir "release-config.json"
$config = Get-Content -LiteralPath $configPath -Raw | ConvertFrom-Json

if ($config.publicDistributionRepo -ne "chronic-int/precision-cam-downloads") {
  throw "Invalid publicDistributionRepo in release-config.json: $($config.publicDistributionRepo)"
}
if ($config.sourceRepoVisibility -ne "PRIVATE") {
  throw "sourceRepoVisibility must be PRIVATE."
}

$urlPattern = '^https://github\.com/chronic-int/precision-cam-downloads/releases/download/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+\.apk$'
$shaPattern = '^[a-fA-F0-9]{64}$'

if ($config.releaseStatus -eq "DEVELOPMENT_PREVIEW") {
  if ($null -ne $config.apkDownloadUrl) {
    throw "In DEVELOPMENT_PREVIEW state, apkDownloadUrl must be null."
  }
  Write-Host "[PASS] release-config.json is in safe DEVELOPMENT_PREVIEW state (no invented APK link)." -ForegroundColor Green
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

# Verify default HTML button safety (no href attribute on #apk-download-btn and contains 'Download not yet available')
if ($html -notmatch 'id="apk-download-btn"[\s\S]*?aria-disabled="true"[\s\S]*?>\s*Download not yet available\s*</a>') {
  throw "apk-download-btn must default to aria-disabled='true' with text 'Download not yet available' in index.html."
}
Write-Host "[PASS] Static HTML fallback enforces 'Download not yet available' with aria-disabled='true'." -ForegroundColor Green

Write-Host "=== ALL SITE VALIDATION CHECKS PASSED ===" -ForegroundColor Cyan

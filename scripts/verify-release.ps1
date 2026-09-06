param(
    [Parameter(Mandatory = $true)]
    [string]$ApkPath
)

$ErrorActionPreference = 'Stop'

$expectedPackage = 'studio.vesper.player'
$expectedLauncherActivity = 'com.nova.iptv.MainActivity'
$expectedVersionCode = '4'
$expectedVersionName = '1.0.4'
$expectedCertificateSha256 = '1f7ab4e6797220a05facc0d5551a49647bdabc8e5445c9c9ec7a612f34be2162'

$resolvedApk = (Resolve-Path -LiteralPath $ApkPath).Path
$projectRoot = Split-Path -Parent $PSScriptRoot
$localProperties = Join-Path $projectRoot 'local.properties'
if (-not (Test-Path -LiteralPath $localProperties)) {
    throw 'local.properties was not found.'
}

$sdkLine = Get-Content -LiteralPath $localProperties |
    Where-Object { $_ -like 'sdk.dir=*' } |
    Select-Object -First 1
if (-not $sdkLine) {
    throw 'sdk.dir is missing from local.properties.'
}

$sdkPath = ($sdkLine -split '=', 2)[1]
$sdkPath = $sdkPath -replace '\\:', ':'
$sdkPath = $sdkPath -replace '\\\\', '\'
$buildToolsRoot = Join-Path $sdkPath 'build-tools'
$buildTools = Get-ChildItem -LiteralPath $buildToolsRoot -Directory |
    Sort-Object { [version]$_.Name } -Descending |
    Select-Object -First 1
if (-not $buildTools) {
    throw "No Android build tools found under $buildToolsRoot"
}

$apksigner = Join-Path $buildTools.FullName 'apksigner.bat'
$aapt = Join-Path $buildTools.FullName 'aapt.exe'
if (-not (Test-Path -LiteralPath $apksigner) -or -not (Test-Path -LiteralPath $aapt)) {
    throw 'apksigner.bat or aapt.exe is missing from the newest Android build-tools directory.'
}

$signatureOutput = & $apksigner verify --verbose --print-certs $resolvedApk 2>&1
if ($LASTEXITCODE -ne 0) {
    throw "APK signature verification failed.`n$($signatureOutput -join [Environment]::NewLine)"
}

$certificateLine = $signatureOutput |
    Where-Object { $_ -match 'certificate SHA-256 digest:' } |
    Select-Object -First 1
$certificate = (($certificateLine -split ':', 2)[1] -replace '[^0-9A-Fa-f]', '').ToLowerInvariant()
if ($certificate -ne $expectedCertificateSha256) {
    throw "Unexpected signing certificate: $certificate"
}

$badging = & $aapt dump badging $resolvedApk 2>&1
if ($LASTEXITCODE -ne 0) {
    throw "APK metadata inspection failed.`n$($badging -join [Environment]::NewLine)"
}
$packageLine = $badging | Where-Object { $_ -like 'package:*' } | Select-Object -First 1
if ($packageLine -notmatch "name='$([regex]::Escape($expectedPackage))'") {
    throw "Unexpected package metadata: $packageLine"
}
if ($packageLine -notmatch "versionCode='$expectedVersionCode'") {
    throw "Expected versionCode $expectedVersionCode. Metadata: $packageLine"
}
if ($packageLine -notmatch "versionName='$([regex]::Escape($expectedVersionName))'") {
    throw "Expected versionName $expectedVersionName. Metadata: $packageLine"
}

$phoneLauncherLine = $badging |
    Where-Object { $_ -match "^launchable-activity:\s+name='$([regex]::Escape($expectedLauncherActivity))'" } |
    Select-Object -First 1
if (-not $phoneLauncherLine) {
    throw 'The APK is missing the standard phone/tablet launcher activity.'
}

$tvLauncherLine = $badging |
    Where-Object { $_ -match "^leanback-launchable-activity:\s+name='$([regex]::Escape($expectedLauncherActivity))'" } |
    Select-Object -First 1
if (-not $tvLauncherLine) {
    throw 'The APK is missing the Android TV launcher activity.'
}

$leanbackFeatureLine = $badging |
    Where-Object { $_ -match "^\s*uses-feature-not-required:\s+name='android\.software\.leanback'" } |
    Select-Object -First 1
if (-not $leanbackFeatureLine) {
    throw 'Leanback must be optional so phones and tablets remain compatible.'
}

$hash = (Get-FileHash -LiteralPath $resolvedApk -Algorithm SHA256).Hash.ToLowerInvariant()
$checksumPath = Join-Path (Split-Path -Parent $resolvedApk) 'SHA256SUMS.txt'
Set-Content -LiteralPath $checksumPath -Value "$hash  app-release.apk" -Encoding ascii

Write-Output 'Release verification passed.'
Write-Output "Package: $expectedPackage"
Write-Output "Launcher activity: $expectedLauncherActivity"
Write-Output "Version: $expectedVersionName ($expectedVersionCode)"
Write-Output "Signer SHA-256: $expectedCertificateSha256"
Write-Output "APK SHA-256: $hash"
Write-Output "Checksum file: $checksumPath"

<#
.SYNOPSIS
    Portable Windows checks and APK builder for SixthOS.
    Checks for >= 2.5 GiB free disk space before downloading Temurin JDK 17, Gradle 8.9, and Android SDK cmdline-tools.
#>
$ErrorActionPreference = "Stop"

$projectRoot = $PSScriptRoot
$driveLetter = (Split-Path -Qualifier $projectRoot).TrimEnd(":")
$freeBytes = (Get-PSDrive $driveLetter).Free
$bytesPerGiB = 1024 * 1024 * 1024
$freeGB = [math]::Round($freeBytes / $bytesPerGiB, 2)

Write-Host "Drive ${driveLetter}:\ free space: $freeGB GiB"
if ($freeGB -lt 2.5) {
    Write-Error "Need at least 2.5 GiB free on ${driveLetter}:\ to download JDK 17 + Android SDK + Gradle. Free space is only $freeGB GiB. Either free space, move this folder to another drive, or push to GitHub to build via .github/workflows/build-apk.yml."
    exit 1
}

$toolsDir = Join-Path $projectRoot ".portable-sdk"
New-Item -ItemType Directory -Force -Path $toolsDir | Out-Null

$jdkDir = Join-Path $toolsDir "jdk17"
$gradleDir = Join-Path $toolsDir "gradle-8.9"
$sdkDir = Join-Path $toolsDir "android-sdk"

if (-not (Test-Path (Join-Path $jdkDir "bin\java.exe"))) {
    Write-Host "Downloading Portable Temurin JDK 17..."
    $jdkZip = Join-Path $toolsDir "jdk17.zip"
    Invoke-WebRequest -Uri "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse" -OutFile $jdkZip
    Expand-Archive -Path $jdkZip -DestinationPath $toolsDir -Force
    $extracted = Get-ChildItem $toolsDir -Directory | Where-Object { $_.Name -like "jdk-17*" } | Select-Object -First 1
    if (-not $extracted) { throw "Temurin archive did not contain a JDK 17 folder." }
    Rename-Item -LiteralPath $extracted.FullName -NewName "jdk17"
    Remove-Item $jdkZip -Force
}

if (-not (Test-Path (Join-Path $gradleDir "bin\gradle.bat"))) {
    Write-Host "Downloading Gradle 8.9..."
    $gradleZip = Join-Path $toolsDir "gradle-8.9-bin.zip"
    Invoke-WebRequest -Uri "https://services.gradle.org/distributions/gradle-8.9-bin.zip" -OutFile $gradleZip
    Expand-Archive -Path $gradleZip -DestinationPath $toolsDir -Force
    Remove-Item $gradleZip -Force
}

$env:JAVA_HOME = $jdkDir
$env:ANDROID_HOME = $sdkDir
$env:ANDROID_SDK_ROOT = $sdkDir
$env:PATH = "$jdkDir\bin;$gradleDir\bin;$env:PATH"

$sdkManager = Join-Path $sdkDir "cmdline-tools\latest\bin\sdkmanager.bat"
if (-not (Test-Path $sdkManager)) {
    Write-Host "Downloading Android Command-Line Tools..."
    $cmdZip = Join-Path $toolsDir "cmdline-tools.zip"
    Invoke-WebRequest -Uri "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip" -OutFile $cmdZip
    $tmpCmd = Join-Path $sdkDir "cmdline-tools"
    New-Item -ItemType Directory -Force -Path $tmpCmd | Out-Null
    Expand-Archive -Path $cmdZip -DestinationPath $tmpCmd -Force
    Rename-Item -LiteralPath (Join-Path $tmpCmd "cmdline-tools") -NewName "latest"
    Remove-Item $cmdZip -Force
}

Write-Host "Accepting Android SDK licenses and installing platform 35 + build-tools..."
"y`ny`ny`ny`ny`ny`ny`n" | & $sdkManager --licenses | Out-Null
if ($LASTEXITCODE -ne 0) { throw "SDK license check failed with exit code $LASTEXITCODE." }
& $sdkManager "platforms;android-35" "build-tools;34.0.0" "build-tools;35.0.0" "platform-tools"
if ($LASTEXITCODE -ne 0) { throw "Android SDK setup failed with exit code $LASTEXITCODE." }

Write-Host "Running SixthOS tests, lint and release build..."
$legacyKey = @(
    (Join-Path $projectRoot ".sdk-cache\android-user\debug.keystore"),
    (Join-Path $projectRoot ".sdk-cache\user-home\.android\debug.keystore")
) | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
if (-not $legacyKey) {
    Write-Warning "No project-local legacy signing key found. Compare the APK certificate with the installed app before updating."
}
Push-Location $projectRoot
try {
    & (Join-Path $gradleDir "bin\gradle.bat") testDebugUnitTest lintDebug assembleRelease --no-daemon
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE." }
    $apk = Join-Path $projectRoot "app\build\outputs\apk\release\app-release.apk"
    if (-not (Test-Path -LiteralPath $apk -PathType Leaf)) { throw "Release APK was not produced." }
    & (Join-Path $sdkDir "build-tools\35.0.0\apksigner.bat") verify --print-certs $apk
    if ($LASTEXITCODE -ne 0) { throw "Signature verification failed with exit code $LASTEXITCODE." }
    Write-Host "Verified APK at $apk"
    Write-Host "Compare the signer SHA-256 with the installed app before updating. Keep an independent JSON backup."
} finally {
    Pop-Location
}

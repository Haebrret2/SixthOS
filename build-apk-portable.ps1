<#
.SYNOPSIS
    Safe portable Windows APK builder for SixthOS Phase 2.
    Checks for >= 2.5 GB free disk space before downloading Temurin JDK 17, Gradle 8.9, and Android SDK cmdline-tools.
#>
$ErrorActionPreference = "Stop"

$projectRoot = $PSScriptRoot
$driveLetter = (Split-Path -Qualifier $projectRoot).TrimEnd(":")
$freeBytes = (Get-PSDrive $driveLetter).Free
$freeGB = [math]::Round($freeBytes / 1GB, 2)

Write-Host "Drive ${driveLetter}:\ free space: $freeGB GB"
if ($freeGB -lt 2.5) {
    Write-Error "Need at least 2.5 GB free on ${driveLetter}:\ to download JDK 17 + Android SDK + Gradle. Free space is only $freeGB GB. Either free space, move this folder to another drive, or push to GitHub to build via .github/workflows/build-apk.yml."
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
    Rename-Item $extracted.FullName $jdkDir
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
$env:PATH = "$jdkDir\bin;$gradleDir\bin;$env:PATH"

$sdkManager = Join-Path $sdkDir "cmdline-tools\latest\bin\sdkmanager.bat"
if (-not (Test-Path $sdkManager)) {
    Write-Host "Downloading Android Command-Line Tools..."
    $cmdZip = Join-Path $toolsDir "cmdline-tools.zip"
    Invoke-WebRequest -Uri "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip" -OutFile $cmdZip
    $tmpCmd = Join-Path $sdkDir "cmdline-tools"
    New-Item -ItemType Directory -Force -Path $tmpCmd | Out-Null
    Expand-Archive -Path $cmdZip -DestinationPath $tmpCmd -Force
    Rename-Item (Join-Path $tmpCmd "cmdline-tools") (Join-Path $tmpCmd "latest")
    Remove-Item $cmdZip -Force
}

Write-Host "Accepting Android SDK licenses and installing platform 35 + build-tools..."
"y`ny`ny`ny`ny`ny`ny`n" | & $sdkManager --licenses | Out-Null
& $sdkManager "platforms;android-35" "build-tools;35.0.0" "platform-tools"

Write-Host "Building SixthOS Phase 2 Release APK..."
Push-Location $projectRoot
try {
    & (Join-Path $gradleDir "bin\gradle.bat") assembleRelease --no-daemon
    Write-Host "SUCCESS! APK generated at: app\build\outputs\apk\release\app-release.apk"
} finally {
    Pop-Location
}

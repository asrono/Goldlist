$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$toolchainDir = Join-Path $projectRoot ".toolchain"
$downloadsDir = Join-Path $toolchainDir "zips"
$jdkParent = Join-Path $toolchainDir "jdk"
$gradleParent = Join-Path $toolchainDir "gradle"
$sdkRoot = Join-Path $toolchainDir "android-sdk"
$cmdlineParent = Join-Path $sdkRoot "cmdline-tools"
$cmdlineLatest = Join-Path $cmdlineParent "latest"

New-Item -ItemType Directory -Force -Path $downloadsDir, $jdkParent, $gradleParent, $cmdlineParent | Out-Null

# 1. Portable JDK 17 (Adoptium Temurin)
$jdkZip = Join-Path $downloadsDir "temurin17.zip"
$existingJdk = Get-ChildItem -Path $jdkParent -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $existingJdk) {
    Write-Host "[1/4] Downloading portable Temurin JDK 17..."
    curl.exe -L --fail --silent --show-error -o $jdkZip "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse"
    if ($LASTEXITCODE -ne 0) { throw "Failed to download JDK 17" }
    Write-Host "Extracting JDK 17..."
    tar.exe -xf $jdkZip -C $jdkParent
    if ($LASTEXITCODE -ne 0) { throw "Failed to extract JDK 17" }
    $existingJdk = Get-ChildItem -Path $jdkParent -Directory | Select-Object -First 1
}
$jdkHome = $existingJdk.FullName
Write-Host "JDK ready: $jdkHome"

# 2. Gradle 8.11.1
$gradleZip = Join-Path $downloadsDir "gradle-8.11.1-bin.zip"
$gradleHome = Join-Path $gradleParent "gradle-8.11.1"
if (-not (Test-Path (Join-Path $gradleHome "bin\gradle.bat"))) {
    Write-Host "[2/4] Downloading Gradle 8.11.1..."
    curl.exe -L --fail --silent --show-error -o $gradleZip "https://services.gradle.org/distributions/gradle-8.11.1-bin.zip"
    if ($LASTEXITCODE -ne 0) { throw "Failed to download Gradle" }
    Write-Host "Extracting Gradle..."
    tar.exe -xf $gradleZip -C $gradleParent
    if ($LASTEXITCODE -ne 0) { throw "Failed to extract Gradle" }
}
Write-Host "Gradle ready: $gradleHome"

# 3. Android Command-Line Tools
$cmdlineZip = Join-Path $downloadsDir "commandlinetools-win.zip"
$sdkManager = Join-Path $cmdlineLatest "bin\sdkmanager.bat"
if (-not (Test-Path $sdkManager)) {
    Write-Host "[3/4] Downloading Android Command-Line Tools..."
    curl.exe -L --fail --silent --show-error -o $cmdlineZip "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
    if ($LASTEXITCODE -ne 0) { throw "Failed to download Android Command-Line Tools" }
    Write-Host "Extracting Android Command-Line Tools..."
    tar.exe -xf $cmdlineZip -C $cmdlineParent
    if ($LASTEXITCODE -ne 0) { throw "Failed to extract Android Command-Line Tools" }
    $extractedDir = Join-Path $cmdlineParent "cmdline-tools"
    if (Test-Path $cmdlineLatest) { Remove-Item -Recurse -Force $cmdlineLatest }
    Move-Item -Path $extractedDir -Destination $cmdlineLatest
}
Write-Host "sdkmanager ready: $sdkManager"

# 4. Install Android SDK Platform 35 + Build-Tools 35.0.0 + Platform-Tools
$env:JAVA_HOME = $jdkHome
$env:ANDROID_HOME = $sdkRoot
$env:ANDROID_SDK_ROOT = $sdkRoot
$env:PATH = "$jdkHome\bin;$env:PATH"

$platformDir = Join-Path $sdkRoot "platforms\android-35"
$buildToolsDir = Join-Path $sdkRoot "build-tools\35.0.0"
if (-not ((Test-Path $platformDir) -and (Test-Path $buildToolsDir))) {
    Write-Host "[4/4] Accepting Android SDK licenses and installing Android 35 SDK..."
    $yesStream = ("y`r`n" * 30)
    $yesStream | & $sdkManager "--sdk_root=$sdkRoot" "--licenses" | Out-Null
    & $sdkManager "--sdk_root=$sdkRoot" "platforms;android-35" "build-tools;35.0.0" "platform-tools"
    if ($LASTEXITCODE -ne 0) { throw "sdkmanager failed to install SDK packages" }
}

# Write local.properties
$escapedSdk = $sdkRoot.Replace("\", "\\").Replace(":", "\:")
Set-Content -Path (Join-Path $projectRoot "local.properties") -Value "sdk.dir=$escapedSdk" -Encoding ASCII

Write-Host "Toolchain setup complete!"

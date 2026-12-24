param(
    [switch]$Online
)

$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$toolchainDir = Join-Path $projectRoot ".toolchain"
$jdkHome = (Get-ChildItem -Path (Join-Path $toolchainDir "jdk") -Directory | Select-Object -First 1).FullName
$gradleBat = Join-Path $toolchainDir "gradle\gradle-8.11.1\bin\gradle.bat"
$sdkRoot = Join-Path $toolchainDir "android-sdk"
$gradleUserHome = Join-Path $toolchainDir "gradle-home"
$androidUserHome = Join-Path $toolchainDir "android-home"

New-Item -ItemType Directory -Force -Path $gradleUserHome, $androidUserHome | Out-Null

$env:JAVA_HOME = $jdkHome
$env:ANDROID_HOME = $sdkRoot
$env:ANDROID_SDK_ROOT = $sdkRoot
$env:ANDROID_USER_HOME = $androidUserHome
$env:GRADLE_USER_HOME = $gradleUserHome
$env:PATH = "$jdkHome\bin;$env:PATH"

Push-Location $projectRoot
try {
    $gradleArgs = @(
        ":shared:desktopTest",
        ":app:assembleDebug",
        ":desktop:stageDesktopDist",
        "--no-daemon",
        "-Pkotlin.compiler.execution.strategy=in-process"
    )
    if (-not $Online) {
        $gradleArgs += "--offline"
    }

    Write-Host "Running unit tests, building Android APK and Windows Desktop app..."
    & $gradleBat @gradleArgs
    if ($LASTEXITCODE -ne 0) { throw "Gradle build failed with exit code $LASTEXITCODE" }

    $apkSrc = Join-Path $projectRoot "app\build\outputs\apk\debug\app-debug.apk"
    $apkDst = Join-Path $projectRoot "Goldlist-debug.apk"
    Copy-Item -Path $apkSrc -Destination $apkDst -Force
    Write-Host "SUCCESS!"
    Write-Host "  Android APK:  $apkDst"
    Write-Host "  Windows App:  $(Join-Path $projectRoot 'Start-Goldlist-Windows.bat')"
} finally {
    Pop-Location
}

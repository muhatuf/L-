# LH GO - preview the app on the Android emulator.
#
#   powershell -ExecutionPolicy Bypass -File tools\preview.ps1          build + run once
#   powershell -ExecutionPolicy Bypass -File tools\preview.ps1 -Watch   rebuild on every save
#
# Uses the toolchain in %USERPROFILE%\lhgo-toolchain (JDK 17, Android SDK,
# emulator image "lhgo"). The emulator opens in its own window.

param([switch]$Watch)

$tc = Join-Path $env:USERPROFILE 'lhgo-toolchain'
$env:JAVA_HOME = (Get-ChildItem (Join-Path $tc 'jdk') -Directory | Select-Object -First 1).FullName
$env:ANDROID_HOME = Join-Path $tc 'android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:GRADLE_USER_HOME = Join-Path $tc 'gradle-home'
$adb = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
$emulator = Join-Path $env:ANDROID_HOME 'emulator\emulator.exe'
$root = Split-Path $PSScriptRoot -Parent
Set-Location $root

function Start-Phone {
    $running = & $adb devices | Select-String 'emulator-\d+\s+device'
    if (-not $running) {
        Write-Host 'Starting the phone emulator (first boot takes about a minute)...' -ForegroundColor Cyan
        Start-Process $emulator -ArgumentList '-avd', 'lhgo', '-no-boot-anim', '-gpu', 'auto'
        & $adb wait-for-device
        do {
            Start-Sleep -Seconds 2
            $booted = "$(& $adb shell getprop sys.boot_completed)".Trim()
        } until ($booted -eq '1')
    }
    # Stand the phone at the Hotel de Ville so "near you" shows Le Havre.
    & $adb emu geo fix 0.1079 49.4944 | Out-Null
}

function Install-App {
    Write-Host 'Building the app...' -ForegroundColor Cyan
    & .\gradlew.bat -q :composeApp:installDebug
    if ($LASTEXITCODE -ne 0) {
        Write-Host 'Build failed - the errors are above. Fix and save again.' -ForegroundColor Red
        return
    }
    & $adb shell am force-stop io.github.muhatuf.lhgo
    & $adb shell am start -n io.github.muhatuf.lhgo/.MainActivity | Out-Null
    Write-Host ("App updated on the emulator at {0}." -f (Get-Date -Format 'HH:mm:ss')) -ForegroundColor Green
}

function Get-SourceStamp {
    $newest = Get-ChildItem 'composeApp\src' -Recurse -File |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    return $newest.LastWriteTime.Ticks
}

Start-Phone
Install-App

if ($Watch) {
    Write-Host 'Watching composeApp\src - save any file and the app reloads. Ctrl+C to stop.' -ForegroundColor Yellow
    $last = Get-SourceStamp
    while ($true) {
        Start-Sleep -Seconds 2
        $now = Get-SourceStamp
        if ($now -ne $last) {
            Start-Sleep -Seconds 1   # let the editor finish writing
            Install-App
            $last = Get-SourceStamp
        }
    }
}

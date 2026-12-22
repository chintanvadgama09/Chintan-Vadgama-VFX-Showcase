# Builds Star Track. Usage:  .\build.ps1            -> release APK, copied next to this script
#                            .\build.ps1 debug      -> debug APK
#                            .\build.ps1 test       -> unit tests for the label reader and the rating
param([string]$what = "release")
$tools = "$env:USERPROFILE\AndroidTools"
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = if (Test-Path "$tools\jdk17") { "$tools\jdk17" } else { "C:\Program Files\Android\Android Studio\jbr" } }
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = if (Test-Path "$tools\sdk") { "$tools\sdk" } else { "$env:LOCALAPPDATA\Android\Sdk" } }
$cache = "$env:USERPROFILE\.startrack-build\gradle"
$task = switch ($what) { "test" { ":app:testDebugUnitTest" } "debug" { ":app:assembleDebug" } "deps" { ":app:dependencies" } default { ":app:assembleRelease" } }
Push-Location $PSScriptRoot
try {
    & .\gradlew.bat $task --project-cache-dir $cache --console=plain
    $code = $LASTEXITCODE
    if ($code -eq 0 -and $what -eq "release") {
        Copy-Item "$env:USERPROFILE\.startrack-build\app\outputs\apk\release\app-release.apk" ".\StarTrack.apk" -Force
        "StarTrack.apk is ready ({0:N1} MB)" -f ((Get-Item .\StarTrack.apk).Length / 1MB)
    }
} finally { Pop-Location }
exit $code

# Builds Star Track. Usage:  .\build.ps1            -> release APK, copied next to this script as StarTrack-<version>.apk
#                            .\build.ps1 debug      -> debug APK
#                            .\build.ps1 test       -> unit tests
param([string]$what = "release")
$tools = "$env:USERPROFILE\AndroidTools"
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = if (Test-Path "$tools\jdk17") { "$tools\jdk17" } else { "C:\Program Files\Android\Android Studio\jbr" } }
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = "$tools\sdk", "C:\Android\Sdk", "$env:LOCALAPPDATA\Android\Sdk" | Where-Object { Test-Path $_ } | Select-Object -First 1 }
# On a PC where Java cannot open its sockets in the temp folder, Gradle needs another place for them.
if ((Test-Path "C:\Android\tmp") -and -not $env:JAVA_TOOL_OPTIONS) { $env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=C:/Android/tmp" }
# In a OneDrive folder everything Gradle makes goes to the user folder instead, see app/build.gradle.kts.
$drive = $PSScriptRoot -match "OneDrive"
$out = if ($drive) { "$env:USERPROFILE\.startrack-build\app" } else { "$PSScriptRoot\app\build" }
$more = if ($drive) { "--project-cache-dir", "$env:USERPROFILE\.startrack-build\gradle" } else { @() }
$task = switch ($what) { "test" { ":app:testDebugUnitTest" } "debug" { ":app:assembleDebug" } "deps" { ":app:dependencies" } default { ":app:assembleRelease" } }
Push-Location $PSScriptRoot
try {
    & .\gradlew.bat $task @more --console=plain
    $code = $LASTEXITCODE
    if ($code -eq 0 -and $what -eq "release") {
        # The version comes from the app itself, so the name of the file is always right. Older files stay.
        $version = [regex]::Match((Get-Content .\app\build.gradle.kts -Raw), 'versionName = "([^"]+)"').Groups[1].Value
        $apk = "StarTrack-$version.apk"
        Copy-Item "$out\outputs\apk\release\app-release.apk" ".\$apk" -Force
        "$apk is ready ({0:N1} MB)" -f ((Get-Item ".\$apk").Length / 1MB)
    }
} finally { Pop-Location }
exit $code

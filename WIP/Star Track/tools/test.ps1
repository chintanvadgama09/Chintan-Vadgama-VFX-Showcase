# Runs the label tests and prints what each photo gave.
& (Join-Path (Split-Path $PSScriptRoot) "build.ps1") test | Select-String "^e:|FAILED|BUILD" | Select-Object -First 12
$x = Get-ChildItem "$env:USERPROFILE\.startrack-build\app\test-results\testDebugUnitTest\*.xml" | Select-Object -First 1
([xml](Get-Content $x.FullName -Raw -Encoding UTF8)).testsuite.'system-out'.'#cdata-section'

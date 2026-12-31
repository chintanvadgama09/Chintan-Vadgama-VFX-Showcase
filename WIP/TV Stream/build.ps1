# Builds "TV Stream.exe". Needs only the .NET SDK (for its C# compiler); everything the app uses
# is part of Windows 10 and 11, so there are no packages to download.
$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot
$dotnet = (Get-Command dotnet).Source
$sdk = & $dotnet --list-sdks | Select-Object -Last 1
if ($sdk -notmatch '^(\S+) \[(.+)\]$') { throw 'The .NET SDK is missing.' }
$csc = Join-Path $Matches[2] "$($Matches[1])\Roslyn\bincore\csc.dll"
$fx = "$env:windir\Microsoft.NET\Framework64\v4.0.30319"
$winmd = "$env:windir\System32\WinMetadata"

$refs = 'mscorlib', 'System', 'System.Core', 'System.Web.Extensions', 'System.Xaml', 'System.Xml', 'System.Runtime',
        'System.Runtime.InteropServices.WindowsRuntime', 'System.Runtime.WindowsRuntime',
        'WPF\PresentationCore', 'WPF\PresentationFramework', 'WPF\WindowsBase' | ForEach-Object { "/r:$fx\$_.dll" }
$refs += 'Windows.Foundation', 'Windows.Graphics' | ForEach-Object { "/r:$winmd\$_.winmd" }

$arguments = @($csc, '/nologo', '/noconfig', '/nostdlib+', '/target:winexe', '/platform:x64', '/optimize+', '/unsafe+',
    '/langversion:latest', '/debug-', '/nowarn:1701,1702,0649,0169', "/out:$here\TV Stream.exe",
    "/win32manifest:$here\src\app.manifest", "/win32icon:$here\src\icon.ico",
    "/resource:$here\src\Window.xaml,Window.xaml", "/resource:$here\src\icon.ico,icon.ico") + $refs +
    (Get-ChildItem "$here\src\*.cs" | ForEach-Object FullName)
& $dotnet $arguments
if ($LASTEXITCODE) { exit $LASTEXITCODE }
"Built TV Stream.exe ({0:N0} KB)" -f ((Get-Item "$here\TV Stream.exe").Length / 1KB)

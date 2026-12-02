@echo off
setlocal

REM Serve the folder containing this BAT file on a randomly assigned local port.
set "SERVER_DIR=%~dp0"

REM Ask Windows to reserve an available ephemeral TCP port, then release it.
for /f %%P in ('powershell -NoProfile -Command "$l=[Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,0); $l.Start(); $p=([Net.IPEndPoint]$l.LocalEndpoint).Port; $l.Stop(); $p"') do set "PORT=%%P"

if not defined PORT (
    echo Could not find an available port.
    pause
    exit /b 1
)

REM Prefer the Python launcher, then fall back to python on PATH.
where py >nul 2>nul
if not errorlevel 1 (
    set "PYTHON=py"
) else (
    where python >nul 2>nul
    if not errorlevel 1 (
        set "PYTHON=python"
    ) else (
        echo Python was not found. Install Python 3 and try again.
        pause
        exit /b 1
    )
)

REM Run the server in its own command window so it stays alive.
start "Local Web Server - %PORT%" cmd /k "cd /d ""%SERVER_DIR%"" && %PYTHON% -m http.server %PORT% --bind 127.0.0.1"

REM Give the server a moment to start, then open the page in the default browser.
timeout /t 1 /nobreak >nul
start "" "http://127.0.0.1:%PORT%/index.html"

echo Serving: %SERVER_DIR%
echo URL: http://127.0.0.1:%PORT%/index.html
echo Close the server window or press Ctrl+C there to stop the server.

endlocal

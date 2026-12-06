
@echo off
setlocal

title WatchFit API Launcher

set "ROOT=%~dp0"
set "SCRIPT=%ROOT%WatchFitBackend\scripts\Start-WatchFit.ps1"

echo ==========================================
echo          WATCHFIT API LAUNCHER
echo ==========================================
echo.
echo Project: %ROOT%
echo.

if not exist "%SCRIPT%" (
    echo ERROR: PowerShell launcher not found!
    echo Expected:
    echo %SCRIPT%
    echo.
    pause
    exit /b 1
)

echo Starting WatchFit...
echo.

powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT%"

set "RESULT=%ERRORLEVEL%"

echo.
if "%RESULT%"=="0" (
    echo WatchFit API stopped.
) else (
    echo WatchFit API failed. Exit code: %RESULT%
)

echo.
echo Press any key to close this window.
pause >nul

exit /b %RESULT%

@echo off
setlocal
cd /d "%~dp0.."
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0Start-WatchFit.ps1"
echo.
echo WatchFit API stopped. Press any key to close this window.
pause >nul

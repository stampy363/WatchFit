@echo off
setlocal
cd /d "%~dp0"
call gradlew.bat --no-daemon clean assembleDebug
if errorlevel 1 (
  echo.
  echo Build failed. Open this folder in Android Studio and check the Gradle output.
  pause
  exit /b 1
)
echo.
echo APK created:
echo %CD%\app\build\outputs\apk\debug\app-debug.apk
pause

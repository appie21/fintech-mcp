@echo off
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\build.ps1" android
echo.
echo Finished. This window closes in 5 seconds.
timeout /t 5 >nul

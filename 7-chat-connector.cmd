@echo off
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\chat.ps1" connector
echo.
echo Finished. This window closes in 5 seconds.
timeout /t 5 >nul

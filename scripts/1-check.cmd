@echo off
cd /d "%~dp0.."
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0check.ps1" 
echo.
echo Finished. This window closes in 5 seconds.
timeout /t 5 >nul

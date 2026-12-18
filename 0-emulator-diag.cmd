@echo off
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\emulator-diag.ps1"
timeout /t 3 >nul

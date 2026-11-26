@echo off
setlocal enabledelayedexpansion
title MD Business Manager - Windows EXE Builder

echo ========================================================
echo   MD Business Manager - Windows Desktop Installer Build
echo ========================================================
echo.

cd /d "%~dp0"

where node >nul 2>nul
if %errorlevel% neq 0 (
    echo [ERROR] Node.js not found!
    echo Please install Node.js 20 LTS from https://nodejs.org/ and re-run this script.
    pause
    exit /b 1
)

if not exist "build" mkdir "build"
if exist "..\app\src\main\res\drawable-nodpi\ic_launcher_logo.png" (
    copy /Y "..\app\src\main\res\drawable-nodpi\ic_launcher_logo.png" "build\icon.png" >nul
    echo [OK] Copied launcher icon to windows-desktop\build\icon.png
)

echo [1/3] Installing npm dependencies...
call npm install
if %errorlevel% neq 0 (
    echo [ERROR] npm install failed. Check your internet connection.
    pause
    exit /b 1
)

echo [2/3] Running accounting & formatting tests...
call npm test
if %errorlevel% neq 0 (
    echo [ERROR] Unit tests failed.
    pause
    exit /b 1
)

echo [3/3] Building Windows 10/11 NSIS Installer (.exe) and Portable (.exe)...
call npm run dist:win
if %errorlevel% neq 0 (
    echo [ERROR] Electron Builder failed.
    pause
    exit /b 1
)

echo.
echo ========================================================
echo   SUCCESS! Installers created in:
echo   %cd%\dist-installer
echo ========================================================
dir /b "dist-installer\*.exe" 2>nul
echo.
pause

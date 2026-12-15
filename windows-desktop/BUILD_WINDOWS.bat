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

if not exist "assets" mkdir "assets"
if not exist "assets\icon.png" if exist "..\app\src\main\res\drawable-nodpi\ic_launcher_logo.png" (
    copy /Y "..\app\src\main\res\drawable-nodpi\ic_launcher_logo.png" "assets\icon.png" >nul
    echo [OK] Copied launcher icon to windows-desktop\assets\icon.png
)
if not exist "assets\icon.ico" if exist "assets\icon.png" (
    powershell -NoProfile -ExecutionPolicy Bypass -Command "Add-Type -AssemblyName System.Drawing; $src=[System.Drawing.Image]::FromFile((Resolve-Path 'assets\icon.png')); $bmp=New-Object System.Drawing.Bitmap(256,256); $g=[System.Drawing.Graphics]::FromImage($bmp); $g.DrawImage($src,0,0,256,256); $ms=New-Object System.IO.MemoryStream; $bmp.Save($ms,[System.Drawing.Imaging.ImageFormat]::Png); $png=$ms.ToArray(); $g.Dispose(); $bmp.Dispose(); $src.Dispose(); $fs=[System.IO.File]::Create('assets\icon.ico'); $bw=New-Object System.IO.BinaryWriter($fs); $bw.Write([uint16]0); $bw.Write([uint16]1); $bw.Write([uint16]1); $bw.Write([byte]0); $bw.Write([byte]0); $bw.Write([byte]0); $bw.Write([byte]0); $bw.Write([uint16]1); $bw.Write([uint16]32); $bw.Write([uint32]$png.Length); $bw.Write([uint32]22); $bw.Write($png); $bw.Dispose(); $fs.Dispose()"
    echo [OK] Generated windows-desktop\assets\icon.ico
)

echo [1/3] Installing npm dependencies...
call npm install
if %errorlevel% neq 0 (
    echo [ERROR] npm install failed. Check your internet connection.
    pause
    exit /b 1
)

echo [2/3] Running accounting and formatting tests...
call npm test
if %errorlevel% neq 0 (
    echo [ERROR] Unit tests failed.
    pause
    exit /b 1
)

echo [3/3] Preparing Windows signing cache and building EXE...
set CSC_IDENTITY_AUTO_DISCOVERY=false
set "WIN_CODESIGN_DIR=%LOCALAPPDATA%\electron-builder\Cache\winCodeSign\winCodeSign-2.6.0"
if not exist "%WIN_CODESIGN_DIR%\rcedit-x64.exe" (
    if not exist "%LOCALAPPDATA%\electron-builder\Cache\winCodeSign" mkdir "%LOCALAPPDATA%\electron-builder\Cache\winCodeSign"
    mkdir "%WIN_CODESIGN_DIR%" >nul 2>nul
    powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest -Uri 'https://github.com/electron-userland/electron-builder-binaries/releases/download/winCodeSign-2.6.0/winCodeSign-2.6.0.7z' -OutFile '%TEMP%\winCodeSign-2.6.0.7z'"
    if exist "node_modules\7zip-bin\win\x64\7za.exe" (
        "node_modules\7zip-bin\win\x64\7za.exe" x -y -o"%WIN_CODESIGN_DIR%" "%TEMP%\winCodeSign-2.6.0.7z" >nul 2>nul
    )
    del /q "%TEMP%\winCodeSign-2.6.0.7z" >nul 2>nul
)

call npm run dist:win
if %errorlevel% neq 0 (
    echo [ERROR] Electron Builder failed. Try right-clicking BUILD_WINDOWS.bat and choosing "Run as administrator".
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

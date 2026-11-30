@echo off
setlocal
cd /d "%~dp0"

set "APP_EXE=%~dp0src-tauri\target\release\hamzah-music-player.exe"

if not exist "%APP_EXE%" (
    echo Building hamzahxvi music player for first launch...
    set "PATH=%USERPROFILE%\.cargo\bin;%PATH%"
    call npm run tauri -- build --no-bundle
    if errorlevel 1 (
        echo.
        echo Build failed. Press any key to exit.
        pause >nul
        exit /b 1
    )
)

start "" "%APP_EXE%"
exit /b 0

@echo off
rem What every add-on's start.bat does (the same as addon-start.sh on a Mac): builds the studio, then runs it as that one tool.
rem   addon-start.bat <add-on id> <default port> <the add-on's folder> [port]
if "%~3"=="" goto :alone
setlocal
set "ADDON=%~1"
set "PORT=%~2"
if not "%~4"=="" set "PORT=%~4"
for %%h in ("%~3") do set "HERE=%%~fh"
for %%a in ("%~dp0..") do set "APP=%%~fa"
if not exist "%APP%\run.bat" goto :place
call "%APP%\run.bat" --build-only
if errorlevel 1 exit /b 1
call "%APP%\src\main\windows\find-java.bat"
if errorlevel 1 exit /b 1
if not exist "%HERE%\user-data" mkdir "%HERE%\user-data"
if not defined NO_OPEN start "" /min cmd /c "ping -n 4 127.0.0.1 >nul & start http://127.0.0.1:%PORT%/addon/%ADDON%?alone=1"
cd /d "%APP%"
chcp 65001 >nul 2>&1
if not defined PIXEL_STUDIOS_CLASSES set "PIXEL_STUDIOS_CLASSES=build\classes"
set "PIXEL_STUDIOS_TOOL=%ADDON%"
set "PIXEL_STUDIOS_DATA=%HERE%\user-data"
set "PIXEL_STUDIOS_PORT=%PORT%"
"%PS_JAVA%" -Xms32m -Xmx256m -XX:+UseSerialGC -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp "%PIXEL_STUDIOS_CLASSES%" pixelstudios.app.Main
exit /b %errorlevel%

:alone
echo Run an add-on's own start.bat: this file is only the part they share. 1>&2
exit /b 1
:place
echo Put this folder directly in Pixel Studios\user-additional-features\ (not in a folder inside it), then run it again. 1>&2
exit /b 1

@echo off
rem Build (only when the Java sources changed) and start Pixel Studios on Windows.  run.bat [--open]
rem The same as run.sh on a Mac: needs Java 21+ (a JDK, with javac) and ffmpeg. No libraries, no Maven.
rem PIXEL_STUDIOS_CLASSES builds into (and runs from) another folder instead: the tests use their own.
setlocal
cd /d "%~dp0"
chcp 65001 >nul 2>&1
call "%~dp0src\main\windows\find-java.bat"
if errorlevel 1 exit /b 1
if not defined PIXEL_STUDIOS_CLASSES set "PIXEL_STUDIOS_CLASSES=build\classes"
"%PS_JAVA%" src\main\windows\StudioBuilder.java
if errorlevel 1 exit /b 1
if "%~1"=="--build-only" exit /b 0
rem Small memory settings: videos are streamed, never held in memory.
"%PS_JAVA%" -Xms32m -Xmx256m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp "%PIXEL_STUDIOS_CLASSES%" pixelstudios.app.Main %*
exit /b %errorlevel%

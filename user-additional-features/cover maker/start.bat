@echo off
rem The cover maker on its own, on Windows: the same as start.sh on a Mac.   start.bat [port]   (default 8788; needs Java 21+ and ffmpeg)
rem Double-click it, or set NO_OPEN=1 first to not open the browser.
call "%~dp0..\addon-start.bat" cover-maker 8788 "%~dp0." %1
if errorlevel 1 if not defined NO_OPEN pause

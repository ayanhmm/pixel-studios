@echo off
rem The 3D character maker on its own, on Windows: the same as start.sh on a Mac.   start.bat [port]   (default 8787)
rem Double-click it, or set NO_OPEN=1 first to not open the browser.
if not exist "%~dp0..\..\..\addon-start.bat" goto :place
call "%~dp0..\..\..\addon-start.bat" 3d-characters 8787 "%~dp0." %1
if errorlevel 1 if not defined NO_OPEN pause
exit /b

:place
echo Put this folder back in Pixel Studios\user-additional-features\3d player\user-accessible-features\, then run it again. 1>&2
if not defined NO_OPEN pause
exit /b 1

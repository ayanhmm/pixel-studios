@echo off
rem Double-click in File Explorer to start Pixel Studios. Close this window to stop it.
title Pixel Studios
call "%~dp0run.bat" --open
if errorlevel 1 pause

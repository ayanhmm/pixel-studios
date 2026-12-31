@echo off
rem Writes user-data\help-proof.html: every "?" help text, the studio's and every add-on's, grouped by area.
rem Needs only Java 21+ (the same as the studio). Run from anywhere: src\main\tools\help-proof\help-proof.bat
setlocal
cd /d "%~dp0..\..\..\.."
chcp 65001 >nul 2>&1
call "src\main\windows\find-java.bat"
if errorlevel 1 exit /b 1
"%PS_JAVA%" -Dstdout.encoding=UTF-8 src\main\tools\help-proof\HelpProof.java .
exit /b %errorlevel%

@echo off
rem Sets PS_JAVA to the java.exe of a JDK 21 or newer: JAVA_HOME, then the PATH, then the usual install folders.
rem Labels and "goto", not blocks in brackets: folder names like "Program Files (x86)" would end a block early.
set "PS_JAVA="
if defined JAVA_HOME call :try "%JAVA_HOME%"
if defined PS_JAVA exit /b 0
for /f "delims=" %%j in ('where javac 2^>nul') do call :beside "%%j"
if defined PS_JAVA exit /b 0
for /d %%d in ("%ProgramFiles%\Eclipse Adoptium\jdk-*" "%ProgramFiles%\Java\jdk-*" "%ProgramFiles%\Microsoft\jdk-*" "%ProgramFiles%\Zulu\zulu-*" "%ProgramFiles%\Amazon Corretto\jdk*" "%LOCALAPPDATA%\Programs\Eclipse Adoptium\jdk-*") do call :try "%%~d"
if defined PS_JAVA exit /b 0
echo Pixel Studios needs Java 21 or newer (a JDK). Install it with:  winget install EclipseAdoptium.Temurin.21.JDK 1>&2
echo Then open a new window and start it again. 1>&2
exit /b 1

:beside
if defined PS_JAVA exit /b 0
call :try "%~dp1.."
exit /b 0

:try
if defined PS_JAVA exit /b 0
if not exist "%~1\bin\javac.exe" exit /b 0
for /f "tokens=2" %%v in ('""%~1\bin\javac.exe" -version 2^>^&1"') do call :version "%~1" "%%v"
exit /b 0

:version
for /f "tokens=1 delims=.-+" %%m in ("%~2") do if %%m GEQ 21 set "PS_JAVA=%~1\bin\java.exe"
exit /b 0

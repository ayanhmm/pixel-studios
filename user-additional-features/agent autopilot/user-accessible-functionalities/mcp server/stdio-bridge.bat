@echo off
rem Pixel Studios' MCP server for assistants that run a local server as a program (Claude Desktop), on Windows: the same as
rem stdio-bridge.sh on a Mac. It only passes messages on to the running studio.  stdio-bridge.bat [--port 8766]
setlocal
cd /d "%~dp0..\..\..\.."
call src\main\windows\find-java.bat
if errorlevel 1 exit /b 1
if not defined PIXEL_STUDIOS_CLASSES set "PIXEL_STUDIOS_CLASSES=build\classes"
if not exist "%PIXEL_STUDIOS_CLASSES%\pixelstudios\addons\autopilot\mcp\bridge\McpStdioBridge.class" goto :unbuilt
"%PS_JAVA%" -Xmx32m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -cp "%PIXEL_STUDIOS_CLASSES%" pixelstudios.addons.autopilot.mcp.bridge.McpStdioBridge %*
exit /b %errorlevel%
:unbuilt
echo Pixel Studios isn't built yet: start it once with run.bat 1>&2
exit /b 1

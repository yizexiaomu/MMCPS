@echo off
setlocal
chcp 65001 >nul
cd /d "%~dp0"
set "JAVA_CMD=java.exe"
if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
if not exist "server-release.jar" goto missing
if not exist "config\mods\CoopCampaign-Parallel-140-160.8.jar" goto missing
echo Mindustry 160.8 + Coop Campaign 0.1.0 - Java 17
echo Console: multi on, multi open erekir, multi home, multi limit, multi list, multi off home, campsave, exit
"%JAVA_CMD%" -Dfile.encoding=UTF-8 -jar "server-release.jar" campaign
if errorlevel 1 (
  echo Startup failed. Check Java 17, the configured port and the log above.
  pause
  exit /b 1
)
exit /b 0
:missing
echo Please extract the complete server ZIP to a writable directory.
pause
exit /b 1

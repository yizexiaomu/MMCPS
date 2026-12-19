@echo off
setlocal
cd /d "%~dp0"
if not exist "Mindustry.jar" goto missing
if not exist "data\mods\MMCPS-Client-154-160.8.jar" goto missing
set "JAVA_CMD=java.exe"
for %%J in (javac.exe) do if not "%%~$PATH:J"=="" for %%K in ("%%~$PATH:J") do set "JAVA_CMD=%%~dpKjava.exe"
if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
set "MINDUSTRY_DATA_DIR=%CD%\data"
if /i "%~1"=="--check" (
  "%JAVA_CMD%" -version
  echo MMCPS Client 0.1.4-dev3, Mindustry 160.8
  exit /b
)
"%JAVA_CMD%" -Dfile.encoding=UTF-8 "-Dmindustry.data.dir=%MINDUSTRY_DATA_DIR%" -jar "Mindustry.jar"
if errorlevel 1 (
  echo Check your Java 17 installation and data\last_log.txt.
  pause
  exit /b 1
)
exit /b 0
:missing
echo Extract the entire ZIP to a writable directory.
pause
exit /b 1

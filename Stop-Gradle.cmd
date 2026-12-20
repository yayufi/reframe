@echo off
setlocal
cd /d "%~dp0" || exit /b 1
if exist "%JAVA_HOME%\bin\javac.exe" goto java_ready
for %%V in (17 21) do (
  for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-%%V*") do (
    if exist "%%~fD\bin\javac.exe" (
      set "JAVA_HOME=%%~fD"
      goto java_ready
    )
  )
)
set "JAVA_HOME="
where javac.exe >nul 2>nul
if errorlevel 1 (
  echo Install Temurin JDK 17 for Windows x64, then open this file again.
  echo https://adoptium.net/temurin/releases/?version=17
  pause
  exit /b 1
)
:java_ready
echo This stops Gradle 8.10 processes for this Windows user and Gradle home.
echo This can interrupt other Gradle 8.10 builds.
echo Close development clients and finish other builds before continuing.
echo This helper does not delete files, change permissions or close RuneLite.
echo.
choice /c YN /n /m "Stop Gradle 8.10 now? [Y/N] "
if not "%errorlevel%"=="1" exit /b 0
call "%~dp0gradlew.bat" --stop
if errorlevel 1 (
  echo The stop request failed. See the messages above.
  pause
  exit /b 1
)
echo Close this window and any other terminals open in old project folders.
echo Retry deleting only the old extracted folders in File Explorer.
pause

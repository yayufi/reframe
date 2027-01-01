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
echo Reframe 0.9.3 - development client
echo Run Test-Reframe.cmd to check the plugin without logging in.
echo Reframe checks the game interface before applying the layout.
echo Select Resizable - Classic Layout or Resizable - Modern Layout in game.
echo Frame style offers Native in both layouts and Fixed-style in Classic.
echo Disable Letterbox and Fixed Resizable Hybrid.
echo Select a Resizable layout in game. Fixed mode is not supported.
echo Position ^& Appearance - Background offers Black, Espresso (default), Walnut and Sand.
echo Wide chat is automatic. Large bank is on by default.
echo Click a chat tab while banking to show chat. Click the same tab to expand the bank again.
echo Minimizable chat is off by default. Transparent chat can always be minimized.
echo A JDK 17 or 21 is required. The first run downloads Gradle and RuneLite.
call "%~dp0gradlew.bat" --no-daemon --console=plain -PruneLiteVersion=1.13.10 run
if errorlevel 1 (
  echo.
  echo Launch failed. See CONTRIBUTING.md under Troubleshooting.
  pause
  exit /b 1
)

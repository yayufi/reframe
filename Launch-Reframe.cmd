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
echo Reframe 1.1.0 - development client
echo Run Test-Reframe.cmd to check the plugin without logging in.
echo Reframe checks the game interface before applying the layout.
echo Use Resizable - Classic or Modern in game.
echo Reframe - Game size is width x height. Type a number and press Enter or Tab.
echo Keep classic ratio uses width to set the height. Uncheck to use the height you entered.
echo Use Fixed-style Options - Interface scale for Fixed-style. Frame style - Off restores OSRS.
echo Native keeps the standard game controls. Clear View moves them outside the scene.
echo Both let Stretched Mode scale your interface.
echo Turn off Overlay Panels - Clear View backdrop for floating controls without a border or shadow.
echo Fixed-style scales the entire frame in both layouts.
echo Modern keeps its native minimap, tabs, inventory and chat.
echo In Modern Fixed-style, transparent or minimized chat extends the scene behind the tabs.
echo Switch to Resizable Classic for the full fixed layout.
echo Disable Letterbox and Fixed Resizable Hybrid.
echo General Settings - Background offers Black, Espresso (default), Walnut and Sand.
echo Panel background - Stone matches the Header and Clear View backdrop.
echo Alt-drag your overlays into the margins or onto the left, right and bottom panels.
echo Large bank is on by default in Fixed-style on Classic and Modern.
echo In Fixed-style on Classic, wide chat is automatic.
echo Click a chat tab while banking to show chat. Click the same tab to expand the bank again.
echo Minimizable chat is off by default.
echo A JDK 17 or 21 is required. The first run downloads Gradle and RuneLite.
call "%~dp0gradlew.bat" --no-daemon --console=plain -PruneLiteVersion=1.13.10 run
if errorlevel 1 (
  echo.
  echo Launch failed. See README.md under Troubleshooting.
  pause
  exit /b 1
)

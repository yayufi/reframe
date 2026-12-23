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
echo Reframe 0.6.35 - local RuneLite development client
echo Run Test-Reframe.cmd to check the plugin without logging in.
echo The classic layout remains inactive outside OSRS revision 243.
echo Select Resizable - Classic Layout in game. For the classic look, turn off
echo Transparent Chatbox and Transparent Side Panel. With transparent chat on,
echo the game view extends behind messages.
echo Disable Letterbox and Fixed Resizable Hybrid.
echo General Settings - Background offers Black, Espresso (default), Walnut and Sand.
echo All four backgrounds are solid. Panel padding defaults to 0 px.
echo Wide chat is automatic. Large bank is on by default.
echo Click a chat tab while banking to show chat. Click the same tab to expand the bank again.
echo Minimizable chat is off by default.
echo The map uses bundled map pictures and game data. No map service is needed.
echo Enable Reframe's Map and set Map hotkey or enable Use OSRS globe.
echo In Fixed Mode and Resizable - Modern Layout, the map opens without a dock.
echo Return to Classic to restore your scale and dock. Set Classic scale to Off for map only.
echo Click the minus on the dock to hide it. Click the plus in the same spot to restore it.
echo In Classic and Modern, use the bottom-right icon for Fullscreen.
echo In Fixed Mode, both globe options open the same map.
echo In Modern, move the map by its top grip and resize it by any edge.
echo Click X, press Esc or use the map hotkey to close either map view.
echo In an uncharted area, choose View Entrance, View Gielinor or Expand Map.
echo In the Gauntlet, click the minimap globe for the native map. Ctrl+M also works if enabled in OSRS.
echo Click a marked entrance to visit a dungeon. Right-click a dungeon map to go up one level.
echo Zoom becomes Reset Zoom when you change the zoom. Click the button to reset it in place.
echo When tracking pauses, click Center Map on the map or the yellow You arrow to follow your character again.
echo With Shortest Path enabled, Shift-click to set a route. Shift-click again to clear.
echo Click the red Route arrow to see your destination without clearing the route.
echo A JDK 17 or 21 is required. The first run downloads Gradle and RuneLite.
call "%~dp0gradlew.bat" --no-daemon --console=plain -PruneLiteVersion=1.13.10 run
if errorlevel 1 (
  echo.
  echo Launch failed. See README.md under Troubleshooting.
  pause
  exit /b 1
)

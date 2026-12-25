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
echo Reframe 1.0.0 - development client
echo Run Test-Reframe.cmd to check the plugin without logging in.
echo Framing requires OSRS revision 243.
echo Use Resizable - Classic or Modern in game.
echo Try General Settings - Frame style with Frame size at 150%%.
echo Native keeps the standard game controls. Clear View moves them outside the scene.
echo Both let Stretched Mode scale your interface.
echo Turn off Overlay Panels - Clear View Panel for floating controls without a border or shadow.
echo Fixed-style scales the entire frame in both layouts.
echo Modern keeps its native minimap, tabs, inventory and chat.
echo In Modern Fixed-style, transparent or minimized chat extends the scene behind the tabs.
echo Switch to Resizable Classic for the full fixed layout.
echo Disable Letterbox and Fixed Resizable Hybrid.
echo General Settings - Background offers Black, Espresso (default), Walnut and Sand.
echo The margins stay solid. Panel padding defaults to 0 px.
echo Panel background includes fine stone grain. Black stays solid.
echo Overlay Panels work with or without a map.
echo Combat ^& XP bar, Transparent bar and Show virtual levels default to on.
echo XP display time defaults to 12 seconds. Enter 0 for no timeout.
echo For the riveted header, turn off Transparent bar under Combat ^& XP bar.
echo Enable a left or right overlay panel to see the faceted stars.
echo For exact boss HP, keep Show boss health overlay enabled in OSRS.
echo Click the XP area above the minimap for Default, Total XP or a skill.
echo Hover there and click X to clear only the XP display.
echo Large bank is on by default in Fixed-style on Classic and Modern.
echo In Fixed-style on Classic, wide chat is automatic.
echo Click a chat tab while banking to show chat. Click the same tab to expand the bank again.
echo Minimizable chat is off by default.
echo The map uses bundled map pictures and game data. No map service is needed.
echo Enable Reframe's Map and set Map hotkey or enable Use OSRS globe.
echo Enable Docked Map and a side panel to see the stone compass beside a horizontal dock.
echo Fill panel corners widens the map instead. Resizable maps are independent.
echo Enable Docked Map in Classic or Modern. Fixed Mode opens the map on demand.
echo Set Frame size to Off for map only.
echo Click the minus on the dock to hide it. Click the plus in the same spot to restore it.
echo Use the bottom-right Fullscreen icon to fill the game frame.
echo In Fixed-style and Fixed Mode, the regular map stays above visible chat.
echo In Clear View, the map fits the 3D view. In Native without a dock, you can move and resize it.
echo Exit Fullscreen returns to the regular map if you expanded it, or closes a directly opened map.
echo Click X, press Esc or use the map hotkey to close either map view.
echo In an uncharted area, choose View Entrance, View Gielinor or Expand Map.
echo In the Gauntlet, click the minimap globe for the native map. Ctrl+M also works if enabled in OSRS.
echo Click a marked entrance to visit a dungeon. Right-click a dungeon map to go up one level.
echo The mouse wheel zooms around the map center in both directions.
echo Zoom becomes Reset Zoom when you change the zoom. Click the button to reset it in place.
echo When tracking pauses, click Center Map on the map or the yellow You arrow to follow your character again.
echo With Shortest Path enabled, Shift-click to set a route. Shift-click again to clear.
echo The line shortens as you move and refreshes after detours.
echo Click the red Route arrow to see your destination without clearing the route.
echo A JDK 17 or 21 is required. The first run downloads Gradle and RuneLite.
call "%~dp0gradlew.bat" --no-daemon --console=plain -PruneLiteVersion=1.13.10 run
if errorlevel 1 (
  echo.
  echo Launch failed. See README.md under Troubleshooting.
  pause
  exit /b 1
)

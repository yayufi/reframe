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
echo Reframe 0.6.14 - local RuneLite development client
echo Unreviewed QA build. For no-login tests use Test-Reframe.cmd.
echo The classic layout remains inactive outside OSRS revision 243.
echo Select Resizable - Classic Layout in game. For the classic look, turn off
echo Transparent Chatbox and Transparent Side Panel. With transparent chat on,
echo the game view extends behind messages.
echo Disable Letterbox and Fixed Resizable Hybrid.
echo Wide chat is automatic. Large bank is on by default.
echo Allow chat minimization is off by default.
echo The map uses bundled map pictures and game data. No map service is needed.
echo For an on-demand map, turn off Show map panel and set Toggle map hotkey
echo or enable Replace globe shortcuts. Use Off under Classic scale for map only.
echo Expand Map and Exit Map share one button. Full Screen is at the bottom right of the floating map.
echo Map Options lets the panel button, hotkey and globe open full screen by default.
echo Drag anywhere on the compass pad to pan. Press Esc or click X to return to your character.
echo Click a marked entrance to visit a dungeon. Right-click a dungeon map to go up one level.
echo Click Center Map or the yellow You arrow to return to your character. Drag with the middle button to pan.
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

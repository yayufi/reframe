# Reframe 1.1.0 verification

[Back to Reframe](../README.md) · [Patch notes](../CHANGELOG.md)

## Automated checks

Run `./gradlew -PruneLiteVersion=1.13.10 clean build` with JDK 17 or 21. On Windows, use `Test-Reframe.cmd`.

The clean build used JDK 21, Gradle 8.10 and RuneLite 1.13.10. All 177 tests in 24 suites passed from source and again with the packaged plugin JAR on the test classpath in place of the main classes and resources.

The tests cover profile preferences, Stretched Mode, overlay movement, panel artwork and caching, banking, chat and the game update warning. The native globe click and the parent widgets that contain the OSRS map are checked in simulated client state. OSRS runs the map scripts in game.

## Comparison with 1.0.1

With the optional map and bar off in 1.0.1, 9,216 frame and panel layouts matched across Classic and Modern. The checks varied window size, scaling, frame style, offsets and panel combinations. Rendered margins matched for 480 cases on the first draw, when saving the artwork and when reusing it.

## In-game checklist

1. Open an existing profile and check frame size, style, offsets, colors and panel choices. Switch profiles and confirm the settings return.
2. In Resizable Classic and Modern, try Native, Clear View and Fixed-style. Click the globe, pan, resize the client, then close the map. Check that its controls stay reachable and the frame returns. Repeat with chat minimized and try the game's fullscreen option.
3. Turn on **Header** and drag an overlay onto the stone strip. Toggle the left and right panels independently and check that the header spans both. Drag an overlay into each panel. Toggle **Clear View Panel** and check the borders and shadows. Try Stretched Mode and a narrow window.
4. In Fixed-style, open the bank, bring chat back with a tab and fold it again. Close the bank and check the previous chat state with **Minimizable chat** on in Classic.

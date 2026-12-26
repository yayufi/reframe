# Reframe 1.1.0 verification

[Back to Reframe](../README.md) · [Patch notes](../CHANGELOG.md)

## Automated checks

Run `./gradlew -PruneLiteVersion=1.13.10 clean build` with JDK 17 or 21. On Windows, use `Test-Reframe.cmd`.

The clean build used JDK 21, Gradle 8.10 and RuneLite 1.13.10. All 201 tests in 26 suites passed from source and again with the packaged plugin JAR on the test classpath in place of the main classes and resources.

The settings checks cover the grouped panel controls, the blank line and the order of both color menus. A profile with the retired **Default** panel setting opens with **Walnut**. Saved colors and Stone carry over.

The tests cover profile preferences, Stretched Mode, overlay movement, panel artwork and caching, banking, chat and the game update warning. The native globe click and the parent widgets that contain the OSRS map are checked in simulated client state. OSRS runs the map scripts in game.

## Bank layout

The regression tests simulate an interface refresh that shrinks a parent widget between rendered frames. They check that a visible bank item is back inside the parent's bounds before the next input cycle, without waiting for another render. They also cover chat position, quantity prompts and layout changes. The tests use simulated widgets and do not send clicks to the game.

## Game size

The width and height fields use RuneLite’s standard size control. **Keep classic ratio** starts off. In an isolated RuneLite settings window with simulated game services, a 125% profile opened at 956 × 629. With 1100 × 700 entered, enabling the lock produced a 1100 × 723 layout while the fields retained 1100 × 700. At 1200 × 850, turning the lock off restored the entered height of 850.

Checks covered Enter, Tab, clicking away, spinner arrows and the saved height across edits. All 18,432 unlocked and Fixed-style layout comparisons matched the previous test build. Pixel checks also confirmed that **Stone** uses the Header texture on all three overlay panels, including after a cached background change.

## Comparison with 1.0.1

With the optional map and bar off in 1.0.1, 9,216 frame and panel layouts matched across Classic and Modern. The checks varied window size, scaling, frame style, offsets and panel combinations. Before the Clear View backdrop changed to Header stone, rendered margins matched for 480 cases on the first draw, when saving the artwork and when reusing it.

## Saved artwork

The cached top strip includes the entire Header, including both rivets and the engravings over the side panels. A test clears the canvas after saving the strip and checks that the next frame restores it without calling the painter.

At 3840 × 2160 with Classic Fixed-style at 100%, Header and both side panels enabled, the saved pixel buffers fell from 30.17 MiB to 1.39 MiB. The same layout at 1920 × 1080 went from 6.44 MiB to 1.39 MiB. Both matched the previous rendering pixel for pixel. These figures measure the frame artwork alone.

## In-game checklist

1. Open an existing profile and check game size, style, offsets, colors and panel choices. Switch profiles and confirm the settings return.
2. In Resizable Classic and Modern, try Native, Clear View and Fixed-style. Click the globe, pan, resize the client, then close the map. Check that its controls stay reachable and the frame returns. Repeat with chat minimized and try the game's fullscreen option.
3. Turn on **Header** and drag an overlay onto the stone strip. Toggle the left and right panels independently and check that the header spans both. Drag an overlay into each panel. Change **Panel background** and check that only the left, right and bottom panels change color. Turn off **Header** and check that **Clear View backdrop** keeps its stone. Toggle the backdrop and check the borders and shadows. Try Stretched Mode and a narrow window.
4. In Fixed-style, open the bank, bring chat back with a tab and fold it again. Close the bank and check the previous chat state with **Minimizable chat** on in Classic.

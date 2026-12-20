# Reframe ultrawide test

**Windows • 0.6.10 submission candidate • about 10 minutes**

This is an unapproved development build. Use the source you received from the developer. Run the automated checks without logging in first. Live testing is optional. No sign-in files, tokens, character information, profile exports or private messages are needed for a bug report.

## Start here

1. Install a [JDK 17](https://adoptium.net/temurin/releases/?version=17) if you don’t already have a JDK. Extract the whole ZIP to a writable folder. Keep the files together.
2. Double-click **Test-Reframe.cmd**. The first run downloads Gradle and dependencies. Expect **Build and tests passed**. This step doesn’t launch the game.
3. For the optional visual checks, **Launch-Reframe.cmd** runs the development client. If you use a Jagex account, consult [RuneLite’s development login instructions](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts). Keep any credentials and session files on your computer.
4. Start with your usual Windows scaling. Maximize RuneLite, enable **Reframe**, choose **Resizable - Classic Layout** in game, and switch off transparent chat and side panel. Turn off Letterbox, Fixed Resizable Hybrid, Stretched Mode and any competing globe shortcut for this first pass. Set both Reframe offsets to zero.

## Visual checks

| Check | What to look for |
| --- | --- |
| **Setup note** | Move the pointer over all four lines under **In-game setup**, then back onto **Classic scale**. The note should keep its original colors. |
| **Classic view** | Try **100%**, **118%** and **Auto (fit window)** with the map off. Check that the game is centered, the minimap is round and the scene sits above opaque chat. |
| **Pointer alignment** | Hover over the first and last inventory slots, the minimap globe, chat tabs and bank corners. The hovered control should match the pointer. Stop if clicks land elsewhere. |
| **Margins** | Alt-drag a movable overlay into each side margin. Open and close the RuneLite sidebar and restore and maximize the window. Check that the overlay stays reachable. Empty margins should block game clicks. |
| **Map panel** | Enable Reframe’s Map and **Show map panel**. Start at **Auto** with the default 18 px gap. Try bottom, top, left and right. Compare **Compact** and **Fill to edge**. Check for overlap, clipping or unreadable controls. If the available height cannot fit a 200 px panel, expect it to use a side that fits. |
| **Map transitions** | Expand the map, try the compass pad, go full screen and press **Esc**. Check that one panel returns to the same position, centered on your character. Try a manually resized and locked panel, then reopen the client. |
| **Chat and bank** | With **Large bank** on, open and close the bank. Check the camera and chat return to their previous layout. Try transparent chat, then turn it off again. |
| **Two monitors, if available** | Move the window between monitors with different display scaling. Repeat the pointer and map checks. Note any panel left on the old monitor. Turn Reframe off and check the ordinary game layout returns. |

## Report back

Copy these lines, even if everything passed. A cropped screenshot of a problem is useful. Hide your name, chat and any private information.

- Monitor resolution and Windows display scale
- RuneLite maximized or windowed, sidebar open or closed
- Reframe scale, map side and size, offsets and gap
- Which checks passed or failed
- First step that caused a problem, expected result and actual result
- Whether the problem persists after toggling Reframe off and on

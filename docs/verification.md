# Reframe verification notes

## 0.9.1 verification notes

The clean build passed 429 tests against RuneLite 1.13.10. New checks cover Clear View’s smaller 3D view and Wide View in both Resizable layouts, in windows of many sizes, and switching between them. Others check that Game size gives the same frame in Native, Clear View and Wide View, with and without stretching. Native’s sizes matched the previous version in random windows, sizes and stretching. New checks measure where the game puts split private chat in Fixed-style with chat open, transparent and minimized, and when a message arrives during a bank visit. The positions come from the game's own scripts at revision 243. These checks do not test a live game session.

## 0.9.0 verification notes

The clean build passed 426 tests against RuneLite 1.13.10. They cover Clear View in both Resizable layouts, small windows, switching styles and layouts, and handing the view back when Reframe is turned off.

In simulation, Native and Fixed-style match 0.8.0 over 30,000 steps of random banking, resizing, chat and settings changes on game revisions 243 and 250. These checks do not test a live game session.

## 0.8.0 verification notes

The clean build passed 419 tests against RuneLite 1.13.10. They cover Native in both Resizable layouts and Fixed-style in Resizable Classic.

In simulation, Fixed-style matches 0.7.0 over 48,000 steps of random banking, resizing, chat and settings changes. The only difference is that transparent chat can be minimized with the option off. Another 48,000 steps switched between both styles and both layouts on game revisions 243 and 250. Fixed-style gave exactly the same result as Native in Modern.

Saved profiles were checked with every scale, including Custom and Auto. They open in Fixed-style with the scale unchanged. Profiles that used the retired Off scale open in Native. These checks do not test a live game session.

## 0.7.0 verification notes

The clean build passed 389 tests against RuneLite 1.13.10. The new checks simulate an interface refresh that shrinks the bank's parents between rendered frames. A visible bank item is back inside its parents before the next input cycle. They also cover chat position and quantity prompts.

The world map is turned off. Profiles that had it on are checked in every layout: the map doesn't open, the game stays centered and the hidden settings keep their saved values.

The layout was checked with OSRS revision 243. On a later revision it runs only while the interface matches everything the layout checks.

## 0.6.36 verification notes

The clean build passed 382 tests across 59 suites against RuneLite 1.13.10. Dock checks cover all four edges, the 45 × 45 restore target, hover and press states, trim, shadows, narrow gaps and resized panels.

The cog tests open RuneLite’s configuration panel with missing dropdowns and check recovery from invalid values. A separate check preserved all 156 combinations of Classic scale, Background and Panel size.

In a simulated client, RuneLite’s overlay renderer placed the standard boss health bar against the chat and minimap edges. The drag checks covered 240 sequences across 48 layouts. Eight separate checks confirmed that custom anchors stayed in place.

With OSRS revision 243 and OpenRS2 snapshot 2807, an offline Swing check opened all 130 Quick Search entries. These include 52 official map titles, an alias for The Abyss and 77 shortcuts to specific locations. The shortcuts use 76 distinct positions because both Gauntlets share one lobby. Every position was checked against the projected map and rendered terrain. These checks do not test a live game session.

## 0.6.35 verification notes

[Back to Reframe](../README.md) · [Patch notes](../CHANGELOG.md) · [Previous checks for 0.6.33](https://github.com/yayufi/reframe/blob/5ea6c71f8133f03bb23eb14702fec5cd738aa32f/docs/verification.md)

## Local build

Reframe keeps the Plugin Hub ID `reframe` and the configuration group `outerframe`. Run `./gradlew -PruneLiteVersion=1.13.10 clean build` with JDK 17 or 21.

The clean build with JDK 21, Gradle 8.10 and RuneLite 1.13.10 passed all 367 tests across 57 suites. The JAR contained 213 classes and 207 resources. Each resource matched its source file.

The automated tests cover dropdown recovery, saved panel padding, the game and dock borders, overlay visibility, the one-time tip, map shortcuts, search, controls and navigation. They use simulated client state. RuneLite runs its own checks during Plugin Hub review.

## Offline map checks

Separate checks using OSRS revision 243 and OpenRS2 cache snapshot 2807 passed 524 checks covering ten corrected map squares, 163,840 coordinate round trips, 17 markers and 12 entrance links. An additional rendering check at 13 entrances verified that the gold highlight stays within each icon. These checks do not exercise a live game session.

## Dungeon checks in game

1. Click the Tombs of Amascut entrance on the surface map. Verify that it opens the lobby and that its exit returns to the pyramid on floor 1. Repeat with right-click. Check that only the entrance icon turns gold and that its name appears on hover.
2. Walk through the pyramid. Check the player, bank, raid icon and both doorways. Search for the bank, pan and press **Center Map**. Enter the raid and return to the lobby, then teleport away.
3. Try both Stalker Den entrances. Check that each returns to its own entrance. Check Neypotzli separately via Cam Torum.
4. Try Charred Dungeon, Sunbleak Cave, Minotaurs' Rest, Isle of Souls Dungeon and the Crumbling Tower basement. Click in and out, zoom and pan across room boundaries. Look for duplicates, missing ground or displaced icons.
5. With Shortest Path enabled, Shift-click a walkable tile near a doorway. Check the route target and floor. Compare with Kalphite Lair and Giants' Foundry.

## Frame and control checks in game

1. Open the cog on a fresh profile and an older one. Check all four solid colors and the blank line before **Large bank**. A new profile should start on Espresso with **0 px** padding. Check that a saved gap still works.
2. Drag an infobox or movable overlay across the dock using Alt. Check hover tips near the chat tabs, right-click menus and the dock underneath when the overlay moves away. Try GPU and software rendering.
3. Pan a few pixels with the panel open. Check that **Center Map** appears while the player is still in view. Pan a marker under **Center Map**. The button should stay fixed and remain clickable. Drag from it to uncover the marker.
4. Visit a player-owned house and a raid room. Check the illustrations, search, both browse actions, right-click, **Expand Map** and **Center Map** with a route active.
5. Enter each Gauntlet with **Use OSRS globe** enabled. Test the minimap globe, native **Ctrl+M** when enabled, and a separate Reframe hotkey. Teleport out, re-enter and log out. Check the saved shortcuts and tracking each time.
6. Check that **Zoom** starts flat. Pan, zoom and browse a different floor. Click the far right edge of **Reset Zoom**. The flat label should return and the floor button should stay active. Click the floor button. Your map position and route should survive both clicks. **Center Map** should restore tracking.
7. Fold the panel in a special area and reopen it on the surface. Try the reverse in portrait mode. The wide browse button should occupy exactly the zoom and floor rows. Search should stay in place. Near the bottom of the client, type a short query with many matches. Check that the list flips above the field and scrolls without covering the query.
8. Log in with Reframe enabled and open the All or Game chat tab. Check for one local resize tip. Hop worlds, restart RuneLite and toggle Reframe. The tip should stay silent. A different RuneLite profile that has never seen it should get its own tip.

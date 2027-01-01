# Reframe verification notes

## 1.0 verification notes

The clean build passed 148 tests against RuneLite 1.13.10. New checks compare Full View’s frame with Native’s in both Resizable layouts, in windows of many sizes, with and without stretching, and switch between Full View, Clear View and Native live. They also check that game windows stay clear of chat and the inventory in Clear View’s larger view, and that sizes saved by earlier versions keep the same overall size. These checks do not test a live game session.

## 0.9.2 verification notes

The clean build passed 147 tests against RuneLite 1.13.10. They open the new settings menu in RuneLite’s own settings panel and compare the sizes in Frame size’s hover text with the game’s size in every frame style. They also carry over saved profiles from earlier versions. In Fixed-style, every saved scale and every Custom value from 100% to 400% keeps its percentage. Auto, Native and Clear View profiles get Custom at the size they had. Each profile is converted once, and later choices stay.

Other checks measure where the game puts split private chat in Fixed-style with chat open, transparent and minimized, and when a message arrives during a bank visit. The positions come from the game's own scripts at revision 243. Clear View’s frame is compared with Native’s in both Resizable layouts, in windows of many sizes, with and without stretching, down to 765 × 503. These checks do not test a live game session.

## 0.9.1 verification notes

The clean build passed 142 tests against RuneLite 1.13.10. The tests for the removed world map went with it.

In simulation, the layouts, margins, scaling and saved settings match 0.9.0 over 12,000 steps of random settings, style, layout and size changes. Saved map settings stay in the profile and do nothing. These checks do not test a live game session.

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

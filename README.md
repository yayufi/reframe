# <img src="icon.png" alt="" width="40" height="40"> Reframe

Drag RuneLite overlays outside the game screen. Reframe gives **Resizable - Classic Layout** the look of fixed mode. Keep the game centered, place timers and infoboxes in the margins, and optionally pin a world map beside it.

**Development build for Plugin Hub review.** Reframe has not been approved for the RuneLite Plugin Hub. It uses RuneLite’s built-in Alt-drag controls for movable overlays. Native game widgets keep their own placement rules.

> Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy. This content is not endorsed by or affiliated with Jagex.

![Game-sized map above a compass pad with a Shortest Path route in a simulated client](docs/Floating.png)

[View the side layout](docs/Floating-side.png) · [View it without a panel](docs/Floating-solo.png)

## Windows development setup

[Testing on an ultrawide monitor? Start here.](ULTRAWIDE-TEST.md)

1. Clone this repository or extract the GitHub source ZIP to a writable folder. Use JDK 17.
2. Double-click **Launch-Reframe.cmd** to run this build in the RuneLite development client. The first run downloads Gradle and the client dependencies.
3. Follow **In-game setup** above **Classic scale** in Reframe’s settings. Try switching **Transparent Chatbox** on and off with messages visible. The scene should extend behind transparent chat, then return above opaque chat.
4. To try the map, turn on **Enable Reframe's Map**. Under **Map Options**, leave **Show map panel** on. Use an active Classic scale for the panel. The default is below the game with 18 px of padding.
5. Click **Expand Map**. The map covers the game frame, including chat and inventory. Click **Exit Map** in the same spot to get back to the game. The pinned map returns to your character and keeps any active route.
6. Drag anywhere on the compass pad to pan. Scroll over it to zoom. The **Full Screen** icon at the bottom right of the floating map expands the same view across the margins. Press **Esc** or **Exit Full Screen** to return to the game. The top-right **X** closes the floating map.

**Test-Reframe.cmd** builds and tests without logging in.

## Classic view

[Preview the settings panel](docs/Setup.png)

- In game, select **Resizable - Classic Layout**. For the classic look, turn off **Transparent Chatbox** and **Transparent Side Panel**. Start with Stretched Mode and other layout plugins off.
- Prefer seeing the world behind your chat? Turn on **Transparent Chatbox**. The camera uses the same center as minimized chat while messages and tabs stay visible. OSRS still controls click-through. Reframe leaves both game settings alone.
- Choose a scale or **Auto (fit window)**. The frame keeps the classic 765 × 503 proportions. The inventory and minimap stay in place when the camera recenters.
- Hold **Alt** and drag movable RuneLite overlays into the margins. Alt + right-click resets an overlay. Game widgets and some plugin drawings have fixed positions.
- Turn on **Large bank** to give the bank the chat area while open. **Allow chat minimization** separately lets you expand the view by clicking the active chat tab.

The layout checks for OSRS revision **243** before changing game widgets. It stays inactive on other revisions pending a compatibility check.

## The local map

Reframe now draws the map with a local adaptation of World Map Plus. The map pictures are bundled in this build, so you can use the panel without a separate World Map Plus installation or map server. Only one plugin should take over the globe's left-click at a time. RuneLite still loads its normal game data.

- **Left-click a linked entrance** to look inside. **Right-click the dungeon terrain** to move one map closer to the surface and highlight the entrance. Try searching for Mor Ul Rek and right-clicking twice. If no entrance is mapped, you’ll see a surface overview and a notice.
- **Click the yellow You arrow** or its label to return to your character. It has the same effect as **Center Map** or leaving full screen. It restores your default zoom and resumes tracking. Your route stays active. With the panel off, the map closes and follows you when you reopen it.
- **Drag to pan** with the left, middle or right mouse button. Zoom with the wheel or the + and − controls. Double-clicking terrain leaves the zoom unchanged. Right-clicking surface terrain does nothing.
- **Map Options → Open full screen by default** expands the map across the entire RuneLite window, including the black margins. The RuneLite sidebar stays visible. This setting applies to the panel button, hotkey and OSRS globe shortcut. The panel button reads **Full Screen** when enabled.
- **Replace globe shortcuts** uses Reframe for a left-click on the OSRS globe. On right-click, the globe’s **Floating World Map** and **Fullscreen World Map** entries select the corresponding Reframe view. Other entries, such as Ground Markers, keep their normal actions. Turn the globe shortcut off to use the original map entries.
- **Without a panel**, the controls sit over the inventory column in the classic frame. The same layout takes over temporarily if a custom panel overlaps the game. The compact **Full Screen** icon sits directly below the **X** at the bottom right of the frame.
- **Click the red Route arrow** or label to focus your Shortest Path destination. A red edge flag indicates a different map or floor. Clicking either keeps the route active.
- **Map Panel Layout** controls orientation, side, gap, size and lock. Use **Compact** for a docked panel, **Fill to edge** for a larger panel or **Resizable** to position it manually.
- **Search places** finds named areas and landmarks. The magnifying glass is part of the field. The arrow opens the alphabetical list. At world scale everyday icons disappear so place names stay readable. Zoom in to restore the icons. The Wilderness level lines and their setting are gone.
- **Optional routing** requires [Shortest Path](https://github.com/Skretzo/shortest-path). Install and enable it in the same RuneLite client. **Shift + left-click** a tile or marker to set a destination. Repeat anywhere on the terrain to clear the route, or press **Clear route**. Shift-click a Quest Helper or clue pin at the edge of the map to target the location it represents. Adjust in-game and minimap drawing in Shortest Path.

The yellow **You** arrow, red **Route** arrow and guide pins make room for the corner controls. [See an example with Quest Helper and Shortest Path](docs/Corner-markers.png).

See the [controls and test guide](docs/usage.md) and [QA results](QA-results.md) for limits and test coverage.

## Troubleshooting

- If the launcher cannot find Java, check that a JDK with javac is installed and JAVA_HOME points to it. A first build needs access to Gradle, Maven Central and RuneLite.
- For a missing panel, check the active Classic scale, game layout, OSRS revision, available margin, both map switches and the current profile. Map-only mode omits the panel.
- Give a cold game cache time to load. If the map reports unavailable data, switch **Enable Reframe's Map** off and back on after the game has loaded. Record the location, floor, zoom and revision if the problem repeats.
- Close the test client before replacing the folder. **Stop-Gradle.cmd** can stop remaining Gradle workers.

## Build and test

Use JDK 17. The included Gradle 8.10 wrapper downloads the build tools and dependencies on first use. These commands target RuneLite 1.13.10 and Java 11 bytecode.

**Windows PowerShell**

```powershell
.\gradlew.bat --no-daemon -PruneLiteVersion=1.13.10 clean build
```

**Linux or macOS**

```sh
bash gradlew --no-daemon -PruneLiteVersion=1.13.10 clean build
```

Open `build/reports/tests/test/index.html` for results. The development tests use simulated game state and headless UI components. They do not establish live client compatibility. The Hub identifier is `reframe`. The existing `outerframe` config group and Java package are retained so previous test profiles keep their settings.

## Credits and licensing

Reframe uses the [BSD 2-Clause license](LICENSE). The name Outer Frame in the original notice predates the public name. The code license does not cover third-party artwork or map data. See the [Jagex Fan Content Policy](https://legal.jagex.com/docs/policies/fan-content-policy).

- The layout draws on [Fixed Resizable Hybrid](https://github.com/Lapask/fixed-resizable-hybrid/tree/f5cff9f1174d8d41a094a8d26d4c009eaee7af25) by Lapask ([notice](src/main/resources/META-INF/LICENSE-Fixed-Resizable-Hybrid.txt)) and [Letterbox](https://github.com/randall-hash/letterbox/tree/e257c644ab63cd3759efa5b6893ba08942d1cb65) by Randall Fiorentino ([notice](src/main/resources/META-INF/LICENSE-Letterbox.txt)).
- The picture renderer and map catalogue adapt [World Map Plus](https://github.com/KingKj52/world-map-plus/tree/76908ed45f5e619fd5f1dd44f00c7f0c69404cb6) by KingKj52 ([license](src/main/resources/META-INF/LICENSE-World-Map-Plus.txt), [credits and data sources](src/main/resources/META-INF/NOTICE-World-Map-Plus.txt)). The [map tools](tools/maps/README.md) document the bundled snapshot and its checks.
- Game imagery belongs to Jagex Limited. The [Old School RuneScape Wiki](https://maps.runescape.wiki/osrs/) provided the original map imagery. See the [data notice](src/main/resources/com/outerframe/atlas/plus/DATA-LICENCE.txt). This free non-commercial project is unaffiliated with Jagex, the Wiki and upstream plugin authors.
- The integrated map adapts [Reimagined World Map](https://github.com/Maiz19/reimagined-world-map/tree/17ef7b27a812875a75614397d653dafba6990b11) by maiz ([license](src/main/resources/META-INF/LICENSE-Reimagined-World-Map.txt)). Reframe changes the map controls, layout, activation and interaction with the game frame.
- [Third-party notices](src/main/resources/META-INF/map-notices.md) cover RuneLite, Shortest Path, Jagex and OSRS Wiki materials. The [Shortest Path notice](src/main/resources/META-INF/LICENSE-shortest-path) retains the upstream placeholders. Earlier server references in the notices describe upstream projects.
- The wrapper is distributed under the [Gradle license](gradle/GRADLE-LICENSE.txt) and [notice](gradle/GRADLE-NOTICE.txt).

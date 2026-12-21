# <img src="icon.png" alt="" width="40" height="40"> Reframe

We built Reframe to bring the classic fixed-mode experience to **Resizable - Classic Layout**, with room in the margins for your RuneLite overlays and an optional world map. It preserves the gold standard of **765 × 503** at every scale, so precise clicks, gear swaps and prayer flicks feel second nature.

Choose from preset scales, set your own custom percentage, or automatically fit the game to your window. Position the game frame anywhere within the RuneLite window to suit your setup.

<img src="docs/Native.webp" alt="Reframe at 100% native scale. Quest Helper sits to the left, combat overlays above and infoboxes to the right." width="760">

*Quest Helper, target health, infoboxes, latency and other RuneLite overlays can all sit outside the game frame. The entire black space is your canvas.*

[User guide](docs/usage.md) · [Settings](docs/Map-options.png) · [Large bank](#large-bank) · [World map](#world-map) · [Build and test](#development)

**Availability** · Reframe is awaiting review for the RuneLite Plugin Hub. The classic layout currently targets OSRS revision 243.

We'd like to thank everyone who has helped with testing and feedback so far.

## Set up the classic view

1. In Old School RuneScape, select **Resizable - Classic Layout**. Turn off **Transparent Chatbox** and **Transparent Side Panel** for the classic look.
2. If you moved the chatbox, inventory or minimap in RuneLite, hold **Alt** and **right-click** each one to restore its default position.
3. Choose a **Classic scale** in Reframe. **Auto (fit window)** leaves room for the map panel when space allows.
4. Hold **Alt** and drag a movable RuneLite overlay into a margin.

> **Prefer transparent chat?** Enable **click-through** in game so you can click the ground behind your messages.

## Large bank

Automatically minimizes chat while banking so you can see more rows at once. Chat reopens when you search, enter an amount, or close the bank.

<img src="docs/Large-bank.webp" alt="Large bank shows extra rows with chat minimized and RuneLite overlays in the margins" width="760">

## World map

Turn on **Enable Reframe's Map** and leave **Show map panel** checked. The map docks below the game by default. You can search for places, switch floors and choose which icons to show. The map uses bundled images and local game data.

<img src="docs/Map-enabled.webp" alt="Reframe at 100% native scale with the map pinned directly below the game and overlays in the margins" width="760">

*Map panel enabled.*

### Vertical layout

Open **Map Panel Layout** and enable **Vertical layout** to dock the map on the left. Check **Invert default side** to move it to the right.

<img src="docs/Vertical-map.webp" alt="Vertical map panel to the left of the game, with RuneLite overlays above and below the game frame" width="760">

### Map controls

Click **Expand Map** to cover the game while keeping the margins visible. Click **Exit Map** in the same spot or press **Esc** to return to the pinned panel.

<img src="docs/Expanded-map.webp" alt="Expanded map with a yellow route from Lumbridge and RuneLite overlays in the 48 px gap above the map controls" width="760">

*48 px of padding leaves room for RuneLite overlays between the game frame and the map panel. The yellow route comes from the optional [Shortest Path](https://github.com/Skretzo/shortest-path) plugin.*

| To | Use |
| --- | --- |
| Return to your character | Click **Center Map** or the yellow **You** arrow, even with the controls folded. |
| View a dungeon entrance | Right-click inside the dungeon map to go up one level. |
| Set or clear a route | If using **Shortest Path Plugin**, Shift + left-click to set or clear a route. |
| Open the map on demand | Turn off **Show map panel**. Enable **Replace globe shortcuts** or set **Toggle map hotkey**. |
| Use only the map | Choose **Off (map only)** under **Classic scale** to keep your current game layout. |

### Icon filters

Open **Map Icons** (**Icons** in the vertical layout). Click a category name to choose individual icons, or use the checkbox beside the category to show or hide the whole group.

<img src="docs/Icon-filters.webp" alt="Expanded map with the Services filters open below it and all 29 icons checked" width="760">

## Plugin compatibility

If you're a RuneLite plugin developer interested in adding compatibility with Reframe, we'd be happy to work with you.

You can reach **Yayufi** on [Discord](https://discord.gg/bC3SRMX8) or in game.

## Development

<details>
<summary>Build and run locally</summary>

Use JDK 17. Clone the repository or extract the complete source ZIP before launching. The first run downloads Gradle and RuneLite dependencies. The classic layout activates only on OSRS revision 243.

On Windows, run `Launch-Reframe.cmd` to open the development client or `Test-Reframe.cmd` to build and test without logging in.

On Linux or macOS, run the following commands from the project directory.

```sh
./gradlew -PruneLiteVersion=1.13.10 clean build
./gradlew -PruneLiteVersion=1.13.10 run
```

See the [verification notes](docs/verification.md) for build details and known limitations.

</details>

<details>
<summary>Troubleshooting</summary>

- **Launch fails.** Check that `JAVA_HOME` points to a JDK with `javac` and that the entire project has been extracted.
- **Panel missing.** Check the game layout and revision, choose an active scale, and enable both the map and **Show map panel**. Leave enough space in the margin.
- **Map data unavailable.** Let the game cache finish loading, then switch the map off and back on.
- **Files in use on Windows.** Close the development client first. If files stay locked, finish any other Gradle 8.10 builds before using the manual `Stop-Gradle.cmd` helper.

</details>

## Credits and licensing

Reframe’s source code is licensed under the [BSD 2-Clause license](LICENSE). Game artwork and third-party data have [separate terms](src/main/resources/META-INF/map-notices.md).

> Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy. This content is not endorsed by or affiliated with Jagex.

<details>
<summary>Contributors, data sources and license notices</summary>

- The layout draws on [Fixed Resizable Hybrid](https://github.com/Lapask/fixed-resizable-hybrid/tree/f5cff9f1174d8d41a094a8d26d4c009eaee7af25) by Lapask ([notice](src/main/resources/META-INF/LICENSE-Fixed-Resizable-Hybrid.txt)) and [Letterbox](https://github.com/randall-hash/letterbox/tree/e257c644ab63cd3759efa5b6893ba08942d1cb65) by Randall Fiorentino ([notice](src/main/resources/META-INF/LICENSE-Letterbox.txt)).
- The renderer and map catalogue adapt [World Map Plus](https://github.com/KingKj52/world-map-plus/tree/76908ed45f5e619fd5f1dd44f00c7f0c69404cb6) by KingKj52 ([license](src/main/resources/META-INF/LICENSE-World-Map-Plus.txt), [credits and data sources](src/main/resources/META-INF/NOTICE-World-Map-Plus.txt)). The [map tools](tools/maps/README.md) document the bundled snapshot.
- Reframe adapts [Reimagined World Map](https://github.com/Maiz19/reimagined-world-map/tree/17ef7b27a812875a75614397d653dafba6990b11) by maiz ([license](src/main/resources/META-INF/LICENSE-Reimagined-World-Map.txt)) with changes to the controls, layout and integration with the game frame.
- Game imagery belongs to Jagex Limited. The [Old School RuneScape Wiki](https://maps.runescape.wiki/osrs/) provided the original map imagery. See the [data notice](src/main/resources/com/outerframe/atlas/plus/DATA-LICENCE.txt) and [Jagex Fan Content Policy](https://legal.jagex.com/docs/policies/fan-content-policy).
- [Third-party notices](src/main/resources/META-INF/map-notices.md) cover RuneLite, [Shortest Path](src/main/resources/META-INF/LICENSE-shortest-path), Jagex and OSRS Wiki materials.
- The wrapper is distributed under the [Gradle license](gradle/GRADLE-LICENSE.txt) and [notice](gradle/GRADLE-NOTICE.txt).

</details>

# <img src="icon.png" alt="" width="40" height="40"> Reframe

**Keep the fixed-mode view and move RuneLite overlays outside the game screen.** Reframe centers the game in **Resizable - Classic Layout**, leaving room in the margins for timers, infoboxes and an optional world map.

![Example layout diagram with the map on the left, the game in the center and movable RuneLite overlays on the right](docs/Layout.png)

[User guide](docs/usage.md) · [Settings](docs/Map-options.png) · [Map examples](#world-map) · [Build and test](#development)

**Availability** · Reframe is not yet available on the Plugin Hub. The classic layout currently targets OSRS revision 243.

## Set up the classic view

1. In Old School RuneScape, select **Resizable - Classic Layout**. Turn off **Transparent Chatbox** and **Transparent Side Panel** for the classic look.
2. If you moved the chatbox, inventory or minimap in RuneLite, hold **Alt** and **right-click** each one to restore its default position.
3. Choose a **Classic scale** in Reframe. **Auto (fit window)** leaves room for the map panel when space allows.
4. Hold **Alt** and drag a movable RuneLite overlay into a margin.

> **Prefer transparent chat?** Enable **click-through** in game so you can click the ground behind your messages.

## World map

Turn on **Enable Reframe's Map** to pin the map below the game. For the layout shown above, turn on **Vertical layout** under **Map Panel Layout**. The map uses bundled images and local game data.

![Pinned map with a route near Lumbridge, search, floor controls and Expand Map](docs/Expand-map.png)

Click **Expand Map** to cover the game while keeping the margins visible. The pinned map becomes a compass pad you can drag to pan. Click **Exit Map** in the same spot or press **Esc** to return to the pinned panel.

![Expanded map with the compass pad in the left margin and a route through Lumbridge](docs/Floating-side.png)

| To | Use |
| --- | --- |
| Return to your character | Click **Center Map** or the yellow **You** arrow, even with the controls folded. |
| View a dungeon entrance | Right-click inside the dungeon map to go up one level. |
| Set or clear a route | With the optional [Shortest Path](https://github.com/Skretzo/shortest-path) plugin enabled, **Shift + left-click** a destination. Repeat on the map to clear it. |
| Open the map on demand | Turn off **Show map panel** under **Map Options** and use the globe or **Toggle map hotkey**. |
| Use only the map | Choose **Off (map only)** under **Classic scale** to keep your current game layout. |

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

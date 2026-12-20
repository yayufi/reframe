# <img src="icon.png" alt="" width="40" height="40"> Reframe

Reframe brings the look of fixed mode to **Resizable - Classic Layout**. Drag RuneLite overlays outside the game screen and use the margins for timers, infoboxes or a world map. Your game stays centered.

[User guide](docs/usage.md) · [Settings](docs/Setup.png) · [Side panel](docs/Floating-side.png) · [Floating map](docs/Floating.png)

**Development build** · Reframe is not yet available on the RuneLite Plugin Hub.

## Set up the classic view

1. In Old School RuneScape, select **Resizable - Classic Layout**. Turn off **Transparent Chatbox** and **Transparent Side Panel** for the classic look.
2. In Reframe, choose a **Classic scale** or select **Auto (fit window)** to leave room for the map panel.
3. Hold **Alt** and drag movable RuneLite overlays into the margins. **Alt + right-click** resets an overlay. Native game widgets keep their usual placement rules.

> **Using transparent chat?** Enable **click-through** in the game settings. This lets you click the ground near your character even when the chatbox covers it.

## World map

Turn on **Enable Reframe's Map** to show the map below the game. Use **Map Panel Layout** to change its position and size. The map uses bundled imagery and game data, so it needs no separate map service.

![Map panel showing a route near Lumbridge and the Expand Map button](docs/Expand-map.png)

| Action | Control |
| --- | --- |
| Expand the map over the game | Click **Expand Map**. Your margins stay visible. |
| Return to the pinned panel | Press **Esc** or click **Exit Map**. |
| Find your character | Click **Center Map** or the yellow **You** arrow. |
| Set or clear a route | With [Shortest Path](https://github.com/Skretzo/shortest-path) enabled, **Shift-click** once to set a destination and again to clear it. |

To open the map on demand, turn off **Show map panel** under **Map Options** and use the minimap globe or a hotkey. Choose **Off (map only)** under **Classic scale** to keep your existing game layout.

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
- **Files in use on Windows.** Close the development client and run `Stop-Gradle.cmd` before replacing the folder.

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

# <img src="icon.png" alt="" width="40" height="40"> Reframe

**December 24, 2026 — This guide previews Reframe 0.6.37, which is awaiting RuneLite review. Modern framing, the Combat & XP bar and overlay panels aren’t available on the Plugin Hub yet.**

**Reframe** lets you place RuneLite overlays **outside the game frame**, keeping them in sight and out of the way.

Enjoy the classic **765 × 503** fixed-mode experience at any scale, with the familiar proportions that make precise clicks, gear swaps and prayer flicks second nature.

> **Tip from the Reframe devs**
>
> Shift + right-click an overlay and select **Overlay Origin → Minimap**.
>
> Repeat for each overlay you want to follow the game frame. RuneLite saves your layout per profile.
>
> To skip the green anchor boxes, release **Alt** before the mouse button, then set the origin.

## Reframe in action

<img src="docs/Native.webp" alt="Eldric the Ice King and an Ice elemental with HP and XP above the game, Quest Helper on the left and a red thrall reminder on the right" width="760">

The whole screen is your canvas.

[User guide](docs/usage.md) · [Settings](docs/Map-options.png) · [Large bank](#large-bank) · [Dockable world map](#dockable-world-map) · [Patch notes](CHANGELOG.md) · [Build and test](#development)

We'd like to thank everyone who has helped with testing and feedback so far.

## Choose your layout

Switch back to **Resizable - Modern Layout** and keep your frame, docked map and overlay panels. Use **Frame size** for the game area and RuneLite’s **Stretched Mode** for UI scaling.

### Set up the classic view

1. In Old School RuneScape, select **Resizable - Classic Layout**. Turn off **Transparent Chatbox** and **Transparent Side Panel** for the classic look.
2. If you moved the chatbox, inventory or minimap in RuneLite, hold **Alt** and **right-click** each one to restore its default position.
3. Choose a **Frame size** in Reframe.
4. Hold **Alt** and drag a movable RuneLite overlay into a margin.

Under **General Settings → Background**, choose a solid color for the margins. The options are **Black**, **Espresso** (default), **Walnut** and **Sand**.

> **Prefer transparent chat?** Enable **click-through** in game so you can click the ground behind your messages.

## Combat & XP bar

See boss and target HP side by side.

<img src="docs/Combat-bar.svg" alt="Eldric the Ice King at 367/600 HP alongside an Ice elemental at 0/40 HP, with Strength and Hitpoints XP on the right" width="760">

Track your three most recent skills, a single skill or Total XP.

<img src="docs/XP-tracker.webp" alt="Hunter selected in the XP menu at level 90, with 36% progress and 354,352 XP to level 91" width="760">

## Large bank

The **Large bank** option automatically minimizes chat while banking. Large bank and Minimizable chat apply only to Classic.

<img src="docs/Large-bank.webp" alt="Large bank with chat minimized, extra rows visible and Total XP above the minimap" width="760">

## Dockable world map

Inspired by other map plugins, we handpicked only the essential features for a fast, uncluttered world map.

<img src="docs/Map-enabled.webp" alt="Lumbridge Castle on a Black background with Total XP above the minimap and the world map docked below the game" width="760">

### Flexible layouts

The map can dock on any side of the game frame. Panel padding adjusts the space between your map and game frame to your desire.

<img src="docs/Vertical-map.webp" alt="Black background with the map on the left, Quest Helper on the right and floating overlays below the game" width="760">

<img src="docs/Brutus-panels.webp" alt="Brutus at 5 of 58 HP on Walnut with a portrait map on the left and overlay panels below and to the right" width="760">

<img src="docs/Framed-layout.webp" alt="Two Goblins and a Giant spider in the framed Combat and XP bar, with both side panels and a docked map on Sand" width="760">

### Expanded world map

The docked panel becomes your control hub for the expanded map. Optionally, the fullscreen map can be set to fill the entire RuneLite window for peak routemaxxing.

<img src="docs/Expanded-map.webp" alt="Expanded map on Espresso with the compass and Back to Dock controls on the left and Quest Helper on the right" width="760">

Compatible with [Shortest Path](https://github.com/Skretzo/shortest-path) plugin to shift+click route destinations.

<img src="docs/Shortest-path.webp" alt="A Shortest Path route in game, on the minimap and on the docked map, with the Shift-click to clear route hint below the Clear route button" width="760">

### Map search

Search by name or use **Quick Search** to jump to a map, lobby or dungeon entrance.

<table>
  <tr>
    <td width="54%"><img src="docs/Search-places.webp" width="398" alt="Searching for asga suggests Asgarnia Ice Cave and nearby entrances"></td>
    <td width="46%"><img src="docs/Quick-search.webp" width="338" alt="Quick Search with Asgarnia Ice Cave highlighted"></td>
  </tr>
</table>

### Icon filters

<img src="docs/Icon-filters.webp" alt="Map panel with all 29 Services icons checked and category controls on the right" width="760">

## Plugin compatibility

Have feedback or want Reframe to support your plugin? Message `yayufi` on Discord or **Yayufi** in game.

## Development

<details>
<summary>Build and run locally</summary>

Use JDK 17. Clone the repository or extract the complete source ZIP before launching. The first run downloads Gradle and RuneLite dependencies. Framing activates only on OSRS revision 243.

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
- **Panel missing.** Check the game layout and revision, choose an active frame size, and check both **Enable Reframe's Map** and **Enable Docked Map**. Leave enough space in the margin.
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

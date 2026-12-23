# <img src="icon.png" alt="" width="40" height="40"> Reframe

Reframe uses **Resizable - Classic Layout** to give you a fixed-mode view with room in the margins for your RuneLite overlays and an optional world map. It preserves the gold standard of **765 × 503** at every scale, so precise clicks, gear swaps and prayer flicks feel second nature.

Choose from preset scales, set your own custom percentage, or automatically fit the game to your window. Position the game frame anywhere within the RuneLite window to suit your setup.

## Known issues

Overlays placed in the margins can drift over the game when you resize RuneLite.

> **Tip from the Reframe devs**
>
> Want your overlays to stay in place when resizing? Shift + right-click an overlay and select **Overlay Origin → Minimap**.
>
> Repeat for each overlay you want to follow the minimap. RuneLite remembers the setting after you restart. If the window gets too narrow, widen it to restore the gap.

## Reframe in action

<img src="docs/Native.webp" alt="Reframe at 100% native scale. Quest Helper sits to the left, combat overlays above and infoboxes to the right." width="760">

*Quest Helper, target health, infoboxes, latency and other RuneLite overlays can all sit outside the game frame. The margins are your canvas.*

[User guide](docs/usage.md) · [Settings](docs/Map-options.png) · [Large bank](#large-bank) · [Dockable world map](#dockable-world-map) · [Patch notes](CHANGELOG.md) · [Build and test](#development)

We'd like to thank everyone who has helped with testing and feedback so far.

## Set up the classic view

1. In Old School RuneScape, select **Resizable - Classic Layout**. Turn off **Transparent Chatbox** and **Transparent Side Panel** for the classic look.
2. If you moved the chatbox, inventory or minimap in RuneLite, hold **Alt** and **right-click** each one to restore its default position.
3. Choose a **Classic scale** in Reframe. **Auto** leaves room for the map panel when space allows.
4. Hold **Alt** and drag a movable RuneLite overlay into a margin.

Under **General Settings → Background**, choose a solid color for the margins. The options are **Black**, **Espresso** (default), **Walnut** and **Sand**.

> **Prefer transparent chat?** Enable **click-through** in game so you can click the ground behind your messages.

## Large bank

The **Large bank** option automatically minimizes chat while banking.

<img src="docs/Large-bank.webp" alt="Large bank shows extra rows with chat minimized and RuneLite overlays in the margins" width="760">

## Dockable world map

Inspired by other RuneLite map plugins, Reframe offers a fast, uncluttered world map with the tried-and-true features OSRS players rely on most.

To keep the map aligned with the game frame at every scale, the optional world map was built directly into Reframe’s layout. Its stone controls and gold accents carry the classic OSRS look into the margins.

<img src="docs/Map-enabled.webp" alt="Map docked below the game with the riveted minimize button in its upper-left corner" width="760">

### Flexible layouts

The map can dock on any side of the game frame. New profiles use **0 px** panel padding so the game and dock share a border. Increase **Panel padding** to make room for overlays.

<img src="docs/Vertical-map.webp" alt="Map panel beside the game, with RuneLite overlays above and below the game frame" width="760">

### Map controls

- Use **−**, **+** or the scroll wheel to zoom. The **Zoom** label becomes a **Reset Zoom** button whenever you move away from your default.
- The floor number stays centered. A gold return arrow appears on the left when you browse another floor. Click the floor label to return to your floor without moving the map.
- **Center Map** appears over the map whenever tracking pauses. Click it to follow your character again.

### Places without a local world map

You’ll see a cottage at home, a globe where OSRS has a special map, or a rolled parchment in areas such as Chambers of Xeric. A wide **View Entrance** or **View Gielinor** button replaces the zoom and floor controls until you start browsing. You can still expand the map and search for places.

In the Gauntlet, click the minimap globe or use **Ctrl+M** if enabled in OSRS. Your custom Reframe hotkey still opens Reframe’s map.

### Expanded world map

The docked panel becomes your control hub for the expanded map. Optionally, the fullscreen map can be set to fill the entire RuneLite window for peak routemaxxing.

<img src="docs/Expanded-map.webp" alt="Expanded map with a route near Lumbridge, overlays in the 48 px gap and red Back to Dock arrows below" width="760">

*Shown with 48 px of adjustable padding to accommodate overlays. If you have the [Shortest Path](https://github.com/Skretzo/shortest-path) plugin enabled, Reframe can display your route on the map.*

### On-demand map

Undocked map enjoyers get a collapsible control panel right on the map.

<table>
  <tr>
    <td width="50%"><img src="docs/On-demand-map.webp" width="366" alt="Undocked map of Lumbridge with the controls open on the right"></td>
    <td width="50%"><img src="docs/Folded-controls.webp" width="366" alt="The same map with controls folded away and more terrain visible"></td>
  </tr>
</table>

### Map search

Search by name or browse alphabetically with **Quick Search**.

<table>
  <tr>
    <td width="54%"><img src="docs/Search-places.webp" width="398" alt="Searching for asga suggests Asgarnia Ice Cave and nearby entrances"></td>
    <td width="46%"><img src="docs/Quick-search.webp" width="338" alt="Quick Search with the A–C menu open and Asgarnia Ice Cave highlighted"></td>
  </tr>
</table>

### Icon filters

<img src="docs/Icon-filters.webp" alt="Map panel with all 29 Services icons checked and category controls on the right" width="760">

## Plugin compatibility

Have feedback or want Reframe to support your plugin? Message `yayufi` on Discord or **Yayufi** in game.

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
- **Panel missing.** Check the game layout and revision, choose an active scale, and check both **Enable Reframe's Map** and **Enable Docked Map**. Leave enough space in the margin.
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

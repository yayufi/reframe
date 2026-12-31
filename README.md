# <img src="icon.png" alt="" width="40" height="40"> Reframe

Extra space for your overlays, in sight and out of the way.

**Known issue:** Not compatible with [Interface Layout](https://runelite.net/plugin-hub/show/interface-layout) or other plugins that resize the game's layout. Turn the other plugin off, then turn Reframe off and on again.

<p><img src="docs/Native.webp" alt="Fixed-style on an Espresso background, cooking by the water, with overlays above the game and on both sides" width="760"><br>
<em>Reframe works in both Resizable modes, Modern and Classic.</em></p>

[Patch notes](#patch-notes)

<br>

## Fixed-style mode

Select <ins>Fixed-style</ins> in Reframe and <ins>Resizable - Classic layout</ins> in game.

<p><img src="docs/Classic-Fixed-style.png" alt="Fixed-style on a Sand background, with overlays above the game and to the right" width="760"></p>

Keeps the gold-standard **765 × 503** proportions the game was designed for. Use **Game scale** to make it bigger.

<br>
<br>

## Native mode

A familiar layout with room for your overlays on the outside, in Modern or Classic.

<p><img src="docs/Modern-Native.png" alt="Native style in Modern on a Black background, with overlays above and below the game" width="760"></p>

<br>
<br>

## Clear View mode

Clear View makes the 3D view smaller, so the minimap, inventory and chat sit beside it.

<p><img src="docs/Classic-Clear-View.png" alt="Clear View in Classic on a Black background, fishing from a boat, with a column of overlays to the left and XP Globes above" width="760"></p>

<br>
<br>

## Wide View mode

Wide View is a tighter fit. Its 3D view extends behind the minimap orbs, inventory and chat, and the overlap is intentional.

<p><img src="docs/Classic-Wide-View.png" alt="Wide View in Classic on a Black background, fishing from a boat, with the inventory, chat and minimap orbs over the edges of the 3D view" width="760"></p>

<br>
<br>

## Large bank

The **Large bank** option automatically minimizes chat for fixed-style enjoyers.

<p><img src="docs/Large-bank.webp" alt="Large bank with chat minimized and extra rows visible" width="760"></p>

<br>
<br>

## Feedback

Found a bug, have an idea or want Reframe to support your plugin? Message **yayufi** on Discord or **Yayufi** in game.

We'd like to thank everyone who has helped with testing and feedback so far.

<br>

## Development

<details>
<summary>Build and run locally</summary>

Use JDK 17 or 21. Clone the repository or extract the complete source ZIP before launching. The first run downloads Gradle and RuneLite dependencies. Reframe checks the game interface after updates.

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
- **Files in use on Windows.** Close the development client first. If files stay locked, finish any other Gradle 8.10 builds before using the manual `Stop-Gradle.cmd` helper.

</details>

<br>

## Credits and licensing

Reframe’s source code is licensed under the [BSD 2-Clause license](LICENSE). Game artwork and third-party data have [separate terms](src/main/resources/META-INF/map-notices.md).

Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy. This content is not endorsed by or affiliated with Jagex.

<details>
<summary>Contributors and license notices</summary>

- The layout draws on [Fixed Resizable Hybrid](https://runelite.net/plugin-hub/show/fixed-resizable-hybrid) by Lapask ([notice](src/main/resources/META-INF/LICENSE-Fixed-Resizable-Hybrid.txt)) and [Letterbox](https://runelite.net/plugin-hub/show/letterbox) by Randall Fiorentino ([notice](src/main/resources/META-INF/LICENSE-Letterbox.txt)).
- The world map from earlier versions is turned off. Its unused code and data keep their [original credits and licenses](src/main/resources/META-INF/map-notices.md) until they are removed.
- The wrapper is distributed under the [Gradle license](gradle/GRADLE-LICENSE.txt) and [notice](gradle/GRADLE-NOTICE.txt).

</details>

<br>

## Tip from the Reframe devs

Shift + right-click an overlay and set its **Overlay Origin** to **Minimap** or **Sidepanel**, whichever is closest. This keeps your overlays in position as you resize the game.

<a id="patch-notes"></a>[All patch notes](CHANGELOG.md)

# <img src="icon.png" alt="" width="40" height="40"> Reframe

Extra space for your overlays, in sight and out of the way.

**Future-proof.** Reframe uses the game's own interface and resizing, so your layout is in safe hands.

<p><img src="docs/Classic-Clear-View.png" alt="Clear View in Classic on a Black background, fishing from a boat, with a column of overlays to the left and XP Globes above" width="760"><br>
<em>Reframe works in all screen modes, Modern and Classic.</em></p>

<br>

We'd like to thank everyone who has helped with testing and feedback so far.

[User guide](docs/usage.md) · [Large bank](#large-bank) · [Patch notes](CHANGELOG.md) · [Build and test](#development)

## Fixed-style mode

Reframe preserves the gold-standard **765 × 503** proportions Old School RuneScape was designed around, so the game feels familiar and clicks feel precise.

<p><img src="docs/Classic-Fixed-style.png" alt="Fixed-style in Classic on a Sand background, fighting Brutus, with health and XP Globes above the game and clue notes, boosts and latency to the right" width="760"><br>
<em>Select <strong>Fixed-style</strong> and use <strong>Resizable - Classic layout</strong> in game.</em></p>

<br>

<p><img src="docs/Modern-Fixed-style.png" alt="Fixed-style in Modern on an Espresso background, in the Corrupted Gauntlet, with timers to the left, supplies to the right and XP Globes below" width="760"><br>
<em>Also compatible with <strong>Resizable - Modern layout</strong>.</em></p>

<br>

## Native mode

A familiar layout with room for your overlays on the outside.

<p><img src="docs/Modern-Native.png" alt="Native style in Modern on a Black background, fighting wolves on White Wolf Mountain, with enemy health above the game and boosts and XP Globes below" width="760"></p>

## Clear View mode

Clear View pushes the minimap, inventory and chat out of your game for more visibility.

<p><img src="docs/Modern-Clear-View.png" alt="Clear View in Modern on a Walnut background, mining in the Motherlode Mine, with stone behind the minimap, inventory and chat" width="760"></p>

## Large bank

The **Large bank** option automatically minimizes chat for fixed-style enjoyers.

<p><img src="docs/Large-bank.webp" alt="Large bank with chat minimized and extra rows visible" width="760"></p>

## Feedback and support

Found a bug, have an idea or want Reframe to support your plugin? Message **yayufi** on Discord or **Yayufi** in game.

Enjoying Reframe? [Support the project](https://ko-fi.com/yayufi).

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

## Credits and licensing

Reframe’s source code is licensed under the [BSD 2-Clause license](LICENSE). Game artwork and third-party data have [separate terms](src/main/resources/META-INF/map-notices.md).

Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy. This content is not endorsed by or affiliated with Jagex.

<details>
<summary>Contributors and license notices</summary>

- The layout draws on [Fixed Resizable Hybrid](https://runelite.net/plugin-hub/show/fixed-resizable-hybrid) by Lapask ([notice](src/main/resources/META-INF/LICENSE-Fixed-Resizable-Hybrid.txt)) and [Letterbox](https://runelite.net/plugin-hub/show/letterbox) by Randall Fiorentino ([notice](src/main/resources/META-INF/LICENSE-Letterbox.txt)).
- The world map from earlier versions is turned off. Its unused code and data keep their [original credits and licenses](src/main/resources/META-INF/map-notices.md) until they are removed.
- The wrapper is distributed under the [Gradle license](gradle/GRADLE-LICENSE.txt) and [notice](gradle/GRADLE-NOTICE.txt).

</details>

## Tip from the Reframe devs

Shift + right-click an overlay and set its **Overlay Origin** to **Minimap** or **Sidepanel**, whichever is closest. This keeps your overlays in position as you resize the game.

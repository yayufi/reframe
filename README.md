# <img src="icon.png" alt="" width="40" height="40"> Reframe

**Adds space for overlays outside the game frame.** Keep them in sight and out of the way.

Reframe preserves the gold-standard **765 × 503** proportions Old School RuneScape was designed around, making precise clicks, gear swaps and prayer flicks feel second nature.

<img src="docs/Native.webp" alt="Eldric the Ice King and an Ice elemental with Quest Helper on the left and a red thrall reminder on the right" width="760">

Special thanks to RuneLite community member **[RuneNexusGroup](https://www.youtube.com/@RuneNexusGroup/shorts)** for their help and guidance.

> **Tip from the Reframe devs**
>
> Shift + right-click an overlay and select **Overlay Origin → Minimap**.
>
> Repeat for each overlay you want to follow the game frame. RuneLite saves your layout per profile.
>
> To skip the green anchor boxes, release **Alt** before the mouse button, then set the origin.

[User guide](docs/usage.md) · [Large bank](#large-bank) · [Patch notes](CHANGELOG.md) · [Build and test](#development)

We'd like to thank everyone who has helped with testing and feedback so far.

## Modern mode now supported

<img src="docs/Modern.png" alt="Brutus in Resizable Modern on Sand, with cryptic clue solutions to the left of the game frame and boosts to the right" width="760">

<img src="docs/Modern-Clear-View.png" alt="Fighting a Crystalline Wolf in the Gauntlet with Clear View on Espresso. Chat and supplies float below the game, with the minimap and inventory on the right." width="760">

Enable **Clear View** to move the native UI outside the game.

## Flexible layouts

Leave your overlays floating or give them a panel of their own.

<img src="docs/Vertical-map.webp" alt="Reframe 1.0.1 on Black with a portrait map on the left, Quest Helper on the right and floating overlays below the game" width="760">

Turn on **Header** under **Overlay Panels** to add a stone strip across the top of the game and any side panels. Hold **Alt** and drag an overlay into place.

<img src="docs/Framed-layout.webp" alt="A stone header spans the game and both side panels in Lumbridge, with Quest Helper on the left and boosts on the right" width="760">

*The health and XP overlays shown above the game are from an earlier version of Reframe.*

## Large bank

The **Large bank** option automatically minimizes chat for fixed-style enjoyers.

<img src="docs/Large-bank.webp" alt="Large bank with chat minimized and extra rows visible" width="760">

## Plugin compatibility

Have feedback or want Reframe to support your plugin? Message `yayufi` on Discord or **Yayufi** in game.

## Development

<details>
<summary>Build and run locally</summary>

Use JDK 17 or 21. Clone the repository or extract the complete source ZIP before launching. The first run downloads Gradle and RuneLite dependencies. Reframe checks the game interface after updates. If the layout has to pause, a message appears in chat.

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

Reframe’s source code is licensed under the [BSD 2-Clause license](LICENSE).

> Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy. This content is not endorsed by or affiliated with Jagex.

<details>
<summary>Contributors and license notices</summary>

- The layout draws on [Fixed Resizable Hybrid](https://github.com/Lapask/fixed-resizable-hybrid/tree/f5cff9f1174d8d41a094a8d26d4c009eaee7af25) by Lapask ([notice](src/main/resources/META-INF/LICENSE-Fixed-Resizable-Hybrid.txt)) and [Letterbox](https://github.com/randall-hash/letterbox/tree/e257c644ab63cd3759efa5b6893ba08942d1cb65) by Randall Fiorentino ([notice](src/main/resources/META-INF/LICENSE-Letterbox.txt)).
- The wrapper is distributed under the [Gradle license](gradle/GRADLE-LICENSE.txt) and [notice](gradle/GRADLE-NOTICE.txt).

</details>

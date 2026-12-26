# <img src="icon.png" alt="" width="40" height="40"> Reframe

**The fixed mode look, with space for overlays outside the game frame.** Keep them in sight and out of the way.

Reframe preserves the gold-standard **765 × 503** proportions Old School RuneScape was designed around, so the game feels familiar and clicks feel precise.

**Do you play in Modern?** [Support for it is coming soon](#coming-soon-modern-resizable).

<img src="docs/Native.webp" alt="Resizable Classic on a dark background, with XP Globes above the game frame, Quest Helper to the left and fishing and woodcutting counters to the right" width="760">

Special thanks to RuneLite community member **[RuneNexusGroup](https://www.youtube.com/@RuneNexusGroup/shorts)** for their help and guidance.

> **Tip from the Reframe devs**
>
> Shift + right-click an overlay and select **Overlay Origin**. Choose whichever is closest to your overlay — **Minimap**, **Sidepanel** or **Chatbox**.
>
> This keeps your overlays in position as you resize the game. RuneLite saves your layout per profile.
>
> To skip the green anchor boxes, release **Alt** before the mouse button, then set the origin.

[User guide](docs/usage.md) · [Large bank](#large-bank) · [Patch notes](CHANGELOG.md) · [Build and test](#development)

We'd like to thank everyone who has helped with testing and feedback so far.

## Coming soon: Modern resizable

Our next big update brings Reframe to **Resizable Modern**. It's already built and stable, and made to keep working through game updates. We're aiming to release it before New Year's.

<img src="docs/Modern-Clear-View.png" alt="Preview of Reframe in Resizable Modern, with the chat, minimap and inventory outside the game view" width="760">

*A preview of the coming version. It isn't part of this release.*

## Set up the classic view

1. In Old School RuneScape, select **Resizable - Classic Layout**. Turn off **Transparent Chatbox** and **Transparent Side Panel** for the classic look.
2. If you moved the chatbox, inventory or minimap in RuneLite, hold **Alt** and **right-click** each one to restore its default position.
3. Choose a **Classic scale** in Reframe. **Auto** picks the largest preset that leaves room for the margins.
4. Hold **Alt** and drag a movable RuneLite overlay into a margin.

Under **General Settings → Background**, choose a solid color for the margins. The options are **Black**, **Espresso** (default), **Walnut** and **Sand**.

> **Prefer transparent chat?** Enable **click-through** in game so you can click the ground behind your messages.

## Large bank

The **Large bank** option automatically minimizes chat while banking.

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

Reframe’s source code is licensed under the [BSD 2-Clause license](LICENSE). Game artwork and third-party data have [separate terms](src/main/resources/META-INF/map-notices.md).

> Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy. This content is not endorsed by or affiliated with Jagex.

<details>
<summary>Contributors and license notices</summary>

- The layout draws on [Fixed Resizable Hybrid](https://github.com/Lapask/fixed-resizable-hybrid/tree/f5cff9f1174d8d41a094a8d26d4c009eaee7af25) by Lapask ([notice](src/main/resources/META-INF/LICENSE-Fixed-Resizable-Hybrid.txt)) and [Letterbox](https://github.com/randall-hash/letterbox/tree/e257c644ab63cd3759efa5b6893ba08942d1cb65) by Randall Fiorentino ([notice](src/main/resources/META-INF/LICENSE-Letterbox.txt)).
- The world map from earlier versions is turned off. Its unused code and data keep their [original credits and licenses](src/main/resources/META-INF/map-notices.md) until they are removed.
- The wrapper is distributed under the [Gradle license](gradle/GRADLE-LICENSE.txt) and [notice](gradle/GRADLE-NOTICE.txt).

</details>

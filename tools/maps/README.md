# Rebuilding the bundled map

Everything needed to build Reframe is in src. The developer tools in this directory are optional. They do not run when building or using the plugin.

- The [original code and overview pictures](https://github.com/KingKj52/world-map-plus/tree/76908ed45f5e619fd5f1dd44f00c7f0c69404cb6) come from KingKj52's World Map Plus. The renderer, map classes and tile cache are adapted to a local data source and Swing repaint cycle. See the [API notes](https://github.com/KingKj52/world-map-plus/blob/76908ed45f5e619fd5f1dd44f00c7f0c69404cb6/docs/COMPAT.md) and [upstream map hosting](https://github.com/KingKj52/world-map-plus/blob/76908ed45f5e619fd5f1dd44f00c7f0c69404cb6/docs/MAP-HOSTING.md).
- The 26 source ZIPs are from the [maps-3 release](https://github.com/KingKj52/world-map-plus-maps/releases/tag/maps-3). The map revision recorded in maps.json is 2026-08-12_a. Place just these ZIPs in a local folder called packs. Verify every size and SHA-256 against manifest.json before repacking. The manifest lists original names and hashes. Run the commands below at the project root with JDK 17 installed.
- Reframe stores identical PNGs once, indexes small repeating pixel patterns and compresses each remaining image independently. The format is data only. Compare the rebuilt JAR to every source image with VerifyMaps. A change to the release also requires reviewing the coordinates, landmarks, overview resources, attributions, package size, and rendering tests.

```sh
python3 tools/maps/check_packs.py packs
java -Xmx512m tools/maps/PackMaps.java packs src/main/resources/com/outerframe/atlas/terrain.dat
bash gradlew -PruneLiteVersion=1.13.10 clean build
java -Xmx512m -Djava.awt.headless=true -cp build/libs/reframe-0.6.36.jar tools/maps/VerifyMaps.java packs
```

For landmarks, run tools/build_landmarks.py with the upstream resources and decompressed map elements from the same cache revision (OpenRS2 snapshot 2807). See the first lines of that script. It derives only the marker index. The game key supplies additional names. The [Shortest Path message handler](https://github.com/Skretzo/shortest-path/blob/3db1ae8cfb91b4a4eea0dfa1eee48df3eb10b6f9/src/main/java/shortestpath/api/PluginMessageHandler.java) is a separate optional integration.

The source archive keeps the original picture set. For the 2026-08-12_a edition, `DungeonArtwork` applies ten manual ground-floor corrections when the game still reports the expected native locations. The table lists each world square, its packed artwork and its native chart destination. Connected squares move together. Recheck the table and both directions of the eight associated doors when updating the artwork. `LocalMapIndexTest` checks the original and corrected pictures independently.

Reframe uses the game's map definitions to decide which charts can be opened. Additional area names can still appear on the illustrated panels.

Quick Search uses the outside end of selected [supplementary entrances](entrances.md) in `extra-entrances.tsv` when the game maps the parent tile and floor. The inner destination supplies a name only. It never becomes a chart or a navigation link. Ordinary entrance links still come from the game’s map definitions and the landmark index.

Retain the [map notices](../../src/main/resources/META-INF/map-notices.md) and related upstream licenses. Game imagery belongs to Jagex Limited and originated with the Old School RuneScape Wiki. The source code license does not cover map imagery. This build is for non-commercial testing. Review rights to redistribute the data and imagery before a public release.

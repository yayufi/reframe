package com.outerframe.atlas;

import com.google.gson.Gson;
import com.outerframe.atlas.plus.map.MapCatalog;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.coords.WorldPoint;
import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class LocalMapIndexTest {
    private static int packed(int x, int y, int level) {
        return level << 28 | x << 14 | y;
    }

    private static byte[] bytes(ByteBuffer b) {
        return Arrays.copyOf(b.array(), b.position());
    }

    private static byte[] title(String text, int center) {
        return bytes(ByteBuffer.allocate(96).put((byte) 0)
            .put(text.getBytes(StandardCharsets.US_ASCII)).put((byte) 0).putInt(center));
    }

    private static byte[] tag(String text) {
        return bytes(ByteBuffer.allocate(96).put((byte) 3).put(text.getBytes(StandardCharsets.US_ASCII))
            .put((byte) 0).put((byte) 6).put((byte) 1).put((byte) 0));
    }

    private static byte[] square() {
        // One 64 x 64 region with four floors and a label. World y increases northwards.
        return bytes(ByteBuffer.allocate(64).putShort((short) 1)
            .put((byte) 0).put((byte) 0).put((byte) 4)
            .putShort((short) 50).putShort((short) 50)
            .putShort((short) 50).putShort((short) 50)
            .putShort((short) 0).putShort((short) 1)
            .putShort((short) 9).putInt(packed(3222, 3218, 0)).put((byte) 0));
    }

    private static byte[] cave() {
        // An 8 x 8 room from (3016, 9640, 2) is drawn at (2048, 5120, 0).
        return bytes(ByteBuffer.allocate(64).putShort((short) 0).putShort((short) 1)
            .put((byte) 1).put((byte) 2).put((byte) 1)
            .putShort((short) 47).putShort((short) 150).put((byte) 1).put((byte) 5)
            .putShort((short) 32).putShort((short) 80).put((byte) 0).put((byte) 0)
            .putShort((short) 2)
            .putShort((short) 11).putInt(packed(2051, 5121, 2)).put((byte) 0)
            .putShort((short) 14).putInt(packed(2052, 5122, 0)).put((byte) 1));
    }

    private static LocalMapIndex decode() {
        return LocalMapIndex.decode(
            Map.of(0, title("Surface", packed(3222, 3218, 0)), 3, title("Asgarnia Ice Cave", packed(3016, 9640, 2))),
            Map.of(0, square(), 3, cave()),
            Map.of(9, tag("Test<br>Town"), 11, tag("Cold chamber"),
                5, new byte[]{1, 5, (byte) 0xad, 0}, 14, new byte[]{1, 5, (byte) 0xff, 0}));
    }

    @After
    public void clear() {
        LocalMapIndex.deactivate();
    }

    @Test
    public void nativeFloorsAndMapBounds() {
        var index = decode();
        assertEquals(3, index.maps.sorted.size()); // two maps and the raw world fallback
        assertArrayEquals(new int[]{3263, 3263, 3}, index.source(0, 3263, 3263, 3));
        assertNull(index.source(0, 3264, 3263, 0));
        assertNull(index.source(0, 3222, 3218, -1));
        assertNull(index.source(0, 3222, 3218, 4));
        assertNull(index.source(0, -1, 3218, 0));
        assertArrayEquals(new int[]{3000, 4000, 1}, index.source(-1, 3000, 4000, 1));
        assertEquals(0, index.mapIdForZone(3222, 3218, 3));
        assertEquals(-1, index.mapIdForZone(3000, 4000, 1));
    }

    @Test
    public void theLabelThePlayerAndTheMouseAgreeOnAProjectedFloor() {
        var index = decode();
        index.activate();
        var point = new WorldPoint(3019, 9641, 2);
        var shown = new WorldPoint(2051, 5121, 0);
        var map = index.maps.find(point);
        assertEquals(3, map.id);
        assertEquals(2048, map.centerX);
        assertEquals(5120, map.centerY);
        assertEquals(shown, MapView.shownOn(map, point));
        assertEquals(point, WorldMapMoves.toWorld(3, shown));
        assertEquals(point, index.data.labels.get(1).point);
        assertArrayEquals(new int[]{3019, 9641, 2}, index.source(3, 2051, 5121, 0));
        assertNull(index.source(3, 2051, 5121, 1));
        assertNull(index.source(3, 2056, 5121, 0));
        assertEquals(-1, index.mapIdForZone(3019, 9641, 1));
        assertEquals(point, MapView.shownOn(index.maps.byId(-1), point));
        LocalMapIndex.deactivate();
        assertNull(WorldMapMoves.local);
    }

    @Test
    public void searchReadsMapAndLabelNamesWithoutAnySupplementalIndex() {
        var search = decode().data.search;
        assertEquals("Test Town", search.find("town test", 1, h -> true).get(0).label);
        assertEquals("Asgarnia Ice Cave", search.find("asgarnian ice dungeon", 1, h -> true).get(0).label);
        assertEquals("Cold chamber", search.find("chamb", 1, h -> true).get(0).label);
    }

    @Test
    public void laterSceneryBatchesExtendTheSearchOnlyOnce() {
        var index = decode();
        var link = index.data.icons.get(0);
        assertEquals(new WorldPoint(3020, 9642, 2), link.location);
        assertEquals(new WorldPoint(2052, 5122, 0), link.drawn);
        assertEquals(PoiType.MAP_LINK, link.poi.type);
        assertEquals(1535, index.spriteId(14));
        var point = new WorldPoint(3221, 3217, 0);
        var bank = index.addIcon(point, 5, "null");
        assertEquals("Bank", bank.kind);
        assertEquals(Layer.SERVICES, bank.group);
        assertNull(index.addIcon(point, 5, "other"));
        assertNull(index.addIcon(point, 4000, "not available"));
        assertEquals(2, index.data.icons.size());
        assertEquals(2, index.data.gameIcons.size());
        var hits = index.data.search.find("test bank", 10, h -> true);
        assertEquals(1, hits.size());
        assertEquals(point, hits.get(0).point);
    }

    private static byte[] icon(int category, int sprite) {
        return bytes(ByteBuffer.allocate(7)
            .put((byte) 19).putShort((short) category)
            .put((byte) 1).putShort((short) sprite).put((byte) 0));
    }

    @Test
    public void nativeKeyLabelsUnnamedObjectsByCategoryAndPreservesSpecificNames() {
        Client client = mock(Client.class);
        EnumComposition key = mock(EnumComposition.class);
        when(client.getEnum(1713)).thenReturn(key);
        int[] categories = {1250, 1459, 2392, 2505};
        String[] labels = {"Lumbridge Guide", "Death's Office", "Shipwright", "Agility shortcut (One way)"};
        when(key.getKeys()).thenReturn(categories);
        when(key.getStringVals()).thenReturn(labels);
        var snapshot = LocalMapIndex.keyNames(client);
        Arrays.fill(categories, -1);
        Arrays.fill(labels, null);
        var index = LocalMapIndex.decode(Map.of(0, title("Surface", packed(3222, 3218, 0))),
            Map.of(0, square()), Map.of(9, tag("Town"), 274, icon(1250, 1536), 652, icon(1459, 2216),
                1054, icon(2392, 7284), 165, icon(2505, 7287)), snapshot);
        var point = new WorldPoint(3221, 3218, 0);
        assertEquals("Lumbridge Guide", index.addIcon(point, 274, "null").poi.name);
        var office = index.addIcon(point, 652, null);
        assertEquals("Death's Office", office.poi.name);
        assertEquals(Layer.SERVICES, office.group);
        var shop = index.addIcon(point, 1054, "Shipwright Sornik");
        assertEquals("Shipwright", shop.toggle);
        assertEquals("Shipwright Sornik", shop.poi.name);
        assertEquals(Layer.SAILING, shop.group);
        var shortcut = index.addIcon(point, 165, " ");
        assertEquals("Agility shortcut (One way)", shortcut.poi.name);
        assertEquals(Layer.SKILLING, shortcut.group);
        assertEquals(point, index.data.search.find("guide town", 1, h -> true).get(0).point);
        verify(client).getEnum(1713);
        verifyNoMoreInteractions(client);
    }

    @Test
    public void unavailableNativeKeyAndIncompleteEnumRowsDoNotBreakDecoding() {
        Client client = mock(Client.class);
        assertTrue(LocalMapIndex.keyNames(client).isEmpty());
        EnumComposition key = mock(EnumComposition.class);
        when(client.getEnum(1713)).thenReturn(key);
        assertTrue(LocalMapIndex.keyNames(client).isEmpty());
        when(key.getKeys()).thenReturn(new int[]{1250, 1062, 1049, 1050, 1263});
        when(key.getStringVals()).thenReturn(new String[]{"Lumbridge Guide", null, "null", " "});
        assertEquals(Map.of(1250, "Lumbridge Guide"), LocalMapIndex.keyNames(client));
        var index = LocalMapIndex.decode(Map.of(0, title("Surface", 0)), Map.of(0, square()),
            Map.of(9, tag("Town"), 13, icon(1062, 1534), 5, icon(1055, 1453)), Map.of(1062, "Dungeon"));
        var point = new WorldPoint(3221, 3218, 0);
        assertEquals("Map link", index.addIcon(point, 13, null).kind);
        assertEquals("Bank", index.addIcon(point, 5, null).kind);
    }

    /** A single native square with no labels or composite icons. */
    private static byte[] region(int x, int y) {
        return bytes(ByteBuffer.allocate(32).putShort((short) 1)
            .put((byte) 0).put((byte) 0).put((byte) 4)
            .putShort((short) (x >> 6)).putShort((short) (y >> 6))
            .putShort((short) (x >> 6)).putShort((short) (y >> 6))
            .putShort((short) 0).putShort((short) 0));
    }

    @Test
    public void chartIconsAreReadyBeforeSceneryAndDuplicateQuestElementsAreIgnored() {
        var catalog = MapCatalog.load(new Gson());
        var index = LocalMapIndex.decode(Map.of(0, title("Gielinor Surface", packed(3222, 3218, 0))),
            Map.of(0, region(3222, 3218)), Map.of(178, icon(1056, 1454), 239, icon(1056, 1454),
                274, icon(1250, 1536), 3, icon(1053, 1451)), Map.of(), catalog);
        var cook = new WorldPoint(3210, 3215, 0);
        var start = index.data.icons.stream().filter(i -> cook.equals(i.location)).findFirst().orElseThrow();
        assertEquals("Cook's Assistant", start.poi.name);
        assertEquals(PoiType.QUEST_START, start.poi.type);
        assertEquals("Quest start", start.toggle);
        assertEquals(1454, index.spriteId(start.element));
        assertNull(index.addIcon(cook, 239, "null"));
        assertEquals(cook, index.data.search.find("cook's assistant", 1, h -> true).get(0).point);
        assertNull(index.addIcon(new WorldPoint(3239, 3220, 0), 274, null));
        var axes = index.data.icons.stream().filter(i -> i.location.equals(new WorldPoint(3232, 3203, 0)))
            .findFirst().orElseThrow();
        assertEquals("Bob's Brilliant Axes.", axes.poi.name);
        assertEquals("Axe shop", axes.toggle);
        assertEquals(Layer.SHOPS, axes.group);
        assertEquals(244, catalog.getMaps().size());
        assertEquals(194, index.maps.sorted.size()); // 192 extras, one native and the raw map
        for (var info : catalog.getMaps()) {
            if (info.isStandard()) continue;
            var map = index.maps.byId(info.getId());
            assertEquals(info.getName(), map.name);
            assertTrue(map.name, index.maps.draws(map, map.centerX, map.centerY));
            for (int x = map.minX; x < map.maxX; x += 64) {
                for (int y = map.minY; y < map.maxY; y += 64) {
                    assertEquals(map.name, info.contains(x, y), index.maps.draws(map, x, y));
                }
            }
        }
        var gotr = index.maps.find(new WorldPoint(3616, 9504, 0));
        assertEquals("Guardians of the Rift", gotr.name);
        assertArrayEquals(new int[]{3616, 9504, 0}, index.source(gotr.id, 3616, 9504, 0));
        assertEquals("Guardians of the Rift", index.data.search.find("guardians rift", 1, h -> true).get(0).label);
    }

    @Test
    public void linkedUndergroundChambersShowTheDestinationInsteadOfTheOrigin() {
        var index = LocalMapIndex.decode(Map.of(0, title("Gielinor Surface", packed(2856, 3168, 0)),
                46, title("Ardent Ocean Underground", packed(2856, 9569, 0)),
                23, title("Mor Ul Rek", packed(2480, 5176, 0))),
            Map.of(0, region(2856, 3168), 46, region(2856, 9569), 23, region(2480, 5176)),
            Map.of(13, icon(1062, 1534), 14, icon(1063, 1535)), Map.of(), MapCatalog.load(new Gson()));
        var entrance = index.data.icons.stream().filter(i -> i.drawn.equals(new WorldPoint(2856, 3168, 0)))
            .findFirst().orElseThrow();
        assertEquals("Karamja Dungeon", entrance.poi.name);
        var first = MapView.mapBelow(entrance.poi);
        assertEquals(46, first.map.id);
        assertEquals(new WorldPoint(2856, 9569, 0), first.point);
        var passage = index.data.icons.stream().filter(i -> i.drawn.equals(new WorldPoint(2863, 9572, 0)))
            .findFirst().orElseThrow();
        assertEquals("Mor Ul Rek", passage.poi.name);
        var second = MapView.mapBelow(passage.poi);
        assertEquals(23, second.map.id);
        assertEquals(new WorldPoint(2480, 5176, 0), second.point);
    }

    /** Exercise the real catalogue and both real doorway tables through the production decoder.
     * Only the native header and an identity square per chart are synthetic. The bundled chart
     * masks provide the remaining projected points, as they do for out-of-cache rooms. */
    private static LocalMapIndex chartIndex() {
        var catalog = MapCatalog.load(new Gson());
        var details = new HashMap<Integer, byte[]>();
        var projections = new HashMap<Integer, byte[]>();
        for (var chart : catalog.getMaps()) {
            if (!chart.isStandard()) continue;
            int x = chart.getCenterX(), y = chart.getCenterY();
            details.put(chart.getId(), title(chart.getName(), packed(x, y, 0)));
            projections.put(chart.getId(), region(x, y));
        }
        return LocalMapIndex.decode(details, projections, Map.of(12, icon(1062, 1460),
            13, icon(1062, 1534), 14, icon(1063, 1535)), Map.of(), catalog);
    }

    @Test
    public void allChartedParentsReachSurfaceWithoutLoopsOrExitReversals() throws Exception {
        var index = chartIndex();
        var maps = index.maps;
        var graph = maps.entrances;
        assertEquals(244, index.catalog.getMaps().size());
        assertEquals(411, index.data.icons.stream().filter(i -> !i.poi.links.isEmpty()).count());
        int linked = 0, unlinked = 0;
        for (var chart : index.catalog.getMaps()) {
            BaseMap current = maps.byId(chart.getId());
            if (current.id == BaseMap.SURFACE) continue;
            var door = graph.nearest(current, current.centerX, current.centerY, 0);
            if (door == null) {
                unlinked++;
                continue;
            }
            linked++;
            var visited = new HashSet<Integer>();
            while (current.id != BaseMap.SURFACE) {
                assertTrue("Cycle at " + current.name, visited.add(current.id));
                assertNotNull("Dead end at " + current.name, door);
                assertSame(current, door.inside);
                var spot = door.entrance;
                current = door.outside;
                door = graph.nearest(current, spot.getX() + .5, spot.getY() + .5, spot.getPlane());
            }
            assertNull(door);
        }
        assertEquals(108, linked);
        assertEquals(135, unlinked);
        // LMS Desert Island only has an outbound exit in the chart. It isn't an entrance.
        assertNull(graph.nearest(maps.byId(36), 3457.5, 5885.5, 0));
        assertNull(graph.nearest(maps.byId(BaseMap.FULL), 0, 0, 0));
        int[] supplemental = {0};
        RouteFiles.rows(LocalMapIndex.class.getResourceAsStream("data/extra-entrances.tsv"), -1, fields -> {
            assertEquals(8, fields.length);
            int[] row = Arrays.stream(fields).mapToInt(Integer::parseInt).toArray();
            for (int i = 0; i <= 4; i += 4) {
                assertTrue(index.catalog.byId(row[i]).contains(row[i + 1], row[i + 2]));
                assertTrue(row[i + 3] >= 0 && row[i + 3] <= 3);
            }
            assertNotNull(graph.nearest(maps.byId(row[4]), row[5] + .5, row[6] + .5, row[7]));
            supplemental[0]++;
        });
        assertEquals(76, supplemental[0]);
    }

    private static void parent(BaseMaps maps, int map, int x, int y, int outside, int ex, int ey) {
        var door = maps.entrances.nearest(maps.byId(map), x + .5, y + .5, 0);
        assertNotNull(maps.byId(map).name, door);
        assertEquals(outside, door.outside.id);
        assertEquals(new WorldPoint(ex, ey, 0), door.entrance);
    }

    @Test
    public void nearestEntranceDependsOnTheWingAndRespectsIntermediateLevels() {
        var maps = chartIndex().maps;
        // Mor Ul Rek's outbound exit leads directly to surface. Inbound goes via Karamja.
        parent(maps, 23, 2480, 5176, 46, 2863, 9572);
        parent(maps, 46, 2863, 9572, 0, 2856, 3168);
        parent(maps, 46, 2805, 9590, 0, 2809, 3194);
        // Asgarnia Ice Cave, Port Sarim Rat Pits and Melzar's Maze share one map.
        parent(maps, 3, 3008, 9550, 0, 3007, 3150);
        parent(maps, 3, 3026, 9651, 0, 3018, 3232);
        parent(maps, 3, 2924, 9650, 0, 2924, 3250);
        // Reciprocal inner links must not bounce between Neypotzli and Cam Torum.
        parent(maps, 45, 1440, 9549, 44, 1440, 9602);
        parent(maps, 44, 1440, 9602, 0, 1436, 3131);
        parent(maps, 45, 1389, 9702, 0, 1325, 3364);
        // Supplemental points have already been projected and must not receive a sprite offset.
        parent(maps, 11016, 2358, 5215, 11015, 2147, 5284);
        parent(maps, 11015, 2147, 5284, 11014, 2026, 5219);
        parent(maps, 11014, 2026, 5219, 18, 1902, 5223);
        parent(maps, 18, 1902, 5223, 0, 3081, 3420);
        parent(maps, 11006, 3728, 5692, 6, 3060, 9766);
    }

    @Test
    public void truncatedOrMissingFilesCannotPublishAPartialMap() {
        var areas = Map.of(9, tag("Town"));
        var details = Map.of(0, title("Surface", 0));
        assertThrows(IllegalArgumentException.class, () -> LocalMapIndex.decode(details, Map.of(), areas));
        assertThrows(IllegalArgumentException.class, () -> LocalMapIndex.decode(details, Map.of(0, new byte[]{0, 1}), areas));
        assertThrows(IllegalArgumentException.class, () -> LocalMapIndex.decode(details, Map.of(0, square()), Map.of(9, new byte[]{3})));
        assertNull(WorldMapMoves.local);
    }
}

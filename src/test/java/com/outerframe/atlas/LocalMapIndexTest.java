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
        assertEquals(2, index.maps.sorted.size());
        assertNull(index.maps.byId(BaseMap.FULL));
        assertArrayEquals(new int[]{3263, 3263, 3}, index.source(0, 3263, 3263, 3));
        assertNull(index.source(0, 3264, 3263, 0));
        assertNull(index.source(0, 3222, 3218, -1));
        assertNull(index.source(0, 3222, 3218, 4));
        assertNull(index.source(0, -1, 3218, 0));
        assertNull(index.source(-1, 3000, 4000, 1));
        assertNull(index.maps.find(3000, 4000));
        assertNull(index.maps.find(new WorldPoint(3000, 4000, 1)));
        assertNull(index.addIcon(new WorldPoint(3000, 4000, 1), 5, "Uncharted"));
        assertTrue(index.data.search.find("full map", 5, h -> true).isEmpty());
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
        assertNull(index.maps.find(new WorldPoint(3019, 9641, 1)));
        assertNull(MapContext.resolve(index.maps, point, null));
        assertNotNull(MapContext.resolve(index.maps, new WorldPoint(3019, 9641, 1), null));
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
        assertEquals(1, index.maps.sorted.size());
        for (var info : catalog.getMaps()) {
            if (!info.isStandard()) assertNull(index.maps.byId(info.getId()));
        }
        WorldPoint rift = new WorldPoint(3616, 9504, 0);
        assertNull(index.maps.find(rift));
        assertEquals("Guardians of the Rift", MapContext.resolve(index.maps, rift, null).name);
        assertTrue(index.data.search.find("guardians rift", 10, h -> h.type == SearchIndex.Type.MAP).isEmpty());
    }

    @Test
    public void officialCoverageHasPriorityOverMatchingPrivateLabels() {
        var index = LocalMapIndex.decode(Map.of(0, title("Gielinor Surface", packed(3616, 9504, 0))),
            Map.of(0, region(3616, 9504)), Map.of(9, tag("Town")), Map.of(), MapCatalog.load(new Gson()));
        var point = new WorldPoint(3616, 9504, 0);
        assertEquals("Guardians of the Rift", index.areaName(point).getName());
        assertSame(index.maps.surface(), index.maps.find(point));
        assertNull(MapContext.resolve(index.maps, point, null));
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

    /** Exercise the real catalogue and the official map links through the production decoder.
     * Only the native header and an identity square per chart are synthetic. The bundled chart
     * masks provide the remaining projected points, as they do for out-of-cache rooms. */
    static LocalMapIndex chartIndex() {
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
        assertEquals(52, maps.sorted.size());
        assertEquals(400, index.data.icons.stream().filter(i -> !i.poi.links.isEmpty()).count());
        assertTrue(index.data.gameIcons.stream().allMatch(icon -> icon.map.id >= 0 && icon.map.id < 10000
            && (icon.target == null || maps.byId(icon.target.id) == icon.target)));
        assertEquals(52, index.data.search.hits.stream().filter(h -> h.type == SearchIndex.Type.MAP).count());
        int linked = 0, unlinked = 0;
        for (var chart : index.catalog.getMaps()) {
            if (!chart.isStandard()) {
                assertNull(maps.byId(chart.getId()));
                continue;
            }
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
        assertEquals(41, linked);
        assertEquals(10, unlinked);
        // LMS Desert Island only has an outbound exit in the chart. It isn't an entrance.
        assertNull(graph.nearest(maps.byId(36), 3457.5, 5885.5, 0));
        assertNull(maps.byId(BaseMap.FULL));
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
        parent(maps, 34, 3224, 12505, 29, 3228, 6116);
        assertNull(maps.byId(11006));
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

    private static byte[] squares(int[]... rows) {
        var b = ByteBuffer.allocate(6 + rows.length * 11).putShort((short) rows.length);
        for (var row : rows) {
            b.put((byte) 0).put((byte) 0).put((byte) 4);
            for (int coord : row) b.putShort((short) coord);
        }
        return b.putShort((short) 0).putShort((short) 0).array();
    }

    /** Only the native sections of interest, using the real bundled landmarks and artwork. */
    static LocalMapIndex dungeons(MapCatalog pack, int tombsY) {
        var details = new HashMap<Integer, byte[]>();
        var charts = Map.of(
            0, squares(new int[]{52,42,52,42}, new int[]{20,52,20,52}, new int[]{41,37,41,37},
                new int[]{34,36,34,36}, new int[]{30,48,30,48}, new int[]{36,45,36,45}, new int[]{33,46,33,46}),
            31, squares(new int[]{31,140,31,140}),
            42, squares(new int[]{52,142,52,tombsY}),
            43, squares(new int[]{19,152,20,151}, new int[]{20,152,21,151}, new int[]{20,153,21,152}),
            45, squares(new int[]{21,151,21,151}),
            47, squares(new int[]{41,138,42,137}, new int[]{42,138,43,137}),
            48, squares(new int[]{34,136,34,140}, new int[]{30,147,33,145}, new int[]{33,145,35,144}),
            50, squares(new int[]{30,148,31,151}));
        for (int id : charts.keySet()) {
            var c = pack.byId(id);
            details.put(id, title(c.getName(), packed(c.getCenterX(), c.getCenterY(), 0)));
        }
        return LocalMapIndex.decode(details, charts, Map.of(13, icon(1062, 1534), 14, icon(1063, 1535),
            5, icon(1055, 1453), 7, icon(1716, 1533), 8, icon(1062, 1460)), Map.of(), pack);
    }

    @Test public void quickSearchUsesOfficialEntrancesAndDoesNotAddPrivateMaps() {
        var catalog = MapCatalog.load(new Gson());
        var index = LocalMapIndex.decode(
            Map.of(0, title("Gielinor Surface", packed(1233, 3573, 0)),
                6, title("Dwarven Mines", packed(3761, 5666, 0)),
                34, title("Prifddinas Underground", packed(3032, 6129, 0))),
            Map.of(0, squares(new int[]{19,55,19,55}, new int[]{57,50,57,50}, new int[]{39,54,39,54}),
                6, squares(new int[]{58,88,48,151}),
                34, squares(new int[]{47,95,50,195})),
            Map.of(1, icon(1062, 1460), 2, icon(1087, 1486), 3, icon(1055, 1453)), Map.of(), catalog);
        var picker = index.maps.quickSearch.entries;
        var cox = picker.get("Chambers of Xeric");
        assertSame(index.maps.surface(), cox.map);
        assertEquals(new WorldPoint(1233, 3573, 0), cox.position);
        assertTrue(cox.highlightIcon);
        assertEquals(new WorldPoint(3677, 3219, 0), picker.get("Theatre of Blood").position);
        assertEquals(new WorldPoint(2511, 3463, 0), picker.get("Waterfall Dungeon").position);
        assertEquals(new WorldPoint(3121, 9698, 0), picker.get("Motherlode Mine").position);
        var lobby = picker.get("The Gauntlet");
        assertSame(index.maps.byId(34), lobby.map);
        assertEquals(new WorldPoint(3224, 12505, 0), lobby.position);
        assertEquals(lobby.position, picker.get("The Corrupted Gauntlet").position);
        assertFalse(picker.containsKey("Full Map"));
        assertFalse(picker.containsKey("Tombs of Amascut")); // neither lobby nor pyramid in these sections
        assertEquals(3, index.maps.sorted.size());
        assertNull(index.maps.byId(11001));
        assertNull(index.maps.find(new WorldPoint(3279, 5238, 0)));
        for (var target : picker.values()) {
            assertSame(index.maps.byId(target.map.id), target.map);
            if (target.position == null) continue;
            var at = target.position;
            assertNotNull(index.source(target.map.id, at.getX(), at.getY(), at.getPlane()));
        }
    }

    @Test public void missingInteriorUsesMappedEntranceOnly() {
        var index = LocalMapIndex.decode(
            Map.of(0, title("Gielinor Surface", packed(3358, 2711, 1))),
            Map.of(0, region(3358, 2711)), Map.of(13, icon(1062, 1534)),
            Map.of(), MapCatalog.load(new Gson()));
        var tombs = index.maps.quickSearch.entries.get("Tombs of Amascut");
        assertSame(index.maps.surface(), tombs.map);
        assertEquals(new WorldPoint(3358, 2711, 1), tombs.position);
        assertTrue(tombs.highlightIcon);
        assertFalse(index.maps.quickSearch.entries.containsKey("Chambers of Xeric"));
    }

    @Test public void movedPicturesUseOriginalSourcesAndDoNotLeaveDuplicates() throws Exception {
        var catalog = MapCatalog.load(new Gson());
        var index = dungeons(catalog, 144);
        var raw = PackedMapTiles.open();
        var adjusted = index.artwork.images(raw);
        int[][] pairs = {
            {42,52,142, 42,52,144}, {43,20,152, 43,20,151}, {43,21,152, 43,21,151},
            {43,21,153, 43,21,152}, {47,42,138, 47,42,137}, {47,43,138, 47,43,137},
            {48,34,136, 48,34,140}, {50,30,148, 50,31,151}, {31,28,142, 48,35,144},
            {31,26,143, 48,33,145}
        };
        for (int[] p : pairs) {
            var source = raw.load(p[0], p[1], p[2]);
            var target = adjusted.load(p[3], p[4], p[5]);
            assertArrayEquals(source.getRGB(0, 0, 256, 256, null, 0, 256),
                target.getRGB(0, 0, 256, 256, null, 0, 256));
            assertTrue(index.catalog.byId(p[3]).contains(p[4] * 64 + 63, p[5] * 64 + 63));
            if (p[0] == 43 && p[1] == 21 && p[2] == 152) continue; // Reused by the next square.
            assertFalse(adjusted.contains(p[0], p[1], p[2]));
            assertFalse(index.catalog.byId(p[0]).contains(p[1] * 64, p[2] * 64));
        }
        assertTrue(catalog.byId(42).contains(3361, 9122));
        assertTrue(adjusted.contains(45, 21, 151));
    }

    @Test public void correctedEntrancesAndReturnLinksUseTheSameNativeDoor() {
        var index = dungeons(MapCatalog.load(new Gson()), 144);
        index.activate();
        int[][] doors = {
            {3358,2711,1, 42,3359,9257}, {1325,3364,0, 43,1389,9702},
            {1296,3374,0, 43,1360,9704}, {2637,2416,0, 47,2748,8812},
            {2220,2331,0, 48,2219,8986}, {1967,3095,0, 50,1997,9712},
            {2309,2919,0, 48,2297,9244}, {2131,2994,0, 48,2133,9323}
        };
        for (var d : doors) {
            var outside = new WorldPoint(d[0], d[1], d[2]);
            var inside = new WorldPoint(d[4], d[5], 0);
            var map = index.maps.byId(d[3]);
            var door = index.maps.entrances.nearest(map, d[4] + .5, d[5] + .5, 0);
            assertNotNull(door);
            assertEquals(outside, door.entrance);
            assertEquals(inside, door.landing);
            var in = MapView.mapBelow(door.icon);
            assertSame(map, in.map);
            assertEquals(inside, MapView.shownOn(map, in.point));
            assertEquals(in.point, WorldMapMoves.toWorld(map.id, inside));
            var back = index.data.icons.stream().filter(i -> i.map == map && i.drawn.equals(inside))
                .findFirst().orElseThrow();
            assertEquals(in.point, back.location);
            var out = MapView.mapBelow(back.poi);
            assertSame(index.maps.surface(), out.map);
            assertEquals(outside, out.point);
        }
        var player = new WorldPoint(3361, 9122, 0);
        assertEquals(new WorldPoint(3361, 9250, 0), MapView.shownOn(index.maps.find(player), player));
        assertNull(MapContext.resolve(index.maps, player, null));
        assertEquals(4, index.data.icons.stream().filter(i -> i.map.id == 42 && i.drawn.getY() < 9400).count());
        var bank = new WorldPoint(3353, 9119, 0);
        assertTrue(index.data.icons.stream().anyMatch(i -> bank.equals(i.location)
            && new WorldPoint(3353, 9247, 0).equals(i.drawn)));
        assertTrue(index.data.search.find("bank tombs", 10, h -> true).stream().anyMatch(h -> bank.equals(h.point)));
    }

    @Test public void aDifferentPackOrLayoutNeverInheritsTheLobbyOffset() {
        var original = MapCatalog.load(new Gson());
        var other = new MapCatalog("other", original.getMaps());
        assertSame(other, dungeons(other, 144).catalog);
        var changed = dungeons(original, 142);
        assertSame(original.byId(42), changed.catalog.byId(42));
        assertNull(changed.artwork.entrance(new WorldPoint(3358, 2711, 1)));
        assertFalse(changed.catalog.byId(48).contains(2219, 8730));
    }
}

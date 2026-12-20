package com.outerframe.atlas;

import com.outerframe.atlas.WorldMapMoves.Move;
import com.outerframe.atlas.plus.map.MapCatalog;
import com.outerframe.atlas.plus.map.MapInfo;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.util.*;
import net.runelite.api.Client;
import net.runelite.api.coords.WorldPoint;

import static com.outerframe.atlas.BaseMap.FULL;
import static com.outerframe.atlas.BaseMap.SURFACE;

/**
 * A local atlas made from copies of JS5 files, with no client calls during decoding or painting.
 * In OSRS 238+ the composite map describes a projection of ordinary game terrain. Underground
 * squares can be moved, split into 8x8 chunks, or start on a higher floor. Index both coordinate
 * systems once so player tracking, searches, clicks and paints use exactly the same projection.
 */
final class LocalMapIndex {
    private static final Charset CP1252 = Charset.forName("windows-1252");
    private static final int LIMIT = 1 << 14;
    // The world-map key is a category -> name enum, independent of the map element and sprite IDs.
    private static final int WORLD_MAP_KEY = 1713;
    private final Map<Integer, String> names;
    private final Map<Integer, Area> areas = new HashMap<>();
    private final Map<Integer, Move[]> display = new HashMap<>();
    private final Map<Integer, Move[]> world = new HashMap<>();
    private final Set<Long> seen = new HashSet<>();
    private final Map<Integer, List<MapData.Place>> towns = new HashMap<>();
    final BaseMaps maps;
    final MapCatalog catalog;
    final MapData data = new MapData(List.of(), Set.of(), new ArrayList<>(), new ArrayList<>(),
        new ArrayList<>(), new KindIndex(List.of()), new SearchIndex(new ArrayList<>()));

    /** Copy the native key once on the client thread. Never retain the client's enum arrays. */
    static Map<Integer, String> keyNames(Client client) {
        var key = client.getEnum(WORLD_MAP_KEY);
        if (key == null) return Map.of();
        int[] categories = key.getKeys();
        String[] names = key.getStringVals();
        if (categories == null || names == null) return Map.of();
        int length = Math.min(categories.length, names.length);
        var copy = new HashMap<Integer, String>(length * 2);
        for (int i = 0; i < length; i++) {
            if (hasName(names[i])) copy.put(categories[i], names[i]);
        }
        return copy;
    }

    private static boolean hasName(String name) {
        return name != null && !name.isBlank() && !"null".equalsIgnoreCase(name);
    }

    /** Called off-thread with snapshots of archives 19:0, 19:1 and 2:35, respectively. */
    static LocalMapIndex decode(Map<Integer, byte[]> details, Map<Integer, byte[]> composites,
                                Map<Integer, byte[]> areas) {
        return decode(details, composites, areas, Map.of());
    }

    static LocalMapIndex decode(Map<Integer, byte[]> details, Map<Integer, byte[]> composites,
                                Map<Integer, byte[]> areas, Map<Integer, String> names) {
        return decode(details, composites, areas, names, new MapCatalog("", List.of()));
    }

    static LocalMapIndex decode(Map<Integer, byte[]> details, Map<Integer, byte[]> composites,
                                Map<Integer, byte[]> areas, Map<Integer, String> names, MapCatalog catalog) {
        if (!details.containsKey(SURFACE) || !details.keySet().equals(composites.keySet()) || areas.isEmpty()) {
            throw new IllegalArgumentException("Incomplete game map files");
        }
        try {
            return new LocalMapIndex(details, composites, areas, names, catalog);
        } catch (BufferUnderflowException | IndexOutOfBoundsException malformed) {
            throw new IllegalArgumentException("Malformed game map file", malformed);
        }
    }

    private LocalMapIndex(Map<Integer, byte[]> details, Map<Integer, byte[]> composites,
                          Map<Integer, byte[]> definitions, Map<Integer, String> names, MapCatalog catalog) {
        this.names = Map.copyOf(names);
        this.catalog = catalog;
        definitions.forEach((id, bytes) -> areas.put(id, new Area(buffer(bytes))));
        var entries = new ArrayList<BaseMap>();
        var markers = new HashMap<Integer, ByteBuffer>();
        for (int id : new TreeSet<>(details.keySet())) {
            if (id < 0 || id > 0xffff) throw new IllegalArgumentException("Unknown map id");
            ByteBuffer header = buffer(details.get(id));
            string(header); // Internal name
            String name = string(header);
            int origin = header.getInt();
            ByteBuffer in = buffer(composites.get(id));
            int minX = LIMIT, minY = LIMIT, maxX = 0, maxY = 0;
            // Map squares first, then the more specific chunk placement records.
            for (int type = 0; type <= 1; type++) {
                int count = u16(in);
                for (int j = 0; j < count; j++) {
                    Move move = readMove(id, type, in);
                    register(move);
                    minX = Math.min(minX, move.x & ~63);
                    minY = Math.min(minY, move.y & ~63);
                    maxX = Math.max(maxX, (move.x & ~63) + 64);
                    maxY = Math.max(maxY, (move.y & ~63) + 64);
                }
            }
            if (name.isBlank() || minX >= maxX || minY >= maxY) {
                throw new IllegalArgumentException("Empty game map " + id);
            }
            var at = WorldPoint.fromCoord(origin);
            Move part = gameMove(at.getX(), at.getY(), at.getPlane());
            if (part != null && part.map == id) at = WorldMapMoves.drawnBy(part, at);
            int centerX = at.getX(), centerY = at.getY();
            if (centerX < minX || centerX >= maxX || centerY < minY || centerY >= maxY) {
                centerX = (minX + maxX) / 2;
                centerY = (minY + maxY) / 2;
            }
            MapInfo packed = catalog.byId(id);
            if (packed != null && packed.getName().equals(name)) {
                // A packed map can show an underground room at an older position.
                minX = Math.min(minX, packed.getMinX());
                minY = Math.min(minY, packed.getMinY());
                maxX = Math.max(maxX, packed.getMaxX());
                maxY = Math.max(maxY, packed.getMaxY());
                if (!packed.contains(centerX, centerY) && packed.contains(packed.getCenterX(), packed.getCenterY())) {
                    centerX = packed.getCenterX();
                    centerY = packed.getCenterY();
                }
            }
            entries.add(new BaseMap(id, name, minX, minY, maxX, maxY, centerX, centerY, id));
            markers.put(id, in);
        }
        // Only combine matching catalogues. A different map numbering scheme must never put
        // someone in the wrong dungeon. The game remains usable on its own without the table.
        boolean matching = catalog.byId(SURFACE) != null &&
            entries.stream().anyMatch(m -> m.id == SURFACE && m.name.equals(catalog.byId(SURFACE).getName()));
        if (matching) addExtraMaps(entries);
        // Regions with no named map (for example an instance) remain accessible in world coordinates.
        int west = LIMIT, east = 0, south = LIMIT, north = 0;
        for (int region : world.keySet()) {
            int x = (region >>> 8) * 64, y = (region & 255) * 64;
            west = Math.min(west, x);
            east = Math.max(east, x + 64);
            south = Math.min(south, y);
            north = Math.max(north, y + 64);
        }
        entries.add(new BaseMap(FULL, "Full Map", west, south, east, north,
            (west + east) / 2, (south + north) / 2, FULL));
        maps = new BaseMaps(entries);
        maps.local = this;
        maps.version = "local";
        var links = new ArrayList<Runnable>();
        for (var map : entries) {
            // The native name differs from the wording in some clues.
            String words = map.name.equals("Asgarnia Ice Cave") ? map.name + " Asgarnian Ice Dungeon" : map.name;
            data.search.hits.add(new SearchIndex.Hit(SearchIndex.Type.MAP, map.name, words, null, map, null, null));
            if (markers.containsKey(map.id)) readMarkers(map, markers.get(map.id), links);
        }
        // Placement and settlement names must be complete before the landmarks are indexed.
        // Named links take precedence over the same unnamed game markers at identical positions.
        if (matching) {
            addLandmarks();
            addExtraEntrances();
            maps.entrances.finish();
        }
        links.forEach(Runnable::run);
    }

    private void addExtraMaps(List<BaseMap> entries) {
        var extras = new ArrayList<MapInfo>();
        for (MapInfo info : catalog.getMaps()) {
            if (!info.isStandard() && valid(info.getMinX(), info.getMinY())
                    && valid(info.getMaxX() - 1, info.getMaxY() - 1)) extras.add(info);
        }
        // Prefer native moves, then the most specific fallback when multiple extra maps overlap.
        extras.sort(Comparator.comparingLong(MapInfo::area));
        for (MapInfo info : extras) {
            int id = info.getId();
            int cx = info.getCenterX(), cy = info.getCenterY();
            int nearest = info.contains(cx, cy) ? 0 : Integer.MAX_VALUE;
            for (int x = info.getMinX(); x < info.getMaxX(); x += 64) {
                for (int y = info.getMinY(); y < info.getMaxY(); y += 64) {
                    if (!info.contains(x, y)) continue; // some maps have holes inside the bounds
                    // Temple of Ikov's catalogue centre falls into such a hole.
                    int distance = Math.abs(x + 32 - info.getCenterX()) + Math.abs(y + 32 - info.getCenterY());
                    if (distance < nearest) {
                        cx = x + 32;
                        cy = y + 32;
                        nearest = distance;
                    }
                    Move move = new Move();
                    move.map = id;
                    move.x = x;
                    move.y = y;
                    move.width = move.height = 64;
                    move.planes = 4;
                    register(move);
                }
            }
            entries.add(new BaseMap(id, info.getName(), info.getMinX(), info.getMinY(), info.getMaxX(),
                info.getMaxY(), cx, cy, id));
        }
    }

    private static Move readMove(int id, int type, ByteBuffer in) {
        boolean chunk = type == 1;
        if (u8(in) != type) throw new IllegalArgumentException("Unknown map section");
        Move move = new Move();
        move.map = id;
        move.plane = u8(in);
        move.planes = Math.min(4 - move.plane, u8(in));
        int sourceX = u16(in) * 64, sourceY = u16(in) * 64;
        if (chunk) {
            sourceX += chunkOffset(in);
            sourceY += chunkOffset(in);
        }
        move.x = u16(in) * 64;
        move.y = u16(in) * 64;
        if (chunk) {
            move.x += chunkOffset(in);
            move.y += chunkOffset(in);
        }
        if (move.planes < 1 || !valid(sourceX, sourceY) || !valid(move.x, move.y)) {
            throw new IllegalArgumentException("Invalid map section");
        }
        move.dx = sourceX - move.x;
        move.dy = sourceY - move.y;
        move.width = move.height = chunk ? 8 : 64;
        return move;
    }

    private static int chunkOffset(ByteBuffer in) {
        int value = u8(in);
        if (value > 7) throw new IllegalArgumentException("Invalid map chunk");
        return value * 8;
    }

    private static boolean valid(int x, int y) {
        return x >= 0 && y >= 0 && x < LIMIT && y < LIMIT;
    }

    private static int zone(int x, int y) {
        return ((x & 63) >> 3) * 8 + ((y & 63) >> 3);
    }

    private void register(Move move) {
        int region = RegionTable.regionId(move.x, move.y);
        int fromX = move.x + move.dx, fromY = move.y + move.dy;
        Move[] drawn = display.computeIfAbsent((move.map << 16) | region, k -> new Move[64]);
        Move[] game = world.computeIfAbsent(RegionTable.regionId(fromX, fromY), k -> new Move[256]);
        int count = move.width == 64 ? 64 : 1;
        int a = zone(move.x, move.y);
        Arrays.fill(drawn, a, a + count, move);
        for (int i = 0; i < move.planes; i++) {
            int b = zone(fromX, fromY) + 64 * (move.plane + i);
            if (move.map < MapInfo.FIRST_EXTRA) {
                Arrays.fill(game, b, b + count, move);
            } else {
                for (int slot = b; slot < b + count; slot++) {
                    if (game[slot] == null) game[slot] = move;
                }
            }
        }
    }

    Move displayMove(int id, int x, int y) {
        if (id < 0 || !valid(x, y)) return null;
        Move[] cells = display.get((id << 16) | RegionTable.regionId(x, y));
        return cells == null ? null : cells[zone(x, y)];
    }

    Move gameMove(int x, int y, int plane) {
        if (plane < 0 || plane > 3 || !valid(x, y)) return null;
        Move[] cells = world.get(RegionTable.regionId(x, y));
        return cells == null ? null : cells[plane * 64 + zone(x, y)];
    }

    int mapIdForZone(int gameX, int gameY, int plane) {
        Move move = gameMove(gameX, gameY, plane);
        return move == null ? FULL : move.map;
    }

    /** Terrain sampling for one 8x8 chunk. The full map uses untransformed world coordinates. */
    int[] source(int mapId, int displayX, int displayY, int plane) {
        if (plane < 0 || plane > 3 || !valid(displayX, displayY)) return null;
        if (mapId == FULL) return new int[]{displayX, displayY, plane};
        Move move = displayMove(mapId, displayX, displayY);
        if (move == null || plane >= move.planes) return null;
        return new int[]{displayX + move.dx, displayY + move.dy, plane + move.plane};
    }

    /** Publish only on the Swing thread after checking that the loading session is still current. */
    void activate() { WorldMapMoves.local = this; }
    static void deactivate() { WorldMapMoves.local = null; }

    private void readMarkers(BaseMap map, ByteBuffer in, List<Runnable> links) {
        int count = u16(in);
        for (int i = 0; i < count; i++) {
            int id = smart(in), position = in.getInt();
            u8(in); // members flag, world map labels are useful in either mode
            Area area = areas.get(id);
            int x = (position >>> 14) & 0x3fff, y = position & 0x3fff;
            Move move = displayMove(map.id, x, y);
            if (area == null || move == null) continue;
            // The map's text sits at the base plane of the projected piece.
            WorldPoint point = new WorldPoint(x + move.dx, y + move.dy, move.plane);
            if (area.name != null && !area.name.isBlank()) {
                var label = new MapData.Place(point, area.name, area.kind());
                data.labels.add(label);
                if ("settlement".equals(label.kind)) {
                    towns.computeIfAbsent(point.getRegionID(), k -> new ArrayList<>()).add(label);
                }
                data.search.hits.add(new SearchIndex.Hit(SearchIndex.Type.PLACE, label.name, label.name,
                    null, label, point, null));
            }
            if (area.sprite >= 0) {
                MapInfo packed = catalog.byId(map.id);
                if (packed == null || !packed.getName().equals(map.name) || packed.contains(x, y)) {
                    links.add(() -> addIcon(point, id, area.name));
                }
            }
        }
        if (in.hasRemaining()) throw new IllegalArgumentException("Trailing map elements");
    }

    int spriteId(int element) {
        Area area = areas.get(element);
        return area == null ? -1 : area.sprite;
    }

    /**
     * World Map Plus metadata only. The picture comes from the user's live cache. Many game
     * elements share the same category and sprite (notably all quest starts), so resolve just
     * one real element per picture. Never use a WMP atlas offset as a RuneLite element ID.
     */
    private void addLandmarks() {
        var elements = new HashMap<Long, Integer>();
        areas.forEach((id, area) -> {
            if (area.category >= 0 && area.sprite >= 0) {
                elements.merge(picture(area.category, area.sprite), id, Math::min);
            }
        });
        // Reserve another *real* transport element for the existing fairy ring artwork.
        // Sharing the same element would replace every boat and cart with that sprite.
        final int transport = elements.getOrDefault(picture(1104, 1504), -1);
        int ring = areas.entrySet().stream().filter(e -> e.getKey() != transport &&
            e.getValue().category == 1104 && e.getValue().sprite == 1504)
            .mapToInt(Map.Entry::getKey).min().orElse(-1);
        var in = LocalMapIndex.class.getResourceAsStream("data/landmarks.tsv");
        if (in == null) return;
        try {
            RouteFiles.rows(in, -1, row -> {
                int map = Integer.parseInt(row[0]);
                // WMP records a picture's centre half a tile west and half a tile north of
                // its native marker. Reframe draws the game's offset from that marker itself.
                int x = Integer.parseInt(row[1]) + 1, y = Integer.parseInt(row[2]), floor = Integer.parseInt(row[3]);
                int category = Integer.parseInt(row[4]), sprite = Integer.parseInt(row[5]);
                Integer id = elements.get(picture(category, sprite));
                WorldPoint point = landmark(map, x, y, floor);
                if (point == null || id == null) return;
                Move move = displayMove(map, x, y);
                if (move == null) {
                    // A chart-only position has no confirmed live transform. Use its chart
                    // location for this marker without changing any player's world lookup.
                    move = new Move();
                    move.map = map;
                    move.planes = 1;
                }
                Poi.Link exit = null;
                if (row.length == 11) {
                    int target = Integer.parseInt(row[8]), tx = Integer.parseInt(row[9]), ty = Integer.parseInt(row[10]);
                    WorldPoint at = landmark(target, tx, ty, 0);
                    if (at != null) {
                        BaseMap destination = maps.byId(target);
                        exit = new Poi.Link(destination.name, at, destination, Needs.NONE);
                    }
                }
                String label = row[6].equals(row[7]) ? null : row[7];
                if (exit != null) {
                    // Some WMP doorway titles describe the room being left. Always identify the
                    // destination and retain the local entrance's name when it adds information.
                    if (label == null || label.equals(maps.byId(map).name) || label.equals(exit.map.name)) {
                        label = exit.map.name;
                    } else if (exit.map.id == SURFACE) {
                        label = "Surface via " + label;
                    } else if (!exit.map.name.endsWith(" Underground") && !label.contains(exit.map.name)) {
                        label += " (" + exit.map.name + ")";
                    }
                }
                boolean fairy = id == transport && ring >= 0 && label != null && label.startsWith("Fairy ring:");
                var icon = addIcon(point, fairy ? ring : id, label, move, fairy ? "Fairy ring" : row[6], exit);
                if (exit != null && exit.map.id != SURFACE && icon != null) {
                    // The chart stores its own landing point, even when the live game remaps a room.
                    var landing = new WorldPoint(Integer.parseInt(row[9]), Integer.parseInt(row[10]), 0);
                    maps.entrances.add(icon.map, icon.drawn, exit.map, landing, icon.poi);
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Supplemental physical links use already projected coordinates. See tools/maps/entrances.md. */
    private void addExtraEntrances() {
        var in = LocalMapIndex.class.getResourceAsStream("data/extra-entrances.tsv");
        if (in == null) return;
        try {
            RouteFiles.rows(in, -1, row -> {
                int[] pair = Arrays.stream(row).mapToInt(Integer::parseInt).toArray();
                for (int i = 0; i <= 4; i += 4) {
                    var known = catalog.byId(pair[i]);
                    var actual = maps.byId(pair[i]);
                    if (known == null || actual == null || !known.getName().equals(actual.name)
                        || !known.contains(pair[i+1], pair[i+2]) || pair[i+3] < 0 || pair[i+3] > 3) return;
                }
                maps.entrances.add(maps.byId(pair[0]), new WorldPoint(pair[1],pair[2],pair[3]),
                    maps.byId(pair[4]), new WorldPoint(pair[5],pair[6],pair[7]), null);
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private WorldPoint landmark(int id, int x, int y, int floor) {
        var map = maps.byId(id);
        var expected = catalog.byId(id);
        if (map == null || expected == null || !map.name.equals(expected.getName())) return null;
        Move move = displayMove(id, x, y);
        if (move != null && floor < move.planes) {
            return new WorldPoint(x + move.dx, y + move.dy, move.plane + floor);
        }
        // A chart-only entry is navigable by its own map position but never registers
        // itself as the live owner of the corresponding world square.
        return move == null && expected.contains(x, y) ? new WorldPoint(x, y, floor) : null;
    }

    private static long picture(int category, int sprite) {
        return ((long) category << 32) | Integer.toUnsignedLong(sprite);
    }

    /** EDT only after publication. Repeated tiles and zoom levels must not duplicate search hits. */
    MapData.Icon addIcon(WorldPoint point, int element, String objectName) {
        if (point == null) return null;
        return addIcon(point, element, objectName, gameMove(point.getX(), point.getY(), point.getPlane()), null, null);
    }

    @SuppressWarnings("deprecation")
    private MapData.Icon addIcon(WorldPoint point, int element, String objectName, Move move,
            String fallback, Poi.Link exit) {
        int sprite = spriteId(element);
        if (sprite < 0 || point == null || !valid(point.getX(), point.getY()) ||
                point.getPlane() < 0 || point.getPlane() > 3) return null;
        Area area = areas.get(element);
        // A quest and an object can refer to two different element IDs for the same map symbol.
        // Match the native category at the actual game tile, independently of the chosen picture.
        int role = area.category >= 0 ? area.category : ~element;
        long key = ((long) role << 32) | Integer.toUnsignedLong(RegionTable.tileKey(point.getX(), point.getY(), point.getPlane()));
        if (!seen.add(key)) return null;
        MapData.Icon icon = new MapData.Icon();
        icon.element = element;
        icon.location = point;
        icon.flat = move != null && move.planes > 1;
        icon.drawn = move == null ? point : WorldMapMoves.drawnBy(move, point);
        icon.map = maps.byId(move == null ? FULL : move.map);
        String kind = names.get(area.category);
        if (!hasName(kind)) kind = fallback == null ? keyName(sprite) : fallback;
        var type = PoiType.GAME_ICON;
        for (PoiType candidate : PoiType.values()) {
            if (candidate.element == element) {
                type = candidate;
                break;
            }
        }
        // Preserve the more precise roles and filter names of link and quest sprites. For example,
        // a downstairs map link shares the "Dungeon" category with ordinary dungeon entrances.
        if ("Fairy ring".equals(fallback)) {
            type = PoiType.FAIRY_RING;
            kind = type.displayName;
        } else if (sprite == net.runelite.api.SpriteID.MAP_ICON_QUEST_START) {
            type = PoiType.QUEST_START;
            kind = type.displayName;
        } else if (sprite == net.runelite.api.SpriteID.MAP_ICON_MAP_LINK_DOWNSTAIRS ||
                   sprite == net.runelite.api.SpriteID.MAP_ICON_MAP_LINK_UPSTAIRS) {
            type = PoiType.MAP_LINK;
            kind = type.displayName;
        } else if (kind != null && (kind.endsWith(" shop") || kind.endsWith(" trader") ||
                kind.equals("General store") || kind.equals("Garden supplier") ||
                kind.equals("Herbalist") || kind.equals("Apothecary"))) {
            type = PoiType.SHOP;
        } else if (area.category == 2505) {
            type = PoiType.AGILITY_SHORTCUT; // one-way shortcut
        } else if (area.category == 1070) {
            type = PoiType.ALTAR; // multiple elements share this key
        }
        String label = hasName(objectName) ? objectName : hasName(area.name) ? area.name : null;
        if (kind == null) kind = type == PoiType.GAME_ICON && label != null ? label : type.displayName;
        icon.kind = kind;
        String[] group = PoiType.key(kind);
        icon.toggle = group != null && !group[1].isEmpty() ? group[1] : kind;
        icon.group = group != null ? Layer.valueOf(group[2]) : type.layer;
        String name = label == null ? kind : label;
        Poi poi = new Poi(type, name, point, icon.map, null, Needs.NONE, null,
            exit == null ? null : exit.map, null);
        if (exit != null) poi.links.add(exit);
        icon.poi = poi;
        data.gameIcons.add(poi);
        data.icons.add(icon);
        // Keep local search useful for nearby shops and services. Qualify common names with a nearby town.
        if (type != PoiType.MAP_LINK || label != null) {
            String town = nearbyTown(point);
            String text = town == null ? name : name + " – " + town;
            data.search.hits.add(new SearchIndex.Hit(SearchIndex.Type.GAME_ICON, text, name + " " + kind,
                town, poi, point, type));
        }
        return icon;
    }

    private String nearbyTown(WorldPoint point) {
        MapData.Place nearest = null;
        int distance = 64;
        int region = point.getRegionID();
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                List<MapData.Place> nearby = towns.get(region + 256 * x + y);
                if (nearby == null) continue;
                for (MapData.Place label : nearby) {
                    if (label.point.getPlane() != point.getPlane()) continue;
                    int d = point.distanceTo2D(label.point);
                    if (d < distance) {
                        distance = d;
                        nearest = label;
                    }
                }
            }
        }
        return nearest == null ? null : nearest.name;
    }

    private static ByteBuffer buffer(byte[] b) {
        if (b == null || b.length == 0) throw new IllegalArgumentException("Missing game map file");
        return ByteBuffer.wrap(b);
    }

    private static int u8(ByteBuffer in) { return in.get() & 255; }
    private static int u16(ByteBuffer in) { return in.getShort() & 65535; }
    private static int smart(ByteBuffer in) {
        return in.get(in.position()) < 0 ? in.getInt() & Integer.MAX_VALUE : u16(in);
    }

    private static String string(ByteBuffer in) {
        int start = in.position();
        while (in.get() != 0) { /* terminated CP-1252 */ }
        return new String(in.array(), start, in.position() - start - 1, CP1252);
    }

    private static final class Area {
        int sprite = -1, category = -1, color, scale;
        String name;

        Area(ByteBuffer in) {
            int tag;
            while ((tag = u8(in)) != 0) {
                switch (tag) {
                    case 1: sprite = smart(in); break;
                    case 2: case 18: case 25: smart(in); break;
                    case 3: name = string(in).replace("<br>", " ").trim().replaceAll("\\s+", " "); break;
                    case 4: color = (u8(in) << 16) | u16(in); break;
                    case 5: case 23: skip(in, 3); break;
                    case 6: scale = u8(in); break;
                    case 7: case 8: case 28: case 29: case 30: u8(in); break;
                    case 10: case 11: case 12: case 13: case 14: case 17: string(in); break;
                    case 15:
                        int n = u8(in);
                        skip(in, 4 * n + 4);
                        skip(in, u8(in) * 4 + n);
                        break;
                    case 16: break;
                    case 19: category = u16(in); break;
                    case 21: case 22: case 24: in.getInt(); break;
                    default: throw new IllegalArgumentException("Unsupported map element tag " + tag);
                }
            }
        }

        private static void skip(ByteBuffer in, int n) {
            in.position(in.position() + n);
        }

        String kind() {
            if (color == 0x1de0e0) return "ocean";
            if (color == 0xffff00) return "floor";
            if (scale == 2) return "region";
            if (scale == 1) return name.endsWith(" Sea") || name.endsWith(" Basin") ? "sea" : "settlement";
            return "place";
        }
    }

    // Fallback for older caches without a category or a native key entry.
    @SuppressWarnings("deprecation")
    private static String keyName(int sprite) {
        switch (sprite) {
            case net.runelite.api.SpriteID.MAP_ICON_GENERAL_STORE: return "General store";
            case net.runelite.api.SpriteID.MAP_ICON_SWORD_SHOP: return "Sword shop";
            case net.runelite.api.SpriteID.MAP_ICON_MAGIC_SHOP: return "Magic shop";
            case net.runelite.api.SpriteID.MAP_ICON_AXE_SHOP: return "Axe shop";
            case net.runelite.api.SpriteID.MAP_ICON_HELMET_SHOP: return "Helmet shop";
            case net.runelite.api.SpriteID.MAP_ICON_BANK: return "Bank";
            case net.runelite.api.SpriteID.MAP_ICON_QUEST_START: return "Quest start";
            case net.runelite.api.SpriteID.MAP_ICON_AMULET_SHOP: return "Amulet shop";
            case net.runelite.api.SpriteID.MAP_ICON_MINING_SITE: return "Mining site";
            case net.runelite.api.SpriteID.MAP_ICON_FURNACE: return "Furnace";
            case net.runelite.api.SpriteID.MAP_ICON_ANVIL: return "Anvil";
            case net.runelite.api.SpriteID.MAP_ICON_COMBAT_TRAINING: return "Combat training";
            case net.runelite.api.SpriteID.MAP_ICON_DUNGEON: return "Dungeon";
            case net.runelite.api.SpriteID.MAP_ICON_STAFF_SHOP: return "Staff shop";
            case net.runelite.api.SpriteID.MAP_ICON_PLATEBODY_SHOP: return "Platebody shop";
            case net.runelite.api.SpriteID.MAP_ICON_PLATELEGS_SHOP: return "Platelegs shop";
            case net.runelite.api.SpriteID.MAP_ICON_SCIMITAR_SHOP: return "Scimitar shop";
            case net.runelite.api.SpriteID.MAP_ICON_ARCHERY_SHOP: return "Archery shop";
            case net.runelite.api.SpriteID.MAP_ICON_SHIELD_SHOP: return "Shield shop";
            case net.runelite.api.SpriteID.MAP_ICON_ALTAR: return "Altar";
            case net.runelite.api.SpriteID.MAP_ICON_HERBALIST: return "Herbalist";
            case net.runelite.api.SpriteID.MAP_ICON_JEWELLERY_SHOP: return "Jewellery shop";
            case net.runelite.api.SpriteID.MAP_ICON_GEM_SHOP: return "Gem shop";
            case net.runelite.api.SpriteID.MAP_ICON_CRAFTING_SHOP: return "Crafting shop";
            case net.runelite.api.SpriteID.MAP_ICON_CANDLE_SHOP: return "Candle shop";
            case net.runelite.api.SpriteID.MAP_ICON_FISHING_SHOP: return "Fishing shop";
            case net.runelite.api.SpriteID.MAP_ICON_FISHING_SPOT: return "Fishing spot";
            case net.runelite.api.SpriteID.MAP_ICON_CLOTHES_SHOP: return "Clothes shop";
            case net.runelite.api.SpriteID.MAP_ICON_APOTHECARY: return "Apothecary";
            case net.runelite.api.SpriteID.MAP_ICON_SILK_TRADER: return "Silk trader";
            case net.runelite.api.SpriteID.MAP_ICON_FOOD_SHOP_KEBAB: return "Food shop";
            case net.runelite.api.SpriteID.MAP_ICON_PUB: return "Pub";
            case net.runelite.api.SpriteID.MAP_ICON_MACE_SHOP: return "Mace shop";
            case net.runelite.api.SpriteID.MAP_ICON_TANNERY: return "Tannery";
            case net.runelite.api.SpriteID.MAP_ICON_RARE_TREES: return "Rare trees";
            case net.runelite.api.SpriteID.MAP_ICON_SPINNING_WHEEL: return "Spinning wheel";
            case net.runelite.api.SpriteID.MAP_ICON_FOOD_SHOP: return "Food shop";
            case net.runelite.api.SpriteID.MAP_ICON_FOOD_SHOP_CUTLERY: return "Food shop";
            case net.runelite.api.SpriteID.MAP_ICON_MINIGAME: return "Minigame";
            case net.runelite.api.SpriteID.MAP_ICON_WATER_SOURCE: return "Water source";
            case net.runelite.api.SpriteID.MAP_ICON_COOKING_RANGE: return "Cooking range";
            case net.runelite.api.SpriteID.MAP_ICON_PLATESKIRT_SHOP: return "Plateskirt shop";
            case net.runelite.api.SpriteID.MAP_ICON_POTTERY_WHEEL: return "Pottery wheel";
            case net.runelite.api.SpriteID.MAP_ICON_WINDMILL: return "Windmill";
            case net.runelite.api.SpriteID.MAP_ICON_MINING_SHOP: return "Mining shop";
            case net.runelite.api.SpriteID.MAP_ICON_CHAINMAIL_SHOP: return "Chainmail shop";
            case net.runelite.api.SpriteID.MAP_ICON_SILVER_SHOP: return "Silver shop";
            case net.runelite.api.SpriteID.MAP_ICON_FUR_TRADER: return "Fur trader";
            case net.runelite.api.SpriteID.MAP_ICON_SPICE_SHOP: return "Spice shop";
            case net.runelite.api.SpriteID.MAP_ICON_AGILITY_TRAINING: return "Agility training";
            case net.runelite.api.SpriteID.MAP_ICON_FOOD_SHOP_FRUIT: return "Food shop";
            case net.runelite.api.SpriteID.MAP_ICON_SLAYER_MASTER: return "Slayer Master";
            case net.runelite.api.SpriteID.MAP_ICON_HAIRDRESSER: return "Hairdresser";
            case net.runelite.api.SpriteID.MAP_ICON_FARMING_PATCH: return "Farming patch";
            case net.runelite.api.SpriteID.MAP_ICON_MAKEOVER_MAGE: return "Makeover Mage";
            case net.runelite.api.SpriteID.MAP_ICON_GUIDE: return "Guide";
            case net.runelite.api.SpriteID.MAP_ICON_TRANSPORTATION: return "Transportation";
            case net.runelite.api.SpriteID.MAP_ICON_HOUSE_PORTAL: return "House portal";
            case net.runelite.api.SpriteID.MAP_ICON_FARMING_SHOP: return "Farming shop";
            case net.runelite.api.SpriteID.MAP_ICON_LOOM: return "Loom";
            case net.runelite.api.SpriteID.MAP_ICON_BREWERY: return "Brewery";
            case net.runelite.api.SpriteID.MAP_ICON_DAIRY_CHURN: return "Dairy churn";
            case net.runelite.api.SpriteID.MAP_ICON_STAGNANT_WATER_SOURCE: return "Stagnant water source";
            case net.runelite.api.SpriteID.MAP_ICON_HUNTER_TRAINING: return "Hunter training";
            case net.runelite.api.SpriteID.MAP_ICON_POLL_BOOTH: return "Poll booth";
            case net.runelite.api.SpriteID.MAP_ICON_HUNTER_SHOP: return "Hunter shop";
            case net.runelite.api.SpriteID.MAP_ICON_ESTATE_AGENT: return "Estate Agent";
            case net.runelite.api.SpriteID.MAP_ICON_SAWMILL: return "Sawmill";
            case net.runelite.api.SpriteID.MAP_ICON_STONEMASON: return "Stonemason";
            case net.runelite.api.SpriteID.MAP_ICON_AGILITY_SHORT_CUT: return "Agility shortcut";
            case net.runelite.api.SpriteID.MAP_ICON_WOODCUTTING_STUMP: return "Woodcutting stump";
            case net.runelite.api.SpriteID.MAP_ICON_HOLIDAY_EVENT: return "Holiday event";
            case net.runelite.api.SpriteID.MAP_ICON_SANDPIT: return "Sandpit";
            case net.runelite.api.SpriteID.MAP_ICON_TASK_MASTER: return "Task Master";
            case net.runelite.api.SpriteID.MAP_ICON_PET_SHOP: return "Pet shop";
            case net.runelite.api.SpriteID.MAP_ICON_BOUNTY_HUNTER_TRADER: return "Bounty Hunter trader";
            case net.runelite.api.SpriteID.MAP_ICON_IRON_MAN_TUTORS: return "Iron man tutors";
            case net.runelite.api.SpriteID.MAP_ICON_PRICING_EXPERT_WEAPONS_AND_ARMOUR: return "Pricing expert";
            case net.runelite.api.SpriteID.MAP_ICON_PRICING_EXPERT_LOGS: return "Pricing expert";
            case net.runelite.api.SpriteID.MAP_ICON_PRICING_EXPERT_HERBS: return "Pricing expert";
            case net.runelite.api.SpriteID.MAP_ICON_PRICING_EXPERT_RUNES: return "Pricing expert";
            case net.runelite.api.SpriteID.MAP_ICON_PRICING_EXPERT_ORES_AND_BARS: return "Pricing expert";
            case net.runelite.api.SpriteID.MAP_ICON_GRAND_EXCHANGE: return "Grand Exchange";
            case net.runelite.api.SpriteID.MAP_ICON_KOUREND_TASK: return "Kourend task";
            case net.runelite.api.SpriteID.MAP_ICON_RAIDS_LOBBY: return "Raids lobby";
            case net.runelite.api.SpriteID.MAP_ICON_MAP_LINK_DOWNSTAIRS: return "Map link";
            case net.runelite.api.SpriteID.MAP_ICON_MAP_LINK_UPSTAIRS: return "Map link";

            default: return null;
        }
    }
}

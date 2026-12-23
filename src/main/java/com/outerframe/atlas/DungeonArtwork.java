package com.outerframe.atlas;

import com.outerframe.atlas.plus.map.MapCatalog;
import com.outerframe.atlas.plus.map.MapInfo;
import java.util.*;
import lombok.RequiredArgsConstructor;
import net.runelite.api.coords.WorldPoint;

/**
 * Manual corrections for the maps-3 artwork. Only the pictures and their own
 * landmarks move. The game's player, route and click transforms stay authoritative.
 * All squares are 64 tiles on the ground floor. Doorways use exact chart tiles.
 */
final class DungeonArtwork {
    private static final String EDITION = "2026-08-12_a";

    @RequiredArgsConstructor
    private static final class Square {
        final int worldX, worldY;
        final int packedMap, packedX, packedY;
        final int chart, x, y;

        boolean matches(LocalMapIndex index, MapCatalog pack) {
            var from = pack.byId(packedMap);
            var to = pack.byId(chart);
            var source = index.maps.byId(packedMap);
            var destination = index.maps.byId(chart);
            if (from == null || to == null || source == null || destination == null ||
                !source.name.equals(from.getName()) || !destination.name.equals(to.getName()) ||
                !from.contains(packedX * 64, packedY * 64)) return false;
            // Do not apply an old correction to a newly split or repositioned room.
            var move = index.displayMove(chart, x * 64, y * 64);
            if (move == null || move.width != 64 || move.plane != 0 ||
                move.dx != (worldX - x) * 64 || move.dy != (worldY - y) * 64) return false;
            for (int i = 0; i < 64; i += 8) {
                for (int j = 0; j < 64; j += 8) {
                    if (index.displayMove(chart, x * 64 + i, y * 64 + j) != move ||
                        index.gameMove(worldX * 64 + i, worldY * 64 + j, 0) != move) return false;
                }
            }
            return true;
        }
    }

    @RequiredArgsConstructor
    static final class Landing {
        final int map, x, y;
    }

    // Keys here follow terrain.dat (map:16, square X:8, square Y:8).
    private final Map<Integer, Integer> moves = new HashMap<>();
    private final Map<WorldPoint, Landing> doors = new HashMap<>();

    DungeonArtwork(LocalMapIndex index, MapCatalog pack) {
        if (!EDITION.equals(pack.getVersion()) || pack.surface() == null ||
            !index.maps.surface().name.equals(pack.surface().getName())) return;
        // Each row gives the actual game square, then the packed and native chart positions.
        group(index, pack, new Square(52, 142, 42, 52, 142, 42, 52, 144)); // ToA lobby
        group(index, pack, // Stalker Den. The second picture's old spot needs the third picture.
            new Square(19, 152, 43, 20, 152, 43, 20, 151),
            new Square(20, 152, 43, 21, 152, 43, 21, 151),
            new Square(20, 153, 43, 21, 153, 43, 21, 152));
        group(index, pack, // Charred Dungeon
            new Square(41, 138, 47, 42, 138, 47, 42, 137),
            new Square(42, 138, 47, 43, 138, 47, 43, 137));
        group(index, pack, new Square(34, 136, 48, 34, 136, 48, 34, 140)); // Sunbleak Cave
        group(index, pack, new Square(30, 148, 50, 30, 148, 50, 31, 151)); // Minotaurs' Rest
        group(index, pack, new Square(33, 145, 31, 28, 142, 48, 35, 144)); // Isle of Souls
        group(index, pack, new Square(30, 147, 31, 26, 143, 48, 33, 145)); // Crumbling Tower

        // Use each native exit marker, including where the original link used a different map.
        door(3358, 2711, 1, 42, 3359, 9257);
        door(1325, 3364, 0, 43, 1389, 9702);
        door(1296, 3374, 0, 43, 1360, 9704);
        door(2637, 2416, 0, 47, 2748, 8812);
        door(2220, 2331, 0, 48, 2219, 8986);
        door(1967, 3095, 0, 50, 1997, 9712);
        door(2309, 2919, 0, 48, 2297, 9244);
        door(2131, 2994, 0, 48, 2133, 9323);
    }

    private static int key(int map, int x, int y) {
        return map << 16 | x << 8 | y;
    }

    private void group(LocalMapIndex index, MapCatalog pack, Square... rooms) {
        for (var room : rooms) if (!room.matches(index, pack)) return;
        for (var r : rooms) moves.put(key(r.packedMap, r.packedX, r.packedY), key(r.chart, r.x, r.y));
    }

    private void door(int x, int y, int floor, int chart, int cx, int cy) {
        if (moves.containsValue(key(chart, cx >> 6, cy >> 6))) {
            doors.put(new WorldPoint(x, y, floor), new Landing(chart, cx, cy));
        }
    }

    Landing entrance(WorldPoint outside) {
        return doors.get(outside);
    }

    Landing marker(int map, int x, int y) {
        Integer target = moves.get(key(map, x >> 6, y >> 6));
        return target == null ? null : new Landing(target >>> 16,
            (target >> 8 & 255) * 64 + (x & 63), (target & 255) * 64 + (y & 63));
    }

    PackedMapTiles images(PackedMapTiles original) {
        return moves.isEmpty() ? original : original.relocated(moves);
    }

    // The renderer, fallback check, labels and fit-to-map all need the same corrected coverage.
    MapCatalog catalog(MapCatalog original) {
        if (moves.isEmpty()) return original;
        var changes = new HashMap<Integer, Set<Integer>>();
        for (int k : moves.keySet()) changes.computeIfAbsent(k >>> 16, id -> squares(original.byId(id)));
        for (int k : moves.values()) changes.computeIfAbsent(k >>> 16, id -> squares(original.byId(id)));
        for (int k : moves.keySet()) changes.get(k >>> 16).remove(square(k));
        for (int k : moves.values()) changes.get(k >>> 16).add(square(k));
        var adjusted = new ArrayList<MapInfo>();
        for (var info : original.getMaps()) {
            var cells = changes.get(info.getId());
            if (cells == null) {
                adjusted.add(info);
                continue;
            }
            int left = 256, bottom = 256, right = 0, top = 0;
            for (int cell : cells) {
                int x = cell >>> 16, y = cell & 65535;
                left = Math.min(left, x);
                bottom = Math.min(bottom, y);
                right = Math.max(right, x + 1);
                top = Math.max(top, y + 1);
            }
            adjusted.add(new MapInfo(info.getId(), info.getName(), left * 64, bottom * 64,
                right * 64, top * 64, info.getCenterX(), info.getCenterY())
                .withSquares(cells.stream().mapToInt(Integer::intValue).toArray()));
        }
        return new MapCatalog(original.getVersion(), adjusted);
    }

    private static int square(int key) {
        return (key >> 8 & 255) << 16 | (key & 255);
    }

    private static Set<Integer> squares(MapInfo info) {
        var cells = new TreeSet<Integer>();
        for (int x = info.firstSquareX(); x <= info.lastSquareX(); x++) {
            for (int y = info.firstSquareY(); y <= info.lastSquareY(); y++) {
                if (info.contains(x * 64, y * 64)) cells.add(x << 16 | y);
            }
        }
        return cells;
    }
}

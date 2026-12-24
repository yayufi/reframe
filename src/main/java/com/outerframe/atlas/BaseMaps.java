package com.outerframe.atlas;

import static com.outerframe.atlas.BaseMap.*;

import com.outerframe.atlas.plus.map.MapInfo;
import java.util.*;
import java.util.function.*;
import net.runelite.api.coords.*;

/** Maps in display order, indexed by id and region. */
class BaseMaps {
    LocalMapIndex local;
    final DungeonEntrances entrances = new DungeonEntrances();
    final List<BaseMap> sorted;
    final QuickSearch quickSearch;
    final Map<Integer, BaseMap> byId = new HashMap<>();
    RegionTable regions = new RegionTable();
    /** The map version they are of; null when not known. */
    String version;

    BaseMaps(List<BaseMap> maps) {
        var list = new ArrayList<>(maps);
        // Keep the unmapped sentinel and private instance labels out of every navigation path.
        list.removeIf(m -> m.id < SURFACE || m.id >= MapInfo.FIRST_EXTRA);
        list.sort(Comparator.comparingInt((BaseMap m) -> m.id == SURFACE ? 0 : 1)
            .thenComparing(m -> m.name, String.CASE_INSENSITIVE_ORDER));
        sorted = Collections.unmodifiableList(list);
        quickSearch = new QuickSearch(sorted);
        for (var map : list) {
            byId.put(map.id, map);
            map.maps = this;
        }
    }

    BaseMap byId(int id) {
        return byId.get(id);
    }

    BaseMap surface() {
        var surface = byId.get(SURFACE);
        return surface != null ? surface : sorted.get(0);
    }

    /** One of the maps drawing the point's region (maps may share one), or the map {@link #find} gives. */
    boolean draws(BaseMap map, int x, int y) {
        if (local != null) {
            return map != null && local.displayMove(map.id, x, y) != null;
        }
        var owners = drawers(x, y);
        return map != null && map.contains(x, y)
            && (owners != null && Arrays.stream(owners).anyMatch(id -> id == map.id) || find(x, y) == map);
    }

    /** The owners of the spot's 8×8 zone where known, else the region's owners; null when not known. */
    int[] drawers(int x, int y) {
        var zone = regions.zoneOwners(x, y);
        return zone != null ? zone : regions.owners(RegionTable.regionId(x, y));
    }

    /**
     * The floor {@code on} draws a game point's ground on where the region table says it is not the point's own (the
     * Brimhaven Dungeon's raised paths, walked on floor 2, drawn on floor 1), or -1. Any map drawn with the same tiles
     * draws it there.
     */
    int drawnFloor(BaseMap on, WorldPoint game) {
        var found = on == null ? null : regions.floorOverride(game.getX(), game.getY(), game.getPlane());
        var map = found == null ? null : byId(found[0]);
        return map != null && map.tiles == on.tiles ? found[1] : -1;
    }

    /**
     * The game's floor a spot of a map's drawn floor stands for: {@code game} (where the map's moves put it), unless that
     * is no ground ({@code ground}) and a floor the region table draws on {@code drawnFloor} there is: then that floor.
     */
    WorldPoint gameFloor(BaseMap on, WorldPoint game, int drawnFloor, Predicate<WorldPoint> ground) {
        if (on == null || ground == null || ground.test(game)) {
            return game;
        }
        for (int d = 1; d < 4; d++) {
            for (int floor : new int[]{game.getPlane() - d, game.getPlane() + d}) {
                var other = floor < 0 || floor > 3 ? null : new WorldPoint(game.getX(), game.getY(), floor);
                if (other != null && drawnFloor(on, other) == drawnFloor && ground.test(other)) {
                    return other;
                }
            }
        }
        return game;
    }

    /** The map drawing a game point elsewhere when one does (the Kalphite Lair), else {@link #find(int, int)}. */
    BaseMap find(WorldPoint game) {
        int x = game.getX(), y = game.getY();
        if (local != null) {
            return byId(local.mapIdForZone(x, y, game.getPlane()));
        }
        // The map that draws the ground of the point's floor where the zone's own map does not draw it on that floor (the
        // region table's floor lines).
        var line = regions.floorOverride(x, y, game.getPlane());
        var floor = line == null ? null : byId(line[0]);
        if (floor != null && floor.contains(x, y)) {
            return floor;
        }
        var found = find(x, y);
        if (found != null && WorldMapMoves.covers(found.id, x, y)) {
            // That map shows a moved place here: the smallest other map that draws the spot.
            BaseMap other = null;
            for (var map : sorted) {
                if (map != found && map.contains(x, y) && !WorldMapMoves.covers(map.id, x, y)
                    && (other == null || map.area() < other.area())) {
                    other = map;
                }
            }
            return other;
        }
        return found;
    }

    /** Whether a map shows this game point where it is, not a moved place instead. */
    boolean drawsGame(BaseMap map, WorldPoint game) {
        if (local != null) {
            return map != null && find(game) == map;
        }
        if (map != null && regions.floorOverride(game.getX(), game.getY(), game.getPlane()) != null) {
            // Its floor's ground is drawn by the map the table names (and every map with the same tiles).
            return map.contains(game.getX(), game.getY()) && drawnFloor(map, game) >= 0;
        }
        return map != null && draws(map, game.getX(), game.getY()) && !WorldMapMoves.covers(map.id, game.getX(), game.getY());
    }

    /** A lookup without floor information. Player tracking always uses find(WorldPoint). */
    BaseMap find(int x, int y) {
        if (local != null) {
            for (int plane = 0; plane < 4; plane++) {
                var map = byId(local.mapIdForZone(x, y, plane));
                if (map != null) return map;
            }
            return null;
        }
        var owners = drawers(x, y);
        BaseMap best = null;
        if (owners != null) {
            for (int id : owners) {
                var map = byId.get(id);
                if (map != null && map.contains(x, y) && (best == null || map.area() < best.area())) {
                    best = map;
                }
            }
            if (best != null || owners.length == 0) {
                return best;
            }
        }
        for (var map : sorted) {
            if (map.contains(x, y) && (best == null || map.area() < best.area())) {
                best = map;
            }
        }
        return best;
    }
}

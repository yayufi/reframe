package com.outerframe.atlas;

import net.runelite.api.coords.*;

/**
 * Where the game's world map draws part of the game elsewhere (the Kalphite Lair beside the desert caves,
 * floor 2 as floor 0): turns drawn coordinates into the game's own. Also where it draws the floors above a part
 * flat on the ground floor (Keldagrim's houses). From the map version's world map moves.
 */
class WorldMapMoves {
    /** At most one active atlas per plugin instance. Published after complete decoding. */
    static volatile LocalMapIndex local;
    static class Move {
        int map, x, y, width, height, dx, dy, plane, planes;
    }

    static WorldPoint toWorld(int mapId, WorldPoint drawn) {
        var atlas = local;
        if (atlas != null) {
            var p = atlas.source(mapId, drawn.getX(), drawn.getY(), drawn.getPlane());
            return p == null ? drawn : new WorldPoint(p[0], p[1], p[2]);
        }
        return drawn;
    }

    /** Whether map {@code mapId} draws a moved part of the game at this spot (the Dagannoth Kings' lair). */
    static boolean covers(int mapId, int x, int y) {
        var atlas = local;
        if (atlas != null) {
            var move = atlas.displayMove(mapId, x, y);
            return move != null && (move.dx != 0 || move.dy != 0 || move.plane != 0);
        }
        return false;
    }

    static WorldPoint toDrawn(int mapId, WorldPoint game) {
        var atlas = local;
        if (atlas != null) {
            var move = atlas.gameMove(game.getX(), game.getY(), game.getPlane());
            return move == null || move.map != mapId ? null : drawnBy(move, game);
        }
        return null;
    }

    static WorldPoint drawnBy(Move move, WorldPoint game) {
        return new WorldPoint(game.getX() - move.dx, game.getY() - move.dy, game.getPlane() - move.plane);
    }

    /**
     * How many floors a map draws flat on a drawn spot, as the game's own map does (Keldagrim's houses, the God Wars
     * boss rooms' three floors): 1 where only the floor drawn there shows, every other floor there being another place.
     * The map of everything draws each part as the part's own map does: ask with that map's id.
     */
    static int floorsDrawnFlat(int mapId, int x, int y) {
        var atlas = local;
        if (atlas != null) {
            var move = atlas.displayMove(mapId, x, y);
            return move == null ? 1 : move.planes;
        }
        return 1;
    }
}

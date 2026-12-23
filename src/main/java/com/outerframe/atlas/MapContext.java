package com.outerframe.atlas;

import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;
import net.runelite.api.Client;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.VarbitID;

import static com.outerframe.atlas.BaseMap.SURFACE;

/**
 * Information for a place without ordinary world map coverage. The client thread captures
 * the game's flags. Swing resolves the exact template tile and floor against the loaded atlas.
 * An entrance is a chart position for browsing, never a substitute player or route location.
 */
@RequiredArgsConstructor
@EqualsAndHashCode
final class MapContext {
    final String name;
    final String nativeAction;
    final boolean nativeHotkey;
    final boolean house;
    final int anchorMap;
    final WorldPoint anchor;
    final WorldPoint surface;

    private static final MapContext UNKNOWN = unnamed(null);
    private static final WorldPoint PRIFDDINAS = new WorldPoint(2239, 3384, 0);
    private static final WorldPoint GAUNTLET_LOBBY = new WorldPoint(3224, 12505, 0);
    private static final MapContext CHAMBERS = entrance("Chambers of Xeric", 1233, 3573, 0);
    private static final MapContext THEATRE = entrance("Theatre of Blood", 3677, 3219, 0);
    private static final MapContext TOMBS = entrance("Tombs of Amascut", 3358, 2711, 1);

    // Room templates from RuneLite 1.13.10 RoofRemovalConfigOverride.POH. Guests and
    // owners use the same map regions, including when construction mode is switched.
    private static final Set<Integer> HOUSE_REGIONS = Set.of(
        7257, 7534, 7535, 7790, 7791, 8046, 8047, 8302, 8303);
    // The actual House portal icons in landmarks.tsv, with the one-tile x correction applied.
    private static final int[][] PORTALS = {
        {1422, 2963}, {3340, 3001}, {2544, 3097}, {2756, 3178}, {2952, 3224},
        {2892, 3465}, {1741, 3517}, {2670, 3630}, {3239, 6077}
    };

    private static MapContext unnamed(String name) {
        return new MapContext(name, null, false, false, -1, null, null);
    }

    private static MapContext entrance(String name, int x, int y, int plane) {
        return new MapContext(name, null, false, false, SURFACE,
            new WorldPoint(x, y, plane), new WorldPoint(x, y, 0));
    }

    // Rev 243, scripts 2892 (orb operation 1) and 5141 (Ctrl+M).
    static String globeAction(Client client) {
        if (client.getVarbitValue(VarbitID.PLAYER_IN_GAUNTLET) == 1) return "View Gauntlet Map";
        if (client.getVarbitValue(VarbitID.IN_CASTLE_DRAKAN_INSTANCE) == 1
                && client.getVarbitValue(VarbitID.MYQ6) <= 82) return "View Castle Map";
        if (client.getVarbitValue(VarbitID.IN_SANGVESTI_INSTANCE) == 1
                && client.getVarbitValue(VarbitID.MYQ6) <= 88) return "View Sangvesti Map";
        return null;
    }

    static boolean permitsHotkey(Client client) {
        return client.getVarbitValue(VarbitID.SETTINGS_WORLD_MAP_HOTKEY_DISABLED) == 0;
    }

    private static MapContext gauntlet(boolean corrupted, String action, boolean key) {
        return new MapContext(corrupted ? "The Corrupted Gauntlet" : "The Gauntlet", action,
            key, false, 34, GAUNTLET_LOBBY, PRIFDDINAS);
    }

    static MapContext detect(Client client, WorldPoint player, WorldPoint approach) {
        String action = globeAction(client);
        if (action != null) {
            boolean key = permitsHotkey(client);
            if ("View Gauntlet Map".equals(action)) {
                return gauntlet(client.getVarbitValue(VarbitID.GAUNTLET_CORRUPTED) == 1, action, key);
            }
            String area = "View Castle Map".equals(action) ? "Castle Drakan" : "Sangvesti";
            return new MapContext(area, action, key, false, -1, null, null);
        }
        WorldView view = client.getTopLevelWorldView();
        if (view != null && view.isInstance()) {
            if (inHouse(view, player)) return house(approach);
            if (client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON) == 1) return CHAMBERS;
        }
        return null;
    }

    private static boolean inHouse(WorldView view, WorldPoint player) {
        if (HOUSE_REGIONS.contains(player.getRegionID())) return true;
        int[] regions = view.getMapRegions();
        if (regions != null) {
            for (int region : regions) if (HOUSE_REGIONS.contains(region)) return true;
        }
        return false;
    }

    private static MapContext house(WorldPoint approach) {
        // A guest's house-location setting would point to the guest's own house.
        // Only remember a portal actually seen just outside this visit.
        if (approach != null && approach.getPlane() == 0) {
            for (int[] spot : PORTALS) {
                WorldPoint portal = new WorldPoint(spot[0], spot[1], 0);
                if (portal.distanceTo2D(approach) <= 3) {
                    boolean prif = portal.getY() == 6077;
                    return new MapContext("Player-owned house", null, false, true,
                        prif ? 29 : SURFACE, portal, prif ? PRIFDDINAS : portal);
                }
            }
        }
        return new MapContext("Player-owned house", null, false, true, -1, null, null);
    }

    static MapContext resolve(BaseMaps maps, WorldPoint point, MapContext detected) {
        if (point == null) return null;
        if (detected != null) return detected;
        if (maps == null || maps.find(point) != null) return null;
        var area = maps.local == null ? null : maps.local.areaName(point);
        if (area == null) return UNKNOWN;
        // Party status includes lobbies. Use the actual copied room for the raid interior.
        // A template alone never advertises an OSRS globe action.
        switch (area.getId()) {
            case 11001: return CHAMBERS;
            case 11002: return THEATRE;
            case 11003: return TOMBS;
            case 11004: return gauntlet(false, null, false);
            case 11005: return gauntlet(true, null, false);
            default: return unnamed(area.getName());
        }
    }
}

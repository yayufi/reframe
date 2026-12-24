package com.outerframe.atlas;

import lombok.*;
import java.util.*;
import net.runelite.api.coords.*;

/** Places, map labels and icons assembled from the local game cache and bundled landmarks. */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class MapData {
    @RequiredArgsConstructor
    static class Place {
        final WorldPoint point;
        final String name;
        /**
         * How the game's map labels it: "region", "ocean", "settlement", "sea", "floor" or "place".
         * Null for places only used for naming.
         */
        final String kind;
    }

    /** A native map icon with its location, toggle and group. */
    static class Icon {
        WorldPoint location;
        /** Differs from {@link #location} where the map draws a place elsewhere (the Keldagrim tunnel). */
        WorldPoint drawn;
        BaseMap map;
        Poi poi;
        boolean own;
        /** The game's map element, or -1. */
        int element;
        /** On a floor above the ground, which the map draws flat on the ground floor as the game's map does (Keldagrim). */
        boolean flat;
        /** The name of its key on the game's world map ("Shipwright"), or null. */
        String kind;
        /** What the Icons panel shows and hides it by: its type's name, else its key's ("Fairy ring (AIQ)": "Fairy ring"). */
        String toggle;
        Layer group;
        final transient List<Poi> covers = new ArrayList<>();
    }

    /** Points of interest in layer order. */
    final List<Poi> pois;
    /** Of {@link #pois}, those not drawn. */
    final Set<Poi> hidden;
    final List<Place> labels;
    final List<Icon> icons;
    /** The game's icons with no icon of ours on them, which the search finds too. */
    final List<Poi> gameIcons;
    /** Places of each kind, used to find the nearest search result. */
    final KindIndex kinds;
    final SearchIndex search;

    /**
     * Of {@code places} of {@code kind} (null: any), the one nearest {@code point} within {@code radius}, another floor
     * counting {@code floorCost} tiles more (negative: none on another floor); the first of equals.
     */
    static Place nearest(Collection<Place> places, WorldPoint point, String kind, int radius, int floorCost) {
        Place best = null;
        long bestDistance = radius + 1L;
        for (Place place : places) {
            int floor = place.point.getPlane() == point.getPlane() ? 0 : floorCost;
            int d = place.point.distanceTo2D(point) + floor;
            // The kind last: comparing words is slower, and only needed for a nearer place.
            if (floor >= 0 && d < bestDistance && (kind == null || kind.equals(place.kind))) {
                best = place;
                bestDistance = d;
            }
        }
        return best;
    }

    static final int TOWN_RADIUS = 120;
    /** In a town this near the town's name is the place's... */
    static final int IN_TOWN = 50;
    /** ...unless over this far, with a landmark of its own this near (the Grand Exchange's bank, the Cooks' Guild's). */
    static final int TOWN_EDGE = 45, OWN_PLACE = 15;
    /** A guild's grounds are wider: the Warriors' Guild's bank is 22 tiles from its label. */
    static final int OWN_GUILD = 22;
    /** Out of town a landmark of the map this near names a place (Castle Wars' bank, not Gu'Tanoth's). */
    static final int LANDMARK_RADIUS = 40;
    /** A one-word label this near a town's is a part of it (its market, its park, its palace), not a name to go by. */
    static final int DISTRICT = 50;
    /** Out of reach of towns and landmarks, any label this near names a place (Lunar Isle, Mos Le'Harmless). */
    static final int NEAR_LABEL = 60;

    /**
     * The name a place goes by: its town's when in one, unless at a landmark of its own on the town's edge; else the
     * nearest of a town (counting as half as far) and a landmark of the map's own labels (Castle Wars, the Farming
     * Guild); else any label near (another floor counting 4 tiles more). A town's parts are no landmarks. Its own loop,
     * not {@link #nearest}: the search index names thousands of places with it, and a loop shared with other kinds of
     * lists ran about twice as slow (the JIT no longer inlines the iteration).
     */
    static String settlement(List<Place> places, WorldPoint at) {
        var named = named(places, at);
        return named == null ? null : named.name;
    }

    /** The label {@link #settlement} names a place by, or null (no town within reach, no label near). */
    static Place named(List<Place> places, WorldPoint at) {
        Place town = null, best = null, own = null;
        int townDistance = TOWN_RADIUS + 1, ownDistance = OWN_GUILD + 1;
        double bestScore = TOWN_RADIUS / 2.0 + 1;
        for (Place place : places) {
            int d = place.point.distanceTo2D(at);
            boolean isTown = "settlement".equals(place.kind);
            if (isTown && d < townDistance) {
                town = place;
                townDistance = d;
            }
            // A town's part (a one-word label near a town's) is no landmark.
            if (!isTown && (!"place".equals(place.kind) || d > LANDMARK_RADIUS || place.name.indexOf(' ') < 0
                && nearest(places, place.point, "settlement", DISTRICT, 0) != null)) {
                continue;
            }
            if (!isTown && d <= (place.name.endsWith(" Guild") ? OWN_GUILD : OWN_PLACE) && d < ownDistance) {
                own = place;
                ownDistance = d;
            }
            double score = isTown ? d / 2.0 : d;
            if (score < bestScore) {
                best = place;
                bestScore = score;
            }
        }
        if (townDistance <= IN_TOWN) {
            return townDistance > TOWN_EDGE && own != null ? own : town;
        }
        return best != null ? best : nearest(places, at, null, NEAR_LABEL, 4);
    }

    static <E extends Enum<E>> E value(Class<E> type, String name) {
        try {
            return name == null ? null : Enum.valueOf(type, name);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }
}

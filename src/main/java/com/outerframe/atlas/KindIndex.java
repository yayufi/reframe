package com.outerframe.atlas;

import java.util.*;
import lombok.*;
import net.runelite.api.coords.*;

/** Places grouped by type for local search. */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class KindIndex {
    @RequiredArgsConstructor
    static final class Entry {
        final String name;
        final WorldPoint point;
        final String detail;
        /** Null for a listed skilling spot. */
        final Poi poi;
    }

    @RequiredArgsConstructor
    static final class Kind {
        final String label;
        /** Null for skilling spots. */
        final PoiType type;
        final String page;
        final transient List<Entry> entries = new ArrayList<>();
        List<Group> groups = List.of();

        private Kind() {
            this(null, null, null);
        }
    }

    /** A cluster of places. Keep the marker on a real tile near the middle. */
    @RequiredArgsConstructor
    static final class Group {
        final List<WorldPoint> points;

        WorldPoint center() {
            double x = points.stream().mapToInt(WorldPoint::getX).average().orElse(0);
            double y = points.stream().mapToInt(WorldPoint::getY).average().orElse(0);
            return points.stream().min(Comparator.comparingDouble(p -> (p.getX() - x) * (p.getX() - x)
                + (p.getY() - y) * (p.getY() - y))).orElse(null);
        }
    }

    final List<Kind> kinds;

    List<Kind> all() {
        return Collections.unmodifiableList(kinds);
    }
}

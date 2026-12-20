package com.outerframe.atlas;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** The native map and the plugin both identify an icon type by its toggle name. */
final class IconFilters {
    private IconFilters() {}

    /**
     * A type has one switch, even when the map data files some of its locations as "Other".
     * Layer order gives named categories priority over GAME_ICONS. Only the key is deduplicated:
     * keep every location and its original visibility, zoom and sprite rules on the map.
     */
    static <V> void mergeDuplicates(Map<Layer, Map<String, V>> kinds) {
        var seen = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (Layer layer : Layer.values()) {
            Map<String, V> group = kinds.get(layer);
            if (group != null) {
                group.keySet().removeIf(name -> !seen.add(name));
                if (group.isEmpty()) {
                    kinds.remove(layer);
                }
            }
        }
    }

    /** Preserve unrecognized filters and the original newline format across map updates. */
    static Set<String> hidden(String value) {
        var result = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        if (value != null) {
            value.lines().filter(name -> !name.isEmpty()).forEach(result::add);
        }
        return result;
    }
}

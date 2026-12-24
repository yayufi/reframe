package com.outerframe.atlas;

import java.util.*;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

import static com.outerframe.atlas.Requirements.isNumber;

/** Item rules for the test route planner. The in-game atlas uses only skills and quests. */
final class RouteItems {
    private static final int MAX_ALTERNATIVES = 3;

    /** {@code "556=3&&554=1"}: all needed; {@code "1706=1||1708=1"}: alternatives. {@code itemNames} may return null. */
    static List<String> items(String column, IntFunction<String> itemNames) {
        // A blank column has no alternatives: no lines.
        var lines = new ArrayList<String>();
        for (String all : ItemSnapshot.ALL.split(column)) {
            var alternatives = new LinkedHashSet<String>();
            int quantity = 1;
            for (String alternative : ItemSnapshot.ANY.split(all)) {
                var parts = alternative.trim().split("=");
                if (parts[0].isEmpty()) {
                    continue;
                }
                if (parts.length > 1) {
                    try {
                        quantity = Integer.parseInt(parts[1].trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
                alternatives.add(itemName(parts[0].trim(), itemNames));
            }
            if (alternatives.isEmpty()) {
                continue;
            }
            var names = new ArrayList<String>(alternatives);
            String text = String.join(" or ", names.subList(0, Math.min(MAX_ALTERNATIVES, names.size())));
            if (names.size() > MAX_ALTERNATIVES) {
                text += " or others";
            }
            lines.add(quantity > 1 ? quantity + " × " + text : text);
        }
        return lines;
    }

    static String itemName(String token, IntFunction<String> itemNames) {
        String name = isNumber(token) ? itemNames.apply(Integer.parseInt(token)) : null;
        // Charged variants such as "Amulet of glory(4)" collapse into one entry.
        return name == null ? "Item " + token : name.replaceFirst("\\s*\\(\\d+\\)$", "");
    }

    static List<Integer> itemIds(String column) {
        return Arrays.stream(column.split("&&|\\|\\|")).map(token -> token.split("=")[0].trim())
            .filter(Requirements::isNumber).map(Integer::parseInt).collect(Collectors.toList());
    }

    /** Each item a column names, with the most of it any part asks for ("563=3&&556" adds 563: 3, 556: 1), into {@code most}. */
    static void itemAmounts(String column, Map<Integer, Long> most) {
        for (String token : column.split("&&|\\|\\|")) {
            String[] parts = token.split("=");
            if (isNumber(parts[0].trim())) {
                long n = parts.length > 1 && parts[1].trim().matches("\\d{1,12}") ? Long.parseLong(parts[1].trim()) : 1;
                most.merge(Integer.parseInt(parts[0].trim()), n, Math::max);
            }
        }
    }
}

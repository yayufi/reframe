package com.outerframe.atlas;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import net.runelite.api.coords.WorldPoint;

/**
 * The alphabetical picker can point into a real map without registering another
 * chart. Positions here are already projected, including the displayed floor.
 */
final class QuickSearch {
    @RequiredArgsConstructor
    static final class Target {
        final BaseMap map;
        final WorldPoint position; // null to open the whole map
        final boolean highlightIcon;
    }

    final Map<String, Target> entries = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    QuickSearch(Iterable<BaseMap> charts) {
        for (var map : charts) entries.putIfAbsent(map.name, new Target(map, null, false));
        if (entries.containsKey("The Abyss")) entries.putIfAbsent("Abyss", entries.get("The Abyss"));
    }

    // Match exact game labels rather than depending on fuzzy search order or the player's location.
    private static final Map<String, String> PLACES = Map.ofEntries(
        Map.entry("Barrows", "Barrows crypts"),
        Map.entry("Blast Furnace", "Blast Furnace"),
        Map.entry("Corporeal Beast", "Corporeal Beast's lair"),
        Map.entry("Jaldraocht Pyramid", "Jaldraocht Pyramid"),
        Map.entry("Key Master", "Cerberus's Lair"),
        Map.entry("Lizardman Temple", "Lizardman Temple"),
        Map.entry("Puro-puro", "Puro-Puro"),
        Map.entry("The Nightmare", "Nightmare of Ashihama"),
        Map.entry("Zalcano", "Zalcano")
    );

    void label(BaseMap map, String name, WorldPoint drawn) {
        String title = PLACES.get(name);
        if ("Stronghold of Security".equals(map.name)) {
            switch (name) {
                case "Famine": title = "Stronghold of Security - Level 2"; break;
                case "Pestilence": title = "Stronghold of Security - Level 3"; break;
                case "Cradle of Life": title = "Stronghold of Security - Level 4"; break;
            }
        }
        if (title != null) add(title, map, drawn, false);
    }

    // Use the original landmark name, before map names or nearby towns are appended.
    private static final Set<String> DUNGEONS = Set.of(
        "Abandoned Mine", "Ape Atoll Dungeon", "Brimhaven Agility Arena", "Brimhaven Dungeon",
        "Catacombs of Kourend", "Chambers of Xeric", "Chasm of Fire", "Edgeville Dungeon",
        "Forthos Dungeon", "Giants' Foundry", "Iorwerth Dungeon", "Isle of Souls Dungeon",
        "Kalphite Lair", "Karuulm Slayer Dungeon", "King Black Dragon Lair", "Klenter's Pyramid",
        "Kraken Cove", "Lighthouse basement", "Lumbridge Swamp Caves", "Observatory Dungeon", "Ogre Enclave",
        "Quidamortem Cave", "Revenant Caves", "Skavid Caves", "Smoke Dungeon", "Sophanem Dungeon",
        "Taverley Dungeon", "Temple of Ikov", "Theatre of Blood", "Tombs of Amascut",
        "Tree Gnome Village Dungeon", "Underground Pass", "Wilderness Slayer Cave", "Witchaven Dungeon"
    );
    private static final Set<String> MINIGAMES = Set.of(
        "Barbarian Assault", "Burthorpe Games Room", "Fishing Trawler", "Hallowed Sepulchre",
        "Mage Training Arena", "Pyramid Plunder", "Rogues' Den", "Sorceress's Garden", "Temple Trekking",
        "TzHaar Fight Cave"
    );

    void landmark(String category, String name, MapData.Icon icon, Poi.Link exit, WorldPoint landing) {
        if ("Dungeon".equals(category) && DUNGEONS.contains(name)) {
            if (icon.map.id != BaseMap.SURFACE && !"Prifddinas".equals(icon.map.name)) return;
            if ("Lighthouse basement".equals(name)) name = "Lighthouse Dungeon";
            // Prefer the same verified landing as clicking the door (including corrected ToA).
            // A dungeon without an official interior gets the entrance itself.
            // The packed Chasm of Fire link points at Shayzien Crypts. Keep its surface icon.
            if (exit != null && exit.map.id != BaseMap.SURFACE && !"Chasm of Fire".equals(name)
                    && add(name, exit.map, landing, false)) return;
            if ("Underground Pass".equals(name) && icon.drawn.getX() < 2400) return; // Ardougne side
            add(name, icon.map, icon.drawn, true);
        } else if ("Minigame".equals(category)) {
            if (MINIGAMES.contains(name)) add(name, icon.map, icon.drawn, true);
            if ("The Gauntlet".equals(name) && "Prifddinas Underground".equals(icon.map.name)) {
                add(name, icon.map, icon.drawn, true);
                add("The Corrupted Gauntlet", icon.map, icon.drawn, true);
            }
            if ("Inferno".equals(name)) add("The Inferno", icon.map, icon.drawn, true);
            if ("Tears of Guthix".equals(name)) add("Tears of Guthix cave", icon.map, icon.drawn, true);
        } else if ("Bank".equals(category) && "Bank".equals(name) && "Dwarven Mines".equals(icon.map.name)
                && icon.location.getRegionID() == 14936) {
            // The settlement text is on the black margin. Use the actual Motherlode bank instead.
            add("Motherlode Mine", icon.map, icon.drawn, false);
        } else if ("Transportation".equals(category) && "Portal: Temple of the Eye".equals(name)) {
            add("Guardians of the Rift", icon.map, icon.drawn, true);
        }
    }

    // Only the outside end of these physical entrances is useful. Never open a private chart.
    private static final Set<String> ENTRANCES = Set.of(
        "Brine Rat Cavern", "Cerberus's Lair", "Daeyalt Essence mine", "Dorgesh-Kaan South Dungeon",
        "Elemental Workshop", "Enakhra's Temple", "Jatizso mine", "Keldagrim Rat Pits",
        "Lighthouse Dungeon", "Meiyerditch Laboratories", "Myreque Hideout (Canifis)",
        "Myreque Hideout (Meiyerditch)", "Shadow Dungeon", "Trollweiss Dungeon", "Ungael Laboratory",
        "Water Ravine Dungeon", "Waterfall Dungeon"
    );

    void entrances(LocalMapIndex index) {
        var in = QuickSearch.class.getResourceAsStream("data/extra-entrances.tsv");
        if (in == null) return;
        try {
            RouteFiles.rows(in, 8, row -> {
                var child = index.catalog.byId(Integer.parseInt(row[4]));
                if (child == null || child.isStandard() || !ENTRANCES.contains(child.getName())) return;
                var parent = index.maps.byId(Integer.parseInt(row[0]));
                if (parent == null) return;
                var chart = index.catalog.byId(parent.id);
                if (chart == null || !parent.name.equals(chart.getName())) return;
                var door = new WorldPoint(Integer.parseInt(row[1]), Integer.parseInt(row[2]), Integer.parseInt(row[3]));
                if (chart.contains(door.getX(), door.getY())) add(child.getName(), parent, door, false);
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private boolean add(String title, BaseMap map, WorldPoint at, boolean highlight) {
        if (at == null || map.maps.byId(map.id) != map || !map.contains(at.getX(), at.getY())
                || map.maps.local.source(map.id, at.getX(), at.getY(), at.getPlane()) == null) return false;
        entries.putIfAbsent(title, new Target(map, at, highlight));
        return true;
    }
}

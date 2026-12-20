package com.outerframe.atlas;

import java.awt.Color;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.events.PluginMessage;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;

public class MarkersBridgeTest
{
    private static final String ROUTE = "outerframe-route";
    private static final String HEAD = "outerframe-route-text";
    private static final WorldPoint START = new WorldPoint(3200, 3200, 0);

    private static void assertMessage(PluginMessage message, String name, Map<String, Object> data)
    {
        assertEquals("hd-world-markers", message.getNamespace());
        assertEquals(name, message.getName());
        assertEquals(data, message.getData());
    }

    @Test
    public void groundMessagesShareOneOwnerAndRetainTheirGeometry()
    {
        var tile = new MarkersBridge.Tile(START, Color.YELLOW, "Start");
        assertMessage(MarkersBridge.tiles(List.of(tile)), "tiles", Map.of(
            "owner", ROUTE, "tiles", List.of(Map.of("point", START, "color", Color.YELLOW,
                "fill", new Color(255, 255, 0, 50), "width", 2, "label", "Start"))));

        var walk = List.of(START, new WorldPoint(3201, 3200, 0));
        assertMessage(MarkersBridge.lines(List.of(walk), List.of(Color.GREEN), List.of(3), 2),
            "lines", Map.of("owner", ROUTE, "lines", List.of(Map.of(
                "points", walk, "color", Color.GREEN, "arrows", 3, "width", 2))));
        assertMessage(MarkersBridge.clear(), "clear", Map.of("owner", ROUTE));
    }

    @Test
    public void headTextIsRemovedSeparatelyFromTheGroundRoute()
    {
        Player player = mock(Player.class);
        assertMessage(MarkersBridge.head("Walk", Color.WHITE, player), "texts", Map.of(
            "owner", HEAD, "texts", List.of(Map.of("text", "Walk", "color", Color.WHITE, "player", player))));
        assertMessage(MarkersBridge.head(null, null, null), "texts", Map.of("owner", HEAD, "texts", List.of()));
    }

    @Test
    public void clearingBothOwnersLeavesReimaginedWorldMapIntact()
    {
        var upstream = Set.of("hd-map-reforged-route", "hd-map-reforged-route-text");
        var active = new java.util.HashSet<>(upstream);
        active.add(ROUTE);
        active.add(HEAD);
        active.remove(MarkersBridge.clear().getData().get("owner"));
        active.remove(MarkersBridge.head(null, null, null).getData().get("owner"));
        assertEquals(upstream, active);
    }
}

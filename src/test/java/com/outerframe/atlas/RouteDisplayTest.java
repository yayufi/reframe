package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import com.outerframe.OuterFrameConfig.RouteStyle;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.events.PluginMessage;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Actual HD World Markers messages, without loading either plugin or running a search. */
public class RouteDisplayTest {
    private final Client client = mock(Client.class);
    private final OuterFrameConfig settings = mock(OuterFrameConfig.class, CALLS_REAL_METHODS);
    private final List<PluginMessage> messages = new ArrayList<>();
    private final EventBus bus = new EventBus();
    private final PluginManager plugins = mock(PluginManager.class);
    private final RouteFeature feature = new RouteFeature(client, mock(ConfigManager.class), null, bus, null, plugins, null);

    @Before
    public void activeRoute() {
        Plugin hd = mock(Plugin.class);
        when(hd.getName()).thenReturn(MarkersBridge.PLUGIN_NAME);
        when(plugins.getPlugins()).thenReturn(List.of(hd));
        when(plugins.isPluginEnabled(hd)).thenReturn(true);
        bus.register(PluginMessage.class, messages::add, 0);
        feature.config.bind(settings);
        int start = Tiles.pack(3222, 3218, 0), end = Tiles.pack(3223, 3218, 0);
        var step = new Route.Step(Route.Step.Kind.WALK, new int[]{start, end}, null, null,
            1, new int[0], List.of(), null, Route.Said.NONE);
        feature.start = start;
        feature.ahead = new Route(Route.Outcome.FOUND, List.of(step), 1, end, end, false, false, 2);
        feature.show(feature.ahead);
    }

    @Test
    public void hideClearsBothOwnersOnceAndKeepsTheRouteForTheMapAndReenable() {
        assertTrue(feature.config.routeGame());
        feature.updateHdTiles(feature.start);
        assertTrue(feature.sentTiles);
        feature.head("Climb", Color.WHITE, mock(Player.class));
        messages.clear();
        Route active = feature.ahead;

        when(settings.routeGame()).thenReturn(false);
        feature.displayChanged();
        assertEquals(List.of(MarkersBridge.head(null, null, null), MarkersBridge.clear()), messages);
        assertNull(feature.sentHead);
        assertFalse(feature.sentTiles);
        messages.clear();

        // A late tick, a pending update and a scene frame must not resurrect the route.
        feature.onClientTick(null);
        feature.updateHdTiles(feature.start);
        feature.new GameOverlay().render(null);
        verify(client, never()).getLocalPlayer();
        assertTrue(messages.isEmpty());
        assertSame(active, feature.ahead);
        assertSame(active, feature.drawn);

        when(settings.routeGame()).thenReturn(true);
        feature.displayChanged();
        assertTrue(feature.sentTiles);
        assertSame(active, feature.sentAhead);
        assertTrue(messages.stream().anyMatch(message -> "tiles".equals(message.getName())));
    }

    @Test
    public void restylesStationaryRouteAndRemovesOldLinesOnReturningToTiles() {
        when(settings.routeStyle()).thenReturn(RouteStyle.TILES);
        feature.updateHdTiles(feature.start);
        messages.clear();
        feature.updateHdTiles(feature.start);
        assertTrue(messages.isEmpty());

        when(settings.routeStyle()).thenReturn(RouteStyle.ARROWS);
        when(settings.routeColor()).thenReturn(Color.CYAN);
        feature.displayChanged();
        var points = List.of(RouteFeature.worldPoint(feature.start), RouteFeature.worldPoint(feature.ahead.target));
        assertTrue(messages.contains(MarkersBridge.lines(List.of(points), List.of(Color.CYAN),
            List.of(RouteFeature.ARROW_EVERY), feature.config.routeLineWidth())));
        messages.clear();

        when(settings.routeStyle()).thenReturn(RouteStyle.TILES);
        feature.displayChanged();
        assertTrue(messages.contains(MarkersBridge.lines(List.of(), List.of(), List.of(), feature.config.routeLineWidth())));
        assertTrue(messages.contains(MarkersBridge.tiles(List.of(feature.hdTile(feature.start, 1, Color.CYAN),
            feature.hdTile(feature.ahead.target, 1, Color.CYAN)))));
    }
}

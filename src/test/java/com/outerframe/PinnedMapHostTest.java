package com.outerframe;

import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.runelite.client.config.ConfigDescriptor;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.Keybind;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class PinnedMapHostTest
{
    private final PinnedMapHost.Window window = mock(PinnedMapHost.Window.class);
    private final AtomicInteger opened = new AtomicInteger();
    private final PinnedMapHost host = new PinnedMapHost(() ->
    {
        assertTrue(EventQueue.isDispatchThread());
        opened.incrementAndGet();
        return window;
    }, false);

    private static void flush() throws Exception
    {
        EventQueue.invokeAndWait(() -> {});
    }

    @Test
    public void lifecycleAndPosition() throws Exception
    {
        Frame game = Frame.fit(1492, 916, 302, -150);
        Rectangle bounds = new Rectangle(665, 56, 765, 503);
        Dimension canvas = new Dimension(1492, 916);
        host.layout(game);
        flush();
        assertEquals(0, opened.get());
        host.configure(true);
        flush();
        assertEquals(1, opened.get());
        for (int i = 0; i < 100; ++i)
        {
            host.layout(game);
        }
        flush();
        verify(window).syncFrame(bounds, canvas, PinnedMapHost.Mode.CLASSIC);
        verifyNoMoreInteractions(window);
        host.configure(true);
        flush();
        verify(window, times(2)).syncFrame(bounds, canvas, PinnedMapHost.Mode.CLASSIC);
        host.layout(null);
        flush();
        verify(window).syncFrame(null, null, null);
        host.layout(game);
        flush();
        verify(window, times(3)).syncFrame(bounds, canvas, PinnedMapHost.Mode.CLASSIC);
        assertEquals(1, opened.get());
        host.configure(false);
        flush();
        verify(window).stop();
        host.close();
        flush();
        verifyNoMoreInteractions(window);
    }

    @Test
    public void waitForUsableLayoutAndCancelQueuedOpen() throws Exception
    {
        host.configure(true);
        flush();
        assertEquals(0, opened.get());
        EventQueue.invokeAndWait(() ->
        {
            host.layout(Frame.fit(1920, 1080, 0, 0));
            host.close();
        });
        flush();
        assertFalse(host.enabled());
        assertEquals(0, opened.get());
        verifyNoInteractions(window);
    }

    @Test
    public void onlySimpleMapSettingsAreExposed()
    {
        OuterFrameConfig defaults = new OuterFrameConfig() {};
        ConfigManager manager = mock(ConfigManager.class);
        when(manager.getConfigDescriptor(defaults)).thenCallRealMethod();
        ConfigDescriptor desc = manager.getConfigDescriptor(defaults);
        assertEquals("outerframe", desc.getGroup().value());
        var sections = List.copyOf(desc.getSections());
        assertEquals(5, sections.size());
        assertEquals("generalSettings", sections.get(0).getKey());
        assertEquals("General Settings", sections.get(0).getSection().name());
        assertFalse(sections.get(0).getSection().closedByDefault());
        assertEquals("fixedStyleOptions", sections.get(1).getKey());
        assertEquals("Fixed-style Options", sections.get(1).getSection().name());
        assertEquals("map", sections.get(2).getKey());
        assertEquals("Map Options", sections.get(2).getSection().name());
        assertEquals("mapPanelLayout", sections.get(3).getKey());
        assertEquals("Docked Map", sections.get(3).getSection().name());
        assertEquals("extraPanels", sections.get(4).getKey());
        assertEquals("Overlay Panels", sections.get(4).getSection().name());
        sections.stream().skip(1).forEach(s -> assertTrue(s.getSection().closedByDefault()));
        Set<String> keys = new HashSet<>();
        Map<String, List<String>> visible = new HashMap<>();
        for (var field : desc.getItems())
        {
            ConfigItem item = field.getItem();
            assertTrue(item.keyName(), keys.add(item.keyName()));
            if (!item.hidden())
            {
                visible.computeIfAbsent(item.section(), k -> new ArrayList<>()).add(item.keyName());
            }
        }
        assertEquals(Map.of(
            "generalSettings", List.of("preset", "percent", "frameStyle", "scaleSpacing", "dx", "dy", "background",
                "bankSpacing", "topPanel", "transparentBar", "showVirtualLevels", "xpTimeout"),
            "fixedStyleOptions", List.of("largeBank", "allowChatMinimization"),
            "map", List.of(OuterFrameConfig.MAP_OPT_IN, "mapHotkey", "globeExpands", "fullScreenDefault",
                "zoomSpacing", "defaultZoom", "routeNote"),
            "mapPanelLayout", List.of("pinMapStrip", "verticalMap", "invertMapSide",
                "mapGap", "fillGap", "fillPanelCorners", "mapSizing", "lockMapSize"),
            "extraPanels", List.of("leftPanel", "rightPanel", "bottomPanel", "clearViewPanel",
                "panelBackground")),
            visible);
        assertTrue(keys.contains("routeStyle"));
        assertFalse(keys.contains("routeHeading"));
        assertTrue(keys.contains(OuterFrameConfig.BACKGROUND));
        assertFalse(keys.contains("guard"));
        assertFalse(keys.contains("resetMap"));
        assertFalse(keys.contains("mapLocked"));
        assertFalse(keys.contains("fullMapBounds"));
        assertFalse(keys.contains("mapParty"));
        assertFalse(keys.contains("hdMinimap"));
        assertFalse(keys.contains("turnWithCamera"));
        assertFalse(keys.contains("sidebar"));
        assertFalse(keys.contains("routePlanner"));
        assertFalse(keys.contains("routeShiftClick"));
        assertTrue(defaults.routeGame());
        assertFalse(defaults.routeMinimap());
        assertEquals(OuterFrameConfig.RouteStyle.TILES, defaults.routeStyle());
        assertFalse(defaults.pinnedMap());
        assertFalse(defaults.showMapPanel());
        assertEquals(Keybind.NOT_SET, defaults.mapHotkey());
        assertEquals(OuterFrameConfig.Preset.CLASSIC, defaults.preset());
        assertEquals(-2, OuterFrameConfig.Preset.OFF.percent);
        assertEquals(0, defaults.mapGap());
        assertEquals(OuterFrameConfig.MapSizing.FIT, defaults.mapSizing());
        assertFalse(defaults.verticalMap());
        assertFalse(defaults.invertMapSide());
        assertTrue(defaults.topPanel());
        assertTrue(defaults.transparentBar());
        assertTrue(defaults.showVirtualLevels());
        assertEquals(12, defaults.xpTimeout());
        assertFalse(keys.contains("outsideHud"));
        assertEquals(OuterFrameConfig.FrameStyle.NATIVE, defaults.frameStyle());
        assertTrue(defaults.largeBank());
        assertFalse(defaults.allowChatMinimization());
        assertFalse(defaults.leftPanel());
        assertFalse(defaults.rightPanel());
        assertTrue(defaults.clearViewPanel());
        assertEquals(OuterFrameConfig.PanelBackground.DEFAULT, defaults.panelBackground());
        assertFalse(keys.contains("panelStone"));
        assertFalse(defaults.bottomPanel());
        assertFalse(defaults.fillGap());
        assertFalse(defaults.fillPanelCorners());
        assertFalse(defaults.lockMapSize());
        assertFalse(keys.contains("includeMapInScreenshots"));
        assertFalse(keys.contains("mapSnap"));
        assertFalse(keys.contains("customMapWidth"));
        assertFalse(keys.contains("customMapHeight"));
        assertTrue(keys.contains("mapHorizontalBounds"));
        assertTrue(keys.contains("mapVerticalBounds"));
        assertEquals("", defaults.mapHorizontalBounds());
        assertEquals("", defaults.mapVerticalBounds());
        assertTrue(defaults.globeExpands());
        assertFalse(defaults.fullScreenDefault());
        assertEquals(OuterFrameConfig.Snap.BOTTOM, OuterFrameConfig.Snap.from(defaults));
    }
}

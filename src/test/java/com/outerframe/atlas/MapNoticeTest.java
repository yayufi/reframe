package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static java.awt.event.MouseEvent.*;
import static org.junit.Assert.*;

public class MapNoticeTest {
    static final WorldPoint RAID = new WorldPoint(3279, 5238, 0);
    static final WorldPoint DOOR = new WorldPoint(1233, 3573, 0);
    static final MapContext CHAMBERS = new MapContext("Chambers of Xeric", null, false, false, 0, DOOR, DOOR);
    static final MapContext HOME = new MapContext("Player-owned house", null, false, true, -1, null, null);
    static final MapContext GAUNTLET = new MapContext("The Corrupted Gauntlet", "View Gauntlet Map", true, false,
        34, new WorldPoint(3224, 12505, 0), new WorldPoint(2239, 3384, 0));

    private static BaseMaps maps() {
        return new BaseMaps(List.of(
            new BaseMap(0, "Gielinor Surface", 1000, 2000, 4000, 4000, 3200, 3200, 0),
            new BaseMap(34, "Prifddinas Underground", 3000, 12000, 3500, 13000, 3200, 12500, 34)));
    }

    private static void onDock(Consumer<MapScreen> test) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen s = new MapScreen(null, new OuterFrameConfig() {}, () -> WorldData.NONE);
            try {
                s.sidebar.setExpanded(true);
                s.view.setSize(501, 306);
                s.view.setMaps(maps());
                s.setRouteClear(() -> fail("Browsing should preserve a route"));
                test.accept(s);
                assertTrue(s.clearRoute.isVisible());
            } finally { s.stop(); }
        });
    }

    private static void rightClick(MapView v) {
        for (int id : new int[]{MOUSE_PRESSED, MOUSE_RELEASED}) {
            MouseEvent event = new MouseEvent(v, id, 123, id == MOUSE_PRESSED ? BUTTON3_DOWN_MASK : 0,
                60, 60, 1, false, BUTTON3);
            v.dispatchEvent(event);
            assertTrue(event.isConsumed());
        }
    }

    @Test public void browseButtonAndRightClickUseTheSameDoorAndRestoreTheNotice() throws Exception {
        onDock(s -> {
            MapView v = s.view;
            MapSidebar bar = s.sidebar;
            v.setPlayer(RAID, CHAMBERS);
            for (boolean mouse : new boolean[]{false, true}) {
                assertTrue(v.noticeVisible());
                assertEquals("View Entrance", bar.browse.getText());
                assertEquals(MapSidebar.SKY, bar.browse.getForeground());
                assertEquals("BROWSE", bar.browse.glyph);
                assertFalse(bar.floor.isEnabled() || bar.zoomIn.isEnabled() || bar.down.isEnabled());
                assertTrue(bar.region.isEnabled());
                if (mouse) rightClick(v);
                else bar.browse.doClick(0);
                assertFalse(v.following);
                assertSame(v.maps.surface(), v.map);
                assertEquals(1233.5, v.centerX, 0);
                assertEquals(3573.5, v.centerY, 0);
                assertFalse(bar.browse.isVisible());
                assertEquals("Reset Zoom", bar.resetZoom.getText());
                assertTrue(bar.resetZoom.isEnabled());
                assertEquals(MapSidebar.PAPER, bar.resetZoom.getForeground());
                assertNull(bar.resetZoom.glyph);
                assertTrue(bar.zoomIn.isEnabled());
                s.search.setText("Varrock");
                bar.resetZoom.doClick(0);
                assertEquals("Varrock", s.search.getText());
                assertFalse(v.following);
                assertEquals(v.playerZoom(), v.zoom, 0);
                assertEquals(1233.5, v.centerX, 0);
                v.centerAction.run();
                assertEquals("", s.search.getText());
            }
        });
    }

    @Test public void unknownPortalOpensOverviewAndSearchRemainsIndependent() throws Exception {
        onDock(s -> {
            MapView v = s.view;
            v.setPlayer(RAID, HOME);
            assertEquals("Welcome home.", MapNotice.title(v.context));
            assertEquals("View Gielinor", s.sidebar.browse.getText());
            s.sidebar.browse.doClick(0);
            assertEquals(2500, v.centerX, 0);
            assertEquals(3000, v.centerY, 0);
            v.centerAction.run();
            s.openMap(v.maps.byId(34));
            assertEquals(34, v.map.id);
            assertFalse(v.following);
            v.panBy(10, 12);
            double x = v.centerX, y = v.centerY, z = v.zoom;
            v.browseOnExpand();
            assertEquals(34, v.map.id);
            assertEquals(x, v.centerX, 0);
            assertEquals(y, v.centerY, 0);
            assertEquals(z, v.zoom, 0);
            v.centerOnPlayer();
            assertTrue(v.noticeVisible());
        });
    }

    @Test public void realExpandButtonOpensSurfaceWhileViewEntranceOpensLobby() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (var d = new OnDemandWindowTest.Desktop()) {
                d.prefs.pinned = true;
                d.sync();
                MapScreen s = d.screen;
                MapView v = s.view;
                v.setMaps(maps());
                v.setPlayer(new WorldPoint(1979, 5669, 1), GAUNTLET);
                s.sidebar.browse.doClick(0);
                assertEquals(34, v.map.id);
                assertEquals(3224.5, v.centerX, 0);
                assertEquals(12505.5, v.centerY, 0);
                v.centerAction.run();
                assertTrue(v.noticeVisible());
                s.sidebar.window.doClick(0);
                assertTrue(d.host.maximised);
                assertFalse(v.noticeVisible());
                assertSame(v.maps.surface(), v.map);
                assertEquals(2239.5, v.centerX, 0);
                d.host.escape();
                assertTrue(v.noticeVisible());
                v.setPlayer(null, null);
                assertFalse(v.noticeVisible());
                v.setPlayer(new WorldPoint(3200, 3150, 0), null);
                assertTrue(v.following);
                assertEquals(3200.5, v.centerX, 0);
                assertEquals("Zoom", s.sidebar.resetZoom.getText());
                assertFalse(s.sidebar.resetZoom.isEnabled());
                assertFalse(s.sidebar.browse.isVisible());
            }
        });
    }

    private static BufferedImage render(MapView v, int width, int height) {
        v.setSize(width, height);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try { v.paint(g); } finally { g.dispose(); }
        return image;
    }

    @Test public void threeDistinctCleanRingsRenderWithoutMapTilesOrClickableMarkers() throws Exception {
        onDock(s -> {
            var v = s.view;
            var stamps = new java.util.HashSet<Integer>();
            for (MapContext c : List.of(CHAMBERS, HOME, GAUNTLET)) {
                v.setPlayer(RAID, c);
                BufferedImage image = render(v, 501, 306);
                stamps.add(Arrays.hashCode(image.getRGB(210, 86, 80, 80, null, 0, 80)));
                for (int sign : new int[]{-1, 1}) {
                    assertEquals(0xffe5a432, image.getRGB(250 + sign * 225, 126));
                    assertEquals(0xffab8755, image.getRGB(250 + sign * 60, 126));
                }
                render(v, 168, 82);
                render(v, 115, 301);
                assertNull(v.centerButton);
                assertNull(v.playerArrow);
                assertTrue(v.controls.isEmpty());
            }
            assertEquals(3, stamps.size());
        });
    }
}

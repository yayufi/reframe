package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.util.List;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.*;

/** Actual sidebar actions with local map data and no game session. */
public class MyFloorTest {
    private static MapScreen create() {
        MapScreen screen = new MapScreen(null, new OuterFrameConfig() {}, () -> WorldData.NONE);
        new BigWindow(null, screen);
        screen.setSize(828, 340);
        screen.sidebar.setExpanded(true);
        screen.doLayout();
        return screen;
    }

    @Test
    public void returnsToDrawnFloorWithoutMovingTheMapOrClearingTheRoute() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                MapView view = screen.view;
                BaseMap map = new BaseMap(BaseMap.SURFACE, "Test", 3000, 3000, 3400, 3400, 3200, 3200, BaseMap.SURFACE);
                view.maps = new BaseMaps(List.of(map));
                view.map = map;
                // The player walks on floor 2, but this tile is drawn on floor 1.
                view.maps.regions.tileFloors.put(RegionTable.tileKey(3222, 3218, 2), ((map.id + 2) << 2) | 1);
                view.setFollowing(false);
                WorldPoint player = new WorldPoint(3222, 3218, 2);
                view.setPlayer(player);
                assertEquals(1, view.shown(player).getPlane());
                view.setPlane(3);
                view.centerX = view.targetX = 3111.5;
                view.centerY = view.targetY = 3155.5;
                view.zoom = view.targetZoom = 2.5;
                screen.setRouteClear(() -> fail("Changing floor cleared the route"));
                screen.sidebar.sync();
                assertTrue(screen.sidebar.floor.isEnabled());
                screen.sidebar.floor.doClick(0);
                assertEquals(1, view.plane);
                assertSame(map, view.map);
                assertFalse(view.following);
                assertEquals(3111.5, view.centerX, 0);
                assertEquals(3155.5, view.centerY, 0);
                assertEquals(2.5, view.zoom, 0);
                assertEquals(view.centerX, view.targetX, 0);
                assertEquals(view.centerY, view.targetY, 0);
                assertEquals(view.zoom, view.targetZoom, 0);
                assertTrue(screen.clearRoute.isVisible());
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void usesThePlayerFloorAtClickTimeAndPreservesTracking() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                MapView view = screen.view;
                view.setFollowing(false);
                view.setPlayer(new WorldPoint(3222, 3218, 1));
                view.setPlane(3);
                screen.sidebar.sync();
                view.setPlayer(new WorldPoint(3222, 3218, 2));
                screen.sidebar.floor.doClick(0);
                assertEquals(2, view.plane);
                assertFalse(view.following);

                view.setFollowing(true);
                view.setPlane(3);
                screen.sidebar.sync();
                screen.sidebar.floor.doClick(0);
                assertEquals(2, view.plane);
                assertTrue(view.following);
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void unknownPlayerDisablesTheButtonAndEvenAStaleClickIsHarmless() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                MapView view = screen.view;
                view.setFollowing(false);
                view.setPlayer(new WorldPoint(3222, 3218, 1));
                view.setPlane(3);
                screen.sidebar.sync();
                assertTrue(screen.sidebar.floor.isEnabled());
                view.setPlayer(null);
                screen.sidebar.floor.doClick(0);
                assertEquals(3, view.plane);
                screen.sidebar.sync();
                assertFalse(screen.sidebar.floor.isEnabled());
                screen.sidebar.floor.doClick(0);
                assertEquals(3, view.plane);
                assertFalse(view.following);
            } finally {
                screen.stop();
            }
        });
    }
}

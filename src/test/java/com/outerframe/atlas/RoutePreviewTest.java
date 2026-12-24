package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

import static org.junit.Assert.*;

public class RoutePreviewTest {
    private static final WorldPoint START = new WorldPoint(3200, 3200, 0);
    private static final WorldPoint GOAL = START.dx(12);

    private static BufferedImage render(MapView view, RoutePreview route, List<WorldPoint> remaining, int first) {
        view.setPlayer(remaining.get(first));
        route.set(GOAL, new ShortestPathBridge.Line(remaining, first, true));
        var image = new BufferedImage(view.width(), view.height(), BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try { route.paint(g, view); } finally { g.dispose(); }
        assertNotNull(view.routeFlag);
        return image;
    }

    private static boolean painted(MapView view, BufferedImage image, WorldPoint tile) {
        int x = (int) Math.round(view.screenX(tile.getX() + .5));
        int y = (int) Math.round(view.screenY(tile.getY() + .5));
        return image.getRGB(x, y) != 0;
    }

    @Test public void sameDestinationDropsWalkedTilesAndReplacesTheLineWithoutBridgingTransfers() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var view = new MapView(null, new OuterFrameConfig() {});
            try {
                view.setSize(600, 350);
                view.setMaps(new BaseMaps(List.of(
                    new BaseMap(0, "Surface", 2700, 2700, 3800, 3800, 3200, 3200, 0))));
                view.setPlayer(START);
                view.setFollowing(false);
                view.jumpOrAnimate(true, 3200.5, 3200.5, 3);
                var route = new RoutePreview();
                var straight = new ArrayList<WorldPoint>();
                for (int i = 0; i <= 12; i++) straight.add(START.dx(i));
                var initial = render(view, route, straight, 0);
                assertTrue(painted(view, initial, START.dx(2)));

                var moved = render(view, route, straight, 4);
                assertFalse(painted(view, moved, START.dx(2)));
                assertTrue(painted(view, moved, START.dx(7)));

                var detour = new ArrayList<WorldPoint>();
                for (int i = 4; i <= 12; i++) detour.add(START.dx(i).dy(3));
                detour.addAll(List.of(GOAL.dy(2), GOAL.dy(1), GOAL));
                var rerouted = render(view, route, detour, 0);
                assertFalse(painted(view, rerouted, START.dx(7)));
                assertTrue(painted(view, rerouted, START.dx(7).dy(3)));

                var jump = render(view, route, List.of(START, START.dx(1), GOAL.dx(-1), GOAL), 0);
                assertTrue(painted(view, jump, START.dx(1)));
                assertFalse(painted(view, jump, START.dx(7)));
            } finally {
                view.stop();
            }
        });
    }
}

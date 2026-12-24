package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

import static java.awt.event.MouseEvent.*;
import static org.junit.Assert.*;

public class RouteArrowTest {
    private static final WorldPoint HERE = new WorldPoint(3200, 3200, 0);
    private static final WorldPoint EAST = new WorldPoint(3400, 3200, 0);

    private static void onMap(BiConsumer<MapView, RoutePreview> run) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var screen = new MapScreen(null, new OuterFrameConfig() {});
            try {
                var view = screen.view;
                view.setSize(600, 350);
                view.setMaps(new BaseMaps(List.of(
                    new BaseMap(0, "Surface", 2700, 2700, 3800, 3800, 3200, 3200, 0),
                    new BaseMap(900, "Cave", 3400, 8900, 3600, 9200, 3500, 9000, 900))));
                view.setPlayer(HERE);
                view.jumpToPlayer();
                view.router = point -> fail("Unexpected new route");
                view.routeClear = () -> fail("Unexpected clear");
                run.accept(view, new RoutePreview());
            } finally {
                screen.stop();
            }
        });
    }

    private static BufferedImage paint(MapView view, RoutePreview preview) {
        var image = new BufferedImage(view.width(), view.height(), BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            preview.paint(g, view);
            view.paintPlayer(g);
            view.paintControls(g);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static Point destination(MapView view, RoutePreview preview, WorldPoint goal) {
        preview.set(goal, new ShortestPathBridge.Line(List.of(HERE, goal), 0, true));
        var frame = paint(view, preview);
        var arrow = view.routeArrow;
        assertNotNull(arrow);
        assertEquals(goal, arrow.location);
        var bounds = arrow.shape.getBounds();
        Point middle = new Point((int) bounds.getCenterX(), (int) bounds.getCenterY());
        assertSame(arrow, view.control(middle));
        int red = 0;
        for (int x = Math.max(0, bounds.x); x < Math.min(frame.getWidth(), bounds.getMaxX()); x++) {
            for (int y = Math.max(0, bounds.y); y < Math.min(frame.getHeight(), bounds.getMaxY()); y++) {
                if (frame.getRGB(x, y) == 0xffe53c31) red++;
            }
        }
        assertTrue("Missing red destination", red > 20);
        return middle;
    }

    private static void left(MapView view, int event, Point p) {
        view.dispatchEvent(new MouseEvent(view, event, 100, event == MOUSE_PRESSED ? BUTTON1_DOWN_MASK : 0,
            p.x, p.y, 1, false, BUTTON1));
    }

    @Test public void offscreenArrowFollowsTheDestinationAndFocusRestoresTheFlag() throws Exception {
        onMap((v, route) -> {
            assertTrue(destination(v, route, HERE.dy(200)).y < 70);
            assertTrue(destination(v, route, HERE.dy(-200)).y > 280);
            assertTrue(destination(v, route, HERE.dx(-200)).x < 70);
            var point = destination(v, route, EAST);
            assertTrue(point.x > 530);
            left(v, MOUSE_PRESSED, point);
            left(v, MOUSE_RELEASED, point);
            assertFalse(v.following);
            assertEquals(3400.5, v.centerX, 0);
            assertEquals(3200.5, v.centerY, 0);
            var image = paint(v, route);
            assertNull(v.routeArrow);
            assertEquals(0xffe53c31, image.getRGB(300, 155));
        });
    }

    @Test public void centerButtonKeepsItsPositionAcrossRouteFlagsAndOtherCharts() throws Exception {
        onMap((v, route) -> {
            v.setFollowing(false);
            v.setPlayer(HERE.dy(315));
            v.jumpOrAnimate(true, 3200.5, 3200.5, 3);
            route.set(HERE.dy(11), ShortestPathBridge.Line.EMPTY);
            paint(v, route);
            assertNotNull(v.routeFlag);
            assertNotNull(v.centerButton);
            var fixed = v.centerButton.shape.getBounds();
            assertEquals(v.getWidth() / 2., fixed.getCenterX(), .5);

            v.focus(new WorldPoint(3501, 9003, 0));
            paint(v, route);
            assertNull(v.playerArrow);
            assertNotNull(v.centerButton);
            assertEquals(fixed, v.centerButton.shape.getBounds());
            var at = new Point((int) v.centerButton.shape.getCenterX(), (int) v.centerButton.shape.getCenterY());
            left(v, MOUSE_PRESSED, at);
            left(v, MOUSE_RELEASED, at);
            paint(v, route);
            assertSame(v.mapOf(v.player), v.map);
            assertTrue(v.following);
            assertNull(v.centerButton);
            assertNotNull(v.routeArrow);
        });
    }

    @Test public void differentFloorOrChartOffersAFlagThatOpensTheActualDestination() throws Exception {
        for (var goal : List.of(new WorldPoint(3205, 3208, 1), new WorldPoint(3501, 9003, 0))) {
            onMap((v, route) -> {
                var point = destination(v, route, goal);
                assertTrue(point.y > 280);
                left(v, MOUSE_PRESSED, point);
                left(v, MOUSE_RELEASED, point);
                assertSame(v.mapOf(goal), v.map);
                assertEquals(goal.getPlane(), v.plane);
                assertEquals(goal.getX() + .5, v.centerX, 0);
                assertEquals(goal.getY() + .5, v.centerY, 0);
                paint(v, route);
                assertNull(v.routeArrow);
            });
        }
    }

    @Test public void playerAndRouteRemainIndependentlyClickableOnTheSameEdge() throws Exception {
        onMap((v, route) -> {
            v.setFollowing(false);
            v.jumpOrAnimate(true, 2950.5, 3200.5, 3);
            destination(v, route, EAST);
            assertNotNull(v.playerArrow);
            assertFalse(v.playerArrow.shape.getBounds().intersects(v.routeArrow.shape.getBounds()));
            assertSame(v.playerArrow, v.control(new Point((int) v.playerArrow.shape.getCenterX(),
                (int) v.playerArrow.shape.getCenterY())));
        });
    }

    @Test public void dockButtonLeavesAnObscuredDestinationClickable() throws Exception {
        onMap((v, route) -> {
            // The tip of a flag at (60, 55) would be behind the button.
            var goal = HERE.dx(-30).dy(15);
            v.dockButton.setBounds(6, 6, 102, 36);
            var at = destination(v, route, goal);
            assertFalse(v.routeArrow.shape.intersects(v.dockButton));
            left(v, MOUSE_PRESSED, at);
            left(v, MOUSE_RELEASED, at);
            assertEquals(goal.getX() + .5, v.centerX, 0);
            assertEquals(goal.getY() + .5, v.centerY, 0);
            paint(v, route);
            assertNull(v.routeArrow);
            assertNotNull(v.routeFlag);
        });
    }

    @Test public void dockButtonSeparatesOverlappingPointersEvenOnAShortMap() throws Exception {
        onMap((v, route) -> {
            v.dockButton.setBounds(6, 6, 102, 36);
            var g = new BufferedImage(600, 350, BufferedImage.TYPE_INT_RGB).createGraphics();
            try {
                for (int[] size : new int[][]{{240, 135}, {306, 182}, {600, 350}}) {
                    v.setSize(size[0], size[1]);
                    v.setFollowing(false);
                    v.jumpOrAnimate(true, 3200.5, 3200.5, 3);
                    for (int rise = 0; rise <= 315; rise += 5) {
                        v.setPlayer(HERE.dx(-315 + rise).dy(rise));
                        route.set(HERE.dx(-318 + rise).dy(rise + 1), ShortestPathBridge.Line.EMPTY);
                        route.paint(g, v);
                        v.paintPlayer(g);
                        v.paintControls(g);
                        assertNotNull(v.playerArrow);
                        assertNotNull(v.routeArrow);
                        assertFalse(v.playerArrow.shape.getBounds().intersects(v.routeArrow.shape.getBounds()));
                        for (var c : v.controls) {
                            assertFalse(c.shape.intersects(v.dockButton));
                            var hit = new Point((int)c.shape.getCenterX(), (int)c.shape.getCenterY());
                            assertSame(v.centerButton.shape.contains(hit) ? v.centerButton : c, v.control(hit));
                        }
                        assertNotNull(v.centerButton);
                        assertFalse(v.centerButton.shape.intersects(v.dockButton));
                    }
                }
            } finally {
                g.dispose();
            }
        });
    }

    @Test public void floatingExitDoesNotCoverTheDestination() throws Exception {
        onMap((v, route) -> {
            v.cornerButtons = true;
            // (580, 47) would put the top of a regular flag under the close button.
            destination(v, route, HERE.dx(35).dy(16));
            assertFalse(v.routeArrow.shape.intersects(v.width() - 36, 0, 36, 36));
        });
    }

    @Test public void dockedArrowsAvoidTheOccupiedCornerOnEverySide() throws Exception {
        onMap((v, route) -> {
            var g = new BufferedImage(600, 350, BufferedImage.TYPE_INT_RGB).createGraphics();
            try {
                for (int[] size : new int[][]{{82, 182}, {306, 135}, {600, 350}}) {
                    int w = size[0], h = size[1];
                    v.setSize(w, h);
                    v.setFollowing(false);
                    v.jumpOrAnimate(true, 3200.5, 3200.5, 3);
                    for (Rectangle dock : List.of(new Rectangle(0, 0, 50, 48),
                        new Rectangle(w - 50, 0, 50, 48), new Rectangle(0, h - 48, 50, 48))) {
                        v.dockButton.setBounds(dock);
                        for (int rise = 0; rise <= 315; rise += 5) {
                            int dx = (dock.x == 0 ? -1 : 1) * (315 - rise);
                            int dy = (dock.y == 0 ? 1 : -1) * rise;
                            v.setPlayer(HERE.dx(dx).dy(dy));
                            route.set(HERE.dx(dx + 1).dy(dy + 1), ShortestPathBridge.Line.EMPTY);
                            route.paint(g, v);
                            v.paintPlayer(g);
                            v.paintControls(g);
                            String at = w + "x" + h + " " + dock + " " + dx + "," + dy;
                            assertNotNull(at, v.playerArrow);
                            assertNotNull(at, v.routeArrow);
                            assertNotNull(at, v.centerButton);
                            for (var c : v.controls) {
                                var bounds = c.shape.getBounds();
                                assertTrue(at + bounds, new Rectangle(w, h).contains(bounds));
                                assertFalse(at + bounds, dock.intersects(bounds));
                                var hit = new Point((int) bounds.getCenterX(), (int) bounds.getCenterY());
                                assertSame(at, v.centerButton.shape.contains(hit) ? v.centerButton : c, v.control(hit));
                            }
                            assertFalse(at, v.centerButton.shape.intersects(dock));
                            assertFalse(at, v.playerArrow.shape.getBounds().intersects(v.routeArrow.shape.getBounds()));
                        }
                    }
                }
            } finally {
                g.dispose();
            }
        });
    }

    @Test public void dockedButtonOnlyDisplacesTheCoveredMarkers() throws Exception {
        onMap((v, route) -> {
            v.setFollowing(false);
            v.setPlayer(HERE.dx(33).dy(17));
            var goal = HERE.dx(34).dy(16);
            route.set(goal, ShortestPathBridge.Line.EMPTY);
            v.dockButton.setBounds(0, 302, 50, 48);
            paint(v, route);
            assertNull(v.playerArrow);
            assertNotNull(v.routeFlag);
            v.dockButton.setBounds(550, 0, 50, 48);
            Point at = destination(v, route, goal);
            assertNotNull(v.playerArrow);
            assertFalse(v.playerArrow.shape.intersects(v.dockButton));
            assertFalse(v.routeArrow.shape.intersects(v.dockButton));
            left(v, MOUSE_PRESSED, at);
            left(v, MOUSE_RELEASED, at);
            assertEquals(goal.getX() + .5, v.centerX, 0);
            assertEquals(goal.getY() + .5, v.centerY, 0);
        });
    }

    @Test public void releasingAfterClearCannotFocusAnOldDestination() throws Exception {
        onMap((v, route) -> {
            var point = destination(v, route, EAST);
            left(v, MOUSE_PRESSED, point);
            route.set(null, ShortestPathBridge.Line.EMPTY);
            paint(v, route);
            left(v, MOUSE_RELEASED, point);
            assertNull(v.routeArrow);
            assertNull(v.control(point));
            assertTrue(v.following);
            assertEquals(3200.5, v.centerX, 0);
        });
    }

    @Test public void bottomRightDestinationBecomesClickableAndReturnsToAFlagAfterCentering() throws Exception {
        onMap((v, route) -> {
            var goal = HERE.dx(35).dy(-19);
            route.set(goal, new ShortestPathBridge.Line(List.of(HERE, goal), 0, true));
            paint(v, route);
            assertNull(v.routeArrow);
            v.cornerButtons = true;
            var at = destination(v, route, goal);
            assertFalse(v.routeArrow.shape.intersects(FloatingMapPane.reserved(v.width(), v.height(), true)));
            left(v, MOUSE_PRESSED, at);
            left(v, MOUSE_RELEASED, at);
            assertEquals(goal.getX() + .5, v.centerX, 0);
            assertEquals(goal.getY() + .5, v.centerY, 0);
            paint(v, route);
            assertNull(v.routeArrow);
        });
    }

    @Test public void routeAndYouAvoidBothButtonsWhenApproachingTogether() throws Exception {
        onMap((v, route) -> {
            var image = new BufferedImage(850, 550, BufferedImage.TYPE_INT_ARGB);
            var g = image.createGraphics();
            try {
                for (int[] size : new int[][]{{306, 182}, {600, 350}, {828, 535}}) {
                    v.setSize(size[0], size[1]);
                    v.cornerButtons = true;
                    for (int sign : new int[]{-1, 1}) {
                        for (int rise = 0; rise <= 320; rise += 4) {
                            v.setFollowing(false);
                            v.setPlayer(HERE.dx(315).dy(sign * rise));
                            v.jumpOrAnimate(true, 3200.5, 3200.5, 3);
                            var goal = HERE.dx(308).dy(sign * (rise + 3));
                            route.set(goal, ShortestPathBridge.Line.EMPTY);
                            route.paint(g, v);
                            v.paintPlayer(g);
                            v.paintControls(g);
                            assertEquals(2, v.controls.size());
                            assertNotNull(v.centerButton);
                            for (var c : v.controls) {
                                var bounds = c.shape.getBounds();
                                for (boolean lower : new boolean[]{false, true}) {
                                    assertFalse("Blocked at " + bounds, bounds.intersects(
                                        FloatingMapPane.reserved(size[0], size[1], lower)));
                                }
                                var hit = new Point((int)c.shape.getCenterX(), (int)c.shape.getCenterY());
                                assertSame(v.centerButton.shape.contains(hit) ? v.centerButton : c, v.control(hit));
                            }
                            assertFalse(v.playerArrow.shape.getBounds().intersects(v.routeArrow.shape.getBounds()));
                        }
                    }
                }
            } finally {
                g.dispose();
            }
        });
    }
}

package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;
import org.junit.Test;
import static java.awt.event.MouseEvent.*;
import static org.junit.Assert.*;

public class EdgePinTest {
    private static void onMap(Consumer<MapScreen> exercise) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = new MapScreen(null, new OuterFrameConfig() {
                @Override public int defaultZoom() { return 5; }
            });
            try {
                var v = screen.view;
                v.setSize(600, 320);
                v.setMaps(new BaseMaps(List.of(new BaseMap(0, "Surface",
                    2500, 2500, 3900, 3900, 3200, 3200, 0))));
                v.setFollowing(false);
                v.jumpOrAnimate(true, 3200.5, 3200.5, 3);
                exercise.accept(screen);
            } finally { screen.stop(); }
        });
    }

    private static void render(MapView v) {
        Graphics2D g = new BufferedImage(v.width(), v.height(), BufferedImage.TYPE_INT_ARGB).createGraphics();
        try {
            v.paintPlayer(g);
            v.paintControls(g);
        } finally { g.dispose(); }
    }

    private static void mouse(MapView v, int event, Point p, int button, int flags) {
        v.dispatchEvent(new MouseEvent(v, event, 23, flags, p.x, p.y, 1, false, button));
    }

    private static void left(MapView v, Point p, int flags) {
        mouse(v, MOUSE_PRESSED, p, BUTTON1, flags | BUTTON1_DOWN_MASK);
        mouse(v, MOUSE_RELEASED, p, BUTTON1, flags);
    }

    private static void wheel(MapView v, int x, int y, double turns) {
        v.dispatchEvent(new MouseWheelEvent(v, MOUSE_WHEEL, 23, 0, x, y, x, y,
            0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, (int) turns, turns));
    }

    private static void finishZoom(MapView v, double expected) {
        assertEquals(expected, v.targetZoom, 0);
        double x = v.centerX, y = v.centerY;
        for (int i = 0; v.animator.isRunning() && i < 60; i++) {
            v.lastStep = 0; // Advance a full animation period without relying on the wall clock.
            v.step();
            assertEquals(x, v.centerX, 0);
            assertEquals(y, v.centerY, 0);
        }
        assertFalse(v.animator.isRunning());
        assertEquals(expected, v.zoom, 0);
    }

    @Test public void offCenterWheelInBothDirectionsKeepsThePlayerOrThePannedLocationCentered() throws Exception {
        onMap(s -> {
            var v = s.view;
            v.setPlayer(new WorldPoint(3200, 3200, 0));
            for (int[] size : new int[][]{{600, 320}, {281, 481}, {1101, 701}}) {
                v.setSize(size[0], size[1]);
                v.jumpToPlayer();
                wheel(v, size[0] - 12, 15, 2);
                finishZoom(v, 1);
                wheel(v, 8, size[1] - 12, -2);
                finishZoom(v, 2);
                assertTrue(v.following);
                assertEquals(3200.5, v.centerX, 0);
                assertEquals(3200.5, v.centerY, 0);

                v.panBy(43, -18);
                v.finishPan();
                wheel(v, 5, 7, -.25);
                finishZoom(v, 2.125);
                wheel(v, size[0] - 7, 15, .25);
                finishZoom(v, 2);
                assertFalse(v.following);
            }
        });
    }

    @Test public void wheelPreservesAnInFlightFollowDestinationAndIgnoresMapNotices() throws Exception {
        onMap(s -> {
            var v = s.view;
            v.setPlayer(new WorldPoint(3200, 3200, 0));
            v.jumpToPlayer();
            // Emulate an active follow animation in a headless view.
            v.targetX += 1;
            v.targetY -= 2;
            wheel(v, 530, 45, 1);
            v.step();
            assertEquals(3201.5, v.targetX, 0);
            assertEquals(3198.5, v.targetY, 0);
            assertTrue(v.following);
            v.setPlayer(MapNoticeTest.RAID, MapNoticeTest.CHAMBERS);
            double before = v.targetZoom;
            wheel(v, 5, 7, -1);
            assertEquals(before, v.targetZoom, 0);
            v.resetLocation();
            wheel(v, 40, 260, 1);
            assertEquals(before, v.targetZoom, 0);
        });
    }

    @Test public void centerButtonRestoresTrackingSearchAndFloorWithEitherLayout() throws Exception {
        onMap(s -> {
            var v = s.view;
            s.setRouteClear(() -> fail("Center Map must preserve the route"));
            v.router = point -> fail("Center Map must not route to the terrain below it");
            for (int[] size : new int[][]{{600, 320}, {280, 480}}) {
                for (boolean folded : new boolean[]{false, true}) {
                    s.sidebar.setExpanded(!folded);
                    v.setSize(size[0], size[1]);
                    v.setPlayer(new WorldPoint(3200, 3200, 1));
                    v.jumpToPlayer();
                    render(v);
                    assertNull(v.centerButton);
                    v.choosePlane(0);
                    v.panBy(700, 0);
                    v.finishPan();
                    s.search.setText("Lumbridge");
                    render(v);
                    assertNotNull(v.centerButton);
                    var bounds = v.centerButton.shape.getBounds();
                    assertEquals(size[0] / 2, bounds.getCenterX(), 1);
                    assertTrue(bounds.y >= 12 && bounds.y <= 26);
                    assertTrue(bounds.width >= 120 && bounds.height >= 32);
                    var at = new Point((int) bounds.getCenterX(), (int) bounds.getCenterY());
                    assertSame(v.centerButton, v.control(at));
                    int flags = folded ? SHIFT_DOWN_MASK : 0;
                    mouse(v, MOUSE_PRESSED, at, BUTTON1, flags | BUTTON1_DOWN_MASK);
                    render(v); // the pressed state is painted with a fresh control
                    mouse(v, MOUSE_RELEASED, at, BUTTON1, flags);
                    assertTrue(v.following);
                    assertEquals(3200.5, v.centerX, 0);
                    assertEquals(3200.5, v.centerY, 0);
                    assertEquals(1, v.plane);
                    assertEquals(v.playerZoom(), v.zoom, 0);
                    assertEquals("", s.search.getText());
                    assertTrue(s.clearRoute.isVisible());
                    assertEquals(!folded, s.sidebar.expanded);
                    render(v);
                    assertNull(v.centerButton);
                    assertNull(v.control(at));
                }
            }
        });
    }

    @Test public void foldingAndUnfoldingKeepCenterAvailableEvenIfPlayerComesIntoView() throws Exception {
        onMap(s -> {
            var v = s.view;
            render(v);
            assertNull(v.centerButton);
            s.sidebar.setExpanded(true);
            v.setPlayer(new WorldPoint(3200, 3200, 0));
            v.jumpToPlayer();
            v.setSize(300, 320);
            v.panBy(175, 0);
            v.finishPan();
            render(v);
            assertNotNull(v.playerArrow);
            assertNotNull(v.centerButton);
            s.sidebar.setExpanded(false);
            v.setSize(540, 320);
            render(v);
            assertNull(v.playerArrow);
            assertNotNull(v.centerButton);
            assertEquals(v.getWidth() / 2., v.centerButton.shape.getCenterX(), .5);
            var fixed = v.centerButton.shape.getBounds();
            s.sidebar.setExpanded(true);
            render(v);
            assertEquals(fixed, v.centerButton.shape.getBounds());
        });
    }

    @Test public void smallPanNearbySearchAndFloorChangeOfferTheSameCenterButton() throws Exception {
        onMap(s -> {
            var v = s.view;
            s.sidebar.setExpanded(true);
            var player = new WorldPoint(3200, 3200, 1);
            v.setPlayer(player);
            v.jumpToPlayer();
            v.panBy(5, -4);
            v.finishPan();
            render(v);
            assertNull(v.playerArrow);
            assertNotNull(v.centerButton);
            var fixed = v.centerButton.shape.getBounds();
            var at = new Point((int) fixed.getCenterX(), (int) fixed.getCenterY());
            left(v, at, 0);
            assertTrue(v.following);

            v.focus(player.dx(1));
            render(v);
            assertNull(v.playerArrow);
            assertEquals(fixed, v.centerButton.shape.getBounds());
            left(v, at, 0);
            assertTrue(v.following);

            v.choosePlane(2);
            render(v);
            assertNull(v.playerArrow);
            assertEquals(fixed, v.centerButton.shape.getBounds());
            left(v, at, 0);
            render(v);
            assertTrue(v.following);
            assertEquals(1, v.plane);
            assertNull(v.centerButton);
        });
    }

    @Test public void zoomResetAndFloorReturnPreserveTheBrowsedPosition() throws Exception {
        onMap(s -> {
            var v = s.view;
            var player = new WorldPoint(3200, 3200, 1);
            v.setPlayer(player);
            v.jumpToPlayer();
            v.jumpOrAnimate(true, v.centerX, v.centerY, 4);
            v.resetZoom();
            assertTrue(v.following);
            assertEquals(2, v.zoom, 0); // The test profile uses zoom setting 5.

            v.panBy(21, 14);
            v.finishPan();
            double x = v.centerX, y = v.centerY;
            v.choosePlane(3);
            v.jumpOrAnimate(true, x, y, 4);
            v.choosePlane(player.getPlane());
            assertEquals(1, v.plane);
            assertEquals(4, v.zoom, 0);
            assertFalse(v.following);
            wheel(v, 80, 70, 2);
            v.resetZoom();
            v.step();
            assertEquals(2, v.zoom, 0);
            assertEquals(2, v.targetZoom, 0);
            assertEquals(x, v.centerX, 0);
            assertEquals(y, v.centerY, 0);
            assertEquals(1, v.plane);
            assertFalse(v.following);
        });
    }

    @Test public void draggingFromCenterButtonPansAndMiddleClickLeavesTrackingAlone() throws Exception {
        onMap(s -> {
            var v = s.view;
            v.setPlayer(new WorldPoint(3600, 3200, 0));
            render(v);
            Point at = new Point(300, 40);
            assertNotNull(v.centerButton);
            assertSame(v.centerButton, v.control(at));
            mouse(v, MOUSE_PRESSED, at, BUTTON2, BUTTON2_DOWN_MASK);
            mouse(v, MOUSE_RELEASED, at, BUTTON2, 0);
            assertFalse(v.following);
            for (int button : new int[]{BUTTON1, BUTTON2, BUTTON3}) {
                var to = new Point(260, 40);
                double before = v.centerX;
                mouse(v, MOUSE_PRESSED, at, button, getMaskForButton(button));
                mouse(v, MOUSE_DRAGGED, to, NOBUTTON, getMaskForButton(button));
                render(v);
                mouse(v, MOUSE_RELEASED, to, button, 0);
                render(v);
                assertEquals(before + 5, v.centerX, 0);
                assertFalse(v.following);
                assertNotNull(v.centerButton);
            }
        });
    }

    @Test public void centerButtonStaysAboveNorthPointersAndQuestPinsEvenInShortPanels() throws Exception {
        onMap(s -> {
            var v = s.view;
            v.setPlayer(new WorldPoint(3200, 3600, 0));
            v.addWidget((g, w, h, bottom, hits) -> hits.add(
                new java.awt.geom.RoundRectangle2D.Double(w / 2 - 16, 18, 32, 32, 6, 6),
                new WorldPoint(3200, 3550, 0), "Quest"));
            for (int[] size : new int[][]{{600, 320}, {300, 170}, {300, 82}, {115, 260}}) {
                v.setSize(size[0], size[1]);
                render(v);
                assertNotNull(size[0] + " by " + size[1], v.centerButton);
                assertTrue(v.contains((int) v.centerButton.shape.getCenterX(), (int) v.centerButton.shape.getCenterY()));
                var initial = v.centerButton.shape.getBounds();
                Point at = new Point(size[0] / 2, 34);
                assertTrue(v.controls.stream().anyMatch(c -> c.shape.contains(at)));
                assertSame(v.centerButton, v.control(at));
                v.panBy(-23, 18);
                v.setPlayer(new WorldPoint(3190, 3220, 0));
                render(v);
                assertEquals(initial, v.centerButton.shape.getBounds());
                assertSame(v.centerButton, v.control(at));
            }
        });
    }

    @Test public void arrowAndLabelRestoreThePlayerFloorAndZoomInEveryDirection() throws Exception {
        onMap(s -> {
            var v = s.view;
            s.setRouteClear(() -> fail("Recentering must preserve the route"));
            for (int[] size : new int[][]{{600, 320}, {280, 480}}) {
                v.setSize(size[0], size[1]);
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dy == 0) continue;
                    var who = new WorldPoint(3200 + dx * 350, 3200 + dy * 350, 1);
                    for (boolean label : new boolean[]{false, true}) {
                        v.setFollowing(false);
                        v.setPlayer(who);
                        v.choosePlane(0);
                        v.jumpOrAnimate(true, 3200.5, 3200.5, 3);
                        s.search.setText("Karamja");
                        render(v);
                        double x = v.screenX(who.getX() + .5), y = v.screenY(who.getY() + .5);
                        var edge = v.edge(x, y, 22, 22);
                        double angle = Math.atan2(y - edge.getY(), x - edge.getX());
                        Point at = new Point((int)Math.round(edge.getX() - (label ? 22 * Math.cos(angle) : 0)),
                            (int)Math.round(edge.getY() - (label ? 22 * Math.sin(angle) - 4 : 0)));
                        assertNotNull(v.playerArrow);
                        assertSame(v.centerButton.shape.contains(at) ? v.centerButton : v.playerArrow, v.control(at));
                        left(v, at, 0);
                        assertEquals("", s.search.getText());
                        assertEquals(who.getX() + .5, v.centerX, 0);
                        assertEquals(who.getY() + .5, v.centerY, 0);
                        assertEquals(1, v.plane);
                        assertTrue(v.following);
                        assertEquals(v.playerZoom(), v.zoom, 0);
                        assertTrue(s.clearRoute.isVisible());
                        render(v);
                        assertNull(v.playerArrow);
                        assertNull(v.control(at));
                    }
                }
            }
        });
    }

    @Test public void dragFromArrowPansWithoutRecentering() throws Exception {
        onMap(s -> {
            MapView v = s.view;
            v.setPlayer(new WorldPoint(3600, 3200, 0));
            render(v);
            Point from = new Point(578, 160), to = new Point(538, 160);
            assertSame(v.playerArrow, v.control(from));
            for (int button : new int[]{BUTTON1, BUTTON2, BUTTON3}) {
                double before = v.centerX;
                mouse(v, MOUSE_PRESSED, from, button, getMaskForButton(button));
                mouse(v, MOUSE_DRAGGED, to, NOBUTTON, getMaskForButton(button));
                mouse(v, MOUSE_RELEASED, to, button, 0);
                assertEquals(before + 5, v.centerX, 0);
                assertFalse(v.following);
            }
        });
    }

    @Test public void overlappingPinsKeepSeparateClickableTargetsAndLeaveYouFree() throws Exception {
        onMap(s -> {
            var v = s.view;
            var service = new AtlasService();
            service.worldMapPoints = new WorldMapPointManager();
            v.addWidget((g, w, h, bottom, clicks) -> service.paintMarks(v, g, clicks));
            v.setPlayer(new WorldPoint(3700, 3200, 0));
            var routed = new ArrayList<WorldPoint>();
            v.router = routed::add;
            List<WorldPoint> desired = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                WorldPoint at = new WorldPoint(3510 + i, 3200, 0);
                WorldPoint jump = i == 0 ? new WorldPoint(3630, 3221, 2) : null;
                desired.add(jump == null ? at : jump);
                service.worldMapPoints.add(WorldMapPoint.builder().worldPoint(at).target(jump)
                    .image(new BufferedImage(24, 30, BufferedImage.TYPE_INT_ARGB)).snapToEdge(true).build());
            }
            service.updateMarks();
            render(v);
            assertEquals(4, v.controls.size());
            for (var c : v.controls) {
                for (var other : v.controls) if (c != other) {
                    assertFalse(c.shape.getBounds().intersects(other.shape.getBounds()));
                }
                if (c == v.playerArrow) continue;
                var p = new Point((int)c.shape.getCenterX(), (int)c.shape.getCenterY());
                assertTrue(v.contains(p));
                assertSame(c, v.control(p));
                left(v, p, SHIFT_DOWN_MASK);
            }
            assertEquals(desired, routed);
            assertEquals(3200.5, v.centerX, 0);
            assertEquals(3200.5, v.centerY, 0);
        });
    }

    @Test public void bothCornerButtonsRepelOnscreenAndOffscreenGuidePinsWithoutRetargeting() throws Exception {
        onMap(s -> {
            var v = s.view;
            v.cornerButtons = true;
            var service = new AtlasService();
            service.worldMapPoints = new WorldMapPointManager();
            v.addWidget((g, w, h, bottom, clicks) -> service.paintMarks(v, g, clicks));
            var routed = new ArrayList<WorldPoint>();
            v.router = routed::add;
            var targets = new ArrayList<WorldPoint>();
            // At 8 px per tile, the two on-chart pins touch the buttons but
            // their entire images remain within the map before displacement.
            for (int sign : new int[]{-1, 1}) {
                for (int[] delta : new int[][]{{35, 17}, {350, 179}, {350, 180}, {350, 181}}) {
                    var marker = new WorldPoint(3200 + delta[0], 3200 + sign * delta[1], 0);
                    var target = marker.dx(1);
                    targets.add(target);
                    service.worldMapPoints.add(WorldMapPoint.builder().worldPoint(marker).target(target)
                        .image(new BufferedImage(26, 26, BufferedImage.TYPE_INT_ARGB)).snapToEdge(true).build());
                }
            }
            service.updateMarks();
            render(v);
            assertEquals(8, v.controls.size());
            for (var c : v.controls) {
                var bounds = c.shape.getBounds();
                for (boolean lower : new boolean[]{false, true}) {
                    assertFalse(bounds.toString(), bounds.intersects(FloatingMapPane.reserved(600, 320, lower)));
                }
                for (var other : v.controls) if (c != other) {
                    assertFalse(bounds.intersects(other.shape.getBounds()));
                }
                Point at = new Point((int)c.shape.getCenterX(), (int)c.shape.getCenterY());
                assertSame(c, v.control(at));
                left(v, at, SHIFT_DOWN_MASK);
            }
            assertEquals(targets, routed);
            var first = v.controls.get(0);
            int x = (int)first.shape.getCenterX(), y = (int)first.shape.getCenterY();
            left(v, new Point(x, y), 0);
            assertEquals(targets.get(0).getX() + .5, v.centerX, 0);
            assertEquals(targets.get(0).getY() + .5, v.centerY, 0);
        });
    }

    @Test public void pinsUseTheAdjacentEdgeWhenTheRightEdgeIsFull() {
        var pin = new java.awt.Rectangle(271, 147, 32, 32);
        var occupied = List.of(FloatingMapPane.reserved(306, 182, false),
            FloatingMapPane.reserved(306, 182, true), new java.awt.Rectangle(255, 38, 51, 105));
        AtlasService.separatePins(pin, occupied, 306, 182);
        assertEquals(147, pin.y);
        for (var other : occupied) assertFalse(pin.intersects(other));
    }
}

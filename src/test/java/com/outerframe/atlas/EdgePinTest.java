package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.MouseEvent;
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
            }, () -> WorldData.NONE);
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
                        assertSame(v.playerArrow, v.control(at));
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

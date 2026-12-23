package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

import static org.junit.Assert.*;

public class MapReadoutTest {
    private static void layout(Container parent) {
        parent.doLayout();
        for (Component child : parent.getComponents()) {
            if (child instanceof Container) layout((Container) child);
        }
    }

    private static void readout(JButton button, String label, boolean active) {
        assertEquals(label, button.getText());
        assertEquals(label, active, button.isEnabled());
        int w = button.getWidth(), h = button.getHeight();
        assertTrue(label, w > 0 && h > 0);
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            button.printAll(g);
        } finally {
            g.dispose();
        }
        int text = 0, arrow = 0;
        int inset = (w - button.getFontMetrics(MapSidebar.LABEL).stringWidth(label)) / 2 - 3;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int pixel = image.getRGB(x, y);
                if ((pixel >>> 24) == 0) continue;
                if (!active) {
                    assertTrue(label + " should paint only the centered text",
                        x >= inset && x < w - inset && y >= 2 && y < h - 2);
                }
                if (pixel == MapSidebar.PAPER.getRGB()) text++;
                if (x < w / 4 && pixel == GameSkin.BRASS.getRGB()) arrow++;
            }
        }
        assertTrue(label + " must remain readable", text > 5);
        if (active) assertTrue(label + " needs a gold return arrow left of the text", arrow > 10);
        else assertEquals(label + " should have no return arrow", 0, arrow);
    }

    private static void zoomOut(MapScreen screen) {
        screen.sidebar.zoomOut.doClick(0);
        settle(screen);
    }

    private static void settle(MapScreen screen) {
        var view = screen.view;
        // Complete the real zoom animation on the EDT without waiting for timer events.
        for (int i = 0; i < 50 && view.animator.isRunning(); i++) {
            view.lastStep = 0;
            view.step();
        }
        assertFalse(view.animator.isRunning());
        screen.sidebar.sync();
        layout(screen);
    }

    private static void wheel(MapScreen screen, double rotation) {
        var view = screen.view;
        int x = view.getWidth() / 2, y = view.getHeight() / 2;
        view.dispatchEvent(new MouseWheelEvent(view, MouseEvent.MOUSE_WHEEL, 1L, 0,
            x, y, x, y, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, (int) rotation, rotation));
        settle(screen);
    }

    @Test public void wheelAndFractionalScrollingRespectCustomDefaultAndFullResetHitArea() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var screen = new MapScreen(null, new OuterFrameConfig() {
                @Override public int defaultZoom() { return 8; }
            }, () -> WorldData.NONE);
            var host = new BigWindow(null, screen);
            try {
                var view = screen.view;
                var button = screen.sidebar.resetZoom;
                view.map = new BaseMap(BaseMap.SURFACE, "Test", 3000, 3000, 3400, 3400, 3200, 3200, BaseMap.SURFACE);
                view.maps = new BaseMaps(List.of(view.map));
                screen.setSize(828, 340);
                screen.sidebar.setExpanded(true);
                view.setPlayer(new WorldPoint(3200, 3200, 0));
                // The chart was ready before the first player position.
                settle(screen);
                double preferred = view.playerZoom();
                assertTrue(preferred > MapView.PLAYER_ZOOM);
                assertEquals(preferred, view.zoom, 0);
                readout(button, "Zoom", false);

                wheel(screen, 1);
                assertEquals(preferred - .5, view.zoom, 1e-9);
                readout(button, "Reset Zoom", true);
                wheel(screen, -1);
                assertEquals(preferred, view.zoom, 1e-9);
                readout(button, "Zoom", false);

                wheel(screen, .25);
                assertEquals(preferred - .125, view.zoom, 1e-9);
                readout(button, "Reset Zoom", true);
                wheel(screen, -.25);
                readout(button, "Zoom", false);
                wheel(screen, .25);
                // Click beyond the caption on the opposite side from the arrow.
                int x = button.getWidth() - 6, y = button.getHeight() / 2;
                var hit = SwingUtilities.convertPoint(button, x, y, screen);
                assertSame(button, SwingUtilities.getDeepestComponentAt(screen, hit.x, hit.y));
                for (int event : new int[]{MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED}) {
                    int mask = event == MouseEvent.MOUSE_PRESSED ? MouseEvent.BUTTON1_DOWN_MASK : 0;
                    button.dispatchEvent(new MouseEvent(button, event, 2L, mask,
                        x, y, hit.x, hit.y, 1, false, MouseEvent.BUTTON1));
                }
                settle(screen);
                assertEquals(preferred, view.zoom, 0);
                assertEquals(preferred, view.targetZoom, 0);
                assertTrue(view.following);
                readout(button, "Zoom", false);
            } finally {
                host.dispose();
                screen.stop();
            }
        });
    }

    @Test public void zoomAndFloorBecomeIndependentReturnActionsOnlyWhenChanged() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var screen = new MapScreen(null, new OuterFrameConfig() {}, () -> WorldData.NONE);
            var host = new BigWindow(null, screen);
            try {
                var bar = screen.sidebar;
                var view = screen.view;
                var map = new BaseMap(BaseMap.SURFACE, "Test", 3000, 3000, 3400, 3400, 3200, 3200, BaseMap.SURFACE);
                view.maps = new BaseMaps(List.of(map));
                view.map = map;
                screen.setSize(828, 340);
                bar.setExpanded(true);
                view.setPlayer(new WorldPoint(3200, 3200, 0));
                view.jumpToPlayer();
                bar.sync();
                layout(screen);
                readout(bar.resetZoom, "Zoom", false);
                readout(bar.floor, "Floor 0", false);

                // A reset while tracking should keep tracking.
                zoomOut(screen);
                readout(bar.resetZoom, "Reset Zoom", true);
                readout(bar.floor, "Floor 0", false);
                bar.resetZoom.doClick(0);
                assertTrue(view.following);
                assertEquals(view.playerZoom(), view.zoom, 0);

                view.panBy(80, -32);
                view.finishPan();
                screen.setRouteClear(() -> fail("A readout reset cleared the route"));
                screen.search.setText("Varrock");
                bar.up.doClick(0);
                bar.up.doClick(0);
                zoomOut(screen);
                readout(bar.resetZoom, "Reset Zoom", true);
                readout(bar.floor, "Floor 2", true);
                double x = view.centerX, y = view.centerY;
                assertFalse(view.following);

                bar.resetZoom.doClick(0);
                bar.sync();
                readout(bar.resetZoom, "Zoom", false);
                readout(bar.floor, "Floor 2", true);
                assertEquals(view.playerZoom(), view.zoom, 0);
                assertEquals(2, view.plane);
                assertEquals(x, view.centerX, 0);
                assertEquals(y, view.centerY, 0);
                assertFalse(view.following);

                zoomOut(screen);
                double zoom = view.zoom;
                bar.floor.doClick(0);
                bar.sync();
                readout(bar.resetZoom, "Reset Zoom", true);
                readout(bar.floor, "Floor 0", false);
                assertEquals(0, view.plane);
                assertEquals(zoom, view.zoom, 0);
                assertEquals(zoom, view.targetZoom, 0);
                assertEquals(x, view.centerX, 0);
                assertEquals(y, view.centerY, 0);
                assertSame(map, view.map);
                assertFalse(view.following);
                assertTrue(screen.clearRoute.isVisible());
                assertEquals("Varrock", screen.search.getText());
            } finally {
                host.dispose();
                screen.stop();
            }
        });
    }
}

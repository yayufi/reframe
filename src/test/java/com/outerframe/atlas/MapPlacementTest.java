package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import com.outerframe.OuterFrameConfig.Snap;
import com.outerframe.OuterFrameConfig.MapSizing;
import java.awt.Canvas;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JComponent;
import javax.swing.JLayer;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class MapPlacementTest {
    @Test
    public void shortUltrawideUsesSideUntilThereIsRoomBelow() {
        for (int width : new int[]{1706, 1431}) {
            for (Snap edge : new Snap[]{Snap.TOP, Snap.BOTTOM}) {
                Dimension size = new Dimension(width, 688);
                Rectangle view = new Rectangle(-width, 24, width, 688);
                Rectangle game = new Rectangle((width - 765) / 2, (688 - 503) / 2, 765, 503);
                MapPlacement.alignGame(game, size, size, edge);
                Rectangle frame = MapPlacement.physical(game, size, view);
                Rectangle panel = MapPlacement.resolve(game, size, view, false, edge, MapPlacement.DEFAULT_GAP);
                assertNotNull(panel);
                assertTrue(view.contains(panel));
                assertFalse(panel.intersects(frame));
                assertEquals(frame.height, panel.height);
                assertEquals(frame.y, panel.y);
                assertTrue(panel.width >= MapPlacement.MIN_WIDTH);
                assertEquals(MapPlacement.DEFAULT_GAP,
                    Math.max(panel.x - frame.x - frame.width, frame.x - panel.x - panel.width));
            }
        }
    }

    @Test
    public void ultrawidePanelRestoresAfterFullScreenOnEitherMonitor() {
        for (int[] monitor : new int[][]{{2560, 1080}, {3440, 1440}, {3840, 1600}, {5120, 1440}, {5120, 2160}}) {
            for (int origin : new int[]{0, -monitor[0]}) {
                for (int sidebar : new int[]{0, 275}) {
                    Rectangle view = new Rectangle(origin, 24, monitor[0] - sidebar, monitor[1] - 32);
                    for (double scale : new double[]{1.0, 1.18, 1.5}) {
                        Dimension logical = new Dimension((int) (view.width / scale), (int) (view.height / scale));
                        for (Snap edge : Snap.values()) {
                            Rectangle game = new Rectangle((logical.width - 765) / 2, (logical.height - 503) / 2, 765, 503);
                            MapPlacement.alignGame(game, logical, view.getSize(), edge);
                            Rectangle frame = MapPlacement.physical(game, logical, view);
                            int gap = MapPlacement.DEFAULT_GAP;
                            Rectangle panel = MapPlacement.resolve(game, logical, view, false, edge, gap);
                            assertNotNull(panel);
                            assertTrue(view.contains(panel));
                            assertFalse(panel.intersects(frame));
                            switch (edge) {
                                case LEFT: assertEquals(frame.x - gap, panel.x + panel.width); break;
                                case RIGHT: assertEquals(frame.x + frame.width + gap, panel.x); break;
                                case TOP: assertEquals(frame.y - gap, panel.y + panel.height); break;
                                case BOTTOM: assertEquals(frame.y + frame.height + gap, panel.y); break;
                            }
                            assertEquals(frame, MapPlacement.resolve(game, logical, view, true, edge, gap));
                            assertEquals(panel, MapPlacement.resolve(game, logical, view, false, edge, gap));
                        }
                    }
                }
            }
        }
    }

    @Test
    public void insetBelowMatchesScreenshotAtFractionalScale() {
        Dimension size = new Dimension(1493, 916);
        Rectangle view = new Rectangle(0, 23, 1642, 1008);
        Rectangle game = new Rectangle(666, 56, 765, 503);
        assertEquals(new Rectangle(732, 85, 842, 553), MapPlacement.physical(game, size, view));
        assertEquals(new Rectangle(732, 645, 842, 358), MapPlacement.resolve(game, size, view, false, Snap.BOTTOM, 7));
        view.translate(-1920, -150);
        game.translate(-100, 0);
        assertEquals(new Rectangle(-1298, 495, 842, 358), MapPlacement.resolve(game, size, view, false, Snap.BOTTOM, 7));
    }

    @Test
    public void automaticPlacementUsesSidesAndTopThenWaitsForRoom() {
        Rectangle game = new Rectangle(0, 0, 765, 503);
        Rectangle view = new Rectangle(0, 0, 1300, 630);
        Rectangle right = MapPlacement.automatic(view, game);
        assertEquals(game.x + game.width, right.x);
        assertEquals(right.x + 18, MapPlacement.automatic(view, game, 18).x);
        assertEquals(game.height, right.height);
        assertTrue(view.contains(right));
        game.x = 535;
        Rectangle left = MapPlacement.automatic(view, game);
        assertEquals(game.x, left.x + left.width);
        Rectangle spaced = MapPlacement.automatic(view, game, 18);
        assertEquals(game.x - 18, spaced.x + spaced.width);
        assertEquals(right.width, left.width);
        game.setLocation(0, 260);
        view.setSize(800, 763);
        Rectangle top = MapPlacement.automatic(view, game);
        assertEquals(game.width, top.width);
        assertEquals(game.y, top.y + top.height);
        spaced = MapPlacement.automatic(view, game, 18);
        assertEquals(game.y - 18, spaced.y + spaced.height);
        game.setLocation(0, 0);
        view.setSize(1084, 702);
        assertNull(MapPlacement.automatic(view, game));
        view.height++;
        assertEquals(new Rectangle(0, 503, 765, 200), MapPlacement.automatic(view, game));
    }

    @Test
    public void preferredEdgesAtReferenceScaleAndExistingOffsets() {
        Dimension size = new Dimension(1497, 916);
        Rectangle view = new Rectangle(0, 23, 1647, 1008);
        Rectangle original = new Rectangle(366, 72, 765, 503); // dx = 0, dy = -134
        for (Snap snap : new Snap[]{Snap.BOTTOM, Snap.TOP, Snap.LEFT, Snap.RIGHT}) {
            Rectangle game = new Rectangle(original);
            MapPlacement.alignGame(game, size, view.getSize(), snap, 7);
            Rectangle scene = MapPlacement.physical(game, size, view);
            Rectangle dock = MapPlacement.resolve(game, size, view, false, snap, 7);
            assertTrue(view.contains(dock));
            assertFalse(scene.intersects(dock));
            if (snap == Snap.BOTTOM || snap == Snap.TOP) {
                assertEquals(scene.width, dock.width);
                assertEquals(scene.x, dock.x);
                assertEquals(357, dock.height);
                if (snap == Snap.BOTTOM) {
                    assertEquals(original, game);
                    assertEquals(scene.y + scene.height + 7, dock.y);
                } else {
                    assertEquals(scene.y - 7, dock.y + dock.height);
                }
            } else {
                assertEquals(scene.height, dock.height);
                assertEquals(scene.y, dock.y);
                assertTrue(dock.width < dock.height);
                assertEquals(388, dock.width);
                if (snap == Snap.RIGHT) {
                    assertEquals(scene.x + scene.width + 7, dock.x);
                } else {
                    assertEquals(scene.x - 7, dock.x + dock.width);
                }
            }
        }
    }

    @Test
    public void snapRespectsAllFourDirectionsWhenSpaceExists() {
        Random random = new Random(134);
        for (int i = 0; i < 1250; i++) {
            Dimension logical = new Dimension(765 + random.nextInt(1600), 503 + random.nextInt(950));
            double scale = 1.0 + random.nextInt(301) / 100.0;
            Rectangle view = new Rectangle(-1920, -300, (int) (logical.width * scale), (int) (logical.height * scale));
            for (Snap edge : new Snap[]{Snap.LEFT, Snap.RIGHT, Snap.TOP, Snap.BOTTOM}) {
                Rectangle game = new Rectangle(random.nextInt(logical.width - 764),
                    random.nextInt(logical.height - 502), 765, 503);
                boolean side = edge == Snap.LEFT || edge == Snap.RIGHT;
                int staticAxis = side ? game.y : game.x;
                MapPlacement.alignGame(game, logical, view.getSize(), edge);
                assertTrue(new Rectangle(logical).contains(game));
                Rectangle scene = MapPlacement.physical(game, logical, view);
                Rectangle map = MapPlacement.resolve(game, logical, view, false, edge, 7);
                if (map != null) {
                    assertTrue(view.contains(map));
                    assertFalse(scene.intersects(map));
                    assertTrue(map.width >= 320 && map.height >= 200);
                }
                if (side && view.width - Math.ceil(765.0 * view.width / logical.width) >= 320) {
                    assertNotNull(map);
                    assertEquals(staticAxis, game.y);
                    assertEquals(scene.height, map.height);
                    assertTrue(map.width < map.height);
                    assertEquals(edge == Snap.LEFT, map.x < scene.x);
                }
                if (!side && view.height - Math.ceil(503.0 * view.height / logical.height) >= 200) {
                    assertNotNull(map);
                    assertEquals(staticAxis, game.x);
                    assertEquals(scene.width, map.width);
                    assertTrue(map.height < map.width);
                    assertEquals(edge == Snap.TOP, map.y < scene.y);
                }
            }
        }
    }

    @Test
    public void tooNarrowFallsBackUntilGameAndMapFit() {
        Rectangle game = new Rectangle(0, 0, 765, 503);
        Rectangle view = new Rectangle(0, 0, 805, 800);
        MapPlacement.alignGame(game, view.getSize(), view.getSize(), Snap.LEFT);
        assertEquals(0, game.x);
        Rectangle below = MapPlacement.resolve(game, view.getSize(), view, false, Snap.LEFT, 7);
        assertTrue(below.y > game.height);
        assertEquals(game, MapPlacement.resolve(game, view.getSize(), view, true, Snap.LEFT, 7));
        view.height = 702;
        assertNull(MapPlacement.resolve(game, view.getSize(), view, false, Snap.RIGHT, 7));
        // During a resize the EDT may see the prior game bounds before the next client frame.
        view.width = 1800;
        Rectangle side = MapPlacement.resolve(game, view.getSize(), view, false, Snap.LEFT, 7);
        assertTrue(side.width < side.height);
        assertTrue(side.x > game.width);
    }

    @Test
    public void unsyncedFrameDoesNotRespondToDragDoubleClickOrRightClick() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = new MapScreen(null, new OuterFrameConfig() {});
            BigWindow host = new BigWindow(null, screen);
            host.window = mock(JWindow.class);
            try {
                JPanel frame = host.frame();
                frame.setSize(842, 358);
                frame.doLayout();
                assertEquals(2, frame.getComponentCount());
                assertSame(screen.minimize, frame.getComponent(0));
                assertSame(screen, frame.getComponent(1));
                assertEquals(new Rectangle(7, 9, 828, 340), screen.getBounds());
                assertEquals(Cursor.DEFAULT_CURSOR, frame.getCursor().getType());
                assertEquals(0, frame.getMouseMotionListeners().length);
                for (Point p : new Point[]{new Point(1, 1), new Point(421, 5), new Point(840, 356)}) {
                    drag(frame, p);
                    frame.dispatchEvent(new MouseEvent(frame, MouseEvent.MOUSE_CLICKED, 0, 0, p.x, p.y, 2,
                        false, MouseEvent.BUTTON1));
                    frame.dispatchEvent(new MouseEvent(frame, MouseEvent.MOUSE_CLICKED, 0, 0, p.x, p.y, 1,
                        false, MouseEvent.BUTTON3));
                    assertFalse(host.maximised);
                }
                verify(host.window, never()).setBounds(any(Rectangle.class));
                assertEquals(new Rectangle(7, 9, 828, 340), screen.getBounds());
            } finally {
                host.dispose();
                screen.stop();
            }
        });
    }

    private static void drag(java.awt.Component target, Point start) {
        target.dispatchEvent(new MouseEvent(target, MouseEvent.MOUSE_PRESSED, 0, 0,
            start.x, start.y, 100, 100, 1, false, MouseEvent.BUTTON1));
        target.dispatchEvent(new MouseEvent(target, MouseEvent.MOUSE_DRAGGED, 1, MouseEvent.BUTTON1_DOWN_MASK,
            start.x + 10, start.y + 10, 110, 110, 1, false, MouseEvent.NOBUTTON));
        target.dispatchEvent(new MouseEvent(target, MouseEvent.MOUSE_RELEASED, 2, 0,
            start.x + 10, start.y + 10, 110, 110, 1, false, MouseEvent.BUTTON1));
    }

    @Test
    public void noAccidentalOverlapAtDifferentScalesAndOffsets() {
        Random random = new Random(302);
        for (int i = 0; i < 5000; ++i) {
            int w = random.nextInt(1200) + 765, h = random.nextInt(550) + 503;
            Dimension logical = new Dimension(w, h);
            double scale = 1.0 + random.nextInt(300) / 100.0;
            Rectangle view = new Rectangle(-1920, 43, (int) (w * scale), (int) (h * scale));
            Rectangle game = new Rectangle(random.nextInt(w - 764), random.nextInt(h - 502), 765, 503);
            Rectangle inset = MapPlacement.resolve(game, logical, view, false, Snap.BOTTOM, 7);
            Rectangle shown = MapPlacement.physical(game, logical, view);
            if (inset == null) {
                assertTrue(shown.x - view.x < 320 && view.getMaxX() - shown.getMaxX() < 320);
                assertTrue(shown.y - view.y < 200 && view.getMaxY() - shown.getMaxY() < 200);
            } else {
                assertTrue(view.contains(inset));
                assertTrue(inset.width >= 320 && inset.height >= 200);
                assertFalse(shown.intersects(inset));
            }
        }
    }

    @Test
    public void escapeRestoresPanelFromFocusedMapFieldsAndPreservesRoute() throws Exception {
        restoreAllSides(MapSizing.FIT);
    }

    @Test
    public void escapeRestoresFillToWindowOnEveryEdge() throws Exception {
        restoreAllSides(MapSizing.FILL);
    }

    @Test
    public void escapeRestoresFreeWindowOnEveryEdge() throws Exception {
        restoreAllSides(MapSizing.CUSTOM);
    }

    private void restoreAllSides(MapSizing sizing) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (Snap edge : Snap.values()) {
                OuterFrameConfig config = new OuterFrameConfig() {
                    @Override public boolean showMapPanel() { return true; }
                    @Override public boolean verticalMap() { return edge == Snap.LEFT || edge == Snap.RIGHT; }
                    @Override public boolean invertMapSide() { return edge == Snap.TOP || edge == Snap.RIGHT; }
                    @Override public MapSizing mapSizing() { return sizing; }
                    @Override public String mapHorizontalBounds() { return "157:245:331:280"; }
                    @Override public String mapVerticalBounds() { return "255:146:338:305"; }
                    @Override public int mapGap() { return 47; }
                };
                MapScreen screen = new MapScreen(null, config);
                BigWindow host = new BigWindow(mock(net.runelite.api.Client.class), screen);
                BigWindow.FirstClick handler = host.new FirstClick();
                JLayer<JComponent> layer = new JLayer<>(host.frame(), handler);
                try {
                    Dimension size = new Dimension(1647, 1008);
                    Rectangle view = new Rectangle(0, 0, size.width, size.height);
                    Rectangle game = new Rectangle(441, 250, 765, 503);
                    MapPlacement.alignGame(game, size, size, edge, config.mapGap());
                    Rectangle panel = MapPlacement.resolve(game, size, view, false, edge, config.mapGap());
                    assertNotNull(panel);
                    if (sizing == MapSizing.FILL) {
                        switch (edge) {
                            case TOP: panel.setBounds(game.x, 0, game.width, game.y - 47); break;
                            case BOTTOM: panel.height = size.height - panel.y; break;
                            case LEFT: panel.setBounds(0, game.y, game.x - 47, game.height); break;
                            case RIGHT: panel.width = size.width - panel.x; break;
                        }
                    } else if (sizing == MapSizing.CUSTOM) {
                        if (config.verticalMap()) panel.setBounds(255, 146, 338, 305);
                        else panel.setBounds(157, 245, 331, 280);
                    }
                    host.syncFrame(game, size, com.outerframe.PinnedMapHost.Mode.CLASSIC);
                    host.watchedCanvas = new Canvas() {
                        @Override public boolean isShowing() { return true; }
                        @Override public Point getLocationOnScreen() { return new Point(0, 0); }
                    };
                    host.watchedCanvas.setSize(size);
                    host.watchedFrame = mock(Window.class);
                    when(host.watchedFrame.isShowing()).thenReturn(true);
                    host.window = mock(JWindow.class);
                    AtomicBoolean shown = new AtomicBoolean(false);
                    when(host.window.isShowing()).thenAnswer(e -> shown.get());
                    when(host.window.isVisible()).thenAnswer(e -> shown.get());
                    doAnswer(e -> { shown.set(e.getArgument(0)); return null; })
                        .when(host.window).setVisible(anyBoolean());
                    when(host.window.getBounds()).thenReturn(new Rectangle());
                    host.expand();
                    host.expand();
                    assertTrue(host.visible);
                    assertTrue(host.maximised);
                    verify(host.window).setBounds(game);
                    verify(host.window, never()).setBounds(view);
                    screen.setRouteClear(() -> fail("Escape must leave the route active"));
                    screen.search.setText("Lumbridge");
                    assertTrue(screen.typing.isRunning());
                    KeyEvent other = new KeyEvent(screen.search, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_M, 'm');
                    handler.eventDispatched(other, layer);
                    assertFalse(other.isConsumed());
                    assertTrue(host.maximised);
                    KeyEvent escape = new KeyEvent(screen.search, KeyEvent.KEY_PRESSED, 0, 0,
                        KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED);
                    handler.eventDispatched(escape, layer);
                    assertTrue(escape.isConsumed());
                    assertFalse(host.maximised);
                    assertTrue(host.visible);
                    assertEquals("", screen.search.getText());
                    assertFalse(screen.typing.isRunning());
                    assertTrue(screen.clearRoute.isVisible());
                    verify(host.window).setBounds(panel);
                    assertFalse(host.escape());
                    assertTrue(host.visible);
                    host.expand();
                    screen.showIcons(true);
                    assertSame(screen.iconsFloat, screen.sidebar.active);
                    assertTrue(host.escape());
                    assertFalse(screen.iconsShown);
                    assertNull(screen.sidebar.active);
                    assertTrue(screen.clearRoute.isVisible());
                    assertFalse(host.maximised);
                    assertTrue(host.visible);
                    host.syncFrame(null, null, null);
                    assertFalse(host.visible);
                } finally {
                    host.dispose();
                    screen.stop();
                }
                host.expand();
                assertFalse(host.maximised);
                assertFalse(host.visible);
            }
        });
    }

    @Test
    public void foldedWindowCanExpandAndRestoreWithoutUnfolding() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = new MapScreen(null, new OuterFrameConfig() {});
            BigWindow host = new BigWindow(null, screen);
            try {
                screen.sidebar.setExpanded(false);
                host.expand();
                assertTrue(host.maximised);
                assertFalse(screen.sidebar.expanded);
                host.escape();
                assertFalse(host.maximised);
                assertFalse(screen.sidebar.expanded);
            } finally {
                host.dispose();
                screen.stop();
            }
        });
    }

    @Test
    public void missingOrTransientCanvasNeverDisplaysMap() {
        Rectangle game = new Rectangle(0, 0, 765, 503);
        Rectangle desktop = new Rectangle(-600, 24, 1642, 995);
        assertNull(MapPlacement.resolve(null, desktop.getSize(), desktop, true, Snap.BOTTOM, 7));
        assertNull(MapPlacement.resolve(game, null, desktop, true, Snap.BOTTOM, 7));
        assertNull(MapPlacement.resolve(game, new Dimension(764, 503), desktop, false, Snap.BOTTOM, 7));
        assertNull(MapPlacement.resolve(game, new Dimension(765, 503), new Rectangle(), true, Snap.BOTTOM, 7));
        assertNotNull(MapPlacement.resolve(game, desktop.getSize(), desktop, false, Snap.BOTTOM, 7));
    }

    @Test
    public void searchEscapeAndMLeaveKeysUnconsumed() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JTextField field = new JTextField();
            BigWindow.typable(field);
            for (int key : new int[]{KeyEvent.VK_ESCAPE, KeyEvent.VK_M, KeyEvent.VK_ENTER}) {
                KeyEvent e = new KeyEvent(field, KeyEvent.KEY_RELEASED, 0, 0, key, KeyEvent.CHAR_UNDEFINED);
                for (var listener : field.getKeyListeners()) {
                    listener.keyReleased(e);
                }
                assertFalse(e.isConsumed());
            }
        });
    }
}

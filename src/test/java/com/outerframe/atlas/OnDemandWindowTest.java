package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import com.outerframe.PanelFixture;
import com.outerframe.PinnedMapHost.Mode;
import com.outerframe.SceneClip;
import java.awt.Canvas;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JComponent;
import javax.swing.JLayer;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.config.Keybind;
import net.runelite.client.events.ConfigChanged;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Use the real Swing controls and host with a simulated game canvas and native window. */
public class OnDemandWindowTest {
    static final class Preferences implements OuterFrameConfig {
        boolean pinned, preferFull, vertical, invert;
        boolean withPanels, fillCorners, noLeft, noRight, fillHeight;
        @Override public boolean fillPanelCorners() { return fillCorners; }
        @Override public boolean topPanel() { return withPanels; }
        @Override public boolean leftPanel() { return withPanels && !vertical && !noLeft; }
        @Override public boolean rightPanel() { return withPanels && !noRight; }
        @Override public boolean bottomPanel() { return withPanels && vertical; }
        @Override public boolean fillGap() { return withPanels; }
        Background style = Background.ESPRESSO;
        @Override public Background background() { return style; }
        int gap = 18;
        @Override public int mapGap() { return gap; }
        @Override public boolean invertMapSide() { return invert; }
        String custom = "";
        String modern = "";
        @Override public String mapModernBounds() { return modern; }
        @Override public boolean fullScreenDefault() { return preferFull; }
        @Override public boolean verticalMap() { return vertical; }
        @Override public String mapHorizontalBounds() { return custom; }
        @Override public String mapVerticalBounds() { return custom; }
        @Override public MapSizing mapSizing() {
            return !custom.isEmpty() ? MapSizing.CUSTOM : fillHeight ? MapSizing.FILL : MapSizing.FIT;
        }
        Preset scale = Preset.CLASSIC;
        @Override public boolean pinnedMap() { return true; }
        @Override public Keybind mapHotkey() { return new Keybind(KeyEvent.VK_M, KeyEvent.CTRL_DOWN_MASK); }
        @Override public boolean showMapPanel() { return pinned; }
        @Override public Preset preset() { return scale; }
    }

    static final class Desktop implements AutoCloseable {
        final Preferences prefs = new Preferences();
        final Client client = mock(Client.class);
        final Frame owner = mock(Frame.class);
        final Canvas canvas = mock(Canvas.class);
        final JWindow map = mock(JWindow.class);
        final MapScreen screen = new MapScreen(null, prefs);
        final BigWindow host = new BigWindow(client, screen);
        final BigWindow.FirstClick handler = host.new FirstClick();
        final JLayer<JComponent> layer = new JLayer<>(host.frame(), handler);
        final Rectangle view = new Rectangle(-1680, 35, 1560, 970);
        final Rectangle game = new Rectangle(300, 60, 765, 503);
        final Rectangle shown = new Rectangle();
        boolean showing, mini, mapFocused;
        Desktop() {
            when(client.getCanvas()).thenReturn(canvas);
            when(canvas.getParent()).thenReturn(owner);
            when(canvas.isShowing()).thenReturn(true);
            when(canvas.getSize()).thenAnswer(i -> view.getSize());
            when(canvas.getLocationOnScreen()).thenAnswer(i -> view.getLocation());
            when(owner.isShowing()).thenReturn(true);
            when(owner.isActive()).thenReturn(true);
            when(owner.getExtendedState()).thenAnswer(i -> mini ? Frame.ICONIFIED : Frame.NORMAL);
            when(map.getOwner()).thenReturn(owner);
            when(map.getBounds()).thenAnswer(i -> new Rectangle(shown));
            when(map.isVisible()).thenAnswer(i -> showing);
            when(map.isShowing()).thenAnswer(i -> showing);
            when(map.isFocused()).thenAnswer(i -> mapFocused);
            doAnswer(i -> { showing = i.getArgument(0); return null; }).when(map).setVisible(anyBoolean());
            doAnswer(i -> {
                shown.setBounds((Rectangle) i.getArgument(0));
                layer.setSize(shown.getSize());
                layer.doLayout();
                layer.getView().doLayout();
                screen.doLayout();
                screen.sidebar.doLayout();
                return null;
            }).when(map).setBounds(any(Rectangle.class));
            host.window = map;
        }
        void browse() {
            var v = screen.view;
            v.setFollowing(false);
            v.setPlayer(new WorldPoint(3200, 3240, 1));
            v.choosePlane(2);
            v.jumpOrAnimate(true, 3000.5, 9550.5, 0);
            assertFalse(v.following);
        }
        void checkTracking() {
            var v = screen.view;
            assertTrue(v.following);
            assertEquals(3200.5, v.centerX, 0);
            assertEquals(3240.5, v.centerY, 0);
            assertEquals(1, v.plane);
            assertEquals(v.playerZoom(), v.zoom, 0);
            assertNull(v.selected());
        }
        void sync() {
            host.syncFrame(game, view.getSize(), Mode.CLASSIC);
        }
        void check(boolean ready, boolean visible, boolean expanded) {
            assertEquals(ready, host.canOpen);
            assertEquals(visible, host.visible);
            assertEquals(visible, host.isOpen());
            assertEquals(expanded, host.maximised);
            if (visible && expanded) {
                Rectangle expected = new Rectangle(game);
                expected.translate(view.x, view.y);
                if (!host.floating) assertFalse(screen.detached);
                assertEquals(expected, screen.detached ? host.terrain.getBounds() : shown);
            }
            if (visible && !expanded) {
                assertTrue(view.contains(shown));
                assertEquals(view.y + game.y + game.height + prefs.mapGap(), shown.y);
            }
        }
        @Override public void close() {
            host.dispose();
            screen.stop();
        }
    }

    static BufferedImage paintPanel(Desktop d) {
        var panel = new BufferedImage(d.shown.width, d.shown.height, BufferedImage.TYPE_INT_RGB);
        var g = panel.createGraphics();
        try {
            d.layer.paint(g);
        } finally {
            g.dispose();
        }
        return panel;
    }

    // Compare all exposed pixels of the restore window with the same area of the game canvas.
    static void assertRestoreBackdrop(Desktop d, double scale) {
        var actual = paintPanel(d);
        var background = d.prefs.style == null ? OuterFrameConfig.Background.ESPRESSO.color : d.prefs.style.color;
        var canvas = new BufferedImage((int) Math.round(d.view.width / scale),
            (int) Math.round(d.view.height / scale), BufferedImage.TYPE_INT_RGB);
        var g = canvas.createGraphics();
        try {
            g.setColor(background);
            g.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
            SceneClip.drawFramedGame(g, d.game, background, null, false);
        } finally {
            g.dispose();
        }
        var bronze = new Rectangle(8, 8, 29, 29);
        for (int y = 0; y < actual.getHeight(); y++) {
            for (int x = 0; x < actual.getWidth(); x++) {
                if (bronze.contains(x, y)) continue;
                int u = (int) ((d.shown.x - d.view.x + x + .5) / scale);
                int v = (int) ((d.shown.y - d.view.y + y + .5) / scale);
                assertEquals(canvas.getRGB(u, v), actual.getRGB(x, y));
            }
        }
    }

    private static void checkCapture(Desktop d, BufferedImage panel) {
        var capture = new BufferedImage(d.view.width, d.view.height, BufferedImage.TYPE_INT_ARGB);
        var g = capture.createGraphics();
        try {
            d.host.panelOverlay.paintDock(g);
        } finally {
            g.dispose();
        }
        if (panel == null) {
            assertTrue(java.util.Arrays.stream(((java.awt.image.DataBufferInt) capture.getRaster()
                .getDataBuffer()).getData()).allMatch(pixel -> pixel == 0));
        } else {
            int x = d.shown.x - d.view.x, y = d.shown.y - d.view.y;
            int w = panel.getWidth(), h = panel.getHeight();
            assertArrayEquals(panel.getRGB(0, 0, w, h, null, 0, w), capture.getRGB(x, y, w, h, null, 0, w));
            assertEquals(0, capture.getRGB(x, y - 1));
        }
    }

    private static BufferedImage paintButton(DockButton button) {
        var image = new BufferedImage(button.getWidth(), button.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            button.paint(g);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static void assertFloatingPlus(BufferedImage minus, Rectangle face, BufferedImage plus) {
        assertEquals(0xff190f0b, minus.getRGB(face.x + 22, face.y + 22));
        assertEquals(0xff190f0b, plus.getRGB(22, 22));
        assertEquals(0xff190f0b, plus.getRGB(22, 16));
        assertEquals(0xff190f0b, plus.getRGB(22, 28));
        // Preserve every pixel of bronze except the new vertical stroke and its shadow.
        Rectangle key = new Rectangle(8, 8, 29, 29);
        Rectangle stroke = new Rectangle(20, 14, 4, 18);
        for (int y = 0; y < plus.getHeight(); y++) {
            for (int x = 0; x < plus.getWidth(); x++) {
                if (!key.contains(x, y)) assertEquals(0, plus.getRGB(x, y));
                else if (!stroke.contains(x, y)) assertEquals(minus.getRGB(face.x + x, face.y + y), plus.getRGB(x, y));
            }
        }
    }

    private static void hideDock(Desktop d) {
        d.screen.doLayout();
        d.screen.sidebar.doLayout();
        var button = d.screen.minimize;
        assertTrue(button.isVisible());
        var minus = paintButton(button);
        var bounds = button.face();
        var key = new Rectangle(bounds);
        key.translate(-button.getX(), -button.getY());
        assertEquals(new Dimension(45, 45), bounds.getSize());
        assertSame(button, SwingUtilities.getDeepestComponentAt(d.layer,
            (int) bounds.getCenterX(), (int) bounds.getCenterY()));
        bounds.translate(d.shown.x, d.shown.y);
        button.doClick(0);
        assertTrue(d.host.minimized());
        assertEquals(bounds, d.shown);
        assertFalse(SwingUtilities.isDescendingFrom(d.screen, d.layer));
        assertEquals(new Rectangle(0, 0, 45, 45), d.host.restore.getBounds());
        for (int x : new int[]{0, 22, 44}) for (int y : new int[]{0, 22, 44}) {
            assertSame(d.host.restore, SwingUtilities.getDeepestComponentAt(d.layer, x, y));
        }
        assertFloatingPlus(minus, key, paintButton(d.host.restore));
    }

    private static AtomicReference<java.awt.Shape> supportCorner(Desktop d) {
        java.awt.GraphicsConfiguration gc = mock(java.awt.GraphicsConfiguration.class);
        java.awt.GraphicsDevice device = mock(java.awt.GraphicsDevice.class);
        when(d.map.getGraphicsConfiguration()).thenReturn(gc);
        when(gc.getDevice()).thenReturn(device);
        when(device.isWindowTranslucencySupported(java.awt.GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT))
            .thenReturn(true);
        AtomicReference<java.awt.Shape> mask = new AtomicReference<>();
        doAnswer(i -> {
            mask.set(i.getArgument(0));
            return null;
        }).when(d.map).setShape(any());
        return mask;
    }

    @Test public void floatingKeyKeepsTheSameTargetAndBorderOnAllSides() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.game.x = 413;
                var mask = supportCorner(d);
                for (boolean portrait : new boolean[]{false, true}) {
                    d.prefs.vertical = portrait;
                    for (boolean switchSides : new boolean[]{false, true}) {
                        d.prefs.invert = switchSides;
                        d.game.y = switchSides ? 380 : 60;
                        for (int gap : new int[]{0, 1, 2, 3, 4, 18, 48}) {
                            d.prefs.gap = gap;
                            d.sync();
                            Rectangle game = new Rectangle(d.game);
                            game.translate(d.view.x, d.view.y);
                            Rectangle dock = new Rectangle(d.shown);
                            assertFalse(game.intersects(dock));
                            assertNull(mask.get());
                            boolean right = portrait && !switchSides;
                            boolean bottom = !portrait && switchSides;
                            if (portrait) {
                                assertEquals(game.y, dock.y);
                                assertEquals(game.height, dock.height);
                                assertEquals(gap, right ? game.x - dock.x - dock.width : dock.x - game.x - game.width);
                            } else {
                                assertEquals(game.x, dock.x);
                                assertEquals(game.width, dock.width);
                                assertEquals(gap, bottom ? game.y - dock.y - dock.height : dock.y - game.y - game.height);
                            }
                            Rectangle target = new Rectangle(right ? dock.width - 45 : 0,
                                bottom ? dock.height - 45 : 0, 45, 45);
                            assertEquals(target, d.screen.minimize.face());
                            assertTrue(d.view.contains(dock));
                            assertEquals(new Rectangle(right ? dock.width - 57 : 0,
                                bottom ? dock.height - 57 : 0, 57, 57), d.screen.minimize.getBounds());
                            var minus = paintButton(d.screen.minimize);
                            int armX = right ? 7 : 50, armY = bottom ? 7 : 50;
                            int edgeX = right ? 51 : 6, edgeY = bottom ? 51 : 6;
                            assertEquals(MapSidebar.BRONZE.getRGB(), minus.getRGB(armX, edgeY));
                            assertEquals(MapSidebar.BRONZE.getRGB(), minus.getRGB(edgeX, armY));
                            hideDock(d);
                            target.translate(dock.x, dock.y);
                            assertEquals(target, d.shown);
                            assertFalse(game.intersects(d.shown));
                            assertNull(mask.get());
                            assertRestoreBackdrop(d, 1);
                            d.host.restore.doClick(0);
                            assertEquals(dock, d.shown);
                            assertNull(mask.get());
                        }
                    }
                }
            }
        });
    }

    @Test public void framedCapturePreservesRivetsAndDoesNotBlackOutAdjacentOverlays() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                when(d.client.getCanvasWidth()).thenReturn(d.view.width);
                when(d.client.getCanvasHeight()).thenReturn(d.view.height);
                var mask = supportCorner(d);
                d.sync();
                assertNull(mask.get());
                var panel = paintPanel(d);
                var capture = new BufferedImage(d.view.width, d.view.height, BufferedImage.TYPE_INT_ARGB);
                var brush = capture.createGraphics();
                try {
                    d.host.panelOverlay.paintDock(brush);
                } finally {
                    brush.dispose();
                }
                int x = d.shown.x - d.view.x, y = d.shown.y - d.view.y;
                // Every pixel of the rectangular panel, including both flush edges, is captured.
                assertEquals(d.game.x, x);
                assertEquals(d.game.y + d.game.height + d.prefs.gap, y);
                int w = panel.getWidth(), h = panel.getHeight();
                assertArrayEquals(panel.getRGB(0, 0, w, h, null, 0, w), capture.getRGB(x, y, w, h, null, 0, w));
                for (int col = x; col < x + w; col++) {
                    assertEquals(0, capture.getRGB(col, y - 1));
                    assertEquals(0, capture.getRGB(col, y + h));
                }
                for (int row = y; row < y + h; row++) {
                    assertEquals(0, capture.getRGB(x - 1, row));
                    assertEquals(0, capture.getRGB(x + w, row));
                }
                for (var p : new java.awt.Point[]{new java.awt.Point(50, 6), new java.awt.Point(6, 50)}) {
                    assertEquals(MapSidebar.BRONZE.getRGB(), capture.getRGB(x + p.x, y + p.y));
                }
                assertNotEquals(MapSidebar.BRONZE.getRGB(), capture.getRGB(x + 6, y + 6));
                assertEquals(0xff190f0b, panel.getRGB(22, 22));
                d.host.expandFromPanel();
                assertNull(mask.get());
                assertTrue(d.screen.view.dockButton.isEmpty());
                d.host.expand();
                assertNull(mask.get());
                d.host.escape();
                assertNull(mask.get());
                verify(d.map, never()).setShape(any(java.awt.Shape.class));
            }
        });
    }

    @Test public void restoreCornersFollowBackgroundWithoutMovingTheDock() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.prefs.gap = 3; // The shadow crosses the key's background.
                d.sync();
                Rectangle dock = new Rectangle(d.shown);
                hideDock(d);
                Rectangle button = new Rectangle(d.shown);
                assertEquals(OuterFrameConfig.Background.ESPRESSO.color, d.layer.getView().getBackground());
                for (OuterFrameConfig.Background style : OuterFrameConfig.Background.values()) {
                    d.prefs.style = style;
                    d.host.refreshRestoreBackground();
                    assertEquals(style.color, d.layer.getView().getBackground());
                    assertRestoreBackdrop(d, 1);
                    assertTrue(d.host.minimized());
                    assertEquals(button, d.shown);
                }
                d.host.restore.doClick(0);
                assertEquals(dock, d.shown);
            }
        });
    }

    @Test public void restoreRequiresNeitherWindowShapesNorTranslucency() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.prefs.style = null;
                d.sync();
                assertEquals(d.view.y + d.game.y + d.game.height + d.prefs.gap, d.shown.y);
                Rectangle dock = new Rectangle(d.shown);
                verify(d.map, never()).setShape(any(java.awt.Shape.class));
                hideDock(d);
                assertRestoreBackdrop(d, 1);
                d.host.restore.doClick(0);
                assertEquals(dock, d.shown);
                hideDock(d);
                d.host.restore.doClick(0);
                assertEquals(dock, d.shown);
                verify(d.map, never()).setShape(any());
                verify(d.map, never()).setOpacity(anyFloat());
            }
        });
    }

    @Test public void minimizeLeavesOnlyTheSameHitTargetWithoutChangingDockOrRoute() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.game.x = 421;
                d.screen.setRouteClear(() -> fail("Hiding the dock cleared a route"));
                for (boolean vertical : new boolean[]{false, true}) {
                    d.prefs.vertical = vertical;
                    for (boolean invert : new boolean[]{false, true}) {
                        d.prefs.invert = invert;
                        d.game.y = invert ? 385 : 60;
                        d.sync();
                        for (boolean open : new boolean[]{true, false}) {
                            d.screen.sidebar.setExpanded(open);
                            d.browse();
                            double x = d.screen.view.centerX, y = d.screen.view.centerY, zoom = d.screen.view.zoom;
                            Rectangle game = new Rectangle(d.game), dock = new Rectangle(d.shown);
                            hideDock(d);
                            Rectangle minimized = new Rectangle(d.shown);
                            for (int i = 0; i < 4; i++) {
                                d.sync();
                                assertEquals(minimized, d.shown);
                                assertEquals(game, d.game);
                            }
                            d.host.restore.doClick(0);
                            assertFalse(d.host.minimized());
                            assertEquals(dock, d.shown);
                            assertEquals(game, d.game);
                            assertEquals(open, d.screen.sidebar.expanded);
                            assertFalse(d.screen.view.following);
                            assertEquals(x, d.screen.view.centerX, 0);
                            assertEquals(y, d.screen.view.centerY, 0);
                            assertEquals(zoom, d.screen.view.zoom, 0);
                            assertTrue(d.screen.clearRoute.isVisible());
                        }
                    }
                }
            }
        });
    }

    @Test public void dockRestoresItsSelectedSpanButExpandsOnlyOverTheGame() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = d.prefs.withPanels = true;
                d.prefs.gap = 0;
                d.view.setSize(1720, 1080);
                Dimension logical = d.view.getSize();
                for (boolean corners : new boolean[]{false, true})
                for (boolean vertical : new boolean[]{false, true}) {
                    d.prefs.fillCorners = corners;
                    d.prefs.vertical = vertical;
                    for (boolean invert : new boolean[]{false, true}) {
                        d.prefs.invert = invert;
                        PanelFixture layout = new PanelFixture(d.prefs, logical, d.view.getSize());
                        d.game.setBounds(layout.game);
                        d.host.syncFrame(d.game, logical, Mode.CLASSIC, layout.panels);
                        Rectangle game = MapPlacement.physical(d.game, logical, d.view);
                        Rectangle dock = new Rectangle(d.shown);
                        assertEquals(vertical, d.screen.sidebar.vertical);
                        if (vertical) {
                            assertEquals(game.y, dock.y);
                            assertEquals(503 + 110, dock.height);
                            assertEquals(210, invert ? dock.x - (game.x + 765 + 210)
                                : game.x - (dock.x + dock.width));
                        } else {
                            assertEquals(game.x - (corners ? 210 : 0), dock.x);
                            assertEquals(corners ? 1185 : 765, dock.width);
                            assertEquals(64, invert ? game.y - 36 - (dock.y + dock.height)
                                : dock.y - (game.y + 503));
                        }
                        hideDock(d);
                        Rectangle key = new Rectangle(d.shown);
                        d.host.syncFrame(d.game, logical, Mode.CLASSIC, layout.panels);
                        assertEquals(key, d.shown);
                        d.host.restore.doClick(0);
                        assertEquals(dock, d.shown);
                        d.screen.sidebar.window.doClick(0);
                        assertTrue(d.screen.detached);
                        assertEquals(game, d.host.terrain.getBounds());
                        assertEquals(dock, d.shown);
                        d.host.terrain.exit.doClick(0);
                        assertFalse(d.screen.detached);
                        assertEquals(dock, d.shown);
                        assertEquals(0, d.prefs.gap);
                    }
                }
            }
        });
    }

    @Test public void stoneDoorsLeaveMapInputAndTheRestoreButtonOnTheActualMap() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = d.prefs.withPanels = true;
                Dimension canvas = new Dimension(1500, 960);
                d.view.setSize(1771, 1134);
                for (boolean invert : new boolean[]{true, false})
                for (boolean fill : new boolean[]{false, true})
                for (int mask : new int[]{1, 2, 3, 0}) {
                    d.prefs.noLeft = (mask & 1) == 0;
                    d.prefs.noRight = (mask & 2) == 0;
                    d.prefs.invert = invert;
                    d.prefs.fillHeight = fill;
                    PanelFixture layout = new PanelFixture(d.prefs, canvas, d.view.getSize());
                    d.game.setBounds(layout.game);
                    d.host.syncFrame(d.game, canvas, Mode.CLASSIC, layout.panels);
                    Rectangle game = MapPlacement.physical(d.game, canvas, d.view);
                    Rectangle shown = new Rectangle(d.shown);
                    assertEquals(game.x, shown.x);
                    assertEquals(game.width, shown.width);
                    if (fill) assertEquals(invert ? d.view.y : d.view.getMaxY(),
                        invert ? shown.y : shown.getMaxY(), 0);
                    assertEquals(d.prefs.noLeft ? BigWindow.EDGE : 0, d.screen.getX());
                    assertEquals(shown.width - (d.prefs.noRight ? BigWindow.EDGE : 0),
                        d.screen.getX() + d.screen.getWidth());
                    var minus = paintButton(d.screen.minimize);
                    int outer = minus.getRGB(3, invert ? minus.getHeight() - 4 : 3);
                    assertEquals(d.prefs.noLeft, (outer >>> 24) != 0);
                    Rectangle key = d.screen.minimize.face();
                    assertEquals(d.prefs.noLeft ? 0 : 3, key.x);
                    assertEquals(d.prefs.noLeft ? 0 : 5, invert ? shown.height - key.y - key.height : key.y);
                    key.translate(shown.x, shown.y);
                    d.screen.minimize.doClick(0);
                    assertEquals(key, d.shown);
                    d.host.restore.doClick(0);
                    assertEquals(shown, d.shown);
                }
                d.prefs.noLeft = d.prefs.noRight = false;
                d.prefs.custom = "124:316:457:310";
                for (boolean corners : new boolean[]{true, false}) {
                    d.prefs.fillCorners = corners;
                    PanelFixture layout = new PanelFixture(d.prefs, canvas, d.view.getSize());
                    d.host.syncFrame(layout.game, canvas, Mode.CLASSIC, layout.panels);
                    assertEquals(new Rectangle(d.view.x + 124, d.view.y + 316, 457, 310), d.shown);
                    assertEquals(BigWindow.EDGE, d.screen.getX());
                    assertEquals(457 - 2 * BigWindow.EDGE, d.screen.getWidth());
                }
            }
        });
    }

    @Test public void minimizingTheCompassPadExitsAndHidesTheDockInOneClick() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.game.x = 421;
                d.screen.setRouteClear(() -> fail("Minimizing the controls cleared a route"));
                for (boolean vertical : new boolean[]{false, true}) {
                    d.prefs.vertical = vertical;
                    for (boolean invert : new boolean[]{false, true}) {
                        d.prefs.invert = invert;
                        d.game.y = invert ? 385 : 60;
                        d.sync();
                        Rectangle dock = new Rectangle(d.shown);
                        for (boolean open : new boolean[]{true, false}) {
                            d.screen.sidebar.setExpanded(open);
                            d.screen.doLayout();
                            d.screen.sidebar.doLayout();
                            Rectangle button = d.screen.minimize.getBounds();
                            d.host.expandFromPanel();
                            assertTrue(d.screen.detached);
                            assertTrue(d.screen.pad.isVisible());
                            assertEquals(button, d.screen.minimize.getBounds());
                            assertTrue(d.screen.view.dockButton.isEmpty());
                            d.browse();
                            d.screen.search.setText("varrock");
                            hideDock(d);
                            assertFalse(d.host.maximised);
                            assertFalse(d.host.floating);
                            assertFalse(d.screen.detached);
                            assertFalse(d.screen.pad.isVisible());
                            assertTrue(d.screen.search.getText().isEmpty());
                            assertSame(d.screen, d.screen.view.getParent());
                            d.checkTracking();
                            d.sync();
                            assertTrue(d.host.minimized());
                            checkCapture(d, null);
                            d.host.restore.doClick(0);
                            assertEquals(dock, d.shown);
                            assertFalse(d.host.maximised);
                            assertTrue(d.screen.clearRoute.isVisible());
                            d.checkTracking();
                            d.host.openDefault();
                            assertTrue(d.screen.detached);
                            d.host.escape();
                            assertFalse(d.host.minimized());
                            assertEquals(dock, d.shown);
                        }
                    }
                }
            }
        });
    }

    @Test public void fullFrameMinimizeReturnsToTheDockTargetEvenOnNarrowDocks() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.prefs.preferFull = true;
                d.screen.setRouteClear(() -> fail("Fullscreen exit cleared the route"));
                for (String size : new String[]{"", "25:640:330:200"}) {
                    d.prefs.custom = size;
                    d.sync();
                    Rectangle dock = new Rectangle(d.shown);
                    hideDock(d);
                    Rectangle show = new Rectangle(d.shown);
                    for (boolean direct : new boolean[]{true, false}) {
                        if (direct) {
                            d.host.openDefault();
                        } else {
                            d.host.openFloating();
                            d.host.expand();
                        }
                        d.check(true, true, true);
                        assertFalse(d.host.floating);
                        assertFalse(d.host.minimized());
                        assertTrue(d.screen.minimize.isVisible());
                        var obstruction = SwingUtilities.convertRectangle(d.screen.minimize.getParent(),
                            d.screen.minimize.getBounds(), d.screen.view);
                        assertEquals(obstruction.intersection(new Rectangle(d.screen.view.getSize())),
                            d.screen.view.dockButton);
                        d.browse();
                        d.screen.minimize.doClick(0);
                        d.checkTracking();
                        assertFalse(d.host.maximised);
                        assertTrue(d.host.minimized());
                        assertTrue(d.screen.clearRoute.isVisible());
                        assertEquals(show, d.shown);
                    }
                    d.host.restore.doClick(0);
                    assertEquals(dock, d.shown);
                }
                d.host.expand();
                d.prefs.pinned = false;
                d.sync();
                assertFalse(d.screen.minimize.isVisible());
                d.host.escape();
                d.check(true, false, false);
            }
        });
    }

    @Test public void hotkeyRestoresMinimizedDockAndOpensTheRequestedView() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.sync();
                Rectangle dock = new Rectangle(d.shown);
                MapShortcuts keys = new MapShortcuts(d.client, d.prefs, d.host);
                for (boolean full : new boolean[]{false, true}) {
                    d.prefs.preferFull = full;
                    d.screen.sidebar.setExpanded(false);
                    hideDock(d);
                    KeyEvent press = new KeyEvent(d.canvas, KeyEvent.KEY_PRESSED, 0,
                        KeyEvent.CTRL_DOWN_MASK, KeyEvent.VK_M, 'm');
                    keys.keyPressed(press);
                    assertTrue(press.isConsumed());
                    keys.keyReleased(new KeyEvent(d.canvas, KeyEvent.KEY_RELEASED, 1, 0, KeyEvent.VK_M, 'm'));
                    d.check(true, true, true);
                    assertFalse(d.host.minimized());
                    assertEquals(!full, d.screen.detached);
                    assertEquals(!full, d.screen.pad.isVisible());
                    assertFalse(d.screen.sidebar.expanded);
                    assertTrue(d.screen.minimize.isVisible());
                    assertEquals(!full, d.screen.view.dockButton.isEmpty());
                    d.host.escape();
                    assertEquals(dock, d.shown);
                    assertFalse(d.screen.sidebar.expanded);
                    assertTrue(d.screen.minimize.isVisible());
                }
            }
        });
    }

    private static void clickGlobe(Desktop d, String option) {
        boolean direct = option.equals("World Map");
        MapShortcuts keys = new MapShortcuts(d.client, d.prefs, d.host);
        MenuEntry entry = mock(MenuEntry.class);
        when(entry.getParam1()).thenReturn(InterfaceID.Orbs.WORLDMAP);
        when(entry.getType()).thenReturn(MenuAction.CC_OP);
        when(entry.getOption()).thenReturn(option);
        if (!direct) keys.onMenuOpened(new MenuOpened());
        keys.mousePressed(new MouseEvent(d.canvas, MouseEvent.MOUSE_PRESSED, 0,
            MouseEvent.BUTTON1_DOWN_MASK, 1, 1, 1, false, MouseEvent.BUTTON1));
        var click = new MenuOptionClicked(entry);
        keys.onMenuOptionClicked(click);
        assertTrue(click.isConsumed());
    }

    @Test public void everyGlobeShortcutRevealsAMinimizedDock() throws Exception {
        for (String option : new String[]{"World Map", "Floating World Map", "Fullscreen World Map"}) {
            AtomicReference<Desktop> ref = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                Desktop d = new Desktop();
                ref.set(d);
                d.prefs.pinned = true;
                d.prefs.preferFull = option.equals("Floating World Map");
                d.sync();
                hideDock(d);
                clickGlobe(d, option);
            });
            // The globe's action runs on the event queue after the original click.
            SwingUtilities.invokeAndWait(() -> {
                try (Desktop d = ref.get()) {
                    d.check(true, true, true);
                    assertFalse(d.host.minimized());
                    assertEquals(!option.startsWith("Fullscreen"), d.screen.detached);
                    assertTrue(d.screen.sidebar.expanded);
                    d.host.escape();
                    d.check(true, true, false);
                }
            });
        }
    }

    @Test public void explicitFullscreenGlobeFromRegularMapStillClosesDirectly() throws Exception {
        AtomicReference<Desktop> ref = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            Desktop d = new Desktop();
            ref.set(d);
            d.sync();
            d.host.openDefault();
            assertTrue(d.host.floating);
            d.browse();
            clickGlobe(d, "Fullscreen World Map");
        });
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = ref.get()) {
                d.check(true, true, true);
                assertFalse(d.host.floating);
                assertEquals("Exit Fullscreen (Esc)", d.screen.sidebar.window.getToolTipText());
                d.screen.sidebar.window.doClick(0);
                d.check(true, false, false);
                d.checkTracking();
            }
        });
    }

    @Test public void minimizedButtonFollowsOwnerAndRespectsTheDockSetting() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.prefs.custom = "12:34:320:200";
                d.sync();
                hideDock(d);
                Rectangle button = new Rectangle(d.shown);
                d.view.translate(300, 240);
                button.translate(300, 240);
                d.sync();
                assertEquals(button, d.shown);
                d.prefs.pinned = false;
                d.host.place();
                d.check(true, false, false);
                assertFalse(d.host.minimized());
                d.host.openDefault();
                assertFalse(d.screen.detached);
                d.host.escape();
                d.check(true, false, false);
                d.prefs.pinned = true;
                d.sync();
                assertEquals(new Dimension(320, 200), d.shown.getSize());
                assertEquals("12:34:320:200", d.prefs.custom);
            }
        });
    }

    @Test public void capturesOnlyTheVisiblePinnedPanel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                when(d.client.getCanvasWidth()).thenReturn(d.view.width);
                when(d.client.getCanvasHeight()).thenReturn(d.view.height);
                d.prefs.pinned = true;
                d.sync();
                var panel = paintPanel(d);
                checkCapture(d, panel);
                d.screen.minimize.doClick(0);
                checkCapture(d, null);
                paintPanel(d);
                checkCapture(d, null);
                d.host.restore.doClick(0);
                checkCapture(d, paintPanel(d));
                d.host.openFloating();
                checkCapture(d, null);
                d.host.expand();
                checkCapture(d, null);
                d.host.escape();
                checkCapture(d, paintPanel(d));
                d.prefs.pinned = false;
                d.host.place();
                checkCapture(d, null);
                d.prefs.pinned = true;
                d.sync();
                checkCapture(d, paintPanel(d));
                d.host.syncFrame(null, null, null);
                checkCapture(d, null);
            }
        });
    }

    @Test public void hiddenMapFollowsClientAndReopensWithRouteAfterExitButtonOrEscape() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.sync();
                d.check(true, false, false);
                assertSame(d.canvas, d.host.watchedCanvas);
                assertSame(d.owner, d.host.watchedFrame);
                verify(d.map, never()).setVisible(true);
                d.host.expand();
                d.host.expand();
                d.check(true, true, true);
                d.screen.setRouteClear(() -> fail("Closing the map must not clear a route"));
                d.browse();
                d.screen.sidebar.window.doClick(0);
                d.checkTracking();
                d.check(true, false, false);
                d.view.translate(1680, -25);
                d.host.place();
                d.check(true, false, false);
                d.host.expand();
                d.check(true, true, true);
                assertTrue(d.screen.clearRoute.isVisible());
                d.screen.search.setText("Falador");
                KeyEvent escape = new KeyEvent(d.screen.search, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ESCAPE,
                    KeyEvent.CHAR_UNDEFINED);
                d.handler.eventDispatched(escape, d.layer);
                assertTrue(escape.isConsumed());
                assertEquals("", d.screen.search.getText());
                assertTrue(d.screen.clearRoute.isVisible());
                d.check(true, false, false);
            }
        });
    }

    @Test public void escapeRestoresPinnedPanelThenLeavesBothPanelAndGameInputAlone() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.sync();
                d.check(true, true, false);
                Rectangle pinnedBounds = new Rectangle(d.shown);
                var keys = new MapShortcuts(d.client, d.prefs, d.host);
                d.host.expand();
                d.check(true, true, true);
                d.browse();
                KeyEvent close = new KeyEvent(d.canvas, KeyEvent.KEY_PRESSED, 1, 0,
                    KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED);
                keys.keyPressed(close);
                assertTrue(close.isConsumed());
                d.checkTracking();
                keys.keyReleased(new KeyEvent(d.canvas, KeyEvent.KEY_RELEASED, 2, 0,
                    KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
                d.check(true, true, false);
                assertEquals(pinnedBounds, d.shown);

                KeyEvent gameplay = new KeyEvent(d.canvas, KeyEvent.KEY_PRESSED, 3, 0,
                    KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED);
                keys.keyPressed(gameplay);
                assertFalse(gameplay.isConsumed());
                d.check(true, true, false);
                assertEquals(pinnedBounds, d.shown);
                d.browse();
                d.screen.search.setText("Varrock");
                KeyEvent inSearch = new KeyEvent(d.screen.search, KeyEvent.KEY_PRESSED, 4, 0,
                    KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED);
                d.handler.eventDispatched(inSearch, d.layer);
                assertTrue(inSearch.isConsumed());
                assertFalse(d.screen.view.following);
                assertEquals("", d.screen.search.getText());
                d.check(true, true, false);
                assertEquals(pinnedBounds, d.shown);
            }
        });
    }

    @Test public void currentPinAndMapOnlyPresetDetermineTheReturnDestination() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.sync();
                d.check(true, true, false);
                d.screen.sidebar.window.doClick(0);
                d.check(true, true, true);
                d.prefs.pinned = false;
                d.host.place();
                d.check(true, true, true);
                d.host.escape();
                d.check(true, false, false);
                d.host.expand();
                d.prefs.pinned = true;
                d.host.place();
                d.check(true, true, true);
                d.host.escape();
                d.check(true, true, false);
                d.prefs.scale = OuterFrameConfig.Preset.OFF;
                d.host.place();
                d.check(true, false, false);
                d.host.expand();
                d.check(true, true, true);
                d.host.escape();
                d.check(true, false, false);
                d.prefs.scale = OuterFrameConfig.Preset.CLASSIC;
                d.host.place();
                d.check(true, true, false);
            }
        });
    }

    @Test public void pinWithNoMarginStillAllowsFullCanvasUntilItBecomesTooSmall() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.view.setSize(765, 503);
                d.game.setBounds(0, 0, 765, 503);
                d.sync();
                d.check(true, false, false);
                d.host.expand();
                d.check(true, true, true);
                assertFalse(d.screen.minimize.isVisible());
                d.host.escape();
                d.check(true, false, false);
                for (Dimension tiny : new Dimension[]{new Dimension(319, 503), new Dimension(765, 199)}) {
                    d.view.setSize(tiny);
                    d.host.place();
                    d.host.expand();
                    d.check(false, false, false);
                }
                d.view.setSize(1400, 950);
                d.sync();
                d.check(true, true, false);
            }
        });
    }

    @Test public void minimiseAndLogoutSuppressDelayedOpenAndDoNotReopenNextSession() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.sync();
                when(d.client.getCanvas()).thenReturn(null);
                d.sync();
                d.host.place();
                d.check(false, false, false);
                when(d.client.getCanvas()).thenReturn(d.canvas);
                d.sync();
                d.check(true, false, false);
                d.mini = true;
                d.host.gameFocus.windowIconified(null);
                d.host.expand();
                d.check(false, false, false);
                d.mini = false;
                d.host.place();
                d.host.expand();
                d.check(true, true, true);
                d.mini = true;
                d.host.place();
                d.check(false, false, true);
                d.mini = false;
                d.host.place();
                d.check(true, true, true);
                d.host.syncFrame(null, null, null);
                d.host.expand();
                d.host.place();
                d.check(false, false, false);
                d.sync();
                d.check(true, false, false);
                d.host.expand();
                d.host.dispose();
                d.host.expand();
                d.sync();
                d.check(false, false, false);
                assertNull(d.host.watchedFrame);
                assertNull(d.host.watchedCanvas);
            }
        });
    }

    @Test public void sameShortcutOpensFromGameThenClosesFromMapLayer() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                MapShortcuts keys = new MapShortcuts(d.client, d.prefs, d.host);
                d.sync();
                for (boolean pin : new boolean[]{false, true}) {
                    d.prefs.pinned = pin;
                    d.host.place();
                    d.check(true, pin, false);
                    KeyEvent press = new KeyEvent(d.canvas, KeyEvent.KEY_PRESSED, 0,
                        KeyEvent.CTRL_DOWN_MASK, KeyEvent.VK_M, 'm');
                    keys.keyPressed(press);
                    assertTrue(press.isConsumed());
                    d.check(true, true, true);
                    assertTrue(d.host.floating);
                    assertEquals(pin, d.screen.detached);
                    keys.keyReleased(new KeyEvent(d.canvas, KeyEvent.KEY_RELEASED, 1, 0, KeyEvent.VK_M, 'm'));
                    d.browse();
                    d.screen.search.setText("Camelot");
                    KeyEvent close = new KeyEvent(d.screen.search, KeyEvent.KEY_PRESSED, 2,
                        KeyEvent.CTRL_DOWN_MASK, KeyEvent.VK_M, 'm');
                    d.handler.eventDispatched(close, d.layer);
                    assertTrue(close.isConsumed());
                    d.check(true, pin, false);
                    d.checkTracking();
                    keys.keyReleased(new KeyEvent(d.canvas, KeyEvent.KEY_RELEASED, 3, 0, KeyEvent.VK_M, 'm'));
                }
            }
        });
    }

    @Test public void hidingFocusedSearchReturnsKeysToTheActiveGame() throws Exception {
        AtomicReference<Desktop> ref = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            Desktop d = new Desktop();
            ref.set(d);
            d.sync();
            d.host.expand();
            d.mapFocused = true;
            d.screen.search.setText("Lumbridge");
            d.host.escape();
        });
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = ref.get()) {
                d.check(true, false, false);
                verify(d.map).setFocusableWindowState(false);
                verify(d.canvas).requestFocusInWindow();
            }
        });
    }

    @Test public void floatingKeepsThePanelAndReparentsOnlyOneMapOnEverySide() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.game.x = 421;
                for (boolean side : new boolean[]{false, true}) {
                    d.prefs.vertical = side;
                    d.sync();
                    Rectangle dock = new Rectangle(d.shown);
                    d.screen.sidebar.setExpanded(false);
                    d.host.openDefault();
                    d.check(true, true, true);
                    assertEquals(dock, d.shown);
                    assertEquals(side, d.screen.sidebar.vertical);
                    assertFalse(d.screen.sidebar.expanded);
                    assertTrue(d.screen.pad.isVisible());
                    assertSame(d.host.terrain, d.screen.view.getParent());
                    assertFalse(d.screen.closeCorner.isVisible());
                    assertTrue(d.screen.view.cornerButtons);
                    assertEquals(765 - 2 * BigWindow.EDGE, d.screen.view.getWidth());
                    assertEquals(503 - BigWindow.TOP - BigWindow.BOTTOM, d.screen.view.getHeight());
                    d.browse();
                    d.host.openFloating();
                    assertFalse(d.screen.view.following);
                    d.host.terrain.exit.doClick(0);
                    assertTrue(d.host.visible);
                    assertFalse(d.host.maximised);
                    assertFalse(d.screen.sidebar.expanded);
                    assertFalse(d.screen.pad.isVisible());
                    assertFalse(d.screen.view.cornerButtons);
                    assertSame(d.screen, d.screen.view.getParent());
                    assertEquals(dock, d.shown);
                    d.checkTracking();
                }
            }
        });
    }

    @Test public void inlineAtOddScaleAlignsWithInventoryAndExitsWithoutAPanel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                Dimension logical = new Dimension(1291, 812);
                d.host.syncFrame(d.game, logical, Mode.CLASSIC);
                d.host.openDefault();
                assertTrue(d.host.floating);
                assertFalse(d.screen.detached);
                assertEquals(MapPlacement.physical(d.game, logical, d.view), d.shown);
                assertEquals(d.view.x + Math.round((d.game.x + 516) * d.view.width / (double) logical.width),
                    d.shown.x + BigWindow.EDGE + d.screen.sidebar.getX());
                assertTrue(d.screen.closeCorner.isVisible());
                assertFalse(d.screen.closeCorner.getBounds().intersects(d.screen.sidebar.icons.getBounds()));
                d.screen.sidebar.icons.doClick(0);
                d.screen.doLayout();
                d.screen.sidebar.doLayout();
                assertTrue(d.screen.iconsShown);
                assertFalse(d.screen.closeCorner.getBounds().intersects(d.screen.sidebar.icons.getBounds()));
                d.screen.closeCorner.doClick(0);
                d.check(true, false, false);
                assertFalse(d.screen.iconsShown);
            }
        });
    }

    @Test public void switchingBetweenLargeViewsKeepsTheRouteAndBrowsedPosition() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.prefs.preferFull = true;
                d.sync();
                d.host.openDefault();
                d.check(true, true, true);
                assertFalse(d.host.floating);
                d.screen.setRouteClear(() -> fail("Changing the map surface must keep the route"));
                d.browse();
                d.host.openFloating();
                assertTrue(d.screen.detached);
                assertEquals("Back to Dock", d.screen.sidebar.window.getText());
                assertEquals(0, d.screen.pad.getComponentCount());
                var full = d.host.terrain.fullScreen;
                var exit = d.host.terrain.exit;
                assertEquals("", full.getText());
                assertEquals("Fullscreen", full.getAccessibleContext().getAccessibleName());
                assertEquals(exit.getX(), full.getX());
                assertEquals(exit.getSize(), full.getSize());
                assertEquals(exit.getY(), d.host.terrain.getHeight() - full.getY() - full.getHeight());
                assertSame(full, SwingUtilities.getDeepestComponentAt(d.host.terrain, full.getX() + 14, full.getY() + 14));
                double zoom = d.screen.view.zoom;
                full.doClick(0);
                d.check(true, true, true);
                assertFalse(d.host.floating);
                assertFalse(d.screen.detached);
                assertSame(d.screen, d.screen.view.getParent());
                assertEquals(3000.5, d.screen.view.centerX, 0);
                assertEquals(9550.5, d.screen.view.centerY, 0);
                assertFalse(d.screen.view.following);
                assertEquals(zoom, d.screen.view.zoom, 0);
                assertEquals("Exit Fullscreen", d.screen.sidebar.window.getText());
                assertEquals("Return to map", d.screen.sidebar.window.getToolTipText());
                d.screen.view.jumpOrAnimate(true, 3024.5, 9505.5, 2);
                d.screen.sidebar.window.doClick(0);
                d.check(true, true, true);
                assertTrue(d.host.floating);
                assertTrue(d.screen.detached);
                assertSame(d.host.terrain, d.screen.view.getParent());
                assertEquals(3024.5, d.screen.view.centerX, 0);
                assertEquals(9505.5, d.screen.view.centerY, 0);
                assertEquals(2, d.screen.view.zoom, 0);
                assertFalse(d.screen.view.following);
                assertTrue(d.screen.clearRoute.isVisible());
                assertEquals("Back to Dock", d.screen.sidebar.window.getText());
                d.screen.sidebar.window.doClick(0);
                d.check(true, true, false);
                assertTrue(d.screen.clearRoute.isVisible());
                d.checkTracking();
            }
        });
    }

    @Test public void overlappingCustomPanelIsTemporarilyFoldedIntoGame() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.prefs.custom = "257:60:560:271";
                d.sync();
                Rectangle custom = new Rectangle(d.shown);
                d.host.openFloating();
                d.check(true, true, true);
                assertFalse(d.screen.detached);
                assertTrue(d.screen.closeCorner.isVisible());
                d.host.escape();
                assertEquals(custom, d.shown);
                assertEquals("257:60:560:271", d.prefs.custom);
            }
        });
    }

    @Test public void floatingSurvivesPanelChangesAndMinimizingAndEndsAtLogout() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.sync();
                d.host.openFloating();
                d.prefs.pinned = true;
                d.host.place();
                assertTrue(d.screen.detached);
                d.view.translate(83, 46);
                d.host.place();
                d.check(true, true, true);
                d.mini = true;
                d.host.place();
                d.check(false, false, true);
                assertSame(d.screen, d.screen.view.getParent());
                d.mini = false;
                d.host.place();
                assertTrue(d.screen.detached);
                d.prefs.pinned = false;
                d.host.place();
                d.check(true, true, true);
                assertFalse(d.screen.detached);
                assertTrue(d.screen.closeCorner.isVisible());
                d.host.syncFrame(null, null, null);
                d.check(false, false, false);
                assertFalse(d.host.floating);
                d.sync();
                d.check(true, false, false);
            }
        });
    }

    @Test public void sameClickOpensAndClosesTheGameSizedMapInBothPanelLayouts() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.game.x = 422;
                for (boolean vertical : new boolean[]{false, true}) {
                    d.prefs.vertical = vertical;
                    d.sync();
                    var screen = d.screen;
                    var button = screen.sidebar.window;
                    for (boolean route : new boolean[]{false, true}) {
                        screen.setRouteClear(route ? () -> fail("View change cleared a route") : null);
                        for (boolean expanded : new boolean[]{false, true}) {
                            screen.sidebar.setExpanded(expanded);
                            screen.doLayout();
                            screen.sidebar.doLayout();
                            assertEquals("Expand Map", button.getToolTipText());
                            assertEquals(expanded ? "Expand Map" : "", button.getText());
                            if (vertical) assertEquals("ENLARGE", button.glyph);
                            Rectangle panel = new Rectangle(d.shown);
                            Rectangle target = button.getBounds();
                            int x = (int) target.getCenterX(), y = (int) target.getCenterY();
                            assertSame(button, SwingUtilities.getDeepestComponentAt(screen, x, y));
                            button.doClick(0);
                            assertTrue(screen.detached);
                            assertEquals(panel, d.shown);
                            assertEquals(expanded, screen.sidebar.expanded);
                            assertEquals(target, button.getBounds());
                            assertEquals("Back to Dock (Esc)", button.getToolTipText());
                            assertEquals(expanded ? "Back to Dock" : "", button.getText());
                            if (vertical) assertEquals("RESTORE", button.glyph);
                            assertSame(button, SwingUtilities.getDeepestComponentAt(screen, x, y));
                            d.browse();
                            button.doClick(0);
                            assertFalse(d.host.maximised);
                            assertFalse(screen.detached);
                            assertEquals(panel, d.shown);
                            assertEquals(target, button.getBounds());
                            assertEquals("Expand Map", button.getToolTipText());
                            assertEquals(route, screen.clearRoute.isVisible());
                            d.checkTracking();
                        }
                    }
                }
            }
        });
    }

    @Test public void changingPreferenceRefreshesTheNextActionWithoutSwitchingTheCurrentView() throws Exception {
        var ref = new AtomicReference<Desktop>();
        AtlasService service = new AtlasService();
        ConfigChanged change = new ConfigChanged();
        change.setGroup(OuterFrameConfig.GROUP);
        change.setKey("fullScreenDefault");
        SwingUtilities.invokeAndWait(() -> {
            Desktop d = new Desktop();
            ref.set(d);
            d.prefs.pinned = true;
            d.sync();
            d.screen.doLayout();
            service.screen = d.screen;
            service.fullMap = d.host;
            assertEquals("Expand Map", d.screen.sidebar.window.getText());
            d.prefs.preferFull = true;
        });
        try {
            service.onConfigChanged(change);
            SwingUtilities.invokeAndWait(() -> {
                Desktop d = ref.get();
                var button = d.screen.sidebar.window;
                assertEquals("Fullscreen", button.getText());
                button.doClick(0);
                assertFalse(d.host.floating);
                d.check(true, true, true);
                assertEquals("Exit Fullscreen", button.getText());
                assertEquals("Exit Fullscreen (Esc)", button.getToolTipText());
                button.doClick(0);
                d.check(true, true, false);
                d.host.openFloating();
                d.browse();
                d.prefs.preferFull = false;
            });
            service.onConfigChanged(change);
            SwingUtilities.invokeAndWait(() -> {
                Desktop d = ref.get();
                assertTrue(d.screen.detached);
                assertFalse(d.screen.view.following);
                var button = d.screen.sidebar.window;
                assertEquals("Back to Dock", button.getText());
                button.doClick(0);
                assertEquals("Expand Map", button.getText());
                d.checkTracking();
            });
        } finally {
            SwingUtilities.invokeAndWait(() -> ref.get().close());
        }
    }

    @Test public void reopenWithHotkeyKeepsTheLastFoldInEitherView() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean full : new boolean[]{false, true}) {
                for (boolean pinned : new boolean[]{false, true}) {
                    try (Desktop d = new Desktop()) {
                        d.prefs.pinned = pinned;
                        d.prefs.preferFull = full;
                        d.sync();
                        d.host.openDefault();
                        assertTrue(d.screen.sidebar.expanded);
                        MapShortcuts keys = new MapShortcuts(d.client, d.prefs, d.host);
                        for (boolean open : new boolean[]{false, true}) {
                            d.screen.sidebar.rail.doClick(0);
                            if (d.screen.detached) d.host.terrain.exit.doClick(0);
                            else d.screen.closeCorner.doClick(0);
                            assertFalse(d.host.maximised);
                            keys.keyPressed(new KeyEvent(d.canvas, KeyEvent.KEY_PRESSED, 0,
                                KeyEvent.CTRL_DOWN_MASK, KeyEvent.VK_M, 'm'));
                            keys.keyReleased(new KeyEvent(d.canvas, KeyEvent.KEY_RELEASED, 1, 0, KeyEvent.VK_M, 'm'));
                            assertTrue(d.host.maximised);
                            assertEquals(!full, d.host.floating);
                            assertEquals(open, d.screen.sidebar.expanded);
                            assertEquals(open, d.screen.sidebar.body.isVisible());
                        }
                    }
                }
            }
        });
    }

    @Test public void noPanelKeepsFullScreenBesideTheDedicatedCornerExit() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.sync();
                d.host.openDefault();
                d.screen.doLayout();
                assertTrue(d.screen.closeCorner.isVisible());
                d.screen.sidebar.doLayout();
                var corner = d.screen.sidebar.window;
                assertEquals("", corner.getText());
                assertEquals("Fullscreen", corner.getToolTipText());
                assertEquals(d.screen.closeCorner.getX(), corner.getX());
                assertEquals(d.screen.closeCorner.getSize(), corner.getSize());
                d.browse();
                double zoom = d.screen.view.zoom;
                d.screen.sidebar.window.doClick(0);
                d.check(true, true, true);
                assertFalse(d.host.floating);
                assertTrue(d.screen.closeCorner.isVisible());
                assertEquals("Return to map", corner.getToolTipText());
                d.screen.sidebar.window.doClick(0);
                d.check(true, true, true);
                assertTrue(d.host.floating);
                assertFalse(d.screen.detached);
                assertEquals("Fullscreen", corner.getToolTipText());
                assertEquals(3000.5, d.screen.view.centerX, 0);
                assertEquals(9550.5, d.screen.view.centerY, 0);
                assertEquals(zoom, d.screen.view.zoom, 0);
                d.screen.closeCorner.doClick(0);
                d.check(true, false, false);
                d.checkTracking();
            }
        });
    }

    @Test public void closingFromFullscreenDoesNotLeaveAReturnForTheNextDirectOpen() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.sync();
                MapShortcuts keys = new MapShortcuts(d.client, d.prefs, d.host);
                for (int code : new int[]{KeyEvent.VK_UNDEFINED, KeyEvent.VK_ESCAPE, KeyEvent.VK_M}) {
                    d.host.openFloating();
                    d.browse();
                    d.screen.sidebar.window.doClick(0);
                    assertEquals("Return to map", d.screen.sidebar.window.getToolTipText());
                    if (code == KeyEvent.VK_UNDEFINED) {
                        d.screen.closeCorner.doClick(0);
                    } else {
                        int mods = code == KeyEvent.VK_M ? KeyEvent.CTRL_DOWN_MASK : 0;
                        var press = new KeyEvent(d.canvas, KeyEvent.KEY_PRESSED, 0, mods, code, KeyEvent.CHAR_UNDEFINED);
                        keys.keyPressed(press);
                        assertTrue(press.isConsumed());
                        keys.keyReleased(new KeyEvent(d.canvas, KeyEvent.KEY_RELEASED, 1, 0, code, KeyEvent.CHAR_UNDEFINED));
                    }
                    d.check(true, false, false);
                    d.checkTracking();
                    d.prefs.preferFull = true;
                    d.host.openDefault();
                    assertEquals("Exit Fullscreen (Esc)", d.screen.sidebar.window.getToolTipText());
                    d.screen.sidebar.window.doClick(0);
                    d.check(true, false, false);
                }
            }
        });
    }

    private static void standalone(Desktop d, Mode mode) {
        d.view.setSize(765, 503);
        d.game.setBounds(0, 0, 765, 503);
        d.host.syncFrame(d.game, d.view.getSize(), mode);
    }

    private static void checkFixedMap(Desktop d, boolean full) {
        checkFixedMap(d, full, false);
    }

    private static void checkFixedMap(Desktop d, boolean full, boolean fromMap) {
        assertTrue(d.host.canOpen && d.host.visible && d.host.isOpen() && d.host.maximised);
        assertEquals(!full, d.host.floating);
        assertFalse(d.host.modernFloating());
        var scene = new Rectangle(4, 4, 512, 334);
        assertEquals(full ? d.view : MapPlacement.physical(scene, d.game.getSize(), d.view), d.shown);
        assertFalse(d.host.minimized());
        assertFalse(d.screen.detached);
        assertNull(d.host.sideDock());
        assertFalse(d.screen.minimize.isVisible());
        assertTrue(d.screen.closeCorner.isVisible());
        var corner = d.screen.sidebar.window;
        assertTrue(corner.isVisible());
        assertTrue(corner.isEnabled());
        assertFalse(corner.getBounds().isEmpty());
        assertEquals(fromMap ? "Return to map" : full ? "Exit Fullscreen (Esc)" : "Fullscreen", corner.getToolTipText());
        for (var button : new JComponent[]{corner, d.screen.closeCorner}) {
            assertSame(button, SwingUtilities.getDeepestComponentAt(d.screen,
                button.getX() + button.getWidth() / 2, button.getY() + button.getHeight() / 2));
        }
    }

    @Test public void fixedRespectsFullscreenDefaultEvenInMapOnlyAndCanExpandFromTheScene() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (var scale : new OuterFrameConfig.Preset[]{OuterFrameConfig.Preset.OFF, OuterFrameConfig.Preset.CLASSIC}) {
                try (Desktop d = new Desktop()) {
                    d.prefs.scale = scale;
                    d.prefs.pinned = true;
                    d.prefs.preferFull = true;
                    d.prefs.custom = "12:34:320:200";
                    standalone(d, Mode.FIXED);
                    d.check(true, false, false);
                    d.host.openDefault();
                    checkFixedMap(d, true);
                    d.screen.sidebar.rail.doClick(0);
                    d.screen.doLayout();
                    d.screen.sidebar.doLayout();
                    assertFalse(d.screen.sidebar.expanded);
                    checkFixedMap(d, true);
                    d.screen.closeCorner.doClick(0);
                    d.check(true, false, false);
                    d.host.openFloating();
                    checkFixedMap(d, false);
                    assertFalse(d.screen.sidebar.expanded);
                    d.screen.sidebar.window.doClick(0);
                    checkFixedMap(d, true, true);
                    d.screen.sidebar.rail.doClick(0);
                    d.screen.doLayout();
                    d.screen.sidebar.doLayout();
                    d.screen.sidebar.icons.doClick(0);
                    d.screen.doLayout();
                    d.screen.sidebar.doLayout();
                    assertTrue(d.screen.iconsShown);
                    checkFixedMap(d, true, true);
                    assertTrue(d.host.escape());
                    d.check(true, false, false);
                    assertTrue(d.prefs.preferFull);
                    assertEquals(scale, d.prefs.scale);
                }
            }
        });
    }

    @Test public void fixedGlobeEntriesChooseSceneOrFrameAndExitDirectly() throws Exception {
        for (String option : new String[]{"World Map", "Floating World Map", "Fullscreen World Map"}) {
            AtomicReference<Desktop> ref = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                Desktop d = new Desktop();
                ref.set(d);
                d.prefs.preferFull = option.equals("Floating World Map");
                standalone(d, Mode.FIXED);
                clickGlobe(d, option);
            });
            SwingUtilities.invokeAndWait(() -> {
                try (Desktop d = ref.get()) {
                    checkFixedMap(d, option.startsWith("Fullscreen"));
                    d.screen.closeCorner.doClick(0);
                    d.check(true, false, false);
                }
            });
        }
    }

    @Test public void fixedHotkeyLeavesMinimizedClassicDockAndRouteIntact() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.prefs.preferFull = true;
                d.prefs.custom = "12:34:320:200";
                d.sync();
                var originalGame = new Rectangle(d.game);
                var originalCanvas = d.view.getSize();
                var dock = new Rectangle(d.shown);
                hideDock(d);
                var restore = new Rectangle(d.shown);
                d.screen.setRouteClear(() -> fail("Changing layouts must preserve the route"));
                standalone(d, Mode.FIXED);
                d.check(true, false, false);
                MapShortcuts keys = new MapShortcuts(d.client, d.prefs, d.host);
                for (int i = 0; i < 2; i++) {
                    var press = new KeyEvent(d.canvas, KeyEvent.KEY_PRESSED, 0,
                        KeyEvent.CTRL_DOWN_MASK, KeyEvent.VK_M, 'm');
                    keys.keyPressed(press);
                    assertTrue(press.isConsumed());
                    keys.keyReleased(new KeyEvent(d.canvas, KeyEvent.KEY_RELEASED, 1, 0, KeyEvent.VK_M, 'm'));
                    if (i == 0) checkFixedMap(d, true);
                    else d.check(true, false, false);
                }
                d.view.setSize(originalCanvas);
                d.game.setBounds(originalGame);
                d.sync();
                assertTrue(d.host.minimized());
                assertEquals(restore, d.shown);
                d.host.restore.doClick(0);
                assertEquals(dock, d.shown);
                assertTrue(d.screen.clearRoute.isVisible());
                assertEquals("12:34:320:200", d.prefs.custom);
            }
        });
    }

    @Test public void fixedSceneFollowsStretchedCanvasUntilExpanded() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.game.setBounds(0, 0, 765, 503);
                d.host.syncFrame(d.game, d.game.getSize(), Mode.FIXED);
                d.host.openDefault();
                checkFixedMap(d, false);
                d.browse();
                d.view.setBounds(81, 37, 956, 629);
                d.host.place();
                checkFixedMap(d, false);
                d.screen.sidebar.window.doClick(0);
                checkFixedMap(d, true, true);
                assertEquals(3000.5, d.screen.view.centerX, 0);
                assertEquals(9550.5, d.screen.view.centerY, 0);
                d.screen.sidebar.window.doClick(0);
                checkFixedMap(d, false);
                assertEquals(3000.5, d.screen.view.centerX, 0);
                assertEquals(9550.5, d.screen.view.centerY, 0);
                d.screen.closeCorner.doClick(0);
                d.check(true, false, false);
                d.host.openDefault();
                checkFixedMap(d, false);
            }
        });
    }

    @Test public void sameSizeModernAndFixedSwitchPreservesChosenViewDuringNavigation() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.preferFull = true;
                d.prefs.pinned = true;
                d.prefs.custom = "12:34:320:200";
                standalone(d, Mode.MODERN);
                d.check(true, false, false);
                d.host.openDefault();
                d.screen.doLayout();
                d.screen.sidebar.doLayout();
                assertFalse(d.host.floating);
                assertEquals("Exit Fullscreen", d.screen.sidebar.window.getText());
                d.browse();
                standalone(d, Mode.FIXED);
                checkFixedMap(d, true);
                standalone(d, Mode.MODERN);
                assertTrue(d.screen.sidebar.window.isEnabled());
                assertTrue(d.screen.sidebar.window.isVisible());
                assertEquals("Exit Fullscreen (Esc)", d.screen.sidebar.window.getToolTipText());
                d.host.openFloating();
                assertEquals("Fullscreen", d.screen.sidebar.window.getToolTipText());
                assertTrue(d.screen.closeCorner.isVisible());
                standalone(d, Mode.FIXED);
                checkFixedMap(d, false);
                assertEquals(3000.5, d.screen.view.centerX, 0);
                assertEquals(9550.5, d.screen.view.centerY, 0);
                d.screen.closeCorner.doClick(0);
                d.check(true, false, false);
                standalone(d, Mode.MODERN);
                d.host.openDefault();
                d.screen.doLayout();
                d.screen.sidebar.doLayout();
                assertFalse(d.host.floating);
                assertEquals("Exit Fullscreen", d.screen.sidebar.window.getText());
            }
        });
    }
}

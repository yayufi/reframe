package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Canvas;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JComponent;
import javax.swing.JLayer;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.config.Keybind;
import net.runelite.client.events.ConfigChanged;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Use the real Swing controls and host with a simulated game canvas and native window. */
public class OnDemandWindowTest {
    private static final class Preferences implements OuterFrameConfig {
        boolean pinned, preferFull, vertical;
        boolean screenshots = true;
        @Override public boolean includeMapInScreenshots() { return screenshots; }
        String custom = "";
        @Override public boolean fullScreenDefault() { return preferFull; }
        @Override public boolean verticalMap() { return vertical; }
        @Override public String mapHorizontalBounds() { return custom; }
        @Override public MapSizing mapSizing() { return custom.isEmpty() ? MapSizing.FIT : MapSizing.CUSTOM; }
        Preset scale = Preset.CLASSIC;
        @Override public boolean pinnedMap() { return true; }
        @Override public Keybind mapHotkey() { return new Keybind(KeyEvent.VK_M, KeyEvent.CTRL_DOWN_MASK); }
        @Override public boolean showMapPanel() { return pinned; }
        @Override public Preset preset() { return scale; }
    }

    private static final class Desktop implements AutoCloseable {
        final Preferences prefs = new Preferences();
        final Client client = mock(Client.class);
        final Frame owner = mock(Frame.class);
        final Canvas canvas = mock(Canvas.class);
        final JWindow map = mock(JWindow.class);
        final MapScreen screen = new MapScreen(null, prefs, () -> WorldData.NONE);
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
            host.syncFrame(game, view.getSize());
        }
        void check(boolean ready, boolean visible, boolean expanded) {
            assertEquals(ready, host.canOpen);
            assertEquals(visible, host.visible);
            assertEquals(visible, host.isOpen());
            assertEquals(expanded, host.maximised);
            if (visible && expanded) {
                if (host.floating) {
                    Rectangle expected = new Rectangle(game);
                    expected.translate(view.x, view.y);
                    assertEquals(expected, screen.detached ? host.terrain.getBounds() : shown);
                } else assertEquals(view, shown);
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

    private static BufferedImage paintPanel(Desktop d) {
        var panel = new BufferedImage(d.shown.width, d.shown.height, BufferedImage.TYPE_INT_RGB);
        var g = panel.createGraphics();
        try {
            d.layer.paint(g);
        } finally {
            g.dispose();
        }
        return panel;
    }

    private static void checkCapture(Desktop d, BufferedImage panel) {
        var capture = new BufferedImage(d.view.width, d.view.height, BufferedImage.TYPE_INT_ARGB);
        var g = capture.createGraphics();
        try {
            assertNull(d.host.panelOverlay.render(g));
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

    @Test public void capturesOnlyTheVisiblePinnedPanel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                when(d.client.getCanvasWidth()).thenReturn(d.view.width);
                when(d.client.getCanvasHeight()).thenReturn(d.view.height);
                d.prefs.pinned = true;
                d.sync();
                var panel = paintPanel(d);
                checkCapture(d, panel);
                d.prefs.screenshots = false;
                d.host.place();
                checkCapture(d, null);
                var direct = paintPanel(d);
                checkCapture(d, null);
                int w = panel.getWidth(), h = panel.getHeight();
                assertArrayEquals("Capture should not change the live controls",
                    direct.getRGB(0, 0, w, h, null, 0, w), panel.getRGB(0, 0, w, h, null, 0, w));
                d.prefs.screenshots = true;
                d.host.place();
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
                d.host.syncFrame(null, null);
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
                d.host.syncFrame(null, null);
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
                    assertTrue(d.screen.sidebar.expanded);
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
                d.host.syncFrame(d.game, logical);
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
                assertEquals("Exit Map", d.screen.sidebar.window.getText());
                assertEquals(0, d.screen.pad.getComponentCount());
                var full = d.host.terrain.fullScreen;
                var exit = d.host.terrain.exit;
                assertEquals("", full.getText());
                assertEquals("Full Screen", full.getAccessibleContext().getAccessibleName());
                assertEquals(exit.getX(), full.getX());
                assertEquals(exit.getSize(), full.getSize());
                assertEquals(exit.getY(), d.host.terrain.getHeight() - full.getY() - full.getHeight());
                assertSame(full, SwingUtilities.getDeepestComponentAt(d.host.terrain, full.getX() + 14, full.getY() + 14));
                full.doClick(0);
                d.check(true, true, true);
                assertFalse(d.host.floating);
                assertFalse(d.screen.detached);
                assertSame(d.screen, d.screen.view.getParent());
                assertEquals(3000.5, d.screen.view.centerX, 0);
                assertEquals(9550.5, d.screen.view.centerY, 0);
                assertFalse(d.screen.view.following);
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
                d.host.syncFrame(null, null);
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
                            assertEquals(expanded || vertical ? "Expand Map" : "", button.getText());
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
                            assertEquals("Exit Map (Esc)", button.getToolTipText());
                            assertEquals(expanded || vertical ? "Exit Map" : "", button.getText());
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
                assertEquals("Full Screen", button.getText());
                button.doClick(0);
                assertFalse(d.host.floating);
                d.check(true, true, true);
                assertEquals("Exit Full Screen", button.getText());
                button.doClick(0);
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
                assertEquals("Exit Map", button.getText());
                button.doClick(0);
                assertEquals("Expand Map", button.getText());
                d.checkTracking();
            });
        } finally {
            SwingUtilities.invokeAndWait(() -> ref.get().close());
        }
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
                assertEquals("Full Screen", corner.getToolTipText());
                assertEquals(d.screen.closeCorner.getX(), corner.getX());
                assertEquals(d.screen.closeCorner.getSize(), corner.getSize());
                d.screen.sidebar.window.doClick(0);
                d.check(true, true, true);
                assertFalse(d.host.floating);
                assertFalse(d.screen.closeCorner.isVisible());
                d.screen.sidebar.window.doClick(0);
                d.check(true, false, false);
            }
        });
    }
}

package com.outerframe.atlas;

import com.google.gson.Gson;
import com.outerframe.OuterFrameConfig;
import com.outerframe.atlas.plus.map.MapCatalog;

import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.*;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.*;

/** Real Swing layout and actions. No tile service, game session or external window. */
public class MapSidebarTest {
    private static MapScreen create() {
        return create(false);
    }

    private static MapScreen create(boolean preferFull) {
        MapScreen screen = new MapScreen(null, new OuterFrameConfig() {
            @Override public boolean fullScreenDefault() { return preferFull; }
        }, () -> WorldData.NONE);
        new BigWindow(null, screen);
        return screen;
    }

    private static void layout(Container panel) {
        panel.doLayout();
        for (Component child : panel.getComponents()) {
            if (child instanceof Container) {
                layout((Container) child);
            }
        }
    }

    private static void checkArrowColor(MapSidebar.WindowButton button, Color expected) {
        BufferedImage pixels = new BufferedImage(button.getWidth(), button.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = pixels.createGraphics();
        try { button.printAll(g); } finally { g.dispose(); }
        int hits = 0;
        for (int y = 0; y < pixels.getHeight(); y++) {
            for (int x = 0; x < pixels.getWidth(); x++) {
                if (pixels.getRGB(x, y) == expected.getRGB()) hits++;
            }
        }
        assertTrue("Missing arrow color on " + button.getToolTipText(), hits >= 8);
    }

    private static int[] buttonPixels(MapSidebar.WindowButton button) {
        int w = button.getWidth(), h = button.getHeight();
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try { button.printAll(g); } finally { g.dispose(); }
        return image.getRGB(0, 0, w, h, null, 0, w);
    }

    @Test public void foldedPortraitMatchesLandscapeExpandAndReturnButtonsPixelForPixel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            var host = screen.view.windowControls;
            var bar = screen.sidebar;
            try {
                bar.setExpanded(false);
                for (boolean returning : new boolean[]{false, true}) {
                    host.maximised = host.floating = returning;
                    screen.present(returning, 0, host.terrain);
                    for (int state = 0; state < 3; state++) {
                        ButtonModel model = bar.window.getModel();
                        model.setRollover(state > 0);
                        model.setPressed(state == 2);
                        int[] horizontal = null;
                        for (Dimension size : new Dimension[]{new Dimension(751, 306),
                            new Dimension(306, 485), new Dimension(338, 485)}) {
                            screen.setSize(size);
                            layout(screen);
                            assertEquals(size.width < size.height, bar.vertical);
                            assertEquals(new Dimension(34, 33), assertClickable(bar.window, screen).getSize());
                            assertEquals(returning ? "RESTORE" : "ENLARGE", bar.window.glyph);
                            assertFalse(bar.icons.isVisible());
                            if (!bar.vertical) horizontal = buttonPixels(bar.window);
                            else assertArrayEquals(horizontal, buttonPixels(bar.window));
                        }
                    }
                    bar.window.getModel().setPressed(false);
                    bar.window.getModel().setRollover(false);
                }
            } finally {
                host.dispose();
                screen.stop();
            }
        });
    }

    /** Inspect the bronze highlight on the divider axis, away from its borders and center grip. */
    private static void checkRivetEnds(MapSidebar bar, boolean first, boolean last) {
        var rail = bar.rail;
        int w = rail.getWidth(), h = rail.getHeight();
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try { rail.printAll(g); } finally { g.dispose(); }
        int length = bar.vertical ? w : h;
        int start = bar.vertical ? rail.getX() : rail.getY();
        int span = bar.vertical ? bar.getWidth() : bar.getHeight();
        for (boolean atStart : new boolean[]{true, false}) {
            int highlights = 0;
            for (int i = 0; i < 16; i++) {
                int pos = atStart ? i : length - 1 - i;
                int color = bar.vertical ? image.getRGB(pos, h / 2) : image.getRGB(w / 2, pos);
                if (color != MapSidebar.BRONZE.getRGB()) continue;
                int distance = atStart ? start + pos : span - 1 - start - pos;
                assertTrue("Rivet moved inward by a button", distance >= 5 && distance <= 11);
                highlights++;
            }
            assertEquals("Rivet at " + rail.getBounds(), (atStart ? first : last) ? 3 : 0, highlights);
        }
    }

    @Test public void buttonsCoverDividerRivetsWithoutMovingThemInEitherLayout() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            var bar = screen.sidebar;
            try {
                for (boolean portrait : new boolean[]{true, false}) {
                    screen.setSize(portrait ? new Dimension(338, 485) : new Dimension(751, 306));
                    for (boolean open : new boolean[]{true, false, true}) {
                        bar.setExpanded(open);
                        for (boolean route : new boolean[]{false, true, false}) {
                            screen.setRouteClear(route ? () -> fail("Unexpected route clear") : null);
                            layout(screen);
                            assertEquals(portrait, bar.vertical);
                            if (portrait) assertEquals(33, bar.rail.getHeight());
                            else assertEquals(22, bar.rail.getWidth());
                            checkRivetEnds(bar, !route || (!portrait && open), open);
                            assertClickable(bar.rail, screen);
                            if (route) assertClickable(screen.clearRoute, screen);
                            assertClickable(bar.window, screen);
                        }
                    }
                }
                // Fixed Mode has a close button above the rail and no fullscreen button below.
                bar.setExpanded(false);
                screen.closeCorner.setVisible(true);
                bar.window.setVisible(false);
                layout(screen);
                checkRivetEnds(bar, false, true);
            } finally {
                screen.view.windowControls.dispose();
                screen.stop();
            }
        });
    }

    @Test public void narrowPortraitKeepsTheRedReturnSymbolAndShortensOnlyTheCaption() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            var host = screen.view.windowControls;
            var bar = screen.sidebar;
            try {
                for (int width : new int[]{306, 338, 410}) {
                    screen.setSize(width, 485);
                    bar.setExpanded(true);
                    layout(screen);
                    Rectangle target = assertClickable(bar.window, screen);
                    checkArrowColor(bar.window, GameSkin.BRASS);
                    host.maximised = host.floating = true;
                    screen.present(true, 0, host.terrain);
                    layout(screen);
                    assertEquals(target, assertClickable(bar.window, screen));
                    assertEquals(width == 306 ? "Back" : "Back to Dock", bar.window.getText());
                    assertEquals("Back to Dock (Esc)", bar.window.getToolTipText());
                    assertEquals("RESTORE", bar.window.glyph);
                    assertCaptionFits(bar.window, target);
                    assertSideIconTab(bar.icons);
                    checkArrowColor(bar.window, GameSkin.RETURN_RED);
                    host.maximised = host.floating = false;
                    screen.present(false, 0, host.terrain);
                }
            } finally {
                host.dispose();
                screen.stop();
            }
        });
    }

    @Test
    public void toolsStayOutsideTheTerrainWhileTheFocusPointRemainsAccessible() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            MapSidebar dock = screen.sidebar;
            try {
                for (Dimension size : new Dimension[]{new Dimension(306, 176), new Dimension(828, 338),
                    new Dimension(306, 307), new Dimension(364, 530), new Dimension(1650, 750)}) {
                    boolean portrait = size.height > size.width;
                    screen.setSize(size);
                    layout(screen);
                    assertFalse(dock.expanded);
                    assertEquals(portrait, dock.vertical);
                    if (portrait) {
                        assertEquals(33, dock.getHeight());
                        assertFooter(screen);
                    } else {
                        assertEquals(38, dock.getWidth());
                    }
                    Rectangle folded = screen.view.getBounds();
                    assertClearTerrain(screen);
                    dock.rail.doClick(0);
                    layout(screen);
                    if (portrait) {
                        assertFooter(screen);
                        assertTrue(screen.view.getHeight() < folded.height);
                    } else assertEquals(0, dock.getY());
                    assertEquals(size.width, dock.getX() + dock.getWidth());
                    assertTrue(screen.view.getWidth() >= 82);
                    assertClearTerrain(screen);
                    for (JComponent control : new JComponent[]{screen.search, dock.region, dock.floor,
                        dock.zoomIn, dock.zoomOut, dock.up, dock.down, dock.resetZoom, dock.icons, dock.window}) {
                        assertTrue(SwingUtilities.isDescendingFrom(control, screen));
                        Rectangle r = SwingUtilities.convertRectangle(control.getParent(), control.getBounds(), screen);
                        assertTrue(r.toString(), r.height >= 19 && r.width >= 22
                            && new Rectangle(size).contains(r));
                        assertTrue(dock.getBounds().contains(r));
                        if (control == dock.resetZoom || control == dock.window || control == dock.icons) {
                            assertCaptionFits((MapSidebar.RuneButton) control, r);
                        }
                    }
                    BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
                    Graphics2D g = image.createGraphics();
                    screen.printAll(g);
                    screen.view.paintControls(g);
                    g.dispose();
                    assertTrue(screen.view.controls.isEmpty());
                    dock.rail.doClick(0);
                    layout(screen);
                    assertEquals(folded, screen.view.getBounds());
                }
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void magnifierIsPaintedInsideTheFieldAndDoesNotClearTyping() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                screen.opened();
                HintField field = screen.search;
                for (Dimension size : new Dimension[]{new Dimension(306, 485), new Dimension(828, 338)}) {
                    screen.setSize(size);
                    layout(screen);
                    Rectangle bounds = assertClickable(field, screen);
                    Rectangle dropdown = assertClickable(screen.sidebar.region, screen);
                    assertTrue(bounds.getMaxX() < dropdown.x);
                    assertEquals(2, screen.sidebar.search.getComponentCount());
                    assertTrue(field.isFocusable());
                    assertSame(field, SwingUtilities.getDeepestComponentAt(screen,
                        bounds.x + 12, bounds.y + bounds.height / 2));
                    field.setText("Asgarnian Ice Dungeon");
                    BufferedImage painted = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_RGB);
                    Graphics2D g = painted.createGraphics();
                    field.printAll(g);
                    g.dispose();
                    int lit = 0;
                    for (int x = 6; x < field.getInsets().left - 3; x++) {
                        for (int y = 3; y < bounds.height - 3; y++) {
                            if (new Color(painted.getRGB(x, y)).getGreen() > 125) lit++;
                        }
                    }
                    assertTrue("Visible magnifier in the leading padding", lit > 10);
                    pressField(field, 12);
                    assertEquals("Asgarnian Ice Dungeon", field.getText());
                    assertFalse(screen.typing.isRunning());
                    pressField(field, field.getWidth() - 12);
                    assertTrue(field.getText().isEmpty());
                }
            } finally {
                screen.stop();
            }
        });
    }

    private static void pressField(HintField field, int x) {
        for (int id : new int[]{MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED}) {
            int modifiers = id == MouseEvent.MOUSE_PRESSED ? MouseEvent.BUTTON1_DOWN_MASK : 0;
            field.dispatchEvent(new MouseEvent(field, id, 0L, modifiers, x, field.getHeight() / 2, 1,
                false, MouseEvent.BUTTON1));
        }
    }

    @Test
    public void narrowPanelsKeepTheWholeTerrainAndInputAligned() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                screen.opened();
                MapView v = screen.view;
                screen.setRouteClear(() -> fail("Route must stay active"));
                for (int h : new int[]{182, 307, 535, 182}) {
                    screen.setSize(306, h);
                    layout(screen);
                    assertClearTerrain(screen);
                    int x = (int) v.screenX(v.centerX), y = (int) v.screenY(v.centerY);
                    assertEquals(v.getWidth()/2, x);
                    assertEquals(v.getHeight()/2, y);
                    for (Point point : new Point[]{new Point(x,y),new Point(20,h-10),new Point(285,130)}) {
                        var at = v.toWorld(point);
                        assertEquals(point.x,v.screenX(at.getX()),0.0001);
                        assertEquals(point.y,v.screenY(at.getY()),0.0001);
                    }
                }
                screen.sidebar.setExpanded(false);
                layout(screen);
                assertClearTerrain(screen);
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void toolSizeIsIndependentOfGameScale() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                screen.opened();
                assertTrue(screen.sidebar.expanded);
                for (int scale : new int[] {100, 110, 118, 125, 150, 175, 200, 250, 300, 400}) {
                    int width = (int) Math.round(765 * scale / 100.0);
                    screen.setSize(width - BigWindow.EDGE * 2, (int) (width * 0.425) - BigWindow.TOP - BigWindow.BOTTOM);
                    layout(screen);
                    assertEquals("Palette at " + scale + "%", new Dimension(250, screen.getHeight()), screen.sidebar.getSize());
                    assertEquals(new Dimension(148, 30), screen.sidebar.resetZoom.getSize());
                    assertEquals(screen.sidebar.resetZoom.getSize(), screen.sidebar.floor.getSize());
                }
            } finally {
                screen.stop();
            }
        });
    }

    private static void assertCaptionFits(MapSidebar.RuneButton button, Rectangle hit) {
        int title = button.getFontMetrics(button.getFont()).stringWidth(button.getText());
        int glyph = button.glyph == null ? 0 : 22;
        assertTrue(button.getText() + " in " + hit, hit.width >= title + 8 + glyph);
    }

    private static void assertSideIconTab(MapSidebar.RuneButton tab) {
        assertEquals("Map Icons", tab.getToolTipText());
        assertEquals("Map Icons", tab.getAccessibleContext().getAccessibleName());
        assertEquals("KEY", tab.glyph);
        int text = tab.getFontMetrics(tab.getFont()).stringWidth("Icons");
        boolean fits = tab.getWidth() >= text + 30;
        assertEquals(fits ? "Icons" : "", tab.getText());
        BufferedImage image = new BufferedImage(tab.getWidth(), tab.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try { tab.printAll(g); } finally { g.dispose(); }

        // Center the 12 px symbol itself when the caption and its gap disappear.
        int left = (image.getWidth() - (fits ? text + 21 : 12)) / 2;
        int top = image.getHeight() / 2 - 6;
        for (int x = left; x < left + 5; x++) {
            for (int y = top; y < top + 5; y++) {
                assertEquals(MapSidebar.GOLD.getRGB(), image.getRGB(x, y));
                assertEquals(MapSidebar.PAPER.getRGB(), image.getRGB(x + 7, y));
                assertEquals(MapSidebar.PAPER.getRGB(), image.getRGB(x, y + 7));
                assertEquals(MapSidebar.GOLD.getRGB(), image.getRGB(x + 7, y + 7));
            }
        }
    }

    /** The entire rectangular panel is either terrain or controls, even with the controls folded. */
    private static void assertFooter(MapScreen screen) {
        MapSidebar dock = screen.sidebar;
        assertTrue(dock.vertical);
        assertTrue(screen.view.isVisible());
        assertEquals(new Rectangle(0, 0, screen.getWidth(), dock.getY()), screen.view.getBounds());
        assertEquals(new Rectangle(0, dock.getY(), screen.getWidth(), screen.getHeight() - dock.getY()), dock.getBounds());
        Rectangle rail = assertClickable(dock.rail, screen);
        boolean clearInRail = screen.clearRoute.isVisible() && (!dock.expanded || screen.getWidth() < 560);
        if (clearInRail) {
            Rectangle clear = assertClickable(screen.clearRoute, screen);
            assertTrue(clear.x >= 0 && clear.x <= 4);
            assertEquals(dock.getY(), clear.y);
            assertEquals(new Dimension(112, 33), clear.getSize());
            assertEquals("Clear route", screen.clearRoute.getText());
            assertCaptionFits(screen.clearRoute, clear);
            assertEquals(clear.getMaxX(), rail.x, 4);
            assertSame(dock.rail, SwingUtilities.getDeepestComponentAt(screen, screen.getWidth() / 2,
                rail.y + rail.height / 2));
        } else {
            assertEquals(0, rail.x);
        }
        assertEquals(dock.getY(), rail.y);
        assertEquals(33, rail.height);
        if (!dock.expanded) {
            assertEquals(33, dock.getHeight());
            assertFalse(dock.body.isVisible());
            assertFalse(dock.icons.isVisible());
            assertTrue(dock.icons.getBounds().isEmpty());
            assertEquals(screen.getHeight() - 33, screen.view.getHeight());
            Rectangle arrows = assertClickable(dock.window, screen);
            assertEquals("ENLARGE", dock.window.glyph);
            assertEquals("Expand Map", dock.window.getToolTipText());
            assertEquals("", dock.window.getText());
            assertEquals(rail.y, arrows.y);
            assertEquals(rail.height, arrows.height);
            assertEquals(arrows.x, (int) rail.getMaxX());
            assertEquals(screen.getWidth(), (int) arrows.getMaxX());
            assertTrue(rail.contains(screen.getWidth() / 2, rail.y + rail.height / 2));
            return;
        }
        assertEquals(new Rectangle(rail.x, dock.getY(), screen.getWidth() - rail.x, 33), rail);
        Rectangle icons = assertClickable(dock.icons, screen);
        Rectangle full = assertClickable(dock.window, screen);
        assertTrue(dock.getBounds().contains(icons));
        assertTrue(dock.getBounds().contains(full));
        assertSideIconTab(dock.icons);
        assertEquals("ENLARGE", dock.window.glyph);
        assertEquals("Expand Map", dock.window.getText());
        assertCaptionFits(dock.icons, icons);
        assertCaptionFits(dock.window, full);
        assertTrue(icons.getMaxX() < full.x);
        assertEquals(icons.y, full.y);
        assertEquals(icons.height, full.height);
        assertTrue(full.getMaxX() >= screen.getWidth() - 8);
        assertTrue(full.getMaxY() >= screen.getHeight() - 8);
        assertTrue(rail.getMaxY() <= icons.y);
        assertEquals(117, dock.getHeight());
        assertSideRows(screen, rail, icons, full);
        if (screen.clearRoute.isVisible()) {
            Rectangle clear = assertClickable(screen.clearRoute, screen);
            assertTrue(dock.getBounds().contains(clear));
            assertFalse(clear.intersects(rail));
            assertTrue(clear.getMaxX() < icons.x);
            if (!clearInRail) {
                assertEquals(icons.y, clear.y);
                assertEquals(icons.height, clear.height);
            }
        }
    }

    /** Verify painted and clickable positions in the same coordinates, even for nested row panels. */
    private static void assertSideRows(MapScreen screen, Rectangle rail, Rectangle icons, Rectangle full) {
        MapSidebar bar = screen.sidebar;
        Rectangle floor = assertClickable(bar.floor, screen);
        Rectangle center = assertClickable(bar.resetZoom, screen);
        Rectangle up = assertClickable(bar.up, screen);
        Rectangle zoom = assertClickable(bar.zoomIn, screen);
        Rectangle search = assertClickable(screen.search, screen);
        Rectangle menu = assertClickable(bar.region, screen);
        assertTrue(rail.getMaxY() < center.y);
        assertTrue(center.getMaxY() + 5 <= floor.y);
        assertTrue(search.getMaxY() + 5 <= icons.y);
        assertEquals("Zoom", bar.resetZoom.getText());
        assertCaptionFits(bar.resetZoom, center);
        assertRow(screen, center, assertClickable(bar.zoomOut, screen), zoom, search, menu);
        assertRow(screen, floor, assertClickable(bar.down, screen), up, icons, full);
        assertEquals(center.x, floor.x);
        assertEquals(zoom.getMaxX(), up.getMaxX(), 0);
        assertEquals(search.x, icons.x);
        assertEquals(menu.getMaxX(), full.getMaxX(), 0);
        assertTrue(up.getMaxX() < icons.x);
        assertTrue(zoom.getMaxX() < search.x);
        assertEquals("Quick search", bar.region.getAccessibleContext().getAccessibleName());
        assertEquals(2, bar.search.getComponentCount());
        assertSame(screen.search, SwingUtilities.getDeepestComponentAt(screen, search.x + 12,
            search.y + search.height / 2));
        assertTrue("Search must have room for text and its clear button",
            search.width >= screen.search.getInsets().left + screen.search.getInsets().right + 24);
    }

    private static void assertRow(MapScreen screen, Rectangle... row) {
        Rectangle previous = null;
        for (Rectangle r : row) {
            assertTrue(r.toString(), screen.sidebar.getBounds().contains(r));
            assertEquals(row[0].getCenterY(), r.getCenterY(), 1);
            if (previous != null) {
                assertTrue(previous + " should precede " + r, previous.getMaxX() < r.x);
            }
            if (screen.clearRoute.isVisible()) {
                assertFalse("Clear route covers " + r, screen.clearRoute.getBounds().intersects(r));
            }
            previous = r;
        }
    }

    @Test
    public void sideResizePreservesSearchAndTheRouteAcrossBothDocks() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            MapSidebar bar = screen.sidebar;
            try {
                screen.opened();
                screen.search.setText("Lumbridge");
                assertEquals("Search places", screen.search.getAccessibleContext().getAccessibleName());
                Rectangle canvas = new Rectangle(0, 0, 2560, 1200);
                Rectangle game = new Rectangle(895, 140, 765, 503);
                int minimum = MapPlacement.MIN_WIDTH - 2 * BigWindow.EDGE;
                for (int left : new int[]{0, 1675}) {
                    screen.view.windowControls.resize.place(canvas, game, new Rectangle(left, 140, 870, 503));
                    for (int width : new int[]{minimum, 307, 338, 364, 381, 430, 447, 448, 449, 480, 524, 559, 560, 561, 569, 856, minimum}) {
                        screen.setSize(width, 485);
                        layout(screen);
                        assertFooter(screen);
                        if (width == minimum) assertEquals("", bar.icons.getText());
                        if (width == 856) assertEquals("Icons", bar.icons.getText());
                        assertClearTerrain(screen);
                        Rectangle map = screen.view.getBounds();
                        Rectangle icons = bar.icons.getBounds();
                        Rectangle full = bar.window.getBounds();
                        Rectangle center = assertClickable(bar.resetZoom, screen);
                        Rectangle floor = assertClickable(bar.floor, screen);
                        Rectangle entry = assertClickable(screen.search, screen);
                        int[] count = {0};
                        screen.setRouteClear(() -> count[0]++);
                        layout(screen);
                        assertFooter(screen);
                        assertEquals(map, screen.view.getBounds());
                        assertEquals(icons, bar.icons.getBounds());
                        assertEquals(full, bar.window.getBounds());
                        assertEquals(center, assertClickable(bar.resetZoom, screen));
                        assertEquals(floor, assertClickable(bar.floor, screen));
                        assertEquals(entry, assertClickable(screen.search, screen));
                        assertEquals(0, count[0]);
                        screen.clearRoute.doClick(0);
                        layout(screen);
                        assertEquals(1, count[0]);
                        assertFalse(screen.clearRoute.isVisible());
                        assertEquals(map, screen.view.getBounds());
                        assertEquals("Search places...", screen.search.hint.get());
                        assertEquals("Lumbridge", screen.search.getText());
                    }
                }
                assertNull(screen.search.getComponentPopupMenu());
                assertEquals("Lumbridge", screen.search.getText());
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void verticalBottomActionsStayAlignedFromTheMinimumToAWideMap() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            MapSidebar bar = screen.sidebar;
            try {
                screen.opened();
                screen.view.windowControls.resize.place(new Rectangle(0, 0, 2560, 1200),
                    new Rectangle(1620, 120, 765, 503), new Rectangle(0, 120, 1605, 503));
                for (Dimension size : new Dimension[]{new Dimension(306, 252), new Dimension(338, 485),
                    new Dimension(569, 485), new Dimension(1591, 485)}) {
                    screen.setSize(size);
                    layout(screen);
                    assertFooter(screen);
                    assertClearTerrain(screen);
                    Rectangle icons = bar.icons.getBounds();
                    Rectangle window = bar.window.getBounds();
                    screen.setRouteClear(() -> fail("Changing the dock cannot clear a route"));
                    layout(screen);
                    assertFooter(screen);
                    assertEquals(icons, bar.icons.getBounds());
                    assertEquals(window, bar.window.getBounds());
                    bar.rail.doClick(0);
                    layout(screen);
                    assertFooter(screen);
                    assertClearTerrain(screen);
                    // The top of both former hit targets is now terrain. The divider owns the rest.
                    for (Rectangle old : new Rectangle[]{icons, window}) {
                        int x = (int) old.getCenterX();
                        assertSame(screen.view, SwingUtilities.getDeepestComponentAt(screen, x, old.y + 4));
                        assertSame(screen.view, SwingUtilities.getDeepestComponentAt(screen, x, bar.getY() - 1));
                        assertSame(bar.rail, SwingUtilities.getDeepestComponentAt(screen, x, (int) old.getCenterY()));
                    }
                    bar.rail.doClick(0);
                    layout(screen);
                    assertEquals(icons, bar.icons.getBounds());
                    assertEquals(window, bar.window.getBounds());
                    screen.setRouteClear(null);
                    layout(screen);
                    assertFooter(screen);
                }
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void screenshotSideDockUsesBottomControlsAndFullScreenUsesTheRightEdge() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            BigWindow host = screen.view.windowControls;
            MapSidebar bar = screen.sidebar;
            try {
                screen.opened();
                host.resize.place(new Rectangle(0,0,1421,559), new Rectangle(592,44,765,503),
                    new Rectangle(0,44,583,503));
                for (boolean big : new boolean[]{false,true,false}) {
                    host.maximised = big;
                    screen.setSize(big ? 1407 : 569, big ? 541 : 485);
                    layout(screen);
                    assertEquals(!big,bar.vertical);
                    assertClearTerrain(screen);
                    assertEquals(new Dimension(148,30),assertClickable(bar.resetZoom,screen).getSize());
                    assertEquals(new Dimension(148, big ? 30 : 36), assertClickable(bar.floor, screen).getSize());
                    Rectangle icons = assertClickable(bar.icons, screen);
                    assertTrue(bar.getBounds().contains(icons));
                    if (big) {
                        assertEquals(new Dimension(244, 238), assertClickable(bar.window, screen).getSize());
                        assertEquals(new Rectangle(1127, 0, 280, 541), bar.getBounds());
                        assertTrue(bar.getBounds().contains(bar.window.getBounds()));
                        assertTrue(icons.getMaxY() < assertClickable(bar.resetZoom, screen).y);
                    } else {
                        assertFooter(screen);
                        assertEquals(new Rectangle(0, 0, 569, 368), screen.view.getBounds());
                        assertEquals(new Rectangle(0, 368, 569, 117), bar.getBounds());
                    }
                }
            } finally {
                screen.stop();
            }
        });
    }

    private static void assertClearTerrain(MapScreen s) {
        Rectangle map = s.view.getBounds();
        if (map.isEmpty()) return;
        assertEquals(0, map.x);
        assertEquals(0, map.y);
        assertFalse(map.intersects(s.sidebar.getBounds()));
        for (JComponent c : new JComponent[]{s.sidebar.window,s.sidebar.icons,s.clearRoute}) {
            if (c.isVisible()) assertFalse(map + " covered by " + c.getBounds(),map.intersects(c.getBounds()));
        }
        for (int x : new int[]{map.x+1, (int) map.getCenterX(), map.x+map.width-2}) {
            for (int y : new int[]{map.y+1, (int) map.getCenterY(), map.y+map.height-2}) {
                assertSame(s.view, SwingUtilities.getDeepestComponentAt(s,x,y));
            }
        }
    }

    private static Rectangle assertClickable(JComponent button, MapScreen screen) {
        assertTrue(button.isVisible());
        Rectangle hit = SwingUtilities.convertRectangle(button.getParent(), button.getBounds(), screen);
        assertTrue(hit.toString(), hit.width >= 22 && hit.height >= 22 && new Rectangle(screen.getSize()).contains(hit));
        for (int x : new int[]{hit.x + 4, hit.x + hit.width - 5}) {
            for (int y : new int[]{hit.y + 4, hit.y + hit.height - 5}) {
                assertSame(hit.toString(), button, SwingUtilities.getDeepestComponentAt(screen, x, y));
            }
        }
        return hit;
    }

    @Test
    public void clientWideMapKeepsTheRedExitAboveToolsFiltersAndFoldedRoute() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            MapSidebar bar = screen.sidebar;
            BigWindow host = screen.view.windowControls;
            try {
                screen.setRouteClear(() -> fail("Closing the map must keep the route"));
                for (Dimension size : new Dimension[]{new Dimension(306, 182), new Dimension(751, 485),
                    new Dimension(1633, 990)}) {
                    screen.setSize(size);
                    for (boolean filters : new boolean[]{false, true}) {
                        host.expand();
                        bar.setExpanded(true);
                        layout(screen);
                        if (filters) {
                            bar.icons.doClick(0);
                            layout(screen);
                        }
                        Rectangle exit = assertClickable(screen.closeCorner, screen);
                        assertEquals("CLOSE", screen.closeCorner.glyph);
                        assertEquals("Exit Map", screen.closeCorner.getAccessibleContext().getAccessibleName());
                        assertEquals(FloatingMapPane.INSET, exit.y);
                        assertEquals(FloatingMapPane.INSET, size.width - exit.x - exit.width);
                        assertFalse(exit.intersects(assertClickable(bar.icons, screen)));
                        assertFalse(exit.intersects(assertClickable(bar.window, screen)));
                        if (!filters) {
                            bar.rail.doClick(0);
                            layout(screen);
                            assertEquals(exit, assertClickable(screen.closeCorner, screen));
                            assertFalse(exit.intersects(assertClickable(bar.rail, screen)));
                            assertFalse(exit.intersects(assertClickable(screen.clearRoute, screen)));
                        }
                        screen.closeCorner.doClick(0);
                        layout(screen);
                        assertFalse(host.maximised);
                        assertFalse(screen.closeCorner.isVisible());
                        assertFalse(screen.iconsShown);
                        assertTrue(screen.clearRoute.isVisible());
                    }
                }
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void cornerActionRestoresThePanelAndKeepsDirections() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create(true);
            MapSidebar bar = screen.sidebar;
            BigWindow host = screen.view.windowControls;
            try {
                int[] cleared = {0};
                screen.setRouteClear(() -> cleared[0]++);
                for (Dimension panel : new Dimension[]{new Dimension(828,340), new Dimension(373,535), new Dimension(306,182)}) {
                    for (boolean shown : new boolean[]{true, false}) {
                        screen.setSize(panel);
                        bar.setExpanded(shown);
                        layout(screen);
                        Rectangle enlarge = assertClickable(bar.window, screen);
                        assertTrue(enlarge.getMaxY() >= panel.height - 6
                            && enlarge.getMaxX() >= panel.width - 7);
                        assertEquals("Fullscreen", bar.window.getToolTipText());
                        if (bar.vertical) assertEquals("ENLARGE", bar.window.glyph);
                        if (shown) {
                            assertEquals("Fullscreen", bar.window.getText());
                            Rectangle above = assertClickable(bar.vertical ? bar.region : bar.floor, screen);
                            assertTrue(enlarge.y >= above.getMaxY() + 5);
                        }
                        assertFalse(enlarge.intersects(assertClickable(screen.clearRoute, screen)));
                        bar.window.doClick(0);
                        assertTrue(host.maximised);
                        screen.setSize(1210,726);
                        layout(screen);
                        Rectangle back = assertClickable(bar.window, screen);
                        assertEquals(shown ? "Exit Fullscreen" : "", bar.window.getText());
                        assertEquals("Exit Fullscreen (Esc)",bar.window.getToolTipText());
                        checkArrowColor(bar.window, GameSkin.RETURN_RED);
                        assertTrue(back.getMaxX() >= screen.getWidth() - 7 && back.getMaxY() >= screen.getHeight() - 46);
                        assertEquals("RESTORE", bar.window.glyph);
                        if (shown && panel.width == 828) {
                            assertEquals(56, enlarge.height);
                            assertEquals(new Dimension(244, 238), back.getSize());
                            assertTrue(back.height >= 2 * enlarge.height);
                        }
                        assertTrue(back.width >= (shown ? 220 : 32) && back.height >= (shown ? 64 : 32));
                        assertFalse(back.intersects(assertClickable(screen.clearRoute, screen)));
                        bar.window.doClick(0);
                        assertFalse(host.maximised);
                        assertEquals(shown, bar.expanded);
                        assertTrue(screen.clearRoute.isVisible());
                    }
                }
                assertEquals(0, cleared[0]);
                screen.clearRoute.doClick(0);
                assertEquals(1, cleared[0]);
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void iconIndexPreservesHorizontalTerrainAndKeepsTheActiveRoute() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            MapSidebar bar = screen.sidebar;
            try {
                screen.setRouteClear(() -> fail("Route should survive tool changes"));
                for (Dimension size : new Dimension[]{new Dimension(828,340), new Dimension(373,535),
                    new Dimension(306,182), new Dimension(306,307), new Dimension(1633,990)}) {
                    screen.setSize(size);
                    bar.setExpanded(true);
                    layout(screen);
                    Rectangle tab = assertClickable(bar.icons, screen);
                    Rectangle rail = assertClickable(bar.rail, screen);
                    if (!bar.vertical) assertEquals("Map Icons", bar.icons.getText());
                    assertTrue(bar.getBounds().contains(tab));
                    assertClearTerrain(screen);
                    if (bar.vertical) {
                        assertFooter(screen);
                        assertTrue(tab.y >= screen.view.getBounds().getMaxY());
                        assertTrue(tab.getMaxX() < bar.window.getX());
                        assertTrue(screen.clearRoute.getBounds().getMaxX() < tab.x);
                    } else {
                        assertTrue(tab.x >= rail.getMaxX());
                        assertTrue(tab.getMaxY() < assertClickable(bar.resetZoom, screen).y);
                    }
                    assertFalse(tab.intersects(rail));
                    assertFalse(tab.intersects(assertClickable(bar.window, screen)));
                    assertFalse(assertClickable(bar.window, screen).intersects(assertClickable(screen.clearRoute, screen)));
                    Rectangle before = screen.view.getBounds();
                    bar.icons.doClick(0);
                    layout(screen);
                    assertTrue(screen.iconsShown);
                    assertEquals(bar.vertical ? "Back" : "Back to Map", bar.icons.getText());
                    assertNull(bar.icons.glyph);
                    assertEquals("Back to Map", bar.icons.getToolTipText());
                    if (bar.vertical) {
                        assertFalse(bar.rail.isVisible());
                        assertEquals(new Rectangle(size), bar.getBounds());
                        assertFalse(screen.view.isVisible());
                        assertTrue(screen.view.getBounds().isEmpty());
                        Rectangle key = SwingUtilities.convertRectangle(screen.iconsFloat.getParent(),
                            screen.iconsFloat.getBounds(), screen);
                        assertFalse(key.intersects(tab));
                        assertTrue(key.y < 10 && key.getMaxY() <= tab.y);
                    } else {
                        assertEquals(rail, assertClickable(bar.rail, screen));
                        assertTrue(screen.view.isVisible());
                        assertEquals(before, screen.view.getBounds());
                    }
                    Rectangle back = assertClickable(bar.icons, screen);
                    Rectangle full = assertClickable(bar.window, screen);
                    Rectangle clear = assertClickable(screen.clearRoute, screen);
                    assertEquals("Same hit area in both modes", tab, back);
                    assertCaptionFits(bar.icons, back);
                    assertFalse(back.intersects(full));
                    assertFalse(back.intersects(clear));
                    assertFalse(clear.intersects(full));
                    assertClearTerrain(screen);
                    bar.icons.doClick(0);
                    layout(screen);
                    assertNull(bar.active);
                    assertTrue(screen.view.isVisible());
                    assertEquals(before, screen.view.getBounds());
                    assertClickable(screen.clearRoute, screen);
                }
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void portraitRouteAndDividerShareTheFullClickHeightWhenOpenAndFolded() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            var bar = screen.sidebar;
            try {
                screen.setSize(338, 485);
                for (boolean open : new boolean[]{true, false, true}) {
                    bar.setExpanded(open);
                    layout(screen);
                    Rectangle terrain = screen.view.getBounds();
                    screen.setRouteClear(() -> {});
                    layout(screen);
                    assertEquals(terrain, screen.view.getBounds());
                    assertEquals(new Rectangle(0, terrain.height, 112, 33), screen.clearRoute.getBounds());
                    for (int y = terrain.height; y < terrain.height + 33; y++) {
                        assertSame(screen.clearRoute, SwingUtilities.getDeepestComponentAt(screen, 111, y));
                        assertSame(bar.rail, SwingUtilities.getDeepestComponentAt(screen, 112, y));
                    }
                    screen.clearRoute.doClick(0);
                    layout(screen);
                    assertEquals(open, bar.expanded);
                    assertEquals(terrain, screen.view.getBounds());
                    assertSame(bar.rail, SwingUtilities.getDeepestComponentAt(screen, 111, terrain.height + 32));
                }
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void portraitFoldKeepsOneDividerOnBothSidesWithoutMovingTheMapFrame() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            var bar = screen.sidebar;
            var host = screen.view.windowControls;
            try {
                for (int left : new int[]{0, 1600}) {
                    host.resize.place(new Rectangle(0, 0, 2400, 1100), new Rectangle(800, 80, 765, 503),
                        new Rectangle(left, 80, 352, 503));
                    screen.setBounds(7, 9, 338, 485);
                    Rectangle frame = screen.getBounds();
                    bar.setExpanded(true);
                    layout(screen);
                    assertEquals(368, screen.view.getHeight());
                    bar.rail.doClick(0);
                    layout(screen);
                    assertFooter(screen);
                    assertEquals(452, screen.view.getHeight());
                    Rectangle action = assertClickable(bar.window, screen);
                    checkArrowColor(bar.window, GameSkin.BRASS);
                    for (boolean active : new boolean[]{true, false}) {
                        screen.setRouteClear(active ? () -> fail("Route lost") : null);
                        layout(screen);
                        assertEquals(frame, screen.getBounds());
                        assertFooter(screen);
                        assertEquals(action, assertClickable(bar.window, screen));
                        assertFalse(bar.icons.isVisible());
                        assertClearTerrain(screen);
                    }
                    host.maximised = host.floating = true;
                    screen.present(true, 0, host.terrain);
                    layout(screen);
                    assertTrue(screen.pad.isVisible());
                    assertEquals(452, screen.pad.getHeight());
                    assertEquals(action, assertClickable(bar.window, screen));
                    checkArrowColor(bar.window, GameSkin.RETURN_RED);
                    host.maximised = host.floating = false;
                    screen.present(false, 0, host.terrain);
                    layout(screen);
                    assertFooter(screen);
                    assertEquals(frame, screen.getBounds());
                    assertEquals(action, assertClickable(bar.window, screen));
                }
            } finally {
                host.dispose();
                screen.stop();
            }
        });
    }

    @Test
    public void portraitIconsReturnOnlyWhenUnfoldedAndTheKeyRestoresItsLayout() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            MapSidebar bar = screen.sidebar;
            try {
                screen.setSize(373, 535);
                bar.setExpanded(false);
                for (boolean route : new boolean[]{false, true}) {
                    if (route) screen.setRouteClear(() -> fail("Opening the key should not cancel the route"));
                    layout(screen);
                    assertFooter(screen);
                    Rectangle map = screen.view.getBounds();
                    Rectangle arrows = assertClickable(bar.window, screen);
                    bar.rail.doClick(0);
                    layout(screen);
                    assertTrue(bar.expanded);
                    assertFooter(screen);
                    assertEquals(84, map.height - screen.view.getHeight());
                    Rectangle icons = assertClickable(bar.icons, screen);
                    Rectangle full = assertClickable(bar.window, screen);
                    bar.icons.doClick(0);
                    layout(screen);
                    assertTrue(screen.iconsShown);
                    assertEquals("Back", bar.icons.getText());
                    assertEquals("Back to Map", bar.icons.getToolTipText());
                    assertEquals(icons, assertClickable(bar.icons, screen));
                    assertEquals(full, assertClickable(bar.window, screen));
                    bar.icons.doClick(0);
                    layout(screen);
                    assertFalse(screen.iconsShown);
                    assertTrue(bar.expanded);
                    assertEquals(icons, assertClickable(bar.icons, screen));
                    bar.rail.doClick(0);
                    layout(screen);
                    assertFooter(screen);
                    assertEquals(map, screen.view.getBounds());
                    assertEquals(arrows, assertClickable(bar.window, screen));
                    assertClearTerrain(screen);
                }
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void fullscreenFiltersOnlyTakeTheSpaceNeededAndRestoreThePanel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create(true);
            MapSidebar bar = screen.sidebar;
            BigWindow host = screen.view.windowControls;
            try {
                screen.setRouteClear(() -> fail("The route remains active"));
                screen.setSize(828, 340);
                bar.setExpanded(true);
                layout(screen);
                bar.icons.doClick(0);
                layout(screen);
                assertEquals(bar.controlWidth(), bar.getWidth());
                bar.window.doClick(0);
                assertTrue(host.maximised);
                int width = -1;
                for (Dimension d : new Dimension[]{new Dimension(1633, 990), new Dimension(900, 1370),
                    new Dimension(765, 503), new Dimension(2500, 1310)}) {
                    screen.setSize(d);
                    layout(screen);
                    assertTrue(screen.view.isVisible());
                    assertTrue(screen.view.getWidth() > d.width / 2);
                    assertEquals(screen.view.getWidth(), bar.getX());
                    assertEquals(d.width, bar.getX() + bar.getWidth());
                    assertTrue(bar.getBounds().contains(assertClickable(bar.icons, screen)));
                    assertTrue(bar.getBounds().contains(assertClickable(bar.window, screen)));
                    assertTrue(bar.getBounds().contains(assertClickable(screen.clearRoute, screen)));
                    assertClearTerrain(screen);
                    assertEquals("Exit Fullscreen", bar.window.getText());
                    assertFalse(((JScrollPane) screen.iconsFloat.content).getHorizontalScrollBar().isVisible());
                    if (width > 0) {
                        assertEquals(width, bar.getWidth());
                    }
                    width = bar.getWidth();
                }
                screen.setSize(373, 535);
                layout(screen);
                assertTrue(screen.view.isVisible());
                assertEquals(screen.getWidth() - width, screen.view.getWidth());
                assertClearTerrain(screen);
                screen.setSize(1633, 990);
                layout(screen);
                assertEquals(width, bar.getWidth());
                assertClickable(screen.clearRoute, screen);
                bar.window.doClick(0);
                assertFalse(host.maximised);
                screen.setSize(828, 340);
                layout(screen);
                assertNull(bar.active);
                assertTrue(screen.view.isVisible());
                assertClickable(screen.clearRoute, screen);
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void floorShowsCurrentLevelAndOffersReturnOnlyWhenAway() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                MapSidebar bar = screen.sidebar;
                screen.view.setFollowing(false);
                bar.setExpanded(true);
                for (int player = 0; player <= 3; player++) {
                    screen.view.setPlayer(new net.runelite.api.coords.WorldPoint(3222, 3218, player));
                    for (int browsing = 0; browsing <= 3; browsing++) {
                        screen.view.choosePlane(browsing);
                        bar.sync();
                        assertEquals("Floor " + browsing, bar.floor.getText());
                        assertEquals(player != browsing, bar.floor.isEnabled());
                        if (player != browsing) {
                            assertTrue(bar.floor.getToolTipText().contains("your floor (" + player + ")"));
                            assertEquals(Cursor.HAND_CURSOR, bar.floor.getCursor().getType());
                        }
                        for (var dims : new Dimension[]{new Dimension(306, 182), new Dimension(306, 260),
                            new Dimension(973, 251), new Dimension(306, 485), new Dimension(338, 485),
                            new Dimension(386, 540), new Dimension(569, 720)}) {
                            screen.setSize(dims);
                            layout(screen);
                            int w = bar.floor.getWidth(), h = bar.floor.getHeight();
                            assertTrue("Floor action too small at " + dims, w >= 82);
                            var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                            var g = image.createGraphics();
                            try { bar.floor.printAll(g); } finally { g.dispose(); }
                            int gold = 0;
                            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                                if (image.getRGB(x, y) == GameSkin.BRASS.getRGB()) {
                                    assertTrue("Return arrow must stay left of the centered label", x < w / 2 - 18);
                                    gold++;
                                }
                            }
                            if (player == browsing) assertEquals(0, gold);
                            else assertTrue("No return arrow at " + dims, gold > 20);
                        }
                        bar.floor.doClick(0);
                        assertEquals(player, screen.view.plane);
                        assertEquals("Floor " + player, bar.floor.getText());
                        assertFalse(bar.floor.isEnabled());
                        assertFalse(screen.view.following);
                    }
                }
                screen.view.setPlayer(null);
                bar.sync();
                assertFalse(bar.floor.isEnabled());
                bar.floor.doClick(0);
                assertEquals(3, screen.view.plane);
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void floorAndIconsChangesPreserveTheCurrentMap() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                screen.setSize(840, 360);
                MapSidebar dock = screen.sidebar;
                dock.setExpanded(true);
                layout(screen);
                screen.view.setFollowing(false);
                screen.view.setPlayer(new net.runelite.api.coords.WorldPoint(3222, 3218, 0));
                dock.sync();
                assertFalse(dock.down.isEnabled());
                dock.up.doClick(0);
                assertEquals(1, screen.view.plane);
                dock.floor.doClick(0);
                assertEquals(0, screen.view.plane);
                assertEquals("Search places", screen.search.getAccessibleContext().getAccessibleName());
                assertNull(screen.search.getComponentPopupMenu());
                dock.icons.doClick(0);
                layout(screen);
                assertSame(screen.iconsFloat, dock.active);
                assertTrue(SwingUtilities.isDescendingFrom(screen.iconsPanel, dock));
                assertEquals(dock.getX(), screen.view.getWidth());
                assertEquals(dock.controlWidth(), dock.getWidth());
                assertEquals(dock.getX(), assertClickable(dock.rail, screen).x);
                screen.icons.changed.run();
                layout(screen);
                assertTrue(dock.expanded);
                assertTrue(screen.view.isVisible());
                dock.icons.doClick(0);
                layout(screen);
                assertTrue(screen.view.isVisible());
                assertTrue(dock.rail.isVisible());
                assertTrue(dock.expanded);
                assertNull(dock.active);
                assertFalse(screen.iconsFloat.isVisible());
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void fullScreenAndDrawerNeverCoverInteractiveControlsAtAnySize() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            MapSidebar bar = screen.sidebar;
            BigWindow host = screen.view.windowControls;
            try {
                bar.setExpanded(true);
                for (boolean large : new boolean[]{false, true}) {
                    host.maximised = large;
                    for (int w : new int[]{306, 373, 499, 828, 1260}) {
                        for (int h : new int[]{176, 182, 220, 229, 230, 242, 308, 340, 536, 990}) {
                            screen.setSize(w, h);
                            layout(screen);
                            Rectangle target = assertClickable(bar.window, screen);
                            Rectangle tab = assertClickable(bar.icons, screen);
                            assertTrue(target.x + target.width >= w - 7);
                            assertTrue(target.y + target.height >= h - 6);
                            assertFalse(target.intersects(tab));
                            assertTrue(bar.getBounds().contains(target));
                            assertClearTerrain(screen);
                            Rectangle above = assertClickable(bar.vertical ? bar.region : bar.floor, screen);
                            assertTrue(target.y >= above.getMaxY() + 5);
                            assertEquals(large ? "Exit Fullscreen" : "Expand Map", bar.window.getText());
                        }
                    }
                }
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void smallPanelsScrollTheIconIndexAndRestoreTheFoldedMap() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                screen.setSize(306, 176);
                for (Layer group : Layer.values()) {
                    screen.icons.add(group, group.title, () -> new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB));
                }
                layout(screen);
                Rectangle folded = screen.view.getBounds();
                assertFalse(screen.sidebar.expanded);
                screen.showIcons(true);
                layout(screen);
                assertTrue(screen.sidebar.expanded);
                JScrollPane scroll = (JScrollPane) screen.iconsFloat.content;
                assertTrue(scroll.getVerticalScrollBar().isVisible());
                assertFalse(scroll.getHorizontalScrollBar().isVisible());
                AbstractButton options = button(screen.iconsPanel, "Display options");
                assertNotNull(options);
                options.scrollRectToVisible(new Rectangle(options.getSize()));
                layout(screen);
                assertTrue(scroll.getViewport().getViewPosition().y > 0);
                Point hit = SwingUtilities.convertPoint(options, options.getWidth() / 2, options.getHeight() / 2, screen);
                assertSame(options, SwingUtilities.getDeepestComponentAt(screen, hit.x, hit.y));

                screen.sidebar.icons.doClick(0);
                layout(screen);
                assertFalse(screen.sidebar.expanded);
                assertEquals(folded, screen.view.getBounds());
                screen.showIcons(true);
                layout(screen);
                assertEquals(new Point(), scroll.getViewport().getViewPosition());
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void centerAlwaysReturnsToThePlayerAndClearWorksEvenWhenFolded() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                MapSidebar dock = screen.sidebar;
                screen.setSize(828, 338);
                dock.setExpanded(true);
                layout(screen);
                screen.view.setFollowing(false);
                screen.search.setText("Lumbridge");
                screen.view.centerAction.run();
                assertTrue(screen.view.following);
                assertTrue(screen.search.getText().isEmpty());
                screen.view.centerAction.run();
                assertTrue(screen.view.following);
                assertFalse(screen.clearRoute.isVisible());
                int[] cleared = {0};
                for (Dimension d : new Dimension[]{new Dimension(828, 338), new Dimension(364, 530),
                    new Dimension(306,176)}) {
                    screen.setSize(d);
                    for (boolean open : new boolean[]{true, false}) {
                        dock.setExpanded(open);
                        screen.setRouteClear(() -> ++cleared[0]);
                        layout(screen);
                        assertTrue(screen.clearRoute.isVisible());
                        Rectangle button = screen.clearRoute.getBounds();
                        assertClearTerrain(screen);
                        assertTrue(dock.getBounds().contains(button));
                        assertSame(screen.clearRoute, SwingUtilities.getDeepestComponentAt(screen,
                            (int) button.getCenterX(), (int) button.getCenterY()));
                        screen.clearRoute.doClick(0);
                        assertFalse(screen.clearRoute.isVisible());
                        assertEquals(open, dock.expanded);
                    }
                }
                assertEquals(6, cleared[0]);
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void iconFiltersReflowOnResizeAndPersistChoices() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                for (Layer group : Layer.values()) {
                    screen.icons.add(group, "A very long icon name from the dataset for group " + group.name(),
                        () -> new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB));
                    screen.icons.open.add(group);
                }
                screen.setSize(828, 338);
                screen.sidebar.setExpanded(true);
                screen.sidebar.icons.doClick(0);
                layout(screen);
                JScrollPane scroll = (JScrollPane) screen.iconsFloat.content;
                assertFalse(scroll.getHorizontalScrollBar().isVisible());
                assertFalse(scroll.getVerticalScrollBar().isVisible());
                Object[] saved = new Object[2];
                screen.icons.set = (key, value) -> {
                    saved[0] = key;
                    saved[1] = value;
                };
                button(screen.iconsPanel, "Display options").doClick(0);
                layout(screen);
                assertTrue(screen.detailScroll.isVisible());
                button(screen.detailPanel, "Place names").doClick(0);
                assertArrayEquals(new Object[]{"showLabels", false}, saved);
                screen.setSize(346, 530);
                layout(screen);
                assertFalse(screen.detailScroll.isVisible());
                assertNotNull(button(screen.iconsPanel, "Locked icons in red"));
                assertFalse(scroll.getHorizontalScrollBar().isVisible());
                assertTrue(scroll.getVerticalScrollBar().isVisible());
                assertTrue(screen.sidebar.vertical);
                assertTrue(screen.sidebar.expanded);
                assertSame(screen.sidebar.active, screen.iconsFloat);
                screen.showIcons(false);
                layout(screen);
                assertClearTerrain(screen);
            } finally {
                screen.stop();
            }
        });
    }

    private static AbstractButton button(Container parent, String text) {
        for (Component child : parent.getComponents()) {
            if (child instanceof AbstractButton && text.equals(((AbstractButton) child).getText())) {
                return (AbstractButton) child;
            }
            if (child instanceof Container) {
                var nested = button((Container) child, text);
                if (nested != null) return nested;
            }
        }
        return null;
    }

    @Test
    public void relatedControlsStayAdjacentOnShortAndWideMaps() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                MapSidebar bar = screen.sidebar;
                bar.setExpanded(true);
                for (Dimension size : new Dimension[]{new Dimension(306,182), new Dimension(373,535),
                    new Dimension(973,243), new Dimension(1633,990), new Dimension(1250,1600)}) {
                    screen.setSize(size);
                    layout(screen);
                    for (JButton[] pair : new JButton[][]{{bar.zoomOut,bar.zoomIn},{bar.down,bar.up}}) {
                        Rectangle a = assertClickable(pair[0],screen);
                        Rectangle b = assertClickable(pair[1],screen);
                        assertEquals(size.toString(),a.y,b.y);
                        assertEquals(size.toString(),3, b.x - a.x - a.width);
                        assertTrue(a.width <= 34 && a.width == b.width);
                    }
                    Rectangle center = assertClickable(bar.resetZoom,screen), floor = assertClickable(bar.floor,screen);
                    assertTrue(center.width <= 158);
                    Rectangle entry = SwingUtilities.convertRectangle(screen.search.getParent(),screen.search.getBounds(),screen);
                    Rectangle menu = assertClickable(bar.region,screen);
                    assertEquals(entry.y,menu.y);
                    assertEquals(3, menu.x - entry.x - entry.width);
                    if (bar.vertical) {
                        assertFooter(screen);
                        assertEquals(center.y, entry.y);
                        assertTrue(center.getMaxY() < floor.y);
                        assertEquals(floor.y, assertClickable(bar.icons, screen).y);
                        assertEquals(menu.getMaxX(), assertClickable(bar.window, screen).getMaxX(), 0);
                    } else {
                        assertEquals(center.x, floor.x);
                        assertTrue(center.getMaxY() < floor.y);
                        assertTrue(floor.getMaxY() < menu.y);
                        assertTrue(assertClickable(bar.icons, screen).getMaxY() < center.y);
                    }
                    assertTrue(menu.width <= 34);
                    assertEquals("Quick search",bar.region.getAccessibleContext().getAccessibleName());
                }
            } finally {
                screen.stop();
            }
        });
    }

    @Test public void quickSearchFromRaidOpensCorrectedLobbyAndRetainsCenterMap() throws Exception {
        var index = LocalMapIndexTest.dungeons(MapCatalog.load(new Gson()), 144);
        SwingUtilities.invokeAndWait(() -> {
            var screen = create();
            try {
                screen.setData(index.maps, index.data);
                screen.setSize(750, 320);
                screen.setRouteClear(() -> fail("Quick Search must not clear a route"));
                var raid = new WorldPoint(3936, 5408, 0);
                var view = screen.view;
                view.setPlayer(raid, MapContext.resolve(index.maps, raid, null));
                assertTrue(view.noticeVisible());
                var picker = screen.quickSearch(index.maps);
                var items = new java.util.TreeMap<String, JMenuItem>(String.CASE_INSENSITIVE_ORDER);
                for (var c : picker.getComponents()) {
                    var group = (JMenu)c;
                    for (int i = 0; i < group.getItemCount(); i++) {
                        var item = group.getItem(i);
                        assertNull(items.put(item.getText(), item));
                    }
                }
                assertEquals(index.maps.quickSearch.entries.keySet(), items.keySet());
                var tombs = items.get("Tombs of Amascut");
                screen.search.setText("Tombs");
                tombs.doClick(0);
                assertFalse(view.noticeVisible());
                assertFalse(view.following);
                assertNull(view.selected());
                assertEquals(42, view.map.id);
                assertEquals(3359.5, view.centerX, 0);
                assertEquals(9257.5, view.centerY, 0);
                assertEquals(0, view.plane);
                assertEquals("", screen.search.getText());
                assertFalse(screen.typing.isRunning());
                assertEquals(raid, view.player());
                view.centerOnPlayer();
                assertTrue(view.noticeVisible());
                // Stale menu actions cannot jump into a previously loaded atlas.
                var replacement = LocalMapIndexTest.chartIndex();
                screen.setData(replacement.maps, replacement.data);
                tombs.doClick(0);
                assertTrue(view.noticeVisible());
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void quickSearchGroupsEveryOfficialMapOnceAndExcludesFullMap() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create();
            try {
                var maps = new java.util.ArrayList<BaseMap>();
                String[] names = {"Full Map","Gielinor Surface","Ardougne","Castle","Beneath","Zulrah","Lumbridge","Surface","Troll Stronghold"};
                for (int i=0; i<names.length; i++) {
                    maps.add(new BaseMap(i-1,names[i],0,0,1,1,0,0,0));
                }
                var picker = screen.quickSearch(new BaseMaps(maps));
                var actual = new java.util.ArrayList<String>();
                for (Component c : picker.getComponents()) {
                    assertTrue(c instanceof JMenu);
                    JMenu range=(JMenu)c;
                    assertTrue(range.getText().matches("[A-Z](–[A-Z])?"));
                    for (int i=0; i<range.getItemCount();i++) {
                        String name=range.getItem(i).getText();
                        assertTrue(name.charAt(0) >= range.getText().charAt(0) && name.charAt(0) <= range.getText().charAt(range.getText().length()-1));
                        actual.add(name);
                    }
                }
                assertFalse(actual.contains("Full Map"));
                assertEquals(java.util.List.of("Ardougne", "Beneath", "Castle", "Gielinor Surface", "Lumbridge", "Surface", "Troll Stronghold", "Zulrah"), actual);
                assertEquals(0,screen.quickSearch(null).getComponentCount());
            } finally {
                screen.stop();
            }
        });
    }
}

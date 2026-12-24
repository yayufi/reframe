package com.outerframe;

import com.outerframe.OuterFrameConfig.MapSizing;
import com.outerframe.OuterFrameConfig.Snap;
import com.outerframe.atlas.MapPlacement;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import org.junit.Test;
import static org.junit.Assert.*;

public class PanelLayoutTest
{
    static final class Prefs implements OuterFrameConfig
    {
        boolean vertical, invert, left, right, bottom, fill, top, off, undocked;
        boolean transparent, corners;
        @Override public boolean transparentBar() { return transparent; }
        @Override public boolean fillPanelCorners() { return corners; }
        int gap, x, y;
        MapSizing size = MapSizing.FIT;
        @Override public boolean pinnedMap() { return !off; }
        @Override public boolean showMapPanel() { return !undocked; }
        @Override public boolean verticalMap() { return vertical; }
        @Override public boolean invertMapSide() { return invert; }
        @Override public boolean leftPanel() { return left; }
        @Override public boolean rightPanel() { return right; }
        @Override public boolean bottomPanel() { return bottom; }
        @Override public boolean topPanel() { return top; }
        @Override public boolean fillGap() { return fill; }
        @Override public int mapGap() { return gap; }
        @Override public MapSizing mapSizing() { return size; }
        @Override public int dx() { return x; }
        @Override public int dy() { return y; }
    }

    private final Prefs settings = new Prefs();
    private final Dimension desktop = new Dimension(1890, 1053);

    private void choose(int mask)
    {
        settings.top = (mask & 1) != 0;
        settings.right = (mask & 2) != 0;
        settings.left = (mask & 4) != 0;
        settings.fill = (mask & 8) != 0;
        settings.vertical = (mask & 16) != 0;
        settings.invert = (mask & 32) != 0;
        settings.bottom = (mask & 64) != 0;
    }

    @Test public void everyCheckboxWorksIndependentlyOnAllFourEdges()
    {
        for (int mask = 0; mask < 128; mask++)
        {
            choose(mask);
            Frame f = PanelLayout.fit(desktop, desktop, settings);
            PanelLayout p = f.panels;
            assertEquals((mask & (1 | 2 | 4 | 8 | 64)) == 0, p == null);
            if (p == null) continue;
            boolean portrait = settings.vertical;
            assertEquals(settings.top, p.top != null);
            assertEquals(settings.bottom, p.bottom != null);
            assertEquals(settings.left, p.left != null);
            assertEquals(settings.right, p.right != null);
            assertEquals(settings.fill, p.between != null);
            int height = 503 + (settings.top ? 32 : 0) + (p.bottom == null ? 0 : 110);
            int width = 765 + (p.left == null ? 0 : 210) + (p.right == null ? 0 : 210);
            int x = f.x - (p.left == null ? 0 : 210);
            int y = f.y - (p.top == null ? 0 : 32);
            if (settings.top) assertEquals(new Rectangle(f.x, y, 765, 32), p.top);
            if (p.left != null) assertEquals(new Rectangle(x, y, 210, height), p.left);
            if (p.right != null) assertEquals(new Rectangle(f.x + 765, y, 210, height), p.right);
            if (p.bottom != null) assertEquals(new Rectangle(f.x, f.y + 503, 765, 110), p.bottom);
            Rectangle dock = p.dock(new Rectangle(f.x, f.y, 765, 503), desktop, new Rectangle(desktop));
            assertEquals(portrait ? 352 : width, dock.width);
            // With both bottom and fill enabled the 1053 px window reserves
            // space opposite the map and shortens the map, never its width.
            int mapHeight = settings.bottom && settings.fill ? (settings.top ? 291 : 320) : 325;
            assertEquals(portrait ? height : mapHeight, dock.height);
            if (portrait)
                assertEquals(settings.invert, dock.x > f.x);
            else
                assertEquals(settings.invert, dock.y < f.y);
            if (settings.fill)
            {
                assertEquals(portrait ? 210 : width, p.between.width);
                assertEquals(portrait ? height : 64, p.between.height);
            }
            assertFalse(p.outer.intersects(dock));
            assertEquals(p.outer.width * p.outer.height + dock.width * dock.height,
                p.outer.union(dock).width * p.outer.union(dock).height);
        }
    }

    @Test public void invertedTopMapPrecedesTheBarAndSidePanelsTrackItsUpperEdge()
    {
        settings.left = settings.right = settings.bottom = settings.invert = true;
        for (boolean bar : new boolean[]{false, true})
        for (boolean fill : new boolean[]{false, true})
        for (int gap : new int[]{0, 18})
        {
            settings.top = bar;
            settings.fill = fill;
            settings.gap = gap;
            Frame frame = PanelLayout.fit(desktop, desktop, settings);
            PanelLayout p = frame.panels;
            Rectangle game = new Rectangle(frame.x, frame.y, frame.width, frame.height);
            Rectangle dock = p.dock(game, desktop, new Rectangle(desktop));
            int top = bar ? p.top.y : game.y;
            assertEquals(top, p.left.y);
            assertEquals(top, p.right.y);
            assertEquals(top, dock.y + dock.height + (fill && gap == 0 ? 64 : gap));
            if (bar) assertEquals(game.y, p.top.y + p.top.height);
            if (fill) assertEquals(dock.y + dock.height, p.between.y);
        }
    }

    @Test public void panelsRemainIndependentWithNoMapOnDemandMapAndResizableMap()
    {
        for (int mode = 0; mode < 3; mode++)
        for (int mask = 0; mask < 128; mask++)
        {
            choose(mask);
            settings.off = mode == 0;
            settings.undocked = mode == 1;
            settings.size = mode == 2 ? MapSizing.CUSTOM : MapSizing.FIT;
            Frame f = PanelLayout.fit(desktop, desktop, settings);
            int left = settings.left ? 210 : 0;
            int width = 765 + left + (settings.right ? 210 : 0);
            int height = 503 + (settings.top ? 32 : 0) + (settings.bottom ? 110 : 0);
            int x = f.x - left, y = f.y - (settings.top ? 32 : 0);
            if (mode != 2)
            {
                assertEquals((desktop.width - width) / 2, x);
                assertEquals((desktop.height - height) / 2, y);
            }
            if (height == 503 && width == 765)
            {
                assertNull(f.panels);
                continue;
            }
            PanelLayout p = f.panels;
            assertEquals(new Rectangle(x, y, width, height), p.outline());
            assertNull(p.between);
            assertEquals(settings.left ? new Rectangle(x, y, 210, height) : null, p.left);
            assertEquals(settings.right ? new Rectangle(f.x + 765, y, 210, height) : null, p.right);
            assertEquals(settings.bottom ? new Rectangle(f.x, f.y + 503, 765, 110) : null, p.bottom);
            assertEquals(settings.top ? new Rectangle(f.x, y, 765, 32) : null, p.top);
        }
    }

    @Test public void undockedPanelsRespectExactFitAndPreserveTheGameThroughResize()
    {
        choose(1 | 2 | 4 | 8 | 64);
        settings.undocked = true;
        settings.x = Integer.MAX_VALUE;
        settings.y = Integer.MIN_VALUE;
        for (int w : new int[]{765, 974, 975, 1184, 1185, 1600})
        for (int h : new int[]{503, 534, 535, 644, 645, 1040})
        {
            Dimension canvas = new Dimension(w, h);
            Frame f = PanelLayout.fit(canvas, desktop, settings);
            PanelLayout p = f.panels;
            assertEquals(765, f.width);
            assertEquals(503, f.height);
            assertEquals(w >= 975, p != null && p.right != null);
            assertEquals(w >= 1185, p != null && p.left != null);
            assertEquals(h >= 535, p != null && p.top != null);
            assertEquals(h >= 645, p != null && p.bottom != null);
            if (p == null) continue;
            assertNull(p.between);
            assertTrue(new Rectangle(canvas).contains(p.outline()));
            assertEquals(w, p.outer.x + p.outer.width);
            assertEquals(0, p.outer.y);
        }
    }

    @Test public void autoCountsBothColumnsAndBottomEvenWithNoDock()
    {
        assertEquals(150, ScalePlan.fit(0, 1920, 1080, false, Snap.BOTTOM, 0, 0, 2, false));
        assertEquals(150, ScalePlan.fit(0, 1920, 1080, false, Snap.LEFT, 210, 32, 0, true));
        assertEquals(175, ScalePlan.fit(0, 1920, 1080, false, Snap.TOP, 0, 0, 0, false));
    }

    @Test public void scaleLimitUsesTheActualBarHeight()
    {
        settings.top = true;
        assertEquals(200, ScalePlan.fit(200, 1600, 1070, false, Snap.BOTTOM, 0,
            PanelLayout.topHeight(settings), 0, false));
        settings.transparent = true;
        assertEquals(198, ScalePlan.fit(200, 1600, 1070, false, Snap.BOTTOM, 0,
            PanelLayout.topHeight(settings), 0, false));
    }

    @Test public void fractionalScalingAndTightCanvasesNeverCoverTheGame()
    {
        for (int[] shape : new int[][]{{1890,1053}, {1647,1008}, {1185,890}, {955,1050},
            {962,729}, {1366,688}, {1250,610}, {900,540}, {765,503}})
        {
            Dimension canvas = new Dimension(shape[0], shape[1]);
            for (double scale : new double[]{1.0,1.1,1.18,1.25,1.5,2.0})
            {
                Dimension view = new Dimension((int) (canvas.width * scale), (int) (canvas.height * scale));
                Rectangle screen = new Rectangle(-2127, 35, view.width, view.height);
                for (int mask = 0; mask < 128; mask++)
                {
                    choose(mask);
                    for (int gap : new int[]{0, 7, 52, 210, 256})
                    {
                        settings.gap = gap;
                        settings.x = settings.invert ? Integer.MAX_VALUE : Integer.MIN_VALUE;
                        settings.y = -settings.x - 1;
                        Frame f = PanelLayout.fit(canvas, view, settings);
                        Rectangle game = new Rectangle(f.x, f.y, f.width, f.height);
                        assertEquals(new Dimension(765,503), game.getSize());
                        assertTrue(new Rectangle(canvas).contains(game));
                        PanelLayout p = f.panels;
                        if (p == null) continue;
                        assertTrue(new Rectangle(canvas).contains(p.outer));
                        int area = 765 * 503;
                        for (Rectangle r : new Rectangle[]{p.left, p.right, p.bottom, p.top, p.between})
                        {
                            if (r == null) continue;
                            assertTrue(p.outer.contains(r));
                            assertFalse(r.intersects(game));
                            area += r.width * r.height;
                        }
                        assertEquals(area, p.outer.width * p.outer.height);
                        Rectangle map = MapPlacement.logical(p.dock(game, canvas, screen), screen, canvas);
                        if (map == null) continue;
                        assertFalse(p.outer.intersects(map));
                        assertTrue(new Rectangle(canvas).contains(map));
                        if (settings.fill)
                        {
                            Rectangle all = map.union(p.outer);
                            assertEquals(all.width * all.height, area + map.width * map.height);
                        }
                    }
                }
            }
        }
    }

    @Test public void autoLeavesRoomForExtensionsAndNativeCanvasStaysUsable()
    {
        for (Snap snap : Snap.values())
        {
            boolean portrait = snap == Snap.LEFT || snap == Snap.RIGHT;
            int scale = ScalePlan.fit(0, 1890, 1053, true, snap, portrait ? 210 : 64, 32, 2, true);
            Dimension logical = new Dimension((int) (1890 / (scale / 100.0)), (int) (1053 / (scale / 100.0)));
            choose(15 | 64);
            settings.vertical = portrait;
            settings.invert = snap == Snap.RIGHT || snap == Snap.TOP;
            PanelLayout layout = PanelLayout.fit(logical, desktop, settings).panels;
            assertNotNull(layout.right);
            assertNotNull(layout.left);
            assertNotNull(layout.bottom);
            assertNotNull(layout.between);
            Dimension small = new Dimension(765,503);
            assertTrue(PanelLayout.fit(small, small, settings).fillsCanvas());
            assertNull(PanelLayout.fit(small, small, settings).panels);
        }
    }

    @Test public void transparentBarReservesSpaceWithoutRaisingTheColumnsOrTheOuterTrim()
    {
        settings.transparent = true;
        for (int mask = 0; mask < 128; mask++)
        {
            choose(mask | 1);
            Frame f = PanelLayout.fit(desktop, desktop, settings);
            PanelLayout p = f.panels;
            assertTrue(p.transparent);
            assertEquals(new Rectangle(f.x, f.y - 36, 765, 36), p.top);
            assertEquals(f.y, p.outline().y);
            assertFalse(p.outline().intersects(p.top));
            for (Rectangle column : new Rectangle[]{p.left, p.right})
            {
                if (column == null) continue;
                assertEquals(f.y, column.y);
                assertEquals(503 + (settings.bottom ? 110 : 0), column.height);
            }
            Rectangle game = new Rectangle(f.x, f.y, 765, 503);
            Rectangle dock = p.dock(game, desktop, new Rectangle(desktop));
            assertFalse(dock.intersects(p.top));
            if (settings.vertical)
            {
                assertEquals(f.y, dock.y);
                assertEquals(503 + (settings.bottom ? 110 : 0), dock.height);
                assertFalse(p.hasDoors(game, dock));
            }
            else if (settings.invert)
            {
                assertEquals(p.top.y, p.trimBounds(dock).y + p.trimBounds(dock).height);
                if (settings.fill) assertEquals(p.between, p.trimBounds(null));
            }
        }
    }

    @Test public void stoneEndsUseTheVisibleDockHeightAndDisappearWithTheMap()
    {
        settings.transparent = true;
        settings.top = settings.bottom = true;
        for (int mask = 1; mask < 4; mask++)
        for (boolean corners : new boolean[]{false, true})
        for (MapSizing mode : MapSizing.values())
        for (boolean before : new boolean[]{false, true})
        {
            settings.invert = before;
            settings.left = (mask & 1) != 0;
            settings.right = (mask & 2) != 0;
            settings.corners = corners;
            settings.size = mode;
            Frame f = PanelLayout.fit(desktop, desktop, settings);
            PanelLayout p = f.panels;
            Rectangle game = new Rectangle(f.x, f.y, 765, 503);
            Rectangle map = p.dock(game, desktop, new Rectangle(desktop));
            boolean doors = !corners && mode != MapSizing.CUSTOM;
            assertEquals(doors, p.hasDoors(game, map));
            assertFalse(p.hasDoors(game, null));
            assertNull(p.dockOutline(f, null));
            assertEquals(new Rectangle(f.x, f.y + 503, 765, 110), p.bottom);
            Rectangle cropped = new Rectangle(f.x, map.y, 765, map.height);
            assertEquals(doors ? map : cropped, p.dockOutline(f, cropped));
            assertEquals(map, p.dockOutline(f, map));
            assertEquals(p.outer.width, map.width);
            // A stale cached dock must not paint a door over a newly moved panel.
            cropped.y = f.y;
            assertSame(cropped, p.dockOutline(f, cropped));
        }
    }

    @Test public void headerFittingsStayOnTheirOwnSideOfSharedTrim()
    {
        choose(1 | 2 | 4);
        PanelLayout p = PanelLayout.fit(desktop, desktop, settings).panels;
        Rectangle body = p.outer;
        BufferedImage image = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        for (int gap = 0; gap <= 7; gap++)
        {
            for (int side = 0; side < 3; side++)
            {
                Rectangle neighbor = new Rectangle(body);
                if (side == 0) neighbor.y -= body.height + gap;
                if (side == 1) neighbor.x -= body.width + gap;
                if (side == 2) neighbor.x += body.width + gap;
                Graphics2D g = image.createGraphics();
                try
                {
                    SceneClip.clipHeader(g, p, neighbor);
                    Rectangle limit = g.getClipBounds();
                    assertFalse(limit.intersects(neighbor));
                    assertTrue(limit.contains(p.top));
                    int reach = side == 0 ? body.y - limit.y : side == 1 ? body.x - limit.x
                        : limit.x + limit.width - body.x - body.width;
                    assertEquals(Math.min(3, (gap + (side == 2 ? 1 : 0)) / 2), reach);
                }
                finally
                {
                    g.dispose();
                }
            }
        }
    }

    @Test public void panelBackdropDoesNotBecomeAWidgetOrPaintOverTheGame()
    {
        choose(31 | 64);
        Frame f = PanelLayout.fit(desktop, desktop, settings);
        MarginOverlay overlay = new MarginOverlay(() -> f);
        BufferedImage image = new BufferedImage(desktop.width, desktop.height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.MAGENTA);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        assertNull(overlay.render(g));
        assertEquals(Color.MAGENTA, g.getColor());
        g.dispose();
        for (int y = f.y; y < f.y + 503; y++)
            for (int x = f.x; x < f.x + 765; x++)
                assertEquals(Color.MAGENTA.getRGB(), image.getRGB(x, y));
        for (Rectangle r : new Rectangle[]{f.panels.right, f.panels.bottom, f.panels.between})
        {
            assertTrue(f.outside(r.x, r.y));
            assertEquals(0xff281f1b, image.getRGB(r.x + r.width / 2, r.y + r.height / 2));
        }
    }
}

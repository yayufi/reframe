package com.outerframe;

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
        boolean left, right, bottom;
        int x, y;
        @Override public boolean leftPanel() { return left; }
        @Override public boolean rightPanel() { return right; }
        @Override public boolean bottomPanel() { return bottom; }
        @Override public int dx() { return x; }
        @Override public int dy() { return y; }
    }

    private final Prefs settings = new Prefs();
    private final Dimension desktop = new Dimension(1890, 1053);

    private void choose(int mask)
    {
        settings.left = (mask & 1) != 0;
        settings.right = (mask & 2) != 0;
        settings.bottom = (mask & 4) != 0;
    }

    @Test public void panelsStayIndependentAndCenteredWithTheGame()
    {
        for (int mask = 0; mask < 8; mask++)
        {
            choose(mask);
            Frame f = PanelLayout.fit(desktop, settings);
            int left = settings.left ? 210 : 0;
            int width = 765 + left + (settings.right ? 210 : 0);
            int height = 503 + (settings.bottom ? 110 : 0);
            int x = (desktop.width - width) / 2, y = (desktop.height - height) / 2;
            assertEquals(x + left, f.x);
            assertEquals(y, f.y);
            PanelLayout p = f.panels;
            if (mask == 0)
            {
                assertNull(p);
                continue;
            }
            assertEquals(new Rectangle(x, y, width, height), p.outer);
            assertEquals(settings.left ? new Rectangle(x, y, 210, height) : null, p.left);
            assertEquals(settings.right ? new Rectangle(f.x + 765, y, 210, height) : null, p.right);
            assertEquals(settings.bottom ? new Rectangle(f.x, y + 503, 765, 110) : null, p.bottom);
        }
    }

    @Test public void panelsRespectExactFitAndPreserveTheGameThroughResize()
    {
        choose(7);
        settings.x = Integer.MAX_VALUE;
        settings.y = Integer.MIN_VALUE;
        for (int w : new int[]{765, 974, 975, 1184, 1185, 1600})
        for (int h : new int[]{503, 612, 613, 1040})
        {
            Dimension canvas = new Dimension(w, h);
            Frame f = PanelLayout.fit(canvas, settings);
            PanelLayout p = f.panels;
            assertEquals(765, f.width);
            assertEquals(503, f.height);
            assertEquals(w >= 975, p != null && p.right != null);
            assertEquals(w >= 1185, p != null && p.left != null);
            assertEquals(h >= 613, p != null && p.bottom != null);
            if (p == null) continue;
            assertTrue(new Rectangle(canvas).contains(p.outer));
            assertEquals(w, p.outer.x + p.outer.width);
            assertEquals(0, p.outer.y);
        }
    }

    @Test public void fractionalScalingAndOffsetsNeverCoverTheGame()
    {
        for (int percent : new int[]{100, 110, 125, 150, 200})
        for (int mask = 0; mask < 8; mask++)
        for (int offset : new int[]{Integer.MIN_VALUE, -73, 0, 42, Integer.MAX_VALUE})
        {
            choose(mask);
            settings.x = settings.y = offset;
            Dimension canvas = new Dimension(desktop.width * 100 / percent, desktop.height * 100 / percent);
            Frame f = PanelLayout.fit(canvas, settings);
            Rectangle game = new Rectangle(f.x, f.y, f.width, f.height);
            assertTrue(new Rectangle(canvas).contains(game));
            PanelLayout p = f.panels;
            if (p == null) continue;
            assertTrue(new Rectangle(canvas).contains(p.outer));
            assertTrue(p.outer.contains(game));
            for (Rectangle r : new Rectangle[]{p.left, p.right, p.bottom})
            {
                if (r == null) continue;
                assertTrue(p.outer.contains(r));
                assertFalse(game.intersects(r));
            }
        }
    }

    @Test public void panelBackdropDoesNotBecomeAWidgetOrPaintOverTheGame()
    {
        choose(7);
        Frame f = PanelLayout.fit(desktop, settings);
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
        BufferedImage grain = net.runelite.client.util.ImageUtil.loadImageResource(PanelLayoutTest.class, "panel-grain.png");
        for (Rectangle r : new Rectangle[]{f.panels.left, f.panels.right, f.panels.bottom})
        {
            assertTrue(f.outside(r.x, r.y));
            int x = r.x + r.width / 2, y = r.y + r.height / 2;
            int shade = (grain.getRGB(x % grain.getWidth(), y % grain.getHeight()) & 255) - 128;
            assertEquals(0xff281f1b + shade * 0x010101, image.getRGB(x, y));
        }
    }
}

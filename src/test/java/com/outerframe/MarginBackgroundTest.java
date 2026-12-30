package com.outerframe;

import com.outerframe.OuterFrameConfig.Background;
import java.awt.Color;
import java.awt.EventQueue;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class MarginBackgroundTest
{
    @Test public void onlyTheFourSolidColorsAreOfferedAndEspressoIsTheDefault()
    {
        assertEquals(Background.ESPRESSO, new OuterFrameConfig() {}.background());
        int[] palette = {0, 0x1F1916, 0x49382D, 0xA38B71};
        assertEquals(palette.length, Background.values().length);
        Frame f = Frame.fit(1209, 900, 53, -108);
        for (Background bg : Background.values())
        {
            assertEquals(palette[bg.ordinal()], bg.color.getRGB() & 0xFFFFFF);
            checkLayout(f, bg, null, false);
        }
    }

    @Test public void exactTrimAndSolidMarginsClipAtEveryCanvasEdge()
    {
        for (Frame f : new Frame[] {Frame.fit(1539, 1050, 0, 0), Frame.fit(1170, 840, 1000, -1000),
            Frame.fit(1170, 840, -1000, 1000), Frame.fit(766, 505, 0, 0), Frame.fit(765, 503, 0, 0)})
        {
            checkLayout(f, Background.ESPRESSO, null, false);
        }
    }

    @Test public void flushDocksShareOneOutlineOnEachSide()
    {
        Frame f = Frame.fit(1647, 1200, 0, 0);
        for (Rectangle dock : new Rectangle[]{
            new Rectangle(f.x, f.y + f.height, f.width, 324),
            new Rectangle(f.x, f.y - 315, f.width, 315),
            new Rectangle(f.x - 340, f.y, 340, f.height),
            new Rectangle(f.x + f.width, f.y, 360, f.height)})
        {
            checkLayout(f, Background.SAND, dock, true);
        }
    }

    @Test public void aGapOrCustomMisalignmentKeepsTheOutlineAroundTheGame()
    {
        Frame f = Frame.fit(1647, 1200, 0, 0);
        checkLayout(f, Background.WALNUT, new Rectangle(f.x, f.y + f.height + 18, f.width, 324), false);
        checkLayout(f, Background.WALNUT, new Rectangle(f.x - 1, f.y + f.height, f.width, 324), false);
        checkLayout(f, Background.WALNUT, new Rectangle(f.x, f.y + f.height, f.width - 1, 324), false);
        checkLayout(f, Background.WALNUT, new Rectangle(f.x, f.y + f.height - 1, f.width, 324), false);
    }

    @Test public void liveDockPaintsAfterTheMaskAndClosingItRestoresTheGameEdge() throws Exception
    {
        Frame f = Frame.fit(1647, 1200, 0, 0);
        Rectangle dock = new Rectangle(f.x, f.y + f.height, f.width, 324);
        PinnedMapHost.Window window = mock(PinnedMapHost.Window.class);
        when(window.dockBounds()).thenReturn(dock);
        doAnswer(i -> {
            Graphics2D g = i.getArgument(0);
            g.setColor(Color.BLUE);
            g.fill(dock);
            return null;
        }).when(window).paintDock(any(Graphics2D.class));
        PinnedMapHost host = new PinnedMapHost(() -> window, true);
        MarginOverlay overlay = new MarginOverlay(() -> f, () -> null, () -> false, () -> false, () -> host);
        BufferedImage img = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try
        {
            host.layout(f);
            EventQueue.invokeAndWait(() -> {});
            assertNull(overlay.render(g));
            assertEquals(0, img.getRGB(dock.x, dock.y - 1));
            assertEquals(Color.BLUE.getRGB(), img.getRGB(dock.x, dock.y));
            assertEquals(0xFF5B5040, img.getRGB(dock.x - 2, dock.y));
            assertEquals(0xFF211B16, img.getRGB(dock.x, dock.y + dock.height));
            host.configure(false);
            EventQueue.invokeAndWait(() -> {});
            assertNull(overlay.render(g));
            assertEquals(0xFF211B16, img.getRGB(dock.x, dock.y));
            assertEquals(Background.ESPRESSO.color.getRGB(), img.getRGB(dock.x, dock.y + dock.height));
        }
        finally
        {
            g.dispose();
            EventQueue.invokeAndWait(host::close);
        }
    }

    @Test public void paddedDockEdgesMatchAtAllSidesEvenWithNarrowGaps()
    {
        Frame f = Frame.fit(1493, 1107, 0, 0);
        for (int gap : new int[] {1, 2, 3, 4, 5, 6, 18, 53})
        {
            for (Rectangle dock : new Rectangle[] {
                new Rectangle(f.x, f.y - gap - 220, f.width, 220),
                new Rectangle(f.x, f.y + f.height + gap, f.width, 220),
                new Rectangle(f.x - gap - 296, f.y, 296, f.height),
                new Rectangle(f.x + f.width + gap, f.y, 296, f.height)})
            {
                checkLayout(f, gap == 6 ? Background.BLACK : Background.WALNUT, dock, false);
            }
        }
    }

    @Test public void shadowsFadeOutwardAndCastFurtherBelowThanAbove()
    {
        Frame f = Frame.fit(1250, 1024, 0, -92);
        int x = f.x + f.width / 2;
        int y = f.y + f.height;
        for (Background bg : Background.values())
        {
            BufferedImage image = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            try
            {
                SceneClip.paintMargins(g, f, null, FixedPanels.SCENE_HEIGHT, bg.color, null, false);
                int bottom = image.getRGB(x, y + 3) & 255;
                if (bg != Background.BLACK)
                {
                    assertTrue(bottom < (image.getRGB(f.x - 4, f.y + 70) & 255));
                    assertTrue(bottom < (image.getRGB(x, f.y - 4) & 255));
                    assertTrue((image.getRGB(x, f.y - 4) & 255) < bg.color.getBlue());
                }
                for (int d = 3; d <= 32; d++)
                {
                    int shade = image.getRGB(x, y + d) & 255;
                    assertTrue(shade >= bottom && shade <= bg.color.getBlue());
                    bottom = shade;
                    assertEquals(image.getRGB(f.x + 32, y + d), image.getRGB(x, y + d));
                    assertEquals(image.getRGB(f.x - d - 1, f.y), image.getRGB(f.x + f.width + d, f.y));
                }
                assertEquals(bg.color.getBlue(), bottom);
            }
            finally
            {
                g.dispose();
            }
        }
    }

    @Test public void shadowsFollowASeparatedDockAndVanishOnMinimize()
    {
        Frame f = Frame.fit(1394, 1060, 0, -176);
        Rectangle dock = new Rectangle(f.x, f.y + f.height + 18, f.width, 315);
        BufferedImage image = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try
        {
            Color bg = Background.WALNUT.color;
            SceneClip.paintMargins(g, f, null, FixedPanels.SCENE_HEIGHT, bg, dock, false);
            int x = f.x + f.width + 4;
            assertEquals(image.getRGB(x, f.y + 100), image.getRGB(x, dock.y + 100));
            assertNotEquals(bg.getRGB(), image.getRGB(x, dock.y + 100));
            assertNotEquals(bg.getRGB(), image.getRGB(f.x + 60, dock.y - 8));
            assertEquals(0xff141210, image.getRGB(f.x + 60, dock.y - 3));
            SceneClip.paintMargins(g, f, null, FixedPanels.SCENE_HEIGHT, bg, null, false);
            assertEquals(bg.getRGB(), image.getRGB(x, dock.y + 100));
            assertEquals(bg.getRGB(), image.getRGB(dock.x - 1, dock.y + 100));
            assertNotEquals(bg.getRGB(), image.getRGB(x, f.y + 100));
        }
        finally
        {
            g.dispose();
        }
    }

    // Distance to the nearest edge, inclusive of the corner bands.
    private static int distance(Rectangle box, int x, int y)
    {
        return Math.max(0, Math.max(Math.max(box.x - x, x - box.x - box.width + 1),
            Math.max(box.y - y, y - box.y - box.height + 1)));
    }

    // Check the full mask before any panel paints over it, including the join and corner pixels.
    private static void checkLayout(Frame f, Background bg, Rectangle dock, boolean joined)
    {
        BufferedImage img = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try
        {
            if (dock == null)
            {
                MarginOverlay overlay = new MarginOverlay(() -> f);
                overlay.setBackground(bg);
                assertNull(overlay.render(g));
            }
            else
            {
                SceneClip.paintMargins(g, f, null, FixedPanels.SCENE_HEIGHT, bg.color, dock, false);
            }
        }
        finally
        {
            g.dispose();
        }
        Rectangle game = new Rectangle(f.x, f.y, f.width, f.height);
        Rectangle outline = joined ? game.union(dock) : game;
        boolean separate = dock != null && (dock.x > game.getMaxX() || dock.y > game.getMaxY()
            || dock.getMaxX() < game.x || dock.getMaxY() < game.y);
        int[] bands = {bg.color.getRGB(), 0xFF211B16, 0xFF5B5040, 0xFF141210};
        for (int y = 0; y < f.canvasHeight; y++)
        {
            for (int x = 0; x < f.canvasWidth; x++)
            {
                int d = distance(outline, x, y);
                if (separate) d = Math.min(d, distance(dock, x, y));
                int actual = img.getRGB(x, y);
                if (d > 3 && d <= 32)
                {
                    // In the halo only, black shading may darken the solid color.
                    assertEquals(255, actual >>> 24);
                    assertTrue((actual & 255) <= bg.color.getBlue());
                    assertTrue((actual >> 8 & 255) <= bg.color.getGreen());
                    assertTrue((actual >> 16 & 255) <= bg.color.getRed());
                    continue;
                }
                int expected = game.contains(x, y) ? 0 : d < bands.length ? bands[d] : bg.color.getRGB();
                if (expected != actual)
                {
                    assertEquals("Pixel " + x + "," + y + " with dock " + dock, expected, actual);
                }
            }
        }
    }

    @Test public void cameraBarsStayBlackAndWeRespectTheIncomingClipAndPaint()
    {
        Frame f = Frame.fit(1280, 800, -37, 42);
        Client client = mock(Client.class);
        when(client.getViewportXOffset()).thenReturn(f.x + 10);
        when(client.getViewportYOffset()).thenReturn(f.y + 4);
        when(client.getViewportWidth()).thenReturn(500);
        when(client.getViewportHeight()).thenReturn(334);
        BufferedImage img = new BufferedImage(1280, 800, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        Rectangle clip = new Rectangle(12, 12, 1150, 740);
        GradientPaint gradient = new GradientPaint(0, 0, Color.BLUE, 4, 4, Color.WHITE);
        g.setClip(clip);
        g.setColor(Color.RED);
        g.setPaint(gradient);
        MarginOverlay overlay = new MarginOverlay(() -> f, () -> client, () -> false);
        overlay.setBackground(Background.SAND);
        overlay.render(g);
        assertEquals(0, img.getRGB(11, 30));
        assertEquals(Background.SAND.color.getRGB(), img.getRGB(12, 30));
        assertEquals(Color.BLACK.getRGB(), img.getRGB(f.x + 9, f.y + 11));
        assertEquals(0, img.getRGB(f.x + 10, f.y + 11));
        assertEquals(Color.BLACK.getRGB(), img.getRGB(f.x + 510, f.y + 11));
        assertEquals(Color.BLACK.getRGB(), img.getRGB(f.x + 530, f.y + 11));
        assertEquals(clip, g.getClipBounds());
        assertEquals(Color.RED, g.getColor());
        assertSame(gradient, g.getPaint());
        g.dispose();
    }
}

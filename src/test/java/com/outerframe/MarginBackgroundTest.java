package com.outerframe;

import com.outerframe.OuterFrameConfig.Background;
import java.awt.Color;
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
            checkLayout(f, bg);
        }
    }

    @Test public void exactTrimAndSolidMarginsClipAtEveryCanvasEdge()
    {
        for (Frame f : new Frame[] {Frame.fit(1539, 1050, 0, 0), Frame.fit(1170, 840, 1000, -1000),
            Frame.fit(1170, 840, -1000, 1000), Frame.fit(766, 505, 0, 0), Frame.fit(765, 503, 0, 0)})
        {
            checkLayout(f, Background.ESPRESSO);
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
                SceneClip.paintMargins(g, f, null, FixedPanels.SCENE_HEIGHT, bg.color);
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

    // Distance to the nearest edge, inclusive of the corner bands.
    private static int distance(Rectangle box, int x, int y)
    {
        return Math.max(0, Math.max(Math.max(box.x - x, x - box.x - box.width + 1),
            Math.max(box.y - y, y - box.y - box.height + 1)));
    }

    // Check the full mask before any panel paints over it, including the corner pixels.
    private static void checkLayout(Frame f, Background bg)
    {
        BufferedImage img = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try
        {
            MarginOverlay overlay = new MarginOverlay(() -> f);
            overlay.setBackground(bg);
            assertNull(overlay.render(g));
        }
        finally
        {
            g.dispose();
        }
        Rectangle game = new Rectangle(f.x, f.y, f.width, f.height);
        int[] bands = {bg.color.getRGB(), 0xFF211B16, 0xFF5B5040, 0xFF141210};
        for (int y = 0; y < f.canvasHeight; y++)
        {
            for (int x = 0; x < f.canvasWidth; x++)
            {
                int d = distance(game, x, y);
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
                    assertEquals("Pixel " + x + "," + y, expected, actual);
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
        // Check the direct pass, first saved draw and reuse of the saved strips.
        for (int i = 0; i < 3; i++)
        {
            overlay.render(g);
            assertEquals(clip, g.getClipBounds());
            assertEquals(Color.RED, g.getColor());
            assertSame(gradient, g.getPaint());
        }
        assertEquals(0, img.getRGB(11, 30));
        assertEquals(Background.SAND.color.getRGB(), img.getRGB(12, 30));
        assertEquals(Color.BLACK.getRGB(), img.getRGB(f.x + 9, f.y + 11));
        assertEquals(0, img.getRGB(f.x + 10, f.y + 11));
        assertEquals(Color.BLACK.getRGB(), img.getRGB(f.x + 510, f.y + 11));
        assertEquals(Color.BLACK.getRGB(), img.getRGB(f.x + 530, f.y + 11));
        g.dispose();
    }
}

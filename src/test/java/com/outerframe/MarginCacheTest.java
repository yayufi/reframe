package com.outerframe;

import com.outerframe.OuterFrameConfig.Background;
import com.outerframe.OuterFrameConfig.FrameStyle;
import com.outerframe.OuterFrameConfig.PanelBackground;
import com.outerframe.Frame.Mode;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class MarginCacheTest
{
    private static BufferedImage noise(int w, int h, long seed)
    {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int[] pixels = new Random(seed).ints((long) w * h, 0, 0x1000000).toArray();
        image.setRGB(0, 0, w, h, pixels, 0, w);
        return image;
    }

    private static int[] render(MarginOverlay overlay, Frame f, long seed)
    {
        BufferedImage canvas = noise(f.canvasWidth, f.canvasHeight, seed);
        Graphics2D g = canvas.createGraphics();
        try
        {
            overlay.render(g);
        }
        finally
        {
            g.dispose();
        }
        return canvas.getRGB(0, 0, f.canvasWidth, f.canvasHeight, null, 0, f.canvasWidth);
    }

    @Test public void storedFramesMatchFreshPaintingInEveryLayout()
    {
        int compared = 0;
        PanelBackground[] finishes = PanelBackground.values();
        Dimension[] canvases = {new Dimension(1330, 1010), new Dimension(1003, 761)};
        for (Dimension size : canvases) for (FrameStyle style : FrameStyle.values()) for (Mode mode : new Mode[]{Mode.CLASSIC, Mode.FRAMED_MODERN})
            for (int bits = 0; bits < 32; bits++)
        {
            if (style == FrameStyle.OFF) continue;
            int b = bits;
            OuterFrameConfig cfg = mock(OuterFrameConfig.class, CALLS_REAL_METHODS);
            doReturn(style).when(cfg).frameStyle();
            doReturn((b & 1) != 0).when(cfg).leftPanel();
            doReturn((b & 2) != 0).when(cfg).rightPanel();
            doReturn((b & 4) != 0).when(cfg).bottomPanel();
            doReturn((b & 8) != 0).when(cfg).clearViewPanel();
            Mode natural = mode == Mode.CLASSIC ? Mode.NATIVE_CLASSIC : mode;
            Frame f = style == FrameStyle.FIXED_STYLE ? PanelLayout.fitFixed(size, cfg, mode, 20)
                : style == FrameStyle.CLEAR_VIEW ? PanelLayout.fitOutside(size, size, cfg, natural)
                : PanelLayout.fitResizable(size, size, cfg, natural, false);
            assertNotNull(f);
            boolean tall = f.outsideHud && (b & 16) != 0;
            MarginOverlay overlay = new MarginOverlay(() -> f, () -> null, () -> false, () -> tall);
            overlay.setBackground(Background.values()[b % 4]);
            overlay.setPanels(finishes[b % finishes.length]);
            int[] fresh = render(overlay, f, b);
            // The second pass stores the strips, the third only copies them.
            assertArrayEquals(style + " " + mode + " " + b, fresh, render(overlay, f, b));
            assertArrayEquals(style + " " + mode + " " + b, fresh, render(overlay, f, b));
            compared++;
        }
        assertEquals(384, compared);
    }

    @Test public void everyVisibleSettingReplacesTheStoredArtwork()
    {
        Frame first = Frame.fit(1100, 800, 0, 0), moved = Frame.fit(1100, 800, 40, 0);
        Frame[] current = {first};
        MarginOverlay overlay = new MarginOverlay(() -> current[0]);
        for (int i = 0; i < 3; i++) render(overlay, first, 1);
        overlay.setBackground(Background.SAND);
        int[] sand = render(overlay, first, 1);
        assertEquals(Background.SAND.color.getRGB(), sand[0]);
        assertArrayEquals(sand, render(overlay, first, 1));
        current[0] = moved;
        int[] fresh = render(overlay, moved, 1);
        assertFalse(java.util.Arrays.equals(sand, fresh));
        assertArrayEquals(fresh, render(overlay, moved, 1));
    }

    @Test public void onlyArtworkNearTheFrameIsStored()
    {
        MarginCache cache = new MarginCache();
        BufferedImage canvas = new BufferedImage(3840, 2100, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        g.setColor(java.awt.Color.MAGENTA);
        Frame f = Frame.fit(3840, 2100, 0, 0);
        // Paint only into the stored strips, in a color the margin never uses.
        for (int i = 0; i < 2; i++)
        {
            cache.draw(g, f, 334, Background.SAND.color, null, c ->
            {
                if (c == g) return;
                c.setColor(java.awt.Color.CYAN);
                c.fillRect(0, 0, 3840, 2100);
            });
        }
        long stored = java.util.Arrays.stream(canvas.getRGB(0, 0, 3840, 2100, null, 0, 3840))
            .filter(rgb -> rgb == java.awt.Color.CYAN.getRGB()).count();
        int r = FrameShadow.R;
        assertEquals((f.width + 2 * r) * (f.height + 2 * r) - f.width * f.height, stored);
        assertEquals(java.awt.Color.MAGENTA, g.getColor());
        assertEquals(Background.SAND.color.getRGB(), canvas.getRGB(0, 0));
        assertEquals(Background.SAND.color.getRGB(), canvas.getRGB(3839, 2099));
        g.dispose();
    }

    @Test public void savedTopStripReachesBothHeaderEndsOnAWideWindow()
    {
        Frame f = PanelLayout.fit(new Dimension(2560, 1080), new OuterFrameConfig()
        {
            @Override public boolean header() { return true; }
            @Override public boolean leftPanel() { return true; }
            @Override public boolean rightPanel() { return true; }
        });
        Rectangle board = f.panels.outer;
        MarginCache cache = new MarginCache();
        BufferedImage canvas = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        try
        {
            // Populate the cache, erase the canvas and make any redraw fail.
            for (int i = 0; i < 2; i++)
            {
                cache.draw(g, f, 334, Background.SAND.color, null, c ->
                    Header.paint(c, f.panels.header, true, true));
            }
            int[] first = canvas.getRGB(board.x, board.y, board.width, PanelLayout.HEADER_HEIGHT, null, 0, board.width);
            g.setColor(Color.MAGENTA);
            g.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
            cache.draw(g, f, 334, Background.SAND.color, null, c -> fail("Header was repainted"));
            assertArrayEquals(first, canvas.getRGB(board.x, board.y, board.width, PanelLayout.HEADER_HEIGHT, null, 0, board.width));
            assertEquals(0xffc6af82, canvas.getRGB(board.x + 10, board.y + 15));
            assertEquals(0xffc6af82, canvas.getRGB(board.x + board.width - 11, board.y + 15));
            assertEquals(Background.SAND.color.getRGB(), canvas.getRGB(0, 0));
            assertEquals(Color.MAGENTA.getRGB(), canvas.getRGB(f.x, f.y));
        }
        finally
        {
            g.dispose();
        }
    }

    @Test public void changingLayoutsArePaintedDirectlyAndStableOnesOnlyOnce()
    {
        MarginCache cache = new MarginCache();
        int[] painted = {0};
        BufferedImage canvas = new BufferedImage(1100, 800, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        for (int i = 0; i < 5; i++)
        {
            cache.draw(g, Frame.fit(1100, 800, i, 0), 334, Background.SAND.color, null, c -> painted[0]++);
        }
        assertEquals(5, painted[0]);
        Frame f = Frame.fit(1100, 800, 0, 0);
        for (int i = 0; i < 50; i++) cache.draw(g, f, 334, Background.SAND.color, null, c -> painted[0]++);
        // Once directly, then once for each of the four strips.
        assertEquals(10, painted[0]);
        cache.clear();
        cache.draw(g, f, 334, Background.SAND.color, null, c -> painted[0]++);
        assertEquals(11, painted[0]);
        g.dispose();
    }
}

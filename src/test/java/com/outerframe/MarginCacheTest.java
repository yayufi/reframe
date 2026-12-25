package com.outerframe;

import com.outerframe.OuterFrameConfig.Background;
import com.outerframe.OuterFrameConfig.FrameStyle;
import com.outerframe.OuterFrameConfig.PanelBackground;
import com.outerframe.PinnedMapHost.Mode;
import java.awt.Dimension;
import java.awt.EventQueue;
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

    @Test public void storedFramesMatchFreshPaintingInEveryLayout() throws Exception
    {
        int compared = 0;
        Dimension[] canvases = {new Dimension(1330, 1010), new Dimension(1003, 761)};
        for (Dimension size : canvases) for (FrameStyle style : FrameStyle.values()) for (Mode mode : new Mode[]{Mode.CLASSIC, Mode.FRAMED_MODERN})
            for (int bits = 0; bits < 64; bits++)
        {
            int b = bits;
            OuterFrameConfig cfg = mock(OuterFrameConfig.class, CALLS_REAL_METHODS);
            doReturn(style).when(cfg).frameStyle();
            doReturn((b & 1) != 0).when(cfg).topPanel();
            doReturn((b & 2) != 0).when(cfg).leftPanel();
            doReturn((b & 2) != 0).when(cfg).rightPanel();
            doReturn((b & 4) != 0).when(cfg).bottomPanel();
            doReturn((b & 8) != 0).when(cfg).transparentBar();
            doReturn((b & 8) != 0).when(cfg).clearViewPanel();
            doReturn((b & 16) != 0).when(cfg).pinnedMap();
            doReturn(true).when(cfg).showMapPanel();
            doReturn((b & 32) != 0).when(cfg).fillGap();
            doReturn((b & 32) != 0 ? 30 : 0).when(cfg).mapGap();
            Mode natural = mode == Mode.CLASSIC ? Mode.NATIVE_CLASSIC : mode;
            Frame f = style == FrameStyle.FIXED_STYLE ? PanelLayout.fitFixed(size, size, cfg, mode, 20)
                : style == FrameStyle.CLEAR_VIEW ? PanelLayout.fitOutside(size, size, cfg, natural)
                : PanelLayout.fitResizable(size, size, cfg, natural, false);
            if (f == null) continue;
            Rectangle dock = (b & 16) == 0 || f.panels == null ? null
                : f.panels.dock(new Rectangle(f.x, f.y, f.width, f.height), size, new Rectangle(size));
            PinnedMapHost.Window window = mock(PinnedMapHost.Window.class);
            when(window.dockBounds()).thenReturn(dock);
            PinnedMapHost host = new PinnedMapHost(() -> window, true);
            host.layout(f);
            EventQueue.invokeAndWait(() -> {});
            boolean tall = f.outsideHud && (b & 4) != 0;
            MarginOverlay overlay = new MarginOverlay(() -> f, () -> null, () -> false, () -> tall, () -> host);
            overlay.setBackground(Background.values()[b % 4]);
            overlay.setPanels(PanelBackground.values()[b % 5]);
            int[] fresh = render(overlay, f, b);
            // The second pass stores the strips, the third only copies them.
            assertArrayEquals(style + " " + mode + " " + b, fresh, render(overlay, f, b));
            assertArrayEquals(style + " " + mode + " " + b, fresh, render(overlay, f, b));
            compared++;
        }
        assertTrue("Layouts compared: " + compared, compared > 300);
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

    @Test public void changingLayoutsArePaintedDirectlyAndStableOnesOnlyOnce()
    {
        MarginCache cache = new MarginCache();
        int[] painted = {0};
        BufferedImage canvas = new BufferedImage(1100, 800, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        for (int i = 0; i < 5; i++)
        {
            cache.draw(g, Frame.fit(1100, 800, i, 0), 334, Background.SAND.color, null, null, c -> painted[0]++);
        }
        assertEquals(5, painted[0]);
        Frame f = Frame.fit(1100, 800, 0, 0);
        for (int i = 0; i < 50; i++) cache.draw(g, f, 334, Background.SAND.color, null, null, c -> painted[0]++);
        // Once directly, then once for each of the four strips.
        assertEquals(10, painted[0]);
        cache.clear();
        cache.draw(g, f, 334, Background.SAND.color, null, null, c -> painted[0]++);
        assertEquals(11, painted[0]);
        g.dispose();
    }
}

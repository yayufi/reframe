package com.outerframe;

import com.outerframe.Frame.Mode;
import com.outerframe.OuterFrameConfig.FrameStyle;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import org.junit.Test;
import static org.junit.Assert.*;

public class HeaderTest
{
    private static final OuterFrameConfig HEADER = new OuterFrameConfig()
    {
        @Override public boolean header() { return true; }
    };

    @Test public void headerIsOptInAndNeverClipsTheMinimumGame()
    {
        OuterFrameConfig defaults = new OuterFrameConfig() {};
        assertFalse(defaults.header());
        Dimension exact = new Dimension(765, 535);
        assertNull(PanelLayout.fit(exact, defaults).panels);
        for (int height : new int[]{503, 534, 535})
        {
            Dimension size = new Dimension(765, height);
            for (Frame frame : new Frame[]{PanelLayout.fit(size, HEADER),
                PanelLayout.fitModern(size, size, HEADER),
                PanelLayout.fitOutside(size, size, HEADER, Mode.NATIVE_CLASSIC)})
            {
                assertTrue(frame.height >= 503 && frame.height <= height);
                if (height < 535)
                {
                    assertTrue(frame.panels == null || frame.panels.header == null);
                    assertEquals((height - frame.height) / 2, frame.y);
                }
                else
                {
                    assertEquals(new Rectangle(0, 0, 765, 32), frame.panels.header);
                    assertEquals(32, frame.y);
                    assertEquals(503, frame.height);
                    assertTrue(frame.outside(382, 31));
                    assertFalse(frame.outside(382, 32));
                }
            }
        }
    }

    @Test public void panelGroupStaysCenteredWithOffsetsAcrossAllSixLayouts()
    {
        Dimension size = new Dimension(1650, 990);
        for (FrameStyle style : FrameStyle.values()) for (boolean modern : new boolean[]{false, true})
        {
            if (style == FrameStyle.OFF) continue;
            OuterFrameConfig cfg = new OuterFrameConfig()
            {
                @Override public FrameStyle frameStyle() { return style; }
                @Override public boolean header() { return true; }
                @Override public boolean leftPanel() { return true; }
                @Override public boolean rightPanel() { return true; }
                @Override public boolean bottomPanel() { return true; }
                @Override public int dx() { return 27; }
                @Override public int dy() { return -31; }
            };
            Mode mode = modern ? Mode.FRAMED_MODERN : Mode.NATIVE_CLASSIC;
            Frame f = style == FrameStyle.FIXED_STYLE
                ? PanelLayout.fitFixed(size, cfg, modern ? mode : Mode.CLASSIC, 20)
                : PanelLayout.fitResizable(size, size, cfg, mode, style == FrameStyle.CLEAR_VIEW);
            PanelLayout p = f.panels;
            int width = f.width + 420, height = f.height + 32 + 110;
            int x = (size.width - width) / 2 + 27, y = (size.height - height) / 2 - 31;
            assertEquals(new Rectangle(x, y, width, height), p.outer);
            assertEquals(new Rectangle(x, y, 210, height), p.left);
            assertEquals(new Rectangle(x + width - 210, y, 210, height), p.right);
            assertEquals(new Rectangle(x + 210, y, f.width, 32), p.header);
            assertEquals(y + 32, f.y);
            assertEquals(new Rectangle(f.x, f.y + f.height, f.width, 110), p.bottom);
        }
    }

    @Test public void fixedStyleFitsTheWholeStripBeforeStretching()
    {
        for (int modern : new int[]{0, 785})
        {
            int height = modern == 0 ? 503 : 527;
            assertEquals(200, ScalePlan.fit(200, 1800, height * 2, modern, false));
            int exact = 2 * (height + 32);
            assertEquals(200, ScalePlan.fit(200, 1800, exact, modern, true));
            assertEquals(199, ScalePlan.fit(200, 1800, exact - 1, modern, true));
        }
    }

    @Test public void rivetsSpanTheEnabledPanelsAndCachedPaintStopsAboveTheGame()
    {
        for (int mask = 0; mask < 4; mask++)
        {
            int selected = mask;
            Frame f = PanelLayout.fit(new Dimension(1265, 615), new OuterFrameConfig()
            {
                @Override public boolean header() { return true; }
                @Override public boolean leftPanel() { return (selected & 1) != 0; }
                @Override public boolean rightPanel() { return (selected & 2) != 0; }
            });
            Rectangle board = f.panels.outer;
            MarginOverlay overlay = new MarginOverlay(() -> f);
            int[] original = null;
            for (int pass = 0; pass < 3; pass++)
            {
                BufferedImage image = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = image.createGraphics();
                try { assertNull(overlay.render(g)); }
                finally { g.dispose(); }
                int[] strip = image.getRGB(board.x, board.y, board.width, 32, null, 0, board.width);
                if (original == null) original = strip;
                else assertArrayEquals(original, strip);
                // The two bronze pins are at the outer ends, including over either side panel.
                int last = board.x + board.width - 1;
                assertEquals(0xffc6af82, image.getRGB(board.x + 10, board.y + (f.panels.left == null ? 13 : 15)));
                assertEquals(0xffc6af82, image.getRGB(last - 10, board.y + (f.panels.right == null ? 13 : 15)));
                assertNotEquals(OuterFrameConfig.Background.ESPRESSO.color.getRGB(), image.getRGB(f.x + 380, f.y - 16));
                for (int x = f.x; x < f.x + f.width; x++) assertEquals(0xff000000, image.getRGB(x, f.y));
            }
        }
    }
}

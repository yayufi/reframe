package com.outerframe;

import com.outerframe.Frame.Mode;
import java.awt.Dimension;
import java.awt.Rectangle;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSizeLayoutTest
{
    private static final Mode[] MODES = {Mode.NATIVE_CLASSIC, Mode.FRAMED_MODERN};
    private Dimension requested = new Dimension(1100, 700);
    private boolean locked, panels, header;
    private final OuterFrameConfig config = new OuterFrameConfig()
    {
        @Override public Dimension gameSize() { return requested; }
        @Override public boolean keepClassicRatio() { return locked; }
        @Override public boolean leftPanel() { return panels; }
        @Override public boolean rightPanel() { return panels; }
        @Override public boolean bottomPanel() { return panels; }
        @Override public boolean header() { return header; }
    };

    private Frame fit(int w, int h, Mode mode, boolean clear)
    {
        Dimension size = new Dimension(w, h);
        return PanelLayout.fitResizable(size, size, config, mode, clear);
    }

    private static Rectangle game(Frame f)
    {
        return new Rectangle(f.x, f.y, f.width, f.height);
    }

    @Test public void portraitNativeReservesSpaceAboveAndBelow()
    {
        requested = new Dimension(997, 900);
        for (Mode mode : MODES)
        {
            assertEquals(new Rectangle(0, 230, 997, 900), game(fit(997, 1360, mode, false)));
            assertEquals(new Rectangle(0, 50, 997, 900), game(fit(997, 1000, mode, false)));
            assertEquals(new Rectangle(0, 0, 997, 700), game(fit(997, 700, mode, false)));
        }
    }

    @Test public void shrinkingEitherAxisLeavesTheOtherAloneAndRestoresBoth()
    {
        for (Mode mode : MODES)
        for (boolean clear : new boolean[]{false, true})
        {
            int side = !clear ? 0 : mode == Mode.FRAMED_MODERN ? 265 : 252;
            int chat = clear ? 168 : 0;
            Dimension target = new Dimension(1100 + side, 700 + chat);
            Frame large = fit(1600, 1000, mode, clear);
            assertEquals(target, game(large).getSize());
            assertEquals(new Dimension(900, target.height), game(fit(900, 1000, mode, clear)).getSize());
            assertEquals(new Dimension(target.width, 650), game(fit(1600, 650, mode, clear)).getSize());
            Frame small = fit(900, 650, mode, clear);
            assertTrue(small.fillsCanvas());
            assertEquals(900 - side, small.sceneWidth);
            if (clear) assertEquals(482, small.sceneHeight(false));
            assertEquals(game(large), game(fit(1600, 1000, mode, clear)));
            assertEquals(new Dimension(1100, 700), requested);
        }
    }

    @Test public void requestedSizeWinsWhenAnExtraPanelCouldShrinkTheGame()
    {
        panels = header = true;
        for (Mode mode : MODES)
        for (boolean clear : new boolean[]{false, true})
        {
            int w = 1100 + (clear ? Frame.sideWidth(mode) : 0);
            int h = 700 + (clear ? Frame.CHAT : 0);
            for (int width : new int[]{1184, 1185, w + 209, w + 210, w + 419, w + 420})
            {
                Frame f = fit(width, h + 141, mode, clear);
                assertEquals(Math.min(width, w), f.width);
                assertEquals(h, f.height);
                assertNotNull(f.panels.header);
                assertEquals(width >= w + 210, f.panels.right != null);
                assertEquals(width >= w + 420, f.panels.left != null);
                assertNull(f.panels.bottom);
            }
            Frame full = fit(w + 420, h + 142, mode, clear);
            assertEquals(new Rectangle(210, 32, w, h), game(full));
            assertEquals(new Rectangle(210, h + 32, w, 110), full.panels.bottom);
        }
    }

    @Test public void stretchedSizeUsesDisplayPixelsButLeavesTheHudInLogicalPixels()
    {
        Dimension canvas = new Dimension(1536, 864), view = new Dimension(1920, 1080);
        for (Mode mode : MODES)
        {
            Frame f = PanelLayout.fitOutside(canvas, view, config, mode);
            assertEquals(880, f.sceneWidth);
            assertEquals(560, f.sceneHeight(false));
            assertEquals(880 + Frame.sideWidth(mode), f.width);
            assertEquals(560 + Frame.CHAT, f.height);
            Frame minimum = PanelLayout.fitResizable(new Dimension(1280, 720), view, config, mode, false);
            assertEquals(new Dimension(765, 503), game(minimum).getSize());
        }
    }

    @Test public void unlockedPreservesMigratedSizesAndLockUsesTheWidth()
    {
        for (Mode mode : MODES)
        {
            locked = false;
            for (int p = 100; p <= 400; p++)
            {
                double scale = p / 100.0;
                requested = new Dimension((int) Math.round(765 * scale), (int) Math.round(503 * scale));
                assertEquals(requested, game(fit(3840, 2160, mode, false)).getSize());
            }
            locked = true;
            requested = new Dimension(956, 629);
            assertEquals(new Dimension(900, 592), game(fit(900, 650, mode, false)).getSize());
            assertEquals(requested, game(fit(1280, 800, mode, false)).getSize());
            requested = new Dimension(1003, 659);
            assertTrue(fit(1003, 659, mode, false).fillsCanvas());
            Frame small = fit(997, 1360, mode, true);
            assertEquals(997 - Frame.sideWidth(mode), small.sceneWidth);
            assertEquals(small.sceneWidth * 503.0 / 765, small.sceneHeight(false), 0.5);
        }
    }

    @Test public void lockedGameDependsOnlyOnWidthEvenAtPresetRoundingBoundaries()
    {
        locked = true;
        for (Mode mode : MODES)
        for (boolean clear : new boolean[]{false, true})
        for (int entered : new int[]{503, 553, 554, 900, 16384})
        {
            // The old 110% preset was 842 x 553. A width of 842 rounds to 554.
            requested = new Dimension(842, entered);
            Frame f = fit(1920, 1080, mode, clear);
            assertEquals(842, f.sceneWidth);
            assertEquals(554, clear ? f.sceneHeight(false) : f.height);
            assertEquals(entered, requested.height);
        }
    }
}

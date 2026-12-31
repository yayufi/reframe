package com.outerframe;

import com.outerframe.PinnedMapHost.Mode;
import java.awt.Dimension;
import java.awt.Rectangle;
import org.junit.Test;
import static org.junit.Assert.*;

public class FrameFitTest
{
    private static final Mode[] MODES = {Mode.NATIVE_CLASSIC, Mode.MODERN};
    private Dimension requested = new Dimension(1100, 700);
    private boolean locked, clear, compact;
    private final OuterFrameConfig config = new OuterFrameConfig()
    {
        @Override public FrameStyle frameStyle() { return clear ? FrameStyle.CLEAR_VIEW : FrameStyle.NATIVE; }
        @Override public Dimension gameSize() { return requested; }
        @Override public boolean keepClassicRatio() { return locked; }
        @Override public boolean compactMargins() { return compact; }
    };

    static Dimension size(int percent)
    {
        return new Dimension((int) Math.round(765 * percent / 100.0), (int) Math.round(503 * percent / 100.0));
    }

    static Frame fitResizable(Dimension canvas, Dimension view, OuterFrameConfig config, Mode mode)
    {
        return FrameFit.fit(canvas, view, config, mode == Mode.MODERN);
    }

    static Frame fitModern(Dimension canvas, Dimension view, OuterFrameConfig config)
    {
        return fitResizable(canvas, view, config, Mode.MODERN);
    }

    private Frame fit(int w, int h, Mode mode)
    {
        Dimension size = new Dimension(w, h);
        return fitResizable(size, size, config, mode);
    }

    private static Rectangle game(Frame f)
    {
        return new Rectangle(f.x, f.y, f.width, f.height);
    }

    @Test public void clearViewUsesTheSameFrameAsNativeAndTakesTheControlsFromIt()
    {
        for (Mode mode : MODES)
        for (boolean ratio : new boolean[]{false, true})
        for (boolean tight : new boolean[]{false, true})
        for (Dimension size : new Dimension[]{new Dimension(1, 1), size(100), size(125), new Dimension(1024, 673)})
        for (double stretch : new double[]{1, 1.25, 1.5})
        {
            locked = ratio;
            compact = tight;
            requested = size;
            int side = tight ? 207 : mode == Mode.MODERN ? 217 : 244, below = tight ? 136 : 168;
            for (int w = 765; w < 2000; w += 37)
            for (int h = 503; h < 1200; h += 29)
            {
                Dimension canvas = new Dimension(w, h), view = new Dimension((int) (w * stretch), (int) (h * stretch));
                clear = false;
                Frame whole = fitResizable(canvas, view, config, mode);
                clear = true;
                Frame f = fitResizable(canvas, view, config, mode);
                assertEquals(game(whole), game(f));
                assertTrue(new Rectangle(w, h).contains(game(f)));
                assertTrue(f.width >= 765 && f.height >= 503);
                assertEquals(f.width - side, f.sceneWidth);
                assertEquals(f.height - below, f.sceneHeight);
                // The bank and other fixed windows need 512 x 334 clear of the controls.
                assertTrue(f.width - 252 >= 512 && f.height - 168 >= 334);
            }
        }
    }

    @Test public void compactMarginsOnlyChangeClearView()
    {
        for (Mode mode : MODES)
        {
            compact = false;
            Frame before = fit(1600, 1000, mode);
            compact = true;
            Frame after = fit(1600, 1000, mode);
            assertEquals(game(before), game(after));
            assertEquals(after.width, after.sceneWidth);
            assertEquals(after.height, after.sceneHeight);
        }
    }

    @Test public void portraitNativeReservesSpaceAboveAndBelow()
    {
        requested = new Dimension(997, 900);
        for (Mode mode : MODES)
        {
            assertEquals(new Rectangle(0, 230, 997, 900), game(fit(997, 1360, mode)));
            assertEquals(new Rectangle(0, 50, 997, 900), game(fit(997, 1000, mode)));
            assertEquals(new Rectangle(0, 0, 997, 700), game(fit(997, 700, mode)));
        }
    }

    @Test public void shrinkingEitherAxisLeavesTheOtherAloneAndRestoresBoth()
    {
        for (Mode mode : MODES)
        {
            Dimension target = new Dimension(1100, 700);
            Frame large = fit(1600, 1000, mode);
            assertEquals(target, game(large).getSize());
            assertEquals(new Dimension(900, target.height), game(fit(900, 1000, mode)).getSize());
            assertEquals(new Dimension(target.width, 650), game(fit(1600, 650, mode)).getSize());
            Frame small = fit(900, 650, mode);
            assertTrue(small.fillsCanvas());
            assertEquals(900, small.width);
            assertEquals(game(large), game(fit(1600, 1000, mode)));
            assertEquals(new Dimension(1100, 700), requested);
        }
    }

    @Test public void stretchedSizeUsesDisplayPixelsButLeavesTheHudInLogicalPixels()
    {
        Dimension canvas = new Dimension(1536, 864), view = new Dimension(1920, 1080);
        for (Mode mode : MODES)
        {
            Frame f = fitResizable(canvas, view, config, mode);
            assertEquals(880, f.width);
            assertEquals(new Dimension(880, 560), game(f).getSize());
            Frame minimum = fitResizable(new Dimension(1280, 720), view, config, mode);
            assertEquals(new Dimension(765, 503), game(minimum).getSize());
        }
    }

    @Test public void unlockedKeepsTheEnteredSizeAndLockUsesTheWidth()
    {
        for (Mode mode : MODES)
        {
            locked = false;
            for (int p = 100; p <= 400; p++)
            {
                double scale = p / 100.0;
                requested = new Dimension((int) Math.round(765 * scale), (int) Math.round(503 * scale));
                assertEquals(requested, game(fit(3840, 2160, mode)).getSize());
            }
            locked = true;
            requested = new Dimension(956, 629);
            assertEquals(new Dimension(900, 592), game(fit(900, 650, mode)).getSize());
            assertEquals(requested, game(fit(1280, 800, mode)).getSize());
            requested = new Dimension(1003, 659);
            assertTrue(fit(1003, 659, mode).fillsCanvas());
        }
    }

    @Test public void lockedGameDependsOnlyOnWidthEvenAtPresetRoundingBoundaries()
    {
        locked = true;
        for (Mode mode : MODES)
        for (int entered : new int[]{503, 553, 554, 900, 16384})
        {
            // The old 110% preset was 842 x 553. A width of 842 rounds to 554.
            requested = new Dimension(842, entered);
            Frame f = fit(1920, 1080, mode);
            assertEquals(842, f.width);
            assertEquals(554, f.height);
            assertEquals(entered, requested.height);
        }
    }
}

package com.outerframe;

import com.outerframe.Frame.Mode;
import java.awt.Dimension;
import java.awt.Rectangle;
import org.junit.Test;
import static org.junit.Assert.*;

public class FrameFitTest
{
    private static final Mode[] MODES = {Mode.NATIVE_CLASSIC, Mode.MODERN};
    private Dimension requested = new Dimension(1100, 700);
    private OuterFrameConfig.Preset quick = OuterFrameConfig.Preset.CUSTOM;
    private OuterFrameConfig.FrameStyle style = OuterFrameConfig.FrameStyle.NATIVE;
    private final OuterFrameConfig config = new OuterFrameConfig()
    {
        @Override public FrameStyle frameStyle() { return style; }
        @Override public Dimension customSize() { return requested; }
        @Override public Preset preset() { return quick; }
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

    @Test public void clearAndFullViewUseTheSameFrameAsNativeAndTakeTheControlsFromIt()
    {
        for (Mode mode : MODES)
        for (OuterFrameConfig.Preset choice : OuterFrameConfig.Preset.values())
        for (Dimension size : new Dimension[]{new Dimension(1, 1), size(100), size(125), new Dimension(1024, 673)})
        for (double stretch : new double[]{1, 1.25, 1.5})
        {
            quick = choice;
            requested = size;
            for (int w = 765; w < 2000; w += 37)
            for (int h = 503; h < 1200; h += 29)
            {
                Dimension canvas = new Dimension(w, h), view = new Dimension((int) (w * stretch), (int) (h * stretch));
                style = OuterFrameConfig.FrameStyle.NATIVE;
                Frame whole = fitResizable(canvas, view, config, mode);
                style = OuterFrameConfig.FrameStyle.FULL_VIEW;
                Frame full = fitResizable(canvas, view, config, mode);
                assertEquals(game(whole), game(full));
                assertEquals(whole.width - 254, full.sceneWidth);
                assertEquals(whole.height - 184, full.sceneHeight);
                style = OuterFrameConfig.FrameStyle.CLEAR_VIEW;
                Frame f = fitResizable(canvas, view, config, mode);
                assertEquals(game(whole), game(f));
                assertTrue(new Rectangle(w, h).contains(game(f)));
                assertTrue(f.width >= 765 && f.height >= 503);
                assertEquals(f.width - 160, f.sceneWidth);
                assertEquals(f.height - 112, f.sceneHeight);
                // The bank and other fixed windows need 512 x 334 clear of the controls.
                assertTrue(f.width - 252 >= 512 && f.height - 168 >= 334);
            }
        }
    }

    @Test public void clearViewGoesAsSmallAsNative()
    {
        style = OuterFrameConfig.FrameStyle.CLEAR_VIEW;
        requested = new Dimension(765, 503);
        for (Mode mode : MODES) assertEquals(new Dimension(765, 503), game(fit(1920, 1080, mode)).getSize());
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

    @Test public void customKeepsTheEnteredSizeAndPercentagesKeepTheClassicShape()
    {
        for (Mode mode : MODES)
        {
            quick = OuterFrameConfig.Preset.CUSTOM;
            for (int p = 100; p <= 400; p++)
            {
                double scale = p / 100.0;
                requested = new Dimension((int) Math.round(765 * scale), (int) Math.round(503 * scale));
                assertEquals(requested, game(fit(3840, 2160, mode)).getSize());
            }
            quick = OuterFrameConfig.Preset.ROOMY;
            requested = new Dimension(1400, 1400);
            assertEquals(new Dimension(900, 592), game(fit(900, 650, mode)).getSize());
            assertEquals(new Dimension(913, 600), game(fit(1280, 600, mode)).getSize());
            assertEquals(new Dimension(956, 629), game(fit(1280, 800, mode)).getSize());
            assertTrue(fit(956, 629, mode).fillsCanvas());
        }
    }

    @Test public void hoverTextListsTheSizeOfEveryPercentageInEveryStyle() throws Exception
    {
        String[] lines = OuterFrameConfig.class.getMethod("preset")
            .getAnnotation(net.runelite.client.config.ConfigItem.class).description().split("<br>");
        OuterFrameConfig.Preset[] choices = OuterFrameConfig.Preset.values();
        assertEquals(choices.length, lines.length);
        assertEquals("Sizes in classic ratio.", lines[0]);
        requested = new Dimension(1000, 1000);
        for (int n = 1; n < choices.length; n++)
        {
            quick = choices[n]; // Custom comes first and has no line.
            for (Mode mode : MODES)
            for (OuterFrameConfig.FrameStyle view : OuterFrameConfig.FrameStyle.values())
            {
                if (view == OuterFrameConfig.FrameStyle.FIXED_STYLE && mode == Mode.NATIVE_CLASSIC) continue;
                style = view;
                Dimension size = game(fit(3840, 2160, mode)).getSize();
                assertEquals(quick + ": " + size.width + " × " + size.height, lines[n]);
                // The smallest window with room for it.
                assertEquals(size, game(fit(size.width, size.height, mode)).getSize());
            }
            // RuneLite stretches Fixed-style and rounds its canvas to whole pixels, so allow for two.
            Dimension size = size(quick.percent);
            double factor = 1 + (ScalePlan.request(config) - 100) / 100.0;
            for (int w = size.width + 2; w < 3840; w += 31)
            for (int h = size.height + 2; h < 2160; h += 29)
            {
                int cw = (int) (w / factor), ch = (int) (h / factor);
                double shape = (double) cw / ch;
                int wide = Math.min(w, (int) (h * shape)), high = wide == w ? (int) (w / shape) : h;
                assertEquals(size.width, 765.0 * wide / cw, 2);
                assertEquals(size.height, 503.0 * high / ch, 2);
            }
        }
    }
}

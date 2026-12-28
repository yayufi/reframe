package com.outerframe;

import com.outerframe.atlas.MapPlacement;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Rectangle;
import java.util.concurrent.atomic.AtomicBoolean;
import net.runelite.api.Client;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.stretchedmode.StretchedModeConfig;
import net.runelite.client.plugins.stretchedmode.TranslateMouseListener;
import net.runelite.client.plugins.stretchedmode.TranslateMouseWheelListener;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ScaleTest
{
    @Test
    public void autoPreservesRoomAtCenter()
    {
        assertEquals(150, ScalePlan.fit(0, 1647, 1008));
        assertEquals(175, ScalePlan.fit(0, 1920, 1080));
        assertEquals(200, ScalePlan.fit(0, 2560, 1440));
        assertEquals(300, ScalePlan.fit(0, 3840, 2160));
        assertEquals(100, ScalePlan.fit(0, 1010, 590));
        assertEquals(118, ScalePlan.fit(118, 1647, 1008));
        assertEquals(200, ScalePlan.fit(300, 1647, 1008));
    }

    @Test
    public void autoReservesAnActualMapMarginOnlyWhenEnabled()
    {
        assertEquals(150, ScalePlan.fit(0, 1642, 1008, false));
        assertEquals(125, ScalePlan.fit(0, 1642, 1008, true));
        assertEquals(150, ScalePlan.fit(150, 1642, 1008, true));
        assertEquals(110, ScalePlan.fit(110, 1642, 1008, true));
        assertEquals(100, ScalePlan.fit(0, 765, 503, true));
        assertEquals(175, ScalePlan.fit(0, 2560, 1440, true));
        assertEquals(118, ScalePlan.fit(0, 1366, 720, false));
        assertEquals(100, ScalePlan.fit(0, 1366, 720, true));
    }

    @Test
    public void autoReservesSpaceOnThePreferredAxis()
    {
        for (OuterFrameConfig.Snap edge : OuterFrameConfig.Snap.values())
        {
            assertEquals(118, ScalePlan.fit(0, 1366, 720, false, edge));
            assertEquals(125, ScalePlan.fit(125, 1366, 720, true, edge));
            assertEquals(100, ScalePlan.fit(0, 765, 503, true, edge));
        }
        assertEquals(118, ScalePlan.fit(0, 1366, 720, true, OuterFrameConfig.Snap.LEFT));
        assertEquals(118, ScalePlan.fit(0, 1366, 720, true, OuterFrameConfig.Snap.RIGHT));
        assertEquals(100, ScalePlan.fit(0, 1366, 720, true, OuterFrameConfig.Snap.TOP));
        assertEquals(100, ScalePlan.fit(0, 1366, 720, true, OuterFrameConfig.Snap.BOTTOM));
    }

    @Test
    public void spacingAffectsOnlyAutoScaleWithPinnedMapEnabled()
    {
        OuterFrameConfig.Snap right = OuterFrameConfig.Snap.RIGHT;
        assertEquals(118, ScalePlan.fit(0, 1366, 720, true, right, 40));
        assertEquals(110, ScalePlan.fit(0, 1366, 720, true, right, 160));
        assertEquals(118, ScalePlan.fit(0, 1366, 720, false, right, 160));
        assertEquals(118, ScalePlan.fit(118, 1366, 720, true, right, 160));
        assertEquals(118, ScalePlan.fit(0, 1642, 1008, true, OuterFrameConfig.Snap.TOP, 40));
        assertEquals(110, ScalePlan.fit(0, 1642, 1008, true, OuterFrameConfig.Snap.TOP, 72));
    }

    @Test
    public void autoMakesRoomForTallHorizontalMapsWithoutShrinkingManualOrUnpinnedLayouts()
    {
        for (OuterFrameConfig.Snap edge : new OuterFrameConfig.Snap[]{OuterFrameConfig.Snap.TOP, OuterFrameConfig.Snap.BOTTOM})
        {
            // Canvas width and height, then Auto percentages with and without a pinned map.
            for (int[] sample : new int[][]{{1647, 1008, 125, 150}, {2560, 1440, 175, 200}, {3840, 2160, 250, 300}})
            {
                int w = sample[0], h = sample[1], gap = 15;
                int auto = ScalePlan.fit(0, w, h, true, edge, gap);
                assertEquals(sample[2], auto);
                assertEquals(sample[3], ScalePlan.fit(0, w, h, false, edge, gap));
                assertEquals(sample[3], ScalePlan.fit(sample[3], w, h, true, edge, gap));

                // Check the actual margin after aligning and rounding both game edges.
                double factor = auto / 100.0;
                Dimension logical = new Dimension((int) (w / factor), (int) (h / factor));
                Frame frame = Frame.fit(logical.width, logical.height, 0, 0);
                assertNotNull(frame);
                Rectangle game = new Rectangle(frame.x, frame.y, frame.width, frame.height);
                MapPlacement.alignGame(game, logical, new Dimension(w, h), edge, gap);
                int top = (int) Math.round((double) game.y * h / logical.height);
                int bottom = (int) Math.round(game.getMaxY() * h / logical.height);
                int margin = edge == OuterFrameConfig.Snap.TOP ? top : h - bottom;
                assertTrue(edge + " margin at " + w + "x" + h, margin - gap >= 0.30 * h);
            }
        }
    }

    @Test
    public void ultrawideAutoScaleLeavesRoomForThePanel()
    {
        for (int[] monitor : new int[][]{{2560, 1080}, {3440, 1440}, {3840, 1600}, {5120, 1440}, {5120, 2160}})
        {
            // Model available AWT space, including an allowance for the open RuneLite sidebar.
            for (double dpi : new double[]{1.0, 1.25, 1.5})
            {
                int h = (int) (monitor[1] / dpi) - 32;
                for (int sidebar : new int[]{0, 275})
                {
                    int w = (int) (monitor[0] / dpi) - sidebar;
                    for (OuterFrameConfig.Snap edge : OuterFrameConfig.Snap.values())
                    {
                        int percent = ScalePlan.fit(0, w, h, true, edge, MapPlacement.DEFAULT_GAP);
                        double scale = 1.0 + (percent - 100) / 100.0;
                        Dimension logical = new Dimension((int) (w / scale), (int) (h / scale));
                        Frame frame = Frame.fit(logical.width, logical.height, 0, 0);
                        assertNotNull(frame);
                        Rectangle game = new Rectangle(frame.x, frame.y, frame.width, frame.height);
                        MapPlacement.alignGame(game, logical, new Dimension(w, h), edge);
                        assertTrue(new Rectangle(logical).contains(game));
                        assertEquals(new Dimension(765, 503), game.getSize());
                        boolean side = edge == OuterFrameConfig.Snap.LEFT || edge == OuterFrameConfig.Snap.RIGHT;
                        double axis = side ? (double) w / logical.width : (double) h / logical.height;
                        int near = (int) Math.round((side ? game.x : game.y) * axis);
                        int far = (side ? w : h) - (int) Math.round((side ? game.getMaxX() : game.getMaxY()) * axis);
                        int available = edge == OuterFrameConfig.Snap.LEFT || edge == OuterFrameConfig.Snap.TOP
                            ? near : far;
                        if (!side && h < 503 + 200)
                        {
                            // At 150% DPI the 1080px display offers too little vertical space
                            // even at native scale. Verify the side fallback has room instead.
                            assertEquals(100, percent);
                            assertTrue(Math.max(game.x, w - game.x - game.width) >= 320 + MapPlacement.DEFAULT_GAP);
                        }
                        else
                        {
                            assertTrue(w + "x" + h + " " + edge, available >= (side ? 320 : 200));
                        }
                    }
                }
            }
        }
    }

    @Test
    public void lockedGameAreaAcrossPresetScaleAndRounding()
    {
        for (int w : new int[]{765, 900, 1366, 1647, 1920, 3440, 3840})
        {
            for (int h : new int[]{503, 592, 768, 1008, 1080, 1440, 2160})
            {
                for (int n = 99; n <= 400; n++)
                {
                    int total = ScalePlan.fit(n == 99 ? 0 : n, w, h);
                    double factor = 1.0 + (total - 100) / 100.0;
                    Frame f = Frame.fit((int)(w / factor), (int)(h / factor), 0, 0);
                    assertNotNull(f);
                    assertEquals(765, f.width);
                    assertEquals(503, f.height);
                    if (n == 99 && total > 100)
                    {
                        assertTrue(f.x >= 160 && f.y >= 48);
                    }
                }
            }
        }
    }

    @Test
    public void modernFrameFitsAtEveryScale()
    {
        OuterFrameConfig config = new OuterFrameConfig()
        {
            @Override public FrameStyle frameStyle() { return FrameStyle.FIXED_STYLE; }
        };
        for (int w : new int[]{765, 900, 1366, 1647, 1920, 3440, 3840})
        {
            for (int h : new int[]{503, 509, 514, 515, 592, 611, 768, 1008, 1024, 1080, 1440, 2160})
            {
                for (int n = 99; n <= 400; n++)
                {
                    int requested = n == 99 ? 0 : n;
                    int total = ScalePlan.fit(requested, w, h, false, OuterFrameConfig.Snap.BOTTOM, 0,
                        FrameFit.MODERN_HEIGHT);
                    assertTrue(total <= ScalePlan.fit(requested, w, h));
                    double factor = 1.0 + (total - 100) / 100.0;
                    Dimension logical = new Dimension((int)(w / factor), (int)(h / factor));
                    Frame f = FrameFit.fit(logical, new Dimension(w, h), config, true);
                    assertNotNull(f);
                    assertEquals(765, f.width);
                    // Only a window that is too short at 100% gets a shorter frame.
                    assertEquals(Math.min(h, 515), f.height);
                    if (n == 99 && total > 100)
                    {
                        assertTrue(f.x >= 160 && f.y >= 48);
                    }
                }
            }
        }
    }

    private final Client client = mock(Client.class);
    private final MouseManager mouse = mock(MouseManager.class);
    private final StretchedModeConfig core = new StretchedModeConfig()
    {
        @Override public int scalingFactor() { return 39; }
        @Override public boolean integerScaling() { return true; }
    };
    private final AtomicBoolean stretched = new AtomicBoolean();
    private final NativeScale controller = new NativeScale(client, mouse, core);

    private void setup()
    {
        when(client.isStretchedEnabled()).thenAnswer(i -> stretched.get());
        doAnswer(i -> { stretched.set(i.getArgument(0)); return null; })
            .when(client).setStretchedEnabled(anyBoolean());
    }

    private void apply(int percent) throws Exception
    {
        controller.request(percent);
        EventQueue.invokeAndWait(() -> {});
    }

    @Test
    public void standaloneScalingAndShutdown() throws Exception
    {
        setup();
        apply(100);
        verifyNoInteractions(mouse);
        apply(118);
        apply(118);
        apply(200);
        verify(client).setScalingFactor(18);
        verify(client).setScalingFactor(100);
        verify(mouse).registerMouseListener(eq(0), any(TranslateMouseListener.class));
        verify(mouse).registerMouseWheelListener(eq(0), any(TranslateMouseWheelListener.class));
        assertTrue(stretched.get());
        EventQueue.invokeAndWait(controller::close);
        verify(mouse).unregisterMouseListener(any(TranslateMouseListener.class));
        verify(mouse).unregisterMouseWheelListener(any(TranslateMouseWheelListener.class));
        assertFalse(stretched.get());
        apply(250);
        verify(client, never()).setScalingFactor(150);
    }

    @Test
    public void existingStretchedModeOwnsInputAndRecoversSettings() throws Exception
    {
        setup();
        stretched.set(true);
        apply(150);
        apply(100);
        apply(0);
        verifyNoInteractions(mouse);
        verify(client).setScalingFactor(50);
        verify(client).setScalingFactor(0);
        verify(client).setScalingFactor(39);
        verify(client).setStretchedIntegerScaling(true);
        verify(client).setStretchedKeepAspectRatio(false);
        assertTrue(stretched.get());
    }

    @Test
    public void corePluginSwitchTakesOverAndHandsBackTranslators() throws Exception
    {
        setup();
        apply(125);
        EventQueue.invokeAndWait(controller::coreToggled);
        verify(mouse).unregisterMouseListener(any(TranslateMouseListener.class));
        stretched.set(false);
        EventQueue.invokeAndWait(controller::coreToggled);
        verify(mouse, times(2)).registerMouseListener(eq(0), any(TranslateMouseListener.class));
        apply(0);
        verify(mouse, times(2)).unregisterMouseListener(any(TranslateMouseListener.class));
        assertFalse(stretched.get());
    }
}

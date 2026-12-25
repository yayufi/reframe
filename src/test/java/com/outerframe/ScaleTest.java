package com.outerframe;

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
    public void manualSizeOnlyShrinksWhenTheFrameWouldNotFit()
    {
        assertEquals(118, ScalePlan.fit(118, 1647, 1008));
        assertEquals(200, ScalePlan.fit(300, 1647, 1008));
        assertEquals(100, ScalePlan.fit(125, 765, 503));
        assertEquals(125, ScalePlan.fit(125, 1366, 720));
    }

    @Test
    public void everyActivePresetHasAnExplicitSize()
    {
        for (OuterFrameConfig.Preset p : OuterFrameConfig.Preset.values())
        {
            OuterFrameConfig choice = new OuterFrameConfig()
            {
                @Override public Preset preset() { return p; }
                @Override public int percent() { return 137; }
            };
            int size = ScalePlan.request(choice);
            if (p == OuterFrameConfig.Preset.OFF) assertTrue(size < 0);
            else
            {
                assertTrue(size >= 100 && size <= 400);
                if (p == OuterFrameConfig.Preset.CUSTOM) assertEquals(137, size);
                assertEquals(size, ScalePlan.fit(size, 3840, 2160));
            }
        }
    }

    @Test
    public void ultrawideNativeSizeCentersTheGame()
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
                    assertEquals(100, ScalePlan.fit(100, w, h));
                    Frame frame = Frame.fit(w, h, 0, 0);
                    assertNotNull(frame);
                    Rectangle game = new Rectangle(frame.x, frame.y, frame.width, frame.height);
                    assertTrue(new Rectangle(w, h).contains(game));
                    assertEquals(new Dimension(765, 503), game.getSize());
                    assertEquals((w - 765) / 2, frame.x);
                    assertEquals((h - 503) / 2, frame.y);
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
                for (int n = 100; n <= 400; n++)
                {
                    int total = ScalePlan.fit(n, w, h);
                    double factor = 1.0 + (total - 100) / 100.0;
                    Frame f = Frame.fit((int)(w / factor), (int)(h / factor), 0, 0);
                    assertNotNull(f);
                    assertEquals(765, f.width);
                    assertEquals(503, f.height);
                    assertTrue(total <= n && total >= 100);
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

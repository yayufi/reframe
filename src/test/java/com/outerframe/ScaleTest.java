package com.outerframe;

import java.awt.Dimension;
import java.awt.EventQueue;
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
    public void aPercentageOverridesCustomSizeWidth()
    {
        OuterFrameConfig config = mock(OuterFrameConfig.class);
        // Width, height and percent. The height never matters.
        for (int[] size : new int[][]{{0, 0, 100}, {765, 2000, 100}, {842, 503, 110}, {903, 503, 118}, {956, 503, 125},
            {1024, 673, 134}, {1148, 503, 150}, {1339, 503, 175}, {1530, 503, 200}, {1913, 503, 250}})
        {
            when(config.customSize()).thenReturn(new Dimension(size[0], size[1]));
            for (OuterFrameConfig.Preset choice : OuterFrameConfig.Preset.values())
            {
                when(config.preset()).thenReturn(choice);
                assertEquals(choice == OuterFrameConfig.Preset.CUSTOM ? size[2] : choice.percent, ScalePlan.request(config));
            }
        }
        // The window still limits both.
        assertEquals(118, ScalePlan.fit(118, 1647, 1008));
        assertEquals(200, ScalePlan.fit(300, 1647, 1008));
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

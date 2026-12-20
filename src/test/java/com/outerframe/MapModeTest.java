package com.outerframe;

import com.google.inject.Guice;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Rectangle;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.input.MouseManager;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Test production render, map toggle and window handoff without a desktop or any network calls. */
public class MapModeTest
{
    private final LayoutTest.Scene scene = new LayoutTest.Scene();
    private final Client client = scene.client;
    private final PinnedMapHost.Window window = mock(PinnedMapHost.Window.class);
    private final OuterFrameConfig config = mock(OuterFrameConfig.class);
    private final OuterFramePlugin plugin = new OuterFramePlugin()
    {
        @Override PinnedMapHost.Window openMap()
        {
            return window;
        }
    };

    @Before public void setup()
    {
        ClientThread thread = mock(ClientThread.class);
        doAnswer(i -> {
            ((Runnable) i.getArgument(0)).run();
            return null;
        }).when(thread).invokeLater(any(Runnable.class));
        Guice.createInjector(b -> {
            b.bind(ConfigManager.class).toProvider(() -> mock(ConfigManager.class));
            b.bind(Client.class).toProvider(() -> client);
            b.bind(ClientThread.class).toProvider(() -> thread);
            b.bind(OverlayManager.class).toProvider(() -> mock(OverlayManager.class));
            b.bind(MouseManager.class).toProvider(() -> mock(MouseManager.class));
            b.bind(OuterFrameConfig.class).toInstance(config);
        }).injectMembers(plugin);
        when(config.pinnedMap()).thenReturn(true);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.OFF);
        when(config.showMapPanel()).thenReturn(true);
        when(config.mapGap()).thenReturn(15);
        plugin.startUp();
    }

    @After public void stop() throws Exception
    {
        plugin.shutDown();
        flush();
    }

    private void flush() throws Exception
    {
        EventQueue.invokeAndWait(() -> {});
    }

    private void render() throws Exception
    {
        plugin.onBeforeRender(new BeforeRender());
        flush();
    }

    private void change(String key) throws Exception
    {
        ConfigChanged event = new ConfigChanged();
        event.setGroup(OuterFrameConfig.GROUP);
        event.setKey(key);
        plugin.onConfigChanged(event);
        render();
    }

    @Test public void mapOnlyHasNoWidgetOrScalingEffectsAndDoesNotQueueEveryFrame() throws Exception
    {
        render();
        render();
        render();
        verify(window, times(1)).syncFrame(new Rectangle(1647, 1008), new Dimension(1647, 1008));
        verify(client, never()).getWidget(anyInt());
        verify(client, never()).setStretchedEnabled(anyBoolean());
        verify(client, never()).setScalingFactor(anyInt());
        when(client.getCanvasWidth()).thenReturn(0);
        render();
        verify(window).syncFrame(null, null);
        when(client.getCanvasWidth()).thenReturn(765);
        when(client.getCanvasHeight()).thenReturn(503);
        when(client.isResized()).thenReturn(false);
        render();
        verify(window).syncFrame(new Rectangle(765, 503), new Dimension(765, 503));
        GameStateChanged logout = new GameStateChanged();
        logout.setGameState(GameState.LOGIN_SCREEN);
        plugin.onGameStateChanged(logout);
        flush();
        verify(window, times(2)).syncFrame(null, null);
    }

    @Test public void switchingPinAndScaleKeepsMapButReleasesTheAppropriateSpace() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.invertMapSide()).thenReturn(true);
        when(config.dy()).thenReturn(-134);
        change("preset");
        int shifted = scene.game.top;
        assertTrue(shifted > 118);
        assertEquals(765, scene.game.width);
        verify(window).syncFrame(new Rectangle(441, shifted, 765, 503), new Dimension(1647, 1008));
        when(config.showMapPanel()).thenReturn(false);
        change("pinMapStrip");
        assertEquals(118, scene.game.top);
        assertEquals(765, scene.game.width);
        verify(window).syncFrame(new Rectangle(441, 118, 765, 503), new Dimension(1647, 1008));
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.OFF);
        change("preset");
        assertEquals(1647, scene.game.width);
        assertEquals(1008, scene.game.height);
        assertEquals(0, scene.game.top);
        when(config.showMapPanel()).thenReturn(true);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        plugin.onProfileChanged(new ProfileChanged());
        render();
        assertEquals(shifted, scene.game.top);
        verify(window, times(2)).syncFrame(new Rectangle(441, shifted, 765, 503), new Dimension(1647, 1008));
        verify(window, never()).stop();
        when(config.pinnedMap()).thenReturn(false);
        change(OuterFrameConfig.MAP_OPT_IN);
        verify(window).stop();
        assertEquals(118, scene.game.top);
    }
}

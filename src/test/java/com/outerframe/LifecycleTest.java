package com.outerframe;

import com.google.inject.Guice;
import java.util.ArrayDeque;
import java.util.Queue;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.input.MouseListener;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.input.MouseWheelListener;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.*;

public class LifecycleTest
{
    @Test
    public void toggleDuringStartupAndLogoutLeaveNoHandlers()
    {
        Client client = mock(Client.class);
        ClientThread thread = mock(ClientThread.class);
        OverlayManager overlays = mock(OverlayManager.class);
        MouseManager mouse = mock(MouseManager.class);
        Queue<Runnable> work = new ArrayDeque<>();
        doAnswer(i -> { work.add(i.getArgument(0)); return null; }).when(thread).invokeLater(any(Runnable.class));
        OuterFramePlugin plugin = new OuterFramePlugin();
        Guice.createInjector(b -> {
            b.bind(PluginManager.class).toProvider(() -> mock(PluginManager.class));
            b.bind(ConfigManager.class).toProvider(() -> mock(ConfigManager.class));
            b.bind(Client.class).toProvider(() -> client);
            b.bind(ClientThread.class).toProvider(() -> thread);
            b.bind(OverlayManager.class).toProvider(() -> overlays);
            b.bind(MouseManager.class).toProvider(() -> mouse);
            b.bind(OuterFrameConfig.class).toInstance(new OuterFrameConfig() {});
        }).injectMembers(plugin);

        EventBus bus = new EventBus();
        bus.register(plugin);
        plugin.startUp();
        plugin.shutDown();
        plugin.startUp();
        while (!work.isEmpty())
        {
            work.remove().run();
        }
        when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
        bus.post(new BeforeRender());
        GameStateChanged ev = new GameStateChanged();
        ev.setGameState(GameState.LOGIN_SCREEN);
        bus.post(ev);
        verify(client, atLeastOnce()).getGameState();
        plugin.shutDown();
        bus.unregister(plugin);
        while (!work.isEmpty())
        {
            work.remove().run();
        }
        ArgumentCaptor<MouseListener> listener = ArgumentCaptor.forClass(MouseListener.class);
        ArgumentCaptor<MouseWheelListener> wheel = ArgumentCaptor.forClass(MouseWheelListener.class);
        ArgumentCaptor<Overlay> paint = ArgumentCaptor.forClass(Overlay.class);
        verify(mouse, times(2)).registerMouseListener(listener.capture());
        verify(mouse, times(2)).registerMouseWheelListener(wheel.capture());
        verify(overlays, times(2)).add(paint.capture());
        verify(mouse, times(2)).unregisterMouseListener(same(listener.getValue()));
        verify(mouse, times(2)).unregisterMouseWheelListener(same(wheel.getValue()));
        verify(overlays, times(2)).remove(same(paint.getValue()));
    }
}

package com.outerframe;

import com.google.inject.Guice;
import java.awt.Canvas;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import net.runelite.api.Client;
import net.runelite.api.events.BeforeRender;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.NPCManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.input.MouseListener;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.input.MouseWheelListener;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Exercise the actual callbacks registered by the plugin, including legacy profile updates. */
public class MarginProtectionTest
{
    private final Canvas canvas = new Canvas();

    private MouseEvent press(int x, int y, int flags, int button)
    {
        return new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 1L, flags, x, y, 1, false, button);
    }

    private MouseWheelEvent wheel()
    {
        return new MouseWheelEvent(canvas, MouseEvent.MOUSE_WHEEL, 1L, 0, 12, 17, 0, false,
            MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, 1);
    }

    @Test
    public void protectionIsIndependentOfRetiredProfileKeys()
    {
        Client client = new LayoutTest.Scene().client;
        ClientThread thread = mock(ClientThread.class);
        doAnswer(i -> { i.<Runnable>getArgument(0).run(); return null; }).when(thread).invokeLater(any(Runnable.class));
        MouseManager mouse = mock(MouseManager.class);
        OuterFramePlugin plugin = new OuterFramePlugin()
        {
            @Override TopHud openHud()
            {
                return new TopHud(client, mock(NPCManager.class), new SkillIconManager(), new TooltipManager());
            }
        };
        Guice.createInjector(b -> {
            b.bind(PluginManager.class).toProvider(() -> mock(PluginManager.class));
            b.bind(ConfigManager.class).toProvider(() -> mock(ConfigManager.class));
            b.bind(Client.class).toProvider(() -> client);
            b.bind(ClientThread.class).toProvider(() -> thread);
            b.bind(OverlayManager.class).toProvider(() -> mock(OverlayManager.class));
            b.bind(MouseManager.class).toProvider(() -> mouse);
            b.bind(OuterFrameConfig.class).toInstance(new OuterFrameConfig() {});
        }).injectMembers(plugin);
        plugin.startUp();
        try
        {
            ArgumentCaptor<MouseListener> clicks = ArgumentCaptor.forClass(MouseListener.class);
            ArgumentCaptor<MouseWheelListener> scroll = ArgumentCaptor.forClass(MouseWheelListener.class);
            verify(mouse).registerMouseListener(clicks.capture());
            verify(mouse).registerMouseWheelListener(scroll.capture());
            MouseListener listener = clicks.getValue();
            plugin.onBeforeRender(new BeforeRender());
            ConfigChanged old = new ConfigChanged();
            old.setGroup(OuterFrameConfig.GROUP);
            old.setKey("guard");
            old.setNewValue("false");
            plugin.onConfigChanged(old);
            for (int button : new int[]{1, 2, 3})
            {
                assertTrue(listener.mousePressed(press(12, 17, 0, button)).isConsumed());
                assertFalse(listener.mousePressed(press(600, 500, 0, button)).isConsumed());
            }
            assertTrue(scroll.getValue().mouseWheelMoved(wheel()).isConsumed());
            assertFalse(listener.mousePressed(press(12, 17, MouseEvent.SHIFT_DOWN_MASK, 3)).isConsumed());
            when(client.isMenuOpen()).thenReturn(true);
            plugin.onBeforeRender(new BeforeRender());
            assertFalse(listener.mousePressed(press(12, 17, 0, 1)).isConsumed());
            assertFalse(scroll.getValue().mouseWheelMoved(wheel()).isConsumed());
            when(client.isMenuOpen()).thenReturn(false);
            when(client.isResized()).thenReturn(false);
            plugin.onBeforeRender(new BeforeRender());
            assertFalse(listener.mousePressed(press(12, 17, 0, 1)).isConsumed());
        }
        finally
        {
            plugin.shutDown();
        }
    }
}

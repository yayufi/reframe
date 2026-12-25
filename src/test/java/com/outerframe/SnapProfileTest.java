package com.outerframe;

import com.google.inject.Guice;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Test;
import static org.mockito.Mockito.*;

public class SnapProfileTest
{
    @Test
    public void switchingEdgesAndProfilesNeverOverwritesRetiredPlacementKeys()
    {
        ConfigManager manager = mock(ConfigManager.class);
        ConfigProfile first = mock(ConfigProfile.class), second = mock(ConfigProfile.class);
        when(manager.getProfile()).thenReturn(first);
        OuterFramePlugin plugin = new OuterFramePlugin();
        Guice.createInjector(b -> {
            b.bind(PluginManager.class).toProvider(() -> mock(PluginManager.class));
            b.bind(ConfigManager.class).toProvider(() -> manager);
            b.bind(Client.class).toProvider(() -> mock(Client.class));
            b.bind(ClientThread.class).toProvider(() -> mock(ClientThread.class));
            b.bind(OverlayManager.class).toProvider(() -> mock(OverlayManager.class));
            b.bind(MouseManager.class).toProvider(() -> mock(MouseManager.class));
            b.bind(OuterFrameConfig.class).toInstance(new OuterFrameConfig() {});
        }).injectMembers(plugin);
        EventBus bus = new EventBus();
        bus.register(plugin);
        plugin.startUp();
        try
        {
            String group = OuterFrameConfig.GROUP;
            ConfigChanged change = new ConfigChanged();
            change.setGroup(group);
            change.setKey("verticalMap");
            change.setNewValue("true");
            bus.post(change);
            when(manager.getProfile()).thenReturn(second);
            change.setKey("invertMapSide");
            change.setNewValue("true");
            bus.post(change);
            bus.post(new ProfileChanged());
            change.setKey("mapGap");
            change.setNewValue("52");
            bus.post(change);
            verify(manager, never()).setConfiguration(eq(group), eq("fullMapBounds"), anyString());
            verify(manager, never()).unsetConfiguration(group, "fullMapBounds");
        }
        finally
        {
            plugin.shutDown();
            bus.unregister(plugin);
        }
    }
}

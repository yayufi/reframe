package com.outerframe;

import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static com.outerframe.OuterFrameConfig.*;
import static org.junit.Assert.*;

/** A local map setting must stay independent of network permissions in earlier releases. */
public class MapConsentTest
{
    @Rule public TemporaryFolder files = new TemporaryFolder();

    private ConfigManager profile(String request, String permission) throws Exception
    {
        ConfigManager manager = SettingsCogTest.newProfile(files.newFile(), new EventBus());
        if (request != null) manager.setConfiguration(GROUP, "pinnedMapRequested", request);
        if (permission != null) manager.setConfiguration(GROUP, "pinnedMapConsentV1", permission);
        return manager;
    }

    @Test public void freshLocalChoiceCannotAuthorizeAnEarlierBuild() throws Exception
    {
        var manager = profile(null, null);
        var config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        assertFalse(config.pinnedMap());
        manager.setConfiguration(GROUP, MAP_OPT_IN, "true");
        assertTrue(config.pinnedMap());
        assertFalse(config.showMapPanel());
        assertNull(manager.getConfiguration(GROUP, "pinnedMapRequested"));
        assertNull(manager.getConfiguration(GROUP, "pinnedMapConsentV1"));
    }

    @Test public void newDockDefaultPreservesExistingChoices() throws Exception
    {
        for (boolean docked : new boolean[]{false, true})
        {
            var manager = profile(null, null);
            manager.setConfiguration(GROUP, MAP_OPT_IN, "true");
            manager.setConfiguration(GROUP, SHOW_MAP_PANEL, Boolean.toString(docked));
            var config = new OuterFramePlugin().provideConfig(manager);
            manager.setDefaultConfiguration(config, false);
            assertEquals(docked, config.showMapPanel());
            assertTrue(config.pinnedMap());
        }
    }

    @Test public void mapStaysOffAfterADeclinedOrRevokedRequest() throws Exception
    {
        for (String request : new String[] { "false", "true", null })
        {
            for (String permission : new String[] { "false", null })
            {
                var manager = profile(request, permission);
                assertFalse(new OuterFramePlugin().provideConfig(manager).pinnedMap());
            }
        }
        var disabled = profile("false", "true");
        assertFalse(new OuterFramePlugin().provideConfig(disabled).pinnedMap());
    }

    @Test public void approvedMapMigratesOnceThenHonorsLocalSetting() throws Exception
    {
        for (String request : new String[] { "true", null })
        {
            var manager = profile(request, "true");
            var plugin = new OuterFramePlugin();
            assertTrue(plugin.provideConfig(manager).pinnedMap());
            manager.setConfiguration(GROUP, MAP_OPT_IN, "false");
            assertFalse(plugin.provideConfig(manager).pinnedMap());
            assertEquals(request, manager.getConfiguration(GROUP, "pinnedMapRequested"));
            assertEquals("true", manager.getConfiguration(GROUP, "pinnedMapConsentV1"));
        }
    }

    @Test public void oldPanelAndHotkeyChoicesRemainUntouched() throws Exception
    {
        var manager = profile("true", "true");
        manager.setConfiguration(GROUP, SHOW_MAP_PANEL, "false");
        manager.setConfiguration(GROUP, "mapHotkey", "77:128");
        manager.setConfiguration(GROUP, "fullScreenDefault", "true");
        manager.setConfiguration(GROUP, "verticalMap", "true");
        var config = new OuterFramePlugin().provideConfig(manager);
        assertTrue(config.pinnedMap());
        assertFalse(config.showMapPanel());
        assertTrue(config.fullScreenDefault());
        assertTrue(config.verticalMap());
        assertEquals("77:128", manager.getConfiguration(GROUP, "mapHotkey"));
    }
}

package com.outerframe;

import com.google.inject.Guice;
import java.awt.Dimension;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.input.MouseManager;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Players keep their settings when they update, and a broken one goes back to its default. */
public class SettingsCogTest
{
    private static final String GROUP = OuterFrameConfig.GROUP;

    private static final Map<String, Integer> SCALES = Map.ofEntries(
        Map.entry("CLASSIC", 100), Map.entry("SMALL", 110), Map.entry("PROPORTIONAL", 118),
        Map.entry("ROOMY", 125), Map.entry("MEDIUM", 150), Map.entry("LARGE", 175),
        Map.entry("DOUBLE", 200), Map.entry("XL", 250), Map.entry("TRIPLE", 300),
        Map.entry("QUAD", 400), Map.entry("UNKNOWN_SCALE", 100));

    @Test
    public void fixedStylePlayersKeepTheirExactScale()
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        for (boolean styled : new boolean[]{false, true}) // The earliest versions only had Fixed-style.
        {
            for (boolean ratio : new boolean[]{false, true})
            {
                for (var old : SCALES.entrySet())
                {
                    ConfigManager manager = SavedSettings.empty();
                    if (styled) manager.setConfiguration(GROUP, "frameStyle", "FIXED_STYLE");
                    manager.setConfiguration(GROUP, "gameSize", "1500x700");
                    manager.setConfiguration(GROUP, "keepClassicRatio", ratio);
                    manager.setConfiguration(GROUP, "preset", old.getKey());
                    manager.setConfiguration(GROUP, "percent", "137");
                    for (int start = 0; start < 2; start++)
                    {
                        OuterFrameConfig config = plugin.provideConfig(manager);
                        manager.setDefaultConfiguration(config, false);
                        assertEquals(OuterFrameConfig.FrameStyle.FIXED_STYLE, config.frameStyle());
                        assertEquals(old.getKey(), (int) old.getValue(), ScalePlan.request(config));
                    }
                    // A size picked afterwards stays.
                    manager.setConfiguration(GROUP, "gameSize", "1530x1006");
                    assertEquals(200, ScalePlan.request(plugin.provideConfig(manager)));
                }
            }
        }
        for (int percent = 100; percent <= 400; percent++)
        {
            ConfigManager manager = SavedSettings.empty();
            manager.setConfiguration(GROUP, "frameStyle", "FIXED_STYLE");
            manager.setConfiguration(GROUP, "preset", "CUSTOM");
            manager.setConfiguration(GROUP, "percent", percent);
            assertEquals(percent, ScalePlan.request(plugin.provideConfig(manager)));
        }
    }

    @Test
    public void otherStylesKeepTheirGameSizeAndNewProfilesStartNative()
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        for (String style : List.of("NATIVE", "CLEAR_VIEW"))
        {
            for (String scale : List.of("CLASSIC", "DOUBLE", "CUSTOM", "AUTO"))
            {
                ConfigManager manager = SavedSettings.empty();
                manager.setConfiguration(GROUP, "frameStyle", style);
                manager.setConfiguration(GROUP, "gameSize", "1530x1006");
                manager.setConfiguration(GROUP, "preset", scale);
                OuterFrameConfig config = plugin.provideConfig(manager);
                manager.setDefaultConfiguration(config, false);
                assertEquals(style, config.frameStyle().name());
                // Clear View used to add its controls to this size. Now they are part of it.
                Dimension whole = "NATIVE".equals(style)
                    ? new Dimension(1530, 1006) : new Dimension(1737, 1142);
                assertEquals(whole, config.gameSize());
                // Every style uses that size from now on, and switching never converts it again.
                for (String next : List.of("FIXED_STYLE", "CLEAR_VIEW", "NATIVE", "FIXED_STYLE"))
                {
                    manager.setConfiguration(GROUP, "frameStyle", next);
                    assertEquals(whole, plugin.provideConfig(manager).gameSize());
                }
                assertEquals("NATIVE".equals(style) ? 200 : 227, ScalePlan.request(config));
            }
        }
        for (String scale : new String[]{null, "OFF"})
        {
            ConfigManager manager = SavedSettings.empty();
            if (scale != null) manager.setConfiguration(GROUP, "preset", scale);
            for (int start = 0; start < 2; start++)
            {
                OuterFrameConfig config = plugin.provideConfig(manager);
                manager.setDefaultConfiguration(config, false);
                assertEquals(OuterFrameConfig.FrameStyle.NATIVE, config.frameStyle());
                assertEquals("", config.preset());
                assertEquals(new Dimension(1024, 673), config.gameSize());
            }
            // A style from a test build that this version doesn't have opens in Native.
            manager.setConfiguration(GROUP, "frameStyle", "RETIRED_STYLE");
            manager.setConfiguration(GROUP, "preset", "SMALL");
            assertEquals(OuterFrameConfig.FrameStyle.NATIVE, plugin.provideConfig(manager).frameStyle());
            manager.unsetConfiguration(GROUP, "frameStyle");
            assertEquals(OuterFrameConfig.FrameStyle.NATIVE, plugin.provideConfig(manager).frameStyle());
        }
    }

    @Test
    public void clearViewKeepsTheSmallestOldSizeAndNewPlayersGetTheDefault()
    {
        ConfigManager manager = SavedSettings.empty();
        manager.setConfiguration(GROUP, "frameStyle", "CLEAR_VIEW");
        manager.setConfiguration(GROUP, "preset", "CLASSIC");
        manager.setConfiguration(GROUP, "gameSize", "300x200"); // Counted as 765 x 503.
        assertEquals(new Dimension(972, 639), new OuterFramePlugin().provideConfig(manager).gameSize());
        ConfigManager fresh = SavedSettings.empty();
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(fresh);
        fresh.setDefaultConfiguration(config, false);
        fresh.setConfiguration(GROUP, "frameStyle", "CLEAR_VIEW");
        assertEquals(new Dimension(1024, 673), new OuterFramePlugin().provideConfig(fresh).gameSize());
    }

    @Test
    public void savedAutoStaysUntilGameSizeChanges()
    {
        ConfigManager manager = SavedSettings.empty();
        manager.setConfiguration(GROUP, "frameStyle", "FIXED_STYLE");
        manager.setConfiguration(GROUP, "preset", "AUTO");
        OuterFramePlugin plugin = activePlugin(manager);
        // Filling in a missing Frame size isn't the player's choice.
        OuterFrameConfig config = plugin.provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        assertEquals(new Dimension(1024, 673), config.gameSize());
        assertEquals(0, ScalePlan.request(plugin.provideConfig(manager)));
        // Trying other styles keeps it, and never changes Frame size.
        for (String style : List.of("CLEAR_VIEW", "NATIVE", "FIXED_STYLE"))
        {
            manager.setConfiguration(GROUP, "frameStyle", style);
            assertEquals(new Dimension(1024, 673), plugin.provideConfig(manager).gameSize());
            assertEquals(0, ScalePlan.request(config));
        }
        manager.setConfiguration(GROUP, "gameSize", "1530x1006");
        assertEquals(200, ScalePlan.request(config));
        assertEquals(200, ScalePlan.request(plugin.provideConfig(manager)));
    }

    /** Every setting a 0.9.0 player can have saved, plus some from older versions. */
    @Test
    public void everythingElseAPlayerSavedStaysTheSame()
    {
        Map<String, String> old = Map.ofEntries(Map.entry("dx", "302"), Map.entry("dy", "-150"),
            Map.entry("largeBank", "false"), Map.entry("keepClassicRatio", "true"), Map.entry("allowChatMinimization", "true"),
            Map.entry("percent", "137"), Map.entry("routeStyle", "ARROWS"), Map.entry("lockMapSize", "true"),
            Map.entry("mapBottomSize", "923x357"), Map.entry("fullMapBounds", "0.123,0.345,0.555,0.444"),
            Map.entry("unknownOption", "true"));
        ConfigManager manager = SavedSettings.empty();
        old.forEach((key, value) -> manager.setConfiguration(GROUP, key, value));
        manager.setConfiguration(GROUP, "preset", "SMALL");
        manager.setConfiguration(GROUP, "background", "INVALID_BACKGROUND");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        old.forEach((key, value) -> assertEquals(key, value, manager.getConfiguration(GROUP, key)));
        assertEquals(new Dimension(842, 553), config.gameSize());
        assertEquals(OuterFrameConfig.FrameStyle.FIXED_STYLE, config.frameStyle());
        assertEquals(OuterFrameConfig.Background.ESPRESSO, config.background());
    }

    @Test
    public void dropdownsShowTheseNames()
    {
        assertEquals("[Native, Clear View, Fixed-style]", Arrays.toString(OuterFrameConfig.FrameStyle.values()));
        assertEquals("[Black, Espresso, Walnut, Sand]", Arrays.toString(OuterFrameConfig.Background.values()));
    }

    @Test
    public void savedMapSettingsAndSolidSelectionSurviveTheUpdate()
    {
        ConfigManager manager = SavedSettings.empty();
        manager.setConfiguration(GROUP, "mapGap", "18");
        manager.setConfiguration(GROUP, "background", "WALNUT");
        manager.setConfiguration(GROUP, "unknownOption", "true");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        assertEquals("18", manager.getConfiguration(GROUP, "mapGap"));
        assertEquals(OuterFrameConfig.Background.WALNUT, config.background());
        manager.setDefaultConfiguration(config, true);
        assertEquals(OuterFrameConfig.Background.ESPRESSO, config.background());
    }

    @Test
    public void previousDockMigratesOnceAndNewPreferencesWinOverLegacyValues()
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        for (OuterFrameConfig.Snap side : OuterFrameConfig.Snap.values())
        {
            ConfigManager manager = SavedSettings.empty();
            manager.setConfiguration(GROUP, "mapSnap", side.name());
            manager.setConfiguration(GROUP, "mapGap", "7");
            manager.setConfiguration(GROUP, "mapSizing", "FILL");
            OuterFrameConfig config = plugin.provideConfig(manager);
            manager.setDefaultConfiguration(config, false);
            assertEquals(side, OuterFrameConfig.Snap.from(config));
            assertEquals(OuterFrameConfig.MapSizing.FIT, config.mapSizing());
            assertEquals(0, config.mapGap());
            assertEquals(side.name(), manager.getConfiguration(GROUP, "mapSnap"));

            manager.setConfiguration(GROUP, "verticalMap", "false");
            manager.setConfiguration(GROUP, "invertMapSide", "true");
            manager.setConfiguration(GROUP, "mapGap", "7");
            manager.setConfiguration(GROUP, "mapSizing", "FILL");
            config = plugin.provideConfig(manager);
            assertEquals(OuterFrameConfig.Snap.TOP, OuterFrameConfig.Snap.from(config));
            assertEquals(OuterFrameConfig.MapSizing.FILL, config.mapSizing());
            assertEquals(7, config.mapGap());

            manager.setDefaultConfiguration(config, true);
            assertEquals(OuterFrameConfig.Snap.BOTTOM, OuterFrameConfig.Snap.from(plugin.provideConfig(manager)));
            assertEquals(0, config.mapGap());
            assertEquals(OuterFrameConfig.MapSizing.FIT, config.mapSizing());
        }
    }

    @Test
    public void userPaddingAndLockSurviveUpgradeAndOrientationBoundsResetIndependently()
    {
        ConfigManager manager = SavedSettings.empty();
        manager.setConfiguration(GROUP, "mapSnap", "LEFT");
        manager.setConfiguration(GROUP, "mapGap", "48");
        manager.setConfiguration(GROUP, "mapSizing", "CUSTOM");
        manager.setConfiguration(GROUP, "lockMapSize", "true");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        assertTrue(config.verticalMap());
        assertFalse(config.invertMapSide());
        assertEquals(48, config.mapGap());
        assertEquals(OuterFrameConfig.MapSizing.CUSTOM, config.mapSizing());
        assertTrue(config.lockMapSize());
        manager.setConfiguration(GROUP, "mapVerticalBounds", "14:37:400:330");
        manager.setConfiguration(GROUP, "mapHorizontalBounds", "30:41:800:320");
        assertEquals("14:37:400:330", config.mapVerticalBounds());
        assertEquals("30:41:800:320", config.mapHorizontalBounds());
        manager.setConfiguration(GROUP, "mapHorizontalBounds", "");
        assertEquals("14:37:400:330", config.mapVerticalBounds());
        assertEquals("", config.mapHorizontalBounds());
        manager.setDefaultConfiguration(config, true);
        assertFalse(config.lockMapSize());
        assertEquals("", config.mapVerticalBounds());
    }


    /** Turned on, so it hears about every change. */
    private static OuterFramePlugin activePlugin(ConfigManager manager)
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        OuterFrameConfig config = plugin.provideConfig(manager);
        Guice.createInjector(b -> {
            b.bind(ConfigManager.class).toProvider(() -> manager);
            b.bind(Client.class).toProvider(() -> mock(Client.class));
            b.bind(ClientThread.class).toProvider(() -> mock(ClientThread.class));
            b.bind(OverlayManager.class).toProvider(() -> mock(OverlayManager.class));
            b.bind(MouseManager.class).toProvider(() -> mock(MouseManager.class));
            b.bind(OuterFrameConfig.class).toInstance(config);
        }).injectMembers(plugin);
        SavedSettings.connect(manager, plugin);
        return plugin;
    }

    @Test
    public void activePluginRestoresDropdownsRemovedAfterListCreation()
    {
        ConfigManager manager = SavedSettings.empty();
        OuterFramePlugin plugin = activePlugin(manager);
        manager.setConfiguration(GROUP, "background", "WALNUT");
        manager.unsetConfiguration(GROUP, "background");
        assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
        manager.setConfiguration(GROUP, "background", "UNKNOWN_COLOR");
        assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
        manager.unsetConfiguration(GROUP, "frameStyle");
        assertEquals("NATIVE", manager.getConfiguration(GROUP, "frameStyle"));
    }

    @Test
    public void providingSettingsPreservesSavedDropdowns()
    {
        ConfigManager manager = SavedSettings.empty();
        manager.setConfiguration(GROUP, "frameStyle", "CLEAR_VIEW");
        manager.setConfiguration(GROUP, "background", "SAND");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        assertEquals(OuterFrameConfig.FrameStyle.CLEAR_VIEW, config.frameStyle());
        assertEquals(OuterFrameConfig.Background.SAND, config.background());
    }

    @Test
    public void invalidDropdownsRecoverWithoutResettingValidChoices()
    {
        ConfigManager manager = SavedSettings.empty();
        OuterFramePlugin plugin = new OuterFramePlugin();
        manager.setConfiguration(GROUP, "unknownOption", "true");
        for (String old : List.of("black", "ESPRESSO ", "WALNUT_2", "Sand", "UNKNOWN", ""))
        {
            manager.setConfiguration(GROUP, "background", old);
            OuterFrameConfig config = plugin.provideConfig(manager);
            assertEquals(OuterFrameConfig.Background.ESPRESSO, config.background());
            assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
        }
        for (OuterFrameConfig.Background bg : OuterFrameConfig.Background.values())
        {
            manager.setConfiguration(GROUP, "background", bg.name());
            assertEquals(bg, plugin.provideConfig(manager).background());
            assertEquals(bg.name(), manager.getConfiguration(GROUP, "background"));
        }
    }

    @Test
    public void oldChatPreferenceMigratesOnceAndResetStaysOff()
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        for (String old : new String[]{null, "true", "false"})
        {
            ConfigManager manager = SavedSettings.empty();
            if (old != null)
            {
                manager.setConfiguration(GROUP, "keepChatOpen", old);
            }
            OuterFrameConfig config = plugin.provideConfig(manager);
            manager.setDefaultConfiguration(config, false);
            assertEquals("false".equals(old), config.allowChatMinimization());
            assertEquals(old, manager.getConfiguration(GROUP, "keepChatOpen"));
            manager.setConfiguration(GROUP, OuterFrameConfig.ALLOW_CHAT_MINIMIZATION, "false");
            assertFalse(plugin.provideConfig(manager).allowChatMinimization());
            manager.setConfiguration(GROUP, OuterFrameConfig.ALLOW_CHAT_MINIMIZATION, "true");
            manager.setDefaultConfiguration(config, true);
            assertFalse(plugin.provideConfig(manager).allowChatMinimization());
        }
    }
}

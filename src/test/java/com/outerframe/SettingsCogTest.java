package com.outerframe;

import com.google.inject.Binder;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.Provider;
import com.google.inject.name.Names;
import java.awt.Component;
import java.awt.Container;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.JToolTip;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;
import net.runelite.api.Client;
import net.runelite.client.account.SessionManager;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ChatColorConfig;
import net.runelite.client.config.ConfigClient;
import net.runelite.client.config.ConfigItemDescriptor;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.config.Keybind;
import net.runelite.client.config.ProfileManager;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.externalplugins.ExternalPluginClient;
import net.runelite.client.externalplugins.ExternalPluginManager;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.config.ConfigPlugin;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.MultiplexingPluginPanel;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/**
 * Exercise the actual RuneLite button, list and ConfigPanel on the Swing thread.
 */
public class SettingsCogTest
{
    private final EventBus bus = new EventBus();
    private static final String GROUP = "outerframe";
    private static final List<String> CAPTIONS = List.of("routeNote", "styleSpacing", "ratioSpacing", "scaleSpacing",
        "sizeHeading", "scaleHeading", "zoomSpacing");

    private Injector injector;

    private ConfigManager newProfile()
    {
        injector = runeLite(bus);
        return injector.getInstance(ConfigManager.class);
    }

    /** RuneLite's own settings store with an empty profile. Nothing is read from or written to the player's folder. */
    static Injector runeLite(EventBus bus)
    {
        ConfigProfile empty = mock(ConfigProfile.class);
        when(empty.getName()).thenReturn("reframe-test");
        ProfileManager.Lock lock = mock(ProfileManager.Lock.class);
        when(lock.getProfiles()).thenReturn(List.of(empty));
        when(lock.findProfile(any(Predicate.class))).thenReturn(empty);
        when(lock.createProfile(anyString(), anyLong())).thenReturn(empty);
        ProfileManager profiles = mock(ProfileManager.class);
        when(profiles.lock()).thenReturn(lock);
        Injector injector = Guice.createInjector(b -> {
            b.bind(String.class).annotatedWith(Names.named("profile")).toProvider(() -> null);
            fake(b, ScheduledExecutorService.class);
            b.bind(EventBus.class).toInstance(bus);
            fake(b, Client.class);
            fake(b, ConfigClient.class);
            b.bind(ProfileManager.class).toProvider(() -> profiles);
            fake(b, SessionManager.class);
            fake(b, PluginManager.class);
            fake(b, ExternalPluginManager.class);
            fake(b, ColorPickerManager.class);
            fake(b, ClientToolbar.class);
            fake(b, ExternalPluginClient.class);
            Provider<ConfigManager> manager = b.getProvider(ConfigManager.class);
            b.bind(RuneLiteConfig.class).toProvider(() -> manager.get().getConfig(RuneLiteConfig.class));
            b.bind(ChatColorConfig.class).toProvider(() -> manager.get().getConfig(ChatColorConfig.class));
        });
        injector.getInstance(ConfigManager.class).load();
        return injector;
    }

    private static <T> void fake(Binder binder, Class<T> type)
    {
        T fake = mock(type);
        binder.bind(type).toProvider(() -> fake);
    }

    /** RuneLite's Configuration plugin builds the plugin list and the settings behind the cog. */
    private static class Cogs extends ConfigPlugin
    {
        @Override protected void startUp() throws Exception { super.startUp(); }
    }

    private static Stream<Component> children(Component root)
    {
        return root instanceof Container ? Stream.concat(Stream.of(root),
            Arrays.stream(((Container) root).getComponents()).flatMap(SettingsCogTest::children))
            : Stream.of(root);
    }

    private static <T> Stream<T> controls(Component root, Class<T> type)
    {
        return children(root).filter(type::isInstance).map(type::cast);
    }

    private static JCheckBox checkbox(Component panel, String name)
    {
        JLabel label = controls(panel, JLabel.class).filter(l -> name.equals(l.getText())).findFirst().orElseThrow();
        return controls(label.getParent(), JCheckBox.class).findFirst().orElseThrow();
    }

    private static void assertTooltip(JLabel label, String... expected)
    {
        String html = label.getToolTipText();
        assertNotNull(label.getText(), html);
        String plain = html.toLowerCase(Locale.ROOT).replaceAll("<[^>]+>", " ")
            .replace("&nbsp;", " ").replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
        for (String phrase : expected)
        {
            assertTrue("Missing '" + phrase + "' in " + html, plain.contains(phrase.toLowerCase(Locale.ROOT)));
        }
    }

    private static int[] labelPixels(JLabel label)
    {
        int w = label.getWidth();
        int h = label.getHeight();
        BufferedImage buffer = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = buffer.createGraphics();
        try
        {
            label.paint(graphics);
        }
        finally
        {
            graphics.dispose();
        }
        return buffer.getRGB(0, 0, w, h, null, 0, w);
    }

    private static void checkSpacing(Container section, int index, ConfigManager manager, String key)
    {
        Container row = (Container) section.getComponent(index);
        assertEquals(key, 1, row.getComponentCount());
        JLabel label = (JLabel) row.getComponent(0);
        assertTrue(key, row.isVisible() && label.isVisible());
        assertNull(key, label.getToolTipText());
        int height = label.getPreferredSize().height;
        int line = label.getFontMetrics(label.getFont()).getHeight();
        assertTrue(key, height >= line / 2 && height < 2 * line);
        label.setSize(203, height);
        assertFalse(key, Arrays.stream(labelPixels(label)).anyMatch(pixel -> (pixel >>> 24) != 0));
        assertNull(key, manager.getConfiguration(GROUP, key));
    }

    private void checkPanel(ConfigManager manager, OuterFrameConfig config) throws Exception
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        assertEquals("Reframe", plugin.getName());
        PluginManager plugins = injector.getInstance(PluginManager.class);
        when(plugins.getPlugins()).thenReturn(Collections.singletonList(plugin));
        when(plugins.getPluginConfigProxy(plugin)).thenAnswer(invocation -> plugin.provideConfig(manager));
        Cogs cogs = new Cogs();
        injector.injectMembers(cogs);
        cogs.startUp();
        ArgumentCaptor<NavigationButton> tab = ArgumentCaptor.forClass(NavigationButton.class);
        verify(injector.getInstance(ClientToolbar.class)).addNavigation(tab.capture());
        MultiplexingPluginPanel muxer = controls(tab.getValue().getPanel(), MultiplexingPluginPanel.class)
            .findFirst().orElseThrow();
        JLabel pluginName = controls(muxer, JLabel.class)
            .filter(label -> "Reframe".equals(label.getText())).findFirst().orElseThrow();
        assertTooltip(pluginName, "Extra space for overlays", "in Classic and Modern");
        OuterFrameConfig.Preset initialPreset = config.preset();
        JButton cog = controls(pluginName.getParent(), JButton.class)
            .filter(b -> "Edit plugin configuration".equals(b.getToolTipText())).findFirst().orElseThrow();
        for (int n = 0; n < 2; n++)
        {
            cog.doClick(0);
            assertEquals(2, muxer.getComponentCount());
            Component settings = muxer.getComponent(1);
            assertEquals("ConfigPanel", settings.getClass().getSimpleName());
            List<String> selected = controls(settings, JComboBox.class)
                .map(b -> ((Enum<?>) b.getSelectedItem()).name()).collect(Collectors.toList());
            assertEquals(3, selected.size());
            assertTrue(selected.contains(config.frameStyle().name()));
            assertTrue(selected.contains(config.background().name()));
            assertTrue(selected.contains(config.preset().name()));
            JComboBox<?> scale = controls(settings, JComboBox.class)
                .filter(box -> box.getSelectedItem() instanceof OuterFrameConfig.Preset).findFirst().orElseThrow();
            JLabel scaleLabel = controls(scale.getParent(), JLabel.class)
                .filter(label -> "Game scale".equals(label.getText())).findFirst().orElseThrow();
            assertFalse(controls(settings, JLabel.class).anyMatch(l -> l.getText().contains("In-game instructions")));
            JComboBox<?> frame = controls(settings, JComboBox.class)
                .filter(box -> box.getSelectedItem() instanceof OuterFrameConfig.FrameStyle).findFirst().orElseThrow();
            Container options = frame.getParent().getParent();
            assertSame(frame.getParent(), options.getComponent(0));
            assertEquals(List.of("Native", "Balanced", "Fixed-style"),
                Arrays.stream(OuterFrameConfig.FrameStyle.values()).map(Object::toString).collect(Collectors.toList()));
            assertEquals(3, frame.getItemCount());
            assertEquals(11, options.getComponentCount());
            checkSpacing(options, 1, manager, "styleSpacing");
            checkSpacing(options, 5, manager, "ratioSpacing");
            assertSame(scale.getParent(), options.getComponent(7));
            assertEquals(2, controls(options.getComponent(3), JSpinner.class).count());
            assertSame(options.getComponent(4), checkbox(options, "Keep classic ratio").getParent());
            assertEquals("<html><b>Native &amp; Balanced</b></html>",
                controls(options.getComponent(2), JLabel.class).findFirst().orElseThrow().getText());
            assertEquals("<html><b>Fixed-style</b></html>",
                controls(options.getComponent(6), JLabel.class).findFirst().orElseThrow().getText());
            Container appearance = controls(settings, JComboBox.class)
                .filter(box -> box.getSelectedItem() instanceof OuterFrameConfig.Background).findFirst().orElseThrow()
                .getParent().getParent();
            assertEquals(4, appearance.getComponentCount());
            assertTrue(options.isVisible() && appearance.isVisible());
            assertEquals(List.of("Frame Settings", "Position & Appearance"),
                controls(settings, JLabel.class).map(JLabel::getText)
                    .filter(text -> text.endsWith("Settings") || text.endsWith("Options") || text.endsWith("Appearance"))
                    .collect(Collectors.toList()));
            JLabel general = controls(settings, JLabel.class)
                .filter(l -> "Frame Settings".equals(l.getText())).findFirst().orElseThrow();
            JButton button = controls(general.getParent(), JButton.class).findFirst().orElseThrow();
            assertTrue(options.isVisible());
            button.doClick(0);
            assertFalse(options.isVisible());
            assertTrue(appearance.isVisible());
            button.doClick(0);
            assertTrue(options.isVisible());
            JComboBox<?> background = controls(appearance.getComponent(3), JComboBox.class).findFirst().orElseThrow();
            assertEquals(List.of("Black", "Espresso", "Walnut", "Sand"),
                Arrays.stream(OuterFrameConfig.Background.values()).map(Object::toString).collect(Collectors.toList()));
            assertEquals(4, background.getItemCount());
            assertEquals(n == 0 ? OuterFrameConfig.Background.ESPRESSO : OuterFrameConfig.Background.SAND,
                background.getSelectedItem());
            for (OuterFrameConfig.Background choice : OuterFrameConfig.Background.values())
            {
                background.setSelectedItem(choice);
                assertEquals(choice, config.background());
                assertEquals(choice.name(), manager.getConfiguration(GROUP, OuterFrameConfig.BACKGROUND));
            }
            checkSpacing(appearance, 2, manager, "scaleSpacing");
            assertTrue(controls(appearance.getComponent(3), JLabel.class).anyMatch(l -> "Background".equals(l.getText())));
            assertSame(options.getComponent(9), checkbox(options, "Large bank").getParent());
            assertSame(options.getComponent(10), checkbox(options, "Minimizable chat").getParent());
            JLabel custom = controls(options.getComponent(8), JLabel.class)
                .filter(l -> l.getText().endsWith(">Custom scale")).findFirst().orElseThrow();
            assertTooltip(custom, "Custom under Game scale", "100% to 400%");
            assertTooltip(scaleLabel, "size of Fixed-style", "select Resizable - Classic layout");
            String scaleTip = scaleLabel.getToolTipText().toLowerCase(Locale.ROOT);
            assertFalse(scaleTip.contains("chatbox") || scaleTip.contains("click-through") || scaleTip.contains("setup"));
            int last = scale.getItemCount() - 1;
            assertEquals(OuterFrameConfig.Preset.CUSTOM, scale.getItemAt(last - 1));
            assertEquals(OuterFrameConfig.Preset.AUTO, scale.getItemAt(last));
            assertEquals(List.of("100% (native)", "110%", "118%", "125%", "150%", "175%", "200%", "250%", "Custom", "Auto"),
                Arrays.stream(OuterFrameConfig.Preset.values()).map(Object::toString).collect(Collectors.toList()));
            if (n == 0)
            {
                assertEquals(initialPreset, scale.getSelectedItem());
            }
            else
            {
                // Reopening the settings panel restores the saved enum key.
                assertEquals("AUTO", manager.getConfiguration(GROUP, "preset"));
                assertEquals(OuterFrameConfig.Preset.AUTO, scale.getSelectedItem());
                assertEquals(OuterFrameConfig.Preset.AUTO, config.preset());
                scale.setSelectedItem(initialPreset);
                assertEquals(initialPreset, config.preset());
                assertEquals(initialPreset.name(), manager.getConfiguration(GROUP, "preset"));
            }
            for (String gone : List.of("Map Options", "Docked Map", "Enable Reframe's Map", "Map hotkey", "Use OSRS globe", "Default zoom"))
            {
                assertFalse(gone, controls(settings, JLabel.class).anyMatch(l -> gone.equals(l.getText())));
            }
            JLabel chat = controls(settings, JLabel.class)
                .filter(l -> "Minimizable chat".equals(l.getText())).findFirst().orElseThrow();
            JCheckBox minimize = controls(chat.getParent(), JCheckBox.class).findFirst().orElseThrow();
            assertEquals(n == 1, minimize.isSelected());
            minimize.doClick(0);
            assertEquals(n == 0, config.allowChatMinimization());
            if (n == 0)
            {
                scale.setSelectedIndex(last);
                assertEquals(OuterFrameConfig.Preset.AUTO, config.preset());
                assertEquals("AUTO", manager.getConfiguration(GROUP, "preset"));
            }
            muxer.popState();
        }
    }

    private void open(boolean existing, String... missingKeys) throws Exception
    {
        ConfigManager manager = newProfile();
        if (existing)
        {
            manager.setConfiguration(GROUP, "pinnedMap", "true");
            manager.setConfiguration(GROUP, "preset", "SMALL");
            manager.setConfiguration(GROUP, "dx", "302");
            manager.setConfiguration(GROUP, "dy", "-150");
            manager.setConfiguration(GROUP, "largeBank", "false");
            manager.setConfiguration(GROUP, "routeStyle", "ARROWS");
            manager.setConfiguration(GROUP, "mapParty", "true");
            manager.setConfiguration(GROUP, "turnWithCamera", "true");
            manager.setConfiguration(GROUP, "routeShiftClick", "false");
            manager.setConfiguration(GROUP, "mapSnap", "AUTO");
            manager.setConfiguration(GROUP, "mapLocked", "true");
            manager.setConfiguration(GROUP, "mapBottomSize", "923x357");
            manager.setConfiguration(GROUP, "lockMapSize", "true");
            manager.setConfiguration(GROUP, "customMapWidth", "583");
            manager.setConfiguration(GROUP, "customMapHeight", "503");
            manager.setConfiguration(GROUP, "guard", "false");
            manager.setConfiguration(GROUP, "resetMap", "true");
            manager.setConfiguration(GROUP, "fullMapBounds", "0.123,0.345,0.555,0.444");
        }
        // RuneLite asks the plugin for its settings before filling in new defaults.
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        // Simulate a partial profile before the plugin list requests its proxy.
        for (String key : missingKeys)
        {
            manager.unsetConfiguration(GROUP, key);
            assertNull(manager.getConfiguration(GROUP, key));
        }
        if (existing && missingKeys.length == 0)
        {
            // An imported profile can reach the cog before the plugin is enabled.
            manager.setConfiguration(GROUP, "background", "INVALID_BACKGROUND");
            manager.setConfiguration(GROUP, "unknownOption", "true");
        }
        if (!existing)
        {
            assertEquals(OuterFrameConfig.Preset.CLASSIC, config.preset());
            assertEquals(100, config.preset().percent);
        }
        EventQueue.invokeAndWait(() -> {
            try
            {
                checkPanel(manager, config);
            }
            catch (Exception e)
            {
                throw new AssertionError(e);
            }
        });
        assertNull(manager.getConfiguration(GROUP, "routePlanner"));
        assertEquals(existing ? "ARROWS" : "TILES", manager.getConfiguration(GROUP, "routeStyle"));
        assertEquals(existing ? "SMALL" : "CLASSIC", config.preset().name());
        assertEquals(existing ? OuterFrameConfig.FrameStyle.FIXED_STYLE : OuterFrameConfig.FrameStyle.NATIVE,
            config.frameStyle());
        assertEquals(existing ? 302 : 0, config.dx());
        assertEquals(existing ? -150 : 0, config.dy());
        assertEquals(!existing, config.largeBank());
        assertEquals(existing ? "0.123,0.345,0.555,0.444" : null, manager.getConfiguration(GROUP, "fullMapBounds"));
        assertEquals(existing ? "true" : null, manager.getConfiguration(GROUP, "mapLocked"));
        assertEquals(existing ? "923x357" : null, manager.getConfiguration(GROUP, "mapBottomSize"));
        assertEquals(existing, config.lockMapSize());
        assertEquals(existing ? "583" : null, manager.getConfiguration(GROUP, "customMapWidth"));
        assertEquals(existing ? "503" : null, manager.getConfiguration(GROUP, "customMapHeight"));
        manager.setDefaultConfiguration(config, true);
        // Reset gives every setting its default. Captions and gaps never save anything.
        ConfigManager fresh = newProfile();
        OuterFrameConfig defaults = fresh.getConfig(OuterFrameConfig.class);
        fresh.setDefaultConfiguration(defaults, true);
        for (ConfigItemDescriptor item : manager.getConfigDescriptor(config).getItems())
        {
            String key = item.key();
            boolean caption = CAPTIONS.contains(key);
            assertEquals(key, caption, item.getType() == Void.class);
            assertEquals(key, fresh.getConfiguration(GROUP, key), manager.getConfiguration(GROUP, key));
            if (caption || !item.getItem().hidden())
            {
                assertEquals(key, caption, manager.getConfiguration(GROUP, key) == null);
            }
        }
    }

    @Test
    public void existingPlayersKeepTheirScaleInFixedStyleAndNewProfilesStartNative() throws Exception
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        for (OuterFrameConfig.Preset saved : OuterFrameConfig.Preset.values())
        {
            ConfigManager manager = newProfile();
            manager.setConfiguration(GROUP, "preset", saved.name());
            manager.setConfiguration(GROUP, "percent", "137");
            for (int start = 0; start < 2; start++)
            {
                OuterFrameConfig config = plugin.provideConfig(manager);
                manager.setDefaultConfiguration(config, false);
                assertEquals(OuterFrameConfig.FrameStyle.FIXED_STYLE, config.frameStyle());
                assertEquals(saved, config.preset());
                assertEquals(137, config.percent());
            }
            // The player's own choice wins from then on.
            manager.setConfiguration(GROUP, "frameStyle", "NATIVE");
            assertEquals(OuterFrameConfig.FrameStyle.NATIVE, plugin.provideConfig(manager).frameStyle());
            // A style from a test build that this version doesn't have opens in Native, not Fixed-style.
            manager.setConfiguration(GROUP, "frameStyle", "RETIRED_STYLE");
            OuterFrameConfig config = plugin.provideConfig(manager);
            assertEquals("NATIVE", manager.getConfiguration(GROUP, "frameStyle"));
            assertEquals(OuterFrameConfig.FrameStyle.NATIVE, config.frameStyle());
            assertEquals(saved, config.preset());
            assertEquals(137, config.percent());
        }
        ConfigManager off = newProfile();
        off.setConfiguration(GROUP, "preset", "OFF");
        for (int start = 0; start < 2; start++)
        {
            OuterFrameConfig config = plugin.provideConfig(off);
            off.setDefaultConfiguration(config, false);
            assertEquals(OuterFrameConfig.FrameStyle.NATIVE, config.frameStyle());
            assertEquals(OuterFrameConfig.Preset.CLASSIC, config.preset());
        }
        ConfigManager fresh = newProfile();
        for (int start = 0; start < 2; start++)
        {
            OuterFrameConfig config = plugin.provideConfig(fresh);
            fresh.setDefaultConfiguration(config, false);
            assertEquals(OuterFrameConfig.FrameStyle.NATIVE, config.frameStyle());
            assertEquals(OuterFrameConfig.Preset.CLASSIC, config.preset());
            assertEquals(new java.awt.Dimension(1024, 673), config.gameSize());
        }
    }

    @Test
    public void retiredLargeScalesKeepTheirSizeUnderCustom() throws Exception
    {
        for (String[] old : new String[][]{{"TRIPLE", "300"}, {"QUAD", "400"}})
        {
            ConfigManager manager = newProfile();
            manager.setConfiguration(GROUP, "preset", old[0]);
            manager.setConfiguration(GROUP, "percent", "117");
            OuterFramePlugin plugin = new OuterFramePlugin();
            for (int start = 0; start < 2; start++)
            {
                OuterFrameConfig config = plugin.provideConfig(manager);
                manager.setDefaultConfiguration(config, false);
                assertEquals(OuterFrameConfig.FrameStyle.FIXED_STYLE, config.frameStyle());
                assertEquals("CUSTOM", manager.getConfiguration(GROUP, "preset"));
                assertEquals(old[1], manager.getConfiguration(GROUP, "percent"));
                assertEquals(Integer.parseInt(old[1]), ScalePlan.request(config));
            }
            // A size picked afterwards stays.
            manager.setConfiguration(GROUP, "preset", "XL");
            assertEquals(250, ScalePlan.request(plugin.provideConfig(manager)));
        }
    }

    @Test
    public void savedLargestPresetAndCustomPercentageStayIndependent() throws Exception
    {
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "preset", "XL");
        manager.setConfiguration(GROUP, "percent", "117");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        assertEquals(OuterFrameConfig.Preset.XL, config.preset());
        assertEquals(250, ScalePlan.request(config));
        assertEquals(117, config.percent());
        manager.setConfiguration(GROUP, "preset", "CUSTOM");
        assertEquals(117, ScalePlan.request(config));
        manager.setConfiguration(GROUP, "preset", "XL");
        assertEquals(250, ScalePlan.request(config));
        assertEquals("117", manager.getConfiguration(GROUP, "percent"));
    }

    @Test
    public void savedMapSettingsAndSolidSelectionSurviveTheUpdate() throws Exception
    {
        ConfigManager manager = newProfile();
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
    public void previousDockMigratesOnceAndNewPreferencesWinOverLegacyValues() throws Exception
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        for (OuterFrameConfig.Snap side : OuterFrameConfig.Snap.values())
        {
            ConfigManager manager = newProfile();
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
    public void userPaddingAndLockSurviveUpgradeAndOrientationBoundsResetIndependently() throws Exception
    {
        ConfigManager manager = newProfile();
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

    @Test public void cogOpensOnFreshProfile() throws Exception { open(false); }
    @Test public void cogPreservesExistingPreferencesAndRepairsMissingDefaults() throws Exception { open(true); }
    @Test public void cogOpensOnProfileWithoutBackground() throws Exception { open(true, "background"); }
    @Test public void cogOpensWithoutScale() throws Exception { open(false, "preset"); }
    @Test public void cogOpensWithoutAnyDropdowns() throws Exception { open(false, "preset", "background"); }

    @Test
    public void activePluginRestoresDropdownsRemovedAfterListCreation() throws Exception
    {
        ConfigManager manager = newProfile();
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
        manager.setConfiguration(GROUP, "preset", "AUTO");
        manager.setConfiguration(GROUP, "background", "WALNUT");
        bus.register(plugin);
        try
        {
            manager.unsetConfiguration(GROUP, "background");
            assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
            manager.setConfiguration(GROUP, "background", "UNKNOWN_COLOR");
            assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
            assertEquals("AUTO", manager.getConfiguration(GROUP, "preset"));
            manager.unsetConfiguration(GROUP, "preset");
            assertEquals("CLASSIC", manager.getConfiguration(GROUP, "preset"));
        }
        finally
        {
            bus.unregister(plugin);
        }
    }

    @Test
    public void providingSettingsPreservesSavedDropdowns() throws Exception
    {
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "preset", "AUTO");
        manager.setConfiguration(GROUP, "background", "SAND");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        assertEquals(OuterFrameConfig.Preset.AUTO, config.preset());
        assertEquals(OuterFrameConfig.Background.SAND, config.background());
    }

    @Test
    public void invalidDropdownsRecoverWithoutResettingValidChoices() throws Exception
    {
        ConfigManager manager = newProfile();
        OuterFramePlugin plugin = new OuterFramePlugin();
        manager.setConfiguration(GROUP, "unknownOption", "true");
        manager.setConfiguration(GROUP, "preset", "UNKNOWN_SCALE");
        for (String old : List.of("black", "ESPRESSO ", "WALNUT_2", "Sand", "UNKNOWN", ""))
        {
            manager.setConfiguration(GROUP, "background", old);
            OuterFrameConfig config = plugin.provideConfig(manager);
            assertEquals(OuterFrameConfig.Background.ESPRESSO, config.background());
            assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
            assertEquals("CLASSIC", manager.getConfiguration(GROUP, "preset"));
        }
        for (OuterFrameConfig.Background bg : OuterFrameConfig.Background.values())
        {
            manager.setConfiguration(GROUP, "background", bg.name());
            assertEquals(bg, plugin.provideConfig(manager).background());
            assertEquals(bg.name(), manager.getConfiguration(GROUP, "background"));
        }
    }

    @Test
    public void oldChatPreferenceMigratesOnceAndResetStaysOff() throws Exception
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        for (String old : new String[]{null, "true", "false"})
        {
            ConfigManager manager = newProfile();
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

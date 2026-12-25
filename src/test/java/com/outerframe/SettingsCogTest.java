package com.outerframe;

import com.google.gson.Gson;
import com.google.inject.Guice;
import com.outerframe.OuterFrameConfig.FrameStyle;
import com.outerframe.OuterFrameConfig.PanelBackground;
import java.awt.Component;
import java.awt.Container;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ScheduledExecutorService;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.inject.Provider;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.MultiplexingPluginPanel;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/**
 * Exercise the actual RuneLite button, list and ConfigPanel on the Swing thread.
 * Only this test accesses package-private RuneLite UI classes. The plugin uses public APIs.
 */
public class SettingsCogTest
{
    @Rule public TemporaryFolder scratch = new TemporaryFolder();
    private final EventBus bus = new EventBus();
    private static final String GROUP = "outerframe";

    private ConfigManager newProfile() throws Exception
    {
        return newProfile(scratch.newFile(), bus);
    }

    static ConfigManager newProfile(File file, EventBus bus) throws Exception
    {
        Constructor<?> ctor = ConfigManager.class.getDeclaredConstructors()[0];
        ctor.setAccessible(true);
        ConfigManager manager = (ConfigManager) ctor.newInstance(null, mock(ScheduledExecutorService.class),
            bus, null, new Gson(), null, null, null);
        Field profile = ConfigManager.class.getDeclaredField("configProfile");
        Constructor<?> data = profile.getType().getDeclaredConstructor(File.class);
        data.setAccessible(true);
        profile.setAccessible(true);
        profile.set(manager, data.newInstance(file));
        return manager;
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

    private static JLabel togglePanelOption(Container section, int row, String name, boolean selected, String... tooltip)
    {
        JCheckBox option = checkbox(section.getComponent(row), name);
        JLabel label = controls(option.getParent(), JLabel.class).findFirst().orElseThrow();
        assertTooltip(label, tooltip);
        assertEquals(name, selected, option.isSelected());
        option.doClick(0);
        assertEquals(name, !selected, option.isSelected());
        return label;
    }

    private static List<JButton> openSections(Component settings)
    {
        List<JButton> sections = controls(settings, JButton.class)
            .filter(b -> "Expand".equals(b.getToolTipText())).collect(Collectors.toList());
        assertEquals(2, sections.size());
        List<String> titles = List.of("Fixed-style Options", "Overlay Panels");
        List<Container> groups = List.of(
            checkbox(settings, "Large bank").getParent().getParent(),
            checkbox(settings, "Left panel").getParent().getParent());
        for (int i = 0; i < sections.size(); i++)
        {
            String title = titles.get(i);
            JButton toggle = sections.get(i);
            assertTrue(controls(toggle.getParent(), JLabel.class).anyMatch(l -> title.equals(l.getText())));
            // The headless cog has no enclosing window. Check visibility on the groups themselves.
            toggle.doClick(0);
            for (int j = 0; j < groups.size(); j++)
            {
                assertEquals(title, i == j, groups.get(j).isVisible());
            }
            toggle.doClick(0);
        }
        sections.get(0).doClick(0);
        return sections;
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
        assertEquals("Reframe",
            OuterFramePlugin.class.getAnnotation(net.runelite.client.plugins.PluginDescriptor.class).name());
        PluginManager plugins = mock(PluginManager.class);
        when(plugins.getPlugins()).thenReturn(Collections.singletonList(plugin));
        when(plugins.getPluginConfigProxy(plugin)).thenAnswer(invocation -> plugin.provideConfig(manager));
        String prefix = "net.runelite.client.plugins.config.";
        Class<?> listClass = Class.forName(prefix + "PluginListPanel");
        Class<?> panelClass = Class.forName(prefix + "ConfigPanel");
        Constructor<?> makePanel = panelClass.getDeclaredConstructors()[0];
        Constructor<?> makeList = listClass.getDeclaredConstructors()[0];
        makePanel.setAccessible(true);
        makeList.setAccessible(true);
        Container[] list = new Container[1];
        Provider<Object> panels = () -> {
            try
            {
                return makePanel.newInstance(list[0], manager, plugins, null, null, null, null);
            }
            catch (ReflectiveOperationException e)
            {
                throw new AssertionError(e);
            }
        };
        list[0] = (Container) makeList.newInstance(manager, plugins, null, bus, panels);
        Method populate = listClass.getDeclaredMethod("rebuildPluginList");
        populate.setAccessible(true);
        populate.invoke(list[0]);
        MultiplexingPluginPanel muxer = (MultiplexingPluginPanel) list[0].getParent();
        JLabel pluginName = controls(list[0], JLabel.class)
            .filter(label -> "Reframe".equals(label.getText())).findFirst().orElseThrow();
        assertTooltip(pluginName, "Adds space for overlays", "outside the game frame");
        OuterFrameConfig.Preset initialPreset = config.preset();
        FrameStyle initialStyle = config.frameStyle();
        JButton cog = controls(list[0], JButton.class)
            .filter(b -> "Edit plugin configuration".equals(b.getToolTipText())).findFirst().orElseThrow();
        for (int n = 0; n < 2; n++)
        {
            cog.doClick(0);
            assertEquals(2, muxer.getComponentCount());
            Component settings = muxer.getComponent(1);
            assertTrue(panelClass.isInstance(settings));
            List<String> selected = controls(settings, JComboBox.class)
                .map(b -> ((Enum<?>) b.getSelectedItem()).name()).collect(Collectors.toList());
            assertEquals(4, selected.size());
            assertTrue(selected.contains(config.background().name()));
            assertTrue(selected.contains(config.panelBackground().name()));
            assertTrue(selected.contains(config.preset().name()));
            assertTrue(selected.contains(config.frameStyle().name()));
            JComboBox<?> scale = controls(settings, JComboBox.class)
                .filter(box -> box.getSelectedItem() instanceof OuterFrameConfig.Preset).findFirst().orElseThrow();
            String scaleTitle = OuterFrameConfig.class.getMethod("preset").getAnnotation(ConfigItem.class).name();
            JLabel scaleLabel = controls(scale.getParent(), JLabel.class)
                .filter(label -> scaleTitle.equals(label.getText())).findFirst().orElseThrow();
            Container rows = scale.getParent().getParent();
            assertSame(scale.getParent(), rows.getComponent(0));
            assertFalse(controls(settings, JLabel.class).anyMatch(l -> l.getText().contains("In-game instructions")));
            Container fixed = checkbox(settings, "Large bank").getParent().getParent();
            assertNotSame(rows, fixed);
            assertFalse(fixed.isVisible());
            assertEquals(2, fixed.getComponentCount());
            assertSame(fixed.getComponent(0), checkbox(fixed, "Large bank").getParent());
            assertSame(fixed.getComponent(1), checkbox(fixed, "Minimizable chat").getParent());
            JLabel general = controls(settings, JLabel.class)
                .filter(l -> "General Settings".equals(l.getText())).findFirst().orElseThrow();
            JButton button = controls(general.getParent(), JButton.class).findFirst().orElseThrow();
            assertTrue(rows.isVisible());
            button.doClick(0);
            assertFalse(rows.isVisible());
            assertFalse(fixed.isVisible());
            button.doClick(0);
            assertTrue(rows.isVisible());
            assertEquals(7, rows.getComponentCount());
            JComboBox<?> background = controls(rows.getComponent(6), JComboBox.class).findFirst().orElseThrow();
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
            Component styleRow = rows.getComponent(2);
            JLabel styleLabel = controls(styleRow, JLabel.class)
                .filter(l -> "Frame style".equals(l.getText())).findFirst().orElseThrow();
            assertTooltip(styleLabel, "Stretched Mode", "Modern", "Clear View", "Resizable Classic");
            JComboBox<?> style = controls(styleRow, JComboBox.class).findFirst().orElseThrow();
            assertEquals(n == 0 ? initialStyle : FrameStyle.CLEAR_VIEW, style.getSelectedItem());
            List<String> styles = List.of("Native", "Clear View", "Fixed-style");
            assertEquals(styles.size(), style.getItemCount());
            boolean bank = config.largeBank();
            for (int i = 0; i < styles.size(); i++)
            {
                assertEquals(styles.get(i), style.getItemAt(i).toString());
                style.setSelectedIndex(i);
                assertEquals(FrameStyle.values()[i], config.frameStyle());
                assertEquals(config.frameStyle().name(), manager.getConfiguration(GROUP, "frameStyle"));
                assertEquals(bank, config.largeBank());
                assertEquals(n == 1, config.allowChatMinimization());
            }
            style.setSelectedItem(n == 0 ? FrameStyle.CLEAR_VIEW : initialStyle);
            checkSpacing(rows, 3, manager, "scaleSpacing");
            assertTrue(controls(rows.getComponent(6), JLabel.class).anyMatch(l -> "Background".equals(l.getText())));
            JLabel custom = controls(rows.getComponent(1), JLabel.class)
                .filter(l -> l.getText().endsWith(">Custom size")).findFirst().orElseThrow();
            assertTooltip(custom, "Custom under Frame size", "100% to 400%");
            assertNull(manager.getConfiguration(GROUP, "setupNote"));
            assertEquals("Frame size", scaleTitle);
            assertTooltip(scaleLabel, "game frame", "Fixed-style", "Off");
            String scaleTip = scaleLabel.getToolTipText().toLowerCase(Locale.ROOT);
            assertFalse(scaleTip.contains("auto") || scaleTip.contains("largest preset"));
            assertFalse(scaleTip.contains("resizable") || scaleTip.contains("chatbox") || scaleTip.contains("click-through") || scaleTip.contains("setup"));
            int last = scale.getItemCount() - 1;
            assertEquals(OuterFrameConfig.Preset.CUSTOM, scale.getItemAt(last));
            assertEquals(List.of("Off", "100% (native)", "110%", "118%", "125%", "150%", "175%", "200%", "250%", "300%", "400%", "Custom"),
                Arrays.stream(OuterFrameConfig.Preset.values()).map(Object::toString).collect(Collectors.toList()));
            if (n == 0)
            {
                assertEquals(initialPreset, scale.getSelectedItem());
            }
            else
            {
                // Reopening the settings panel restores the saved enum key.
                assertEquals("CUSTOM", manager.getConfiguration(GROUP, "preset"));
                assertEquals(OuterFrameConfig.Preset.CUSTOM, scale.getSelectedItem());
                assertEquals(OuterFrameConfig.Preset.CUSTOM, config.preset());
                scale.setSelectedItem(initialPreset);
                assertEquals(initialPreset, config.preset());
                assertEquals(initialPreset.name(), manager.getConfiguration(GROUP, "preset"));
            }
            List<JButton> sections = openSections(settings);
            assertTrue(fixed.isVisible());
            if (n == 0)
            {
                OuterFrameConfig.Preset original = config.preset();
                scale.setSelectedItem(OuterFrameConfig.Preset.OFF);
                assertEquals(OuterFrameConfig.Preset.OFF, config.preset());
                assertEquals("Off", scale.getSelectedItem().toString());
                scale.setSelectedItem(original);
                assertEquals(original, config.preset());
            }
            sections.get(1).doClick(0);
            Container extras = checkbox(settings, "Left panel").getParent().getParent();
            assertTrue(extras.isVisible());
            assertEquals(6, extras.getComponentCount());
            togglePanelOption(extras, 0, "Left panel", n == 1, "Alt-drag overlays", "left of the game");
            assertEquals(n == 0, config.leftPanel());
            assertEquals(n == 1, config.rightPanel());
            togglePanelOption(extras, 1, "Right panel", n == 1, "Alt-drag overlays", "right of the game");
            assertEquals(n == 0, config.rightPanel());
            assertEquals(n == 1, config.bottomPanel());
            togglePanelOption(extras, 2, "Bottom panel", n == 1, "Alt-drag overlays", "below the game");
            assertEquals(n == 0, config.bottomPanel());
            togglePanelOption(extras, 3, "Header", n == 1, "above the game", "side panels", "Alt-drag overlays");
            assertEquals(n == 0, config.header());
            togglePanelOption(extras, 4, "Clear View Panel", n == 0, "borderless", "Clear View", "Fixed-style in Modern");
            assertEquals(n == 1, config.clearViewPanel());
            Component panelRow = extras.getComponent(5);
            assertTrue(controls(panelRow, JLabel.class).anyMatch(l -> "Panel background".equals(l.getText())));
            JComboBox<?> palette = controls(panelRow, JComboBox.class).findFirst().orElseThrow();
            assertEquals(n == 0 ? PanelBackground.DEFAULT : PanelBackground.WALNUT, palette.getSelectedItem());
            List<String> shades = List.of("Default", "Black", "Espresso", "Walnut", "Sand");
            assertEquals(shades.size(), palette.getItemCount());
            for (int i = 0; i < shades.size(); i++)
            {
                assertEquals(shades.get(i), palette.getItemAt(i).toString());
                palette.setSelectedIndex(i);
                assertEquals(PanelBackground.values()[i], config.panelBackground());
                assertEquals(OuterFrameConfig.Background.SAND, config.background());
            }
            palette.setSelectedItem(PanelBackground.WALNUT);
            assertEquals(n == 1, config.clearViewPanel());
            JCheckBox minimize = checkbox(fixed, "Minimizable chat");
            assertEquals(n == 1, minimize.isSelected());
            minimize.doClick(0);
            assertEquals(n == 0, config.allowChatMinimization());
            if (n == 0)
            {
                scale.setSelectedIndex(last);
                assertEquals(OuterFrameConfig.Preset.CUSTOM, config.preset());
                assertEquals("CUSTOM", manager.getConfiguration(GROUP, "preset"));
            }
            sections.forEach(b -> b.doClick(0));
            muxer.popState();
        }
    }

    private void open(boolean existing, String... missingKeys) throws Exception
    {
        openProfile(existing, false, missingKeys);
    }

    private void openProfile(boolean existing, boolean retiredAuto, String... missingKeys) throws Exception
    {
        ConfigManager manager = newProfile();
        if (existing)
        {
            manager.setConfiguration(GROUP, "preset", "SMALL");
            manager.setConfiguration(GROUP, "dx", "302");
            manager.setConfiguration(GROUP, "dy", "-150");
            manager.setConfiguration(GROUP, "largeBank", "false");
        }
        OuterFrameConfig config = manager.getConfig(OuterFrameConfig.class);
        manager.setDefaultConfiguration(config, false);
        // Simulate a partial profile before the plugin list requests its proxy.
        for (String key : missingKeys)
        {
            manager.unsetConfiguration(GROUP, key);
            assertNull(manager.getConfiguration(GROUP, key));
        }
        if (retiredAuto)
        {
            manager.setConfiguration(GROUP, "preset", "AUTO");
            manager.setConfiguration(GROUP, "percent", "137");
            OuterFrameConfig repaired = new OuterFramePlugin().provideConfig(manager);
            assertEquals("CLASSIC", manager.getConfiguration(GROUP, "preset"));
            assertEquals(OuterFrameConfig.Preset.CLASSIC, repaired.preset());
            assertEquals(137, repaired.percent());
            assertEquals(302, repaired.dx());
            assertEquals(-150, repaired.dy());
        }
        else if (existing && missingKeys.length == 0)
        {
            // An imported profile can reach the cog before the plugin is enabled.
            manager.setConfiguration(GROUP, "background", "INVALID_BACKGROUND");
            manager.setConfiguration(GROUP, "panelBackground", "INVALID_PANEL");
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
        assertEquals(existing && !retiredAuto ? "SMALL" : "CLASSIC", config.preset().name());
        if (retiredAuto) assertEquals(137, config.percent());
        assertEquals(existing ? 302 : 0, config.dx());
        assertEquals(existing ? -150 : 0, config.dy());
        assertEquals(!existing, config.largeBank());
        manager.setDefaultConfiguration(config, true);
        OuterFrameConfig defaults = new OuterFrameConfig() {};
        for (Method method : OuterFrameConfig.class.getMethods())
        {
            ConfigItem item = method.getAnnotation(ConfigItem.class);
            if (item == null)
            {
                continue;
            }
            if ("scaleSpacing".equals(item.keyName()))
            {
                assertEquals(Void.class, method.getReturnType());
                assertNull(method.invoke(defaults));
                assertNull(method.invoke(config));
                assertNull(manager.getConfiguration(GROUP, item.keyName()));
                continue;
            }
            assertNotEquals(void.class, method.getReturnType());
            assertEquals(item.keyName(), method.invoke(defaults), method.invoke(config));
            if (!"".equals(method.invoke(defaults)))
            {
                assertNotNull(item.keyName(), manager.getConfiguration(GROUP, item.keyName()));
            }
        }
    }

    @Test
    public void savedQuadPresetAndCustomPercentageStayIndependent() throws Exception
    {
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "preset", "QUAD");
        manager.setConfiguration(GROUP, "percent", "117");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        assertEquals(OuterFrameConfig.Preset.QUAD, config.preset());
        assertEquals(400, ScalePlan.request(config));
        assertEquals(117, config.percent());
        manager.setConfiguration(GROUP, "preset", "CUSTOM");
        assertEquals(117, ScalePlan.request(config));
        manager.setConfiguration(GROUP, "preset", "QUAD");
        assertEquals(400, ScalePlan.request(config));
        assertEquals("117", manager.getConfiguration(GROUP, "percent"));
    }

    @Test
    public void savedPanelAndBackgroundSurviveProvisioningUntilReset() throws Exception
    {
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "leftPanel", "true");
        manager.setConfiguration(GROUP, "background", "WALNUT");
        manager.setConfiguration(GROUP, "unknownOption", "true");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        assertTrue(config.leftPanel());
        assertFalse(config.rightPanel());
        assertFalse(config.bottomPanel());
        assertEquals(OuterFrameConfig.Background.WALNUT, config.background());
        manager.setDefaultConfiguration(config, true);
        assertFalse(config.leftPanel());
        assertEquals(OuterFrameConfig.Background.ESPRESSO, config.background());
    }

    @Test public void cogOpensOnFreshProfile() throws Exception { open(false); }
    @Test public void cogOpensAfterProvisioningRepairsRetiredAutoToNative() throws Exception { openProfile(true, true); }
    @Test public void cogPreservesExistingPreferencesAndRepairsMissingDefaults() throws Exception { open(true); }
    @Test public void cogOpensOnProfileWithoutBackground() throws Exception { open(true, "background"); }
    @Test public void cogOpensWithoutScale() throws Exception { open(false, "preset"); }
    @Test public void cogOpensWithoutPanelBackground() throws Exception { open(true, "panelBackground"); }
    @Test public void cogOpensWithoutAnyDropdowns() throws Exception { open(false, "preset", "frameStyle", "background", "panelBackground"); }

    @Test
    public void activePluginRestoresDropdownsRemovedAfterListCreation() throws Exception
    {
        ConfigManager manager = newProfile();
        OuterFramePlugin plugin = new OuterFramePlugin();
        OuterFrameConfig config = plugin.provideConfig(manager);
        Guice.createInjector(b -> {
            b.bind(PluginManager.class).toProvider(() -> mock(PluginManager.class));
            b.bind(ConfigManager.class).toProvider(() -> manager);
            b.bind(Client.class).toProvider(() -> mock(Client.class));
            b.bind(ClientThread.class).toProvider(() -> mock(ClientThread.class));
            b.bind(OverlayManager.class).toProvider(() -> mock(OverlayManager.class));
            b.bind(MouseManager.class).toProvider(() -> mock(MouseManager.class));
            b.bind(OuterFrameConfig.class).toInstance(config);
        }).injectMembers(plugin);
        manager.setConfiguration(GROUP, "preset", "MEDIUM");
        manager.setConfiguration(GROUP, "background", "WALNUT");
        manager.setConfiguration(GROUP, "panelBackground", "BLACK");
        bus.register(plugin);
        try
        {
            manager.setConfiguration(GROUP, "frameStyle", "UNKNOWN_STYLE");
            assertEquals("NATIVE", manager.getConfiguration(GROUP, "frameStyle"));
            manager.unsetConfiguration(GROUP, "panelBackground");
            assertEquals("DEFAULT", manager.getConfiguration(GROUP, "panelBackground"));
            manager.setConfiguration(GROUP, "panelBackground", "UNKNOWN_PANEL");
            assertEquals("DEFAULT", manager.getConfiguration(GROUP, "panelBackground"));
            assertEquals(OuterFrameConfig.Background.WALNUT, config.background());
            manager.unsetConfiguration(GROUP, "background");
            assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
            manager.setConfiguration(GROUP, "background", "UNKNOWN_COLOR");
            assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
            assertEquals("MEDIUM", manager.getConfiguration(GROUP, "preset"));
            manager.unsetConfiguration(GROUP, "preset");
            assertEquals("CLASSIC", manager.getConfiguration(GROUP, "preset"));
        }
        finally
        {
            bus.unregister(plugin);
        }
    }

    @Test
    public void freshProfilesStartNativeAndOldFramePresetsKeepTheirScale() throws Exception
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        ConfigManager fresh = newProfile();
        assertEquals(FrameStyle.NATIVE, plugin.provideConfig(fresh).frameStyle());
        assertEquals("NATIVE", fresh.getConfiguration(GROUP, "frameStyle"));
        assertEquals(FrameStyle.NATIVE, plugin.provideConfig(fresh).frameStyle());

        ConfigManager old = newProfile();
        old.setConfiguration(GROUP, "preset", "CUSTOM");
        old.setConfiguration(GROUP, "percent", "137");
        OuterFrameConfig migrated = plugin.provideConfig(old);
        assertEquals(FrameStyle.FIXED_STYLE, migrated.frameStyle());
        assertEquals("FIXED_STYLE", old.getConfiguration(GROUP, "frameStyle"));
        assertEquals(OuterFrameConfig.Preset.CUSTOM, migrated.preset());
        assertEquals(137, migrated.percent());
    }

    @Test
    public void savedClearViewMigratesOnceAndNeverOverridesTheSelectedStyle() throws Exception
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "preset", "MEDIUM");
        manager.setConfiguration(GROUP, "outsideHud", true);
        manager.setConfiguration(GROUP, "clearViewPanel", false);
        OuterFrameConfig config = plugin.provideConfig(manager);
        assertEquals(FrameStyle.CLEAR_VIEW, config.frameStyle());
        assertEquals("CLEAR_VIEW", manager.getConfiguration(GROUP, "frameStyle"));
        manager.setDefaultConfiguration(config, false);
        assertFalse(config.clearViewPanel());
        for (FrameStyle style : FrameStyle.values())
        {
            manager.setConfiguration(GROUP, "frameStyle", style.name());
            assertEquals(style, plugin.provideConfig(manager).frameStyle());
        }
        manager.setConfiguration(GROUP, "frameStyle", "UNKNOWN_STYLE");
        assertEquals(FrameStyle.NATIVE, plugin.provideConfig(manager).frameStyle());
        assertEquals("NATIVE", manager.getConfiguration(GROUP, "frameStyle"));
        manager.setDefaultConfiguration(config, true);
        assertEquals(FrameStyle.NATIVE, plugin.provideConfig(manager).frameStyle());
        assertTrue(config.clearViewPanel());
    }

    @Test
    public void providingSettingsPreservesSavedDropdowns() throws Exception
    {
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "preset", "CUSTOM");
        manager.setConfiguration(GROUP, "percent", "137");
        manager.setConfiguration(GROUP, "background", "SAND");
        manager.setConfiguration(GROUP, "panelBackground", "ESPRESSO");
        manager.setConfiguration(GROUP, "panelStone", "false");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        assertEquals(OuterFrameConfig.Preset.CUSTOM, config.preset());
        assertEquals(137, config.percent());
        assertEquals(OuterFrameConfig.Background.SAND, config.background());
        assertEquals(PanelBackground.ESPRESSO, config.panelBackground());
        assertEquals("false", manager.getConfiguration(GROUP, "panelStone")); // Retired private preference
    }

    @Test
    public void existingProfileKeepsFramePanelsAndChatWhenDefaultsAreApplied() throws Exception
    {
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "frameStyle", "FIXED_STYLE");
        manager.setConfiguration(GROUP, "preset", "OFF");
        manager.setConfiguration(GROUP, "dx", "-83");
        manager.setConfiguration(GROUP, "dy", "45");
        manager.setConfiguration(GROUP, "leftPanel", "true");
        manager.setConfiguration(GROUP, "rightPanel", "true");
        manager.setConfiguration(GROUP, "bottomPanel", "true");
        manager.setConfiguration(GROUP, "clearViewPanel", "false");
        manager.setConfiguration(GROUP, "largeBank", "false");
        manager.setConfiguration(GROUP, "allowChatMinimization", "true");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        assertEquals(FrameStyle.FIXED_STYLE, config.frameStyle());
        assertEquals(OuterFrameConfig.Preset.OFF, config.preset());
        assertEquals(-83, config.dx());
        assertEquals(45, config.dy());
        assertTrue(config.leftPanel());
        assertTrue(config.rightPanel());
        assertTrue(config.bottomPanel());
        assertFalse(config.clearViewPanel());
        assertFalse(config.largeBank());
        assertTrue(config.allowChatMinimization());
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

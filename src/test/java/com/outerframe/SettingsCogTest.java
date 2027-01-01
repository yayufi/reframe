package com.outerframe;

import com.google.gson.Gson;
import com.google.inject.Guice;
import java.awt.Component;
import java.awt.Container;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.inject.Provider;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import javax.swing.JToolTip;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigDescriptor;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.Keybind;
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
        assertTooltip(pluginName, "Extra space for overlays", "in Classic and Modern");
        OuterFrameConfig.Preset initialPreset = config.preset();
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
            assertEquals(3, selected.size());
            assertTrue(selected.contains(config.frameStyle().name()));
            assertTrue(selected.contains(config.background().name()));
            assertTrue(selected.contains(config.preset().name()));
            JComboBox<?> scale = controls(settings, JComboBox.class)
                .filter(box -> box.getSelectedItem() instanceof OuterFrameConfig.Preset).findFirst().orElseThrow();
            String scaleTitle = OuterFrameConfig.class.getMethod("preset").getAnnotation(ConfigItem.class).name();
            JLabel scaleLabel = controls(scale.getParent(), JLabel.class)
                .filter(label -> scaleTitle.equals(label.getText())).findFirst().orElseThrow();
            assertFalse(controls(settings, JLabel.class).anyMatch(l -> l.getText().contains("In-game instructions")));
            JComboBox<?> frame = controls(settings, JComboBox.class)
                .filter(box -> box.getSelectedItem() instanceof OuterFrameConfig.FrameStyle).findFirst().orElseThrow();
            Container options = frame.getParent().getParent();
            assertSame(frame.getParent(), options.getComponent(0));
            assertEquals(List.of("Native", "Clear View", "Full View", "Fixed-style"),
                Arrays.stream(OuterFrameConfig.FrameStyle.values()).map(Object::toString).collect(Collectors.toList()));
            assertEquals(4, frame.getItemCount());
            // Those 4 come first, then the two menus and the two buttons.
            assertEquals(8, options.getComponentCount());
            checkSpacing(options, 3, manager, "sizeSpacing");
            assertSame(options.getComponent(1), scale.getParent());
            checkCustomSize(options.getComponent(2), config);
            assertFalse(controls(settings, JLabel.class).anyMatch(l -> "Keep classic ratio".equals(l.getText())));
            Container fixed = checkbox(options, "Large bank").getParent().getParent();
            assertEquals(2, fixed.getComponentCount());
            assertSame(fixed.getComponent(0), checkbox(options, "Large bank").getParent());
            assertSame(fixed.getComponent(1), checkbox(options, "Minimizable chat").getParent());
            assertTrue(fixed.isVisible() && SwingUtilities.isDescendingFrom(fixed, options.getComponent(4)));
            Container appearance = controls(settings, JComboBox.class)
                .filter(box -> box.getSelectedItem() instanceof OuterFrameConfig.Background).findFirst().orElseThrow()
                .getParent().getParent();
            assertEquals(4, appearance.getComponentCount());
            assertTrue(options.isVisible() && appearance.isVisible());
            JLabel general = controls(settings, JLabel.class)
                .filter(l -> "Fixed-style".equals(l.getText())).findFirst().orElseThrow();
            JButton button = controls(general.getParent(), JButton.class).findFirst().orElseThrow();
            button.doClick(0);
            assertFalse(fixed.isVisible());
            assertTrue(appearance.isVisible());
            button.doClick(0);
            assertTrue(fixed.isVisible());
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
            assertTooltip(scaleLabel, "Sizes in classic ratio", "100%: 765 × 503", "125%: 956 × 629", "250%: 1913 × 1258");
            assertEquals(List.of("Custom", "100%", "110%", "118%", "125%", "150%", "175%", "200%", "250%"),
                Arrays.stream(OuterFrameConfig.Preset.values()).map(Object::toString).collect(Collectors.toList()));
            if (n == 0)
            {
                assertEquals(initialPreset, scale.getSelectedItem());
            }
            else
            {
                // Reopening the settings panel restores the saved enum key.
                assertEquals("XL", manager.getConfiguration(GROUP, "frameScale"));
                assertEquals(OuterFrameConfig.Preset.XL, scale.getSelectedItem());
                assertEquals(OuterFrameConfig.Preset.XL, config.preset());
                scale.setSelectedItem(initialPreset);
                assertEquals(initialPreset, config.preset());
                assertEquals(initialPreset.name(), manager.getConfiguration(GROUP, "frameScale"));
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
                scale.setSelectedItem(OuterFrameConfig.Preset.XL);
                assertEquals(OuterFrameConfig.Preset.XL, config.preset());
                assertEquals("XL", manager.getConfiguration(GROUP, "frameScale"));
            }
            muxer.popState();
        }
    }

    /** The boxes take small numbers, so the plugin can turn them into the lowest size. */
    private static void checkCustomSize(Component row, OuterFrameConfig config) throws Exception
    {
        assertTooltip(controls(row, JLabel.class).filter(l -> "Custom size".equals(l.getText())).findFirst().orElseThrow(),
            "Set Frame size to Custom to use this", "Lowest: 765 × 503", "Fixed-style only uses the first number");
        List<JSpinner> boxes = controls(row, JSpinner.class).collect(Collectors.toList());
        assertEquals(2, boxes.size());
        java.awt.Dimension before = config.customSize();
        for (int typed : new int[]{1, 502, 764, 765, 2000})
        {
            for (JSpinner box : boxes)
            {
                controls(box, JFormattedTextField.class).findFirst().orElseThrow().setText(String.valueOf(typed));
                box.commitEdit();
            }
            assertEquals(new java.awt.Dimension(typed, typed), config.customSize());
        }
        boxes.get(0).setValue(before.width);
        boxes.get(1).setValue(before.height);
        assertEquals(before, config.customSize());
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
            assertEquals("New players", OuterFrameConfig.Preset.CUSTOM, config.preset());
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
        assertEquals(existing ? "ARROWS" : null, manager.getConfiguration(GROUP, "routeStyle"));
        assertEquals(existing ? "SMALL" : "CUSTOM", config.preset().name());
        assertEquals(existing ? OuterFrameConfig.FrameStyle.FIXED_STYLE : OuterFrameConfig.FrameStyle.NATIVE,
            config.frameStyle());
        assertEquals(existing ? 302 : 0, config.dx());
        assertEquals(existing ? -150 : 0, config.dy());
        assertEquals(!existing, config.largeBank());
        assertEquals(existing ? "0.123,0.345,0.555,0.444" : null, manager.getConfiguration(GROUP, "fullMapBounds"));
        assertEquals(existing ? "true" : null, manager.getConfiguration(GROUP, "mapLocked"));
        assertEquals(existing ? "923x357" : null, manager.getConfiguration(GROUP, "mapBottomSize"));
        assertEquals(existing ? "true" : null, manager.getConfiguration(GROUP, "lockMapSize"));
        assertEquals(existing ? "583" : null, manager.getConfiguration(GROUP, "customMapWidth"));
        assertEquals(existing ? "503" : null, manager.getConfiguration(GROUP, "customMapHeight"));
        manager.setDefaultConfiguration(config, true);
        OuterFrameConfig defaults = new OuterFrameConfig() {};
        for (Method method : OuterFrameConfig.class.getMethods())
        {
            ConfigItem item = method.getAnnotation(ConfigItem.class);
            if (item == null)
            {
                continue;
            }
            if (List.of("sizeSpacing", "scaleSpacing").contains(item.keyName()))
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

    private static final Map<String, Integer> SCALES = Map.ofEntries(Map.entry("CLASSIC", 100), Map.entry("SMALL", 110),
        Map.entry("PROPORTIONAL", 118), Map.entry("ROOMY", 125), Map.entry("MEDIUM", 150), Map.entry("LARGE", 175),
        Map.entry("DOUBLE", 200), Map.entry("XL", 250), Map.entry("TRIPLE", 300), Map.entry("QUAD", 400), Map.entry("CUSTOM", 137));

    /** What RuneLite does when a profile is opened, at startup and on a switch. */
    private static OuterFrameConfig load(OuterFramePlugin plugin, ConfigManager manager)
    {
        OuterFrameConfig config = plugin.provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        return config;
    }

    @Test
    public void fixedStylePlayersKeepTheirScaleOnce() throws Exception
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        for (boolean styled : new boolean[]{false, true}) // The earliest versions only had Fixed-style.
        for (boolean filled : new boolean[]{false, true}) // RuneLite can fill in new defaults first on a profile switch.
        for (Map.Entry<String, Integer> old : SCALES.entrySet())
        {
            ConfigManager manager = newProfile();
            if (styled) manager.setConfiguration(GROUP, "frameStyle", "FIXED_STYLE");
            manager.setConfiguration(GROUP, "gameSize", "1500x700");
            if (filled) manager.setConfiguration(GROUP, "frameScale", "CUSTOM");
            manager.setConfiguration(GROUP, "preset", old.getKey());
            manager.setConfiguration(GROUP, "percent", "137");
            boolean listed = old.getValue() <= 250 && old.getValue() != 137;
            for (int start = 0; start < 2; start++)
            {
                OuterFrameConfig config = load(plugin, manager);
                assertEquals(OuterFrameConfig.FrameStyle.FIXED_STYLE, config.frameStyle());
                assertEquals(old.getKey(), (int) old.getValue(), ScalePlan.request(config));
                assertEquals(!listed, config.preset() == OuterFrameConfig.Preset.CUSTOM);
                // A listed percentage leaves the size of the other styles alone.
                if (listed) assertEquals(new java.awt.Dimension(1500, 700), config.customSize());
                assertNull(manager.getConfiguration(GROUP, "preset"));
            }
            // Later choices stay.
            manager.setConfiguration(GROUP, "frameScale", "CUSTOM");
            manager.setConfiguration(GROUP, "customSize", "1530x1006");
            assertEquals(200, ScalePlan.request(load(plugin, manager)));
        }
    }

    @Test
    public void everyCustomScaleKeepsItsSize() throws Exception
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        for (int percent = 90; percent <= 410; percent++)
        {
            ConfigManager manager = newProfile();
            manager.setConfiguration(GROUP, "frameStyle", "FIXED_STYLE");
            manager.setConfiguration(GROUP, "gameSize", "1024x673");
            manager.setConfiguration(GROUP, "preset", "CUSTOM");
            manager.setConfiguration(GROUP, "percent", percent);
            assertEquals(Math.max(100, Math.min(400, percent)), ScalePlan.request(load(plugin, manager)));
        }
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "preset", "CUSTOM");
        assertEquals("Without a saved percentage", 118, ScalePlan.request(load(plugin, manager)));
    }

    @Test
    public void everyoneElseKeepsTheirSizeAsCustom() throws Exception
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        for (String style : List.of("NATIVE", "CLEAR_VIEW", "FULL_VIEW", "FIXED_STYLE"))
        for (boolean filled : new boolean[]{false, true}) // RuneLite can fill in new defaults first on a profile switch.
        for (String scale : List.of("CLASSIC", "DOUBLE", "CUSTOM", "AUTO", "")) // Some test builds emptied it.
        {
            if ("FIXED_STYLE".equals(style) && !"AUTO".equals(scale) && !scale.isEmpty()) continue;
            ConfigManager manager = newProfile();
            if (filled) manager.setConfiguration(GROUP, "frameScale", "CUSTOM");
            manager.setConfiguration(GROUP, "frameStyle", style);
            manager.setConfiguration(GROUP, "gameSize", "CLEAR_VIEW".equals(style) ? "1323x870" : "1530x1006"); // Without the controls.
            manager.setConfiguration(GROUP, "preset", scale);
            manager.setConfiguration(GROUP, "percent", "137");
            for (String next : List.of(style, "FIXED_STYLE", "CLEAR_VIEW", "NATIVE", "FIXED_STYLE"))
            {
                manager.setConfiguration(GROUP, "frameStyle", next);
                OuterFrameConfig config = load(plugin, manager);
                assertEquals(OuterFrameConfig.Preset.CUSTOM, config.preset());
                assertEquals(new java.awt.Dimension(1530, 1006), config.customSize());
                assertEquals(200, ScalePlan.request(config));
            }
        }
        for (String scale : new String[]{null, "OFF"})
        {
            ConfigManager manager = newProfile();
            if (scale != null) manager.setConfiguration(GROUP, "preset", scale);
            for (int start = 0; start < 2; start++)
            {
                OuterFrameConfig config = load(plugin, manager);
                assertEquals(OuterFrameConfig.FrameStyle.NATIVE, config.frameStyle());
                assertEquals(OuterFrameConfig.Preset.CUSTOM, config.preset());
                assertEquals(new java.awt.Dimension(956, 629), config.customSize());
            }
            // A style from a test build that this version doesn't have opens in Native.
            manager.setConfiguration(GROUP, "frameStyle", "RETIRED_STYLE");
            assertEquals(OuterFrameConfig.FrameStyle.NATIVE, load(plugin, manager).frameStyle());
        }
    }

    @Test
    public void keepClassicRatioLeavesItsHeightBehindOnce() throws Exception
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        for (String style : List.of("NATIVE", "CLEAR_VIEW", "FULL_VIEW", "FIXED_STYLE"))
        for (boolean locked : new boolean[]{false, true})
        for (int width : new int[]{300, 765, 842, 956, 1024, 1237, 1913, 2600})
        {
            ConfigManager manager = newProfile();
            manager.setConfiguration(GROUP, "frameStyle", style);
            manager.setConfiguration(GROUP, "gameSize", width + "x900");
            manager.setConfiguration(GROUP, "keepClassicRatio", locked);
            manager.setConfiguration(GROUP, "preset", "AUTO");
            boolean added = "CLEAR_VIEW".equals(style);
            int before = added ? Math.max(765, width) + 207 : width, now = Math.max(765, before);
            java.awt.Dimension expected = locked ? new java.awt.Dimension(now, (int) Math.round(503.0 * now / 765))
                : new java.awt.Dimension(now, added ? 900 + 136 : 900);
            for (int start = 0; start < 2; start++)
            {
                OuterFrameConfig config = load(plugin, manager);
                assertEquals(expected, config.customSize());
                assertEquals("Nobody gets a percentage", OuterFrameConfig.Preset.CUSTOM, config.preset());
            }
            // Later choices stay.
            manager.setConfiguration(GROUP, "customSize", "1000x1000");
            assertEquals(new java.awt.Dimension(1000, 1000), load(plugin, manager).customSize());
        }
        // A Fixed-style player with both keeps the percentage.
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "frameStyle", "FIXED_STYLE");
        manager.setConfiguration(GROUP, "preset", "CUSTOM");
        manager.setConfiguration(GROUP, "percent", "137");
        manager.setConfiguration(GROUP, "keepClassicRatio", "true");
        assertEquals(137, ScalePlan.request(load(plugin, manager)));
    }

    @Test
    public void savedGameSizesKeepTheSameFrame() throws Exception
    {
        OuterFramePlugin plugin = new OuterFramePlugin();
        java.awt.Dimension smallest = new java.awt.Dimension(765 + 207, 503 + 136);
        for (String style : List.of("NATIVE", "CLEAR_VIEW", "FULL_VIEW", "FIXED_STYLE"))
        for (java.awt.Dimension saved : List.of(new java.awt.Dimension(1024, 673), new java.awt.Dimension(300, 200)))
        {
            ConfigManager manager = newProfile();
            manager.setConfiguration(GROUP, "frameStyle", style);
            manager.setConfiguration(GROUP, "gameSize", saved);
            manager.setConfiguration(GROUP, "preset", "CLASSIC");
            java.awt.Dimension expected = !"CLEAR_VIEW".equals(style)
                ? new java.awt.Dimension(Math.max(765, saved.width), Math.max(503, saved.height)) : saved.width < 765 ? smallest : new java.awt.Dimension(1024 + 207, 673 + 136);
            OuterFrameConfig config = plugin.provideConfig(manager);
            manager.setDefaultConfiguration(config, false);
            assertEquals(expected, config.customSize());
            // It's saved once. Restarts and other styles leave it alone.
            for (String next : List.of("CLEAR_VIEW", "FIXED_STYLE", "NATIVE"))
            {
                manager.setConfiguration(GROUP, "frameStyle", next);
                config = plugin.provideConfig(manager);
                manager.setDefaultConfiguration(config, false);
                assertEquals(expected, config.customSize());
            }
            assertEquals(saved, manager.getConfiguration(GROUP, "gameSize", java.awt.Dimension.class));
            // So does a smaller size that the player picks afterwards.
            manager.setConfiguration(GROUP, "frameStyle", "CLEAR_VIEW");
            manager.setConfiguration(GROUP, "customSize", "765x503");
            manager.setDefaultConfiguration(config, false);
            assertEquals(new java.awt.Dimension(765, 503), config.customSize());
            manager.setDefaultConfiguration(config, true);
            assertEquals("After Reset", new java.awt.Dimension(956, 629), config.customSize());
        }
    }

    @Test
    public void settingsFromTheRemovedMapStayInTheProfileAndChangeNothing() throws Exception
    {
        Map<String, String> saved = Map.ofEntries(Map.entry("localMapEnabled", "true"), Map.entry("pinMapStrip", "true"),
            Map.entry("mapSnap", "LEFT"), Map.entry("mapGap", "7"), Map.entry("mapSizing", "RETIRED_SIZE"),
            Map.entry("lockMapSize", "true"), Map.entry("mapHotkey", "77:128"), Map.entry("mapVerticalBounds", "14:37:400:330"),
            Map.entry("routeStyle", "ARROWS"), Map.entry("iconsOff", "BANK"), Map.entry("pinnedMapConsentV1", "true"));
        ConfigManager manager = newProfile();
        saved.forEach((key, value) -> manager.setConfiguration(GROUP, key, value));
        manager.setConfiguration(GROUP, "background", "WALNUT");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        assertEquals(OuterFrameConfig.Background.WALNUT, config.background());
        assertEquals(OuterFrameConfig.FrameStyle.NATIVE, config.frameStyle());
        manager.setDefaultConfiguration(config, true);
        assertEquals(OuterFrameConfig.Background.ESPRESSO, config.background());
        saved.forEach((key, value) -> assertEquals(key, value, manager.getConfiguration(GROUP, key)));
        assertNull(manager.getConfiguration(GROUP, "verticalMap"));
    }

    @Test
    public void everySettingIsShownInItsSection()
    {
        OuterFrameConfig defaults = new OuterFrameConfig() {};
        ConfigManager manager = mock(ConfigManager.class);
        when(manager.getConfigDescriptor(defaults)).thenCallRealMethod();
        ConfigDescriptor desc = manager.getConfigDescriptor(defaults);
        assertEquals(GROUP, desc.getGroup().value());
        List<String> sections = desc.getSections().stream().map(section -> section.getSection().name()).collect(Collectors.toList());
        assertEquals(List.of("Fixed-style", "Position & Appearance"), sections);
        assertFalse(desc.getSections().stream().anyMatch(section -> section.getSection().closedByDefault()));
        Map<String, List<String>> shown = desc.getItems().stream().map(field -> field.getItem()).filter(item -> !item.hidden())
            .collect(Collectors.groupingBy(ConfigItem::section, Collectors.mapping(ConfigItem::keyName, Collectors.toList())));
        assertEquals(Map.of(
            "", List.of("frameStyle", "frameScale", "customSize", "sizeSpacing"),
            "fixedSettings", List.of("largeBank", "allowChatMinimization"),
            "appearance", List.of("dx", "dy", "scaleSpacing", "background")), shown);
        assertFalse(desc.getItems().stream().anyMatch(field -> field.getItem().hidden()));
    }

    @Test public void cogOpensOnFreshProfile() throws Exception { open(false); }
    @Test public void cogPreservesExistingPreferencesAndRepairsMissingDefaults() throws Exception { open(true); }
    @Test public void cogOpensOnProfileWithoutBackground() throws Exception { open(true, "background"); }
    @Test public void cogOpensWithoutScale() throws Exception { open(false, "frameScale"); }
    @Test public void cogOpensWithoutAnyDropdowns() throws Exception { open(false, "frameScale", "background"); }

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
        manager.setConfiguration(GROUP, "frameScale", "XL");
        manager.setConfiguration(GROUP, "background", "WALNUT");
        bus.register(plugin);
        try
        {
            for (int typed : new int[]{1, 0, 400, 503, 764, 765, 900})
            {
                manager.setConfiguration(GROUP, "customSize", typed + "x" + typed);
                assertEquals(new java.awt.Dimension(Math.max(765, typed), Math.max(503, typed)), config.customSize());
            }
            manager.setConfiguration(GROUP, "customSize", "1x900");
            assertEquals("Only the low number changes", "765x900", manager.getConfiguration(GROUP, "customSize"));
            manager.unsetConfiguration(GROUP, "background");
            assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
            manager.setConfiguration(GROUP, "background", "UNKNOWN_COLOR");
            assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
            assertEquals("XL", manager.getConfiguration(GROUP, "frameScale"));
            manager.unsetConfiguration(GROUP, "frameScale");
            assertEquals("CUSTOM", manager.getConfiguration(GROUP, "frameScale"));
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
        manager.setConfiguration(GROUP, "frameScale", "XL");
        manager.setConfiguration(GROUP, "background", "SAND");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        assertEquals(OuterFrameConfig.Preset.XL, config.preset());
        assertEquals(OuterFrameConfig.Background.SAND, config.background());
    }

    @Test
    public void invalidDropdownsRecoverWithoutResettingValidChoices() throws Exception
    {
        ConfigManager manager = newProfile();
        OuterFramePlugin plugin = new OuterFramePlugin();
        manager.setConfiguration(GROUP, "unknownOption", "true");
        manager.setConfiguration(GROUP, "frameScale", "UNKNOWN_SCALE");
        for (String old : List.of("black", "ESPRESSO ", "WALNUT_2", "Sand", "UNKNOWN", ""))
        {
            manager.setConfiguration(GROUP, "background", old);
            OuterFrameConfig config = plugin.provideConfig(manager);
            assertEquals(OuterFrameConfig.Background.ESPRESSO, config.background());
            assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
            assertEquals("CUSTOM", manager.getConfiguration(GROUP, "frameScale"));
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

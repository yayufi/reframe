package com.outerframe;

import com.google.gson.Gson;
import com.google.inject.Guice;
import com.outerframe.OuterFrameConfig.FrameStyle;
import com.outerframe.OuterFrameConfig.PanelBackground;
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
import java.util.concurrent.ScheduledExecutorService;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.inject.Provider;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.JToolTip;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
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

    private static String renderedTooltip(JLabel label) throws javax.swing.text.BadLocationException
    {
        JToolTip tip = label.createToolTip();
        tip.setTipText(label.getToolTipText());
        View html = (View) tip.getClientProperty(BasicHTML.propertyKey);
        assertNotNull(html);
        return html.getDocument().getText(0, html.getDocument().getLength());
    }

    private static List<JButton> openSections(Component settings)
    {
        List<JButton> sections = controls(settings, JButton.class)
            .filter(b -> "Expand".equals(b.getToolTipText())).collect(Collectors.toList());
        assertEquals(3, sections.size());
        List<String> titles = List.of("Fixed-style Options", "Map Options", "Overlay Panels");
        List<Container> groups = List.of(
            checkbox(settings, "Large bank").getParent().getParent(),
            checkbox(settings, "Use OSRS globe").getParent().getParent(),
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
        sections.get(1).doClick(0);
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

    private static void checkRouteNote(JLabel note)
    {
        // Exercise RuneLite's own hover handler. It changes the JLabel foreground,
        // so compare the rendered text, including the last line of instructions.
        assertNull(note.getToolTipText());
        note.setSize(note.getPreferredSize());
        int[] idle = labelPixels(note);
        assertTrue(Arrays.stream(idle).anyMatch(pixel -> (pixel >>> 24) != 0));
        int line = note.getWidth() * note.getFontMetrics(note.getFont()).getHeight();
        assertFalse("Leave a blank line below Default zoom",
            Arrays.stream(idle, 0, line).anyMatch(pixel -> (pixel >>> 24) != 0));
        note.dispatchEvent(new MouseEvent(note, MouseEvent.MOUSE_ENTERED, 0L, 0, 1, 1, 0, false));
        int[] hovered = labelPixels(note);
        note.dispatchEvent(new MouseEvent(note, MouseEvent.MOUSE_EXITED, 0L, 0, -1, -1, 0, false));
        assertArrayEquals("Note changed on hover", idle, hovered);
        assertArrayEquals("Note changed on exit", idle, labelPixels(note));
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
            assertEquals(5, selected.size());
            assertTrue(selected.contains(config.background().name()));
            assertTrue(selected.contains(config.panelBackground().name()));
            assertTrue(selected.contains(config.preset().name()));
            assertTrue(selected.contains(config.frameStyle().name()));
            assertTrue(selected.contains(config.mapSizing().name()));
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
            assertEquals(12, rows.getComponentCount());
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
            checkSpacing(rows, 7, manager, "bankSpacing");
            JLabel combat = togglePanelOption(rows, 8, "Combat & XP bar", n != 0,
                "Shows boss and target HP above the game, with up to three recent skills.",
                "Click above the minimap to track one skill or Total XP.", "Hover for exact XP.",
                "The × clears XP from this bar.", "A ~ marks estimated HP.");
            String combatTip = renderedTooltip(combat);
            assertTrue(combatTip.contains("Combat & XP bar") && combatTip.contains("A ~ marks estimated HP."));
            assertEquals(n == 0, config.topPanel());
            assertEquals(n == 0, config.showVirtualLevels());
            togglePanelOption(rows, 9, OuterFrameConfig.SUBSETTING + "Transparent bar", n == 0,
                "without a stone frame", "top of the game");
            assertEquals(n != 0, config.transparentBar());
            JLabel virtual = togglePanelOption(rows, 10, OuterFrameConfig.SUBSETTING + "Show virtual levels", n == 0,
                "progress past level 99", "Skill priority stays the same");
            assertTrue(renderedTooltip(virtual).contains("Combat & XP bar"));
            JLabel duration = controls(rows.getComponent(11), JLabel.class)
                .filter(l -> (OuterFrameConfig.SUBSETTING + "XP display time").equals(l.getText())).findFirst().orElseThrow();
            assertTooltip(duration, "last XP gain", "seconds", "0 for no timeout", "Pinned skills and Total XP");
            JSpinner seconds = controls(duration.getParent(), JSpinner.class).findFirst().orElseThrow();
            Container timeRow = duration.getParent();
            timeRow.setSize(203, timeRow.getPreferredSize().height);
            timeRow.doLayout();
            assertTrue("XP label fits the narrow sidebar", duration.getWidth() >= duration.getMinimumSize().width);
            assertTrue("XP input fits the narrow sidebar", seconds.getWidth() > 0 && seconds.getX() + seconds.getWidth() <= 203);
            var field = ((JSpinner.DefaultEditor) seconds.getEditor()).getTextField();
            assertEquals(n == 0 ? 12 : 0, config.xpTimeout());
            assertEquals(config.xpTimeout(), seconds.getValue());
            assertTrue(field.getText().endsWith("s"));
            field.setText(n == 0 ? "0" : "45");
            seconds.commitEdit();
            assertEquals(n == 0 ? 0 : 45, config.xpTimeout());
            assertEquals(n == 0 ? "0" : "45", manager.getConfiguration(GROUP, "xpTimeout"));
            if (n == 0) assertNull(seconds.getPreviousValue());
            assertEquals(n == 1, config.showVirtualLevels());
            assertEquals(n == 0, config.topPanel());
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
            assertEquals(List.of("Off (map only)", "100% (native)", "110%", "118%", "125%", "150%", "175%", "200%", "250%", "300%", "400%", "Custom"),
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
            JCheckBox panelToggle = checkbox(settings, "Enable Docked Map");
            JLabel panelLabel = controls(panelToggle.getParent(), JLabel.class)
                .filter(l -> "Enable Docked Map".equals(l.getText())).findFirst().orElseThrow();
            assertTooltip(panelLabel, "margin beside the game", "active Frame size");
            String panelTip = panelLabel.getToolTipText().toLowerCase(Locale.ROOT);
            assertFalse(panelTip.contains("hotkey") || panelTip.contains("globe") || panelTip.contains("when off"));
            JLabel keyLabel = controls(settings, JLabel.class)
                .filter(l -> "Map hotkey".equals(l.getText())).findFirst().orElseThrow();
            assertTooltip(keyLabel, "default view", "close either view", "Ctrl+M");
            JButton key = controls(keyLabel.getParent(), JButton.class).findFirst().orElseThrow();
            Keybind ctrlM = new Keybind(KeyEvent.VK_M, KeyEvent.CTRL_DOWN_MASK);
            assertEquals(n == 0 ? Keybind.NOT_SET : ctrlM, config.mapHotkey());
            assertEquals(config.mapHotkey().toString(), key.getText());
            assertEquals(n == 1, panelToggle.isSelected());
            if (n == 0)
            {
                // Exercise the real key editor and its save-on-blur listener.
                KeyEvent press = new KeyEvent(key, KeyEvent.KEY_PRESSED, 1L,
                    KeyEvent.CTRL_DOWN_MASK, KeyEvent.VK_M, 'M')
                {
                    // Headless events lack the extended code supplied by the window system.
                    @Override public int getExtendedKeyCode() { return KeyEvent.VK_M; }
                };
                Arrays.stream(key.getKeyListeners()).forEach(l -> l.keyPressed(press));
                FocusEvent blur = new FocusEvent(key, FocusEvent.FOCUS_LOST);
                Arrays.stream(key.getFocusListeners()).forEach(l -> l.focusLost(blur));
                assertEquals(ctrlM, config.mapHotkey());
                assertEquals(ctrlM.toString(), key.getText());
            }
            assertTrue(panelToggle.getParent().getParent().isVisible());
            panelToggle.doClick(0);
            assertEquals(n == 0, config.showMapPanel());
            assertEquals(Boolean.toString(n == 0), manager.getConfiguration(GROUP, "pinMapStrip"));
            assertNull(manager.getConfiguration(GROUP, "showMapPanel"));
            assertEquals(n == 0, OuterFrameConfig.panelEnabled(config));
            assertEquals(n == 1, config.pinnedMap());
            if (n == 0)
            {
                OuterFrameConfig.Preset original = config.preset();
                assertTrue(OuterFrameConfig.panelEnabled(config));
                scale.setSelectedItem(OuterFrameConfig.Preset.OFF);
                assertEquals(OuterFrameConfig.Preset.OFF, config.preset());
                assertEquals("Off (map only)", scale.getSelectedItem().toString());
                assertTrue(config.showMapPanel());
                assertFalse(OuterFrameConfig.panelEnabled(config));
                scale.setSelectedItem(original);
                assertTrue(OuterFrameConfig.panelEnabled(config));
            }
            assertFalse(controls(settings, JLabel.class).anyMatch(l -> "Show in game".equals(l.getText())));
            JCheckBox vertical = checkbox(settings, "Portrait mode");
            JCheckBox invert = checkbox(settings, "Switch sides");
            JLabel portraitLabel = controls(vertical.getParent(), JLabel.class).findFirst().orElseThrow();
            JLabel oppositeLabel = controls(invert.getParent(), JLabel.class).findFirst().orElseThrow();
            assertTooltip(portraitLabel, "tall map on the left", "controls below", "wide map below the game");
            assertTooltip(oppositeLabel, "bottom to top", "in Portrait mode", "left to right", "saved Resizable positions");
            JLabel lockLabel = controls(settings, JLabel.class)
                .filter(l -> l.getText().endsWith(">Lock position and size")).findFirst().orElseThrow();
            assertTooltip(lockLabel, "Lock the position and size", "drag the map to pan");
            JCheckBox lock = checkbox(settings, lockLabel.getText());
            assertFalse(controls(settings, JLabel.class).anyMatch(label ->
                "Guard black margins".equals(label.getText()) || "Snap map now".equals(label.getText())
                    || "Lock map position".equals(label.getText()) || "Lock custom size".equals(label.getText())
                    || "Map position".equals(label.getText()) || "Custom width".equals(label.getText())
                    || "Custom height".equals(label.getText())));
            JLabel padding = controls(settings, JLabel.class)
                .filter(l -> "Dock padding".equals(l.getText())).findFirst().orElseThrow();
            var layoutSection = padding.getParent().getParent();
            sections.get(2).doClick(0);
            Container extras = checkbox(settings, "Left panel").getParent().getParent();
            assertTrue(extras.isVisible());
            assertEquals(5, extras.getComponentCount());
            togglePanelOption(extras, 0, "Left panel", n == 1, "Alt-drag overlays", "left of the game", "with or without a map");
            assertEquals(n == 0, config.leftPanel());
            assertEquals(n == 1, config.rightPanel());
            togglePanelOption(extras, 1, "Right panel", n == 1, "Alt-drag overlays", "right of the game", "with or without a map");
            assertEquals(n == 0, config.rightPanel());
            assertEquals(n == 1, config.bottomPanel());
            togglePanelOption(extras, 2, "Bottom panel", n == 1, "Alt-drag overlays", "below the game", "with or without a map");
            assertEquals(n == 0, config.bottomPanel());
            togglePanelOption(extras, 3, "Clear View Panel", n == 0, "borderless", "Clear View", "Fixed-style in Modern");
            assertEquals(n == 1, config.clearViewPanel());
            Component panelRow = extras.getComponent(4);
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
            assertEquals(n == 1, config.fillGap());
            assertSame(layoutSection.getComponent(11), padding.getParent());
            togglePanelOption(layoutSection, 12, OuterFrameConfig.SUBSETTING + "Fill padding", n == 1,
                "64 px", "210 px", "Compact and Fill to edge");
            assertEquals(n == 0, config.fillGap());
            togglePanelOption(layoutSection, 13, "Fill panel corners", n == 1,
                "stone compass", "Compact and Fill to edge", "Resizable");
            assertEquals(n == 0, config.fillPanelCorners());
            JSpinner gap = controls(padding.getParent(), JSpinner.class).findFirst().orElseThrow();
            assertEquals(n == 0 ? 0 : 52, config.mapGap());
            gap.setValue(n == 0 ? 52 : 0);
            assertEquals(n == 0 ? 52 : 0, config.mapGap());
            assertEquals(n == 1, vertical.isSelected());
            assertEquals(n == 1, invert.isSelected());
            assertEquals(n == 0 ? OuterFrameConfig.Snap.BOTTOM : OuterFrameConfig.Snap.RIGHT,
                OuterFrameConfig.Snap.from(config));
            if (n == 0)
            {
                invert.doClick(0);
                assertEquals(OuterFrameConfig.Snap.TOP, OuterFrameConfig.Snap.from(config));
                invert.doClick(0);
                vertical.doClick(0);
                assertEquals(OuterFrameConfig.Snap.LEFT, OuterFrameConfig.Snap.from(config));
                invert.doClick(0);
                assertEquals(OuterFrameConfig.Snap.RIGHT, OuterFrameConfig.Snap.from(config));
                assertEquals("true", manager.getConfiguration(GROUP, "verticalMap"));
                assertEquals("true", manager.getConfiguration(GROUP, "invertMapSide"));
            }
            JComboBox<?> sizing = controls(settings, JComboBox.class)
                .filter(box -> box.getSelectedItem() instanceof OuterFrameConfig.MapSizing).findFirst().orElseThrow();
            assertEquals(3, sizing.getItemCount());
            assertEquals(n == 0 ? OuterFrameConfig.MapSizing.FIT : OuterFrameConfig.MapSizing.CUSTOM, sizing.getSelectedItem());
            assertEquals("Resizable", OuterFrameConfig.MapSizing.CUSTOM.toString());
            for (OuterFrameConfig.MapSizing mode : OuterFrameConfig.MapSizing.values())
            {
                sizing.setSelectedItem(mode);
                assertEquals(mode, config.mapSizing());
                assertEquals(n == 0, config.leftPanel());
                assertEquals(n == 0, config.rightPanel());
                assertEquals(n == 0, config.bottomPanel());
                assertEquals(n == 0, config.fillGap());
                assertEquals(n == 0, config.fillPanelCorners());
                assertEquals(n == 0 ? 52 : 0, config.mapGap());
            }
            boolean wasLocked = config.lockMapSize();
            assertEquals(wasLocked, lock.isSelected());
            lock.doClick(0);
            assertEquals(!wasLocked, config.lockMapSize());
            lock.doClick(0);
            assertEquals(wasLocked, config.lockMapSize());
            var generalPanel = keyLabel.getParent().getParent();
            assertTrue(generalPanel.isVisible());
            assertEquals(16, generalPanel.getComponentCount());
            checkSpacing(generalPanel, 4, manager, "zoomSpacing");
            assertSame(generalPanel, layoutSection);
            assertSame(layoutSection, vertical.getParent().getParent());
            assertSame(layoutSection, invert.getParent().getParent());
            assertEquals(9, layoutSection.getComponentZOrder(vertical.getParent()));
            assertEquals(10, layoutSection.getComponentZOrder(invert.getParent()));
            assertSame(layoutSection.getComponent(14), sizing.getParent());
            assertTrue(controls(sizing.getParent(), JLabel.class)
                .anyMatch(l -> "Dock size".equals(l.getText())));
            assertSame(layoutSection.getComponent(15), lock.getParent());
            assertSame(layoutSection, panelToggle.getParent().getParent());
            assertEquals(8, layoutSection.getComponentZOrder(panelToggle.getParent()));
            assertFalse(controls(settings, JLabel.class).anyMatch(l -> "Include in screenshots".equals(l.getText())));
            assertNull(manager.getConfiguration(GROUP, "routeHeading"));
            JCheckBox minimize = checkbox(fixed, "Minimizable chat");
            assertEquals(n == 1, minimize.isSelected());
            minimize.doClick(0);
            assertEquals(n == 0, config.allowChatMinimization());
            JLabel globe = controls(settings, JLabel.class)
                .filter(l -> "Use OSRS globe".equals(l.getText())).findFirst().orElseThrow();
            JCheckBox shortcut = controls(globe.getParent(), JCheckBox.class).findFirst().orElseThrow();
            assertSame(generalPanel, globe.getParent().getParent());
            assertEquals(1, generalPanel.getComponentZOrder(keyLabel.getParent()));
            assertEquals(2, generalPanel.getComponentZOrder(globe.getParent()));
            JLabel zoom = controls(generalPanel, JLabel.class)
                .filter(l -> "Default zoom".equals(l.getText())).findFirst().orElseThrow();
            assertEquals(5, generalPanel.getComponentZOrder(zoom.getParent()));
            assertTooltip(zoom, "Reset Zoom", "Center Map", "1 is far out", "9 is close up");
            Container noteRow = (Container) generalPanel.getComponent(6);
            assertEquals(1, noteRow.getComponentCount());
            JLabel routeNote = (JLabel) noteRow.getComponent(0);
            assertTrue(noteRow.isVisible() && routeNote.isVisible());
            assertEquals("If using Shortest Path Plugin, Shift + left-click to set or clear a route.",
                routeNote.getText().replace("&nbsp;", "").replace("<br>", " ").replaceAll("<[^>]+>", "").trim());
            assertTrue(routeNote.getText().contains("<font color='#FF981F'>Shortest Path Plugin</font>"));
            assertTrue("Route note too wide for the narrow sidebar", routeNote.getPreferredSize().width <= 203);
            checkRouteNote(routeNote);
            assertNull(manager.getConfiguration(GROUP, "routeNote"));
            Container headingRow = (Container) generalPanel.getComponent(7);
            assertEquals(1, headingRow.getComponentCount());
            JLabel heading = (JLabel) headingRow.getComponent(0);
            assertTrue(headingRow.isVisible() && heading.isVisible());
            assertEquals("Docked Map", heading.getText().replace("&nbsp;", "").replaceAll("<[^>]+>", "").trim());
            assertTrue("Heading too wide for the narrow sidebar", heading.getPreferredSize().width <= 203);
            assertNull(manager.getConfiguration(GROUP, "dockHeading"));
            assertTooltip(globe, "Left-click the OSRS globe", "Right-click", "Floating World Map",
                "Fullscreen World Map", "Gauntlet", "Other globe actions stay unchanged");
            String fullScreenTitle = OuterFrameConfig.class.getMethod("fullScreenDefault").getAnnotation(ConfigItem.class).name();
            JLabel fullScreenLabel = controls(generalPanel, JLabel.class)
                .filter(l -> fullScreenTitle.equals(l.getText())).findFirst().orElseThrow();
            assertEquals("Open in fullscreen", fullScreenTitle);
            assertTrue("Fullscreen label too wide for the sidebar checkbox", fullScreenLabel.getPreferredSize().width <= 179);
            assertTooltip(fullScreenLabel, "whole game frame", "margins stay visible", "3D view",
                "panel button", "hotkey", "OSRS globe shortcut", "Fixed Mode", "Clear View");
            // Verify the title and the last shortcut both render in the tooltip.
            String rendered = renderedTooltip(fullScreenLabel);
            assertTrue(rendered.contains("Open in fullscreen") && rendered.contains("OSRS globe shortcut"));
            JCheckBox fullScreen = checkbox(generalPanel, fullScreenLabel.getText());
            assertEquals(3, generalPanel.getComponentZOrder(fullScreen.getParent()));
            assertEquals(n == 1, fullScreen.isSelected());
            assertEquals(n == 1, config.fullScreenDefault());
            fullScreen.doClick(0);
            assertEquals(n == 0, config.fullScreenDefault());
            assertEquals(n == 0, shortcut.isSelected());
            shortcut.doClick(0);
            assertEquals(n == 1, config.globeExpands());
            JLabel map = controls(settings, JLabel.class)
                .filter(l -> "Enable Reframe's Map".equals(l.getText())).findFirst().orElseThrow();
            assertSame(generalPanel, map.getParent().getParent());
            assertEquals(0, generalPanel.getComponentZOrder(map.getParent()));
            JCheckBox toggle = controls(map.getParent(), JCheckBox.class).findFirst().orElseThrow();
            assertEquals(n == 1, toggle.isSelected());
            // Exercise both directions through the actual cog with the plugin stopped.
            toggle.doClick(0);
            assertEquals(n == 0, config.pinnedMap());
            assertNull(manager.getConfiguration(GROUP, "pinnedMapConsentV1"));
            assertNull(manager.getConfiguration(GROUP, "pinnedMapRequested"));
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
        assertEquals(existing ? OuterFrameConfig.RouteStyle.ARROWS : OuterFrameConfig.RouteStyle.TILES, config.routeStyle());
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
        assertEquals(existing && !retiredAuto ? "SMALL" : "CLASSIC", config.preset().name());
        if (retiredAuto) assertEquals(137, config.percent());
        assertEquals(existing ? 302 : 0, config.dx());
        assertEquals(existing ? -150 : 0, config.dy());
        assertEquals(!existing, config.largeBank());
        assertEquals(existing ? "0.123,0.345,0.555,0.444" : null, manager.getConfiguration(GROUP, "fullMapBounds"));
        assertEquals(existing ? "true" : null, manager.getConfiguration(GROUP, "mapLocked"));
        assertEquals(existing ? "923x357" : null, manager.getConfiguration(GROUP, "mapBottomSize"));
        assertEquals(existing, config.lockMapSize());
        assertEquals(existing ? "583" : null, manager.getConfiguration(GROUP, "customMapWidth"));
        assertEquals(existing ? "503" : null, manager.getConfiguration(GROUP, "customMapHeight"));
        assertEquals(0, config.mapGap());
        assertEquals(45, config.xpTimeout());
        assertFalse(config.pinnedMap());
        assertEquals(OuterFrameConfig.Snap.RIGHT, OuterFrameConfig.Snap.from(config));
        manager.setDefaultConfiguration(config, true);
        OuterFrameConfig defaults = new OuterFrameConfig() {};
        for (Method method : OuterFrameConfig.class.getMethods())
        {
            ConfigItem item = method.getAnnotation(ConfigItem.class);
            if (item == null)
            {
                continue;
            }
            if (List.of("routeNote", "scaleSpacing", "bankSpacing", "zoomSpacing", "dockHeading").contains(item.keyName()))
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
    public void combatBarStartsOffAndKeepsTheValueSavedByAnEarlierVersion() throws Exception
    {
        ConfigManager manager = newProfile();
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        // RuneLite saves defaults to the profile, so 1.0.0 profiles already hold "true".
        assertEquals("false", manager.getConfiguration(GROUP, "topPanel"));
        assertFalse(config.topPanel());

        manager.setConfiguration(GROUP, "topPanel", "true");
        manager.setDefaultConfiguration(config, false);
        assertTrue(config.topPanel());
    }

    @Test
    public void savedPaddingAndSolidSelectionSurviveTheZeroGapDefault() throws Exception
    {
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "mapGap", "18");
        manager.setConfiguration(GROUP, "fillGap", "true");
        manager.setConfiguration(GROUP, "leftPanel", "true");
        manager.setConfiguration(GROUP, "topPanel", "true");
        manager.setConfiguration(GROUP, "background", "WALNUT");
        manager.setConfiguration(GROUP, "unknownOption", "true");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        assertEquals(18, config.mapGap());
        assertTrue(config.fillGap());
        assertTrue(config.leftPanel());
        assertTrue(config.topPanel());
        assertTrue(config.showVirtualLevels());
        assertEquals(12, config.xpTimeout());
        assertFalse(config.rightPanel());
        assertFalse(config.bottomPanel());
        assertEquals(OuterFrameConfig.Background.WALNUT, config.background());
        manager.setDefaultConfiguration(config, true);
        assertEquals(0, config.mapGap());
        assertFalse(config.fillGap());
        assertFalse(config.topPanel());
        assertFalse(config.leftPanel());
        assertEquals(OuterFrameConfig.Background.ESPRESSO, config.background());
    }

    @Test
    public void userPaddingAndLockSurviveUpgradeAndOrientationBoundsResetIndependently() throws Exception
    {
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "mapSnap", "LEFT");
        manager.setConfiguration(GROUP, "mapGap", "48");
        manager.setConfiguration(GROUP, "mapSizing", "CUSTOM");
        manager.setConfiguration(GROUP, "topPanel", "false");
        manager.setConfiguration(GROUP, "showVirtualLevels", "false");
        manager.setConfiguration(GROUP, "xpTimeout", "0");
        manager.setConfiguration(GROUP, "rightPanel", "true");
        manager.setConfiguration(GROUP, "bottomPanel", "true");
        manager.setConfiguration(GROUP, "lockMapSize", "true");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        assertTrue(config.verticalMap());
        assertFalse(config.invertMapSide());
        assertEquals(48, config.mapGap());
        assertEquals(OuterFrameConfig.MapSizing.CUSTOM, config.mapSizing());
        assertTrue(config.rightPanel());
        assertTrue(config.bottomPanel());
        assertFalse(config.showVirtualLevels());
        assertEquals(0, config.xpTimeout());
        assertFalse(config.topPanel());
        assertFalse(config.leftPanel());
        assertFalse(config.fillGap());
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
        assertFalse(config.topPanel());
        assertTrue(config.showVirtualLevels());
        assertEquals(12, config.xpTimeout());
        assertFalse(config.rightPanel());
        assertFalse(config.bottomPanel());
        assertEquals("", config.mapVerticalBounds());
    }

    @Test
    public void localMapHasOneVisibleSwitchAndNoExternalServiceWarning() throws Exception
    {
        ConfigManager manager = newProfile();
        manager.setConfiguration(GROUP, "pinnedMap", "true");
        OuterFrameConfig config = manager.getConfig(OuterFrameConfig.class);
        manager.setDefaultConfiguration(config, false);
        assertFalse(config.pinnedMap());
        assertEquals("true", manager.getConfiguration(GROUP, "pinnedMap"));
        ConfigItem item = OuterFrameConfig.class.getMethod("pinnedMap").getAnnotation(ConfigItem.class);
        assertFalse(item.hidden());
        assertEquals(OuterFrameConfig.MAP_OPT_IN, item.keyName());
        assertEquals("Enable Reframe's Map", item.name());
        assertTrue(item.warning().isEmpty());
        assertTrue(item.description().contains("game data on this client"));
    }

    @Test public void cogOpensOnFreshProfile() throws Exception { open(false); }
    @Test public void cogOpensAfterProvisioningRepairsRetiredAutoToNative() throws Exception { openProfile(true, true); }
    @Test public void cogPreservesExistingPreferencesAndRepairsMissingDefaults() throws Exception { open(true); }
    @Test public void cogOpensOnProfileWithoutBackground() throws Exception { open(true, "background"); }
    @Test public void cogOpensWithoutScale() throws Exception { open(false, "preset"); }
    @Test public void cogOpensWithoutPanelSize() throws Exception { open(true, "mapSizing"); }
    @Test public void cogOpensWithoutAnyDropdowns() throws Exception { open(false, "preset", "frameStyle", "mapSizing", "background", "panelBackground"); }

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
        manager.setConfiguration(GROUP, "mapSizing", "CUSTOM");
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
            assertEquals("CUSTOM", manager.getConfiguration(GROUP, "mapSizing"));
            manager.unsetConfiguration(GROUP, "preset");
            manager.unsetConfiguration(GROUP, "mapSizing");
            assertEquals("CLASSIC", manager.getConfiguration(GROUP, "preset"));
            assertEquals("FIT", manager.getConfiguration(GROUP, "mapSizing"));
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
        manager.setConfiguration(GROUP, "mapSizing", "CUSTOM");
        OuterFrameConfig config = new OuterFramePlugin().provideConfig(manager);
        assertEquals(OuterFrameConfig.Preset.CUSTOM, config.preset());
        assertEquals(137, config.percent());
        assertEquals(OuterFrameConfig.Background.SAND, config.background());
        assertEquals(PanelBackground.ESPRESSO, config.panelBackground());
        assertEquals("false", manager.getConfiguration(GROUP, "panelStone")); // Retired private preference
        assertEquals(OuterFrameConfig.MapSizing.CUSTOM, config.mapSizing());
    }

    @Test
    public void invalidDropdownsRecoverWithoutResettingValidChoices() throws Exception
    {
        ConfigManager manager = newProfile();
        OuterFramePlugin plugin = new OuterFramePlugin();
        manager.setConfiguration(GROUP, "unknownOption", "true");
        manager.setConfiguration(GROUP, "preset", "UNKNOWN_SCALE");
        manager.setConfiguration(GROUP, "mapSizing", "UNKNOWN_SIZE");
        for (String old : List.of("black", "ESPRESSO ", "WALNUT_2", "Sand", "UNKNOWN", ""))
        {
            manager.setConfiguration(GROUP, "background", old);
            OuterFrameConfig config = plugin.provideConfig(manager);
            assertEquals(OuterFrameConfig.Background.ESPRESSO, config.background());
            assertEquals("ESPRESSO", manager.getConfiguration(GROUP, "background"));
            assertEquals("CLASSIC", manager.getConfiguration(GROUP, "preset"));
            assertEquals("FIT", manager.getConfiguration(GROUP, "mapSizing"));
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

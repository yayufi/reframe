package com.outerframe;

import com.google.inject.Guice;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.util.Arrays;
import java.util.concurrent.FutureTask;
import java.util.stream.Stream;
import javax.swing.JCheckBox;
import javax.swing.JSpinner;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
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
import static org.mockito.Mockito.mock;

public class GameSizeSettingsTest
{
    @Rule public TemporaryFolder scratch = new TemporaryFolder();
    private final OuterFramePlugin plugin = new OuterFramePlugin();
    private final EventBus bus = new EventBus();
    private ConfigManager manager;
    private OuterFrameConfig config;
    private JSpinner width, height;
    private JCheckBox lock;
    private MultiplexingPluginPanel panels;

    private void setup() throws Exception
    {
        manager = SettingsCogTest.newProfile(scratch.newFile(), bus);
        manager.setConfiguration("outerframe", "frameStyle", "NATIVE");
        manager.setConfiguration("outerframe", "preset", "ROOMY");
        config = plugin.provideConfig(manager);
        manager.setDefaultConfiguration(config, false);
        Guice.createInjector(b -> {
            b.bind(PluginManager.class).toInstance(mock(PluginManager.class));
            b.bind(ConfigManager.class).toInstance(manager);
            b.bind(Client.class).toInstance(mock(Client.class));
            b.bind(ClientThread.class).toInstance(mock(ClientThread.class));
            b.bind(OverlayManager.class).toInstance(mock(OverlayManager.class));
            b.bind(MouseManager.class).toInstance(mock(MouseManager.class));
            b.bind(OuterFrameConfig.class).toInstance(config);
        }).injectMembers(plugin);
        bus.register(plugin);
        onPanel(() -> {
            panels = SettingsCogTest.pluginList(plugin, manager, bus);
            open();
        });
    }

    private static Stream<Component> children(Component root)
    {
        return root instanceof Container ? Stream.concat(Stream.of(root),
            Arrays.stream(((Container) root).getComponents()).flatMap(GameSizeSettingsTest::children))
            : Stream.of(root);
    }

    private void open()
    {
        Component panel = SettingsCogTest.openCog(panels);
        JSpinner[] fields = children(panel).filter(JSpinner.class::isInstance).toArray(JSpinner[]::new);
        width = fields[0];
        height = fields[1];
        lock = (JCheckBox) children(panel).filter(JCheckBox.class::isInstance).findFirst().orElseThrow();
    }

    private interface Action { void run() throws Exception; }

    private static void onPanel(Action action) throws Exception
    {
        FutureTask<Void> task = new FutureTask<>(() -> { action.run(); return null; });
        EventQueue.invokeAndWait(task);
        task.get();
    }

    private void enter(JSpinner field, int number) throws Exception
    {
        JSpinner.DefaultEditor editor = (JSpinner.DefaultEditor) field.getEditor();
        onPanel(() -> {
            editor.getTextField().setText(Integer.toString(number));
            field.commitEdit();
        });
    }

    private void check(int w, int h) throws Exception
    {
        EventQueue.invokeAndWait(() -> {
            assertEquals(w, width.getValue());
            assertEquals(h, height.getValue());
            assertEquals(new Dimension(w, h), config.gameSize());
            assertEquals(w + "x" + h, manager.getConfiguration("outerframe", "gameSize"));
        });
    }

    private void checkGame(int w, int h)
    {
        Dimension view = new Dimension(1920, 1080);
        Frame frame = PanelLayout.fitModern(view, view, config);
        assertEquals(new Dimension(w, h), new Dimension(frame.width, frame.height));
    }

    @Test public void lockedHeightIsRememberedAcrossEditsAndReopeningTheCog() throws Exception
    {
        setup();
        check(956, 629);
        assertFalse(config.keepClassicRatio());
        assertEquals(125, config.interfaceScale());
        enter(width, 997);
        enter(height, 900);
        check(997, 900);
        checkGame(997, 900);
        onPanel(() -> lock.doClick(0));
        check(997, 900);
        checkGame(997, 656);
        enter(height, 700);
        check(997, 700);
        checkGame(997, 656);
        enter(width, 1100);
        check(1100, 700);
        checkGame(1100, 723);
        onPanel(() -> { panels.popState(); open(); });
        assertTrue(config.keepClassicRatio());
        check(1100, 700);
        checkGame(1100, 723);
        manager.setConfiguration("outerframe", "interfaceScale", 177);
        checkGame(1100, 723);
        onPanel(() -> lock.doClick(0));
        check(1100, 700);
        checkGame(1100, 700);
        assertEquals(177, config.interfaceScale());
        assertEquals("ROOMY", manager.getConfiguration("outerframe", "preset"));
    }

    @Test public void belowMinimumAndResetKeepTheCogUsable() throws Exception
    {
        setup();
        enter(width, 5);
        checkGame(765, 629);
        enter(height, 720);
        checkGame(765, 720);
        enter(height, 0);
        checkGame(765, 503);
        enter(width, 1120);
        onPanel(() -> {
            lock.doClick(0);
            manager.setDefaultConfiguration(config, true);
            panels.popState();
            open();
        });
        check(765, 503);
        assertEquals(100, config.interfaceScale());
        assertFalse(config.keepClassicRatio());
    }

    @Test public void loadingASavedProfileKeepsTheEnteredHeightWhileLocked() throws Exception
    {
        ConfigManager manager = SettingsCogTest.newProfile(scratch.newFile(), bus);
        manager.setConfiguration("outerframe", "keepClassicRatio", true);
        manager.setConfiguration("outerframe", "gameSize", "1100x900");
        manager.setConfiguration("outerframe", "panelBackground", "STONE");
        for (int i = 0; i < 2; i++)
        {
            config = plugin.provideConfig(manager);
            assertTrue(config.keepClassicRatio());
            assertEquals(new Dimension(1100, 900), config.gameSize());
            assertEquals(OuterFrameConfig.PanelBackground.STONE, config.panelBackground());
            checkGame(1100, 723);
        }
        manager.setConfiguration("outerframe", "keepClassicRatio", false);
        checkGame(1100, 900);
    }

    @Test public void savedCustomAndOffProfilesMigrateOnlyOnce() throws Exception
    {
        ConfigManager manager = SettingsCogTest.newProfile(scratch.newFile(), bus);
        manager.setConfiguration("outerframe", "preset", "CUSTOM");
        manager.setConfiguration("outerframe", "percent", 137);
        OuterFrameConfig c = plugin.provideConfig(manager);
        assertEquals(137, c.interfaceScale());
        assertEquals(new Dimension(1048, 689), c.gameSize());
        manager.setConfiguration("outerframe", "keepClassicRatio", false);
        manager.setConfiguration("outerframe", "gameSize", "1100x700");
        assertEquals(new Dimension(1100, 700), plugin.provideConfig(manager).gameSize());
        ConfigManager other = SettingsCogTest.newProfile(scratch.newFile(), bus);
        other.setConfiguration("outerframe", "preset", "OFF");
        assertEquals(OuterFrameConfig.FrameStyle.OFF, plugin.provideConfig(other).frameStyle());
        other.setConfiguration("outerframe", "frameStyle", "NATIVE");
        assertEquals(OuterFrameConfig.FrameStyle.NATIVE, plugin.provideConfig(other).frameStyle());
        assertEquals(new Dimension(1100, 700), plugin.provideConfig(manager).gameSize());
        assertEquals("137", manager.getConfiguration("outerframe", "percent"));
    }
}

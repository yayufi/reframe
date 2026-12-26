package com.outerframe;

import com.google.inject.Guice;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Container;
import java.awt.EventQueue;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.plugins.statusbars.StatusBarsPlugin;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.stretchedmode.StretchedModeConfig;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Exercise the plugin lifecycle with real layout and scaling logic on mock game widgets. */
public class FrameModesTest
{
    private final LayoutTest.Scene scene = new LayoutTest.Scene();
    private final OverlayManager overlays = mock(OverlayManager.class);
    private final Client client = scene.client;
    private final ConfigManager configs = mock(ConfigManager.class);
    private final OuterFrameConfig config = mock(OuterFrameConfig.class);
    private final OuterFramePlugin plugin = new OuterFramePlugin();

    @Before public void setup()
    {
        ClientThread thread = mock(ClientThread.class);
        doAnswer(i -> {
            ((Runnable) i.getArgument(0)).run();
            return null;
        }).when(thread).invokeLater(any(Runnable.class));
        StretchedModeConfig stretch = mock(StretchedModeConfig.class);
        when(configs.getConfig(StretchedModeConfig.class)).thenReturn(stretch);
        Guice.createInjector(b -> {
            b.bind(PluginManager.class).toProvider(() -> mock(PluginManager.class));
            b.bind(ConfigManager.class).toProvider(() -> configs);
            b.bind(Client.class).toProvider(() -> client);
            b.bind(ClientThread.class).toProvider(() -> thread);
            b.bind(OverlayManager.class).toProvider(() -> overlays);
            b.bind(MouseManager.class).toProvider(() -> mock(MouseManager.class));
            b.bind(OuterFrameConfig.class).toInstance(config);
        }).injectMembers(plugin);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.FIXED_STYLE);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.OFF);
        plugin.startUp();
    }

    @After public void stop() throws Exception
    {
        plugin.shutDown();
        flush();
    }

    private void flush() throws Exception
    {
        EventQueue.invokeAndWait(() -> {});
    }

    private void render() throws Exception
    {
        plugin.onBeforeRender(new BeforeRender());
        flush();
    }

    private void change(String key) throws Exception
    {
        ConfigChanged event = new ConfigChanged();
        event.setGroup(OuterFrameConfig.GROUP);
        event.setKey(key);
        plugin.onConfigChanged(event);
        flush();
        render();
    }

    @Test public void togglingOverlayPanelsNeverChangesTheGameDimensions() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        change("preset");
        int startLeft = scene.game.left;
        int startTop = scene.game.top;
        when(config.leftPanel()).thenReturn(true);
        change("leftPanel");
        assertEquals(startLeft + 105, scene.game.left);
        when(config.rightPanel()).thenReturn(true);
        change("rightPanel");
        assertEquals(startLeft, scene.game.left);
        when(config.bottomPanel()).thenReturn(true);
        change("bottomPanel");
        assertEquals(startLeft, scene.game.left);
        assertEquals(startTop - 55, scene.game.top);
        assertEquals(765, scene.game.width);
        assertEquals(503, scene.game.height);
    }

    @Test public void headerToggleRepositionsFrameAndRestoresItWithoutRestarting() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        change("preset");
        int x = scene.game.left, y = scene.game.top;
        when(config.header()).thenReturn(true);
        change("header");
        assertEquals(x, scene.game.left);
        assertEquals(y + 16, scene.game.top);
        assertEquals(503, scene.game.height);
        when(config.header()).thenReturn(false);
        change("header");
        assertEquals(y, scene.game.top);
    }

    @Test public void overlayPanelsCenterAsAGroup() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.rightPanel()).thenReturn(true);
        when(config.bottomPanel()).thenReturn(true);
        change("preset");
        int left = (1647 - 975) / 2, top = (1008 - 613) / 2;
        assertEquals(left, scene.game.left);
        assertEquals(top, scene.game.top);
        when(config.leftPanel()).thenReturn(true);
        change("leftPanel");
        assertEquals((1647 - 765) / 2, scene.game.left);
        assertEquals(top, scene.game.top);
    }

    @Test public void backgroundTracksTheProfileWithoutChangingScale() throws Exception
    {
        ArgumentCaptor<MarginOverlay> captor = ArgumentCaptor.forClass(MarginOverlay.class);
        verify(overlays).add(captor.capture());
        MarginOverlay overlay = captor.getValue();
        render();
        assertEquals(0, corner(overlay));
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.background()).thenReturn(OuterFrameConfig.Background.BLACK);
        change("preset");
        assertEquals(Color.BLACK.getRGB(), corner(overlay));
        int top = scene.game.top;
        for (OuterFrameConfig.Background solid : new OuterFrameConfig.Background[]{
            OuterFrameConfig.Background.ESPRESSO, OuterFrameConfig.Background.WALNUT, OuterFrameConfig.Background.SAND})
        {
            when(config.background()).thenReturn(solid);
            change(OuterFrameConfig.BACKGROUND);
            assertEquals(solid.color.getRGB(), corner(overlay));
            change("unknownOption"); // Unrelated settings must leave the selected color intact.
            assertEquals(solid.color.getRGB(), corner(overlay));
        }
        when(config.background()).thenReturn(null);
        change(OuterFrameConfig.BACKGROUND);
        assertEquals(OuterFrameConfig.Background.ESPRESSO.color.getRGB(), corner(overlay));
        assertEquals(top, scene.game.top);
        assertEquals(765, scene.game.width);
        when(config.background()).thenReturn(OuterFrameConfig.Background.BLACK);
        plugin.onProfileChanged(new ProfileChanged());
        render();
        assertEquals(Color.BLACK.getRGB(), corner(overlay));
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.OFF);
        change("preset");
        assertEquals(0, corner(overlay));
    }

    private int corner(MarginOverlay overlay)
    {
        BufferedImage sample = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        var g = sample.createGraphics();
        assertNull(overlay.render(g));
        g.dispose();
        return sample.getRGB(0, 0);
    }

    @Test public void offStyleReleasesFrameWithoutLosingTheFixedScale() throws Exception
    {
        when(config.interfaceScale()).thenReturn(125);
        change("interfaceScale");
        assertEquals(765, scene.game.width);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.OFF);
        change("frameStyle");
        assertEquals(1647, scene.game.width);
        assertEquals(1008, scene.game.height);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.FIXED_STYLE);
        change("frameStyle");
        assertEquals(765, scene.game.width);
        assertEquals(125, config.interfaceScale());
    }

    @Test public void offLeavesAllLayoutsAndScalingUntouched() throws Exception
    {
        render();
        render();
        render();
        when(client.getCanvasWidth()).thenReturn(0);
        render();
        when(client.getCanvasWidth()).thenReturn(765);
        when(client.getCanvasHeight()).thenReturn(503);
        when(client.isResized()).thenReturn(false);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL);
        render();
        when(client.isResized()).thenReturn(true);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        render();
        verify(client, never()).getWidget(anyInt());
        verify(client, never()).setStretchedEnabled(anyBoolean());
        verify(client, never()).setScalingFactor(anyInt());
        GameStateChanged logout = new GameStateChanged();
        logout.setGameState(GameState.LOGIN_SCREEN);
        plugin.onGameStateChanged(logout);
        flush();
        verify(client, never()).runScript(any(Object[].class));
    }

    @Test public void fixedPreviewScalesModernAndHandsStretchBackWithoutALayoutChange() throws Exception
    {
        Canvas canvas = new Canvas();
        Container host = new Container();
        host.setSize(1920, 1080);
        canvas.setSize(host.getSize());
        host.add(canvas);
        when(client.getCanvas()).thenReturn(canvas);
        when(client.getCanvasWidth()).thenReturn(1536);
        when(client.getCanvasHeight()).thenReturn(864);
        when(client.isStretchedEnabled()).thenReturn(true);
        StretchedModeConfig core = configs.getConfig(StretchedModeConfig.class);
        when(core.scalingFactor()).thenReturn(25);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.MEDIUM);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.NATIVE);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        LayoutTest.Root game = new LayoutTest.Root(false), ctl = new LayoutTest.Root(true);
        LayoutTest.Root world = new LayoutTest.Root(false);
        Widget viewport = world.widget;
        when(client.getWidget(InterfaceID.ToplevelPreEoc.GAMEFRAME)).thenReturn(game.widget);
        when(client.getWidget(InterfaceID.ToplevelPreEoc.CONTROL)).thenReturn(ctl.widget);
        when(client.getWidget(InterfaceID.ToplevelPreEoc.VIEWPORT)).thenReturn(viewport);
        when(viewport.getParentId()).thenReturn(InterfaceID.ToplevelPreEoc.GAMEFRAME);
        when(ctl.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1131});
        change("frameStyle");
        assertEquals(918, game.width);
        verify(viewport, never()).revalidate();
        verify(client, never()).setScalingFactor(anyInt());
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.FIXED_STYLE);
        change("frameStyle");
        assertEquals(785, game.width);
        verify(client).setScalingFactor(50);
        when(client.getCanvasWidth()).thenReturn(1280);
        when(client.getCanvasHeight()).thenReturn(720);
        render();
        assertEquals(785, game.width);
        assertEquals(527, game.height);
        assertEquals(563, world.width);
        assertEquals(359, world.height);
        verify(config, atLeastOnce()).largeBank();
        verify(config, never()).allowChatMinimization();
        StatusBarsPlugin bars = mock(StatusBarsPlugin.class);
        plugin.onPluginChanged(new PluginChanged(bars, true));
        render();
        assertEquals(516, world.width);
        assertEquals(777, game.width);
        ConfigChanged size = new ConfigChanged();
        size.setGroup("statusbars");
        size.setKey("barWidth");
        when(configs.getConfiguration("statusbars", "barWidth", Integer.class)).thenReturn(30);
        plugin.onConfigChanged(size);
        render();
        assertEquals(516, world.width);
        assertEquals(797, game.width);
        plugin.onPluginChanged(new PluginChanged(bars, false));
        render();
        assertEquals(563, world.width);
        assertEquals(785, game.width);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.CLEAR_VIEW);
        change("frameStyle");
        verify(client).setScalingFactor(25);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.NATIVE);
        change("frameStyle");
        assertEquals(1, world.wm);
        assertEquals(1, world.hm);
        verify(client, times(2)).setScalingFactor(anyInt());
        verify(client, never()).setStretchedEnabled(anyBoolean());
    }

    @Test public void clearViewPanelTogglePreservesThePlayableAreaInBothLayouts() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.CLEAR_VIEW);
        when(config.clearViewPanel()).thenReturn(true);
        when(config.rightPanel()).thenReturn(true);
        when(config.bottomPanel()).thenReturn(true);
        for (boolean modern : new boolean[]{false, true})
        {
            LayoutTest.Root game = scene.game;
            if (modern)
            {
                when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
                game = new LayoutTest.Root(false);
                var control = new LayoutTest.Root(true);
                var viewport = new LayoutTest.Root(false);
                when(client.getWidget(InterfaceID.ToplevelPreEoc.GAMEFRAME)).thenReturn(game.widget);
                when(client.getWidget(InterfaceID.ToplevelPreEoc.CONTROL)).thenReturn(control.widget);
                when(client.getWidget(InterfaceID.ToplevelPreEoc.VIEWPORT)).thenReturn(viewport.widget);
                when(viewport.widget.getParentId()).thenReturn(InterfaceID.ToplevelPreEoc.GAMEFRAME);
                when(control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1131});
            }
            change("frameStyle");
            render();
            render();
            int width = modern ? 1030 : 1017;
            int left = (1647 - width - 210) / 2, top = (1008 - 671 - 110) / 2;
            assertEquals(left, game.left);
            assertEquals(top, game.top);
            assertEquals(width, game.width);
            assertEquals(671, game.height);
            // Switching off the backdrop never changes the playable area.
            when(config.clearViewPanel()).thenReturn(false);
            change("clearViewPanel");
            assertEquals(left, game.left);
            assertEquals(top, game.top);
            assertEquals(width, game.width);
            assertEquals(671, game.height);
            when(config.clearViewPanel()).thenReturn(true);
        }
    }

    @Test public void modernReturnsStretchToRuneLiteAndUsesTheNativeInterface() throws Exception
    {
        Canvas display = new Canvas();
        Container host = new Container();
        host.setSize(1920, 1080);
        display.setSize(host.getSize());
        host.add(display);
        when(client.getCanvas()).thenReturn(display);
        when(client.getCanvasWidth()).thenReturn(1536);
        when(client.getCanvasHeight()).thenReturn(864);
        when(client.isStretchedEnabled()).thenReturn(true);
        StretchedModeConfig core = configs.getConfig(StretchedModeConfig.class);
        when(core.scalingFactor()).thenReturn(25);
        when(core.integerScaling()).thenReturn(true);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.MEDIUM);
        when(config.largeBank()).thenReturn(true);
        when(config.allowChatMinimization()).thenReturn(true);
        change("preset");
        verify(client).setScalingFactor(50);
        clearInvocations(config);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.NATIVE);
        LayoutTest.Root game = new LayoutTest.Root(false), control = new LayoutTest.Root(true);
        Widget viewport = mock(Widget.class);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        when(client.getWidget(InterfaceID.ToplevelPreEoc.GAMEFRAME)).thenReturn(game.widget);
        when(client.getWidget(InterfaceID.ToplevelPreEoc.CONTROL)).thenReturn(control.widget);
        when(client.getWidget(InterfaceID.ToplevelPreEoc.VIEWPORT)).thenReturn(viewport);
        when(viewport.getParentId()).thenReturn(InterfaceID.ToplevelPreEoc.GAMEFRAME);
        when(control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1131});
        render();
        render();
        verify(config, never()).largeBank();
        verify(config, never()).allowChatMinimization();
        verify(client).setScalingFactor(25);
        verify(client).setStretchedIntegerScaling(true);
        verify(client, never()).setStretchedEnabled(anyBoolean());
        assertEquals(918, game.width);
        assertEquals(604, game.height);
        clearInvocations(client);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.ROOMY);
        change("preset");
        assertEquals(765, game.width);
        assertEquals(503, game.height);
        verify(client, never()).setScalingFactor(anyInt());
        verify(client, never()).invalidateStretching(anyBoolean());
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.FIXED_STYLE);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        render();
        assertEquals(1, game.wm);
        verify(client).setScalingFactor(25);
        verify(config).largeBank();
        verify(config).allowChatMinimization();
    }

    @Test public void switchingLayoutsRestoresClassicOffsetsAndScaleWithoutProfileWrites() throws Exception
    {
        Canvas canvas = new Canvas();
        Container host = new Container();
        host.setSize(1647, 1008);
        host.add(canvas);
        when(client.getCanvas()).thenReturn(canvas);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CUSTOM);
        when(config.percent()).thenReturn(117);
        when(config.dy()).thenReturn(-134);
        change("preset");
        assertEquals(441, scene.game.left);
        assertEquals(118, scene.game.top);
        verify(client).setScalingFactor(17);

        when(client.isResized()).thenReturn(false);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL);
        when(client.getCanvasWidth()).thenReturn(765);
        when(client.getCanvasHeight()).thenReturn(503);
        render();
        render();
        verify(client).setStretchedEnabled(false);
        assertEquals(1, scene.game.wm);

        when(client.isResized()).thenReturn(true);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        render();
        render();

        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        when(client.getCanvasWidth()).thenReturn(1647);
        when(client.getCanvasHeight()).thenReturn(1008);
        render();
        assertEquals(441, scene.game.left);
        assertEquals(118, scene.game.top);
        verify(client, times(2)).setScalingFactor(17);
        verify(configs).getConfig(StretchedModeConfig.class);
        verify(configs).getConfiguration("statusbars", "barWidth", Integer.class);
        verifyNoMoreInteractions(configs);
    }

    @Test public void missingFrameAndUnknownInterfacesLeaveTheGameAlone() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(scene.game.widget.isHidden()).thenReturn(true);
        change("preset");
        when(client.getTopLevelInterfaceId()).thenReturn(-1);
        render();
        when(client.isResized()).thenReturn(false);
        render();
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL);
        when(client.getGameState()).thenReturn(GameState.LOADING);
        render();
        when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
        render();
        verify(scene.game.widget, never()).revalidate();
        verify(scene.control.widget, never()).revalidate();
    }

    @Test public void offReleasesFrameAndProfileChangeRestoresSavedOffset() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.dy()).thenReturn(-134);
        change("preset");
        assertEquals(118, scene.game.top);
        assertEquals(765, scene.game.width);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.OFF);
        change("preset");
        assertEquals(1647, scene.game.width);
        assertEquals(1008, scene.game.height);
        assertEquals(0, scene.game.top);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        plugin.onProfileChanged(new ProfileChanged());
        flush();
        render();
        assertEquals(118, scene.game.top);
    }
}

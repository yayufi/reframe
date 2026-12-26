package com.outerframe;

import com.google.inject.Guice;
import com.outerframe.PinnedMapHost.Mode;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.stretchedmode.StretchedModeConfig;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Test production render, map toggle and window handoff without a desktop or any network calls. */
public class MapModeTest
{
    private final LayoutTest.Scene scene = new LayoutTest.Scene();
    private final OverlayManager overlays = mock(OverlayManager.class);
    private final Client client = scene.client;
    private final ConfigManager configs = mock(ConfigManager.class);
    private final PinnedMapHost.Window window = mock(PinnedMapHost.Window.class);
    private final OuterFrameConfig config = mock(OuterFrameConfig.class);
    private final OuterFramePlugin plugin = new OuterFramePlugin()
    {
        @Override PinnedMapHost.Window openMap()
        {
            return window;
        }
    };

    @Before public void setup() throws Exception
    {
        ClientThread thread = mock(ClientThread.class);
        doAnswer(i -> {
            ((Runnable) i.getArgument(0)).run();
            return null;
        }).when(thread).invokeLater(any(Runnable.class));
        StretchedModeConfig stretch = mock(StretchedModeConfig.class);
        when(configs.getConfig(StretchedModeConfig.class)).thenReturn(stretch);
        Guice.createInjector(b -> {
            b.bind(ConfigManager.class).toProvider(() -> configs);
            b.bind(Client.class).toProvider(() -> client);
            b.bind(ClientThread.class).toProvider(() -> thread);
            b.bind(OverlayManager.class).toProvider(() -> overlays);
            b.bind(MouseManager.class).toProvider(() -> mock(MouseManager.class));
            b.bind(OuterFrameConfig.class).toInstance(config);
        }).injectMembers(plugin);
        when(config.pinnedMap()).thenReturn(true);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.OFF);
        when(config.showMapPanel()).thenReturn(true);
        when(config.mapGap()).thenReturn(15);
        plugin.startUp();
        // The plugin never opens the map in this version. Connect one to keep its code covered.
        connect(new PinnedMapHost(plugin::openMap, true));
    }

    private void connect(PinnedMapHost host) throws Exception
    {
        Field pinned = OuterFramePlugin.class.getDeclaredField("pinned");
        pinned.setAccessible(true);
        pinned.set(plugin, host);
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

    @Test public void backgroundTracksTheProfileWithoutChangingDockOrScale() throws Exception
    {
        ArgumentCaptor<MarginOverlay> captor = ArgumentCaptor.forClass(MarginOverlay.class);
        verify(overlays).add(captor.capture());
        MarginOverlay overlay = captor.getValue();
        render();
        assertEquals(0, corner(overlay)); // Off (map only)
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.background()).thenReturn(OuterFrameConfig.Background.BLACK);
        change("preset");
        assertEquals(Color.BLACK.getRGB(), corner(overlay));
        int top = scene.game.top;
        clearInvocations(window);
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
        verify(window, never()).syncFrame(any(), any(), any());
        verify(window, never()).stop();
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

    @Test public void mapOnlyHasNoWidgetOrScalingEffectsAndDoesNotQueueEveryFrame() throws Exception
    {
        render();
        render();
        render();
        verify(window).syncFrame(new Rectangle(1647, 1008), new Dimension(1647, 1008), Mode.CLASSIC);
        when(client.getCanvasWidth()).thenReturn(0);
        render();
        verify(window).syncFrame(null, null, null);
        when(client.getCanvasWidth()).thenReturn(765);
        when(client.getCanvasHeight()).thenReturn(503);
        when(client.isResized()).thenReturn(false);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL);
        render();
        verify(window).syncFrame(new Rectangle(765, 503), new Dimension(765, 503), Mode.FIXED);
        when(client.isResized()).thenReturn(true);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        render();
        verify(window).syncFrame(new Rectangle(550, 338), new Dimension(765, 503), Mode.MODERN);
        verify(client, never()).getWidget(intThat(id -> id != InterfaceID.ToplevelPreEoc.FLOATER));
        verify(client, never()).setStretchedEnabled(anyBoolean());
        verify(client, never()).setScalingFactor(anyInt());
        GameStateChanged logout = new GameStateChanged();
        logout.setGameState(GameState.LOGIN_SCREEN);
        plugin.onGameStateChanged(logout);
        flush();
        verify(window, times(2)).syncFrame(null, null, null);
    }

    @Test public void switchingLayoutsRestoresClassicDockAndScaleWithoutProfileWrites() throws Exception
    {
        Canvas canvas = new Canvas();
        Container host = new Container();
        host.setSize(1647, 1008);
        host.add(canvas);
        when(client.getCanvas()).thenReturn(canvas);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CUSTOM);
        when(config.percent()).thenReturn(117);
        when(config.invertMapSide()).thenReturn(true);
        when(config.dy()).thenReturn(-134);
        change("preset");
        assertEquals(118, scene.game.top);
        Rectangle docked = new Rectangle(441, scene.game.top, 765, 503);
        verify(window).syncFrame(docked, host.getSize(), Mode.CLASSIC);
        verify(client).setScalingFactor(17);

        when(client.isResized()).thenReturn(false);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL);
        when(client.getCanvasWidth()).thenReturn(765);
        when(client.getCanvasHeight()).thenReturn(503);
        render();
        render();
        Rectangle whole = new Rectangle(765, 503);
        verify(window).syncFrame(whole, whole.getSize(), Mode.FIXED);
        verify(client).setStretchedEnabled(false);
        assertEquals(1, scene.game.wm);

        // Equal canvas sizes must still switch the available map controls.
        when(client.isResized()).thenReturn(true);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        render();
        render();
        verify(window).syncFrame(new Rectangle(550, 338), whole.getSize(), Mode.MODERN);

        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        when(client.getCanvasWidth()).thenReturn(1647);
        when(client.getCanvasHeight()).thenReturn(1008);
        render();
        verify(window, times(2)).syncFrame(docked, host.getSize(), Mode.CLASSIC);
        verify(client, times(2)).setScalingFactor(17);
        verify(configs).getConfig(StretchedModeConfig.class);
        verifyNoMoreInteractions(configs, window);
    }

    @Test public void missingClassicFrameAndUnknownInterfacesDoNotStartStandaloneMap() throws Exception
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
        verifyNoInteractions(window);
    }

    @Test public void automaticStandaloneMapRespectsMapOptIn() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.pinnedMap()).thenReturn(false);
        when(client.isResized()).thenReturn(false);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL);
        change(OuterFrameConfig.MAP_OPT_IN);
        when(client.isResized()).thenReturn(true);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        render();
        verifyNoInteractions(window);
        when(config.pinnedMap()).thenReturn(true);
        change(OuterFrameConfig.MAP_OPT_IN);
        verify(window).syncFrame(new Rectangle(1432, 843), new Dimension(1647, 1008), Mode.MODERN);
        when(config.pinnedMap()).thenReturn(false);
        change(OuterFrameConfig.MAP_OPT_IN);
        verify(window).stop();
        verifyNoMoreInteractions(window);
        verify(client, never()).getWidget(intThat(id -> id != InterfaceID.ToplevelPreEoc.FLOATER));
        verify(client, never()).setScalingFactor(anyInt());
    }

    @Test public void modernFollowsTheNativeFloatingAreaWithoutRequeueingTheSameBounds() throws Exception
    {
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        Widget floater = mock(Widget.class);
        when(client.getWidget(InterfaceID.ToplevelPreEoc.FLOATER)).thenReturn(floater);
        Rectangle bounds = new Rectangle(19, 12, 1336, 761);
        when(floater.getBounds()).thenReturn(bounds);
        render();
        render();
        verify(window).syncFrame(new Rectangle(bounds), new Dimension(1647, 1008), Mode.MODERN);
        bounds.translate(5, 8);
        render();
        verify(window).syncFrame(new Rectangle(bounds), new Dimension(1647, 1008), Mode.MODERN);
        bounds.width = 2400;
        render();
        verify(window).syncFrame(new Rectangle(1432, 843), new Dimension(1647, 1008), Mode.MODERN);
        verifyNoMoreInteractions(window);
    }

    @Test public void savedMapSettingsNeverOpenTheMapOrMoveTheGame() throws Exception
    {
        connect(null); // The plugin as it ships.
        when(config.mapGap()).thenReturn(48);
        when(config.globeExpands()).thenReturn(true);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        for (boolean vertical : new boolean[]{false, true})
        {
            for (boolean invert : new boolean[]{false, true})
            {
                when(config.verticalMap()).thenReturn(vertical);
                when(config.invertMapSide()).thenReturn(invert);
                change(OuterFrameConfig.MAP_OPT_IN);
                plugin.onProfileChanged(new ProfileChanged());
                render();
                assertEquals(441, scene.game.left);
                assertEquals(252, scene.game.top);
            }
        }
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        render();
        when(client.isResized()).thenReturn(false);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL);
        render();
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.OFF);
        when(client.isResized()).thenReturn(true);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        change("preset");
        assertEquals(1, scene.game.wm);
        verifyNoInteractions(window);
    }
}

package com.outerframe;

import com.google.inject.Guice;
import com.outerframe.PinnedMapHost.Mode;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.InteractingChanged;
import net.runelite.api.events.StatChanged;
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
import net.runelite.client.game.NPCManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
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
    private final TooltipManager tips = new TooltipManager();
    private final OuterFramePlugin plugin = new OuterFramePlugin()
    {
        @Override PinnedMapHost.Window openMap()
        {
            return window;
        }

        @Override TopHud openHud()
        {
            return Guice.createInjector(b -> {
                b.bind(Client.class).toProvider(() -> client);
                b.bind(SkillIconManager.class).toInstance(new SkillIconManager());
                b.bind(TooltipManager.class).toInstance(tips);
                b.bind(NPCManager.class).toProvider(() -> mock(NPCManager.class));
            }).getInstance(TopHud.class);
        }
    };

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
        when(config.pinnedMap()).thenReturn(true);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.FIXED_STYLE);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.OFF);
        when(config.showMapPanel()).thenReturn(true);
        when(config.mapGap()).thenReturn(15);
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

    @Test public void topPanelWorksWithoutMapAndResetsOnProfileSwitch() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.pinnedMap()).thenReturn(false);
        change(OuterFrameConfig.MAP_OPT_IN);
        int startTop = scene.game.top;
        when(config.topPanel()).thenReturn(true);
        change("topPanel");
        assertEquals(startTop + 16, scene.game.top);
        when(config.transparentBar()).thenReturn(true);
        change("transparentBar");
        assertEquals(startTop + 18, scene.game.top);
        assertEquals(503, scene.game.height);
        assertEquals(765, scene.game.width);
        plugin.onGameTick(new GameTick());
        plugin.onStatChanged(new StatChanged(Skill.ATTACK, 12345, 1, 1));
        plugin.onGameTick(new GameTick());
        when(client.getMouseCanvasPosition()).thenReturn(
            new net.runelite.api.Point(scene.game.left + 600, scene.game.top - 8));
        var registered = ArgumentCaptor.forClass(net.runelite.client.ui.overlay.Overlay.class);
        verify(overlays, times(2)).add(registered.capture());
        MarginOverlay margin = (MarginOverlay) registered.getAllValues().get(0);
        TopHud activeHud = (TopHud) registered.getAllValues().get(1);
        corner(margin);
        assertEquals(1, tips.getTooltips().size());
        assertTrue(tips.getTooltips().get(0).getText().contains("12,345 XP"));
        plugin.onStatChanged(new StatChanged(Skill.ATTACK, 13_034_431, 99, 99));
        plugin.onGameTick(new GameTick());
        tips.clear();
        corner(margin);
        assertFalse(tips.getTooltips().get(0).getText().contains("XP to"));
        when(config.showVirtualLevels()).thenReturn(true);
        change("showVirtualLevels");
        tips.clear();
        corner(margin);
        assertTrue(tips.getTooltips().get(0).getText().contains("XP to level 100"));
        assertEquals(startTop + 18, scene.game.top);
        tips.clear();
        plugin.onProfileChanged(new ProfileChanged());
        render();
        verify(overlays).remove(activeHud);
        corner(margin);
        assertTrue(tips.getTooltips().isEmpty());
        when(config.topPanel()).thenReturn(false);
        change("topPanel");
        assertEquals(startTop, scene.game.top);
        verify(window, never()).syncLayout(any(), any(), any(), any(), any());
    }

    private TopHud enableHud() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.pinnedMap()).thenReturn(false);
        when(config.topPanel()).thenReturn(true);
        change(OuterFrameConfig.MAP_OPT_IN);
        var registered = ArgumentCaptor.forClass(net.runelite.client.ui.overlay.Overlay.class);
        verify(overlays, atLeast(2)).add(registered.capture());
        return (TopHud) registered.getValue();
    }

    @Test public void changingXpDisplayTimeDoesNotRebuildTheBarOrChangeTargetTiming() throws Exception
    {
        when(config.xpTimeout()).thenReturn(12);
        TopHud active = enableHud();
        Player player = mock(Player.class);
        NPC target = mock(NPC.class);
        when(client.getLocalPlayer()).thenReturn(player);
        when(target.getId()).thenReturn(5);
        when(target.getName()).thenReturn("Goblin");
        when(target.getHealthRatio()).thenReturn(10);
        when(target.getHealthScale()).thenReturn(30);
        when(player.getInteracting()).thenReturn(target);
        plugin.onGameTick(new GameTick());
        plugin.onStatChanged(new StatChanged(Skill.MINING, 250, 1, 1));
        plugin.onGameTick(new GameTick());
        assertTrue(active.panel.hasXp());
        assertNotNull(active.health.target());
        when(player.getInteracting()).thenReturn(null);
        when(config.xpTimeout()).thenReturn(0);
        change("xpTimeout");
        for (int i = 0; i < 12; i++) plugin.onGameTick(new GameTick());
        assertNotNull(active.health.target());
        plugin.onGameTick(new GameTick());
        assertNull(active.health.target());
        for (int i = 0; i < 20; i++) plugin.onGameTick(new GameTick());
        assertTrue(active.panel.hasXp());
        when(config.xpTimeout()).thenReturn(12);
        change("xpTimeout");
        assertFalse(active.panel.hasXp());
        verify(overlays, never()).remove(active);
    }

    @Test public void missedFinalPassReturnsTheBossBarOnResizeLoadProfileOrDisable() throws Exception
    {
        TopHud active = enableHud();
        LayoutTest.Root hp = NativeBossBarTest.standardBoss(client);
        var registered = ArgumentCaptor.forClass(net.runelite.client.ui.overlay.Overlay.class);
        verify(overlays, atLeast(2)).add(registered.capture());
        MarginOverlay margin = (MarginOverlay) registered.getAllValues().get(0);
        var g = new BufferedImage(1647, 1008, BufferedImage.TYPE_INT_RGB).createGraphics();
        try
        {
            plugin.onGameTick(new GameTick());
            margin.render(g);
            assertEquals(0, hp.width);
            active.render(g);
            assertEquals(200, hp.width);
            margin.render(g);
            assertEquals(0, hp.width);
            when(client.getCanvasHeight()).thenReturn(520);
            render();
            margin.render(g);
            assertEquals(200, hp.width);
            when(client.getCanvasHeight()).thenReturn(1008);
            render();
            margin.render(g);
            assertEquals(0, hp.width);
            GameStateChanged loading = new GameStateChanged();
            loading.setGameState(GameState.LOADING);
            plugin.onGameStateChanged(loading);
            assertEquals(200, hp.width);
            render();
            plugin.onGameTick(new GameTick());
            margin.render(g);
            assertEquals(0, hp.width);
            plugin.onProfileChanged(new ProfileChanged());
            assertEquals(200, hp.width);
            render();
            plugin.onGameTick(new GameTick());
            margin.render(g);
            assertEquals(0, hp.width);
            when(config.topPanel()).thenReturn(false);
            change("topPanel");
            margin.render(g);
            assertEquals(200, hp.width);
            assertEquals(42, hp.height);
        }
        finally
        {
            g.dispose();
        }
    }

    @Test public void localOneHitBetweenTicksIsRememberedWithoutCollectingOtherPlayersKills() throws Exception
    {
        TopHud hud = enableHud();
        Player player = mock(Player.class);
        NPC goblin = mock(NPC.class);
        when(client.getLocalPlayer()).thenReturn(player);
        when(goblin.getName()).thenReturn("Goblin");
        when(goblin.getId()).thenReturn(5);
        plugin.onInteractingChanged(new InteractingChanged(mock(Player.class), goblin));
        plugin.onActorDeath(new ActorDeath(goblin));
        plugin.onGameTick(new GameTick());
        assertNull(hud.health.target());
        plugin.onInteractingChanged(new InteractingChanged(player, goblin));
        plugin.onInteractingChanged(new InteractingChanged(player, null));
        plugin.onActorDeath(new ActorDeath(goblin));
        plugin.onGameTick(new GameTick());
        assertEquals("Goblin", hud.health.target().name);
        assertEquals(0, hud.health.target().hp);
    }

    private void clickHud(TopHud hud, int x, int y) throws Exception
    {
        assertTrue(hud.press(new MouseEvent(new Canvas(), MouseEvent.MOUSE_PRESSED,
            100L, 0, x, y, 1, false, MouseEvent.BUTTON1)));
        render();
    }

    @Test public void onlyExplicitChoicesWriteThePinAndClearRemovesItFromTheProfile() throws Exception
    {
        String group = OuterFrameConfig.GROUP;
        TopHud hud = enableHud();
        plugin.onGameTick(new GameTick());
        Rectangle xp = hud.panel.xpBounds(new Rectangle(scene.game.left, scene.game.top - 32, 765, 32));
        XpPicker menu = new XpPicker(xp, client.getCanvasWidth(), client.getCanvasHeight());
        clickHud(hud, xp.x + 20, xp.y + 10);
        int slayer = XpPicker.restore("SLAYER");
        Rectangle list = menu.bounds();
        outer:
        for (int y = list.y; y < list.y + list.height; y += 8)
        {
            for (int x = list.x; x < list.x + list.width; x += 15)
            {
                if (menu.hit(x, y) != slayer) continue;
                clickHud(hud, x, y);
                break outer;
            }
        }
        assertEquals(Skill.SLAYER, XpPicker.skill(hud.panel.selected()));
        render();
        verify(configs, times(1)).setConfiguration(group, "xpPin", "SLAYER");
        when(configs.getConfiguration(group, "xpPin")).thenReturn("SLAYER");
        when(config.topPanel()).thenReturn(false);
        change("topPanel");
        TopHud restored = enableHud();
        assertNotSame(hud, restored);
        assertEquals(slayer, restored.panel.selected());
        clickHud(restored, xp.x + xp.width - 8, xp.y + 12);
        verify(configs).unsetConfiguration(group, "xpPin");
        assertFalse(restored.panel.hasXp());
        when(configs.getConfiguration(group, "xpPin")).thenReturn(null);
        plugin.onProfileChanged(new ProfileChanged());
        assertEquals(XpPicker.DEFAULT, enableHud().panel.selected());
    }

    private Rectangle classicArea()
    {
        return new Rectangle(scene.game.left + 4, scene.game.top + 4, 512, 334);
    }

    @Test public void fixedMapsKeepVisibleMessagesClearAndFollowOnlyRealChatFolds() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.showMapPanel()).thenReturn(false);
        when(config.allowChatMinimization()).thenReturn(true);
        Widget messages = mock(Widget.class);
        Widget prompt = mock(Widget.class);
        when(client.getWidget(InterfaceID.Chatbox.CHATAREA)).thenReturn(messages);
        when(client.getWidget(InterfaceID.Chatbox.CONTROLS)).thenReturn(mock(Widget.class));
        when(client.getWidget(InterfaceID.Chatbox.MES_LAYER)).thenReturn(prompt);
        when(client.getWidget(InterfaceID.Chatbox.MES_LAYER_HIDE)).thenReturn(mock(Widget.class));
        when(client.getWidget(InterfaceID.Chatbox.CHATDISPLAY)).thenReturn(mock(Widget.class));
        Widget chat0 = new LayoutTest.Root(false).widget;
        when(client.getWidget(InterfaceID.ToplevelOsrsStretch.CHAT_CONTAINER)).thenReturn(chat0);
        Widget chat1 = new LayoutTest.Root(false).widget;
        when(client.getWidget(InterfaceID.ToplevelPreEoc.CHAT_CONTAINER)).thenReturn(chat1);
        when(prompt.isSelfHidden()).thenReturn(true);
        when(client.getVarbitValue(net.runelite.api.gameval.VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(1);
        for (boolean modern : new boolean[]{false, true})
        {
            if (modern)
            {
                when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
                when(client.getWidget(InterfaceID.ToplevelPreEoc.GAMEFRAME)).thenReturn(scene.game.widget);
                when(client.getWidget(InterfaceID.ToplevelPreEoc.CONTROL)).thenReturn(scene.control.widget);
                when(client.getWidget(InterfaceID.ToplevelPreEoc.VIEWPORT)).thenReturn(scene.vp);
                when(scene.vp.getParentId()).thenReturn(InterfaceID.ToplevelPreEoc.GAMEFRAME);
                when(scene.control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1131});
            }
            int chatView = net.runelite.api.gameval.VarClientID.CHAT_VIEW;
            when(client.getVarcIntValue(chatView)).thenReturn(0);
            when(messages.isSelfHidden()).thenReturn(false);
            clearInvocations(window);
            change("preset");
            Rectangle game = new Rectangle(scene.game.left, scene.game.top, scene.game.width, scene.game.height);
            Dimension canvas = new Dimension(1647, 1008);
            Rectangle top = modern ? new Rectangle(game.x, game.y, 563, 359) : classicArea();
            assertEquals(modern ? 527 : 476, scene.world.height);
            var geometry = org.mockito.ArgumentCaptor.forClass(PanelLayout.class);
            verify(window).syncLayout(eq(game), eq(canvas), eq(Mode.LOCKED_SCENE), geometry.capture(), eq(top));
            PanelLayout panels = geometry.getValue();
            if (modern)
            {
                assertEquals(game, panels.floating);
                assertEquals(game, panels.outline());
                assertEquals(top.width, panels.sceneWidth);
                assertTrue(panels.tallScene());
            }
            else assertNull(panels);
            clearInvocations(window);
            render();
            verifyNoInteractions(window);
            when(client.getVarcIntValue(chatView)).thenReturn(FixedPanels.COLLAPSED_CHAT);
            when(messages.isSelfHidden()).thenReturn(true);
            render();
            Rectangle tall = new Rectangle(top.x, top.y, modern ? 533 : 512, top.height + 142);
            verify(window).syncLayout(game, canvas, Mode.LOCKED_SCENE, panels, tall);
            // A dialogue reopens chat, even if the tab selection has not changed.
            when(messages.isSelfHidden()).thenReturn(false);
            render();
            verify(window).syncLayout(game, canvas, Mode.LOCKED_SCENE, panels, top);
            verifyNoMoreInteractions(window);
        }
    }

    @Test public void togglingDockPanelsNeverChangesTheGameDimensions() throws Exception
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
        when(config.fillGap()).thenReturn(true);
        change("fillGap");
        var captor = ArgumentCaptor.forClass(PanelLayout.class);
        verify(window, atLeastOnce()).syncLayout(eq(new Rectangle(scene.game.left, scene.game.top, 765, 503)),
            eq(new Dimension(1647,1008)), eq(Mode.LOCKED_SCENE), captor.capture(), eq(classicArea()));
        assertEquals(1185, captor.getValue().between.width);
        assertEquals(110, captor.getValue().bottom.height);
        assertEquals(15, captor.getValue().between.height);
        clearInvocations(window);
        when(config.mapSizing()).thenReturn(OuterFrameConfig.MapSizing.CUSTOM);
        change("mapSizing");
        assertEquals(startLeft, scene.game.left);
        assertTrue(scene.game.top < startTop);
        assertEquals(765, scene.game.width);
        assertEquals(503, scene.game.height);
        verify(window).syncLayout(eq(new Rectangle(startLeft, scene.game.top, 765, 503)),
            eq(new Dimension(1647, 1008)), eq(Mode.LOCKED_SCENE), captor.capture(), eq(classicArea()));
        assertEquals(1185, captor.getValue().outline().width);
        assertEquals(613, captor.getValue().left.height);
        assertEquals(613, captor.getValue().right.height);
        assertEquals(765, captor.getValue().bottom.width);
        assertNull(captor.getValue().between);
    }

    @Test public void overlayPanelsRemainWhenDockOrEntireMapIsTurnedOff() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.rightPanel()).thenReturn(true);
        when(config.bottomPanel()).thenReturn(true);
        when(config.fillGap()).thenReturn(true);
        when(config.showMapPanel()).thenReturn(false);
        change(OuterFrameConfig.SHOW_MAP_PANEL);
        int left = (1647 - 975) / 2, top = (1008 - 613) / 2;
        assertEquals(left, scene.game.left);
        assertEquals(top, scene.game.top);
        var layout = ArgumentCaptor.forClass(PanelLayout.class);
        verify(window).syncLayout(eq(new Rectangle(left, top, 765, 503)),
            eq(new Dimension(1647, 1008)), eq(Mode.LOCKED_SCENE), layout.capture(), eq(classicArea()));
        assertEquals(613, layout.getValue().right.height);
        assertNull(layout.getValue().between);
        when(config.pinnedMap()).thenReturn(false);
        change(OuterFrameConfig.MAP_OPT_IN);
        assertEquals(left, scene.game.left);
        assertEquals(top, scene.game.top);
        verify(window).stop();
        when(config.leftPanel()).thenReturn(true);
        change("leftPanel");
        assertEquals((1647 - 765) / 2, scene.game.left);
        assertEquals(top, scene.game.top);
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
        verify(window).syncLayout(new Rectangle(1647, 1008), new Dimension(1647, 1008), Mode.NATIVE_CLASSIC, null, null);
        verify(client, never()).getWidget(InterfaceID.ToplevelPreEoc.FLOATER);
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
        verify(window).syncLayout(new Rectangle(765, 503), new Dimension(765, 503), Mode.MODERN, null, null);
        verify(client, never()).getWidget(intThat(id -> id != InterfaceID.ToplevelPreEoc.FLOATER
            && id != InterfaceID.ToplevelOsrsStretch.FLOATER));
        verify(client, never()).setStretchedEnabled(anyBoolean());
        verify(client, never()).setScalingFactor(anyInt());
        GameStateChanged logout = new GameStateChanged();
        logout.setGameState(GameState.LOGIN_SCREEN);
        plugin.onGameStateChanged(logout);
        flush();
        verify(window, times(2)).syncFrame(null, null, null);
        verifyNoMoreInteractions(window);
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
        when(config.pinnedMap()).thenReturn(false);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        LayoutTest.Root game = new LayoutTest.Root(false), ctl = new LayoutTest.Root(true);
        LayoutTest.Root world = new LayoutTest.Root(false);
        Widget viewport = world.widget;
        when(client.getWidget(InterfaceID.ToplevelPreEoc.GAMEFRAME)).thenReturn(game.widget);
        when(client.getWidget(InterfaceID.ToplevelPreEoc.CONTROL)).thenReturn(ctl.widget);
        when(client.getWidget(InterfaceID.ToplevelPreEoc.VIEWPORT)).thenReturn(viewport);
        when(viewport.getParentId()).thenReturn(InterfaceID.ToplevelPreEoc.GAMEFRAME);
        when(ctl.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1131});
        change(OuterFrameConfig.MAP_OPT_IN);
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

    @Test public void clearViewLocksToTheSceneAndIgnoresNativeMapBounds() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.CLEAR_VIEW);
        when(config.showMapPanel()).thenReturn(false);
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
            clearInvocations(window);
            change("frameStyle");
            Rectangle outer = new Rectangle(game.left, game.top, modern ? 1030 : 1017, 671);
            Rectangle sceneArea = new Rectangle(game.left, game.top, 765, 503);
            verify(client, never()).getWidget(modern ? InterfaceID.ToplevelPreEoc.FLOATER
                : InterfaceID.ToplevelOsrsStretch.FLOATER);
            render();
            render();
            var panels = ArgumentCaptor.forClass(PanelLayout.class);
            verify(window).syncLayout(eq(outer), eq(new Dimension(1647, 1008)),
                eq(Mode.LOCKED_SCENE), panels.capture(), eq(sceneArea));
            assertTrue(panels.getValue().clearViewPanel);
            assertFalse(outer.intersects(panels.getValue().right));
            assertFalse(outer.intersects(panels.getValue().bottom));
            verifyNoMoreInteractions(window);
            // Switching off the backdrop never changes the playable area.
            when(config.clearViewPanel()).thenReturn(false);
            clearInvocations(window);
            change("clearViewPanel");
            verify(window).syncLayout(eq(outer), eq(new Dimension(1647, 1008)),
                eq(Mode.LOCKED_SCENE), panels.capture(), eq(sceneArea));
            assertFalse(panels.getValue().clearViewPanel);
            when(config.clearViewPanel()).thenReturn(true);
        }
    }

    @Test public void nativeClassicUsesTheClassicFloaterAndSupportsDocking() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.MEDIUM);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.NATIVE);
        when(config.showMapPanel()).thenReturn(false);
        Widget floater = mock(Widget.class);
        when(client.getWidget(InterfaceID.ToplevelOsrsStretch.FLOATER)).thenReturn(floater);
        Rectangle nativeArea = new Rectangle(258, 140, 911, 560);
        when(floater.getBounds()).thenReturn(nativeArea);
        change("frameStyle");
        Rectangle area = new Rectangle(scene.game.left, scene.game.top, 1148, 755);
        verify(window).syncLayout(area, new Dimension(1647, 1008), Mode.NATIVE_CLASSIC, null, nativeArea);
        verify(client, never()).getWidget(InterfaceID.ToplevelPreEoc.FLOATER);
        clearInvocations(window);
        when(config.showMapPanel()).thenReturn(true);
        when(config.topPanel()).thenReturn(true);
        change(OuterFrameConfig.SHOW_MAP_PANEL);
        var panels = ArgumentCaptor.forClass(PanelLayout.class);
        verify(window).syncLayout(any(), any(), eq(Mode.NATIVE_CLASSIC), panels.capture(), eq(nativeArea));
        PanelLayout docked = panels.getValue();
        assertNotNull(docked.top);
        Rectangle game = new Rectangle(scene.game.left, scene.game.top, scene.game.width, scene.game.height);
        Rectangle map = docked.dock(game, new Dimension(1647, 1008), new Rectangle(1647, 1008));
        assertNotNull(map);
        assertFalse(map.intersects(game));
    }

    @Test public void modernReturnsStretchToRuneLiteAndUsesTheSameFrameForDockAndXp() throws Exception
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
        when(config.topPanel()).thenReturn(true);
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
        Rectangle area = new Rectangle(game.left, game.top, 918, 604);
        var layout = ArgumentCaptor.forClass(PanelLayout.class);
        verify(window).syncLayout(eq(area), eq(new Dimension(1536, 864)), eq(Mode.FRAMED_MODERN), layout.capture(), isNull());
        PanelLayout panels = layout.getValue();
        assertEquals(area.width, panels.top.width);
        assertEquals(new Rectangle(game.left + 153, game.top - 32, 765, 32), panels.readout);
        Rectangle dock = panels.dock(area, new Dimension(1536, 864), new Rectangle(host.getSize()));
        assertTrue(dock.y >= Math.round(area.getMaxY() * 1.25) + 15);
        var hud = ArgumentCaptor.forClass(net.runelite.client.ui.overlay.Overlay.class);
        verify(overlays, times(2)).add(hud.capture());
        TopHud active = (TopHud) hud.getValue();
        assertFalse(active.press(new MouseEvent(display, MouseEvent.MOUSE_PRESSED,
            0, 0, game.left + 530, game.top - 14, 1, false, MouseEvent.BUTTON1)));
        clickHud(active, game.left + 880, game.top - 14);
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
        assertTrue(scene.game.top > 118);
        Rectangle docked = new Rectangle(441, scene.game.top, 765, 503);
        verify(window).syncLayout(docked, host.getSize(), Mode.LOCKED_SCENE, null, classicArea());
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
        verify(window).syncLayout(whole, whole.getSize(), Mode.MODERN, null, null);

        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        when(client.getCanvasWidth()).thenReturn(1647);
        when(client.getCanvasHeight()).thenReturn(1008);
        render();
        verify(window, times(2)).syncLayout(docked, host.getSize(), Mode.LOCKED_SCENE, null, classicArea());
        verify(client, times(2)).setScalingFactor(17);
        verify(configs).getConfig(StretchedModeConfig.class);
        verify(configs).getConfiguration("statusbars", "barWidth", Integer.class);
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
        // Map-only is the explicit way to disable framing in both Resizable layouts.
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.OFF);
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
        verify(window).syncLayout(new Rectangle(1647, 1008), new Dimension(1647, 1008), Mode.MODERN, null, null);
        when(config.pinnedMap()).thenReturn(false);
        change(OuterFrameConfig.MAP_OPT_IN);
        verify(window).stop();
        verifyNoMoreInteractions(window);
        verify(client, never()).getWidget(intThat(id -> id != InterfaceID.ToplevelPreEoc.FLOATER));
        verify(client, never()).setScalingFactor(anyInt());
    }

    @Test public void framedModernSendsTheFloatingAreaSeparatelyEvenWithoutPanels() throws Exception
    {
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.NATIVE);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.MEDIUM);
        when(config.showMapPanel()).thenReturn(false);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        LayoutTest.Root game = new LayoutTest.Root(false), control = new LayoutTest.Root(true);
        Widget viewport = mock(Widget.class), floater = mock(Widget.class);
        when(client.getWidget(InterfaceID.ToplevelPreEoc.GAMEFRAME)).thenReturn(game.widget);
        when(client.getWidget(InterfaceID.ToplevelPreEoc.CONTROL)).thenReturn(control.widget);
        when(client.getWidget(InterfaceID.ToplevelPreEoc.VIEWPORT)).thenReturn(viewport);
        when(viewport.getParentId()).thenReturn(InterfaceID.ToplevelPreEoc.GAMEFRAME);
        when(control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1131});
        when(client.getWidget(InterfaceID.ToplevelPreEoc.FLOATER)).thenReturn(floater);
        Rectangle nativeArea = new Rectangle(258, 140, 911, 560);
        when(floater.getBounds()).thenReturn(nativeArea);
        change("preset");
        render();
        Rectangle frame = new Rectangle(game.left, game.top, 1148, 755);
        Dimension canvas = new Dimension(1647, 1008);
        Rectangle first = new Rectangle(nativeArea);
        nativeArea.translate(3, 4);
        render();
        render();
        verify(window).syncLayout(frame, canvas, Mode.FRAMED_MODERN, null, first);
        verify(window).syncLayout(frame, canvas, Mode.FRAMED_MODERN, null, nativeArea);
        verifyNoMoreInteractions(window);
        when(config.pinnedMap()).thenReturn(false);
        change(OuterFrameConfig.MAP_OPT_IN);
        clearInvocations(floater);
        render();
        verifyNoInteractions(floater);
    }

    @Test public void mapOnlyKeepsTheFullCanvasSeparateFromEachNativeFloatingArea() throws Exception
    {
        Rectangle whole = new Rectangle(1647, 1008);
        for (Mode mode : new Mode[]{Mode.NATIVE_CLASSIC, Mode.MODERN})
        {
            boolean classic = mode == Mode.NATIVE_CLASSIC;
            when(client.getTopLevelInterfaceId()).thenReturn(classic
                ? InterfaceID.TOPLEVEL_OSRS_STRETCH : InterfaceID.TOPLEVEL_PRE_EOC);
            int id = classic ? InterfaceID.ToplevelOsrsStretch.FLOATER : InterfaceID.ToplevelPreEoc.FLOATER;
            Widget floater = mock(Widget.class);
            when(client.getWidget(id)).thenReturn(floater);
            Rectangle bounds = new Rectangle(19, 12, 1336, 761);
            when(floater.getBounds()).thenReturn(bounds);
            Rectangle initial = new Rectangle(bounds);
            render();
            render();
            bounds.translate(5, 8);
            render();
            render();
            verify(window).syncLayout(whole, whole.getSize(), mode, null, initial);
            verify(window).syncLayout(whole, whole.getSize(), mode, null, new Rectangle(bounds));

            // A resize can arrive before the game updates its floating widget.
            when(client.getCanvasWidth()).thenReturn(1510);
            Rectangle resized = new Rectangle(1510, 1008);
            render();
            verify(window).syncLayout(resized, resized.getSize(), mode, null, new Rectangle(bounds));
            bounds.width = 2400;
            render();
            verify(window).syncLayout(resized, resized.getSize(), mode, null, new Rectangle(bounds));
            assertEquals(new Rectangle(1295, 843), PinnedMapHost.modernArea(resized, bounds));
            when(client.getWidget(id)).thenReturn(null);
            render();
            render();
            verify(window).syncLayout(resized, resized.getSize(), mode, null, null);
            when(client.getCanvasWidth()).thenReturn(whole.width);
        }
        verifyNoMoreInteractions(window);
    }

    @Test public void switchingPinAndScaleKeepsMapButReleasesTheAppropriateSpace() throws Exception
    {
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        when(config.invertMapSide()).thenReturn(true);
        when(config.dy()).thenReturn(-134);
        change("preset");
        int shifted = scene.game.top;
        assertTrue(shifted > 118);
        assertEquals(765, scene.game.width);
        verify(window).syncLayout(new Rectangle(441, shifted, 765, 503), new Dimension(1647, 1008), Mode.LOCKED_SCENE, null, classicArea());
        when(config.showMapPanel()).thenReturn(false);
        change("pinMapStrip");
        assertEquals(118, scene.game.top);
        assertEquals(765, scene.game.width);
        verify(window).syncLayout(new Rectangle(441, 118, 765, 503), new Dimension(1647, 1008), Mode.LOCKED_SCENE, null, classicArea());
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.OFF);
        change("preset");
        assertEquals(1647, scene.game.width);
        assertEquals(1008, scene.game.height);
        assertEquals(0, scene.game.top);
        when(config.showMapPanel()).thenReturn(true);
        when(config.preset()).thenReturn(OuterFrameConfig.Preset.CLASSIC);
        plugin.onProfileChanged(new ProfileChanged());
        flush();
        render();
        assertEquals(shifted, scene.game.top);
        verify(window, times(2)).syncLayout(new Rectangle(441, shifted, 765, 503), new Dimension(1647, 1008), Mode.LOCKED_SCENE, null, classicArea());
        verify(window, never()).stop();
        when(config.pinnedMap()).thenReturn(false);
        change(OuterFrameConfig.MAP_OPT_IN);
        verify(window).stop();
        assertEquals(118, scene.game.top);
    }
}

package com.outerframe;

import com.google.inject.Guice;
import com.outerframe.LayoutTest.Root;
import com.outerframe.LayoutTest.Scene;
import net.runelite.api.Client;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.ScriptID;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.PostClientTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InterfaceID.Bankmain;
import net.runelite.api.gameval.InterfaceID.Chatbox;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.InterfaceID.ToplevelPreEoc;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.input.MouseManager;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ChatTabsTest
{
    private final Scene scene = new Scene();
    private final Client client = scene.client;
    private final EventBus bus = new EventBus(e -> { throw new AssertionError(e); });
    private final OuterFramePlugin plugin = new OuterFramePlugin();
    private final Root chat = new Root(false);
    private final Root messages = new Root(false);
    private boolean allow;
    private OuterFrameConfig.FrameStyle style = OuterFrameConfig.FrameStyle.FIXED_STYLE;
    private boolean largeBank = true;
    private final Root modal = new Root(false);
    private final Root front = new Root(false);
    private final Root hud = new Root(false);

    private void add(int id, Widget widget)
    {
        when(client.getWidget(id)).thenReturn(widget);
    }

    @Before
    public void start()
    {
        ClientThread thread = mock(ClientThread.class);
        doAnswer(i -> { i.<Runnable>getArgument(0).run(); return null; }).when(thread).invokeLater(any(Runnable.class));
        Guice.createInjector(b -> {
            b.bind(ConfigManager.class).toProvider(() -> mock(ConfigManager.class));
            b.bind(Client.class).toProvider(() -> client);
            b.bind(ClientThread.class).toProvider(() -> thread);
            b.bind(OverlayManager.class).toProvider(() -> mock(OverlayManager.class));
            b.bind(MouseManager.class).toProvider(() -> mock(MouseManager.class));
            b.bind(OuterFrameConfig.class).toInstance(new OuterFrameConfig() {
                @Override public boolean largeBank() { return largeBank; }
                @Override public FrameStyle frameStyle() { return style; }
                @Override public boolean allowChatMinimization() { return allow; }
            });
        }).injectMembers(plugin);
        add(ToplevelOsrsStretch.CHAT_CONTAINER, chat.widget);
        add(Chatbox.CHATAREA, messages.widget);
        add(Chatbox.CONTROLS, new Root(false).widget);
        bus.register(plugin);
        plugin.startUp();
        bus.post(new BeforeRender());
        assertEquals(165, chat.height);
    }

    @After
    public void stop()
    {
        plugin.shutDown();
        bus.unregister(plugin);
    }

    private boolean blocked(int button, int operation, MenuAction type)
    {
        MenuEntry entry = mock(MenuEntry.class);
        when(entry.getType()).thenReturn(type);
        when(entry.getIdentifier()).thenReturn(operation);
        when(entry.getParam0()).thenReturn(-1);
        when(entry.getParam1()).thenReturn(button);
        MenuOptionClicked click = new MenuOptionClicked(entry);
        bus.post(click);
        return click.isConsumed();
    }

    @Test
    public void onlyReselectingTheCurrentChannelIsBlocked()
    {
        assertFalse(new OuterFrameConfig() {}.allowChatMinimization());
        assertFalse(blocked(InterfaceID.Orbs.WORLDMAP, 1, MenuAction.CC_OP));
        int[] ids = {4, 7, 11, 15, 19, 23, 27};
        for (int selected = 0; selected < ids.length; ++selected)
        {
            when(client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(selected);
            for (int clicked = 0; clicked < ids.length; ++clicked)
            {
                assertEquals(selected == clicked, blocked((162 << 16) | ids[clicked], 1, MenuAction.CC_OP));
            }
        }
        verify(client, never()).setVarcIntValue(anyInt(), anyInt());
        verify(messages.widget, never()).setHidden(anyBoolean());
    }

    @Test
    public void allowReopeningAndOtherActions()
    {
        assertFalse(blocked(Chatbox.CHAT_ALL, 2, MenuAction.CC_OP));
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.RUNELITE));
        assertFalse(blocked(Chatbox.REPORTABUSE, 1, MenuAction.CC_OP));
        assertFalse(blocked(Bankmain.ITEMS, 1, MenuAction.CC_OP));
        when(messages.widget.isHidden()).thenReturn(true);
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        when(messages.widget.isHidden()).thenReturn(false);
        for (int view : new int[]{1337, -1, 7})
        {
            when(client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(view);
            assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        }
    }

    @Test
    public void respectsOptionAndLayoutChanges()
    {
        allow = true;
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        allow = false;
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        when(client.isResized()).thenReturn(false);
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        bus.post(new BeforeRender());
        when(client.isResized()).thenReturn(true);
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
    }

    private void settingsChanged(String key)
    {
        ConfigChanged event = new ConfigChanged();
        event.setGroup(OuterFrameConfig.GROUP);
        event.setKey(key);
        bus.post(event);
        bus.post(new BeforeRender());
    }

    @Test public void outsideHudUsesNativeChatEvenWithTheClassicMinimizeOptionOff()
    {
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        style = OuterFrameConfig.FrameStyle.CLEAR_VIEW;
        settingsChanged("frameStyle");
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        assertEquals(1, chat.hm);
        style = OuterFrameConfig.FrameStyle.NATIVE;
        settingsChanged("frameStyle");
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        assertEquals(1, chat.hm);
        style = OuterFrameConfig.FrameStyle.FIXED_STYLE;
        settingsChanged("frameStyle");
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        assertEquals(165, chat.height);
    }

    private void installBank()
    {
        Widget bank = mock(Widget.class);
        when(bank.getParentId()).thenReturn(Bankmain.INFINITE);
        when(bank.getOnLoadListener()).thenReturn(new Object[]{ScriptID.BANKMAIN_INIT});
        add(Bankmain.UNIVERSE, bank);
        Widget prompt = mock(Widget.class);
        when(prompt.isSelfHidden()).thenReturn(true);
        add(Chatbox.MES_LAYER, prompt);
        add(Chatbox.CHATDISPLAY, new Root(false).widget);
        add(Chatbox.MES_LAYER_HIDE, new Root(false).widget);
        for (int id : new int[]{Bankmain.INFINITE, Bankmain.ITEMS, Bankmain.SCROLLBAR})
        {
            add(id, new Root(false).widget);
        }
    }

    private void openBank()
    {
        installBank();
        modal.w = 512;
        modal.h = 334;
        modal.wm = modal.hm = 0;
        modal.widget.revalidate();
        add(ToplevelOsrsStretch.MAINMODAL, modal.widget);
        add(ToplevelOsrsStretch.VIEWPORT_TRACKER_FRONT, front.widget);
        add(ToplevelOsrsStretch.HUD_CONTAINER_FRONT, hud.widget);
        render(false);
        assertEquals(476, modal.height);
    }

    @Test public void bankStaysReachableAcrossInputCyclesWithoutAnotherPaint()
    {
        when(client.getCanvasHeight()).thenReturn(1009);
        openBank();
        assertEquals(441, scene.game.left);
        assertEquals(253, scene.game.top);
        clearInvocations(client);
        // Reproduce the observed reset. The item grid itself hasn't moved.
        scene.game.width = 1647;
        scene.game.height = 1009;
        front.height = 334;
        hud.width = 262;
        hud.height = modal.height = 169;
        chat.height = 165;
        int x = 768 - scene.game.left - front.left;
        int y = 491 - scene.game.top - front.top;
        assertTrue(x >= hud.width && y >= modal.height);
        bus.post(new PostClientTick());
        assertEquals(765, scene.game.width);
        assertEquals(503, scene.game.height);
        for (Root parent : new Root[]{front, hud, modal})
        {
            assertEquals(512, parent.width);
            assertEquals(476, parent.height);
            assertTrue(x < parent.width && y < parent.height);
        }
        assertEquals(23, chat.height);
        // Ordinary ticks and the eventual render must not repeat either resize.
        bus.post(new PostClientTick());
        bus.post(new BeforeRender());
        verify(client).runScript(904, ToplevelOsrsStretch.CONTROL, 1130);
        verify(client).runScript(839, Bankmain.UNIVERSE, Bankmain.INFINITE,
            Integer.MIN_VALUE, Integer.MIN_VALUE, Bankmain.SCROLLBAR, Bankmain.ITEMS);
        assertFalse(blocked(Bankmain.ITEMS, 1, MenuAction.CC_OP));
        assertFalse(blocked(0, 1, MenuAction.GAME_OBJECT_FIRST_OPTION));
        assertFalse(blocked(0, 0, MenuAction.WALK));
    }

    @Test public void repairsSmallBankWithoutChangingChatOrResizingItems()
    {
        openBank();
        largeBank = false;
        settingsChanged("largeBank");
        clearInvocations(client);
        hud.height = 169;
        bus.post(new PostClientTick());
        assertEquals(334, hud.height);
        assertEquals(334, modal.height);
        assertEquals(165, chat.height);
        verify(client, never()).runScript(any(Object[].class));
    }

    @Test public void earlyRepairRespectsChatDragAndOpenQuantityPrompt()
    {
        openBank();
        chat.left += 35;
        clearInvocations(client);
        bus.post(new PostClientTick());
        verify(client, never()).getWidget(Bankmain.UNIVERSE);
        assertEquals(35, chat.left);
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(1);
        modal.height = 169;
        bus.post(new PostClientTick());
        assertEquals(334, modal.height);
        assertEquals(165, chat.height);
        assertEquals(334, front.height);
        verify(client, never()).setVarcIntValue(anyInt(), anyInt());
    }

    private Root modernBank()
    {
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        Root viewport = new Root(false), control = new Root(false), container = new Root(false);
        when(viewport.widget.getParentId()).thenReturn(ToplevelPreEoc.GAMEFRAME);
        when(control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1131});
        add(ToplevelPreEoc.GAMEFRAME, new Root(false).widget);
        add(ToplevelPreEoc.CONTROL, control.widget);
        add(ToplevelPreEoc.VIEWPORT, viewport.widget);
        add(ToplevelPreEoc.VIEWPORT_TRACKER_FRONT, new Root(false).widget);
        add(ToplevelPreEoc.HUD_CONTAINER_FRONT, new Root(false).widget);
        container.w = 519;
        container.h = 165;
        container.y = 362;
        container.wm = container.hm = 0;
        container.widget.revalidate();
        add(ToplevelPreEoc.CHAT_CONTAINER, container.widget);
        modal.w = 516;
        modal.h = 335;
        modal.wm = modal.hm = 0;
        modal.widget.revalidate();
        add(ToplevelPreEoc.MAINMODAL, modal.widget);
        bus.post(new BeforeRender());
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        installBank();
        return container;
    }

    @Test public void modernBankGrowsOnlyTheFrontLayerAndLeavesTheChatTabsUsable()
    {
        Root container = modernBank();
        bus.post(new BeforeRender());
        bus.post(new BeforeRender());
        assertEquals(513, modal.width);
        assertEquals(477, modal.height);
        assertEquals(477, client.getWidget(Bankmain.INFINITE).getHeight());
        assertEquals(477, client.getWidget(ToplevelPreEoc.HUD_CONTAINER_FRONT).getHeight());
        assertEquals(335, client.getWidget(ToplevelPreEoc.VIEWPORT).getHeight());
        assertEquals(23, container.height);
        assertEquals(480, container.top);
        assertEquals(23, messages.top);
        assertEquals(0, client.getWidget(Chatbox.CONTROLS).getRelativeY());
        verify(client).runScript(839, Bankmain.UNIVERSE, Bankmain.INFINITE,
            Integer.MIN_VALUE, Integer.MIN_VALUE, Bankmain.SCROLLBAR, Bankmain.ITEMS);
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        bus.post(new BeforeRender());
        assertEquals(335, modal.height);
        assertEquals(165, container.height);
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        bus.post(new BeforeRender());
        assertEquals(477, modal.height);
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        nativeView(1);
        bus.post(new BeforeRender());
        assertEquals(335, modal.height);
        assertTrue(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        bus.post(new BeforeRender());
        assertEquals(477, modal.height);
        add(Bankmain.UNIVERSE, null);
        bus.post(new BeforeRender());
        assertEquals(335, modal.height);
        assertEquals(165, container.height);
        assertEquals(362, container.top);
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        verify(client, never()).setVarcIntValue(anyInt(), anyInt());
        verify(messages.widget, never()).setHidden(anyBoolean());
    }

    @Test public void modernPromptsAndSettingsRestoreChatAndTheBank()
    {
        Root container = modernBank();
        bus.post(new BeforeRender());
        assertEquals(23, container.height);
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(11);
        bus.post(new BeforeRender());
        assertEquals(165, container.height);
        assertEquals(335, modal.height);
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0);
        bus.post(new BeforeRender());
        assertEquals(23, container.height);
        largeBank = false;
        settingsChanged("largeBank");
        assertEquals(165, container.height);
        assertEquals(335, modal.height);
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        largeBank = true;
        settingsChanged("largeBank");
        assertEquals(23, container.height);
        style = OuterFrameConfig.FrameStyle.CLEAR_VIEW;
        settingsChanged("frameStyle");
        assertEquals(165, container.height);
        assertEquals(335, modal.height);
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
    }

    @Test public void transparentModernMessagesReturnOverTheSceneAfterBankSearch()
    {
        Root container = modernBank();
        when(client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(1);
        add(Chatbox.CHATDISPLAY, new Root(false).widget);
        add(Chatbox.MES_LAYER_HIDE, new Root(false).widget);
        Widget scene = client.getWidget(ToplevelPreEoc.VIEWPORT);
        bus.post(new BeforeRender());
        assertEquals(503, scene.getHeight());
        assertEquals(477, modal.height);
        assertEquals(23, container.height);
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(11);
        bus.post(new BeforeRender());
        assertEquals(335, scene.getHeight());
        assertEquals(335, modal.height);
        assertEquals(165, container.height);
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0);
        bus.post(new BeforeRender());
        assertEquals(477, modal.height);
        add(Bankmain.UNIVERSE, null);
        bus.post(new BeforeRender());
        assertEquals(503, scene.getHeight());
        assertEquals(165, container.height);
        assertEquals(335, client.getWidget(ToplevelPreEoc.HUD_CONTAINER_FRONT).getHeight());
        verify(messages.widget, never()).setHidden(anyBoolean());
    }

    @Test public void modernNativeFoldIsNeverAppliedTwiceAndSurvivesAVisit()
    {
        Root container = modernBank();
        nativeView(1337);
        bus.post(new BeforeRender());
        assertEquals(477, modal.height);
        assertEquals(165, container.height);
        assertEquals(503, client.getWidget(ToplevelPreEoc.VIEWPORT).getHeight());
        when(messages.widget.isSelfHidden()).thenReturn(false);
        bus.post(new BeforeRender());
        assertEquals(335, modal.height);
        when(messages.widget.isSelfHidden()).thenReturn(true);
        bus.post(new BeforeRender());
        assertEquals(477, modal.height);
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        nativeView(1);
        bus.post(new BeforeRender());
        assertEquals(335, modal.height);
        add(Bankmain.UNIVERSE, null);
        bus.post(new BeforeRender());
        assertEquals(23, container.height);
        assertTrue(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        bus.post(new BeforeRender());
        assertEquals(165, container.height);
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        verify(client, never()).setVarcIntValue(anyInt(), anyInt());
    }

    @Test public void modernUnknownBankAndFailedResizeLeaveNativeChatAlone()
    {
        Root container = modernBank();
        Widget bank = client.getWidget(Bankmain.UNIVERSE);
        when(bank.getOnLoadListener()).thenReturn(new Object[]{888});
        bus.post(new BeforeRender());
        assertEquals(165, container.height);
        assertEquals(335, modal.height);
        when(bank.getOnLoadListener()).thenReturn(new Object[]{ScriptID.BANKMAIN_INIT});
        doThrow(new IllegalStateException("Missing script")).when(client).runScript(
            839, Bankmain.UNIVERSE, Bankmain.INFINITE, Integer.MIN_VALUE,
            Integer.MIN_VALUE, Bankmain.SCROLLBAR, Bankmain.ITEMS);
        bus.post(new BeforeRender());
        assertEquals(165, container.height);
        assertEquals(335, modal.height);
        assertEquals(335, client.getWidget(ToplevelPreEoc.HUD_CONTAINER_FRONT).getHeight());
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
    }

    private void render(boolean open)
    {
        bus.post(new BeforeRender());
        int hiddenHeight = messages.widget.isSelfHidden() ? messages.height : 0;
        assertEquals(open ? 165 : 23, chat.height - hiddenHeight);
        assertEquals(503, chat.top + chat.height);
        verify(client, never()).setVarcIntValue(anyInt(), anyInt());
        verify(messages.widget, never()).setHidden(anyBoolean());
    }

    private void closeBank(boolean open)
    {
        add(Bankmain.UNIVERSE, null);
        render(open);
        assertEquals(334, modal.height);
    }

    private void nativeView(int channel)
    {
        when(client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(channel);
        when(messages.widget.isHidden()).thenReturn(channel == 1337);
        when(messages.widget.isSelfHidden()).thenReturn(channel == 1337);
    }

    @Test
    public void bankTabTogglesSpaceWithoutChangingTheDefaultAfterClosing()
    {
        openBank();
        closeBank(true);
        openBank();
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        render(true);
        assertEquals(334, modal.height);
        closeBank(true);
        openBank();
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        render(true);
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        render(false);
        assertEquals(476, modal.height);
        closeBank(true);
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        render(true);
    }

    @Test
    public void everyOtherChannelOpensChatWithoutSwallowingTheSwitch()
    {
        openBank();
        int[] tabs = {Chatbox.CHAT_ALL, Chatbox.CHAT_GAME, Chatbox.CHAT_PUBLIC, Chatbox.CHAT_PRIVATE,
            Chatbox.CHAT_FRIENDSCHAT, Chatbox.CHAT_CLAN, Chatbox.CHAT_TRADE};
        for (int n = 1; n <= tabs.length; n++)
        {
            int channel = n % tabs.length;
            assertFalse(blocked(tabs[channel], 1, MenuAction.CC_OP));
            nativeView(channel); // The unconsumed game action selects this tab.
            render(true);
            assertTrue(blocked(tabs[channel], 1, MenuAction.CC_OP));
            render(false);
        }
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        nativeView(1);
        render(true);
        assertFalse(blocked(Chatbox.CHAT_PUBLIC, 1, MenuAction.CC_OP));
        nativeView(2);
        render(true);
        closeBank(true);
    }

    @Test
    public void filtersAndPromptsLeaveTheBankChoiceIntact()
    {
        openBank();
        assertFalse(blocked(Chatbox.CHAT_ALL, 2, MenuAction.CC_OP));
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.RUNELITE));
        assertFalse(blocked(Chatbox.REPORTABUSE, 1, MenuAction.CC_OP));
        assertFalse(blocked(Bankmain.ITEMS, 1, MenuAction.CC_OP));
        render(false);
        checkPrompt(11, false);
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        render(true);
        checkPrompt(1, true);
        closeBank(true);
    }

    private void checkPrompt(int mode, boolean openAfterPrompt)
    {
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(mode);
        render(true);
        assertEquals(334, modal.height);
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0);
        render(openAfterPrompt);
    }

    @Test
    public void transparentChatReturnsWithTheFullSceneAndANewBankStartsFolded()
    {
        when(client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(1);
        openBank();
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        render(true);
        assertEquals(334, modal.height);
        assertEquals(476, client.getWidget(ToplevelOsrsStretch.VIEWPORT).getHeight());
        // A replacement bank can arrive without an intermediate empty frame.
        openBank();
        closeBank(true);
        assertEquals(476, client.getWidget(ToplevelOsrsStretch.VIEWPORT).getHeight());
        verify(client, never()).setVarbit(anyInt(), anyInt());
    }

    @Test
    public void restoredFoldClearsWhenTheLayoutIsReleased()
    {
        allow = true;
        settingsChanged(OuterFrameConfig.ALLOW_CHAT_MINIMIZATION);
        nativeView(1337);
        openBank();
        assertFalse(blocked(Chatbox.CHAT_PUBLIC, 1, MenuAction.CC_OP));
        nativeView(2);
        render(true);
        closeBank(false);
        when(client.isResized()).thenReturn(false);
        bus.post(new BeforeRender());
        when(client.isResized()).thenReturn(true);
        render(true);
        assertFalse(blocked(Chatbox.CHAT_PUBLIC, 1, MenuAction.CC_OP));
    }

    @Test
    public void restoreOpenChatEvenWhenRefoldedInBankWithMinimizationEnabled()
    {
        allow = true;
        settingsChanged(OuterFrameConfig.ALLOW_CHAT_MINIMIZATION);
        openBank();
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        render(true);
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        render(false);
        closeBank(true);
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
    }

    @Test
    public void restoreMinimizedAfterTemporaryChatAndAllowAnotherBankVisit()
    {
        allow = true;
        settingsChanged(OuterFrameConfig.ALLOW_CHAT_MINIMIZATION);
        nativeView(1337);
        openBank();
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        nativeView(1);
        render(true);
        closeBank(false);
        assertEquals(476, client.getWidget(ToplevelOsrsStretch.VIEWPORT).getHeight());
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(1);
        render(true);
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0);
        render(false);
        openBank();
        assertTrue(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        render(true);
        closeBank(false);
        assertTrue(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        render(true);
        assertEquals(334, client.getWidget(ToplevelOsrsStretch.VIEWPORT).getHeight());
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
    }

    @Test
    public void aDifferentChannelReopensTheRestoredFoldAndSettingsCanCancelIt()
    {
        allow = true;
        settingsChanged(OuterFrameConfig.ALLOW_CHAT_MINIMIZATION);
        nativeView(1337);
        openBank();
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        nativeView(0);
        render(true);
        closeBank(false);
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        nativeView(1);
        render(true);
        nativeView(1337);
        openBank();
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        nativeView(0);
        render(true);
        allow = false;
        settingsChanged(OuterFrameConfig.ALLOW_CHAT_MINIMIZATION);
        closeBank(true);
    }

    @Test
    public void disablingLargeBankRestoresTheUsualTabRules()
    {
        openBank();
        largeBank = false;
        settingsChanged("largeBank");
        render(true);
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        render(true);
        allow = true;
        settingsChanged(OuterFrameConfig.ALLOW_CHAT_MINIMIZATION);
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        closeBank(true);
    }

    @Test public void transparentChatMinimizesWithTheOptionOff()
    {
        openBank();
        closeBank(true);
        Widget view = client.getWidget(ToplevelOsrsStretch.VIEWPORT);
        assertFalse(allow);
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        when(client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(1);
        render(true);
        assertEquals(476, view.getHeight());
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        nativeView(1337); // The game hides the messages. The view was already full height.
        render(false);
        assertEquals(476, view.getHeight());
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        nativeView(0);
        render(true);
        assertEquals(476, view.getHeight());
        when(client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(0);
        render(true);
        assertEquals(334, view.getHeight());
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
    }

    @Test public void transparentChatMinimizedBeforeBankingIsMinimizedAfterwards()
    {
        when(client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(1);
        nativeView(1337);
        openBank();
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        nativeView(1);
        render(true);
        closeBank(false);
        assertTrue(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        render(true);
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
    }
}

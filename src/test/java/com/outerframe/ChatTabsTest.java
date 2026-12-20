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
import net.runelite.api.gameval.InterfaceID.Bankmain;
import net.runelite.api.gameval.InterfaceID.Chatbox;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.input.MouseManager;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ChatTabsTest
{
    private final Client client = new Scene().client;
    private final EventBus bus = new EventBus();
    private final OuterFramePlugin plugin = new OuterFramePlugin();
    private final Root chat = new Root(false);
    private final Root messages = new Root(false);
    private boolean allow;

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

    @Test
    public void largeBankAndSearchOperateIndependentlyOfTabClicks()
    {
        Widget bank = mock(Widget.class);
        when(bank.getParentId()).thenReturn(Bankmain.INFINITE);
        when(bank.getOnLoadListener()).thenReturn(new Object[]{ScriptID.BANKMAIN_INIT});
        add(Bankmain.UNIVERSE, bank);
        Widget prompt = mock(Widget.class);
        when(prompt.isSelfHidden()).thenReturn(true);
        add(Chatbox.MES_LAYER, prompt);
        for (int id : new int[]{Bankmain.INFINITE, Bankmain.ITEMS, Bankmain.SCROLLBAR,
            ToplevelOsrsStretch.VIEWPORT_TRACKER_FRONT, ToplevelOsrsStretch.HUD_CONTAINER_FRONT,
            ToplevelOsrsStretch.MAINMODAL})
        {
            add(id, new Root(false).widget);
        }
        bus.post(new BeforeRender());
        assertEquals(23, chat.height);
        allow = true;
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        assertFalse(blocked(Chatbox.CHAT_GAME, 1, MenuAction.CC_OP));
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(11);
        bus.post(new BeforeRender());
        assertEquals(165, chat.height);
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0);
        bus.post(new BeforeRender());
        assertEquals(23, chat.height);
        add(Bankmain.UNIVERSE, null);
        bus.post(new BeforeRender());
        assertEquals(165, chat.height);
        assertFalse(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
        allow = false;
        assertTrue(blocked(Chatbox.CHAT_ALL, 1, MenuAction.CC_OP));
    }
}

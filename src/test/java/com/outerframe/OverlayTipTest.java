package com.outerframe;

import com.google.inject.Guice;
import java.awt.Color;
import java.util.HashSet;
import java.util.Set;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.IterableHashTable;
import net.runelite.api.MessageNode;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptCallbackEvent;
import net.runelite.api.gameval.InterfaceID.Chatbox;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.config.ChatColorConfig;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class OverlayTipTest
{
    private static final String KEY = "overlayOriginTipSeen";
    private static final String GROUP = OuterFrameConfig.GROUP;
    private final Client client = mock(Client.class);
    private final Player player = mock(Player.class);
    private final ConfigManager configs = mock(ConfigManager.class);
    private final Widget messages = mock(Widget.class);
    private final MessageNode node = mock(MessageNode.class);
    private final EventBus bus = new EventBus();
    private final Set<String> seen = new HashSet<>();
    private String profile = "main";
    private OuterFramePlugin plugin;

    @Before public void setup()
    {
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(client.getWidget(Chatbox.CHATAREA)).thenReturn(messages);
        when(client.getLocalPlayer()).thenReturn(player);
        when(player.getWorldLocation()).thenReturn(new WorldPoint(3200, 3200, 0));
        when(configs.getConfiguration(GROUP, KEY)).thenAnswer(i -> seen.contains(profile) ? "true" : null);
        doAnswer(i -> { seen.add(profile); return null; }).when(configs).setConfiguration(GROUP, KEY, true);
        when(client.addChatMessage(eq(ChatMessageType.CONSOLE), eq(""), anyString(), isNull(), eq(false)))
            .thenReturn(node);
        start();
    }

    private void start()
    {
        plugin = new OuterFramePlugin();
        Guice.createInjector(b -> {
            b.bind(PluginManager.class).toProvider(() -> mock(PluginManager.class));
            b.bind(ConfigManager.class).toProvider(() -> configs);
            b.bind(Client.class).toProvider(() -> client);
            b.bind(ClientThread.class).toProvider(() -> mock(ClientThread.class));
            b.bind(OverlayManager.class).toProvider(() -> mock(OverlayManager.class));
            b.bind(MouseManager.class).toProvider(() -> mock(MouseManager.class));
            b.bind(OuterFrameConfig.class).toInstance(new OuterFrameConfig() {});
        }).injectMembers(plugin);
        bus.register(plugin);
        plugin.startUp();
    }

    @After public void stop()
    {
        plugin.shutDown();
        bus.unregister(plugin);
    }

    private void ticks(int count)
    {
        for (int i = 0; i < count; i++) bus.post(new GameTick());
    }

    private void state(GameState s)
    {
        when(client.getGameState()).thenReturn(s);
        GameStateChanged event = new GameStateChanged();
        event.setGameState(s);
        bus.post(event);
    }

    @Test public void onceAcrossHopsRestartsAndToggles()
    {
        state(GameState.LOGIN_SCREEN);
        ticks(3);
        state(GameState.LOGGED_IN);
        ticks(1);
        verifyNoInteractions(node);
        ticks(3);
        assertEquals(Set.of("main"), seen);
        state(GameState.HOPPING);
        state(GameState.LOGGED_IN);
        ticks(3);
        plugin.shutDown();
        ticks(2);
        plugin.startUp();
        ticks(3);
        stop();
        start();
        ticks(3);
        verify(node, times(1)).setRuneLiteFormatMessage(anyString());
        verify(configs, times(1)).setConfiguration(GROUP, KEY, true);
    }

    @Test public void waitingForVisibleChatDoesNotSpendTheTip()
    {
        when(client.getLocalPlayer()).thenReturn(null);
        ticks(3);
        when(client.getLocalPlayer()).thenReturn(player);
        when(player.getWorldLocation()).thenReturn(WorldPoint.fromRegion(12336, 12, 12, 0));
        ticks(3);
        when(player.getWorldLocation()).thenReturn(new WorldPoint(3200, 3200, 0));
        when(messages.isHidden()).thenReturn(true);
        ticks(3);
        when(messages.isHidden()).thenReturn(false);
        when(client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(2);
        ticks(3);
        assertTrue(seen.isEmpty());
        verifyNoInteractions(node);
        when(client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(1);
        ticks(3);
        verify(node).setRuneLiteFormatMessage(anyString());
    }

    @Test public void changingProfileDuringLoginUsesOnlyTheActiveProfile()
    {
        ticks(1);
        profile = "afk";
        bus.post(new ProfileChanged());
        ticks(3);
        assertEquals(Set.of("afk"), seen);
        profile = "main";
        bus.post(new ProfileChanged());
        ticks(3);
        profile = "afk";
        bus.post(new ProfileChanged());
        ticks(3);
        assertEquals(Set.of("main", "afk"), seen);
        verify(node, times(2)).setRuneLiteFormatMessage(anyString());
    }

    @Test public void updateNoticeAppearsOncePerStartAndKeepsTheTip() throws Exception
    {
        LayoutTest.Scene scene = new LayoutTest.Scene();
        when(scene.client.getRevision()).thenReturn(251);
        when(scene.control.widget.getOnLoadListener()).thenReturn(new Object[]{901});
        ClassicLayout paused = scene.layout;
        assertNull(paused.update());
        java.lang.reflect.Field field = OuterFramePlugin.class.getDeclaredField("layout");
        field.setAccessible(true);
        field.set(plugin, paused);
        ticks(5);
        verify(client, times(1)).addChatMessage(eq(ChatMessageType.CONSOLE), eq(""),
            contains("A game update changed the interface"), isNull(), eq(false));
        assertTrue(seen.contains("main"));
        verify(node, times(2)).setRuneLiteFormatMessage(anyString());
    }

    @Test public void failedInsertionRetriesWithoutMarkingSeen()
    {
        when(client.addChatMessage(eq(ChatMessageType.CONSOLE), eq(""), anyString(), isNull(), eq(false)))
            .thenReturn(null, node);
        ticks(2);
        assertTrue(seen.isEmpty());
        ticks(2);
        assertTrue(seen.contains("main"));
        verify(node).setRuneLiteFormatMessage(anyString());
    }

    @Test @SuppressWarnings("unchecked")
    public void localLineUsesRuneLiteGameColorsAndAnEscapedArrow()
    {
        ticks(3);
        String message = "<colHIGHLIGHT>[Reframe]<colNORMAL> Want your overlays to stay in place when resizing?"
            + "<br>Shift + right-click an overlay and select <colHIGHLIGHT>Overlay Origin -<gt> Minimap<colNORMAL>.";
        verify(client).addChatMessage(ChatMessageType.CONSOLE, "", message, null, false);
        verify(node).setRuneLiteFormatMessage(message);

        // Exercise the actual chat rendering callback in both chatbox modes.
        ChatColorConfig colors = mock(ChatColorConfig.class, CALLS_REAL_METHODS);
        when(colors.opaqueGameMessageHighlight()).thenReturn(new Color(0x223399));
        when(colors.transparentGameMessageHighlight()).thenReturn(new Color(0x99ddee));
        ChatMessageManager manager = Guice.createInjector(b -> {
            b.bind(Client.class).toProvider(() -> client);
            b.bind(ClientThread.class).toProvider(() -> mock(ClientThread.class));
            b.bind(ChatColorConfig.class).toProvider(() -> colors);
            b.bind(EventBus.class).toInstance(new EventBus());
        }).getInstance(ChatMessageManager.class);
        manager.onProfileChanged(new ProfileChanged());
        when(node.getType()).thenReturn(ChatMessageType.CONSOLE);
        when(node.getRuneLiteFormatMessage()).thenReturn(message);
        IterableHashTable<MessageNode> nodes = mock(IterableHashTable.class);
        when(nodes.get(7)).thenReturn(node);
        when(client.getMessages()).thenReturn(nodes);
        when(client.getIntStackSize()).thenReturn(2);
        when(client.getIntStack()).thenReturn(new int[]{0, 7});
        when(client.getObjectStackSize()).thenReturn(4);
        when(client.isResized()).thenReturn(true);
        ScriptCallbackEvent callback = new ScriptCallbackEvent();
        callback.setEventName("chatMessageBuilding");
        for (int mode : new int[]{0, 1})
        {
            Object[] stack = {"", "", message, ""};
            when(client.getObjectStack()).thenReturn(stack);
            when(client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(mode);
            manager.onScriptCallbackEvent(callback);
            assertEquals(message.replace("<colHIGHLIGHT>", mode == 0 ? "<col=223399>" : "<col=99ddee>")
                .replace("<colNORMAL>", mode == 0 ? "<col=000000>" : "<col=ffffff>"), stack[2]);
        }
    }
}

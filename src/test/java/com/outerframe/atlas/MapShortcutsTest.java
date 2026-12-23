package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Canvas;
import java.awt.EventQueue;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import javax.swing.JLayer;
import javax.swing.JPanel;
import javax.swing.JTextField;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.Keybind;
import net.runelite.client.eventbus.EventBus;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class MapShortcutsTest
{
    private final EventBus bus = new EventBus();
    private final OuterFrameConfig config = mock(OuterFrameConfig.class);
    private final BigWindow map = mock(BigWindow.class);
    private final Client client = mock(Client.class);
    private final Menu menu = mock(Menu.class);
    private final MapShortcuts shortcuts = new MapShortcuts(client, config, map);
    private final Canvas source = new Canvas();

    @Before
    public void start()
    {
        when(client.getMenu()).thenReturn(menu);
        when(config.pinnedMap()).thenReturn(true);
        when(config.mapHotkey()).thenReturn(Keybind.NOT_SET);
        map.visible = true;
        bus.register(shortcuts);
    }

    private MenuEntry entry(int widget, MenuAction type, String text)
    {
        MenuEntry entry = mock(MenuEntry.class);
        when(entry.getParam1()).thenReturn(widget);
        when(entry.getType()).thenReturn(type);
        when(entry.getOption()).thenReturn(text);
        return entry;
    }

    private void press(int button, int modifiers)
    {
        MouseEvent e = new MouseEvent(source, MouseEvent.MOUSE_PRESSED, 123L, modifiers, 31, 32, 1, false, button);
        assertSame(e, shortcuts.mousePressed(e));
        assertFalse(e.isConsumed());
    }

    private boolean click(MenuEntry entry)
    {
        MenuOptionClicked click = new MenuOptionClicked(entry);
        bus.post(click);
        return click.isConsumed();
    }

    @Test
    public void onlyAnUnmodifiedDirectLeftClickOpensTheDefaultView() throws Exception
    {
        MenuEntry normal = entry(InterfaceID.Orbs.WORLDMAP, MenuAction.CC_OP, "Open <col=ffff00>World Map</col>");
        press(1, 0);
        assertFalse(click(normal));
        when(config.globeExpands()).thenReturn(true);
        for (int flag : new int[]{MouseEvent.SHIFT_DOWN_MASK, MouseEvent.CTRL_DOWN_MASK,
            MouseEvent.ALT_DOWN_MASK, MouseEvent.META_DOWN_MASK})
        {
            press(1, flag);
            assertFalse(click(normal));
        }
        press(2, 0);
        assertFalse(click(normal));
        press(3, 0);
        assertFalse(click(normal));
        assertFalse(click(normal));
        press(1, 0);
        shortcuts.focusLost();
        assertFalse(click(normal));
        doAnswer(i -> { assertTrue(EventQueue.isDispatchThread()); return null; }).when(map).openDefault();
        press(1, MouseEvent.BUTTON1_DOWN_MASK);
        bus.post(new PostMenuSort());
        assertTrue(click(normal));
        assertFalse(click(normal));
        EventQueue.invokeAndWait(() -> {});
        verify(map, times(1)).openDefault();
        verifyNoInteractions(menu);
    }

    private void openMenu(int modifiers, MenuEntry... entries)
    {
        press(3, modifiers);
        MenuOpened opened = new MenuOpened();
        opened.setMenuEntries(entries);
        bus.post(opened);
        assertSame(entries, opened.getMenuEntries());
    }

    @Test
    public void explicitNativeMenuChoicesOverrideTheDefaultAndCanSwitchAnOpenView() throws Exception
    {
        when(config.globeExpands()).thenReturn(true);
        int id = InterfaceID.Orbs.WORLDMAP;
        MenuEntry floating = entry(id, MenuAction.CC_OP_LOW_PRIORITY, "Floating World Map");
        MenuEntry full = entry(id, MenuAction.CC_OP, "Fullscreen World Map");
        MenuEntry spaced = entry(id, MenuAction.CC_OP, "Full Screen <col=ffff00>World Map</col>");
        doAnswer(i -> { assertTrue(EventQueue.isDispatchThread()); return null; }).when(map).openFloating();
        doAnswer(i -> { assertTrue(EventQueue.isDispatchThread()); return null; }).when(map).expand();
        when(config.fullScreenDefault()).thenReturn(true);
        openMenu(0, full, floating);
        press(1, 0);
        // The menu may close and be sorted again before its operation arrives.
        bus.post(new PostMenuSort());
        assertTrue(click(floating));
        assertFalse(click(floating));
        EventQueue.invokeAndWait(() -> {});
        verify(map).openFloating();
        when(config.fullScreenDefault()).thenReturn(false);
        map.maximised = true;
        for (MenuEntry choice : new MenuEntry[]{full, spaced})
        {
            openMenu(0, choice, floating);
            when(client.isMenuOpen()).thenReturn(true);
            press(1, 0);
            assertTrue(click(choice));
            when(client.isMenuOpen()).thenReturn(false);
            bus.post(new PostMenuSort());
        }
        EventQueue.invokeAndWait(() -> {});
        verify(map, times(2)).expand();
        verify(map, never()).openDefault();
        verifyNoInteractions(menu);
    }

    @Test
    public void directNativeActionsAlwaysUseDefaultEvenWhenLeftClickHasBeenSwapped() throws Exception
    {
        when(config.globeExpands()).thenReturn(true);
        for (String choice : new String[]{"Floating World Map", "Fullscreen World Map", "Full Screen World Map"})
        {
            press(1, 0);
            assertTrue(click(entry(InterfaceID.OrbsOsmNomap.WORLDMAP, MenuAction.CC_OP, choice)));
        }
        EventQueue.invokeAndWait(() -> {});
        verify(map, times(3)).openDefault();
        verify(map, never()).openFloating();
        verify(map, never()).expand();
    }

    @Test
    public void unrelatedNativeAndPluginMenuActionsAreNeverModifiedOrIntercepted() throws Exception
    {
        when(config.globeExpands()).thenReturn(true);
        int id = InterfaceID.Orbs.WORLDMAP;
        MenuEntry callback = entry(id, MenuAction.CC_OP, "Fullscreen World Map");
        when(callback.onClick()).thenReturn(e -> fail("Foreign callback"));
        MenuEntry submenu = entry(id, MenuAction.CC_OP, "Floating World Map");
        when(submenu.getSubMenu()).thenReturn(menu);
        MenuEntry generic = entry(id, MenuAction.CC_OP, "World Map");
        MenuEntry[] entries = {
            entry(id, MenuAction.RUNELITE, "Clear ground markers"),
            entry(id, MenuAction.RUNELITE, "Import ground markers"),
            entry(id, MenuAction.RUNELITE, "Fullscreen World Map"),
            entry(id, MenuAction.CC_OP, "Store Floating World Map"),
            entry(id, MenuAction.CC_OP, "Fullscreen World Map settings"),
            entry(InterfaceID.Chatbox.CHAT_GAME, MenuAction.CC_OP, "Floating World Map"),
            callback, submenu, generic
        };
        for (MenuEntry selected : entries)
        {
            openMenu(0, entries);
            press(1, 0);
            assertFalse(click(selected));
            bus.post(new PostMenuSort());
        }
        when(client.isMenuOpen()).thenReturn(true);
        press(1, 0);
        assertFalse(click(generic));
        EventQueue.invokeAndWait(() -> {});
        verifyNoInteractions(map, menu);
        when(client.isMenuOpen()).thenReturn(false);
        press(1, 0);
        assertTrue(click(generic));
        EventQueue.invokeAndWait(() -> {});
        verify(map).openDefault();
    }

    @Test
    public void contextChoicesRespectDisabledIntegrationModifiersAndClaimedEvents() throws Exception
    {
        MenuEntry globe = entry(InterfaceID.OrbsNomap.ORB_WORLDMAP, MenuAction.CC_OP, "Floating World Map");
        openMenu(0, globe);
        press(1, 0);
        assertFalse(click(globe));
        bus.post(new PostMenuSort());
        when(config.globeExpands()).thenReturn(true);
        for (int modifier : new int[]{MouseEvent.SHIFT_DOWN_MASK, MouseEvent.CTRL_DOWN_MASK,
            MouseEvent.ALT_DOWN_MASK, MouseEvent.META_DOWN_MASK})
        {
            openMenu(modifier, globe);
            press(1, 0);
            assertFalse(click(globe));
            bus.post(new PostMenuSort());
            openMenu(0, globe);
            press(1, modifier);
            assertFalse(click(globe));
            bus.post(new PostMenuSort());
        }
        openMenu(0, globe);
        press(1, 0);
        MenuOptionClicked claimed = new MenuOptionClicked(globe);
        claimed.consume();
        bus.post(claimed);
        bus.post(new PostMenuSort());
        openMenu(0, globe);
        press(1, 0);
        when(config.pinnedMap()).thenReturn(false);
        assertFalse(click(globe));
        EventQueue.invokeAndWait(() -> {});
        verifyNoInteractions(map, menu);
    }

    @Test
    public void unavailableOrDisabledMapAndOtherPluginActionsPassThrough() throws Exception
    {
        when(config.globeExpands()).thenReturn(true);
        int id = InterfaceID.OrbsNomap.ORB_WORLDMAP;
        MenuEntry globe = entry(id, MenuAction.CC_OP, "World map");
        for (MenuEntry other : new MenuEntry[]{
            entry(InterfaceID.Chatbox.CHAT_GAME, MenuAction.CC_OP, "World Map"),
            entry(id, MenuAction.CC_OP, "Check"), entry(id, MenuAction.RUNELITE, "World Map"),
            entry(id, MenuAction.CC_OP, "Reset World Map markers") })
        {
            press(1, 0);
            assertFalse(click(other));
        }
        map.visible = false;
        press(1, 0);
        assertFalse(click(globe));
        map.visible = true;
        map.maximised = true;
        press(1, 0);
        assertFalse(click(globe));
        map.maximised = false;
        press(1, 0);
        when(config.pinnedMap()).thenReturn(false);
        assertFalse(click(globe));
        when(config.pinnedMap()).thenReturn(true);
        press(1, 0);
        MenuOptionClicked claimed = new MenuOptionClicked(globe);
        claimed.consume();
        bus.post(claimed);
        EventQueue.invokeAndWait(() -> {});
        verify(map, never()).openDefault();
        verifyNoInteractions(menu);
    }

    private KeyEvent key(int id, int code)
    {
        return new KeyEvent(source, id, 12L, 0, code, (char) code);
    }

    @Test
    public void escapeOnlyConsumesOnePressWhileExpanded() throws Exception
    {
        EventQueue.invokeAndWait(() -> {
            KeyEvent esc = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_ESCAPE);
            shortcuts.keyPressed(esc);
            assertFalse(esc.isConsumed());
            map.maximised = true;
            map.visible = false;
            shortcuts.keyPressed(esc);
            assertFalse(esc.isConsumed());
            map.visible = true;
            KeyEvent number = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_1);
            shortcuts.keyPressed(number);
            assertFalse(number.isConsumed());
            shortcuts.keyPressed(esc);
            assertTrue(esc.isConsumed());
            map.maximised = false;
            KeyEvent repeat = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_ESCAPE);
            shortcuts.keyPressed(repeat);
            assertTrue(repeat.isConsumed());
            KeyEvent up = key(KeyEvent.KEY_RELEASED, KeyEvent.VK_ESCAPE);
            shortcuts.keyReleased(up);
            assertTrue(up.isConsumed());
            KeyEvent next = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_ESCAPE);
            shortcuts.keyPressed(next);
            assertFalse(next.isConsumed());
            verify(map, times(1)).escape();
        });
    }

    @Test
    public void unpinnedMapUsesOnlyTheOptedInDirectGlobeClick() throws Exception
    {
        map.visible = false;
        map.canOpen = true;
        MenuEntry globe = entry(InterfaceID.Orbs.WORLDMAP, MenuAction.CC_OP, "Open World Map");
        press(1, 0);
        assertFalse(click(globe));
        when(config.globeExpands()).thenReturn(true);
        when(config.pinnedMap()).thenReturn(false);
        press(1, 0);
        assertFalse(click(globe));
        when(config.pinnedMap()).thenReturn(true);
        press(3, 0);
        assertFalse(click(globe));
        press(1, 0);
        assertTrue(click(globe));
        EventQueue.invokeAndWait(() -> {});
        verify(map).openDefault();
        verifyNoInteractions(menu);
    }

    private static KeyEvent m(java.awt.Component source, int id, int mods)
    {
        // Native keyboard peers set the extended key code RuneLite's Keybind uses.
        return new KeyEvent(source, id, 45L, mods, KeyEvent.VK_M, 'm')
        {
            @Override public int getExtendedKeyCode() { return KeyEvent.VK_M; }
        };
    }

    @Test
    public void specialGlobeActionsAndEnabledCtrlMAreLeftToTheGame() throws Exception
    {
        int ctrl = KeyEvent.CTRL_DOWN_MASK;
        when(config.globeExpands()).thenReturn(true);
        when(config.mapHotkey()).thenReturn(new Keybind(KeyEvent.VK_M, ctrl));
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        for (int bit : new int[]{VarbitID.PLAYER_IN_GAUNTLET, VarbitID.IN_CASTLE_DRAKAN_INSTANCE,
            VarbitID.IN_SANGVESTI_INSTANCE})
        {
            when(client.getVarbitValue(bit)).thenReturn(1);
            bus.post(new ClientTick());
            String action = MapContext.globeAction(client);
            assertNotNull(action);
            press(1, 0);
            assertFalse(click(entry(InterfaceID.Orbs.WORLDMAP, MenuAction.CC_OP, action)));
            press(1, 0);
            assertFalse(click(entry(InterfaceID.Orbs.WORLDMAP, MenuAction.CC_OP, "Floating World Map")));
            var down = m(source, KeyEvent.KEY_PRESSED, ctrl);
            shortcuts.keyPressed(down);
            assertFalse(down.isConsumed());
            var up = m(source, KeyEvent.KEY_RELEASED, ctrl);
            shortcuts.keyReleased(up);
            assertFalse(up.isConsumed());
            when(client.getVarbitValue(bit)).thenReturn(0);
        }
        EventQueue.invokeAndWait(() -> {});
        verifyNoInteractions(map, menu);
        when(client.getVarbitValue(VarbitID.PLAYER_IN_GAUNTLET)).thenReturn(1);
        when(client.getVarbitValue(VarbitID.SETTINGS_WORLD_MAP_HOTKEY_DISABLED)).thenReturn(1);
        bus.post(new ClientTick());
        var down = m(source, KeyEvent.KEY_PRESSED, ctrl);
        shortcuts.keyPressed(down);
        assertTrue(down.isConsumed());
        shortcuts.keyReleased(m(source, KeyEvent.KEY_RELEASED, ctrl));
        EventQueue.invokeAndWait(() -> {});
        when(client.getVarbitValue(VarbitID.SETTINGS_WORLD_MAP_HOTKEY_DISABLED)).thenReturn(0);
        when(config.mapHotkey()).thenReturn(new Keybind(KeyEvent.VK_M, 0));
        bus.post(new ClientTick());
        down = m(source, KeyEvent.KEY_PRESSED, 0);
        shortcuts.keyPressed(down);
        assertTrue(down.isConsumed());
        EventQueue.invokeAndWait(() -> {});
        verify(map, times(2)).openDefault();
    }

    @Test
    public void unpinnedToggleMatchesExactChordAndConsumesOnlyItsOwnRepeats() throws Exception
    {
        int ctrl = KeyEvent.CTRL_DOWN_MASK;
        when(config.mapHotkey()).thenReturn(new Keybind(KeyEvent.VK_M, ctrl));
        map.visible = false;
        map.canOpen = true;
        doAnswer(i -> {
            assertTrue(EventQueue.isDispatchThread());
            map.visible = map.maximised = true;
            return null;
        }).when(map).openDefault();
        doAnswer(i -> {
            assertTrue(EventQueue.isDispatchThread());
            map.visible = map.maximised = false;
            return true;
        }).when(map).escape();
        for (int modifiers : new int[]{0, KeyEvent.ALT_DOWN_MASK, ctrl | KeyEvent.SHIFT_DOWN_MASK})
        {
            KeyEvent wrong = m(source, KeyEvent.KEY_PRESSED, modifiers);
            shortcuts.keyPressed(wrong);
            assertFalse(wrong.isConsumed());
        }
        KeyEvent first = m(source, KeyEvent.KEY_PRESSED, ctrl);
        shortcuts.keyPressed(first);
        assertTrue(first.isConsumed());
        EventQueue.invokeAndWait(() -> {});
        assertTrue(map.maximised);
        KeyEvent repeat = m(source, KeyEvent.KEY_PRESSED, ctrl);
        shortcuts.keyPressed(repeat);
        assertTrue(repeat.isConsumed());
        KeyEvent other = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_B);
        shortcuts.keyPressed(other);
        assertFalse(other.isConsumed());
        for (char value : new char[]{'m','b'})
        {
            KeyEvent typed = new KeyEvent(source, KeyEvent.KEY_TYPED, 46L, ctrl, KeyEvent.VK_UNDEFINED, value);
            shortcuts.keyTyped(typed);
            assertEquals(value == 'm', typed.isConsumed());
        }
        KeyEvent up = m(source, KeyEvent.KEY_RELEASED, 0);
        shortcuts.keyReleased(up);
        assertTrue(up.isConsumed());
        shortcuts.keyPressed(m(source, KeyEvent.KEY_PRESSED, ctrl));
        EventQueue.invokeAndWait(() -> {});
        assertFalse(map.visible);
        verify(map).openDefault();
        verify(map).escape();
    }

    @Test
    public void hotkeyRequiresAvailableCanvasAndMapAndRespectsConsumedKeys() throws Exception
    {
        KeyEvent press = m(source, KeyEvent.KEY_PRESSED, 0);
        shortcuts.keyPressed(press);
        assertFalse(press.isConsumed());
        when(config.mapHotkey()).thenReturn(new Keybind(KeyEvent.VK_M, 0));
        map.visible = false;
        shortcuts.keyPressed(press);
        assertFalse(press.isConsumed());
        map.canOpen = true;
        when(config.pinnedMap()).thenReturn(false);
        shortcuts.keyPressed(press);
        assertFalse(press.isConsumed());
        when(config.pinnedMap()).thenReturn(true);
        press.consume();
        shortcuts.keyPressed(press);
        EventQueue.invokeAndWait(() -> {});
        verify(map, never()).openDefault();
        verify(map, never()).escape();
    }

    @Test
    public void focusedSearchKeepsTextWhileTheMapLayerCanStillCloseAndReturnKeys() throws Exception
    {
        EventQueue.invokeAndWait(() -> {
            map.maximised = true;
            var layer = map.new FirstClick();
            var root = new JLayer<javax.swing.JComponent>(new JPanel());
            var field = new JTextField("Lum");
            when(config.mapHotkey()).thenReturn(new Keybind(KeyEvent.VK_M, 0));
            KeyEvent letter = m(field, KeyEvent.KEY_PRESSED, 0);
            layer.processKeyEvent(letter, root);
            assertFalse(letter.isConsumed());
            verify(map, never()).escape();
            when(config.mapHotkey()).thenReturn(new Keybind(KeyEvent.VK_M, KeyEvent.CTRL_DOWN_MASK));
            KeyEvent close = m(field, KeyEvent.KEY_PRESSED, KeyEvent.CTRL_DOWN_MASK);
            layer.processKeyEvent(close, root);
            assertTrue(close.isConsumed());
            verify(map).escape();
            map.maximised = false;
            KeyEvent repeat = m(source, KeyEvent.KEY_PRESSED, KeyEvent.CTRL_DOWN_MASK);
            shortcuts.keyPressed(repeat);
            assertTrue(repeat.isConsumed());
            verify(map, never()).openDefault();
            shortcuts.keyReleased(m(source, KeyEvent.KEY_RELEASED, 0));
            shortcuts.keyPressed(m(source, KeyEvent.KEY_PRESSED, KeyEvent.CTRL_DOWN_MASK));
            verify(map).openDefault();
        });
    }

    @Test
    public void ordinaryLettersPassThroughGameTextEntryAndFocusLossReleasesTheLatch() throws Exception
    {
        when(config.mapHotkey()).thenReturn(new Keybind(KeyEvent.VK_M, 0));
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(11, 0, 0);
        when(client.getVarcStrValue(VarClientID.CHATINPUT)).thenReturn("", "Hel", "");
        for (int i = 0; i < 2; i++)
        {
            bus.post(new ClientTick());
            KeyEvent press = m(source, KeyEvent.KEY_PRESSED, 0);
            shortcuts.keyPressed(press);
            assertFalse(press.isConsumed());
        }
        bus.post(new ClientTick());
        EventQueue.invokeAndWait(() -> {
            shortcuts.keyPressed(m(source, KeyEvent.KEY_PRESSED, 0));
            shortcuts.focusLost();
            shortcuts.keyPressed(m(source, KeyEvent.KEY_PRESSED, 0));
            verify(map, times(2)).openDefault();
        });
    }
}

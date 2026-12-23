package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.EventQueue;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.text.JTextComponent;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.client.config.Keybind;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.util.Text;

/** Map shortcuts from keyboard input and the OSRS globe. The native menu is never rewritten. */
final class MapShortcuts extends MouseAdapter implements KeyListener
{
    private final Client client;
    private final OuterFrameConfig config;
    private final BigWindow window;
    private enum Source { DIRECT, MENU, BLOCKED }
    private enum View { DEFAULT, FLOATING, FULL_SCREEN }
    private final AtomicReference<Source> press = new AtomicReference<>();
    private volatile Source source = Source.DIRECT;
    private volatile boolean gameEditing;
    private volatile boolean nativeShortcut;
    private boolean restoring;
    private int heldKey;
    private char heldChar = KeyEvent.CHAR_UNDEFINED;

    MapShortcuts(Client client, OuterFrameConfig config, BigWindow window)
    {
        this.client = client;
        this.config = config;
        this.window = window;
        window.shortcuts = this;
    }

    // An unpinned map has no visible window until the user explicitly opens it.
    private boolean available()
    {
        return (window.visible || window.canOpen) && config.pinnedMap();
    }

    private boolean globeEnabled()
    {
        return config.globeExpands() && available();
    }

    // The game offers a globe in normal, minimised and alternate minimap layouts.
    private static boolean globe(int widget)
    {
        switch (widget)
        {
            case InterfaceID.Orbs.ORB_WORLDMAP:
            case InterfaceID.Orbs.WORLDMAP:
            case InterfaceID.OrbsNomap.ORB_WORLDMAP:
            case InterfaceID.OrbsNomap.WORLDMAP:
            case InterfaceID.OrbsOsm.ORB_WORLDMAP:
            case InterfaceID.OrbsOsm.WORLDMAP:
            case InterfaceID.OrbsOsmNomap.ORB_WORLDMAP:
            case InterfaceID.OrbsOsmNomap.WORLDMAP:
                return true;
            default:
                return false;
        }
    }

    private static View nativeMap(MenuEntry entry)
    {
        if (entry == null || !globe(entry.getParam1())
            || (entry.getType() != MenuAction.CC_OP && entry.getType() != MenuAction.CC_OP_LOW_PRIORITY)
            || entry.getOption() == null || entry.onClick() != null || entry.getSubMenu() != null)
        {
            return null;
        }
        switch (Text.removeTags(entry.getOption()).trim().toLowerCase(Locale.ROOT))
        {
            case "world map":
            case "open world map":
                return View.DEFAULT;
            case "floating world map":
                return View.FLOATING;
            case "fullscreen world map":
            case "full screen world map":
                return View.FULL_SCREEN;
            default:
                return null;
        }
    }

    @Override
    public MouseEvent mousePressed(MouseEvent e)
    {
        // The native menu can close before its operation arrives. Remember where
        // this plain left press occurred, without consuming or changing the input.
        int keys = MouseEvent.SHIFT_DOWN_MASK | MouseEvent.CTRL_DOWN_MASK | MouseEvent.ALT_DOWN_MASK
            | MouseEvent.META_DOWN_MASK | MouseEvent.ALT_GRAPH_DOWN_MASK;
        if (e.isConsumed() || (e.getModifiersEx() & keys) != 0)
        {
            press.set(Source.BLOCKED);
        }
        else
        {
            boolean plain = !e.isPopupTrigger() && e.getButton() == MouseEvent.BUTTON1
                && (e.getModifiersEx() & ~MouseEvent.BUTTON1_DOWN_MASK) == 0;
            press.set(plain && globeEnabled() ? source : null);
        }
        return e;
    }

    @Subscribe
    public void onMenuOpened(MenuOpened ignored)
    {
        // A modifier used to open a menu is significant even if released before selection.
        source = press.getAndSet(null) == Source.BLOCKED ? Source.BLOCKED : Source.MENU;
    }

    @Subscribe
    public void onPostMenuSort(PostMenuSort ignored)
    {
        if (source != Source.DIRECT && !client.isMenuOpen()) source = Source.DIRECT;
    }

    @Subscribe(priority = -10)
    public void onMenuOptionClicked(MenuOptionClicked event)
    {
        Source click = press.getAndSet(null);
        if (click == null || click == Source.BLOCKED || event.isConsumed() || !globeEnabled()) return;
        View option = nativeMap(event.getMenuEntry());
        // A stale menu or a swapped left click can still carry the ordinary action label.
        if (option == null || MapContext.globeAction(client) != null) return;
        if (click == Source.DIRECT)
        {
            // A native map option may have been swapped to left-click. The player's
            // default is used there regardless of which label OSRS displays.
            if (source != Source.DIRECT || client.isMenuOpen() || window.maximised) return;
        }
        else if (option == View.DEFAULT)
        {
            return;
        }
        event.consume();
        EventQueue.invokeLater(() -> {
            if (!globeEnabled()) return;
            if (click == Source.DIRECT)
            {
                if (!window.maximised) window.openDefault();
            }
            else if (option == View.FLOATING)
            {
                window.openFloating();
            }
            else
            {
                window.expand();
            }
        });
    }

    /** Keep ordinary keys available for entering and navigating text, including search suggestions. */
    private static boolean editingKey(Keybind bind)
    {
        int code = bind.getKeyCode();
        return (bind.getModifiers() & (KeyEvent.CTRL_DOWN_MASK | KeyEvent.ALT_DOWN_MASK | KeyEvent.META_DOWN_MASK)) == 0
            && !(code >= KeyEvent.VK_F1 && code <= KeyEvent.VK_F12)
            && !(code >= KeyEvent.VK_F13 && code <= KeyEvent.VK_F24);
    }

    /** Sample game input on the client thread. Never keep the text or read widgets from Swing. */
    @Subscribe
    public void onClientTick(ClientTick ignored)
    {
        // The OSRS orb uses Ctrl+M for its special first operation in these instances.
        // Keep the player's binding intact and let the original event reach the game.
        nativeShortcut = client.getGameState() == GameState.LOGGED_IN
            && MapContext.globeAction(client) != null && MapContext.permitsHotkey(client);
        Keybind bind = config.mapHotkey();
        if (bind == null || bind.getKeyCode() == KeyEvent.VK_UNDEFINED || !editingKey(bind))
        {
            gameEditing = false;
            return;
        }
        String chat = client.getVarcStrValue(VarClientID.CHATINPUT);
        gameEditing = client.getFocusedInputFieldWidget() != null
            || client.getVarcIntValue(VarClientID.MESLAYERMODE) != 0
            || (chat != null && !chat.isEmpty())
            || (client.getVarcIntValue(VarClientID.WORLDMAP_SEARCHING) == 1
                && client.getWidget(InterfaceID.Worldmap.MAPLIST_DISPLAY) != null);
    }

    /** A focused map field sends its keys here instead of RuneLite's game canvas. */
    void mapKey(KeyEvent event)
    {
        switch (event.getID())
        {
            case KeyEvent.KEY_PRESSED: press(event, event.getComponent() instanceof JTextComponent); break;
            case KeyEvent.KEY_RELEASED: keyReleased(event); break;
            case KeyEvent.KEY_TYPED: keyTyped(event); break;
        }
    }

    @Override
    public void keyPressed(KeyEvent e)
    {
        press(e, gameEditing || e.getComponent() instanceof JTextComponent);
    }

    private void press(KeyEvent e, boolean editing)
    {
        if (e.isConsumed())
        {
            return;
        }
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_ESCAPE)
        {
            // Escape only dismisses an expanded map. Map-local transient actions are handled by BigWindow.
            if (restoring || (window.visible && window.maximised))
            {
                e.consume();
                if (!restoring)
                {
                    restoring = true;
                    dispatch(true, true);
                }
            }
            return;
        }
        if (code == KeyEvent.VK_UNDEFINED || Keybind.getModifierForKeyCode(code) != null)
        {
            return; // Never take a modifier alone, especially Shift used to plan routes.
        }
        if (nativeShortcut && code == KeyEvent.VK_M && e.getModifiersEx() == KeyEvent.CTRL_DOWN_MASK)
        {
            if (code == heldKey) clearHotkey();
            return;
        }
        if (code == heldKey)
        {
            heldChar = e.getKeyChar();
            e.consume();
            return;
        }

        Keybind binding = config.mapHotkey();
        if (binding == null || binding.getKeyCode() == KeyEvent.VK_UNDEFINED
            || !matches(binding, e) || !available() || (window.maximised && !window.visible))
        {
            return;
        }
        // Leave typing and editing keys alone in search, amount prompts and chat.
        if (editing && (editingKey(binding) || e.isAltGraphDown()))
        {
            return;
        }
        heldKey = code;
        heldChar = e.getKeyChar();
        e.consume();
        dispatch(window.maximised, false);
    }

    private static boolean matches(Keybind binding, KeyEvent e)
    {
        // Some AWT sources supply only the regular key code.
        return e.getExtendedKeyCode() == KeyEvent.VK_UNDEFINED
            ? binding.equals(new Keybind(e.getKeyCode(), e.getModifiersEx())) : binding.matches(e);
    }

    private void dispatch(boolean close, boolean escape)
    {
        Runnable action = () -> {
            if (!escape && !available()) return;
            if (close)
            {
                if (window.visible && window.maximised) window.escape();
            }
            else if (!window.maximised)
            {
                window.openDefault();
            }
        };
        if (EventQueue.isDispatchThread()) action.run();
        else EventQueue.invokeLater(action);
    }

    @Override
    public void keyReleased(KeyEvent e)
    {
        if (restoring && e.getKeyCode() == KeyEvent.VK_ESCAPE)
        {
            restoring = false;
            e.consume();
        }
        else if (heldKey != KeyEvent.VK_UNDEFINED && e.getKeyCode() == heldKey)
        {
            clearHotkey();
            e.consume();
        }
    }

    @Override
    public void keyTyped(KeyEvent e)
    {
        if ((restoring && e.getKeyChar() == KeyEvent.VK_ESCAPE)
            || (heldChar != KeyEvent.CHAR_UNDEFINED && e.getKeyChar() == heldChar))
        {
            e.consume();
        }
    }

    private void clearHotkey()
    {
        heldKey = KeyEvent.VK_UNDEFINED;
        heldChar = KeyEvent.CHAR_UNDEFINED;
    }

    @Override
    public void focusLost()
    {
        press.set(null);
        restoring = false;
        clearHotkey();
    }
}

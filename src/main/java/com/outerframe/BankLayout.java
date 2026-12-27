package com.outerframe;

import net.runelite.api.Client;
import net.runelite.api.ScriptID;
import net.runelite.api.gameval.InterfaceID.Bankmain;
import net.runelite.api.gameval.InterfaceID.Chatbox;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.InterfaceID.ToplevelPreEoc;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Fold chat and size the standard bank's parents. OSRS owns its item grid and scrollbars. */
final class BankLayout
{
    private static final Logger LOG = LoggerFactory.getLogger(BankLayout.class);
    private static final Integer BANK_INIT = ScriptID.BANKMAIN_INIT;
    // Revision 243. This clientscript forwards six arguments to BANKMAIN_SIZE_CHECK
    // as a nested call, which also makes them visible to RuneLite Bank Tags.
    private static final int BANK_RESIZE_TIMER = 839;
    static final int CHAT_WIDTH = 519;
    private static final int CHANNELS = 23;
    private final Client client;
    private final boolean modern;
    private final int modalId, chatId;
    private final PanelSlot modal, chat;
    private final PanelSlot messages = new PanelSlot(Chatbox.CHATAREA);
    private final PanelSlot channels = new PanelSlot(Chatbox.CONTROLS);
    private final PanelSlot layer = new PanelSlot(Bankmain.INFINITE);
    // A visit spans both bank sizes, including periods when a prompt owns chat.
    // Only current owns the expanded widget bounds.
    private Widget visit;
    private boolean showingChat;
    private boolean restoreMinimized;
    private Widget current;
    private boolean unavailable;

    BankLayout(Client client, boolean modern)
    {
        this.client = client;
        this.modern = modern;
        modalId = modern ? ToplevelPreEoc.MAINMODAL : ToplevelOsrsStretch.MAINMODAL;
        chatId = modern ? ToplevelPreEoc.CHAT_CONTAINER : ToplevelOsrsStretch.CHAT_CONTAINER;
        modal = new PanelSlot(modalId);
        chat = new PanelSlot(chatId);
    }

    boolean needsRepair()
    {
        return chat.needsRepair(client) || current != null && (modal.needsRepair(client) || layer.needsRepair(client));
    }

    boolean expanded()
    {
        return current != null;
    }

    private boolean standardBank(Widget bank)
    {
        if (bank == null || bank.isHidden() || bank.getParentId() != Bankmain.INFINITE)
        {
            return false;
        }
        Object[] init = bank.getOnLoadListener();
        return init != null && init.length > 0 && BANK_INIT.equals(init[0])
            && client.getWidget(Bankmain.INFINITE) != null
            && client.getWidget(modalId) != null
            && client.getWidget(Bankmain.ITEMS) != null && client.getWidget(Bankmain.SCROLLBAR) != null;
    }

    boolean prepare(boolean enabled, boolean allowMinimization, boolean nativeMinimized)
    {
        Widget bank = enabled && !unavailable ? client.getWidget(Bankmain.UNIVERSE) : null;
        if (!standardBank(bank))
        {
            bank = null;
        }
        if (visit != bank)
        {
            visit = bank;
            showingChat = false;
            if (visit != null)
            {
                // A previous visit may already have restored a visual fold.
                restoreMinimized |= nativeMinimized;
            }
        }
        // If the game still owns the collapse, no visual override is needed.
        if (!allowMinimization || (visit == null && nativeMinimized))
        {
            restoreMinimized = false;
        }
        return visit != null && !showingChat && canFoldChat();
    }

    boolean restoredFold()
    {
        return visit == null && restoreMinimized;
    }

    /** Return true only for reselecting a tab whose native click would hide the messages. */
    boolean chatTab(boolean reselected)
    {
        if (visit != null && !unavailable && visit == client.getWidget(Bankmain.UNIVERSE))
        {
            if (canFoldChat())
            {
                showingChat = !reselected || !showingChat;
            }
            return reselected;
        }
        if (restoredFold())
        {
            restoreMinimized = false;
            return reselected;
        }
        return false;
    }

    private boolean canFoldChat()
    {
        if (client.getWidget(modern ? ToplevelPreEoc.VIEWPORT_TRACKER_FRONT : ToplevelOsrsStretch.VIEWPORT_TRACKER_FRONT) == null
            || client.getWidget(modern ? ToplevelPreEoc.HUD_CONTAINER_FRONT : ToplevelOsrsStretch.HUD_CONTAINER_FRONT) == null
            || client.getVarcIntValue(VarClientID.MESLAYERMODE) != 0)
        {
            return false;
        }
        Widget prompt = client.getWidget(Chatbox.MES_LAYER);
        Widget tabs = client.getWidget(Chatbox.CONTROLS);
        return prompt != null && prompt.isSelfHidden() && client.getWidget(Chatbox.CHATAREA) != null
            && tabs != null && (!modern || !tabs.isHidden()) && client.getWidget(chatId) != null;
    }

    // A native fold already hides the body. Only clip it during our temporary folds.
    void positionChat(int height, boolean clip)
    {
        if (modern && !clip)
        {
            restoreChat(true);
            return;
        }
        int body = clip ? 0 : FixedPanels.MESSAGE_HEIGHT;
        chat.fit(client, 0, height - CHANNELS - body, CHAT_WIDTH, body + CHANNELS);
        messages.fit(client, 0, clip ? CHANNELS : 0, CHAT_WIDTH, FixedPanels.MESSAGE_HEIGHT);
        channels.fit(client, 0, body, CHAT_WIDTH, CHANNELS);
    }

    private void restoreChat(boolean attached)
    {
        channels.restore(client, attached);
        messages.restore(client, attached);
        chat.restore(client, attached);
    }

    boolean apply(boolean grow, int width, int height)
    {
        if (!grow)
        {
            restore(true, true);
            return false;
        }
        Widget bank = client.getWidget(Bankmain.UNIVERSE);
        boolean entering = bank != current;
        current = bank;
        boolean modalChanged = modal.fit(client, 0, 0, width, height);
        boolean resized = layer.fit(client, 0, 0, width, height);
        if ((entering || modalChanged || resized) && !refresh())
        {
            restore(true, false);
            return false;
        }
        return true;
    }

    void release(boolean attached)
    {
        visit = null;
        showingChat = false;
        restoreMinimized = false;
        // The native size timer picks up the restored parent on the next game cycle.
        // Avoid running any scripts during logout or while replacing a widget tree.
        restore(attached, false);
        restoreChat(attached);
    }

    private void restore(boolean attached, boolean refreshNow)
    {
        if (current == null)
        {
            return;
        }
        Widget previous = current;
        current = null;
        layer.restore(client, attached);
        modal.restore(client, attached);
        if (refreshNow && attached && previous == client.getWidget(Bankmain.UNIVERSE) && standardBank(previous))
        {
            refresh();
        }
    }

    private boolean refresh()
    {
        // These sentinels are the game's initial previous-width and previous-height values.
        // Do not re-run BANKMAIN_INIT here, as that would reset search and other input.
        try
        {
            client.runScript(BANK_RESIZE_TIMER, Bankmain.UNIVERSE, Bankmain.INFINITE,
                Integer.MIN_VALUE, Integer.MIN_VALUE, Bankmain.SCROLLBAR, Bankmain.ITEMS);
            return true;
        }
        catch (RuntimeException e)
        {
            unavailable = true;
            LOG.warn("Large bank paused after a resize error. Toggle Reframe to retry.", e);
            return false;
        }
    }
}

package com.outerframe;

import com.outerframe.FixedPanels.ChatMode;
import com.outerframe.PinnedMapHost.Mode;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.InterfaceID.ToplevelPreEoc;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;

/** Resize the viewport directly. Only Modern Fixed-style can temporarily fold chat for banking. */
final class OutsideHud
{
    final Widget viewport;
    final BankLayout bank;
    boolean tall;
    private final PanelSlot scene, back, front, backHud, frontHud;
    private final PanelSlot inventory = new PanelSlot(ToplevelPreEoc.SIDE_CONTAINER, 561, 168, 204, 263);

    OutsideHud(Widget viewport, boolean modern, BankLayout bank)
    {
        this.viewport = viewport;
        this.bank = bank;
        scene = new PanelSlot(modern ? ToplevelPreEoc.VIEWPORT : ToplevelOsrsStretch.VIEWPORT);
        back = new PanelSlot(modern ? ToplevelPreEoc.VIEWPORT_TRACKER_BACK : ToplevelOsrsStretch.VIEWPORT_TRACKER_BACK);
        front = new PanelSlot(modern ? ToplevelPreEoc.VIEWPORT_TRACKER_FRONT : ToplevelOsrsStretch.VIEWPORT_TRACKER_FRONT);
        backHud = new PanelSlot(modern ? ToplevelPreEoc.HUD_CONTAINER_BACK : ToplevelOsrsStretch.HUD_CONTAINER_BACK);
        frontHud = new PanelSlot(modern ? ToplevelPreEoc.HUD_CONTAINER_FRONT : ToplevelOsrsStretch.HUD_CONTAINER_FRONT);
    }

    boolean needsRepair(Client client)
    {
        return front.needsRepair(client) || frontHud.needsRepair(client)
            || scene.needsRepair(client) || bank != null && bank.needsRepair();
    }

    void apply(Client client, Frame frame, boolean largeBank)
    {
        // Sample once so the scene, HUD and painted edge move together on the same frame.
        boolean collapsed = bank != null && client.getVarcIntValue(VarClientID.CHAT_VIEW) == FixedPanels.COLLAPSED_CHAT;
        // Modern always allows native minimization. Disabling Large bank also releases any temporary fold.
        boolean grow = bank != null && bank.prepare(largeBank, largeBank, collapsed);
        ChatMode mode = bank == null ? ChatMode.STANDARD
            : FixedPanels.chatMode(client, ToplevelPreEoc.CHAT_CONTAINER, collapsed, bank.restoredFold());
        boolean minimized = mode == ChatMode.MINIMIZED;
        tall = mode != ChatMode.STANDARD;
        if (collapsed && !tall) grow = false; // A prompt or dialogue has reopened the chat area.
        int w = frame.sceneWidth;
        int h = frame.sceneHeight(tall);
        scene.fit(client, 0, 0, w, h);
        // The game's health bar HUD reserves the chat and sidebar itself. Keep the tracker parents
        // full-size, including after OSRS refreshes them from the smaller viewport.
        back.fit(client, 0, 0, frame.width, frame.height);
        front.fit(client, 0, 0, frame.width, frame.height);
        // The world can extend behind messages, tabs and Clear View's controls. Size the game's
        // own front HUD to stay clear of them. RuneLite still places its overlay anchors itself.
        boolean clearView = bank == null, extend = grow || minimized;
        int frontWidth = frame.frontWidth(frame.mode == Mode.NATIVE_CLASSIC || extend);
        int frontHeight = frame.height - Frame.CHAT + (extend ? FixedPanels.MESSAGE_HEIGHT : 0);
        backHud.fit(client, 0, 0, clearView ? frontWidth : w, clearView ? frontHeight : h);
        frontHud.fit(client, 0, 0, frontWidth, frontHeight);
        if (bank != null)
        {
            if (bank.apply(grow, frontWidth, frontHeight) != grow && !minimized)
            {
                frontHud.fit(client, 0, 0, w, frame.height - Frame.CHAT);
            }
            // At this height the inventory would cover twelve pixels of the minimap. Trim them from its
            // empty border. The game centers the 190 x 261 contents, which keep their size.
            inventory.apply(client);
            bank.positionChat(frame.height, !collapsed && (bank.expanded() || minimized));
        }
    }

    void release(Client client, boolean attached)
    {
        inventory.restore(client, attached);
        frontHud.restore(client, attached);
        backHud.restore(client, attached);
        front.restore(client, attached);
        back.restore(client, attached);
        scene.restore(client, attached);
    }
}

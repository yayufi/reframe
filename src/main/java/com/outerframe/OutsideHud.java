package com.outerframe;

import com.outerframe.FixedPanels.ChatMode;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID.ToplevelPreEoc;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;

/** Modern Fixed-style. Resize the viewport directly and temporarily fold chat for banking. */
final class OutsideHud
{
    final Widget viewport;
    final BankLayout bank;
    boolean tall;
    private final PanelSlot scene = new PanelSlot(ToplevelPreEoc.VIEWPORT);
    private final PanelSlot back = new PanelSlot(ToplevelPreEoc.VIEWPORT_TRACKER_BACK);
    private final PanelSlot front = new PanelSlot(ToplevelPreEoc.VIEWPORT_TRACKER_FRONT);
    private final PanelSlot backHud = new PanelSlot(ToplevelPreEoc.HUD_CONTAINER_BACK);
    private final PanelSlot frontHud = new PanelSlot(ToplevelPreEoc.HUD_CONTAINER_FRONT);

    OutsideHud(Client client, Widget viewport)
    {
        this.viewport = viewport;
        bank = new BankLayout(client, true);
    }

    boolean needsRepair(Client client)
    {
        return front.needsRepair(client) || frontHud.needsRepair(client)
            || scene.needsRepair(client) || bank.needsRepair();
    }

    void apply(Client client, Frame frame, boolean largeBank)
    {
        // Sample once so the scene, HUD and painted edge move together on the same frame.
        boolean collapsed = client.getVarcIntValue(VarClientID.CHAT_VIEW) == FixedPanels.COLLAPSED_CHAT;
        // Modern always allows native minimization. Disabling Large bank also releases any temporary fold.
        boolean grow = bank.prepare(largeBank, largeBank, collapsed);
        ChatMode mode = FixedPanels.chatMode(client, ToplevelPreEoc.CHAT_CONTAINER, collapsed, bank.restoredFold());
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
        // The world can extend behind messages and tabs. Size the game's own front HUD
        // to stay clear of them. RuneLite still places its overlay anchors itself.
        boolean extend = grow || minimized;
        int frontWidth = frame.frontWidth(extend);
        int frontHeight = frame.height - Frame.CHAT + (extend ? FixedPanels.MESSAGE_HEIGHT : 0);
        backHud.fit(client, 0, 0, w, h);
        frontHud.fit(client, 0, 0, frontWidth, frontHeight);
        if (bank.apply(grow, frontWidth, frontHeight) != grow && !minimized)
        {
            frontHud.fit(client, 0, 0, w, frame.height - Frame.CHAT);
        }
        bank.positionChat(frame.height, !collapsed && (bank.expanded() || minimized));
    }

    void release(Client client, boolean attached)
    {
        frontHud.restore(client, attached);
        backHud.restore(client, attached);
        front.restore(client, attached);
        back.restore(client, attached);
        scene.restore(client, attached);
    }
}

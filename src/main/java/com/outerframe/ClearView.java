package com.outerframe;

import com.outerframe.Frame.Mode;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.InterfaceID.ToplevelPreEoc;
import net.runelite.api.widgets.Widget;

/** Makes the 3D view smaller, beside the minimap, inventory and chat. Those keep their own places and sizes. */
final class ClearView
{
    // The Classic inventory with its tabs, the Modern inventory and the full height of chat with the trim.
    private static final int CLASSIC_SIDE = 252, MODERN_SIDE = 207, CHAT_BOX = 165, CHAT = CHAT_BOX + 3;
    // The bank and the game's other fixed windows need this much, also at the smallest game size.
    private static final int WINDOW_WIDTH = 512, WINDOW_HEIGHT = 334;

    final Widget viewport;
    private final PanelSlot scene, back, front, backHud, frontHud, privateMessages;

    ClearView(Widget viewport, boolean modern)
    {
        this.viewport = viewport;
        scene = new PanelSlot(modern ? ToplevelPreEoc.VIEWPORT : ToplevelOsrsStretch.VIEWPORT);
        back = new PanelSlot(modern ? ToplevelPreEoc.VIEWPORT_TRACKER_BACK : ToplevelOsrsStretch.VIEWPORT_TRACKER_BACK);
        front = new PanelSlot(modern ? ToplevelPreEoc.VIEWPORT_TRACKER_FRONT : ToplevelOsrsStretch.VIEWPORT_TRACKER_FRONT);
        backHud = new PanelSlot(modern ? ToplevelPreEoc.HUD_CONTAINER_BACK : ToplevelOsrsStretch.HUD_CONTAINER_BACK);
        frontHud = new PanelSlot(modern ? ToplevelPreEoc.HUD_CONTAINER_FRONT : ToplevelOsrsStretch.HUD_CONTAINER_FRONT);
        privateMessages = new PanelSlot(modern ? ToplevelPreEoc.PM_CONTAINER : ToplevelOsrsStretch.PM_CONTAINER);
    }

    boolean needsRepair(Client client)
    {
        return front.needsRepair(client) || frontHud.needsRepair(client) || scene.needsRepair(client);
    }

    void apply(Client client, Frame f)
    {
        scene.fit(client, 0, 0, f.sceneWidth, f.sceneHeight);
        // The game's health bar HUD reserves the chat and sidebar itself. Keep the tracker parents
        // full-size, including after OSRS refreshes them from the smaller viewport.
        back.fit(client, 0, 0, f.width, f.height);
        front.fit(client, 0, 0, f.width, f.height);
        // Keep the game's own windows inside the 3D view and clear of the controls that hang over it.
        int side = f.mode == Mode.NATIVE_CLASSIC ? CLASSIC_SIDE : MODERN_SIDE;
        int w = Math.max(WINDOW_WIDTH, Math.min(f.sceneWidth, f.width - side));
        int h = Math.max(WINDOW_HEIGHT, Math.min(f.sceneHeight, f.height - CHAT));
        backHud.fit(client, 0, 0, w, h);
        frontHud.fit(client, 0, 0, w, h);
        // Full View ends above chat, where split private chat would cross its edge. Raise the whole box, so the
        // lines sit just inside the view. With chat minimized they drop into the margin by the game's own distance.
        if (f.sceneHeight < f.height - CHAT)
        {
            privateMessages.fit(client, 0, 0, Math.min(FixedPanels.CHAT_WIDTH, f.sceneWidth), f.sceneHeight + CHAT_BOX);
        }
        else
        {
            privateMessages.restore(client, true);
        }
    }

    void release(Client client, boolean attached)
    {
        privateMessages.restore(client, attached);
        frontHud.restore(client, attached);
        backHud.restore(client, attached);
        front.restore(client, attached);
        back.restore(client, attached);
        scene.restore(client, attached);
    }
}

package com.outerframe;

import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID.Chatbox;
import net.runelite.api.gameval.InterfaceID.Orbs;
import net.runelite.api.gameval.InterfaceID.PmChat;
import static net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch.*;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;

/**
 * Geometry from interface 548 in revision 243, expressed in the parent coordinates
 * of interface 161. Both transparent and minimized chat expose
 * another 142 pixels of the scene. Only minimized chat frees that space for UI.
 * The temporary bank fold alone grows only the modal layer.
 * See META-INF/LICENSE-Fixed-Resizable-Hybrid.txt for the upstream layout reference.
 */
final class FixedPanels
{
    static final int SCENE_WIDTH = 512;
    static final int SCENE_HEIGHT = 334;
    static final int MESSAGE_HEIGHT = 142;
    static final int LARGE_HEIGHT = SCENE_HEIGHT + MESSAGE_HEIGHT;
    static final int COLLAPSED_CHAT = 1337;
    private static final int CHAT_WIDTH = 519;
    private static final int CHANNELS = 23;
    private final Client client;
    private final BankLayout bank;
    private final BossBarLayout bossBar = new BossBarLayout();
    private final PanelSlot scene = new PanelSlot(VIEWPORT);
    private final PanelSlot back = new PanelSlot(VIEWPORT_TRACKER_BACK);
    private final PanelSlot backHud = new PanelSlot(HUD_CONTAINER_BACK);
    private final PanelSlot privateMessages = new PanelSlot(PM_CONTAINER);
    private final PanelSlot multiway = new PanelSlot(MULTIWAY_ICON);
    private final PanelSlot grave = new PanelSlot(GRAVESTONE);
    private boolean tallScene;
    private final PanelSlot[] fixed = {
        // Native minimap mask, compass and border. Move the real click targets too.
        new PanelSlot(MAP_CONTAINER, 516, 4, 249, 163),
        new PanelSlot(MAP_MINIMAP, 0, 0, 249, 163),
        new PanelSlot(MAP_NOCLICK_0, 44, 1, 178, 40),
        new PanelSlot(MAP_NOCLICK_1, 44, 41, 166, 56),
        new PanelSlot(MAP_NOCLICK_2, 44, 97, 161, 25),
        new PanelSlot(MAP_NOCLICK_3, 44, 122, 151, 15),
        new PanelSlot(MAP_NOCLICK_4, 44, 137, 141, 15),
        new PanelSlot(MAP_NOCLICK_5, 44, 152, 121, 11),
        new PanelSlot(MAP_MINIMAP_GRAPHIC6, 29, 0, 32, 33, SpriteID.FIXED_COMPASS_MASK),
        new PanelSlot(MINIMAP, 54, 5, 145, 151, SpriteID.FIXED_MAP_MASK),
        new PanelSlot(COMPASSCLICK, 30, 2, 29, 29),
        new PanelSlot(MAP_MINIMAP_GRAPHIC9, 29, 0, 172, 156, SpriteID.FIXED_MINIMAP_COVER),
        new PanelSlot(ORBS, 0, 0, 236, 163),
        new PanelSlot(Orbs.UNIVERSE, 0, 0, 236, 163),
        new PanelSlot(Orbs.XP_DROPS, 0, 17, 27, 27),
        new PanelSlot(Orbs.ORB_HEALTH, 0, 37, 57, 34),
        new PanelSlot(Orbs.ORB_PRAYER, 0, 71, 57, 34),
        new PanelSlot(Orbs.ORB_RUNENERGY, 10, 103, 57, 34),
        new PanelSlot(Orbs.ORB_SPECENERGY, 32, 128, 57, 34),
        new PanelSlot(Orbs.ORB_WORLDMAP, 196, 115, 30, 30),
        new PanelSlot(Orbs.WIKI, 188, 135, 40, 34),
        new PanelSlot(Orbs.ORB_STORE, 202, 83, 34, 34),
        new PanelSlot(Orbs.ORB_CONTENTRECOM, 202, 50, 34, 34),

        // The native game has two tab bars around a 190 x 261 side panel.
        new PanelSlot(SIDE_MENU, 516, 167, 249, 336),
        new PanelSlot(SIDE_BACKGROUND, 31, 38, 190, 261, SpriteID.SIDE_BACKGROUND),
        new PanelSlot(SIDE_MENU_GRAPHIC1, 0, 38, 31, 133, SpriteID.SIDE_BACKGROUND_LEFT1),
        new PanelSlot(SIDE_MENU_GRAPHIC2, 221, 38, 28, 261, SpriteID.SIDE_BACKGROUND_RIGHT),
        new PanelSlot(SIDE_MENU_GRAPHIC3, 3, 299, 246, 37, SpriteID.SIDE_BACKGROUND_BOTTOM),
        new PanelSlot(SIDE_MENU_GRAPHIC5, 0, 0, 249, 38, SpriteID.SIDE_BACKGROUND_TOP),
        new PanelSlot(SIDE_BOTTOM, 6, 299, 241, 37),
        new PanelSlot(SIDE_TOP, 6, 1, 241, 37),
        new PanelSlot(SIDE_CONTAINER, 31, 38, 190, 261)
    };
    private final PanelSlot front = new PanelSlot(VIEWPORT_TRACKER_FRONT);
    private final PanelSlot frontHud = new PanelSlot(HUD_CONTAINER_FRONT);
    private final PanelSlot chat = new PanelSlot(CHAT_CONTAINER);
    private final PanelSlot messages = new PanelSlot(Chatbox.CHATAREA);
    private final PanelSlot channels = new PanelSlot(Chatbox.CONTROLS);

    FixedPanels(Client client)
    {
        this.client = client;
        bank = new BankLayout(client);
    }

    boolean expanded()
    {
        return bank.expanded();
    }

    boolean tallScene()
    {
        return tallScene;
    }

    private enum ChatMode { STANDARD, TRANSPARENT, MINIMIZED }

    boolean chatTab(boolean reselected)
    {
        return bank.chatTab(reselected);
    }

    static boolean transparentChat(Client client)
    {
        return client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY) == 1;
    }

    private ChatMode chatMode(boolean collapsed)
    {
        // ClassicLayout already requires the resizable classic interface. In
        // revision 243, script 923 uses CHAT_VIEW 1337 for a collapsed tab.
        boolean restored = bank.restoredFold();
        if ((!collapsed && !restored && !transparentChat(client))
            || client.getVarcIntValue(VarClientID.MESLAYERMODE) != 0)
        {
            return ChatMode.STANDARD;
        }
        Widget area = client.getWidget(Chatbox.CHATAREA);
        Widget prompt = client.getWidget(Chatbox.MES_LAYER);
        Widget tabs = client.getWidget(Chatbox.CONTROLS);
        if (area == null || prompt == null || !prompt.isSelfHidden()
            || tabs == null || tabs.isHidden() || client.getWidget(CHAT_CONTAINER) == null)
        {
            return ChatMode.STANDARD;
        }
        if (collapsed)
        {
            // A dialogue can restore the chat area without changing the tab.
            return area.isSelfHidden() ? ChatMode.MINIMIZED : ChatMode.STANDARD;
        }

        // Scripts 921/922 can force an opaque background during a dialogue
        // even with transparency on. Click-through is a separate game option.
        Widget display = client.getWidget(Chatbox.CHATDISPLAY);
        Widget normal = client.getWidget(Chatbox.MES_LAYER_HIDE);
        if (area.isHidden() || display == null || display.isHidden() || normal == null || normal.isSelfHidden()
            || (client.getVarcIntValue(VarClientID.CRM_OVERLAY_ACTIVE) & 1) != 0)
        {
            return ChatMode.STANDARD;
        }
        return restored ? ChatMode.MINIMIZED : ChatMode.TRANSPARENT;
    }

    boolean needsRepair()
    {
        return front.needsRepair(client) || frontHud.needsRepair(client) || scene.needsRepair(client)
            || chat.needsRepair(client) || bank.needsRepair();
    }

    void apply(boolean largeBank, boolean allowMinimization)
    {
        // Let the client center projection and input on the real scene widget.
        // Keep chat, private messages and ordinary modals clear of one another.
        boolean collapsed = client.getVarcIntValue(VarClientID.CHAT_VIEW) == COLLAPSED_CHAT;
        boolean grow = bank.prepare(largeBank, allowMinimization || transparentChat(client), collapsed);
        ChatMode mode = chatMode(collapsed);
        boolean minimized = mode == ChatMode.MINIMIZED;
        tallScene = mode != ChatMode.STANDARD;
        int height = tallScene ? LARGE_HEIGHT : SCENE_HEIGHT;
        scene.fit(client, 4, 4, SCENE_WIDTH, height);
        back.fit(client, 4, 4, SCENE_WIDTH, height);
        backHud.fit(client, 0, 0, SCENE_WIDTH, height);
        int extra = minimized ? MESSAGE_HEIGHT : 0;
        privateMessages.fit(client, 4, 4, SCENE_WIDTH, SCENE_HEIGHT + extra + chatGap());
        multiway.fit(client, 472, 296 + extra, 25, 25);
        grave.fit(client, 469, 311 + extra, 30, 25);
        for (PanelSlot slot : fixed)
        {
            slot.apply(client);
        }
        boolean nativeFold = minimized && collapsed;
        positionFront(grow || minimized, nativeFold);
        if (bank.apply(grow) != grow)
        {
            positionFront(minimized, nativeFold);
        }
        bossBar.update(client);
    }

    /**
     * Split private chat, broadcasts and update timers share one box. In revision 243, script 89 puts
     * its first line 4 pixels above chat, measured from the bottom of the whole game. Lines keep their
     * place until the next message, so read how much chat they skipped instead of the current chat size.
     */
    private int chatGap()
    {
        Widget first = client.getWidget(PmChat.PM1);
        return first == null ? 0 : Math.max(0, Math.min(MESSAGE_HEIGHT + CHANNELS, first.getOriginalY() - 4));
    }

    private void positionFront(boolean grow, boolean nativeFold)
    {
        int height = grow ? LARGE_HEIGHT : SCENE_HEIGHT;
        front.fit(client, 4, 4, SCENE_WIDTH, height);
        frontHud.fit(client, 0, 0, SCENE_WIDTH, height);

        // RuneLite already offsets above-chat overlays by the hidden body's
        // height on a native fold. Keep the normal parent there so it counts
        // only once. Clip the message layer only for Reframe's temporary folds.
        boolean clip = grow && !nativeFold;
        int body = clip ? 0 : MESSAGE_HEIGHT;
        chat.fit(client, 0, 480 - body, CHAT_WIDTH, body + CHANNELS);
        messages.fit(client, 0, clip ? CHANNELS : 0, CHAT_WIDTH, MESSAGE_HEIGHT);
        channels.fit(client, 0, body, CHAT_WIDTH, CHANNELS);
    }

    void release(boolean attached)
    {
        tallScene = false;
        bossBar.release(client, attached);
        bank.release(attached);
        channels.restore(client, attached);
        messages.restore(client, attached);
        chat.restore(client, attached);
        frontHud.restore(client, attached);
        front.restore(client, attached);
        grave.restore(client, attached);
        multiway.restore(client, attached);
        privateMessages.restore(client, attached);
        backHud.restore(client, attached);
        back.restore(client, attached);
        scene.restore(client, attached);
        for (int i = fixed.length - 1; i >= 0; --i)
        {
            fixed[i].restore(client, attached);
        }
    }
}

package com.outerframe;

import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID.HpbarHud;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetType;

/**
 * RuneLite constrains an Alt-drag to the bar's parent. Revision 243's Classic layout
 * (scripts 2101 and 4731, layout 1130) reserves space for the side panel and chat
 * even when the HUD has already been fitted to the playable area.
 */
final class BossBarLayout
{
    private static final int SIDE = 250;
    private static final int CHAT = 165;

    private Widget adjusted;
    private int widthInset;
    private int heightInset;

    void update(Client client)
    {
        Widget holder = client.getWidget(HpbarHud.HPDODGER);
        if (holder != adjusted || holder != null && !ownsInsets(holder))
        {
            // A new interface or a native layout refresh owns the current values.
            adjusted = null;
        }
        if (holder == null) return;

        Widget bar = client.getWidget(HpbarHud.HP);
        Widget root = client.getWidget(HpbarHud.UNIVERSE);
        if (client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS) != 1
            || bar == null || bar.isHidden() || bar.getParentId() != HpbarHud.HPDODGER
            || root == null || root.getWidth() != FixedPanels.SCENE_WIDTH
            || (root.getHeight() != FixedPanels.SCENE_HEIGHT && root.getHeight() != FixedPanels.LARGE_HEIGHT)
            || !layoutOnly(holder))
        {
            release(client, true);
            return;
        }

        if (adjusted != null) return;
        int w = holder.getOriginalWidth();
        int h = holder.getOriginalHeight();
        // MINUS stores the sum of opposite insets. Keep any other HUD offsets.
        if (w - holder.getOriginalX() != SIDE || h - holder.getOriginalY() < CHAT) return;
        widthInset = w - SIDE;
        heightInset = h - CHAT;
        adjusted = holder;
        setInsets(holder, widthInset, heightInset);
    }

    private static boolean layoutOnly(Widget holder)
    {
        return holder.getParentId() == HpbarHud.UNIVERSE
            && holder.getType() == WidgetType.LAYER
            && holder.getClickMask() == 0 && !holder.getNoClickThrough()
            && holder.getXPositionMode() == WidgetPositionMode.ABSOLUTE_LEFT
            && holder.getYPositionMode() == WidgetPositionMode.ABSOLUTE_TOP
            && holder.getWidthMode() == WidgetSizeMode.MINUS
            && holder.getHeightMode() == WidgetSizeMode.MINUS;
    }

    private boolean ownsInsets(Widget holder)
    {
        return holder.getOriginalWidth() == widthInset && holder.getOriginalHeight() == heightInset;
    }

    void release(Client client, boolean attached)
    {
        Widget holder = adjusted;
        adjusted = null;
        if (holder != null && attached && holder == client.getWidget(HpbarHud.HPDODGER)
            && layoutOnly(holder) && ownsInsets(holder))
        {
            setInsets(holder, widthInset + SIDE, heightInset + CHAT);
        }
    }

    private static void setInsets(Widget holder, int width, int height)
    {
        holder.setOriginalWidth(width);
        holder.setOriginalHeight(height);
        holder.revalidate();
        holder.revalidateScroll();
    }
}

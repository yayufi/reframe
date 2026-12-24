package com.outerframe;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID.HpbarHud;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetType;

/** A one-frame handoff between the combat strip and the game's own widget pass. */
final class NativeBossBar
{
    // Revision 243. The game can change the default green during a fight.
    // Other fills can represent shields or other resources.
    private static final int STANDARD_GREEN = 0x00cc00;
    private static final int COMBAT_GREEN = 0x00c800;
    private static final int[] SPECIAL = {
        HpbarHud.HP_BAR_EXTRA, HpbarHud.HP_BAR_1, HpbarHud.HP_BAR_2,
        HpbarHud.HEALTH_BAR_LOWER_THRESHOLD, HpbarHud.HEALTH_BAR_UPPER_THRESHOLD
    };

    private final Client client;
    private Widget collapsed;
    private int width, height;

    NativeBossBar(Client client)
    {
        this.client = client;
    }

    // Called after the strip painted successfully on UNDER_WIDGETS. Never hide
    // the widget with setHidden: the game's own HP update script reads that flag.
    void afterStrip(Graphics2D g, Rectangle bounds, TopHealth health)
    {
        if (collapsed != null || health.boss() == null || client.getGameState() != GameState.LOGGED_IN) return;
        if (!health.canReplaceNative()) return;
        if (bounds == null || bounds.width != PanelLayout.W
            || (bounds.height != PanelLayout.CLEAR_TOP && bounds.height != PanelLayout.FRAMED_TOP)
            || bounds.x < 0 || bounds.y < 0 || bounds.x + bounds.width > client.getCanvasWidth()
            || bounds.y + bounds.height > client.getCanvasHeight())
        {
            return;
        }
        Shape clip = g.getClip();
        if (clip != null && !clip.contains(bounds))
        {
            return;
        }

        Widget bar = client.getWidget(HpbarHud.HP);
        if (bar == null || bar.getParentId() != HpbarHud.HPDODGER || bar.getType() != WidgetType.LAYER)
        {
            return;
        }
        if (bar.getClickMask() != 0 || bar.getNoClickThrough())
        {
            return;
        }
        if (bar.getWidthMode() != WidgetSizeMode.ABSOLUTE || bar.getHeightMode() != WidgetSizeMode.ABSOLUTE
            || bar.getOriginalWidth() <= 0 || bar.getOriginalHeight() <= 0)
        {
            return;
        }
        if (!hasStandardMeter()) return;
        width = bar.getOriginalWidth();
        height = bar.getOriginalHeight();
        collapsed = bar;
        bar.setOriginalWidth(0);
        bar.setOriginalHeight(0);
        bar.revalidate();
        if (bar.getWidth() != 0 || bar.getHeight() != 0)
        {
            restore();
        }
    }

    // Require a complete, plain HP meter. Preserve shields, thresholds and unknown layouts.
    private boolean hasStandardMeter()
    {
        if (client.getVarpValue(VarPlayerID.HPBAR_HUD_SHOW_EXTRA_BAR) != 0) return false;
        Widget fill = client.getWidget(HpbarHud.HEALTH_BAR_REMAINING);
        if (fill == null || fill.isHidden()) return false;
        int rgb = fill.getTextColor() & 0xffffff;
        if (rgb != STANDARD_GREEN && rgb != COMBAT_GREEN) return false;
        for (int id : SPECIAL)
        {
            Widget feature = client.getWidget(id);
            if (feature == null || !feature.isHidden()) return false;
        }
        return true;
    }

    // Restore before any subsequent layout or game update. If a script resized
    // the bar in the meantime, keep its new dimensions, even on a partial resize.
    void restore()
    {
        Widget bar = collapsed;
        collapsed = null;
        if (bar == null || bar != client.getWidget(HpbarHud.HP)) return;
        boolean restoreWidth = bar.getOriginalWidth() == 0;
        boolean restoreHeight = bar.getOriginalHeight() == 0;
        if (restoreWidth) bar.setOriginalWidth(width);
        if (restoreHeight) bar.setOriginalHeight(height);
        if (restoreWidth || restoreHeight) bar.revalidate();
    }
}

package com.outerframe;

import com.outerframe.OuterFrameConfig.FrameStyle;
import com.outerframe.PinnedMapHost.Mode;
import java.awt.Dimension;
import net.runelite.api.Constants;

/** Places the game for Native and Clear View, which use Game size in either layout. */
final class FrameFit
{
    private static final int W = Constants.GAME_FIXED_WIDTH, H = Constants.GAME_FIXED_HEIGHT;
    // Clear View leaves room for all of Classic's inventory, Modern's minimap orbs and chat, plus the trim.
    static final int CLASSIC_SIDE = 244, MODERN_SIDE = 217, BELOW = 168;

    private FrameFit() {}

    static Frame fit(Dimension canvas, Dimension view, OuterFrameConfig config, boolean modern)
    {
        int cw = canvas.width, ch = canvas.height;
        if (cw < W || ch < H || view.width <= 0 || view.height <= 0) return null;

        boolean clearView = config.frameStyle() == FrameStyle.CLEAR_VIEW;
        int side = !clearView ? 0 : modern ? MODERN_SIDE : CLASSIC_SIDE, below = clearView ? BELOW : 0;
        // Game size describes the whole displayed game, Clear View's controls included. Undo RuneLite's actual stretch
        // once per axis, including canvas rounding. The native UI needs at least W x H.
        double sx = (double) view.width / cw, sy = (double) view.height / ch;
        Dimension size = config.gameSize();
        double wide = size == null ? W : Math.max(W, size.width), high = size == null ? H : Math.max(H, size.height);
        if (config.keepClassicRatio())
        {
            // Only width drives the lock. The saved height is used again when unlocked.
            double wanted = wide / W;
            // If the rounded height already fits, don't let its fraction cost a pixel in width.
            if (Math.round(wide / sx) > cw || Math.round(H * wanted / sy) > ch)
            {
                wanted = Math.min(wanted, Math.min(cw * sx / W, ch * sy / H));
            }
            wide = W * wanted;
            high = H * wanted;
        }
        int w = Math.max(W, (int) Math.round(Math.min(cw, wide / sx)));
        int h = Math.max(H, (int) Math.round(Math.min(ch, high / sy)));
        return new Frame(cw, ch, Frame.place(cw - w, config.dx()), Frame.place(ch - h, config.dy()), w, h,
            modern ? Mode.MODERN : Mode.NATIVE_CLASSIC, side, below);
    }
}

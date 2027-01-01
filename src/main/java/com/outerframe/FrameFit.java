package com.outerframe;

import com.outerframe.Frame.Mode;
import com.outerframe.OuterFrameConfig.FrameStyle;
import java.awt.Dimension;
import net.runelite.api.Constants;

/** Places the game for Native, Clear View and Full View, in either layout. */
final class FrameFit
{
    private static final int W = Constants.GAME_FIXED_WIDTH, H = Constants.GAME_FIXED_HEIGHT;
    // Clear View's 3D view ends at the minimap circle and a little above Modern's two rows of buttons,
    // in both layouts. The inventory, minimap orbs and chat hang over it on purpose.
    private static final int CLEAR_SIDE = 160, CLEAR_BELOW = 112;
    // Full View leaves room for all of Classic's inventory and chat, plus the trim, the visible part of
    // the shadow and about 6 pixels between that and the controls. Modern uses the same.
    private static final int FULL_SIDE = 254, FULL_BELOW = 184;

    private FrameFit() {}

    static Frame fit(Dimension canvas, Dimension view, OuterFrameConfig config, boolean modern)
    {
        int cw = canvas.width, ch = canvas.height;
        if (cw < W || ch < H || view.width <= 0 || view.height <= 0) return null;

        boolean clear = config.frameStyle() == FrameStyle.CLEAR_VIEW, full = config.frameStyle() == FrameStyle.FULL_VIEW;
        int side = full ? FULL_SIDE : clear ? CLEAR_SIDE : 0, below = full ? FULL_BELOW : clear ? CLEAR_BELOW : 0;
        // The size describes the whole displayed game, controls included. Undo RuneLite's actual stretch
        // once per axis, including canvas rounding. The native UI needs at least W x H.
        double sx = (double) view.width / cw, sy = (double) view.height / ch;
        Dimension size = config.customSize();
        double wide = size == null ? W : Math.max(W, size.width), high = size == null ? H : Math.max(H, size.height);
        int percent = config.preset().percent;
        if (percent > 0)
        {
            // Keep the classic shape, also in a window that's too small for the percentage.
            double wanted = percent / 100.0;
            // If the rounded size already fits, don't let its fraction cost a pixel.
            if (Math.round(W * wanted / sx) > cw || Math.round(H * wanted / sy) > ch)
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

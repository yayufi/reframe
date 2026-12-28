package com.outerframe;

import com.outerframe.OuterFrameConfig.FrameStyle;
import com.outerframe.PinnedMapHost.Mode;
import java.awt.Dimension;
import net.runelite.api.Constants;

/** Places the game for each frame style. Fixed-style is scaled later, Native uses Game size. */
final class FrameFit
{
    private static final int W = Constants.GAME_FIXED_WIDTH, H = Constants.GAME_FIXED_HEIGHT;
    // Modern's minimap, inventory and tabs stack to 515 pixels, 12 more than Classic's.
    static final int MODERN_HEIGHT = H + 12;
    // Room for the widest column of controls, including the side tabs.
    static final int CONTROLS = 249 + SceneClip.EDGE;
    // Modern Fixed-style's scene ends right beside the inventory. The minimap orbs hang over it.
    static final int SIDE = 204 + SceneClip.EDGE;

    private FrameFit() {}

    static Frame fit(Dimension canvas, Dimension view, OuterFrameConfig config, boolean modern)
    {
        int cw = canvas.width, ch = canvas.height;
        if (config.frameStyle() == FrameStyle.FIXED_STYLE)
        {
            if (!modern) return Frame.fit(cw, ch, config.dx(), config.dy());
            if (cw < W || ch < H) return null;
            // A window too short for the full height keeps the frame, and the game overlaps its own panels.
            return place(canvas, config, W, Math.min(ch, MODERN_HEIGHT), Mode.MODERN, SIDE, Frame.CHAT);
        }
        if (cw < W || ch < H || view.width <= 0 || view.height <= 0) return null;

        // Game size describes the displayed game area. Undo RuneLite's actual stretch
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
        int w = (int) Math.round(Math.min(cw, wide / sx));
        int h = (int) Math.round(Math.min(ch, high / sy));
        return place(canvas, config, Math.max(W, w), Math.max(H, h),
            modern ? Mode.MODERN : Mode.NATIVE_CLASSIC, 0, 0);
    }

    private static Frame place(Dimension canvas, OuterFrameConfig config, int w, int h, Mode mode,
        int sidebar, int below)
    {
        return new Frame(canvas.width, canvas.height, Frame.place(canvas.width - w, config.dx()),
            Frame.place(canvas.height - h, config.dy()), w, h, mode, sidebar, below, config.stoneBackdrop());
    }
}

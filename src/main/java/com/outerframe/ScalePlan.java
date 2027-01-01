package com.outerframe;

import java.awt.Dimension;
import net.runelite.api.Constants;

/** Total magnification, in percent. The outer game frame has exactly one logical size. */
final class ScalePlan
{
    private static final int W = Constants.GAME_FIXED_WIDTH;
    private static final int H = Constants.GAME_FIXED_HEIGHT;

    private ScalePlan() {}

    /** The chosen percentage, or Custom size's width against the classic frame. Its height isn't used. */
    static int request(OuterFrameConfig cfg)
    {
        int percent = cfg.preset().percent;
        if (percent > 0) return percent;
        Dimension size = cfg.customSize();
        return size == null ? 100 : (int) Math.max(100, Math.round(100.0 * size.width / W));
    }

    static int fit(int requested, int availableWidth, int availableHeight)
    {
        // Scale both axes together. Leave the preference intact when a sidebar opens.
        int capped = (int) Math.min(requested,
            Math.min(100L * availableWidth / W, 100L * availableHeight / H));
        // RuneLite truncates the logical canvas, including floating point round-off.
        if (capped > 100 && !fits(availableWidth, availableHeight, W, H, capped))
        {
            capped--;
        }
        return Math.max(100, capped);
    }

    private static boolean fits(int width, int height, int w, int h, int total)
    {
        double factor = 1.0 + (total - 100) / 100.0;
        return (int) (width / factor) >= w && (int) (height / factor) >= h;
    }
}

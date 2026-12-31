package com.outerframe;

import com.outerframe.atlas.MapPlacement;
import java.awt.Dimension;
import net.runelite.api.Constants;

/** Total magnification, in percent. The outer game frame has exactly one logical size. */
final class ScalePlan
{
    private static final int W = Constants.GAME_FIXED_WIDTH;
    private static final int H = Constants.GAME_FIXED_HEIGHT;
    private static final int SIDE = 160;
    private static final int END = 48;
    // Auto also reaches two sizes above the menu, for large monitors.
    private static final int[] AUTO_SIZES = {110, 118, 125, 150, 175, 200, 250, 300, 400};

    private ScalePlan() {}

    /** Frame size's width as a percentage of the classic frame. The height box isn't used. */
    static int request(OuterFrameConfig cfg)
    {
        if ("FIT".equals(cfg.preset())) return 0;
        Dimension size = cfg.gameSize();
        if (size == null) return 100;
        return (int) Math.max(100, Math.round(100.0 * size.width / W));
    }

    static int fit(int requested, int availableWidth, int availableHeight)
    {
        return fit(requested, availableWidth, availableHeight, false);
    }

    static int fit(int requested, int availableWidth, int availableHeight, boolean pinnedMap)
    {
        return fit(requested, availableWidth, availableHeight, pinnedMap, OuterFrameConfig.Snap.BOTTOM);
    }

    static int fit(int requested, int availableWidth, int availableHeight, boolean pinnedMap,
        OuterFrameConfig.Snap snap)
    {
        return fit(requested, availableWidth, availableHeight, pinnedMap, snap, MapPlacement.DEFAULT_GAP);
    }

    static int fit(int requested, int availableWidth, int availableHeight, boolean pinnedMap,
        OuterFrameConfig.Snap snap, int gap)
    {
        if (requested == 0)
        {
            // Both side panels and both horizontal margins, at zero offsets.
            int best = 100;
            for (int size : AUTO_SIZES)
            {
                if (fits(availableWidth, availableHeight,
                    W + 2 * SIDE, H + 2 * END, size)
                    && (!pinnedMap || MapPlacement.hasRoom(availableWidth, availableHeight,
                        W, H, 1.0 + (size - 100) / 100.0, snap, gap)))
                {
                    best = size;
                }
            }
            return best;
        }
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

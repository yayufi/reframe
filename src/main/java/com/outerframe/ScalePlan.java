package com.outerframe;

import com.outerframe.atlas.MapPlacement;
import net.runelite.api.Constants;

/** Total magnification, in percent. Each layout's outer game frame has one logical size. */
final class ScalePlan
{
    private static final int W = Constants.GAME_FIXED_WIDTH;
    private static final int H = Constants.GAME_FIXED_HEIGHT;
    private static final int SIDE = 160;
    private static final int END = 48;
    private static final OuterFrameConfig.Preset[] PRESETS = OuterFrameConfig.Preset.values();

    private ScalePlan() {}

    static int request(OuterFrameConfig cfg)
    {
        OuterFrameConfig.Preset preset = cfg.preset();
        return preset == OuterFrameConfig.Preset.CUSTOM
            ? Math.max(100, Math.min(400, cfg.percent())) : preset.percent;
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
        return fit(requested, availableWidth, availableHeight, pinnedMap, snap, gap, H);
    }

    static int fit(int requested, int availableWidth, int availableHeight, boolean pinnedMap,
        OuterFrameConfig.Snap snap, int gap, int frameHeight)
    {
        if (requested == 0)
        {
            // Both side panels and both horizontal margins, at zero offsets.
            int best = 100;
            for (OuterFrameConfig.Preset p : PRESETS)
            {
                if (p.percent > best && fits(availableWidth, availableHeight,
                    W + 2 * SIDE, frameHeight + 2 * END, p.percent)
                    && (!pinnedMap || MapPlacement.hasRoom(availableWidth, availableHeight,
                        W, frameHeight, 1.0 + (p.percent - 100) / 100.0, snap, gap)))
                {
                    best = p.percent;
                }
            }
            return best;
        }
        // Scale both axes together. Leave the preference intact when a sidebar opens.
        int capped = (int) Math.min(requested,
            Math.min(100L * availableWidth / W, 100L * availableHeight / frameHeight));
        // RuneLite truncates the logical canvas, including floating point round-off.
        if (capped > 100 && !fits(availableWidth, availableHeight, W, frameHeight, capped))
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

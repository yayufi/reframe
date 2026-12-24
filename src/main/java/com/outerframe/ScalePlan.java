package com.outerframe;

import net.runelite.api.Constants;

/** Frame percentages. Classic magnifies a fixed layout, Modern sizes the native frame. */
final class ScalePlan
{
    private static final int W = Constants.GAME_FIXED_WIDTH;
    private static final int H = Constants.GAME_FIXED_HEIGHT;

    private ScalePlan() {}

    static int request(OuterFrameConfig cfg)
    {
        OuterFrameConfig.Preset preset = cfg.preset();
        return preset == OuterFrameConfig.Preset.CUSTOM
            ? Math.max(100, Math.min(400, cfg.percent())) : preset.percent;
    }

    static int fit(int requested, int availableWidth, int availableHeight, int top)
    {
        // Scale both axes together. Leave the preference intact when a sidebar opens.
        int capped = (int) Math.min(requested,
            Math.min(100L * availableWidth / W, 100L * availableHeight / (H + top)));
        // RuneLite truncates the logical canvas, including floating point round-off.
        if (capped > 100 && !fits(availableWidth, availableHeight, W, H + top, capped))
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

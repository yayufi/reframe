package com.outerframe;

import java.awt.Dimension;
import net.runelite.client.config.ConfigManager;
import static com.outerframe.OuterFrameConfig.*;
import static com.outerframe.PanelLayout.H;
import static com.outerframe.PanelLayout.W;

/** Profile preferences are displayed pixels. Fitting into a window never edits them. */
final class GameSize
{
    private static final int MAX = 16384;

    private GameSize() {}

    static Dimension fromPercent(int percent)
    {
        if (percent < 0) return null;
        double factor = percent / 100.0;
        return new Dimension((int) Math.round(W * factor), (int) Math.round(H * factor));
    }

    static void migrate(ConfigManager manager, OuterFrameConfig config)
    {
        int old = ScalePlan.request(config);
        int scale = old < 0 ? 100 : old;
        Dimension saved = manager.getConfiguration(GROUP, GAME_SIZE, Dimension.class);
        if (saved == null)
        {
            if (old < 0) manager.setConfiguration(GROUP, "frameStyle", FrameStyle.OFF.name());
            manager.setConfiguration(GROUP, GAME_SIZE, fromPercent(scale));
        }
        else
        {
            // Avoid an out-of-range spinner on an imported or damaged profile.
            Dimension valid = new Dimension(Math.max(W, Math.min(MAX, saved.width)),
                Math.max(H, Math.min(MAX, saved.height)));
            if (!saved.equals(valid)) manager.setConfiguration(GROUP, GAME_SIZE, valid);
        }
        if (manager.getConfiguration(GROUP, INTERFACE_SCALE) == null)
        {
            manager.setConfiguration(GROUP, INTERFACE_SCALE, scale);
        }
    }
}

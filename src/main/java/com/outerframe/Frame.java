package com.outerframe;

import com.outerframe.PinnedMapHost.Mode;
import net.runelite.api.Constants;

/** Immutable, in the game's logical canvas coordinates, including after UI scaling. */
final class Frame
{
    static final int CHAT = 165 + SceneClip.EDGE;

    final int canvasWidth, canvasHeight, x, y, width, height, sceneWidth;
    private final int below;
    final Mode mode;
    final boolean outsideHud, backdrop;

    Frame(int cw, int ch, int x, int y, int width, int height, Mode mode)
    {
        this(cw, ch, x, y, width, height, mode, 0, 0, false);
    }

    /** The scene stops short of the frame by a sidebar on the right and a chat area below. */
    Frame(int cw, int ch, int x, int y, int width, int height, Mode mode, int sidebar, int below, boolean backdrop)
    {
        this.mode = mode;
        this.canvasWidth = cw;
        this.canvasHeight = ch;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.backdrop = backdrop;
        this.below = below;
        outsideHud = sidebar > 0;
        sceneWidth = width - sidebar;
    }

    static Frame fit(int cw, int ch, int dx, int dy)
    {
        if (cw < Constants.GAME_FIXED_WIDTH || ch < Constants.GAME_FIXED_HEIGHT)
        {
            return null; // Minimized or in a transient resize. Leave the client alone.
        }
        int w = Constants.GAME_FIXED_WIDTH;
        int h = Constants.GAME_FIXED_HEIGHT;
        int x = place(cw - w, dx);
        int y = place(ch - h, dy);
        return new Frame(cw, ch, x, y, w, h, Mode.CLASSIC);
    }

    static int place(int spare, int offset)
    {
        return (int) Math.max(0L, Math.min(spare, spare / 2L + offset));
    }

    int sceneHeight(boolean tall)
    {
        if (outsideHud) return tall ? height : height - below;
        return tall ? FixedPanels.LARGE_HEIGHT : FixedPanels.SCENE_HEIGHT;
    }

    // Windows that share the scene with the inventory must also clear its tabs.
    int frontWidth(boolean narrow)
    {
        return narrow ? Math.min(sceneWidth, width - FrameFit.CONTROLS) : sceneWidth;
    }

    boolean outside(int px, int py)
    {
        return px < x || py < y || px >= x + width || py >= y + height;
    }

    boolean fillsCanvas()
    {
        return width == canvasWidth && height == canvasHeight;
    }
}

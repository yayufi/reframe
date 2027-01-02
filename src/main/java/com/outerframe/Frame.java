package com.outerframe;

import net.runelite.api.Constants;

/** Immutable, in the game's logical canvas coordinates, including after UI scaling. */
final class Frame
{
    // A 765 x 503 canvas can be a small resizable window or a Classic frame.
    // The dimensions cannot identify the mode.
    enum Mode { CLASSIC, MODERN, NATIVE_CLASSIC }

    final int canvasWidth, canvasHeight, x, y, width, height, sceneWidth, sceneHeight;
    final Mode mode;

    Frame(int cw, int ch, int x, int y, int width, int height, Mode mode)
    {
        this(cw, ch, x, y, width, height, mode, 0, 0);
    }

    /** In Clear View and Full View, the 3D view stops short of the frame by a sidebar on the right and a chat area below. */
    Frame(int cw, int ch, int x, int y, int width, int height, Mode mode, int sidebar, int below)
    {
        this.mode = mode;
        this.canvasWidth = cw;
        this.canvasHeight = ch;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        sceneWidth = width - sidebar;
        sceneHeight = height - below;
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

    boolean outside(int px, int py)
    {
        return px < x || py < y || px >= x + width || py >= y + height;
    }

    /** The part of the frame that the margin trim surrounds. */
    Frame scene()
    {
        return new Frame(canvasWidth, canvasHeight, x, y, sceneWidth, sceneHeight, mode);
    }

    boolean fillsCanvas()
    {
        return width == canvasWidth && height == canvasHeight;
    }
}

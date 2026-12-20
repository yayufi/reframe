package com.outerframe;

import net.runelite.api.Constants;

/** Immutable, in the game's logical canvas coordinates, including after UI scaling. */
final class Frame
{
    final int canvasWidth, canvasHeight, x, y, width, height;

    private Frame(int cw, int ch, int x, int y, int width, int height)
    {
        this.canvasWidth = cw;
        this.canvasHeight = ch;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    static Frame forCanvas(int width, int height)
    {
        return width > 0 && height > 0 ? new Frame(width, height, 0, 0, width, height) : null;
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
        return new Frame(cw, ch, x, y, w, h);
    }

    private static int place(int spare, int offset)
    {
        return (int) Math.max(0L, Math.min(spare, spare / 2L + offset));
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

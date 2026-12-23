package com.outerframe;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;

/**
 * A late background pass on the world layer. RuneLite resets Graphics2D's clip
 * for each overlay, so clipping one overlay cannot constrain the next one.
 * The existing frame and trim instead mask any world drawings outside the scene.
 */
final class SceneClip
{
    private static final Color[] TRIM = {new Color(0x211B16), new Color(0x5B5040), new Color(0x141210)};

    private SceneClip() {}

    static void configure(Overlay background)
    {
        // DYNAMIC on ABOVE_SCENE sorts in ascending priority. Object Indicators
        // and Ground Markers use 0, Ground Items .25 and Tile Indicators .5.
        // Normal panels and the interface layers are rendered afterwards.
        background.setPriority(Overlay.PRIORITY_HIGHEST);
    }

    static void paintMargins(Graphics2D g, Frame f, Client client)
    {
        paintMargins(g, f, client, FixedPanels.SCENE_HEIGHT, OuterFrameConfig.Background.ESPRESSO.color, null);
    }

    static void paintMargins(Graphics2D g, Frame f, Client client, int height, Color background, Rectangle dock)
    {
        Paint saved = g.getPaint();
        Color color = g.getColor();
        try
        {
            surround(g, background, 0, 0, f.canvasWidth, f.canvasHeight, f.x, f.y, f.width, f.height);
            border(g, f, dock);
            if (client != null)
            {
                cameraBars(g, f, client, height);
            }
        }
        finally
        {
            g.setColor(color);
            g.setPaint(saved);
        }
    }

    // Only a dock that shares a complete edge with the game belongs inside its trim.
    // Use the visible panel's logical coordinates, including fallback sides and resized docks.
    private static void border(Graphics2D g, Frame f, Rectangle dock)
    {
        int x = f.x, y = f.y, w = f.width, h = f.height;
        if (dock != null && !dock.isEmpty())
        {
            if (dock.x == x && dock.width == w && (dock.y == y + h || dock.y + dock.height == y))
            {
                y = Math.min(y, dock.y);
                h += dock.height;
            }
            else if (dock.y == y && dock.height == h && (dock.x == x + w || dock.x + dock.width == x))
            {
                x = Math.min(x, dock.x);
                w += dock.width;
            }
        }
        // Paint outwards in one-pixel bands without changing the scene, hitboxes or stroke.
        for (Color line : TRIM)
        {
            surround(g, line, x - 1, y - 1, w + 2, h + 2, x, y, w, h);
            x--;
            y--;
            w += 2;
            h += 2;
        }
    }

    private static void cameraBars(Graphics2D g, Frame f, Client client, int height)
    {
        // FrameTrim fills everything else around the current scene. If OSRS
        // additionally letterboxes the camera inside it, cover just those bars.
        int w = client.getViewportWidth();
        int h = client.getViewportHeight();
        int width = FixedPanels.SCENE_WIDTH;
        if (w > 0 && h > 0 && w <= width && h <= height && (w < width || h < height))
        {
            int x = f.x + 4;
            int y = f.y + 4;
            int left = client.getViewportXOffset();
            int top = client.getViewportYOffset();
            // Ignore stale viewport data during a mode change or canvas resize.
            if (left >= x && top >= y && left + w <= x + width && top + h <= y + height)
            {
                surround(g, Color.BLACK, x, y, width, height, left, top, w, h);
            }
        }
    }

    private static void surround(Graphics2D g, Color color, int x, int y, int width, int height,
        int left, int top, int w, int h)
    {
        int bottom = top + h;
        int right = left + w;
        g.setColor(color);
        g.fillRect(x, y, width, top - y);
        g.fillRect(x, bottom, width, y + height - bottom);
        g.fillRect(x, top, left - x, h);
        g.fillRect(right, top, x + width - right, h);
    }
}

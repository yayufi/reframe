package com.outerframe;

import java.awt.Color;
import java.awt.Graphics2D;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;

/**
 * A late background pass on the world layer. RuneLite resets Graphics2D's clip
 * for each overlay, so clipping one overlay cannot constrain the next one.
 * The existing frame and trim instead mask any world drawings outside the scene.
 */
final class SceneClip
{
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
        paintMargins(g, f, client, FixedPanels.SCENE_HEIGHT);
    }

    static void paintMargins(Graphics2D g, Frame f, Client client, int height)
    {
        Color saved = g.getColor();
        g.setColor(Color.BLACK);
        surround(g, 0, 0, f.canvasWidth, f.canvasHeight, f.x, f.y, f.width, f.height);
        // FrameTrim fills everything else around the current scene. If OSRS
        // additionally letterboxes the camera inside it, cover just those bars.
        if (client != null)
        {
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
                    surround(g, x, y, width, height, left, top, w, h);
                }
            }
        }
        g.setColor(saved);
    }

    private static void surround(Graphics2D g, int x, int y, int width, int height,
        int left, int top, int w, int h)
    {
        int bottom = top + h;
        int right = left + w;
        g.fillRect(x, y, width, top - y);
        g.fillRect(x, bottom, width, y + height - bottom);
        g.fillRect(x, top, left - x, h);
        g.fillRect(right, top, x + width - right, h);
    }
}

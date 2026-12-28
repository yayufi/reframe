package com.outerframe;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.Shape;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;

/**
 * A single background pass before the widgets. RuneLite resets Graphics2D's clip
 * for each overlay, so clipping one overlay cannot constrain the next one.
 * The existing frame and trim instead mask any world drawings outside the scene.
 */
public final class SceneClip
{
    private static final Color[] TRIM = {new Color(0x211B16), new Color(0x5B5040), new Color(0x141210)};
    static final int EDGE = TRIM.length;

    private SceneClip() {}

    static void configure(Overlay background)
    {
        // This draws only Reframe's own background and leaves every other overlay as it is.
        // UNDER_WIDGETS follows ABOVE_SCENE, so markers past the edge of the game view end up
        // behind the margin. RuneLite's widget feedback and panels are drawn after it.
        background.setPriority(Math.nextDown(Overlay.PRIORITY_HIGHEST));
    }

    static void paintMargins(Graphics2D g, Frame f, Client client)
    {
        paintMargins(g, f, client, f.sceneHeight(false), OuterFrameConfig.Background.ESPRESSO.color, null);
    }

    static void paintMargins(Graphics2D g, Frame f, Client client, int height, Color background, Rectangle dock)
    {
        Paint saved = g.getPaint();
        Color color = g.getColor();
        try
        {
            surround(g, background, 0, 0, f.canvasWidth, f.canvasHeight, f.x, f.y, f.width, f.height);
            if (f.outsideHud)
            {
                outsideHud(g, f, background, height);
            }
            else
            {
                border(g, f, background, dock);
            }
            if (client != null && (f.outsideHud || f.mode == PinnedMapHost.Mode.CLASSIC))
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

    // The minimap, inventory and chat sit beside the scene, on stone or directly on the margin.
    private static void outsideHud(Graphics2D g, Frame f, Color background, int height)
    {
        int w = f.sceneWidth;
        surround(g, f.backdrop ? PanelSkin.STONE : background, f.x, f.y, f.width, f.height, f.x, f.y, w, height);
        // Continue the frame's trim around the exposed corner, outside the playable area.
        for (int i = 0; i < EDGE; i++)
        {
            g.setColor(TRIM[i]);
            g.fillRect(f.x + w + i, f.y, 1, Math.min(f.height, height + i));
            if (height < f.height)
            {
                g.fillRect(f.x, f.y + height + i, w + i + 1, 1);
            }
        }
        Shape clip = g.getClip();
        if (!f.backdrop)
        {
            // Floating controls have no outer rim. Frame only the scene's own edges.
            int r = FrameShadow.R;
            g.clipRect(f.x - r, f.y - r, w + EDGE + r, height + (height < f.height ? EDGE + r : 2 * r));
        }
        framed(g, f.x, f.y, f.width, f.height, background, false);
        g.setClip(clip);
    }

    // Work in the visible dock's logical coordinates, including fallback sides and custom sizes.
    private static void border(Graphics2D g, Frame f, Color background, Rectangle dock)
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
            else
            {
                int gapX = Math.max(dock.x - x - w, x - dock.x - dock.width);
                int gapY = Math.max(dock.y - y - h, y - dock.y - dock.height);
                int gap = Math.max(gapX, gapY);
                if (gap > 0)
                {
                    Rectangle game = new Rectangle(x, y, w, h);
                    boolean stacked = gapY >= gapX;
                    boolean gameFirst = stacked ? y < dock.y : x < dock.x;
                    separated(g, f, background, gameFirst ? game : dock, stacked, true, gap);
                    separated(g, f, background, gameFirst ? dock : game, stacked, false, gap);
                    return;
                }
                // A custom dock crossing or partially touching the frame must never paint into the game.
            }
        }
        framed(g, x, y, w, h, background, false);
    }

    /** Shadows may meet in the gap, but must stop before the other frame's trim.
     *  Split gaps narrower than two borders between the two facing edges. */
    private static void separated(Graphics2D canvas, Frame f, Color background, Rectangle box,
                                  boolean stacked, boolean first, int gap)
    {
        int reach = gap >= 2 * TRIM.length ? gap - TRIM.length : (gap + (first ? 1 : 0)) / 2;
        Graphics2D g = (Graphics2D) canvas.create();
        try
        {
            if (stacked)
            {
                int start = first ? 0 : box.y - reach;
                int end = first ? box.y + box.height + reach : f.canvasHeight;
                g.clipRect(0, start, f.canvasWidth, end - start);
            }
            else
            {
                int start = first ? 0 : box.x - reach;
                int end = first ? box.x + box.width + reach : f.canvasWidth;
                g.clipRect(start, 0, end - start, f.canvasHeight);
            }
            framed(g, box.x, box.y, box.width, box.height, background, !first);
        }
        finally
        {
            g.dispose();
        }
    }

    /** Continue the same game edge through the floating restore button's opaque background. */
    public static void drawFramedGame(Graphics2D g, int width, int height, Color background)
    {
        framed(g, 0, 0, width, height, background, false);
    }

    private static void framed(Graphics2D g, int x, int y, int w, int h, Color background, boolean blend)
    {
        if (!Color.BLACK.equals(background))
        {
            FrameShadow.paint(g, x, y, w, h, background, blend);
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
        // If OSRS letterboxes the camera inside the scene, cover just those bars.
        int w = client.getViewportWidth();
        int h = client.getViewportHeight();
        int width = f.outsideHud ? f.sceneWidth : FixedPanels.SCENE_WIDTH;
        int edge = f.outsideHud ? 0 : 4;
        if (w > 0 && h > 0 && w <= width && h <= height && (w < width || h < height))
        {
            int x = f.x + edge;
            int y = f.y + edge;
            int left = client.getViewportXOffset();
            int top = client.getViewportYOffset();
            // Ignore stale viewport data during a mode change or canvas resize.
            if (left >= x && top >= y && left + w <= x + width && top + h <= y + height)
            {
                surround(g, Color.BLACK, x, y, width, height, left, top, w, h);
            }
        }
    }

    private static void surround(Graphics2D g, Paint paint, int x, int y, int width, int height,
        int left, int top, int w, int h)
    {
        int bottom = top + h;
        int right = left + w;
        g.setPaint(paint);
        g.fillRect(x, y, width, top - y);
        g.fillRect(x, bottom, width, y + height - bottom);
        g.fillRect(x, top, left - x, h);
        g.fillRect(right, top, x + width - right, h);
    }
}

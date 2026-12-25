package com.outerframe;

import com.outerframe.OuterFrameConfig.PanelBackground;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.geom.Path2D;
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
        // UNDER_WIDGETS follows ABOVE_SCENE. Dynamic overlays draw in ascending
        // priority, so cover world markers (including HIGH resource tiles) before
        // RuneLite's HIGHEST widget feedback and the anchored panels that follow.
        background.setPriority(Math.nextDown(Overlay.PRIORITY_HIGHEST));
    }

    static void paintMargins(Graphics2D g, Frame f, Client client)
    {
        paintMargins(g, f, client, f.sceneHeight(false), OuterFrameConfig.Background.ESPRESSO.color, null);
    }

    static void paintMargins(Graphics2D g, Frame f, Client client, int height, Color background, Rectangle dock)
    {
        paintMargins(g, f, client, height, background, dock, MarginOverlay.finish(PanelBackground.DEFAULT));
    }

    static void paintMargins(Graphics2D g, Frame f, Client client, int height, Color background, Rectangle dock, Paint panel)
    {
        Paint saved = g.getPaint();
        Color color = g.getColor();
        try
        {
            int width = f.sceneWidth;
            int sceneHeight = f.outsideHud ? height : f.height;
            surround(g, background, 0, 0, f.canvasWidth, f.canvasHeight, f.x, f.y, f.width, f.height);
            if (f.outsideHud)
            {
                Paint fill = f.panels != null && f.panels.clearViewPanel ? panel : background;
                surround(g, fill, f.x, f.y, f.width, f.height, f.x, f.y, width, sceneHeight);
                // Continue the frame's trim around the exposed corner, outside the playable area.
                for (int i = 0; i < EDGE; i++)
                {
                    g.setColor(TRIM[i]);
                    g.fillRect(f.x + width + i, f.y, 1, Math.min(f.height, sceneHeight + i));
                    if (sceneHeight < f.height)
                    {
                        g.fillRect(f.x, f.y + sceneHeight + i, width + i + 1, 1);
                    }
                }
            }
            border(g, f, background, dock, sceneHeight == f.height);
        }
        finally
        {
            g.setColor(color);
            g.setPaint(saved);
        }
        cameraBars(g, f, client, height);
    }

    // The camera can change between frames, so these are never part of the stored margins.
    static void cameraBars(Graphics2D g, Frame f, Client client, int height)
    {
        if (client == null || !f.outsideHud && f.mode != PinnedMapHost.Mode.CLASSIC) return;
        Paint saved = g.getPaint();
        Color color = g.getColor();
        cameraBars(g, f, client, f.outsideHud ? f.sceneWidth : FixedPanels.SCENE_WIDTH, height);
        g.setColor(color);
        g.setPaint(saved);
    }

    // Work in the visible dock's logical coordinates, including fallback sides and custom sizes.
    private static void border(Graphics2D g, Frame f, Color background, Rectangle dock, boolean tall)
    {
        Rectangle outline = f.panels == null ? null : f.panels.outer;
        int x = outline == null ? f.x : outline.x;
        int y = outline == null ? f.y : outline.y;
        int w = outline == null ? f.width : outline.width;
        int h = outline == null ? f.height : outline.height;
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
                    separated(g, f, background, gameFirst ? game : dock, stacked, true, gap, gameFirst ? f.panels : null, tall);
                    separated(g, f, background, gameFirst ? dock : game, stacked, false, gap, gameFirst ? null : f.panels, tall);
                    return;
                }
                // A custom dock crossing or partially touching the frame must never paint into the game.
            }
        }
        perimeter(g, x, y, w, h, background, false, f.panels, tall);
    }

    /** Share narrow gaps exactly as the perimeter does. Leave a joined edge to its neighbor. */
    static void clipHeader(Graphics2D g, PanelLayout panels, Rectangle neighbor)
    {
        Rectangle top = panels.top;
        int left = panels.left == null ? top.x : panels.left.x;
        int right = top.x + top.width + (panels.right == null ? 0 : panels.right.width);
        int above = top.y - neighbor.y - neighbor.height;
        int west = left - neighbor.x - neighbor.width;
        int east = neighbor.x - right;
        if (above < 0 && west < 0 && east < 0) return;
        int x = left - trimReach(west, false);
        int y = top.y - trimReach(above, false);
        g.clipRect(x, y, right + trimReach(east, true) - x, top.y + top.height + TRIM.length - y);
    }

    private static int trimReach(int gap, boolean first)
    {
        return gap < 0 ? TRIM.length : Math.min(TRIM.length, (gap + (first ? 1 : 0)) / 2);
    }

    /** Shadows may meet in the gap, but must stop before the other frame's trim.
     *  Split gaps narrower than two borders between the two facing edges. */
    private static void separated(Graphics2D canvas, Frame f, Color background, Rectangle box,
                                  boolean stacked, boolean first, int gap, PanelLayout panels, boolean tall)
    {
        int reach = gap >= 2 * TRIM.length ? gap - TRIM.length : trimReach(gap, first);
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
            perimeter(g, box.x, box.y, box.width, box.height, background, !first, panels, tall);
        }
        finally
        {
            g.dispose();
        }
    }

    // Cut only the exposed HUD edges out of the shared rim. Neighbors that extend
    // past the game (panels, an opaque header or a joined dock) keep their own edge.
    private static void perimeter(Graphics2D source, int x, int y, int w, int h, Color background,
                                  boolean blend, PanelLayout panels, boolean tall)
    {
        Rectangle game = panels == null ? null : panels.floating;
        if (game == null)
        {
            framed(source, x, y, w, h, background, blend);
            return;
        }
        int r = FrameShadow.R;
        int left = game.x + (x == game.x ? -r : EDGE);
        int top = game.y + (y == game.y ? -r : EDGE);
        int right = game.x + game.width;
        int bottom = game.y + game.height;
        int cutX = game.x + panels.sceneWidth + EDGE;
        int cutY = bottom - Frame.CHAT + EDGE;
        right += right == x + w ? r : -EDGE;
        bottom += bottom == y + h ? r : -EDGE;
        Graphics2D g = (Graphics2D) source.create();
        try
        {
            if (game.x == x && game.y == y && game.width == w && game.height == h)
            {
                g.clipRect(left, top, cutX - left, (tall ? bottom : cutY) - top);
            }
            else
            {
                Path2D mask = new Path2D.Float(Path2D.WIND_EVEN_ODD);
                mask.append(new Rectangle(x - r, y - r, w + 2 * r, h + 2 * r), false);
                mask.append(new Rectangle(cutX, top, right - cutX, bottom - top), false);
                if (!tall) mask.append(new Rectangle(left, cutY, cutX - left, bottom - cutY), false);
                g.clip(mask);
            }
            framed(g, x, y, w, h, background, blend);
        }
        finally
        {
            g.dispose();
        }
    }

    /** Continue the same game edge through the floating restore button's opaque background. */
    public static void drawFramedGame(Graphics2D g, Rectangle box, Color bg, PanelLayout panels, boolean tall)
    {
        perimeter(g, box.x, box.y, box.width, box.height, bg, false, panels, tall);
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

    private static void cameraBars(Graphics2D g, Frame f, Client client, int width, int height)
    {
        // If OSRS letterboxes the camera inside the scene, cover just those bars.
        int w = client.getViewportWidth();
        int h = client.getViewportHeight();
        if (w > 0 && h > 0 && w <= width && h <= height && (w < width || h < height))
        {
            int x = f.outsideHud ? f.x : f.x + 4;
            int y = f.outsideHud ? f.y : f.y + 4;
            int left = client.getViewportXOffset();
            int top = client.getViewportYOffset();
            // Ignore stale viewport data during a mode change or canvas resize.
            if (left >= x && top >= y && left + w <= x + width && top + h <= y + height)
            {
                surround(g, Color.BLACK, x, y, width, height, left, top, w, h);
            }
        }
    }

    private static void surround(Graphics2D g, Paint color, int x, int y, int width, int height,
        int left, int top, int w, int h)
    {
        int bottom = top + h;
        int right = left + w;
        g.setPaint(color);
        g.fillRect(x, y, width, top - y);
        g.fillRect(x, bottom, width, y + height - bottom);
        g.fillRect(x, top, left - x, h);
        g.fillRect(right, top, x + width - right, h);
    }
}

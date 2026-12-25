package com.outerframe;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Keeps the finished margin artwork between frames. Client thread only.
 * Only the four strips around the scene are stored, never the scene itself.
 */
final class MarginCache
{
    private Frame frame;
    private int height;
    private Color background;
    private Paint fill;
    private Rectangle dock;
    private Rectangle[] areas;
    private BufferedImage[] strips;

    /** The painter must cover every pixel outside the scene and leave the scene alone. */
    void draw(Graphics2D g, Frame f, int sceneHeight, Color color, Paint panel, Rectangle dockArea,
              Consumer<Graphics2D> painter)
    {
        // Frame is immutable and replaced on every new layout, so identity is enough.
        boolean same = f == frame && sceneHeight == height && color.equals(background)
            && panel == fill && Objects.equals(dockArea, dock);
        if (!same)
        {
            clear();
            frame = f;
            height = sceneHeight;
            background = color;
            fill = panel;
            dock = dockArea == null ? null : new Rectangle(dockArea);
        }
        AffineTransform transform = g.getTransform();
        // While a window or map is being resized every frame differs. Store only a layout seen twice.
        if (!same || !transform.isIdentity())
        {
            painter.accept(g);
            return;
        }
        if (strips == null)
        {
            store(g, painter);
        }
        for (int i = 0; i < strips.length; i++)
        {
            if (strips[i] != null) g.drawImage(strips[i], areas[i].x, areas[i].y, null);
        }
    }

    private void store(Graphics2D g, Consumer<Graphics2D> painter)
    {
        int w = frame.outsideHud ? frame.sceneWidth : frame.width;
        int h = frame.outsideHud ? height : frame.height;
        int right = frame.x + w, bottom = frame.y + h;
        areas = new Rectangle[]{
            new Rectangle(0, 0, frame.canvasWidth, frame.y),
            new Rectangle(0, bottom, frame.canvasWidth, frame.canvasHeight - bottom),
            new Rectangle(0, frame.y, frame.x, h),
            new Rectangle(right, frame.y, frame.canvasWidth - right, h)
        };
        strips = new BufferedImage[areas.length];
        for (int i = 0; i < areas.length; i++)
        {
            Rectangle area = areas[i];
            if (area.isEmpty()) continue;
            BufferedImage image = new BufferedImage(area.width, area.height, BufferedImage.TYPE_INT_RGB);
            Graphics2D copy = image.createGraphics();
            try
            {
                copy.setRenderingHints(g.getRenderingHints());
                copy.translate(-area.x, -area.y);
                painter.accept(copy);
            }
            finally
            {
                copy.dispose();
            }
            strips[i] = image;
        }
    }

    void clear()
    {
        frame = null;
        background = null;
        fill = null;
        dock = null;
        areas = null;
        strips = null;
    }
}

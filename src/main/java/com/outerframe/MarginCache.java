package com.outerframe;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;

/**
 * Keeps the finished margin artwork between frames. Client thread only.
 * Only the frame, its shadow and the panels are stored, in four strips around the scene.
 * The rest of the margin is one flat color, so it is filled instead of copied.
 */
final class MarginCache
{
    private Frame frame;
    private int height;
    private Color background;
    private Paint fill;
    private Rectangle[] flat;
    private Rectangle[] areas;
    private BufferedImage[] strips;

    /** The painter must cover every pixel outside the scene and leave the scene alone. */
    void draw(Graphics2D g, Frame f, int sceneHeight, Color color, Paint panel,
              Consumer<Graphics2D> painter)
    {
        // Frame is immutable and replaced on every new layout, so identity is enough.
        boolean same = f == frame && sceneHeight == height && color.equals(background)
            && panel == fill;
        if (!same)
        {
            clear();
            frame = f;
            height = sceneHeight;
            background = color;
            fill = panel;
        }
        AffineTransform transform = g.getTransform();
        // While a window is being resized every frame differs. Store only a layout seen twice.
        if (!same || !transform.isIdentity())
        {
            painter.accept(g);
            return;
        }
        if (strips == null)
        {
            store(g, painter);
        }
        Paint paint = g.getPaint();
        Color saved = g.getColor();
        g.setColor(background);
        for (Rectangle area : flat)
        {
            g.fillRect(area.x, area.y, area.width, area.height);
        }
        g.setColor(saved);
        g.setPaint(paint);
        for (int i = 0; i < strips.length; i++)
        {
            if (strips[i] != null) g.drawImage(strips[i], areas[i].x, areas[i].y, null);
        }
    }

    private void store(Graphics2D g, Consumer<Graphics2D> painter)
    {
        int w = frame.outsideHud ? frame.sceneWidth : frame.width;
        int h = frame.outsideHud ? height : frame.height;
        Rectangle canvas = new Rectangle(frame.canvasWidth, frame.canvasHeight);
        // Nothing is drawn further from the frame or its panels than the shadow reaches.
        Rectangle art = frame.panels == null ? new Rectangle(frame.x, frame.y, frame.width, frame.height)
            : new Rectangle(frame.panels.outer);
        art.grow(FrameShadow.R, FrameShadow.R);
        art = art.intersection(canvas);
        flat = around(canvas, art);
        areas = around(art, new Rectangle(frame.x, frame.y, w, h));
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

    private static Rectangle[] around(Rectangle outer, Rectangle inner)
    {
        int right = inner.x + inner.width, bottom = inner.y + inner.height;
        return new Rectangle[]{
            new Rectangle(outer.x, outer.y, outer.width, inner.y - outer.y),
            new Rectangle(outer.x, bottom, outer.width, outer.y + outer.height - bottom),
            new Rectangle(outer.x, inner.y, inner.x - outer.x, inner.height),
            new Rectangle(right, inner.y, outer.x + outer.width - right, inner.height)
        };
    }

    void clear()
    {
        frame = null;
        background = null;
        fill = null;
        flat = null;
        areas = null;
        strips = null;
    }
}

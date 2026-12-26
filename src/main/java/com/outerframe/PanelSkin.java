package com.outerframe;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.image.BufferedImage;
import java.util.Random;

/** The same stone rim surrounds each overlay panel. */
final class PanelSkin
{
    private static final TexturePaint FRAME = stone(0x322c26, 9);
    static final int HEADER_RGB = 0x493e33;
    static final TexturePaint HEADER_STONE = stone(HEADER_RGB, 4);
    static final Color FRAME_EDGE = new Color(0x171410);

    private PanelSkin() {}

    static void paint(Graphics2D source, Rectangle area, int header, Paint fill)
    {
        if (area == null || area.isEmpty() || area.height <= header) return;
        int y = area.y + header, height = area.height - header;
        Graphics2D g = (Graphics2D) source.create();
        try
        {
            // Align the grain across the three overlay panels.
            g.setPaint(fill);
            g.fillRect(area.x, y, area.width, height);
            g.translate(area.x, y);
            g.clipRect(0, 0, area.width, height);
            frame(g, area.width, height);
        }
        finally
        {
            g.dispose();
        }
    }

    private static void frame(Graphics2D g, int w, int h)
    {
        int side = 7, rim = 9;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setPaint(FRAME);
        g.fillRect(0, 0, w, rim);
        g.fillRect(0, h - rim, w, rim);
        g.fillRect(0, rim, side, h - 2 * rim);
        g.fillRect(w - side, rim, side, h - 2 * rim);
        g.setColor(FRAME_EDGE);
        g.drawRect(0, 0, w - 1, h - 1);
        g.drawRect(side - 1, rim - 1, w - 2 * side + 1, h - 2 * rim + 1);
        g.setColor(new Color(0x605748));
        g.drawLine(1, 1, w - 2, 1);
        g.drawLine(1, 1, 1, h - 2);
        g.drawLine(side, h - rim + 1, w - side + 1, h - rim + 1);
        g.drawLine(w - side + 1, rim - 1, w - side + 1, h - rim);
        g.setColor(new Color(0x211c18));
        g.drawLine(w - 2, 2, w - 2, h - 2);
        g.drawLine(2, h - 2, w - 2, h - 2);
    }

    /** Generate the seamless stone texture once for the frame. */
    static TexturePaint stone(int rgb, int contrast)
    {
        final int size = 64;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(31337L + rgb);
        int[][] cloud = new int[16][16];
        for (int[] row : cloud)
        {
            for (int j = 0; j < row.length; j++)
            {
                row[j] = random.nextInt(2 * contrast + 1) - contrast;
            }
        }
        for (int y = 0; y < size; y++)
        {
            int iy = y >> 2, fy = y & 3;
            for (int x = 0; x < size; x++)
            {
                int ix = x >> 2, fx = x & 3;
                int[] a = cloud[iy], b = cloud[(iy + 1) & 15];
                int u = a[ix] * (4 - fx) + a[(ix + 1) & 15] * fx;
                int v = b[ix] * (4 - fx) + b[(ix + 1) & 15] * fx;
                int shade = (u * (4 - fy) + v * fy) / 16 + random.nextInt(2 * contrast + 1) - contrast;
                if (random.nextInt(16) == 0)
                {
                    shade += random.nextBoolean() ? contrast : -contrast;
                }
                image.setRGB(x, y, rgb + shade * 0x010101);
            }
        }
        return new TexturePaint(image, new Rectangle(0, 0, size, size));
    }
}

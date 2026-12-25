package com.outerframe;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.TexturePaint;
import java.awt.image.BufferedImage;

/** The framed strip's stone, riveted ends and decorative side-panel engravings. */
final class Header
{
    private static final int COLUMN = PanelLayout.COLUMN, TRIM = SceneClip.EDGE, PLATE = 27;
    /** Room inside the strip for the exposed iron end and its contact shadow. */
    private static final int INSET = PLATE - TRIM + 2;
    private static final Color SHADOW = new Color(0x45180f08, true);
    private static final TexturePaint STONE = PanelSkin.stone(0x493e33, 4);
    private static final TexturePaint IRON = PanelSkin.stone(0x393734, 6);
    private static final BufferedImage FLUSH = plate(PanelLayout.HEADER_HEIGHT + TRIM);
    private static final BufferedImage OVERLAP = plate(PanelLayout.HEADER_HEIGHT + 2 * TRIM);
    private static final BufferedImage STAR = engraving();

    private Header() {}

    /** The strip extends across the side panels. Only the fittings overlap the trim. */
    static void paint(Graphics2D source, Rectangle top, boolean left, boolean right)
    {
        int start = left ? COLUMN : 0;
        int w = start + top.width + (right ? COLUMN : 0);
        Graphics2D g = (Graphics2D) source.create();
        try
        {
            g.translate(top.x - start, top.y);
            g.setPaint(STONE);
            g.fillRect(0, 0, w, top.height);
            g.setColor(PanelSkin.FRAME_EDGE);
            g.fillRect(0, top.height - 1, w, 1);
            int offset = COLUMN / 2 - STAR.getWidth() / 2;
            if (left) g.drawImage(STAR, offset, 0, null);
            if (right) g.drawImage(STAR, w - COLUMN + offset, 0, null);
            g.setColor(SHADOW);
            g.fillRect(INSET - 2, 0, 2, top.height);
            g.fillRect(w - INSET, 0, 2, top.height);
            // Stop flush above the game. Only the side-panel trim can sit behind the fittings.
            g.drawImage(left ? OVERLAP : FLUSH, -TRIM, -TRIM, null);
            g.drawImage(right ? OVERLAP : FLUSH, w + TRIM - PLATE, -TRIM, null);
        }
        finally
        {
            g.dispose();
        }
    }

    private static BufferedImage plate(int h)
    {
        BufferedImage image = new BufferedImage(PLATE, h, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        try
        {
            int x = PLATE - 1, y = h - 1;
            Polygon edge = new Polygon(new int[]{2, x - 2, x, x, x - 2, 2, 0, 0},
                new int[]{0, 0, 2, y - 2, y, y, y - 2, 2}, 8);
            g.setPaint(IRON);
            g.fillPolygon(edge);
            g.setColor(new Color(0x110e0b));
            g.drawPolygon(edge);
            g.setColor(new Color(0x827867));
            g.drawLine(3, 1, x - 3, 1);
            g.drawLine(1, 2, 2, 1);
            g.drawLine(1, 2, 1, y - 2);
            g.setColor(new Color(0x221e1a));
            g.drawLine(3, y - 1, x - 3, y - 1);
            g.drawLine(x - 1, y - 2, x - 2, y - 1);
            g.drawLine(x - 1, 2, x - 1, y - 2);
            for (int row : new int[]{5, h - 7})
            {
                g.setColor(new Color(0x25211b));
                g.drawLine(4, row, x - 4, row);
                g.setColor(new Color(0x5d5345));
                g.drawLine(4, row + 1, x - 4, row + 1);
            }
            g.translate(PLATE / 2, h / 2);
            g.setColor(new Color(0x191511));
            g.fillRect(-2, -3, 5, 7);
            g.fillRect(-3, -2, 7, 5);
            g.setColor(new Color(0x594936));
            g.fillRect(-1, -2, 3, 5);
            g.fillRect(-2, -1, 5, 3);
            g.setColor(new Color(0x998662));
            g.fillRect(-1, -2, 3, 3);
            g.fillRect(-2, -1, 3, 2);
            g.setColor(new Color(0xc6af82));
            g.fillRect(-1, -1, 2, 1);
        }
        finally
        {
            g.dispose();
        }
        return image;
    }

    private static BufferedImage engraving()
    {
        BufferedImage image = new BufferedImage(151, PanelLayout.HEADER_HEIGHT, BufferedImage.TYPE_INT_ARGB);
        int cx = image.getWidth() / 2;
        for (int sign : new int[]{-1, 1})
        {
            for (int d = 14; d < 75; d++)
            {
                int alpha = Math.min(153, (75 - d) * 5);
                image.setRGB(cx + sign * d, 15, alpha << 24 | 0x180f08);
            }
            int x = cx + sign * 32;
            for (int y = 12; y <= 19; y++)
            {
                image.setRGB(x, y, 0xff211810);
                image.setRGB(x + 1, y, 0xff796447);
            }
        }
        // Smooth only the small four-point cut. The lines and rivets stay pixel sharp.
        for (int y = -8; y <= 9; y++)
        {
            for (int x = -9; x <= 10; x++) image.setRGB(cx + x, 15 + y, facet(x, y));
        }
        return image;
    }

    /** Integrate the four facets, upper-left inner shadow and lower-right lip once at load. */
    private static int facet(int x, int y)
    {
        final int samples = 24;
        int r = 0, g = 0, b = 0, coverage = 0;
        for (int j = 0; j < samples; j++)
        {
            double v = y + (j + .5) / samples - .5;
            double width = halfWidth(v), lip = halfWidth(v - .84);
            for (int i = 0; i < samples; i++)
            {
                double u = x + (i + .5) / samples - .5;
                int color;
                if (Math.abs(u) < width)
                {
                    if (Math.abs(u - .47) >= lip) color = 0x140e0a;
                    else if (v < 0) color = u < 0 ? 0x150f0a : 0x2d2118;
                    else color = u < 0 ? 0x271b10 : 0x503d29;
                }
                else if (Math.abs(u - .49) < lip) color = 0x806c50;
                else continue;
                r += color >> 16;
                g += color >> 8 & 255;
                b += color & 255;
                coverage++;
            }
        }
        if (coverage == 0) return 0;
        int alpha = (int) Math.round(255.0 * coverage / (samples * samples));
        return alpha << 24 | (r / coverage) << 16 | (g / coverage) << 8 | b / coverage;
    }

    private static double halfWidth(double y)
    {
        double t = 1 - Math.pow(Math.abs(y) / 8.5, .7);
        return t <= 0 ? 0 : 9.5 * Math.pow(t, 1 / .7);
    }
}

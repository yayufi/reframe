package com.outerframe.atlas;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

/** Decorative stone leaves at the ends of a horizontal dock. No component or input target. */
public final class CompassDoor {
    private static final TexturePaint STONE = GameSkin.stone(0x312922, 4);
    private static final Color SEAM = new Color(0x130e09);
    private static final Color LEFT_LIP = new Color(0x64533d), RIGHT_LIP = new Color(0x806d50);
    private static final Color CUT = new Color(0x15110d), LIGHT = new Color(0x68563f);
    private static final Color GROOVE = new Color(0x4215110d, true);
    private static final Color CORNER_LIGHT = new Color(0x6068563f, true), CORNER_DARK = new Color(0x9015110d, true);
    private static final int COLUMN = 210;
    // The arcs should still be climbing as they enter the seam. Keep more of the star visible.
    private static final int RING_CROP = 24, STAR_CROP = 8;
    private static final BufferedImage ROSE = engraving();

    private CompassDoor() {}

    public static void paint(Graphics2D graphics, Rectangle bounds, boolean right) {
        if (bounds == null || bounds.isEmpty()) return;
        int w = bounds.width, h = bounds.height;
        Graphics2D g = (Graphics2D) graphics.create(bounds.x, bounds.y, w, h);
        try {
            g.setPaint(STONE);
            g.fillRect(0, 0, w, h);
            int side = Math.min(BigWindow.EDGE, w / 4), rim = Math.min(BigWindow.TOP, h / 4);
            if (side >= 2 && rim >= 2) {
                // Clip the map-facing side of the standard frame away, leaving only the door lip.
                int offset = right ? side + 2 : 0;
                g.translate(-offset, 0);
                GameSkin.frame(g, w + side + 2, h, side, rim, rim);
                g.translate(offset, 0);
                if (w >= 100 && h >= 116) corners(g, right, w, h);

                double scale = Math.min(w / (double) COLUMN, (h - 2.0 * rim) / ROSE.getHeight());
                int width = (int) Math.round(ROSE.getWidth() * scale);
                int height = (int) Math.round(ROSE.getHeight() * scale);
                int x = right ? 2 : w - 2, y = (h - height) / 2;
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                // Turn the second half through 180 degrees so opposite facets catch the light.
                g.drawImage(ROSE, right ? x + width : x - width, right ? y + height : y,
                    x, right ? y : y + height, 0, 0, ROSE.getWidth(), ROSE.getHeight(), null);
            }
            g.setColor(right ? RIGHT_LIP : LEFT_LIP);
            g.fillRect(right ? 1 : w - 2, 0, 1, h);
            g.setColor(SEAM);
            g.fillRect(right ? 0 : w - 1, 0, 1, h);
        } finally {
            g.dispose();
        }
    }

    private static void corners(Graphics2D g, boolean right, int w, int h) {
        int x = right ? w - 11 : 10, direction = right ? -1 : 1;
        g.setColor(GROOVE);
        g.drawLine(x, 54, x, h - 55);
        for (int end = 0; end < 2; end++) {
            int y = end == 0 ? 12 : h - 13, dy = end == 0 ? 1 : -1;
            g.setColor(CORNER_LIGHT);
            g.drawLine(x, y + dy, x + direction * 29, y + dy);
            g.setColor(CORNER_DARK);
            g.drawLine(x, y, x + direction * 29, y);
            g.drawLine(x, y, x, y + dy * 29);
            int u = x + direction * 8, v = y + dy * 8;
            g.drawLine(u, v, u + direction * 7, v);
            g.drawLine(u, v, u, v + dy * 7);
            g.setColor(CORNER_LIGHT);
            g.drawLine(u, v + dy * 7, u + direction * 7, v);
        }
    }

    /** Rasterize the fine cuts just once, with the inner edge of the leaf at the right. */
    private static BufferedImage engraving() {
        BufferedImage image = new BufferedImage(184, 220, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setComposite(AlphaComposite.SrcOver.derive(.71f));
            g.translate(image.getWidth() + RING_CROP, image.getHeight() / 2);
            for (int radius : new int[]{87, 101, 105}) {
                groove(g, new Ellipse2D.Double(-radius, -radius, 2 * radius, 2 * radius));
            }
            for (int i = -17; i <= 17; i++) {
                double a = i * Math.PI / 36, x = -Math.cos(a), y = Math.sin(a);
                int r = i % 3 == 0 ? 91 : 96;
                groove(g, new Line2D.Double(r * x, r * y, 100 * x, 100 * y));
            }
            g.translate(STAR_CROP - RING_CROP, 0);
            for (int i = -2; i <= 2; i++) {
                boolean polar = Math.abs(i) == 2;
                int tip = i == 0 ? 137 : polar ? 141 : 72;
                double angle = -i * Math.PI / 4;
                g.rotate(angle);
                for (int side = -1; side <= 1; side += 2) {
                    Path2D point = new Path2D.Double();
                    point.moveTo(0, 0);
                    point.lineTo(polar ? -28 : -24, side * (polar ? 18 : 10));
                    point.lineTo(-tip, 0);
                    point.closePath();
                    g.setColor(new Color(0x17120f));
                    g.draw(point);
                    g.setColor(new Color(side > 0 ? 0x65533f : 0x1b1510));
                    g.fill(point);
                }
                g.rotate(-angle);
            }
            for (int radius : new int[]{18, 15, 8}) {
                g.setColor(new Color(radius == 15 ? 0x6b563e : 0x191510));
                g.fillOval(-radius, -radius, 2 * radius, 2 * radius);
            }
            groove(g, new Line2D.Double(-184, 0, -144, 0));
        } finally {
            g.dispose();
        }
        return image;
    }

    private static void groove(Graphics2D g, Shape shape) {
        g.translate(0, 1);
        g.setColor(LIGHT);
        g.draw(shape);
        g.translate(0, -1);
        g.setColor(CUT);
        g.draw(shape);
    }
}

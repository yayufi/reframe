package com.outerframe.atlas;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Random;
import javax.swing.*;
import net.runelite.client.ui.FontManager;
import static java.lang.Math.*;

/**
 * Map-local raster styling. All paint is generated here, using the fonts already loaded by
 * RuneLite. No extra asset files, live widget queries or modifications to UIManager defaults.
 */
public final class GameSkin {
    static final Font BODY = FontManager.getRunescapeFont();
    static final Font BOLD = FontManager.getRunescapeBoldFont();
    static final Font SMALL = FontManager.getRunescapeSmallFont();
    static final Color ORANGE = new Color(0xff981f);
    static final Color WHITE = new Color(0xfffcf4);
    static final Color UNAVAILABLE = new Color(0xaaa398);
    static final Color FRAME_EDGE = new Color(0x171410);
    static final Color EDGE = new Color(0x231d18);
    static final Color BRASS = new Color(0xe5a432);
    private static final Color GOLD_LIGHT = new Color(0xffcf5d);
    private static final Color GOLD_SHADOW = new Color(0xb36b17);
    static final Color RETURN_RED = new Color(0xf33838);
    private static final Color RETURN_HOT = new Color(0xff6565);
    private static final Color RETURN_LIGHT = new Color(0xff9393);
    private static final Color RETURN_SHADOW = new Color(0x981414);
    static final Color LIT = new Color(0xffdd78);
    static final Color FIELD = new Color(0x342d25);
    static final TexturePaint PANEL = stone(0x493e33, 4);
    private static final TexturePaint DRAWER = stone(0x27211b, 3);
    private static final TexturePaint SELECT = stone(0x493f34, 3);
    private static final TexturePaint SELECT_HOT = stone(0x574a39, 4);
    private static final TexturePaint SELECT_ARROW = stone(0x675b49, 5);
    private static final TexturePaint FRAME = stone(0x322c26, 9);
    private static final TexturePaint GREY = stone(0x51514c, 6);
    private static final TexturePaint GREY_HOT = stone(0x66655e, 6);
    private static final TexturePaint GREY_DOWN = stone(0x41403b, 5);
    private static final TexturePaint OFF = stone(0x413c36, 4);
    private static final TexturePaint RED = stone(0x821f1b, 7);
    private static final TexturePaint RED_HOT = stone(0x9d2a23, 7);
    private static final TexturePaint RED_DOWN = stone(0x601815, 5);

    private GameSkin() {}

    /** Rendered into the game margins. No Swing component or mouse target. */
    public static void overlayPanel(Graphics2D source, Rectangle area, int header, Paint fill) {
        if (area == null || area.isEmpty() || area.height <= header) return;
        int y = area.y + header, height = area.height - header;
        Graphics2D g = (Graphics2D) source.create();
        try {
            // Keep grain aligned with Clear View across all panel joins.
            g.setPaint(fill);
            g.fillRect(area.x, y, area.width, height);
            g.translate(area.x, y);
            g.clipRect(0, 0, area.width, height);
            int side = min(BigWindow.EDGE, area.width / 4);
            int rim = min(BigWindow.TOP, height / 4);
            if (side >= 2 && rim >= 2) frame(g, area.width, height, side, rim, rim);
        } finally {
            g.dispose();
        }
    }

    /** Small seamless mottled tiles are created just once. Tile offsets are screen independent. */
    static TexturePaint stone(int rgb, int contrast) {
        final int size = 64;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(31337L + rgb);
        int[][] cloud = new int[16][16];
        for (int[] row : cloud) {
            for (int j = 0; j < row.length; j++) {
                row[j] = random.nextInt(2 * contrast + 1) - contrast;
            }
        }
        for (int y = 0; y < size; y++) {
            int iy = y >> 2, fy = y & 3;
            for (int x = 0; x < size; x++) {
                int ix = x >> 2, fx = x & 3;
                int[] a = cloud[iy], b = cloud[(iy + 1) & 15];
                int u = a[ix] * (4 - fx) + a[(ix + 1) & 15] * fx;
                int v = b[ix] * (4 - fx) + b[(ix + 1) & 15] * fx;
                int shade = (u * (4 - fy) + v * fy) / 16 + random.nextInt(2 * contrast + 1) - contrast;
                if (random.nextInt(16) == 0) {
                    shade += random.nextBoolean() ? contrast : -contrast;
                }
                image.setRGB(x, y, rgb + shade * 0x010101);
            }
        }
        return new TexturePaint(image, new Rectangle(0, 0, size, size));
    }

    static void crisp(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
    }

    static void text(Graphics2D g, String value, int x, int centerY, Color color) {
        if (value == null || value.isEmpty()) return;
        crisp(g);
        FontMetrics fm = g.getFontMetrics();
        int baseline = centerY + (fm.getAscent() - fm.getDescent()) / 2;
        TextSprites.shadowed(g, value, x, baseline, color);
    }

    /** Plain game labels still provide Swing metrics and accessibility names. */
    static JLabel caption(String value, Color color, Font font, int alignment) {
        JLabel label = new JLabel() {
            @Override protected void paintComponent(Graphics graphics) {
                if (getText() == null || getText().isEmpty()) return;
                Graphics2D g = (Graphics2D) graphics.create();
                try {
                    g.setFont(getFont());
                    crisp(g);
                    Insets margin = getInsets();
                    int remaining = getWidth() - margin.left - margin.right
                        - g.getFontMetrics().stringWidth(getText());
                    int anchor = getHorizontalAlignment();
                    int offset = anchor == CENTER ? remaining / 2 : (anchor == RIGHT || anchor == TRAILING) ? remaining : 0;
                    text(g, getText(), margin.left + max(0, offset),
                        (getHeight() + margin.top - margin.bottom) / 2,
                        isEnabled() ? getForeground() : UNAVAILABLE);
                } finally {
                    g.dispose();
                }
            }
        };
        label.putClientProperty("html.disable", Boolean.TRUE);
        label.setText(value);
        label.setForeground(color);
        label.setFont(font);
        label.setHorizontalAlignment(alignment);
        return label;
    }

    /** Mirror the four corners for restore, keeping the light source at the top left. */
    static void windowCorners(Graphics2D g, int x, int y, int w, int h, int length,
                              boolean restore, boolean hot) {
        crisp(g);
        Color face = restore ? RETURN_RED : BRASS;
        Color lit = restore ? RETURN_HOT : LIT;
        Color shine = restore ? RETURN_LIGHT : GOLD_LIGHT;
        Color shade = restore ? RETURN_SHADOW : GOLD_SHADOW;
        int weight = max(2, (length + 2) / 3);
        int rim = weight >= 3 ? 2 : 1;
        // Only the large exit control has room for shafts beyond the bracket heads.
        int tail = restore && weight >= 5 ? length - weight + length / 8 : 0;
        for (int i = 0; i < 4; i++) {
            boolean left = (i & 1) == 0, top = i < 2;
            int u = left ? x : x + w - length;
            int v = top ? y : y + h - length;
            boolean barLeft = left != restore, barTop = top != restore;
            bracket(g, u - rim, v - rim, length + 2 * rim, weight + 2 * rim, barLeft, barTop, tail, EDGE);
            bracket(g, u, v, length, weight, barLeft, barTop, tail, hot ? WHITE : shine);
            if (weight >= 5) {
                bracket(g, u + rim, v + rim, length - rim, weight - rim, barLeft, barTop, tail,
                    hot ? face : shade);
                bracket(g, u + rim, v + rim, length - 2 * rim, weight - 2 * rim, barLeft, barTop, tail,
                    hot ? lit : face);
            } else {
                bracket(g, u + 1, v + 1, length - 1, weight - 1, barLeft, barTop, tail, hot ? lit : face);
            }
        }
    }

    private static void bracket(Graphics2D g, int x, int y, int side, int weight,
                                boolean left, boolean top, int tail, Color color) {
        g.setColor(color);
        g.fillRect(left ? x : x + side - weight, y, weight, side);
        g.fillRect(x, top ? y : y + side - weight, side, weight);
        if (tail > 0) {
            // Join inside the elbow, so the stroke cannot blunt the square tip.
            int u = left ? x + weight - 1 : x + side - weight + 1;
            int v = top ? y + weight - 1 : y + side - weight + 1;
            g.setStroke(new BasicStroke(max(1, weight - 1), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            g.drawLine(u, v, u + (left ? tail : -tail), v + (top ? tail : -tail));
        }
    }

    /** Fill an octagonal button with stepped pixel corners. The original component still owns input. */
    private static void face(Graphics2D g, int w, int h, int inset, int cut, Paint paint) {
        int left = inset, right = w - inset, top = inset, bottom = h - inset;
        g.setPaint(paint);
        g.fillRect(left, top + cut, right - left, bottom - top - 2 * cut);
        for (int row = 0; row < cut; row++) {
            int skip = cut - row;
            int length = right - left - 2 * skip;
            g.fillRect(left + skip, top + row, length, 1);
            g.fillRect(left + skip, bottom - row - 1, length, 1);
        }
    }

    static void button(Graphics2D g, int w, int h, boolean red, boolean hot, boolean pressed, boolean enabled) {
        if (w < 8 || h < 8) return;
        crisp(g);
        int cut = min(w, h) >= 25 ? 4 : 2;
        TexturePaint base = !enabled ? OFF
            : red ? (pressed ? RED_DOWN : hot ? RED_HOT : RED)
            : (pressed ? GREY_DOWN : hot ? GREY_HOT : GREY);
        Color rim = !enabled ? new Color(0x514b43) : red ? new Color(hot ? 0xcc6050 : 0x9e3f39)
            : new Color(hot ? 0x999689 : 0x726e63);
        Color lip = red ? new Color(0x631b17) : new Color(0x393631);
        face(g, w, h, 0, cut, red ? new Color(0x3e100e) : new Color(0x26231e));
        face(g, w, h, 1, cut - 1, pressed ? lip : rim);
        face(g, w, h, 2, max(0, cut - 1), base);
        g.setColor(pressed ? rim : lip);
        g.drawLine(2, h - cut - 1, cut, h - 3);
        g.drawLine(w - 3, cut, w - 3, h - cut - 1);
        g.drawLine(w - 3, h - cut - 1, w - cut - 1, h - 3);
        g.drawLine(cut, h - 3, w - cut - 1, h - 3);
        g.setColor(pressed ? lip : rim);
        g.drawLine(2, cut, cut, 2);
        g.drawLine(w - cut - 1, 2, w - 3, cut);
        // Small chips on the rim break up long straight runs without a gradient.
        if (w >= 30 && h >= 20) {
            g.setColor(new Color(0, 0, 0, 41));
            for (int x = 9; x < w - 6; x += 19) {
                g.fillRect(x, 1, 2, 2);
                g.fillRect(w - x, h - 2, 2, 1);
            }
        }
    }

    /** One continuous surface for the black tab and chevrons. */
    static void drawer(Graphics2D g, int w, int h, boolean hot) {
        crisp(g);
        face(g, w, h, 0, 3, EDGE);
        face(g, w, h, 1, 2, hot ? new Color(0xac8956) : new Color(0x675d50));
        face(g, w, h, 2, 2, DRAWER);
    }

    static void field(Graphics2D g, int w, int h, boolean hot) {
        crisp(g);
        g.setColor(new Color(0x16120e));
        g.fillRect(0, 0, w, h);
        g.setColor(hot ? new Color(0x9f8054) : new Color(0x60584d));
        g.drawLine(1, h - 2, w - 2, h - 2);
        g.drawLine(w - 2, 1, w - 2, h - 2);
        g.setPaint(hot ? SELECT_HOT : SELECT);
        g.fillRect(2, 2, w - 4, h - 4);
    }

    static void dropdown(Graphics2D g, int w, int h, boolean hot, boolean pressed) {
        field(g, w, h, hot);
        int side = min(21, h - 4), x = w <= 36 ? (w - side) / 2 : w - side - 2, y = (h - side) / 2;
        g.setColor(EDGE);
        g.fillRect(x, y, side, side);
        g.setColor(pressed ? EDGE : new Color(0x8a7e69));
        g.fillRect(x + 1, y + 1, side - 2, side - 2);
        g.setPaint(SELECT_ARROW);
        g.fillRect(x + 2, y + 2, side - 3, side - 3);
        g.setColor(EDGE);
        int cx = x + side / 2, cy = y + side / 2 + (pressed ? 1 : 0);
        g.fillRect(cx - 1, cy - 6, 3, 10);
        for (int row = 0; row < 6; row++) {
            g.fillRect(cx - 5 + row, cy + row, 11 - row * 2, 1);
        }
    }

    /** Engraved metal trim stays inside the existing non-interactive perimeter. */
    static void frame(Graphics2D g, int w, int h, int side, int top, int bottom) {
        crisp(g);
        g.setPaint(FRAME);
        g.fillRect(0, 0, w, top);
        g.fillRect(0, h - bottom, w, bottom);
        g.fillRect(0, top, side, h - top - bottom);
        g.fillRect(w - side, top, side, h - top - bottom);
        g.setColor(FRAME_EDGE);
        g.drawRect(0, 0, w - 1, h - 1);
        g.drawRect(side - 1, top - 1, w - 2 * side + 1, h - top - bottom + 1);
        g.setColor(new Color(0x605748));
        g.drawLine(1, 1, w - 2, 1);
        g.drawLine(1, 1, 1, h - 2);
        g.drawLine(side, h - bottom + 1, w - side + 1, h - bottom + 1);
        g.drawLine(w - side + 1, top - 1, w - side + 1, h - bottom);
        g.setColor(new Color(0x211c18));
        g.drawLine(w - 2, 2, w - 2, h - 2);
        g.drawLine(2, h - 2, w - 2, h - 2);
    }

    // AWT ovals shift the optical centre by half a pixel at these small odd sizes.
    private static void disc(Graphics2D g, int radius) {
        for (int y = -radius; y <= radius; y++) {
            int dx = (int) sqrt(radius * (radius + 1) - y * y);
            g.fillRect(-dx, y, 2 * dx + 1, 1);
        }
    }

    static void symbol(Graphics2D source, String glyph, int cx, int cy, boolean enabled, boolean hot, int room) {
        Graphics2D g = (Graphics2D) source.create();
        try {
            crisp(g);
            g.translate(cx, cy);
            Color fill = enabled ? hot ? LIT : BRASS : new Color(0x746c60);
            Color highlight = enabled ? GOLD_LIGHT : new Color(0x8b8375);
            if ("FLOOR_UP".equals(glyph) || "FLOOR_DOWN".equals(glyph)) {
                if (room < 22) g.scale(.8, .8);
                if ("FLOOR_DOWN".equals(glyph)) g.scale(1, -1);
                g.setColor(EDGE);
                g.fillRect(-4, 0, 9, 10);
                for (int i = 0; i < 11; i++) {
                    int dx = (i * 3 + 2) / 4;
                    g.fillRect(-dx, i - 9, 2 * dx + 1, 1);
                }
                g.setColor(fill);
                g.fillRect(-2, -1, 5, 9);
                for (int i = 0; i < 7; i++) {
                    int dx = i * 3 / 4;
                    g.fillRect(-dx, i - 7, 2 * dx + 1, 1);
                }
                g.setColor(highlight);
                g.fillRect(-2, 0, 1, 7);
                g.drawLine(-4, -1, 0, -7);
            } else if ("CENTRE".equals(glyph) || "BROWSE".equals(glyph)) {
                if (enabled && "BROWSE".equals(glyph)) {
                    fill = new Color(hot ? 0x9ee477 : 0x73c65a);
                    highlight = new Color(hot ? 0xe1ffc4 : 0xc7f5a2);
                }
                // The wide browse button has more room than the small on-map crosshair.
                boolean wide = "BROWSE".equals(glyph);
                int radius = wide ? 10 : 8;
                int arm = wide ? 13 : 10;
                g.setColor(EDGE);
                disc(g, radius);
                g.fillRect(-arm, -3, 2 * arm + 1, 7);
                g.fillRect(-3, -arm, 7, 2 * arm + 1);
                g.setColor(highlight);
                disc(g, radius - 2);
                arm -= 2;
                g.fillRect(-arm, -1, 2 * arm + 1, 3);
                g.fillRect(-1, -arm, 3, 2 * arm + 1);
                g.setColor(fill);
                g.translate(1, 1);
                disc(g, radius - 3);
                g.translate(-1, -1);
                g.fillRect(-arm, 0, 2 * arm + 1, 2);
                g.fillRect(0, -arm, 2, 2 * arm + 1);
                g.setColor(EDGE);
                disc(g, radius / 2);
                g.setColor(fill);
                if (wide) {
                    disc(g, 2);
                    g.setColor(highlight);
                    g.fillRect(-1, -2, 2, 2);
                    g.fillRect(-2, -1, 1, 2);
                } else {
                    g.fillRect(-1, -1, 3, 3);
                    g.setColor(highlight);
                    g.fillRect(-1, -1, 1, 3);
                }
            } else if ("MINUS".equals(glyph) || "PLUS".equals(glyph)) {
                boolean plus = "PLUS".equals(glyph);
                g.setColor(EDGE);
                g.fillRect(-8, -3, 17, 7);
                if (plus) g.fillRect(-3, -8, 7, 17);
                g.setColor(fill);
                g.fillRect(-6, -1, 13, 3);
                if (plus) g.fillRect(-1, -6, 3, 13);
                g.setColor(highlight);
                g.drawLine(-6, -1, plus ? -2 : 6, -1);
                if (plus) g.drawLine(-1, -6, -1, 6);
            } else {
                g.scale(.78, .78);
                g.setColor(EDGE);
                g.translate(1, 1);
                PoiIcons.glyph(g, glyph, 0, 0);
                g.translate(-1, -1);
                g.setColor("CLOSE".equals(glyph) ? WHITE : fill);
                PoiIcons.glyph(g, glyph, 0, 0);
            }
        } finally {
            g.dispose();
        }
    }

    static void styleMenuItem(JMenuItem item) {
        if (item instanceof JMenu) {
            item.setUI(new javax.swing.plaf.basic.BasicMenuUI() {
                @Override protected void paintText(Graphics g, JMenuItem c, Rectangle r, String label) {
                    menuText(g, c, r, label);
                }

                @Override protected void paintBackground(Graphics g, JMenuItem c, Color color) {
                    menuBackground(g, c);
                }
            });
        } else {
            item.setUI(new javax.swing.plaf.basic.BasicMenuItemUI() {
                @Override protected void paintText(Graphics g, JMenuItem c, Rectangle r, String label) {
                    menuText(g, c, r, label);
                }

                @Override protected void paintBackground(Graphics g, JMenuItem c, Color color) {
                    menuBackground(g, c);
                }
            });
        }
        boolean heading = Boolean.TRUE.equals(item.getClientProperty("heading"));
        item.setFont(heading ? BOLD : BODY);
        item.setForeground(heading ? WHITE : ORANGE);
        item.setBackground(MapSidebar.SHADE);
        item.setBorder(BorderFactory.createEmptyBorder(2, 5, 2, 6));
    }

    private static void menuBackground(Graphics graphics, JMenuItem item) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setPaint(item.isArmed() || item.isSelected() ? DRAWER : PANEL);
        g.fillRect(0, 0, item.getWidth(), item.getHeight());
        g.dispose();
    }

    private static void menuText(Graphics graphics, JMenuItem item, Rectangle r, String label) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setFont(item.getFont());
            Color color = !item.isEnabled() ? UNAVAILABLE
                : item.isArmed() || item.isSelected() ? Color.YELLOW : item.getForeground();
            text(g, label, r.x, r.y + r.height / 2, color);
        } finally {
            g.dispose();
        }
    }
}

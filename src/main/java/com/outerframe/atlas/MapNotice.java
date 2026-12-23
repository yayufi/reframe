package com.outerframe.atlas;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import static java.lang.Math.*;

/** Art for a location without ordinary map terrain. All sizes are in Swing pixels. */
final class MapNotice {
    private static final BufferedImage HOUSE = artwork("cottage");
    private static final BufferedImage GLOBE = artwork("globe");
    private static final BufferedImage SCROLL = artwork("parchment");
    private static final Color TITLE = new Color(0xffb347), TEXT = new Color(0xffeed3);
    private static final Color HOT = new Color(0xffbf58), BRASS = new Color(0xe5a432);
    private static final Font NAME = GameSkin.BOLD.deriveFont(24f);
    private static final String[] CLICK = {"Click the ", "minimap globe", " to open the native map."};
    private static final String[] KEYS = {"Click the ", "minimap globe", " or press ", "Ctrl+M", " to open the native map."};

    private static BufferedImage artwork(String name) {
        try (InputStream in = MapNotice.class.getResourceAsStream("medallions/" + name + ".png")) {
            return in == null ? null : ImageIO.read(in);
        } catch (IOException ex) {
            // Retain the location and instructions even if a bundled sprite is missing.
            return null;
        }
    }

    static String title(MapContext where) {
        if (where.house) return "Welcome home.";
        return where.name == null || where.name.isBlank() ? "Uncharted area" : where.name;
    }

    static void paint(Graphics2D g, int w, int h, MapContext where) {
        GameSkin.field(g, w, h, false);
        g.setColor(new Color(0x58100b07, true));
        g.fillRect(2, 2, w - 4, h - 4);
        boolean globe = where.nativeAction != null;
        BufferedImage icon = where.house ? HOUSE : globe ? GLOBE : SCROLL;
        int x = w / 2, room = w - 16;
        String title = title(where);
        Font font = h >= 180 && g.getFontMetrics(NAME).stringWidth(title) <= room ? NAME : GameSkin.BOLD;
        if (g.getFontMetrics(font).stringWidth(title) > room) font = GameSkin.BODY;
        String lineTwo = null;
        if (h >= 140 && g.getFontMetrics(font).stringWidth(title) > room) {
            // The narrowest landscape dock leaves 82 pixels beside the controls.
            if (title.startsWith("The ")) title = title.substring(4);
            int split = -1, best = Integer.MAX_VALUE;
            var metrics = g.getFontMetrics(font);
            for (int i = title.indexOf(' '); i > 0; i = title.indexOf(' ', i + 1)) {
                int width = max(metrics.stringWidth(title.substring(0, i)), metrics.stringWidth(title.substring(i + 1)));
                if (width < best) {
                    split = i;
                    best = width;
                }
            }
            if (split > 0 && metrics.stringWidth(title) > room) {
                lineTwo = title.substring(split + 1);
                title = title.substring(0, split);
                if (best > room) font = GameSkin.SMALL;
            }
        }
        String[] tip = where.nativeHotkey ? KEYS : CLICK;
        boolean twoLines = false;
        String caption = where.house ? "Player-owned house" : "No local map available.";
        if (globe && width(g, tip) > room) {
            tip = where.nativeHotkey ? new String[]{"Click the ", "minimap globe", " or press ", "Ctrl+M"}
                : new String[]{"Click the ", "minimap globe"};
            if (width(g, tip) > room) {
                tip = new String[]{"", where.nativeHotkey ? "Globe or Ctrl+M" : "Minimap globe"};
                twoLines = width(g, tip) > room;
            }
        }
        if (!globe && g.getFontMetrics(GameSkin.BODY).stringWidth(caption) > room) {
            twoLines = where.house;
            if (!where.house) caption = "No local map";
        }
        // Preserve the exact 125px ring and the type spacing on a standard 765px dock.
        int diameter = min(125, min(w - 22, h - (twoLines ? 106 : 86) - (lineTwo == null ? 0 : 20)));
        if (diameter < 34) diameter = 0;
        int cy = h / 2 - (diameter == 0 ? 11 : 27);
        if (lineTwo != null && h < 175) cy -= 10;
        if (diameter > 0) {
            int r = diameter / 2, far = min(x - 25, 340);
            if (far > r + 14) {
                for (int s : new int[]{-1, 1}) {
                    int a = x + s * (r + 6), b = x + s * far;
                    g.setColor(new Color(0x18120e));
                    g.drawLine(a, cy, b, cy);
                    g.setColor(new Color(0x796044));
                    g.drawLine(a, cy + 1, b, cy + 1);
                    g.setColor(BRASS);
                    for (int i = -3; i <= 3; i++) g.fillRect(b - 3 + abs(i), cy + i, 7 - 2 * abs(i), 1);
                }
            }
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(icon, x - r, cy - r, diameter, diameter, null);
        }
        int y = diameter == 0 ? cy : cy + diameter / 2 + (h >= 225 ? 28 : 16);
        centered(g, title, font, x, y, room, TITLE);
        if (lineTwo != null) {
            y += 14;
            centered(g, lineTwo, font, x, y, room, TITLE);
        }
        y += h >= 225 ? 26 : 20;
        if (twoLines) {
            String first = where.house ? "Player-owned" : where.nativeHotkey ? "Globe or" : "Minimap";
            String second = where.house ? "house" : where.nativeHotkey ? "Ctrl+M" : "globe";
            centered(g, first, GameSkin.SMALL, x, y - 3, room, globe ? HOT : TEXT);
            centered(g, second, GameSkin.SMALL, x, y + 11, room, globe ? HOT : TEXT);
        } else if (!globe) {
            centered(g, caption, GameSkin.BODY, x, y, room, where.house ? new Color(0xf5dfb4) : TEXT);
        } else {
            int left = x - width(g, tip) / 2;
            for (int i = 0; i < tip.length; i++) {
                boolean gold = i % 2 == 1;
                g.setFont(gold ? GameSkin.BOLD : GameSkin.BODY);
                GameSkin.text(g, tip[i], left, y, gold ? HOT : TEXT);
                left += g.getFontMetrics().stringWidth(tip[i]);
            }
        }
    }

    private static int width(Graphics2D g, String[] text) {
        int n = 0;
        for (int i = 0; i < text.length; i++)
            n += g.getFontMetrics(i % 2 == 1 ? GameSkin.BOLD : GameSkin.BODY).stringWidth(text[i]);
        return n;
    }

    private static void centered(Graphics2D g, String s, Font font, int x, int y, int room, Color color) {
        g.setFont(font);
        var fm = g.getFontMetrics();
        if (fm.stringWidth(s) > room) {
            int end = s.length();
            while (end > 0 && fm.stringWidth(s.substring(0, end) + "...") > room) end--;
            s = s.substring(0, end) + "...";
        }
        GameSkin.text(g, s, x - fm.stringWidth(s) / 2, y, color);
    }
}

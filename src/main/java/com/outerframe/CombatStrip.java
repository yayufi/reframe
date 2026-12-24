package com.outerframe;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import net.runelite.client.ui.FontManager;
import static com.outerframe.TopPanel.bar;
import static com.outerframe.TopPanel.glyph;
import static com.outerframe.TopPanel.text;

/** Pixel art and fixed-width combat cells in the native game frame. */
final class CombatStrip
{
    static final int WIDTH = 516;
    private static final int CELL = WIDTH / 3;
    private static final int GOLD = 0xffd16a, RED = 0xff6b63, WHITE = 0xfffef7;
    private static final Font BOLD = FontManager.getRunescapeBoldFont();
    private static final Font BODY = FontManager.getRunescapeFont();
    private static final Font SMALL = FontManager.getRunescapeSmallFont();
    private static final BufferedImage CROWN = glyph(
        ".......k.......", "......khk......", "k.....kyk.....k", "khk..khyyk..khk",
        "kyhkkhygyykkhyk", "kgyhyggyggyhyok", ".kyyggrrrggygk.", ".khgggrhrggggk.",
        ".kogygggggygok.", "..khooooooook..", "..kyhyyyyyygk..", "..kogggggggok..", "...kkkkkkkkk...");
    private static final BufferedImage SWORDS = glyph(
        "kkk............kkk", "kwkkk........kkkwk", "kwwskk......kkswwk",
        "kswwskk....kkswwsk", "kkswwskk..kkswwskk", ".kkswwskkkkswwskk.",
        "..kkswwskkswwskk..", "...kkswwskkwskk...", ".kkkkkswwskkkkkkk.",
        ".khkkkkswwskkkkhk.", ".kghkkkkswwskkhgk.", ".kkghswkkswwshgkk.",
        "..kkghsskksshgkk..", "..kkoghkkkkhgokk..", ".kkdokghkkhgkodkk.",
        "kkgokkkdkkdkkkogkk", "khgkk.kkkkkk.kkghk", "kkkk..........kkkk");

    private CombatStrip() {}

    static void health(Graphics2D g, TopHealth.Entry boss, TopHealth.Entry target,
        TopHealth.Entry newestKill, TopHealth.Entry olderKill, int inset)
    {
        // Slot identity is stable through death and retargeting, even on a one-hit kill.
        if (boss != null) cell(g, boss, inset, 2 * CELL - inset, true, GOLD);
        else
        {
            cell(g, olderKill, inset, CELL - inset, false, WHITE);
            cell(g, newestKill, CELL, CELL, false, WHITE);
        }
        cell(g, target, 2 * CELL, CELL, false, RED);
    }

    private static void cell(Graphics2D g, TopHealth.Entry unit, int x, int w, boolean boss, int nameColor)
    {
        if (unit == null) return;
        boolean known = unit.max > 0 && unit.hp >= 0;
        boolean dead = unit.percent == 0;
        double fraction = known ? (double) unit.hp / unit.max : unit.percent / 100.0;
        String percent = unit.percent < 0 ? "?" : (unit.estimated && !known ? "~" : "") + unit.percent + "%";
        if (boss && known && !unit.estimated && unit.hp > 0 && unit.hp < unit.max)
        {
            // Preserve precision at boss thresholds without rounding a live boss to zero.
            int tenths = Math.max(1, Math.min(999, (int) Math.round(fraction * 1000)));
            percent = (tenths / 10) + (tenths % 10 == 0 ? "" : "." + (tenths % 10)) + "%";
        }
        String hp = known ? (unit.estimated ? "~" : "") + unit.hp + "/" + unit.max : "";
        if (dead && known) percent = "";
        g.drawImage(boss ? CROWN : SWORDS, x + (boss ? 11 : 10), boss ? 5 : 3, null);

        // Give exact readings priority, switching to the smaller game font before shortening a name.
        int left = x + 31;
        int pctX = x + w - 8 - g.getFontMetrics(BOLD).stringWidth(percent);
        int hpEnd = pctX - (percent.isEmpty() ? 0 : 5);
        Font hpFont = BODY;
        int hpX = hpEnd - g.getFontMetrics(hpFont).stringWidth(hp);
        if (hpX < left + 5 + g.getFontMetrics(BOLD).stringWidth(unit.name))
        {
            hpFont = SMALL;
            hpX = hpEnd - g.getFontMetrics(hpFont).stringWidth(hp);
        }
        if (hpX < left + 16)
        {
            hp = (unit.estimated ? "~" : "") + unit.hp;
            hpX = hpEnd - g.getFontMetrics(hpFont).stringWidth(hp);
        }
        int room = hpX - left - 5;
        Font nameFont = g.getFontMetrics(BOLD).stringWidth(unit.name) <= room ? BOLD : SMALL;
        String name = fit(g.getFontMetrics(nameFont), unit.name, room);
        text(g, nameFont, name, left, 16, nameColor);
        text(g, hpFont, hp, hpX, 16, 0xfff8dc);
        text(g, BOLD, percent, pctX, 16, 0xfffef7);
        if (fraction >= 0) bar(g, x + 10, w - 19, fraction, false);
    }

    private static String fit(FontMetrics font, String name, int room)
    {
        if (font.stringWidth(name) <= room) return name;
        int end = Math.min(name.length(), Math.max(0, room));
        while (end > 0 && font.stringWidth(name.substring(0, end) + "...") > room) end--;
        return end == 0 ? "" : name.substring(0, end) + "...";
    }
}

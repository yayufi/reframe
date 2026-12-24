package com.outerframe;

import com.outerframe.atlas.CombatHeader;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.Experience;
import net.runelite.api.Point;
import net.runelite.api.Skill;
import net.runelite.api.events.StatChanged;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import static net.runelite.client.util.QuantityFormatter.formatNumber;

/** Read-only combat and XP strip. All updates and painting run on the client thread. */
final class TopPanel
{
    private static final int WIDTH = PanelLayout.W, SPLIT = CombatStrip.WIDTH, SLOTS = 3, RIM = 3;
    private static final int LEVEL_99_XP = Experience.getXpForLevel(Experience.MAX_REAL_LEVEL);
    private static final List<Skill> SHARED_MELEE = List.of(Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE);
    private static final Font BOLD = FontManager.getRunescapeBoldFont();
    private static final Font BODY = FontManager.getRunescapeFont();
    private static final Font SMALL = FontManager.getRunescapeSmallFont();
    private static final int XP_CONTROLS = 44; // Space for the selector and clear controls.
    static final int CLEAR_WIDTH = 20;
    static final int DEFAULT_XP_TIMEOUT = 12;
    private final Client client;
    private final SkillIconManager icons;
    private final TooltipManager tooltips;
    private final EnumMap<Skill, Integer> xp = new EnumMap<>(Skill.class);
    private final EnumSet<Skill> gains = EnumSet.noneOf(Skill.class);
    private final List<Skill> visible = new ArrayList<>(SLOTS);
    private final String[] details = new String[SLOTS];
    private final long[] lastGain = new long[Skill.values().length];
    private long xpTimeoutTicks;
    private long tick;
    private int selected = XpPicker.DEFAULT;
    private TopHealth.Entry newestKill, olderKill;
    private boolean pressed, menuVisible;
    private BufferedImage strip = new BufferedImage(WIDTH, PanelLayout.CLEAR_TOP, BufferedImage.TYPE_INT_ARGB_PRE);
    private boolean transparent = true;
    private int leftInset, rightInset;
    private TopHealth.Entry lastBoss, lastTarget;
    private boolean dirty = true;
    private boolean virtualLevels;

    TopPanel(Client client, SkillIconManager icons, TooltipManager tooltipManager)
    {
        this.client = client;
        this.icons = icons;
        tooltips = tooltipManager;
        setXpTimeout(DEFAULT_XP_TIMEOUT);
    }

    void setVirtualLevels(boolean show)
    {
        if (virtualLevels == show) return;
        virtualLevels = show;
        dirty = true;
    }

    void setXpTimeout(int seconds)
    {
        if (seconds < 0) seconds = DEFAULT_XP_TIMEOUT;
        // Round up to the first game tick at or after the requested duration.
        long ticks = (seconds * 1000L + Constants.GAME_TICK_LENGTH - 1) / Constants.GAME_TICK_LENGTH;
        if (xpTimeoutTicks == ticks) return;
        xpTimeoutTicks = ticks;
        expireRecentSkills();
    }

    private void expireRecentSkills()
    {
        // Recalculate from each original gain, including while a choice is pinned.
        // Only the recent list expires. A pinned skill or Total XP stays selected.
        if (xpTimeoutTicks == 0 || visible.isEmpty()) return;
        if (visible.removeIf(skill -> tick - lastGain[skill.ordinal()] >= xpTimeoutTicks)) dirty = true;
    }

    void setStyle(boolean clear, boolean left, boolean right)
    {
        // The first cell already has a ten-pixel margin. Keep four pixels clear of the iron.
        int start = clear || left ? 0 : CombatHeader.INSET - 6;
        int end = clear || right ? 0 : CombatHeader.INSET;
        if (transparent == clear && leftInset == start && rightInset == end) return;
        if (transparent != clear)
        {
            strip = new BufferedImage(WIDTH, clear ? PanelLayout.CLEAR_TOP : PanelLayout.FRAMED_TOP,
                BufferedImage.TYPE_INT_ARGB_PRE);
        }
        transparent = clear;
        leftInset = start;
        rightInset = end;
        dirty = true;
    }

    void clear()
    {
        xp.clear();
        clearXp();
        lastBoss = lastTarget = newestKill = olderKill = null;
        pressed = menuVisible = false;
    }

    // A display reset never drops the baseline or touches the combat timers.
    void clearXp()
    {
        selected = XpPicker.DEFAULT;
        gains.clear();
        visible.clear();
        dirty = true;
    }

    boolean hasXp()
    {
        return selected != XpPicker.DEFAULT || !visible.isEmpty();
    }

    int selected()
    {
        return selected;
    }

    void track(int choice)
    {
        selected = choice;
        dirty = true;
    }

    // Wait for the login stat dump before taking the first snapshot.
    void baseline()
    {
        if (!xp.isEmpty()) return;
        dirty = true;
        for (Skill skill : Skill.values())
        {
            xp.put(skill, client.getSkillExperience(skill));
        }
    }

    void onStatChanged(StatChanged event)
    {
        Skill skill = event.getSkill();
        int next = event.getXp();
        if (xp.isEmpty() || skill == null || next < 0) return;
        int previous = xp.put(skill, next);
        if (previous >= 0 && next > previous) gains.add(skill);
        if (next < previous)
        {
            gains.remove(skill);
            dirty = true;
        }
    }

    void onGameTick()
    {
        tick++;
        expireRecentSkills();
        if (gains.isEmpty()) return;
        dirty = true;
        // Newest tick first. Break simultaneous gains deterministically so
        // shared combat XP does not depend on StatChanged event order.
        List<Skill> latest = new ArrayList<>(gains);
        Comparator<Skill> unfinishedFirst = Comparator.comparing(s -> xp.get(s) >= LEVEL_99_XP);
        Comparator<Skill> skillOrder = Comparator.comparingInt((Skill s) ->
            SHARED_MELEE.contains(s) ? SHARED_MELEE.indexOf(s) : SHARED_MELEE.size()).thenComparingInt(Skill::ordinal);
        // Retaining an existing skill breaks a tie for admission, never its
        // display order. Repeating the same shared drop keeps the same layout.
        if (latest.size() > SLOTS)
        {
            latest.sort(unfinishedFirst.thenComparing(s -> !visible.contains(s)).thenComparing(skillOrder));
            latest.subList(SLOTS, latest.size()).clear();
        }
        latest.sort(unfinishedFirst.thenComparing(skillOrder));
        visible.removeAll(gains);
        visible.addAll(0, latest);
        if (visible.size() > SLOTS) visible.subList(SLOTS, visible.size()).clear();
        for (Skill skill : latest) lastGain[skill.ordinal()] = tick;
        gains.clear();
    }

    void setCombat(TopHealth health)
    {
        TopHealth.Entry newest = health.previous(0), older = health.previous(1);
        if (newestKill != newest || olderKill != older) dirty = true;
        newestKill = newest;
        olderKill = older;
    }

    void setInteraction(boolean down, boolean menu)
    {
        if (pressed != down || menuVisible != menu) dirty = true;
        pressed = down;
        menuVisible = menu;
    }

    Rectangle xpBounds(Rectangle top)
    {
        int start = top.width * SPLIT / WIDTH;
        return new Rectangle(top.x + start, top.y, top.width - start - rightInset, top.height);
    }

    private int count()
    {
        return selected == XpPicker.DEFAULT ? visible.size() : 1;
    }

    void draw(Graphics2D g, Rectangle bounds, TopHealth.Entry boss, TopHealth.Entry target)
    {
        if (bounds == null || bounds.isEmpty()) return;
        if (dirty || !same(boss, lastBoss) || !same(target, lastTarget))
        {
            repaint(boss, target);
            lastBoss = boss;
            lastTarget = target;
            dirty = false;
        }
        g.drawImage(strip, bounds.x, bounds.y, bounds.width, bounds.height, null);
        if (!hasXp() || menuVisible || client.isMenuOpen()) return;
        Point mouse = client.getMouseCanvasPosition();
        if (mouse == null || !bounds.contains(mouse.getX(), mouse.getY())) return;
        int x = (mouse.getX() - bounds.x) * WIDTH / bounds.width;
        if (x < SPLIT || x >= WIDTH - rightInset) return;
        boolean clear = x >= WIDTH - rightInset - CLEAR_WIDTH;
        int px = bounds.x + bounds.width - rightInset - 15;
        int py = bounds.y + (bounds.height - 10) / 2;
        int ink = clear ? 0xffdb86 : 0xbb9a6b;
        for (int i = 0; i < 9; i++)
        {
            box(g, px + i, py + i, 2, 2, ink);
            box(g, px + 8 - i, py + i, 2, 2, ink);
        }
        if (clear)
        {
            tooltips.add(new Tooltip("Clear XP display"));
            return;
        }
        for (int i = 0; i < count(); i++)
        {
            if (x >= edge(i) && (i == count() - 1 || x < edge(i + 1)) && details[i] != null)
                tooltips.add(new Tooltip(details[i]));
        }
    }

    private static boolean same(TopHealth.Entry a, TopHealth.Entry b)
    {
        return a == b || a != null && b != null && a.hp == b.hp && a.max == b.max
            && a.percent == b.percent && a.estimated == b.estimated && a.name.equals(b.name);
    }

    private int edge(int slot)
    {
        return SPLIT + Math.round((WIDTH - rightInset - XP_CONTROLS - SPLIT) * slot / (float) count());
    }

    private void repaint(TopHealth.Entry boss, TopHealth.Entry target)
    {
        Graphics2D g = strip.createGraphics();
        try
        {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
            // MarginOverlay owns the full stone header. Cache only the readout above the game.
            g.setComposite(AlphaComposite.Clear);
            g.fillRect(0, 0, WIDTH, strip.getHeight());
            g.setComposite(AlphaComposite.SrcOver);
            if (!transparent)
            {
                g.clipRect(0, 0, WIDTH, strip.getHeight() - 1);
                g.translate(0, -1);
            }
            CombatStrip.health(g, boss, target, newestKill, olderKill, leftInset);
            boolean idle = boss == null && target == null && newestKill == null && olderKill == null;
            int drop = pressed ? 1 : 0;
            int shift = rightInset / 2;
            selector(g, hasXp() ? 730 - rightInset : 654 - shift, 17 + drop, menuVisible);
            if (!hasXp())
            {
                // Only the chart and arrow press down. The rules stay in place.
                Color light = new Color(0xb58b4c), dim = new Color(0x00b58b4c, true);
                g.setPaint(new GradientPaint(526, 0, dim, 611 - shift, 0, light));
                g.fillRect(526, 17, 85 - shift, 1);
                g.setPaint(new GradientPaint(754 - rightInset, 0, dim, 669 - shift, 0, light));
                g.fillRect(669 - shift, 17, 85 - shift, 1);
                g.drawImage(XpPicker.CHART, 619 - shift, 6 + drop, null);
            }
            else if (selected == XpPicker.TOTAL)
            {
                String total = formatNumber(client.getOverallExperience());
                g.drawImage(XpPicker.CHART, SPLIT + 10, 7 + drop, null);
                int start = SPLIT + 39, end = edge(1) - 10;
                Font font = fit(g, "Total XP", total, end - start);
                text(g, font, "Total XP", start, 22 + drop, 0xffcf66);
                text(g, font, total, end - g.getFontMetrics(font).stringWidth(total), 22 + drop, 0xfff8dc);
                details[0] = "<col=ffcf66>Total XP</col><br>" + total + " XP";
            }
            else
            {
                for (int i = 0; i < count(); i++)
                {
                    Skill skill = selected != XpPicker.DEFAULT ? XpPicker.skill(selected) : visible.get(i);
                    skill(g, i, skill, idle && i == 0);
                }
            }
        }
        finally
        {
            g.dispose();
        }
    }

    // A large XP total or a long skill name needs the smaller game font beside an end plate.
    private static Font fit(Graphics2D g, String left, String right, int width)
    {
        for (Font font : new Font[]{BOLD, BODY})
        {
            if (g.getFontMetrics(font).stringWidth(left) + 5 + g.getFontMetrics(font).stringWidth(right) <= width)
                return font;
        }
        return SMALL;
    }

    private static void selector(Graphics2D g, int x, int y, boolean open)
    {
        for (int i = 0; i < 5; i++)
        {
            int row = y + (open ? 2 - i : i - 2);
            box(g, x - 5 + i, row + 1, 11 - 2 * i, 1, 0x1a1208);
        }
        for (int i = 0; i < 5; i++)
        {
            int row = y + (open ? 2 - i : i - 2);
            box(g, x - 4 + i, row, 9 - 2 * i, 1, open ? 0xfff49b : i == 0 ? 0xffe5a4 : 0xe2ab4c);
        }
    }

    private void skill(Graphics2D g, int i, Skill skill, boolean focus)
    {
        // A restored pin can be painted before the first game tick after login.
        int value = Math.max(0, xp.isEmpty() ? client.getSkillExperience(skill) : xp.get(skill));
        boolean capped = !virtualLevels && value >= LEVEL_99_XP;
        int level = capped ? Experience.MAX_REAL_LEVEL : Experience.getLevelForXp(value);
        int start = Experience.getXpForLevel(level);
        boolean finalLevel = level == Experience.MAX_VIRT_LEVEL;
        int goal = finalLevel ? Experience.MAX_SKILL_XP : Experience.getXpForLevel(level + 1);
        double progress = capped ? 1.0 : (double) (value - start) / (goal - start);
        int x = edge(i), w = edge(i + 1) - x;
        BufferedImage icon = icons.getSkillImage(skill, true);
        boolean single = count() == 1;
        int center = x + w / 2;
        if (icon != null)
        {
            int y = 11 - icon.getHeight() / 2;
            if (!transparent) y = Math.max(y, RIM + 1);
            g.drawImage(icon, single ? x + 10 : center - 21, y, null);
        }
        String number = Integer.toString(level);
        if (single)
        {
            String name = focus ? "Level" : skill.getName();
            String percent = (int) (100 * progress) + "%";
            Font font = fit(g, name + number, percent, w - 52);
            text(g, font, name, x + 35, 16, 0xfff8dc);
            text(g, font, number, x + 42 + g.getFontMetrics(font).stringWidth(name), 16, 0xffcf66);
            text(g, font, percent, x + w - 10 - g.getFontMetrics(font).stringWidth(percent), 16, 0xfff8dc);
        }
        else text(g, BOLD, number, center + 11 - g.getFontMetrics(BOLD).stringWidth(number) / 2, 16, 0xfff8dc);
        int inset = single ? 10 : 6;
        bar(g, x + inset, w - 2 * inset, progress, true);
        details[i] = "<col=ffcf66>" + skill.getName() + " " + level + "</col><br>" + formatNumber(value)
            + " XP";
        String summary = formatNumber(value) + " XP";
        if (value >= Experience.MAX_SKILL_XP) details[i] += "<br>Maximum XP";
        else if (!capped)
        {
            String next = finalLevel ? "200M" : "level " + (level + 1);
            summary = formatNumber(goal - value) + " XP to " + next;
            details[i] += "<br>" + summary;
        }
        if (focus)
        {
            int end = SPLIT - 4;
            text(g, BOLD, skill.getName(), end - g.getFontMetrics(BOLD).stringWidth(skill.getName()), 15, 0xffd16a);
            text(g, BODY, summary, end - g.getFontMetrics(BODY).stringWidth(summary), 29, 0xfff8dc);
        }
    }

    static void bar(Graphics2D g, int x, int w, double progress, boolean skill)
    {
        int y = skill ? 22 : 21, h = skill ? 5 : 7;
        int n = progress <= 0 ? 0 : progress >= 1 ? w : Math.max(1, Math.min(w - 1, (int) Math.round(w * progress)));
        box(g, x - 1, y - 1, w + 2, h + 2, 0x120f0c);
        box(g, x, y + h + 1, w, 1, 0x655542);
        box(g, x, y, w, h, skill ? 0x19150f : 0x691c18);
        box(g, x, y, w, 1, skill ? 0x120e0a : 0x431313);
        if (n == 0) return;
        box(g, x, y, n, h, skill ? 0xbd842d : 0x259334);
        box(g, x, y, n, 1, skill ? 0xf7ce65 : 0x68c74c);
        box(g, x, y + 1, n, h / 2 - 1, skill ? 0xe1ac41 : 0x3caa38);
        box(g, x, y + h - 1, n, 1, skill ? 0x8b5618 : 0x176722);
        box(g, x + n - 1, y, 1, h, skill ? 0xf5c361 : 0x80cd58);
    }

    static void text(Graphics2D g, Font font, String value, int x, int y, int rgb)
    {
        g.setFont(font);
        g.setColor(new Color(0x100c08));
        g.drawString(value, x + 1, y + 1);
        g.setColor(new Color(rgb));
        g.drawString(value, x, y);
    }

    static void box(Graphics2D g, int x, int y, int w, int h, int rgb)
    {
        g.setColor(new Color(rgb));
        g.fillRect(x, y, w, h);
    }

    static BufferedImage glyph(String... rows)
    {
        int[] colors = {0x100d09, 0xffeaa3, 0xffcf4f, 0xdd941d, 0x9f5715, 0xf64b30, 0xfdf5dc, 0xd5cbb3, 0x887d6a};
        BufferedImage icon = new BufferedImage(rows[0].length(), rows.length, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < rows.length; y++)
        {
            for (int x = 0; x < rows[y].length(); x++)
            {
                int index = "khygorwsd".indexOf(rows[y].charAt(x));
                if (index >= 0) icon.setRGB(x, y, 0xff000000 | colors[index]);
            }
        }
        return icon;
    }
}

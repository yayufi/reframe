package com.outerframe;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Comparator;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.ImageUtil;

/** Canvas-space menu shared by the XP strip's renderer and mouse listener. */
final class XpPicker
{
    // Skill.OVERALL is a deprecated null alias. Give the two modes distinct entries.
    static final int DEFAULT = 0, TOTAL = 1, FIRST_SKILL = 2;
    // Overall is not a Skill enum value, so SkillIconManager cannot look it up by ordinal.
    static final BufferedImage CHART = ImageUtil.loadImageResource(SkillIconManager.class, "/skill_icons/overall.png");
    private static final BufferedImage SMALL_CHART = ImageUtil.loadImageResource(SkillIconManager.class, "/skill_icons_small/overall.png");
    private static final Skill[] SKILLS = Arrays.stream(Skill.values())
        .sorted(Comparator.comparing(Skill::getName))
        .toArray(Skill[]::new);
    private static final int PAD = 3, GAP = 2, CELL = 120, LINE = 22;
    private static final Color INK = new Color(0x201b16);
    private static final Color BRONZE = new Color(0x897b64);
    private static final Color PANEL = new Color(0x493e33);
    private static final Color HOVER = new Color(0x30281f);
    private static final Color GOLD = new Color(0xff981f);
    private static final Font FONT = FontManager.getRunescapeFont();

    private final Rectangle area;
    private final Rectangle[] cells = new Rectangle[SKILLS.length + 2];

    XpPicker(Rectangle xpBounds, int canvasWidth, int canvasHeight)
    {
        int below = xpBounds.y + xpBounds.height;
        int down = canvasHeight - below;
        int room = Math.max(down, xpBounds.y) - 2 * PAD - GAP;
        // Normally two alphabetical columns stay directly over the minimap.
        // Use more columns when the strip sits near the middle of the window.
        int availableRows = Math.max(1, room / LINE - 2);
        int columns = Math.min(Math.max(1, (canvasWidth - 2 * PAD) / CELL),
            Math.max(2, ceil(SKILLS.length, availableRows)));
        int rows = ceil(SKILLS.length, columns);
        int line = Math.min(LINE, Math.max(0, room / (rows + 2)));
        int width = Math.min(canvasWidth, Math.max(columns * CELL + 2 * PAD, xpBounds.width));
        int height = (rows + 2) * line + 2 * PAD + GAP;
        if (line == 0 || width <= 2 * PAD)
        {
            area = new Rectangle();
            return;
        }
        int x = Math.max(0, Math.min(canvasWidth - width, xpBounds.x + xpBounds.width - width));
        int y = height <= down ? below : xpBounds.y - height;
        area = new Rectangle(x, y, width, height);
        int inner = width - 2 * PAD;
        cells[0] = new Rectangle(x + PAD, y + PAD, inner, line);
        cells[1] = new Rectangle(x + PAD, y + PAD + line, inner, line);
        for (int i = 0; i < SKILLS.length; i++)
        {
            int column = i / rows;
            int left = column * inner / columns;
            int right = (column + 1) * inner / columns;
            cells[i + 2] = new Rectangle(x + PAD + left, y + PAD + GAP + (2 + i % rows) * line,
                right - left, line);
        }
    }

    private static int ceil(int n, int divisor)
    {
        return (n + divisor - 1) / divisor;
    }

    Rectangle bounds()
    {
        return new Rectangle(area);
    }

    int hit(int x, int y)
    {
        if (!area.contains(x, y)) return -1;
        for (int i = 0; i < cells.length; i++)
        {
            if (cells[i].contains(x, y)) return i;
        }
        return -1;
    }

    static Skill skill(int index)
    {
        return index < FIRST_SKILL ? null : SKILLS[index - FIRST_SKILL];
    }

    // Store the skill name so a new skill cannot change the saved selection.
    static String key(int index)
    {
        if (index == DEFAULT) return null;
        return index == TOTAL ? "TOTAL" : skill(index).name();
    }

    static int restore(String key)
    {
        if ("TOTAL".equals(key)) return TOTAL;
        for (int i = 0; i < SKILLS.length; i++)
        {
            if (SKILLS[i].name().equals(key)) return FIRST_SKILL + i;
        }
        return DEFAULT;
    }

    void draw(Graphics2D graphics, SkillIconManager icons, int selected, int mouseX, int mouseY)
    {
        if (area.isEmpty()) return;
        Graphics2D g = (Graphics2D) graphics.create();
        try
        {
            g.clip(area);
            g.setFont(FONT);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            g.setColor(PANEL);
            g.fill(area);
            g.setColor(INK);
            g.drawRect(area.x, area.y, area.width - 1, area.height - 1);
            g.drawLine(area.x + PAD, cells[2].y - 2, area.x + area.width - PAD - 1, cells[2].y - 2);
            g.setColor(BRONZE);
            g.drawRect(area.x + 1, area.y + 1, area.width - 3, area.height - 3);
            g.drawLine(area.x + PAD, cells[2].y - 1, area.x + area.width - PAD - 1, cells[2].y - 1);
            int hover = hit(mouseX, mouseY);
            for (int i = 0; i < cells.length; i++)
            {
                Rectangle cell = cells[i];
                int x = cell.x + 5, y = cell.y + cell.height / 2;
                Skill skill = skill(i);
                if (i == hover)
                {
                    g.setColor(HOVER);
                    g.fill(cell);
                }
                if (i != DEFAULT)
                {
                    BufferedImage icon = i == TOTAL ? SMALL_CHART : icons.getSkillImage(skill, true);
                    if (icon != null) g.drawImage(icon, x + 9 - icon.getWidth() / 2, y - icon.getHeight() / 2, null);
                    x += 23;
                }
                String label = i == 0 ? "Default" : i == 1 ? "Total XP" : skill.getName();
                g.setColor(Color.BLACK);
                g.drawString(label, x + 1, y + 6);
                g.setColor(i == hover ? Color.YELLOW : GOLD);
                g.drawString(label, x, y + 5);
                if (i == selected)
                {
                    int tick = cell.x + cell.width - 13;
                    g.setColor(new Color(0xffcf5d));
                    for (int j = 0; j < 2; j++)
                    {
                        g.drawLine(tick, y + j, tick + 3, y + j + 3);
                        g.drawLine(tick + 3, y + j + 3, tick + 9, y + j - 4);
                    }
                }
            }
        }
        finally
        {
            g.dispose();
        }
    }
}

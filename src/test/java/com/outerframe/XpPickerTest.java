package com.outerframe;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.EnumSet;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import org.junit.Test;
import static org.junit.Assert.*;

public class XpPickerTest
{
    @Test
    public void firstRowsSpanTheMenuThenEverySkillAppearsOnceAlphabetically()
    {
        XpPicker picker = new XpPicker(new Rectangle(516, 0, 249, 36), 765, 539);
        Rectangle menu = picker.bounds();
        assertEquals(516, menu.x);
        assertEquals(36, menu.y);
        assertEquals(249, menu.width);
        assertEquals(0, picker.hit(522, 49));
        assertEquals(0, picker.hit(758, 49));
        assertEquals(1, picker.hit(522, 71));
        assertEquals(1, picker.hit(758, 71));
        assertNull(XpPicker.skill(0));
        assertNull(XpPicker.skill(XpPicker.TOTAL));
        EnumSet<Skill> remaining = EnumSet.allOf(Skill.class);
        String last = "";
        for (int index = 2; index < Skill.values().length + 2; index++)
        {
            Skill skill = XpPicker.skill(index);
            assertTrue(remaining.remove(skill));
            assertTrue(last.compareTo(skill.getName()) < 0);
            last = skill.getName();
        }
        assertTrue(remaining.isEmpty());
    }

    @Test
    public void staysInsideCanvasAndPreservesAllHitsWhenMovedFlippedOrWidened()
    {
        for (int top : new int[]{0, 235, 254, 490, 503})
        {
            Rectangle xp = new Rectangle(516, top, 249, 36);
            XpPicker picker = new XpPicker(xp, 765, 539);
            Rectangle menu = picker.bounds();
            assertTrue(new Rectangle(765, 539).contains(menu));
            assertFalse(menu.intersects(xp));
            assertEquals(765, menu.x + menu.width);
            assertEquals(-1, picker.hit(menu.x, menu.y));
            assertEquals(-1, picker.hit(menu.x + 4, menu.y + menu.height));
            assertEquals(-1, picker.hit(menu.x + 4, menu.y + 3 + 44));
            boolean[] found = new boolean[Skill.values().length + 2];
            for (int y = menu.y; y < menu.y + menu.height; y += 4)
            {
                for (int x = menu.x; x < menu.x + menu.width; x += 10)
                {
                    int index = picker.hit(x, y);
                    if (index >= 0) found[index] = true;
                }
            }
            for (int i = 0; i < found.length; i++) assertTrue("Missing index " + i, found[i]);
        }
    }

    @Test
    public void hoverAndSelectionPaintInsideMenuOnly()
    {
        XpPicker picker = new XpPicker(new Rectangle(516, 0, 249, 36), 765, 539);
        BufferedImage image = new BufferedImage(765, 539, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try
        {
            SkillIconManager icons = new SkillIconManager();
            picker.draw(graphics, icons, XpPicker.DEFAULT, -1, -1);
            BufferedImage chart = net.runelite.client.util.ImageUtil.loadImageResource(
                SkillIconManager.class, "/skill_icons_small/overall.png");
            int opaque = 0;
            for (int y = 0; y < chart.getHeight(); y++)
                for (int x = 0; x < chart.getWidth(); x++)
                    if (chart.getRGB(x, y) >>> 24 == 255)
                    {
                        assertEquals(chart.getRGB(x, y), image.getRGB(526 + x, 65 + y));
                        opaque++;
                    }
            assertTrue(opaque > 0);
            int original = image.getRGB(650, 71);
            picker.draw(graphics, icons, XpPicker.TOTAL, 650, 71);
            assertNotEquals(original, image.getRGB(650, 71));
            assertEquals(0, image.getRGB(515, 71));
            assertEquals(0, image.getRGB(650, 35));
            assertEquals(0, image.getRGB(650, 36 + picker.bounds().height));
        }
        finally
        {
            graphics.dispose();
        }
    }
}

package com.outerframe;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.Test;
import static org.junit.Assert.*;

public class CombatStripTest
{
    private static BufferedImage draw(TopHealth.Entry boss, TopHealth.Entry target,
        TopHealth.Entry newestKill, TopHealth.Entry olderKill)
    {
        BufferedImage image = new BufferedImage(765, 36, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try
        {
            CombatStrip.health(g, boss, target, newestKill, olderKill, 0);
        }
        finally
        {
            g.dispose();
        }
        return image;
    }

    private static void assertName(BufferedImage image, int left, int color)
    {
        // No arrow in the margin and no gradient behind the text.
        assertEquals(0, image.getRGB(left + 3, 10));
        assertEquals(0, image.getRGB(left + 40, 3));
        for (int x = left + 31; x < left + 60; x++)
        {
            for (int y = 5; y < 17; y++)
            {
                if (image.getRGB(x, y) == color) return;
            }
        }
        fail("Missing expected name color in slot at " + left);
    }

    @Test
    public void latestNameStaysRedAtZeroAndPreviousKillsUseWhite()
    {
        TopHealth.Entry dead = new TopHealth.Entry("Goblin", 0, 5, 0, false);
        TopHealth.Entry live = new TopHealth.Entry("Goblin", 3, 5, 60, false);
        for (TopHealth.Entry target : new TopHealth.Entry[]{live, dead})
        {
            BufferedImage image = draw(null, target, dead, dead);
            assertName(image, 0, 0xfffffef7);
            assertName(image, 172, 0xfffffef7);
            assertName(image, 344, 0xffff6b63);
            for (int x : new int[]{0, 172, 344}) assertEquals(0xfffdf5dc, image.getRGB(x + 11, 4));
        }
    }

    @Test
    public void bossKeepsItsCrownGoldNameAndFixedWidthEvenWithADeadAdd()
    {
        TopHealth.Entry add = new TopHealth.Entry("Healer", 0, 60, 0, false);
        for (int hp : new int[]{250, 0})
        {
            TopHealth.Entry boss = new TopHealth.Entry("Brutus", hp, 250, hp == 0 ? 0 : 100, false);
            BufferedImage solo = draw(boss, null, null, null);
            assertName(solo, 0, 0xffffd16a);
            assertEquals(0xffffcf4f, solo.getRGB(18, 7));
            assertEquals(hp == 0 ? 0xff691c18 : 0xff259334, solo.getRGB(330, 25));
            assertArrayEquals(new int[172 * 36], solo.getRGB(344, 0, 172, 36, null, 0, 172));
            BufferedImage both = draw(boss, add, null, null);
            assertArrayEquals(solo.getRGB(0, 0, 344, 36, null, 0, 344),
                both.getRGB(0, 0, 344, 36, null, 0, 344));
            assertName(both, 344, 0xffff6b63);
            assertEquals(0xff691c18, both.getRGB(357, 25));
        }
    }

    @Test
    public void estimatedBossHealthUsesOnlyWholePercentages()
    {
        TopHealth.Entry estimated = new TopHealth.Entry("Brutus", 118, 250, 47, true);
        TopHealth.Entry rounded = new TopHealth.Entry("Brutus", 47, 100, 47, false);
        TopHealth.Entry exact = new TopHealth.Entry("Brutus", 118, 250, 47, false);
        int[] estimate = draw(estimated, null, null, null).getRGB(306, 4, 30, 14, null, 0, 30);
        assertArrayEquals(draw(rounded, null, null, null).getRGB(306, 4, 30, 14, null, 0, 30), estimate);
        assertFalse(java.util.Arrays.equals(draw(exact, null, null, null).getRGB(306, 4, 30, 14, null, 0, 30), estimate));
    }

    @Test
    public void longNamesAndUnknownHealthStayInsideTheRightThird()
    {
        for (TopHealth.Entry entry : new TopHealth.Entry[]{
            new TopHealth.Entry("Long name ".repeat(20), 9999, 12000, 83, true),
            new TopHealth.Entry("Unknown ", -1, -1, 100, true)})
        {
            BufferedImage image = draw(null, entry, null, null);
            for (int y = 0; y < image.getHeight(); y++)
            {
                for (int x = 0; x < image.getWidth(); x++)
                {
                    if (x < 344 || x >= 516) assertEquals(0, image.getRGB(x, y));
                }
            }
        }
    }

    @Test
    public void idleHealthAreaIsEmpty()
    {
        BufferedImage image = draw(null, null, null, null);
        assertArrayEquals(new int[516 * 36], image.getRGB(0, 0, 516, 36, null, 0, 516));
    }
}

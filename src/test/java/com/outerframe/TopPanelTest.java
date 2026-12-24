package com.outerframe;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.Point;
import net.runelite.api.Skill;
import net.runelite.api.events.StatChanged;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class TopPanelTest
{
    private final Client client = mock(Client.class);
    private final TooltipManager tips = new TooltipManager();
    private final TopPanel panel = new TopPanel(client, new SkillIconManager(), tips);
    private final BufferedImage canvas = new BufferedImage(810, 80, BufferedImage.TYPE_INT_ARGB);
    private final Rectangle bounds = new Rectangle(20, 10, 765, 36);

    private void paint(TopHealth.Entry boss, TopHealth.Entry target)
    {
        tips.clear();
        Graphics2D g = canvas.createGraphics();
        try
        {
            g.setBackground(new java.awt.Color(0, true));
            g.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
            panel.draw(g, bounds, boss, target);
        }
        finally
        {
            g.dispose();
        }
    }

    private String hover(int x)
    {
        when(client.getMouseCanvasPosition()).thenReturn(new Point(bounds.x + x, bounds.y + 15));
        paint(null, null);
        assertTrue(tips.getTooltips().size() <= 1);
        return tips.getTooltips().isEmpty() ? "" : tips.getTooltips().get(0).getText();
    }

    private void gain(int xp, Skill... skills)
    {
        for (Skill skill : skills) panel.onStatChanged(new StatChanged(skill, xp, 1, 1));
        panel.onGameTick();
    }

    private void ticks(int count)
    {
        for (int i = 0; i < count; i++) panel.onGameTick();
    }

    @Test
    public void skipsLoginDumpAndBoostChangesAndClearsBetweenCharacters()
    {
        when(client.getSkillExperience(Skill.ATTACK)).thenReturn(12_345);
        gain(12_345, Skill.ATTACK);
        panel.baseline();
        gain(12_345, Skill.ATTACK, Skill.OVERALL);
        assertEquals("", hover(600));
        gain(12_347, Skill.ATTACK);
        assertTrue(hover(600).contains("12,347 XP"));
        panel.baseline();
        verify(client, times(1)).getSkillExperience(Skill.ATTACK);
        verify(client, never()).getSkillExperience(Skill.OVERALL);
        panel.clear();
        gain(50_000, Skill.STRENGTH);
        assertEquals("", hover(600));
    }

    @Test
    public void sharedMeleeIsStableEvenWithSixGainsInReverseOrder()
    {
        panel.baseline();
        gain(700, Skill.PRAYER, Skill.SLAYER, Skill.HITPOINTS, Skill.DEFENCE, Skill.STRENGTH, Skill.ATTACK);
        assertTrue(hover(516).contains("Attack"));
        assertTrue(hover(599).contains("Strength"));
        assertTrue(hover(682).contains("Defence"));
        gain(701, Skill.STRENGTH);
        assertTrue(hover(516).contains("Strength"));
        gain(702, Skill.ATTACK, Skill.STRENGTH, Skill.HITPOINTS, Skill.SLAYER);
        assertTrue(hover(516).contains("Attack"));
        assertTrue(hover(599).contains("Strength"));
        assertTrue(hover(682).contains("Hitpoints"));
        gain(703, Skill.HITPOINTS, Skill.SLAYER, Skill.STRENGTH, Skill.ATTACK);
        assertTrue(hover(682).contains("Hitpoints"));
        assertTrue(hover(682).contains("703 XP"));
    }

    @Test
    public void tooltipUsesThePaintedCellsAndExactLevelThresholds()
    {
        panel.baseline();
        gain(Experience.getXpForLevel(42) - 1, Skill.FISHING);
        assertTrue(hover(516).contains("1 XP to level 42"));
        assertTrue(hover(744).contains("Fishing 41"));
        assertEquals("Clear XP display", hover(764));
        assertEquals("", hover(515));
        assertEquals("", hover(765));
        gain(Experience.getXpForLevel(42), Skill.FISHING);
        gain(150, Skill.COOKING);
        assertTrue(hover(618).contains("Cooking"));
        assertTrue(hover(619).contains("Fishing 42"));
        when(client.isMenuOpen()).thenReturn(true);
        assertEquals("", hover(641));
    }

    @Test public void defaultXpMovesNewestLeftAndExpiresEachSkillAfterItsOwnTwentyTicks()
    {
        panel.baseline();
        gain(100, Skill.FISHING);       // Tick 0
        gain(200, Skill.COOKING);       // Tick 1
        gain(300, Skill.FIREMAKING);    // Tick 2
        assertTrue(hover(516).contains("Firemaking"));
        assertTrue(hover(599).contains("Cooking"));
        assertTrue(hover(682).contains("Fishing"));
        gain(400, Skill.FISHING);       // Tick 3, refresh only Fishing.
        assertTrue(hover(516).contains("Fishing"));
        assertTrue(hover(599).contains("Firemaking"));
        assertTrue(hover(682).contains("Cooking"));
        for (int i = 0; i < 17; i++) panel.onGameTick();
        assertTrue(hover(682).contains("Cooking"));
        panel.onGameTick();             // Tick 21
        assertTrue(hover(516).contains("Fishing"));
        assertTrue(hover(682).contains("Firemaking"));
        panel.onGameTick();             // Tick 22
        assertTrue(hover(682).contains("Fishing"));
        panel.onGameTick();             // Tick 23
        assertFalse(panel.hasXp());
        assertEquals("", hover(682));
    }

    @Test public void customTimeoutRoundsUpAndRepeatingASkillOnlyRefreshesItsOwnTimer()
    {
        panel.baseline();
        panel.setXpTimeout(2); // Four ticks. Three ticks would be only 1.8 seconds.
        gain(100, Skill.FISHING);
        gain(100, Skill.COOKING);
        ticks(2);
        assertTrue(hover(682).contains("Fishing"));
        gain(200, Skill.COOKING);
        assertTrue(hover(682).contains("Cooking"));
        ticks(3);
        assertTrue(hover(516).contains("200 XP"));
        panel.onGameTick();
        assertFalse(panel.hasXp());
        assertEquals("", hover(516));
    }

    @Test public void zeroTimeoutKeepsThreeRecentSkillsUntilReplacedOrCleared()
    {
        panel.baseline();
        panel.setXpTimeout(0);
        gain(100, Skill.SLAYER);
        gain(100, Skill.ATTACK);
        gain(100, Skill.MINING);
        ticks(500);
        assertTrue(hover(682).contains("Slayer"));
        gain(100, Skill.FISHING);
        ticks(500);
        assertTrue(hover(516).contains("Fishing"));
        assertTrue(hover(599).contains("Mining"));
        assertTrue(hover(682).contains("Attack"));
        panel.clearXp();
        gain(100, Skill.FISHING);
        assertFalse(panel.hasXp());
        gain(101, Skill.FISHING);
        assertTrue(hover(516).contains("101 XP"));
    }

    @Test public void changingTimeoutUsesActualGainAgeAndNeverBringsBackExpiredSkills()
    {
        panel.baseline();
        gain(100, Skill.THIEVING);
        ticks(19);
        panel.setXpTimeout(30);
        ticks(30);
        assertTrue(panel.hasXp());
        panel.onGameTick();
        assertFalse(panel.hasXp());
        panel.setXpTimeout(0);
        assertFalse(panel.hasXp());
        gain(100, Skill.MAGIC);
        ticks(20);
        gain(100, Skill.PRAYER);
        panel.setXpTimeout(3);
        assertTrue(hover(682).contains("Prayer"));
        ticks(4);
        assertTrue(panel.hasXp());
        panel.onGameTick();
        assertFalse(panel.hasXp());
        panel.setXpTimeout(60);
        assertFalse(panel.hasXp());
    }

    @Test public void pinnedSkillAndTotalRemainWhileRecentSkillsExpireInTheBackground()
    {
        panel.baseline();
        panel.setXpTimeout(1);
        panel.track(XpPicker.restore("SLAYER"));
        gain(100, Skill.MINING);
        ticks(3);
        assertTrue(hover(516).contains("Slayer"));
        panel.track(XpPicker.DEFAULT);
        assertFalse(panel.hasXp());
        panel.track(XpPicker.TOTAL);
        gain(101, Skill.MINING);
        ticks(3);
        assertTrue(hover(516).contains("Total XP"));
        panel.track(XpPicker.DEFAULT);
        assertFalse(panel.hasXp());
    }

    @Test public void maximumSecondsFitsWithoutOverflow()
    {
        panel.baseline();
        panel.setXpTimeout(Integer.MAX_VALUE);
        gain(100, Skill.AGILITY);
        ticks(100);
        assertTrue(panel.hasXp());
        panel.setXpTimeout(12);
        assertFalse(panel.hasXp());
    }

    @Test public void sharedSkillOrderDoesNotShuffleOnTheSecondDrop()
    {
        panel.baseline();
        gain(100, Skill.HITPOINTS);
        for (int xp : new int[]{110, 120})
        {
            gain(xp, Skill.HITPOINTS, Skill.STRENGTH, Skill.ATTACK, Skill.DEFENCE);
            assertTrue(hover(516).contains("Attack"));
            assertTrue(hover(599).contains("Strength"));
            assertTrue(hover(682).contains("Hitpoints"));
        }
    }

    @Test public void fourthSkillEvictsOnlyTheOldest()
    {
        panel.baseline();
        gain(100, Skill.MINING);
        gain(100, Skill.FISHING);
        gain(100, Skill.COOKING);
        gain(100, Skill.MAGIC);
        assertTrue(hover(516).contains("Magic"));
        assertTrue(hover(599).contains("Cooking"));
        assertTrue(hover(682).contains("Fishing"));
    }

    @Test
    public void fullBarAt99ShowsExactXpAndTogglesWithoutAnotherGain()
    {
        panel.baseline();
        gain(Experience.getXpForLevel(99), Skill.SAILING);
        assertTrue(hover(600).contains("Sailing 99"));
        assertTrue(hover(600).contains("13,034,431 XP"));
        assertFalse(hover(600).contains("XP to"));
        assertEquals(0xffbd842d, pixel(709, 25));
        panel.setVirtualLevels(true);
        assertTrue(hover(600).contains("XP to level 100"));
        assertEquals(0xff19150f, pixel(709, 25));
        gain(Experience.getXpForLevel(105) - 2157560, Skill.SAILING);
        assertTrue(hover(600).contains("2,157,560 XP to level 105"));
        gain(Experience.MAX_SKILL_XP - 1, Skill.SAILING);
        assertTrue(hover(600).contains("1 XP to 200M"));
        panel.setVirtualLevels(false);
        assertTrue(hover(600).contains("Sailing 99"));
        assertTrue(hover(600).contains("199,999,999 XP"));
        assertFalse(hover(600).contains("Maximum XP"));
        gain(Experience.MAX_SKILL_XP, Skill.SAILING);
        assertTrue(hover(600).contains("200,000,000 XP"));
        assertTrue(hover(600).contains("Maximum XP"));
    }

    @Test
    public void sixGainsPreferUnfinishedSkillsEvenOverExisting99s()
    {
        for (boolean virtual : new boolean[]{false, true})
        {
            panel.clear();
            panel.setVirtualLevels(virtual);
            panel.baseline();
            int n = Experience.getXpForLevel(99);
            gain(n, Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE);
            for (Skill s : new Skill[]{Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE})
                panel.onStatChanged(new StatChanged(s, n + 50, 99, 99));
            gain(40, Skill.PRAYER, Skill.SLAYER, Skill.HITPOINTS);
            String three = hover(516) + hover(599) + hover(682);
            assertTrue(three.contains("Slayer"));
            assertTrue(three.contains("Prayer"));
            assertTrue(three.contains("Hitpoints"));
            // Two unfinished skills leave a slot for a maxed one.
            panel.onStatChanged(new StatChanged(Skill.SLAYER, 90, 2, 2));
            panel.onStatChanged(new StatChanged(Skill.PRAYER, 90, 2, 2));
            gain(n + 100, Skill.ATTACK, Skill.DEFENCE, Skill.STRENGTH, Skill.HITPOINTS);
            three = hover(516) + hover(599) + hover(682);
            assertTrue(three.contains("Slayer"));
            assertTrue(three.contains("Prayer"));
            assertTrue(three.contains("13,034,531 XP"));
        }
    }

    @Test public void sixMaxedSkillsStillShowThreeFullBars()
    {
        panel.baseline();
        gain(15_000_000, Skill.PRAYER, Skill.SLAYER, Skill.HITPOINTS, Skill.DEFENCE, Skill.STRENGTH, Skill.ATTACK);
        assertTrue(hover(516).contains("Attack 99"));
        assertTrue(hover(599).contains("Strength 99"));
        assertTrue(hover(682).contains("Defence 99"));
        for (int x : new int[]{576, 645, 713}) assertEquals(0xffbd842d, pixel(x,25));
    }

    @Test
    public void fixedCombatSlotsKeepPositionsAndLeaveHealthAreaEmptyAfterCombat()
    {
        TopHealth.Entry boss = new TopHealth.Entry("TzTok-Jad", 118, 250, 47, false);
        TopHealth.Entry target = new TopHealth.Entry("Very long target name ".repeat(10), -1, -1, 70, true);
        paint(null, null);
        assertBlank(516);
        paint(boss, null);
        assertEquals(0xff259334, pixel(100, 25));
        assertEquals(0xff691c18, pixel(210, 25));
        int[] left = canvas.getRGB(bounds.x, bounds.y, 344, 36, null, 0, 344);
        paint(boss, target);
        assertArrayEquals(left, canvas.getRGB(bounds.x, bounds.y, 344, 36, null, 0, 344));
        assertEquals(0xff259334, pixel(390, 25));
        assertEquals(0xff691c18, pixel(490, 25));
        paint(null, new TopHealth.Entry("Healer", 39, 60, 65, true));
        assertEquals(0xff259334, pixel(390, 25));
        assertBlank(344);
        paint(null, null);
        assertBlank(516);
        assertNotEquals(0xff259334, pixel(390, 25));
        assertEquals(0, pixel(-1, 10));
        assertEquals(0, pixel(765, 10));
        assertEquals(0, pixel(400, 36));
        assertEquals(0, pixel(400, -1));
    }

    private void assertBlank(int width)
    {
        assertArrayEquals(new int[width * 36], canvas.getRGB(bounds.x, bounds.y, width, 36, null, 0, width));
    }

    private void assertChart(int x, int y)
    {
        BufferedImage chart = XpPicker.CHART;
        int w = chart.getWidth(), h = chart.getHeight();
        assertArrayEquals(chart.getRGB(0, 0, w, h, null, 0, w),
            canvas.getRGB(bounds.x + x, bounds.y + y, w, h, null, 0, w));
    }

    @Test public void idleSelectorAndPinnedTotalUseActualRuneLiteCharts()
    {
        paint(null, null);
        assertChart(619, 6);
        int rule = pixel(595, 17);
        assertNotEquals(0, rule);
        assertEquals(0xffe2ab4c, pixel(654, 17));
        panel.setInteraction(true, true);
        paint(null, null);
        assertBlank(516);
        assertChart(619, 7);
        assertEquals(rule, pixel(595, 17));
        assertEquals(0, pixel(595, 18));
        assertEquals(0xfffff49b, pixel(654, 18));
        panel.setInteraction(false, false);
        panel.track(XpPicker.TOTAL);
        paint(null, null);
        assertBlank(516);
        assertChart(526, 7);
        assertEquals(0xffe2ab4c, pixel(730, 17));
        panel.clearXp();
        paint(null, null);
        assertChart(619, 6);
    }

    @Test public void framedReadoutClearsBothEndPlatesAndRestoresSpaceWithEachPanel()
    {
        bounds.height = 32;
        TopHealth.Entry boss = new TopHealth.Entry("Brutus", 58, 58, 100, false);
        for (int mask : new int[]{0, 1, 3, 2, 0})
        {
            boolean left = (mask & 1) != 0, right = (mask & 2) != 0;
            panel.setStyle(false, left, right);
            panel.clearXp();
            paint(boss, null);
            assertEquals(0xffffcf4f, pixel(left ? 18 : 38, 6));
            assertEquals(left ? 0xff259334 : 0, pixel(16, 24));
            assertEquals(0xff259334, pixel(330, 24));
            assertChart(right ? 619 : 606, 5);
            panel.track(XpPicker.TOTAL);
            when(client.getOverallExperience()).thenReturn(4_700_000_000L);
            int end = right ? 765 : 739;
            assertEquals(new Rectangle(bounds.x + 516, bounds.y, end - 516, 32), panel.xpBounds(bounds));
            assertTrue(hover(end - 21).contains("4,700,000,000"));
            assertEquals("Clear XP display", hover(end - 10));
            assertEquals(0xffffdb86, pixel(end - 15, 11));
            assertEquals("", hover(end));
            paint(boss, null);
            for (int y = 0; y < bounds.height; y++)
            {
                for (int x = 0; x < 26; x++)
                {
                    if (!left) assertEquals(0, pixel(x, y));
                    if (!right) assertEquals(0, pixel(764 - x, y));
                }
            }
        }
    }

    @Test public void narrowFramedXpSlotsKeepTooltipsAligned()
    {
        panel.setStyle(false, false, false);
        bounds.height = 32;
        panel.baseline();
        gain(100, Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE);
        assertTrue(hover(575).contains("Attack"));
        assertTrue(hover(576).contains("Strength"));
        assertTrue(hover(635).contains("Defence"));
        assertEquals("Clear XP display", hover(719));
        assertEquals("", hover(739));
    }

    @Test public void skillFocusIsTwoRightAlignedLinesAndFramingDoesNotChangeTracking()
    {
        panel.baseline();
        gain(13_034_431, Skill.FISHING);
        paint(null, null);
        assertBlank(344);
        assertTrue(hasColorNearSplit(2, 16, 0xffffd16a));
        assertTrue(hasColorNearSplit(17, 30, 0xfffff8dc));
        panel.setStyle(false, false, false);
        bounds.height = 32;
        assertTrue(hover(600).contains("Fishing 99"));
        assertTrue(hasColorNearSplit(2, 16, 0xffffd16a));
        assertTrue(hasColorNearSplit(17, 29, 0xfffff8dc));
        // The header is painted separately, so a stale readout must never cover the fittings.
        assertBlank(344);
        assertEquals(0, pixel(764, 17));
        panel.setStyle(true, false, false);
        bounds.height = 36;
        assertTrue(hover(600).contains("Fishing 99"));
        assertBlank(344);
        paint(new TopHealth.Entry("Brutus", 25, 58, 43, false), null);
        assertArrayEquals(new int[172 * 36], canvas.getRGB(bounds.x + 344, bounds.y, 172, 36, null, 0, 172));
        paint(null, null);
        assertTrue(hasColorNearSplit(2, 16, 0xffffd16a));
    }

    private boolean hasColorNearSplit(int start, int end, int color)
    {
        for (int y = start; y < end; y++)
            for (int x = 504; x < 512; x++)
                if (pixel(x, y) == color) return true;
        return false;
    }

    private int pixel(int x, int y)
    {
        return canvas.getRGB(bounds.x + x, bounds.y + y);
    }
}

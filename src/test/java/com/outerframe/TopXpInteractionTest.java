package com.outerframe;

import java.awt.Canvas;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.api.KeyCode;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Skill;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InterfaceID.HpbarHud;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.NPCManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class TopXpInteractionTest
{
    private final Client client = mock(Client.class);
    private final NPCManager npcs = mock(NPCManager.class);
    private final TooltipManager tips = new TooltipManager();
    private final TopHud hud = new TopHud(client, npcs, new SkillIconManager(), tips);
    private final Canvas canvas = new Canvas();
    private final Frame frame = layout(965, 640);
    private final Rectangle xp = hud.panel.xpBounds(frame.panels.top);
    private final XpPicker picker = new XpPicker(xp, frame.canvasWidth, frame.canvasHeight);

    private static Frame layout(int width, int height)
    {
        Dimension size = new Dimension(width, height);
        OuterFrameConfig config = new OuterFrameConfig()
        {
            @Override public boolean pinnedMap() { return false; }
            @Override public boolean topPanel() { return true; }
        };
        return PanelLayout.fit(size, size, config);
    }

    @Before public void setup()
    {
        when(client.getMouseCanvasPosition()).thenReturn(new Point(-1, -1));
        hud.tick();
        hud.prepare(frame, false);
    }

    private boolean press(int x, int y, int modifiers, int button)
    {
        when(client.getMouseCanvasPosition()).thenReturn(new Point(x, y));
        MouseEvent click = new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 100, modifiers, x, y, 1, false, button);
        boolean handled = hud.press(click);
        hud.prepare(frame, false);
        return handled;
    }

    private BufferedImage render()
    {
        BufferedImage image = new BufferedImage(frame.canvasWidth, frame.canvasHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try
        {
            tips.clear();
            hud.draw(g, frame.panels.top);
            hud.render(g);
        }
        finally
        {
            g.dispose();
        }
        return image;
    }

    private boolean pickerVisible()
    {
        Rectangle menu = picker.bounds();
        return render().getRGB(menu.x + 5, menu.y + 5) != 0;
    }

    private void open()
    {
        assertTrue(press(xp.x + 10, xp.y + 15, 0, MouseEvent.BUTTON1));
        assertTrue(pickerVisible());
        assertTrue(tips.getTooltips().isEmpty());
    }

    private int indexOf(Skill skill)
    {
        for (int i = XpPicker.FIRST_SKILL; i < Skill.values().length + 2; i++)
        {
            if (XpPicker.skill(i) == skill) return i;
        }
        throw new AssertionError(skill);
    }

    private void choose(int option)
    {
        open();
        Rectangle menu = picker.bounds();
        for (int y = menu.y + 10; y < menu.y + menu.height; y += 10)
        {
            for (int x = menu.x + 10; x < menu.x + menu.width; x += 20)
            {
                int index = picker.hit(x, y);
                if (index != option) continue;
                assertTrue(press(x, y, 0, MouseEvent.BUTTON1));
                assertFalse(pickerVisible());
                assertEquals(option, hud.panel.selected());
                return;
            }
        }
        fail("Missing menu option for " + option);
    }

    @Test public void choosesFromTheIdleStripAndDefaultRestoresRecentSkills()
    {
        assertFalse(hud.panel.hasXp());
        choose(indexOf(Skill.SLAYER));
        hud.panel.onStatChanged(new StatChanged(Skill.FISHING, 650, 1, 1));
        hud.tick();
        when(client.getMouseCanvasPosition()).thenReturn(new Point(xp.x + 45, xp.y + 15));
        render();
        assertTrue(tips.getTooltips().get(0).getText().contains("Slayer"));
        when(client.getOverallExperience()).thenReturn(4_700_000_000L);
        choose(XpPicker.TOTAL);
        when(client.getMouseCanvasPosition()).thenReturn(new Point(xp.x + 45, xp.y + 15));
        render();
        assertTrue(tips.getTooltips().get(0).getText().contains("Total XP"));
        assertTrue(tips.getTooltips().get(0).getText().contains("4,700,000,000"));
        choose(XpPicker.DEFAULT);
        when(client.getMouseCanvasPosition()).thenReturn(new Point(xp.x + 45, xp.y + 15));
        render();
        assertTrue(tips.getTooltips().get(0).getText().contains("Fishing"));
    }

    @Test public void clearRemovesOnlyXpAndLeavesTheLiveTargetIntact()
    {
        Player player = mock(Player.class);
        NPC goblin = mock(NPC.class);
        when(client.getLocalPlayer()).thenReturn(player);
        when(player.getInteracting()).thenReturn(goblin);
        when(goblin.getId()).thenReturn(5);
        when(goblin.getHealthScale()).thenReturn(30);
        when(goblin.getHealthRatio()).thenReturn(24);
        when(goblin.getName()).thenReturn("Goblin");
        when(npcs.getHealth(5)).thenReturn(5);
        hud.tick();
        TopHealth.Entry target = hud.health.target();
        assertNotNull(target);
        assertEquals("Goblin", target.name);
        choose(indexOf(Skill.ATTACK));
        assertTrue(hud.panel.hasXp());
        assertTrue(press(xp.x + xp.width - 10, xp.y + 15, 0, MouseEvent.BUTTON1));
        assertFalse(pickerVisible());
        assertFalse(hud.panel.hasXp());
        assertEquals(XpPicker.DEFAULT, hud.panel.selected());
        assertSame(target, hud.health.target());
        hud.panel.onStatChanged(new StatChanged(Skill.STRENGTH, 5, 1, 1));
        hud.tick();
        assertTrue(hud.panel.hasXp());
    }

    @Test public void framedEndIsDecorativeAndClearMovesWithTheRightPanel()
    {
        PanelLayoutTest.Prefs prefs = new PanelLayoutTest.Prefs();
        prefs.off = prefs.top = true;
        Dimension size = new Dimension(1500, 750);
        for (boolean right : new boolean[]{false, true, false})
        {
            prefs.right = right;
            Frame current = PanelLayout.fit(size, size, prefs);
            Rectangle top = current.panels.top;
            hud.panel.track(XpPicker.TOTAL);
            hud.prepare(current, false);
            int end = top.x + top.width - (right ? 0 : 26);
            for (int x : new int[]{end, end + 11, end + 25})
            {
                assertFalse(hud.press(new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED,
                    100, 0, x, top.y + 15, 1, false, MouseEvent.BUTTON1)));
                hud.prepare(current, false);
                assertEquals(XpPicker.TOTAL, hud.panel.selected());
            }
            assertTrue(hud.press(new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED,
                100, 0, end - 10, top.y + 15, 1, false, MouseEvent.BUTTON1)));
            hud.prepare(current, false);
            assertEquals(XpPicker.DEFAULT, hud.panel.selected());
        }
    }

    @Test public void resizingHidingAndNativeMenusDismissWithoutSelectingAnItem()
    {
        hud.panel.track(indexOf(Skill.HUNTER));
        for (Frame other : new Frame[]{layout(1200, 750), layout(765, 503)})
        {
            open();
            hud.prepare(other, false);
            hud.prepare(frame, false);
            assertFalse(pickerVisible());
            assertFalse(press(picker.bounds().x + 10, picker.bounds().y + 10, 0, MouseEvent.BUTTON1));
            assertEquals(indexOf(Skill.HUNTER), hud.panel.selected());
        }
        open();
        hud.prepare(frame, true);
        assertFalse(pickerVisible());
        assertFalse(press(xp.x + 45, xp.y + 15, 0, MouseEvent.BUTTON1));
        assertFalse(pickerVisible());
    }

    @Test public void ignoresOverlayDragAndNonXpClicks()
    {
        assertFalse(press(xp.x + 80, xp.y + 15, MouseEvent.ALT_DOWN_MASK, MouseEvent.BUTTON1));
        assertFalse(press(xp.x + 80, xp.y + 15, MouseEvent.SHIFT_DOWN_MASK, MouseEvent.BUTTON3));
        assertFalse(press(xp.x - 1, xp.y + 15, 0, MouseEvent.BUTTON1));
        assertFalse(pickerVisible());
    }

    @Test public void escapeAndOutsidePressDismissWithoutChangingSelection()
    {
        hud.panel.track(indexOf(Skill.WOODCUTTING));
        open();
        when(client.isKeyPressed(KeyCode.KC_ESCAPE)).thenReturn(true);
        hud.prepare(frame, false);
        assertFalse(pickerVisible());
        when(client.isKeyPressed(KeyCode.KC_ESCAPE)).thenReturn(false);
        open();
        assertFalse(press(frame.x + 50, frame.y + 50, 0, MouseEvent.BUTTON1));
        assertFalse(pickerVisible());
        assertEquals(indexOf(Skill.WOODCUTTING), hud.panel.selected());
    }

    private int[] strip(int width)
    {
        Rectangle r = frame.panels.top;
        return render().getRGB(r.x, r.y, width, r.height, null, 0, width);
    }

    @Test public void clearRestoresIdleSelectorWithoutLosingBaselineOrCountingOldGains()
    {
        int[] idle = strip(765);
        hud.panel.onStatChanged(new StatChanged(Skill.ATTACK, 300, 3, 3));
        hud.tick();
        hud.prepare(frame, false);
        hud.panel.onStatChanged(new StatChanged(Skill.FISHING, 900, 8, 8));
        assertTrue(press(xp.x + xp.width - 9, xp.y + 14, 0, MouseEvent.BUTTON1));
        hud.tick();
        assertArrayEquals(idle, strip(765));
        hud.panel.onStatChanged(new StatChanged(Skill.FISHING, 900, 8, 8));
        hud.tick();
        assertArrayEquals(idle, strip(765));
        hud.panel.onStatChanged(new StatChanged(Skill.FISHING, 901, 8, 8));
        hud.tick();
        assertTrue(hud.panel.hasXp());
        assertEquals(XpPicker.DEFAULT, hud.panel.selected());
    }

    @Test public void allSkillsAndTotalAreIndividuallySelectableAndClearable()
    {
        int[] idle = strip(765);
        for (int i = 1; i < Skill.values().length + 2; i++)
        {
            assertEquals(i, XpPicker.restore(XpPicker.key(i)));
            choose(i);
            when(client.getMouseCanvasPosition()).thenReturn(new Point(xp.x + 120, xp.y + 14));
            render();
            String label = i == 1 ? "Total XP" : XpPicker.skill(i).getName();
            assertTrue(tips.getTooltips().get(0).getText().contains(label));
            assertTrue(press(xp.x + xp.width - 8, xp.y + 14, 0, MouseEvent.BUTTON1));
            assertArrayEquals(idle, strip(765));
        }
        assertEquals(XpPicker.DEFAULT, XpPicker.restore(null));
        assertEquals(XpPicker.DEFAULT, XpPicker.restore("INVALID"));
    }

    @Test public void combatStripIsPixelIdenticalAfterClearingXpWithBossAndDeadAdd()
    {
        Player player = mock(Player.class);
        NPC add = mock(NPC.class);
        when(client.getLocalPlayer()).thenReturn(player);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(1);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(253);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(500);
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(1000);
        Widget bar = mock(Widget.class);
        when(client.getWidget(HpbarHud.HP)).thenReturn(bar);
        when(player.getInteracting()).thenReturn(add);
        when(add.getId()).thenReturn(5);
        when(add.getHealthScale()).thenReturn(30);
        when(add.getName()).thenReturn("Healer");
        when(npcs.getHealth(5)).thenReturn(60);
        hud.health.onDeath(add);
        hud.tick();
        NPC boss = mock(NPC.class);
        when(boss.getId()).thenReturn(1000);
        when(player.getInteracting()).thenReturn(boss);
        hud.tick();
        assertEquals(253, hud.health.boss().hp);
        assertEquals(0, hud.health.target().hp);
        choose(XpPicker.TOTAL);
        int[] original = strip(516);
        assertTrue(press(xp.x + xp.width - 9, xp.y + 14, 0, MouseEvent.BUTTON1));
        assertFalse(hud.panel.hasXp());
        assertArrayEquals(original, strip(516));
        for (int tick = 0; tick < 11; tick++) hud.tick();
        assertArrayEquals(original, strip(516));
        hud.tick();
        assertNull(hud.health.target());
        assertNotNull(hud.health.boss());
    }

    @Test public void idleTimeoutClearsAutomaticSkillsOnly()
    {
        hud.panel.onStatChanged(new StatChanged(Skill.MINING, 450, 5, 5));
        hud.tick();
        for (int i = 0; i < 19; i++) hud.panel.onGameTick();
        assertTrue(hud.panel.hasXp());
        hud.panel.onGameTick();
        assertFalse(hud.panel.hasXp());
        hud.panel.track(indexOf(Skill.SLAYER));
        hud.panel.onStatChanged(new StatChanged(Skill.MINING, 470, 5, 5));
        for (int i = 0; i < 510; i++) hud.panel.onGameTick();
        assertTrue(hud.panel.hasXp());
        assertEquals(indexOf(Skill.SLAYER), hud.panel.selected());
        hud.panel.track(XpPicker.TOTAL);
        for (int i = 0; i < 510; i++) hud.panel.onGameTick();
        assertTrue(hud.panel.hasXp());
        assertEquals(XpPicker.TOTAL, hud.panel.selected());
        hud.panel.clearXp();
        assertEquals(XpPicker.DEFAULT, hud.panel.selected());
        assertFalse(hud.panel.hasXp());
        hud.panel.track(XpPicker.DEFAULT);
        assertFalse(hud.panel.hasXp());
    }

    @Test public void modifiedSkillClicksDismissWithoutReachingTheGame()
    {
        MarginInput input = new MarginInput(() -> frame, () -> false, () -> hud);
        int x = picker.bounds().x + 55, y = picker.bounds().y + 60;
        assertTrue(picker.hit(x, y) >= XpPicker.FIRST_SKILL);
        assertFalse(frame.outside(x, y));
        for (int key : new int[]{MouseEvent.SHIFT_DOWN_MASK, MouseEvent.CTRL_DOWN_MASK})
        {
            open();
            MouseEvent click = new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 100, key, x, y, 1, false, MouseEvent.BUTTON1);
            assertTrue("Modified click reached the game", input.mousePressed(click).isConsumed());
            hud.prepare(frame, false);
            assertFalse(pickerVisible());
            assertEquals(XpPicker.DEFAULT, hud.panel.selected());
            MouseEvent next = new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 101, key, x, y, 1, false, MouseEvent.BUTTON1);
            assertFalse(input.mousePressed(next).isConsumed());
        }
    }

    @Test public void openPickerStillRespectsOverlayGesturesAndOutsideClicks()
    {
        MarginInput input = new MarginInput(() -> frame, () -> false, () -> hud);
        int x = picker.bounds().x + 55, y = picker.bounds().y + 60;
        open();
        assertFalse(input.mousePressed(new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 100,
            MouseEvent.ALT_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1)).isConsumed());
        open();
        assertFalse(input.mousePressed(new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 101,
            MouseEvent.SHIFT_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON3)).isConsumed());
        open();
        assertFalse(input.mousePressed(new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 102,
            MouseEvent.SHIFT_DOWN_MASK, picker.bounds().x - 1, y, 1, false, MouseEvent.BUTTON1)).isConsumed());
        assertFalse(pickerVisible());
    }
}

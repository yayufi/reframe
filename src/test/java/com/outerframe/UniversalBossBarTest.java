package com.outerframe;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ParamID;
import net.runelite.api.gameval.InterfaceID.HpbarHud;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.NPCManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** A standard OSRS boss HUD can supply a title and exact health without an NPC ID. */
public class UniversalBossBarTest
{
    private static final String BOSS = "Copper sentinel";
    private final Client client = mock(Client.class);
    private final TopHud hud = new TopHud(client, mock(NPCManager.class),
        new SkillIconManager(), new TooltipManager());
    private final Graphics2D graphics = new BufferedImage(825, 590, BufferedImage.TYPE_INT_RGB).createGraphics();
    private final Rectangle top = new Rectangle(30, 40, 765, 36);
    private LayoutTest.Root hp;
    private Widget title;

    @Before public void setup()
    {
        hp = NativeBossBarTest.standardBoss(client);
        title = client.getWidget(HpbarHud.CREATURE_NAME);
        when(title.getText()).thenReturn("<col=ffcc00>" + BOSS + "</col>");
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(-1);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(320);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(320);
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(client.getCanvasWidth()).thenReturn(825);
        when(client.getCanvasHeight()).thenReturn(590);
    }

    @After public void finish()
    {
        graphics.dispose();
        verify(hp.widget, never()).setHidden(anyBoolean());
    }

    private NPC target(int id, String name)
    {
        NPC npc = mock(NPC.class);
        when(npc.getId()).thenReturn(id);
        when(npc.getName()).thenReturn(name);
        // A usable overhead reading would create a duplicate in the target slot.
        when(npc.getHealthScale()).thenReturn(30);
        when(npc.getHealthRatio()).thenReturn(30);
        when(client.getLocalPlayer().getInteracting()).thenReturn(npc);
        return npc;
    }

    private void checkFrame(boolean replaced)
    {
        hud.draw(graphics, top);
        assertEquals(replaced ? 0 : 200, hp.width);
        assertEquals(replaced ? 0 : 42, hp.height);
        hud.render(graphics);
        assertEquals(200, hp.width);
        assertEquals(42, hp.height);
    }

    @Test public void fullBossHpCanAppearBeforeSelectingAnOpponent()
    {
        hud.tick();
        assertEquals(BOSS, hud.health.boss().name);
        assertEquals(320, hud.health.boss().hp);
        assertFalse(hud.health.boss().estimated);
        assertNull(hud.health.target());
        checkFrame(true);
    }

    @Test public void unknownBossNeverOccupiesBothSlotsAndAnAddCanBeTargeted()
    {
        target(31001, BOSS);
        hud.tick();
        assertEquals(BOSS, hud.health.boss().name);
        assertNull(hud.health.target());
        checkFrame(true);

        target(31002, "Copper sentinel guard");
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(283);
        hud.tick();
        assertEquals(BOSS, hud.health.boss().name);
        assertEquals(283, hud.health.boss().hp);
        assertEquals("Copper sentinel guard", hud.health.target().name);
        checkFrame(true);
    }

    @Test public void matchingNpcNameWithoutActiveBossHudStaysInTargetSlot()
    {
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(0);
        target(31001, BOSS);
        hud.tick();
        assertNull(hud.health.boss());
        assertEquals(BOSS, hud.health.target().name);
        checkFrame(false);
    }

    @Test public void bossHealthNameCanDifferFromTheNpcName()
    {
        NPC boss = target(31003, "Sentinel (charging)");
        NPCComposition form = mock(NPCComposition.class);
        when(boss.getTransformedComposition()).thenReturn(form);
        when(form.getStringValue(ParamID.NPC_HP_NAME)).thenReturn(BOSS);
        hud.tick();
        assertNull(hud.health.target());
        checkFrame(true);
    }

    @Test public void firstTickDeathAfterLosingInteractionStaysInTheBossSlot()
    {
        NPC boss = target(31001, BOSS);
        hud.health.onDeath(boss);
        when(client.getLocalPlayer().getInteracting()).thenReturn(null);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(0);
        hud.tick();
        assertEquals(0, hud.health.boss().hp);
        assertNull(hud.health.target());
        checkFrame(true);
        for (int i = 0; i < 13; i++) hud.tick();
        assertNull(hud.health.boss());
        checkFrame(false);
    }

    @Test public void unnamedHudDoesNotRestartAnExpiredDeathOrHideTheNativeBar()
    {
        when(title.isHidden()).thenReturn(true);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(0);
        hud.tick();
        checkFrame(false);
        for (int i = 0; i < 13; i++) hud.tick();
        assertNull(hud.health.boss());
        checkFrame(false);
    }

    @Test public void differentNamesWithNoIdDoNotShareADeathTimer()
    {
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(0);
        hud.tick();
        for (int i = 0; i < 12; i++) hud.tick();
        when(title.getText()).thenReturn("Silver sentinel");
        hud.tick();
        hud.tick();
        assertEquals("Silver sentinel", hud.health.boss().name);
        checkFrame(true);
    }

    @Test public void changesBetweenTickAndDrawReturnTheNativeBarImmediately()
    {
        hud.tick();
        checkFrame(true);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(319);
        checkFrame(false);
        hud.tick();
        checkFrame(true);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(400);
        checkFrame(false);
        hud.tick();
        checkFrame(true);
        when(title.getText()).thenReturn("Silver sentinel");
        checkFrame(false);
        hud.tick();
        assertEquals("Silver sentinel", hud.health.boss().name);
        checkFrame(true);
        when(title.isHidden()).thenReturn(true);
        checkFrame(false);
        hud.tick();
        checkFrame(false);
    }

    @Test public void titleAndExactHealthCannotOverrideShieldsOrThresholds()
    {
        hud.tick();
        Widget fill = client.getWidget(HpbarHud.HEALTH_BAR_REMAINING);
        when(fill.getTextColor()).thenReturn(0x009ccc);
        checkFrame(false);
        when(fill.getTextColor()).thenReturn(0x00c800);
        Widget marker = client.getWidget(HpbarHud.HEALTH_BAR_UPPER_THRESHOLD);
        when(marker.isHidden()).thenReturn(false);
        checkFrame(false);
        when(marker.isHidden()).thenReturn(true);
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_SHOW_EXTRA_BAR)).thenReturn(1);
        checkFrame(false);
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_SHOW_EXTRA_BAR)).thenReturn(0);
        checkFrame(true);
    }
}

package com.outerframe;

import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.gameval.InterfaceID.HpbarHud;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.NPCManager;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class TopHealthVanguardTest
{
    private final Client client = mock(Client.class);
    private final Player player = mock(Player.class);
    private final NPCManager npcs = mock(NPCManager.class);
    private final Widget bar = mock(Widget.class);
    private final Widget title = mock(Widget.class);
    private final TopHealth health = new TopHealth(client, npcs);

    @Before public void setup()
    {
        when(client.getLocalPlayer()).thenReturn(player);
        when(client.getWidget(HpbarHud.HP)).thenReturn(bar);
        when(client.getWidget(HpbarHud.CREATURE_NAME)).thenReturn(title);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(1);
        hud(NpcID.RAIDS_VANGUARD_MELEE, "Vanguard", 88, 160);
    }

    private void hud(int id, String name, int hp, int max)
    {
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(id);
        when(title.getText()).thenReturn(name);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(hp);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(max);
    }

    private NPC select(int id)
    {
        NPC npc = mock(NPC.class);
        when(npc.getId()).thenReturn(id);
        when(npc.getName()).thenReturn("Vanguard");
        when(npc.getHealthScale()).thenReturn(30);
        when(npc.getHealthRatio()).thenReturn(-1);
        when(player.getInteracting()).thenReturn(npc);
        return npc;
    }

    @Test public void noSelectionDoesNotInventABossAndSwitchDoesNotBorrowHp()
    {
        health.update();
        assertNull(health.boss());
        select(NpcID.RAIDS_VANGUARD_MELEE);
        health.update();
        assertEquals("Melee Vanguard", health.boss().name);
        assertEquals(88, health.boss().hp);
        assertFalse(health.boss().estimated);
        assertFalse(health.canReplaceNative());
        select(NpcID.RAIDS_VANGUARD_RANGED);
        health.update();
        assertNull(health.boss());
        assertNull(health.target());
        hud(NpcID.RAIDS_VANGUARD_RANGED, "Vanguard", 101, 160);
        health.update();
        assertEquals("Ranged Vanguard", health.boss().name);
        assertEquals(101, health.boss().hp);
        assertEquals(160, health.boss().max);
        assertNull(health.target());
        assertFalse(health.canReplaceNative());
    }

    @Test public void aGroupOrStaleNameCannotBecomeIndividualHpOnASwitch()
    {
        NPC mage = select(NpcID.RAIDS_VANGUARD_MAGIC);
        hud(NpcID.RAIDS_VANGUARD_MAGIC, "Vanguards", 400, 480);
        health.update();
        assertNull(health.boss());
        when(mage.getHealthRatio()).thenReturn(12);
        hud(NpcID.RAIDS_VANGUARD_MAGIC, "Melee Vanguard", 88, 160);
        health.update();
        assertTrue(health.boss().estimated);
        assertEquals(40, health.boss().percent);
        assertEquals(-1, health.boss().hp);
        assertFalse(health.canReplaceNative());
    }

    @Test public void mismatchedOrSharedHudUsesOnlyTheSelectedOverheadPercentage()
    {
        NPC mage = select(NpcID.RAIDS_VANGUARD_MAGIC);
        when(mage.getHealthRatio()).thenReturn(12);
        when(npcs.getHealth(NpcID.RAIDS_VANGUARD_MAGIC)).thenReturn(1000);
        for (int id : new int[]{NpcID.RAIDS_VANGUARD_MELEE, NpcID.RAIDS_VANGUARD_WALKING, -1})
        {
            hud(id, "Vanguards", 400, 480);
            health.update();
            assertEquals("Magic Vanguard", health.boss().name);
            assertEquals(40, health.boss().percent);
            assertTrue(health.boss().estimated);
            assertEquals(-1, health.boss().hp);
            assertEquals(-1, health.boss().max);
            assertNull(health.target());
            assertFalse(health.canReplaceNative());
        }
        hud(NpcID.RAIDS_VANGUARD_MAGIC, "Vanguard", 63, 160);
        health.update();
        assertEquals(63, health.boss().hp);
        assertFalse(health.boss().estimated);
    }

    @Test public void dormantOrMovingFormImmediatelyClearsItsOldIdentity()
    {
        for (int id : new int[]{NpcID.RAIDS_VANGUARD_DORMANT, NpcID.RAIDS_VANGUARD_WALKING})
        {
            NPC npc = select(NpcID.RAIDS_VANGUARD_MELEE);
            health.update();
            assertNotNull(health.boss());
            when(npc.getId()).thenReturn(id);
            when(npc.getHealthRatio()).thenReturn(17);
            health.update();
            assertNull(health.boss());
            assertNull(health.target());
            assertFalse(health.canReplaceNative());
        }
    }

    @Test public void deadVanguardHoldsOnlyItsOwnSlotAndDoesNotBecomeAKill()
    {
        NPC melee = select(NpcID.RAIDS_VANGUARD_MELEE);
        health.update();
        NPC add = select(5);
        when(add.getName()).thenReturn("Add");
        when(add.getHealthRatio()).thenReturn(12);
        health.update();
        assertEquals("Add", health.target().name);
        assertEquals(88, health.boss().hp);
        when(player.getInteracting()).thenReturn(melee);
        health.update();
        health.onDeath(melee);
        when(melee.getId()).thenReturn(-1);
        when(player.getInteracting()).thenReturn(null);
        health.update();
        assertEquals("Add", health.target().name);
        assertEquals(0, health.boss().hp);
        assertEquals(160, health.boss().max);
        for (int i = 0; i < 12; i++) health.update();
        assertEquals(0, health.boss().hp);
        health.update();
        assertNull(health.boss());
        assertNull(health.previous(0));
        assertNull(health.target());
    }

    @Test public void simultaneousDeathAndRetargetNeverPushAnOldBossToTheRight()
    {
        NPC melee = select(NpcID.RAIDS_VANGUARD_MELEE);
        health.update();
        health.onDeath(melee);
        select(NpcID.RAIDS_VANGUARD_MAGIC);
        hud(NpcID.RAIDS_VANGUARD_MAGIC, "Vanguard", 139, 160);
        health.update();
        assertEquals("Magic Vanguard", health.boss().name);
        assertEquals(139, health.boss().hp);
        assertNull(health.target());
        assertNull(health.previous(0));
    }

    @Test public void onlyMatchingVisibleLiveReadingCanReplaceAnOrdinaryHud()
    {
        hud(NpcID.COWBOSS, "Brutus", 58, 58);
        assertFalse(health.canReplaceNative());
        health.update();
        assertTrue(health.canReplaceNative());
        hud(NpcID.COWBOSS, "Brutus", 41, 58);
        assertFalse(health.canReplaceNative());
        health.update();
        assertTrue(health.canReplaceNative());
        hud(NpcID.COWBOSS, "Brutus", 41, 60);
        assertFalse(health.canReplaceNative());
        hud(NpcID.COWBOSS_ROUTEFIND, "Brutus", 41, 58);
        assertFalse(health.canReplaceNative());
        hud(NpcID.COWBOSS, "Other", 41, 58);
        assertFalse(health.canReplaceNative());
        hud(NpcID.COWBOSS, "Brutus", 41, 58);
        Widget replacement = mock(Widget.class);
        when(client.getWidget(HpbarHud.HP)).thenReturn(replacement);
        assertFalse(health.canReplaceNative());
        health.update();
        assertTrue(health.canReplaceNative());
        when(replacement.isHidden()).thenReturn(true);
        assertFalse(health.canReplaceNative());
        health.update();
        when(replacement.isHidden()).thenReturn(false);
        assertEquals(41, health.boss().hp);
        assertFalse(health.canReplaceNative());
        health.update();
        assertTrue(health.canReplaceNative());
        select(NpcID.RAIDS_VANGUARD_MAGIC);
        assertFalse(health.canReplaceNative());
        health.clear();
        assertFalse(health.canReplaceNative());
    }

    @Test public void noReplacementFromAnOverheadEvenIfItsNumbersHappenToMatch()
    {
        hud(NpcID.COWBOSS, "Brutus", 58, 58);
        NPC cow = select(NpcID.COWBOSS);
        when(cow.getName()).thenReturn("Brutus");
        when(cow.getHealthRatio()).thenReturn(30);
        when(npcs.getHealth(NpcID.COWBOSS)).thenReturn(58);
        when(bar.isHidden()).thenReturn(true);
        health.update();
        assertEquals(58, health.boss().hp);
        when(bar.isHidden()).thenReturn(false);
        assertFalse(health.canReplaceNative());
        health.update();
        assertTrue(health.canReplaceNative());
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED)).thenReturn(1);
        assertFalse(health.canReplaceNative());
    }
}

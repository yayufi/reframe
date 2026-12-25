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

    private void assertNothingShown()
    {
        assertNull(health.boss());
        assertNull(health.target());
        assertNull(health.previous(0));
        assertFalse(health.canReplaceNative());
    }

    @Test public void everyFormAndHudIsLeftToTheGame()
    {
        int[] forms = {NpcID.RAIDS_VANGUARD_DORMANT, NpcID.RAIDS_VANGUARD_WALKING, NpcID.RAIDS_VANGUARD_MELEE,
            NpcID.RAIDS_VANGUARD_RANGED, NpcID.RAIDS_VANGUARD_MAGIC};
        for (int form : forms)
        {
            NPC npc = select(form);
            when(npc.getHealthRatio()).thenReturn(12);
            when(npcs.getHealth(form)).thenReturn(160);
            for (int hudId : new int[]{form, NpcID.RAIDS_VANGUARD_MELEE, -1})
            {
                hud(hudId, "Vanguards", 400, 480);
                health.update();
                assertNothingShown();
            }
            // Turning the game's boss HUD off must not expose a reading either.
            when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(0);
            health.update();
            assertNothingShown();
            when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(1);
        }
    }

    @Test public void theHudIsLeftAloneWithoutASelection()
    {
        for (int id : new int[]{NpcID.RAIDS_VANGUARD_MELEE, NpcID.RAIDS_VANGUARD_WALKING, -1})
        {
            hud(id, "Vanguards", 400, 480);
            health.update();
            assertNothingShown();
        }
    }

    @Test public void deathAndRetargetShowNothing()
    {
        NPC melee = select(NpcID.RAIDS_VANGUARD_MELEE);
        when(melee.getHealthRatio()).thenReturn(1);
        health.update();
        health.onDeath(melee);
        select(NpcID.RAIDS_VANGUARD_MAGIC);
        health.update();
        assertNothingShown();
        // A despawned form can lose its ID while the player still faces it.
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(0);
        when(melee.getId()).thenReturn(-1);
        when(melee.getHealthRatio()).thenReturn(0);
        when(player.getInteracting()).thenReturn(melee);
        health.update();
        assertNothingShown();
        health.onDeath(melee);
        when(player.getInteracting()).thenReturn(null);
        health.update();
        assertNothingShown();
    }

    @Test public void anotherTargetAndTheNextBossStillWork()
    {
        select(NpcID.RAIDS_VANGUARD_MELEE);
        health.update();
        assertNothingShown();
        NPC other = select(5);
        when(other.getName()).thenReturn("Other");
        when(other.getHealthRatio()).thenReturn(12);
        health.update();
        assertNull(health.boss());
        assertEquals("Other", health.target().name);
        when(player.getInteracting()).thenReturn(null);
        hud(NpcID.COWBOSS, "Brutus", 41, 58);
        health.update();
        assertEquals("Brutus", health.boss().name);
        assertEquals(41, health.boss().hp);
        assertTrue(health.canReplaceNative());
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

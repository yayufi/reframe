package com.outerframe;

import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.client.game.NPCManager;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class TopKillOrderTest
{
    private final Client client = mock(Client.class);
    private final NPCManager npcs = mock(NPCManager.class);
    private final Player player = mock(Player.class);
    private final TopHealth health = new TopHealth(client, npcs);
    private int spawn;

    @Before public void setup()
    {
        when(client.getLocalPlayer()).thenReturn(player);
        when(npcs.getHealth(5)).thenReturn(5);
    }

    private NPC goblin()
    {
        NPC npc = mock(NPC.class);
        when(npc.getIndex()).thenReturn(++spawn);
        when(npc.getId()).thenReturn(5);
        when(npc.getName()).thenReturn("Goblin");
        when(npc.getHealthScale()).thenReturn(-1);
        when(npc.getHealthRatio()).thenReturn(-1);
        when(player.getInteracting()).thenReturn(npc);
        return npc;
    }

    private NPC oneHit()
    {
        NPC npc = goblin();
        when(npc.isDead()).thenReturn(true);
        health.onDeath(npc);
        health.update();
        return npc;
    }

    private void ticks(int count)
    {
        for (int i = 0; i < count; i++) health.update();
    }

    private static void check(TopHealth.Entry entry, int hp)
    {
        if (hp < 0)
        {
            assertNull(entry);
            return;
        }
        assertNotNull(entry);
        assertEquals("Goblin", entry.name);
        assertEquals(5, entry.max);
        assertEquals(hp, entry.hp);
    }

    // Read in display order. A negative value denotes a vacant cell.
    private void slots(int left, int middle, int right)
    {
        check(health.previous(1), left);
        check(health.previous(0), middle);
        check(health.target(), right);
    }

    private void threeKills()
    {
        oneHit(); // Tick 0
        slots(-1, -1, 0);
        ticks(3);
        oneHit(); // Tick 4
        slots(-1, 0, 0);
        ticks(3);
        oneHit(); // Tick 8
        slots(0, 0, 0);
    }

    @Test public void identicalOneHitsExpireFromLeftToRight()
    {
        threeKills();
        when(player.getInteracting()).thenReturn(null);
        ticks(4);
        slots(0, 0, 0);
        health.update(); // Tick 13
        slots(-1, 0, 0);
        ticks(3);
        slots(-1, 0, 0);
        health.update(); // Tick 17
        slots(-1, -1, 0);
        ticks(3);
        slots(-1, -1, 0);
        health.update(); // Tick 21
        slots(-1, -1, -1);
    }

    @Test public void fourthKillOnlyEvictsOldestAndNeverRestartsTimers()
    {
        threeKills();
        ticks(3);
        oneHit(); // Tick 12. Remaining deadlines are now 17, 21 and 25.
        ticks(4);
        slots(0, 0, 0);
        health.update();
        slots(-1, 0, 0);
        ticks(4);
        slots(-1, -1, 0);
        ticks(4);
        slots(-1, -1, -1);
        health.update(); // A lingering dead interaction cannot bring it back.
        slots(-1, -1, -1);
    }

    @Test public void lostNpcDefinitionAndInteractionPreserveNewestKill()
    {
        oneHit();
        ticks(3);
        NPC newest = oneHit();
        when(newest.getId()).thenReturn(-1);
        when(newest.getName()).thenReturn(null);
        health.update();
        slots(-1, 0, 0);
        when(player.getInteracting()).thenReturn(null);
        ticks(8); // Tick 13
        slots(-1, -1, 0);
        ticks(4);
        slots(-1, -1, -1);
    }

    @Test public void newInteractionWaitsForFirstReadingBeforeShiftingKills()
    {
        threeKills();
        NPC next = goblin();
        ticks(3);
        slots(0, 0, 0);
        when(next.getHealthScale()).thenReturn(30);
        when(next.getHealthRatio()).thenReturn(30);
        health.update(); // Tick 12
        slots(0, 0, 5);
        ticks(4);
        slots(0, 0, 5);
        health.update(); // Tick 17
        slots(-1, 0, 5);
        ticks(4); // Tick 21
        slots(-1, -1, 5);
    }

    @Test public void unreadableInteractionCannotDelayAnExistingDeadline()
    {
        threeKills();
        goblin();
        ticks(5);
        slots(-1, 0, 0);
        ticks(4);
        slots(-1, -1, 0);
        ticks(4);
        slots(-1, -1, -1);
    }

    @Test public void staleInteractionAndRepeatedDeathCannotPromoteAnOlderCorpse()
    {
        NPC older = oneHit();
        ticks(3);
        oneHit();
        when(player.getInteracting()).thenReturn(older);
        health.update();
        slots(-1, 0, 0);
        health.onDeath(older);
        health.update();
        slots(-1, 0, 0);
        ticks(7); // Tick 13
        slots(-1, -1, 0);
        ticks(4); // Tick 17
        slots(-1, -1, -1);
    }
}

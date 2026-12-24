package com.outerframe;

import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ParamID;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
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

public class TopHealthTest
{
    private final Client client = mock(Client.class);
    private final NPCManager npcs = mock(NPCManager.class);
    private final Player player = mock(Player.class);
    private final NPC opponent = mock(NPC.class);
    private final Widget bar = mock(Widget.class);
    private final TopHealth health = new TopHealth(client, npcs);

    @Before public void setup()
    {
        when(client.getLocalPlayer()).thenReturn(player);
        when(player.getInteracting()).thenReturn(opponent);
        when(opponent.getName()).thenReturn("<col=ffffff>Goblin</col>");
        when(opponent.getId()).thenReturn(5);
        when(opponent.getHealthRatio()).thenReturn(24);
        when(opponent.getHealthScale()).thenReturn(30);
        when(npcs.getHealth(5)).thenReturn(5);
    }

    private void bossBar()
    {
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(1);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(253);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(500);
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(1000);
        when(client.getWidget(HpbarHud.HP)).thenReturn(bar);
        Widget title = mock(Widget.class);
        when(title.getText()).thenReturn("The boss");
        when(client.getWidget(HpbarHud.CREATURE_NAME)).thenReturn(title);
    }

    private void ticks(int count)
    {
        for (int i = 0; i < count; i++) health.update();
    }

    private NPC attack(String name, int id)
    {
        NPC next = mock(NPC.class);
        when(next.getName()).thenReturn(name);
        when(next.getId()).thenReturn(id);
        when(next.getHealthScale()).thenReturn(30);
        when(next.getHealthRatio()).thenReturn(30);
        when(player.getInteracting()).thenReturn(next);
        return next;
    }

    @Test public void retargetingBossPreservesKilledAddInRightSlot()
    {
        bossBar();
        health.update();
        assertEquals("Goblin", health.target().name);
        assertEquals("The boss", health.boss().name);
        health.onDeath(opponent);
        when(opponent.getHealthScale()).thenReturn(-1);
        when(opponent.getId()).thenReturn(-1);
        when(opponent.getName()).thenReturn(null);
        attack("The boss", 1000);
        health.update();
        assertEquals("The boss", health.boss().name);
        assertEquals("Goblin", health.target().name);
        assertEquals(0, health.target().hp);
        assertEquals(5, health.target().max);
        ticks(12);
        assertEquals(0, health.target().hp);
        health.update();
        assertNull(health.target());
        assertNotNull(health.boss());
        assertNull(health.previous(0));
    }

    @Test public void newAddReplacesPreviousAddWithoutKillHistory()
    {
        bossBar();
        health.update();
        when(opponent.getHealthRatio()).thenReturn(0);
        health.update();
        ticks(4);
        attack("The boss", 1000);
        ticks(4);
        assertEquals(0, health.target().hp);
        attack("Healer", 10);
        health.update();
        assertEquals("Healer", health.target().name);
        assertNull(health.previous(0));
        assertNotNull(health.boss());
        when(player.getInteracting()).thenReturn(null);
        health.update();
        assertEquals("Healer", health.target().name);
        assertNotNull(health.boss());
    }

    @Test public void previousKillsKeepTheirOriginalIndependentDeadlines()
    {
        health.update();
        when(opponent.getHealthRatio()).thenReturn(0);
        health.update(); // First kill at tick 0.
        assertEquals(0, health.target().hp);
        ticks(2);
        NPC next = attack("Chicken", 2);
        health.update(); // Tick 3.
        assertEquals("Goblin", health.previous(0).name);
        assertNull(health.previous(1));
        health.onDeath(next);
        attack("Rat", 3);
        health.update(); // Second kill and next interaction, tick 4.
        assertEquals("Goblin", health.previous(1).name);
        assertEquals("Chicken", health.previous(0).name);
        assertEquals(0, health.previous(0).hp);
        assertEquals("Rat", health.target().name);
        ticks(8);
        assertNotNull(health.previous(1));
        health.update(); // Tick 13.
        assertNull(health.previous(1));
        ticks(3);
        assertNotNull(health.previous(0));
        health.update(); // Tick 17.
        assertNull(health.previous(0));
        assertEquals("Rat", health.target().name);
    }

    @Test public void switchingLiveMonstersAndTransformingDoesNotCreateKills()
    {
        health.update();
        NPC other = attack("Chicken", 2);
        health.update();
        assertNull(health.previous(0));
        when(other.getId()).thenReturn(3);
        when(other.getHealthScale()).thenReturn(-1);
        health.update();
        assertNull(health.target());
        assertNull(health.previous(0));
    }

    @Test public void deathEventPreservesOneHitKillWithoutAnOverheadBar()
    {
        when(opponent.getHealthScale()).thenReturn(-1);
        health.onDeath(opponent);
        when(player.getInteracting()).thenReturn(null);
        health.update();
        assertEquals("Goblin", health.target().name);
        assertEquals(0, health.target().hp);
        assertEquals(5, health.target().max);
        when(player.getInteracting()).thenReturn(opponent);
        when(opponent.getHealthScale()).thenReturn(30);
        ticks(12);
        assertEquals(0, health.target().hp);
        health.update();
        assertNull(health.target());
    }

    @Test public void onlyTwoRecentKillsAndNoHistoryInBossFightsOrAfterClear()
    {
        health.update();
        for (int i = 0; i < 3; i++)
        {
            health.onDeath(player.getInteracting());
            attack("Target " + i, 10 + i);
            health.update();
        }
        assertEquals("Target 0", health.previous(1).name);
        assertEquals("Target 1", health.previous(0).name);
        assertEquals("Target 2", health.target().name);
        bossBar();
        health.update();
        assertNull(health.previous(0));
        assertNull(health.previous(1));
        health.onDeath(player.getInteracting());
        health.clear();
        assertNull(health.target());
        assertNull(health.boss());
        when(player.getInteracting()).thenReturn(null);
        health.update();
        assertNull(health.target());
    }

    @Test public void separateBossAndAddAndSuppressOnlyTheBoss()
    {
        bossBar();
        health.update();
        assertEquals("The boss", health.boss().name);
        assertEquals(253, health.boss().hp);
        assertEquals(500, health.boss().max);
        assertEquals(50, health.boss().percent);
        assertFalse(health.boss().estimated);
        assertEquals("Goblin", health.target().name);
        assertEquals(4, health.target().hp);
        assertEquals(80, health.target().percent);
        assertFalse(health.target().estimated);
        NPCComposition base = mock(NPCComposition.class);
        when(base.getId()).thenReturn(1000);
        when(opponent.getComposition()).thenReturn(base);
        health.update();
        assertNull(health.target());
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(0);
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(-1);
        health.update();
        assertEquals(253, health.boss().hp);
        assertNull(health.target());
        ticks(11);
        assertEquals("The boss", health.boss().name);
        assertNull(health.target());
        health.update();
        assertNull(health.boss());
        verify(bar, never()).setHidden(anyBoolean());
        verify(client, never()).setVarbit(anyInt(), anyInt());
    }

    @Test public void compactBarAndHiddenNameStillUseBossStats()
    {
        bossBar();
        when(player.getInteracting()).thenReturn(null);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_COMPACT_ENABLED)).thenReturn(1);
        when(client.getWidget(HpbarHud.CREATURE_NAME)).thenReturn(null);
        NPCComposition def = mock(NPCComposition.class);
        when(client.getNpcDefinition(1000)).thenReturn(def);
        when(def.getStringValue(ParamID.NPC_HP_NAME)).thenReturn("Brutus");
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(1, 0);
        health.update();
        assertNull(health.target());
        assertEquals("Brutus", health.boss().name);
        assertEquals(1, health.boss().percent);
        health.update();
        assertEquals(0, health.boss().percent);
        when(bar.isHidden()).thenReturn(true);
        ticks(12);
        assertEquals(0, health.boss().hp);
        health.update();
        assertNull(health.boss());
    }

    @Test public void disabledBarRequiresGameDataAndMatchingLiveNpc()
    {
        bossBar();
        when(bar.isHidden()).thenReturn(true);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED)).thenReturn(1);
        NPC boss = mock(NPC.class);
        when(boss.getName()).thenReturn("Brutus");
        WorldView view = mock(WorldView.class);
        when(player.getWorldView()).thenReturn(view);
        @SuppressWarnings("unchecked")
        IndexedObjectSet<NPC> actors = mock(IndexedObjectSet.class);
        doReturn(actors).when(view).npcs();
        when(actors.iterator()).thenAnswer(i -> List.of(opponent, boss).iterator());
        health.update();
        assertNull(health.boss());
        when(boss.getId()).thenReturn(1000);
        health.update();
        assertEquals("Brutus", health.boss().name);
        assertEquals(253, health.boss().hp);
        assertEquals("Goblin", health.target().name);
        when(boss.isDead()).thenReturn(true);
        health.update();
        assertEquals(0, health.boss().hp);
        assertEquals(0, health.boss().percent);
        when(boss.isDead()).thenReturn(false);
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(-1);
        ticks(12);
        assertEquals(0, health.boss().hp);
        health.update();
        assertNull(health.boss());
        assertEquals(4, health.target().hp);
    }

    @Test public void midpointForAmbiguousValuesAndPercentOnlyWhenUnknown()
    {
        when(npcs.getHealth(5)).thenReturn(1000);
        when(opponent.getHealthRatio()).thenReturn(15);
        health.update();
        assertNull(health.boss());
        assertEquals(500, health.target().hp); // 483..517
        assertTrue(health.target().estimated);
        when(npcs.getHealth(5)).thenReturn(null);
        health.update();
        assertEquals(-1, health.target().hp);
        assertEquals(-1, health.target().max);
        assertEquals(50, health.target().percent);
        when(opponent.getHealthScale()).thenReturn(0);
        ticks(12);
        assertEquals(50, health.target().percent);
        health.update();
        assertNull(health.target());
    }

    @Test public void transformedTargetCanShareTheBossNameWithoutBeingTheBoss()
    {
        bossBar();
        NPCComposition form = mock(NPCComposition.class);
        when(form.getStringValue(ParamID.NPC_HP_NAME)).thenReturn("The boss");
        when(opponent.getTransformedComposition()).thenReturn(form);
        when(opponent.getHealthRatio()).thenReturn(30, 0, -1);
        health.update();
        assertEquals(100, health.target().percent);
        assertEquals(5, health.target().hp);
        assertEquals(health.boss().name, health.target().name);
        health.update();
        assertEquals(0, health.target().hp);
        assertFalse(health.target().estimated);
        ticks(12);
        assertEquals(0, health.target().hp);
        health.update();
        assertNull(health.target());
        assertEquals(253, health.boss().hp);
    }

    @Test public void repeatedZerosDoNotRestartEitherDeathTimerOrResurrectExpiredBars()
    {
        bossBar();
        health.update();
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(0);
        when(opponent.getHealthRatio()).thenReturn(0);
        health.update();
        for (int i = 0; i < 13; i++)
        {
            assertEquals(0, health.boss().hp);
            assertEquals(0, health.target().hp);
            health.update();
        }
        assertNull(health.boss());
        assertNull(health.target());
        health.update();
        assertNull(health.boss());
        assertNull(health.target());
    }

    @Test public void staleOverheadRatioDuringDisengagementDoesNotExtendHold()
    {
        health.update();
        when(player.getInteracting()).thenReturn(null);
        ticks(12);
        assertEquals(4, health.target().hp);
        health.update();
        assertNull(health.target());
    }

    @Test public void missingRatioCanRecoverThenConfirmedDeathStartsAFreshHold()
    {
        health.update();
        when(opponent.getHealthRatio()).thenReturn(-1);
        ticks(12);
        assertEquals(4, health.target().hp);
        when(opponent.getHealthRatio()).thenReturn(12);
        health.update();
        assertEquals(2, health.target().hp);
        when(player.getInteracting()).thenReturn(null);
        when(opponent.isDead()).thenReturn(true);
        health.update();
        assertEquals(0, health.target().hp);
        ticks(12);
        assertEquals(0, health.target().percent);
        health.update();
        assertNull(health.target());
    }

    @Test public void newActorWithSameNameAndIdCannotInheritThePreviousTargetsHp()
    {
        health.update();
        when(player.getInteracting()).thenReturn(null);
        ticks(3);
        assertEquals(4, health.target().hp);
        NPC next = mock(NPC.class);
        when(next.getName()).thenReturn("Goblin");
        when(next.getId()).thenReturn(5);
        when(player.getInteracting()).thenReturn(next);
        health.update();
        assertNull(health.target());
    }

    @Test public void loadingAndLogoutDiscardBothHeldBarsImmediately()
    {
        for (boolean loading : new boolean[]{true, false})
        {
            bossBar();
            when(player.getInteracting()).thenReturn(opponent);
            health.update();
            when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(0);
            when(player.getInteracting()).thenReturn(null);
            ticks(3);
            assertNotNull(health.boss());
            assertNotNull(health.target());
            if (loading) health.clear();
            else
            {
                when(client.getLocalPlayer()).thenReturn(null);
                health.update();
            }
            assertNull(health.boss());
            assertNull(health.target());
            when(client.getLocalPlayer()).thenReturn(player);
            health.update();
            assertNull(health.boss());
            assertNull(health.target());
        }
    }

    @Test public void deadBossDoesNotReappearAsTargetAfterNativeBarCloses()
    {
        bossBar();
        when(opponent.getId()).thenReturn(1000);
        health.update();
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(0);
        when(opponent.getHealthRatio()).thenReturn(0);
        health.update();
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(0);
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(-1);
        ticks(12);
        assertEquals(0, health.boss().hp);
        assertNull(health.target());
        ticks(2);
        assertNull(health.boss());
        assertNull(health.target());
    }

    @Test public void bossAndAddCanDieOnDifferentTicks()
    {
        bossBar();
        health.update();
        when(opponent.getHealthRatio()).thenReturn(0);
        health.update();
        when(player.getInteracting()).thenReturn(null);
        ticks(5);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(0);
        health.update();
        ticks(6);
        assertEquals(0, health.target().hp);
        assertEquals(0, health.boss().hp);
        health.update();
        assertNull(health.target());
        assertEquals(0, health.boss().hp);
        ticks(6);
        assertNull(health.boss());
    }

    @Test public void newFightsReplaceBothZeroBarsImmediately()
    {
        bossBar();
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(0);
        when(opponent.getHealthRatio()).thenReturn(0);
        health.update();
        assertEquals(0, health.boss().hp);
        assertEquals(0, health.target().hp);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(500);
        NPC next = mock(NPC.class);
        when(next.getName()).thenReturn("Goblin");
        when(next.getId()).thenReturn(5);
        when(next.getHealthScale()).thenReturn(30);
        when(next.getHealthRatio()).thenReturn(30);
        when(player.getInteracting()).thenReturn(next);
        health.update();
        assertEquals(500, health.boss().hp);
        assertEquals(5, health.target().hp);
    }

    @Test public void brutusUsesWideSlotEvenWithoutNativeBossData()
    {
        for (int id : new int[]{NpcID.COWBOSS, NpcID.COWBOSS_ROUTEFIND, NpcID.COWBOSS_HARDMODE})
        {
            health.clear();
            NPC boss = attack("Brutus", id);
            when(npcs.getHealth(id)).thenReturn(58);
            when(boss.getHealthRatio()).thenReturn(15);
            health.update();
            assertEquals("Brutus", health.boss().name);
            assertEquals(58, health.boss().max);
            assertTrue(health.boss().estimated);
            assertNull(health.target());
            NPC add = attack("Minion", 5);
            health.update();
            assertEquals("Brutus", health.boss().name);
            assertEquals("Minion", health.target().name);
            health.onDeath(add);
            when(player.getInteracting()).thenReturn(boss);
            health.update();
            assertEquals(0, health.target().hp);
            assertEquals("Brutus", health.boss().name);
            ticks(13);
            assertNull(health.target());
            assertNull(health.previous(0));
            assertEquals("Brutus", health.boss().name);
        }
    }

    @Test public void mappedBrutusUsesCombatFormAndPrefersNativeHealthOnceAvailable()
    {
        NPC boss = attack("Brutus", NpcID.COWBOSS_MAPPED);
        NPCComposition form = mock(NPCComposition.class);
        when(form.getId()).thenReturn(NpcID.COWBOSS);
        when(form.getStats()).thenReturn(new int[]{1, 1, 1, 58, 1, 1});
        when(boss.getTransformedComposition()).thenReturn(form);
        health.update();
        assertEquals(58, health.boss().max);
        assertNull(health.target());
        bossBar();
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(NpcID.COWBOSS);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(41);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(58);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_COMPACT_ENABLED)).thenReturn(1);
        health.update();
        assertEquals(41, health.boss().hp);
        assertFalse(health.boss().estimated);
        assertNull(health.target());
    }

    @Test public void firstBrutusDeathSurvivesDisappearingNpcAndNeverBecomesAKill()
    {
        NPC boss = attack("Brutus", NpcID.COWBOSS);
        when(npcs.getHealth(NpcID.COWBOSS)).thenReturn(58);
        health.onDeath(boss);
        when(boss.getId()).thenReturn(-1);
        when(boss.getName()).thenReturn(null);
        when(player.getInteracting()).thenReturn(null);
        health.update();
        assertEquals("Brutus", health.boss().name);
        assertEquals(0, health.boss().hp);
        assertEquals(58, health.boss().max);
        assertNull(health.target());
        ticks(12);
        assertNotNull(health.boss());
        health.update();
        assertNull(health.boss());
        assertNull(health.target());
        assertNull(health.previous(0));
    }

    @Test public void staleOverheadCannotReviveSlainBrutusButNewSpawnCan()
    {
        NPC boss = attack("Brutus", NpcID.COWBOSS);
        when(npcs.getHealth(NpcID.COWBOSS)).thenReturn(58);
        health.update();
        health.onDeath(boss);
        health.update();
        assertEquals(0, health.boss().hp);
        ticks(12); // Same NPC and stale pre-death ratio throughout.
        assertEquals(0, health.boss().hp);
        health.update();
        assertNull(health.boss());
        assertNull(health.target());
        attack("Brutus", NpcID.COWBOSS);
        health.update();
        assertEquals(58, health.boss().hp);
        assertNull(health.target());
    }

    @Test public void namePetsAndGhostsAloneAreNotBossIdentification()
    {
        for (int id : new int[]{5, NpcID.COWBOSS_PET, NpcID.COWBOSS_UNNAMED, NpcID.COWBOSS_HARDMODE_GHOST})
        {
            attack("Brutus", id);
            health.update();
            assertNull(health.boss());
            assertNotNull(health.target());
        }
    }

    @Test public void missingWidgetUsesOverheadOnlyForTheConfirmedBoss()
    {
        bossBar();
        when(bar.isHidden()).thenReturn(true);
        when(npcs.getHealth(1000)).thenReturn(500);
        NPC boss = attack("The boss", 1000);
        when(boss.getHealthRatio()).thenReturn(12);
        health.update();
        assertEquals("The boss", health.boss().name);
        assertTrue(health.boss().estimated);
        assertNotEquals(253, health.boss().hp);
        assertNull(health.target());
        attack("Add", 5);
        health.update();
        assertEquals("The boss", health.boss().name);
        assertEquals("Add", health.target().name);
    }

    @Test public void disabledHudDoesNotGuessBetweenTwoLiveCopies()
    {
        bossBar();
        when(bar.isHidden()).thenReturn(true);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED)).thenReturn(1);
        NPC first = mock(NPC.class), second = mock(NPC.class);
        when(first.getId()).thenReturn(1000);
        when(second.getId()).thenReturn(1000);
        when(first.getName()).thenReturn("First");
        when(second.getName()).thenReturn("Second");
        WorldView view = mock(WorldView.class);
        when(player.getWorldView()).thenReturn(view);
        @SuppressWarnings("unchecked")
        IndexedObjectSet<NPC> actors = mock(IndexedObjectSet.class);
        doReturn(actors).when(view).npcs();
        when(actors.iterator()).thenAnswer(i -> List.of(opponent, first, second).iterator());
        health.update();
        assertNull("Ambiguous boss identity", health.boss());
        assertEquals("Goblin", health.target().name);

        // A genuine overhead reading on the selected copy is still usable.
        when(player.getInteracting()).thenReturn(second);
        when(second.getHealthScale()).thenReturn(30);
        when(second.getHealthRatio()).thenReturn(12);
        health.update();
        assertEquals("Second", health.boss().name);
        assertEquals(40, health.boss().percent);
        assertEquals(-1, health.boss().hp);
        when(second.isDead()).thenReturn(true);
        health.onDeath(second);
        when(player.getInteracting()).thenReturn(null);
        health.update();
        assertEquals("Second", health.boss().name);
        assertEquals(0, health.boss().hp);
        ticks(13);
        assertNull("Survivor inherited the other spawn's HP", health.boss());

        // A new encounter can use a single unambiguous match again.
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(0);
        health.update();
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(1);
        health.update();
        assertEquals("First", health.boss().name);
        assertEquals(253, health.boss().hp);
    }

    @Test public void visibleHudResolvesAmbiguityWithoutWaitingForAnotherFight()
    {
        bossBar();
        when(bar.isHidden()).thenReturn(true);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED)).thenReturn(1);
        NPC first = attack("First", 1000);
        NPC second = attack("Second", 1000);
        WorldView view = mock(WorldView.class);
        when(player.getWorldView()).thenReturn(view);
        @SuppressWarnings("unchecked")
        IndexedObjectSet<NPC> actors = mock(IndexedObjectSet.class);
        doReturn(actors).when(view).npcs();
        when(actors.iterator()).thenAnswer(i -> List.of(first, second).iterator());
        health.update();
        assertEquals("Second", health.boss().name);
        assertEquals(-1, health.boss().hp);
        when(bar.isHidden()).thenReturn(false);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED)).thenReturn(0);
        health.update();
        assertEquals("The boss", health.boss().name);
        assertEquals(253, health.boss().hp);
        assertTrue(health.canReplaceNative());
    }
}

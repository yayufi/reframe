package com.outerframe.atlas;

import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Quest;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class QuestPassTest
{
    private final Client client = mock(Client.class);
    private final List<Integer> read = new ArrayList<>();
    private int status = 1;

    private Unlocks.Watched all()
    {
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        // Script status: 2 finished, 1 not started, 0 in progress.
        doAnswer(i -> { read.add((Integer) i.getArguments()[1]); return null; }).when(client).runScript(any(), any());
        when(client.getIntStack()).thenAnswer(i -> new int[]{status});
        Unlocks.Watched watched = new Unlocks.Watched(List.of());
        for (Quest quest : Quest.values()) watched.quests.add(quest);
        return watched;
    }

    @Test public void readsAFewPerTickAndPublishesOnce()
    {
        AtlasService service = new AtlasService();
        service.client = client;
        service.watched = all();
        int total = Quest.values().length, ticks = 0;
        while (service.unlocks == null)
        {
            int before = read.size();
            service.ticks++;
            service.updateUnlocks();
            assertTrue(read.size() - before <= Unlocks.QuestPass.PER_TICK);
            assertTrue(++ticks < 50);
        }
        assertEquals(total, read.size());
        assertEquals(total, service.unlocks.quests.size());
        assertFalse(service.unlocks.quests.containsValue(true));
    }

    @Test public void finishedQuestsAreNeverReadAgain()
    {
        Unlocks.Watched watched = all();
        status = 2;
        Unlocks.QuestPass pass = new Unlocks.QuestPass(watched, null);
        while (!pass.advance(client)) { }
        Unlocks done = Unlocks.capture(client, watched, null, pass);
        assertFalse(done.quests.containsValue(false));
        read.clear();
        Unlocks.QuestPass next = new Unlocks.QuestPass(watched, done);
        assertTrue(next.advance(client));
        assertTrue(read.isEmpty());
        assertEquals(done, Unlocks.capture(client, watched, done, next));
    }

    @Test public void newlyFinishedQuestsAreStillNoticed()
    {
        Unlocks.Watched watched = all();
        status = 0;
        Unlocks.QuestPass pass = new Unlocks.QuestPass(watched, null);
        while (!pass.advance(client)) { }
        Unlocks begun = Unlocks.capture(client, watched, null, pass);
        assertTrue(begun.started.values().stream().allMatch(v -> v));
        assertFalse(begun.quests.containsValue(true));
        status = 2;
        pass = new Unlocks.QuestPass(watched, begun);
        while (!pass.advance(client)) { }
        assertFalse(Unlocks.capture(client, watched, begun, pass).quests.containsValue(false));
    }
}

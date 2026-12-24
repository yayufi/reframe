package com.outerframe.atlas;

import java.awt.EventQueue;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ShortestPathBridgeTest {
    private static final WorldPoint A = new WorldPoint(3201, 3202, 0);
    private static final WorldPoint B = new WorldPoint(3211, 3207, 2);
    private final PluginManager plugins = mock(PluginManager.class);
    private final Plugin provider = mock(Plugin.class);
    private final ClientThread client = mock(ClientThread.class);
    private final EventBus bus = new EventBus();
    private final Queue<Runnable> pending = new ArrayDeque<>();
    private final List<PluginMessage> messages = new ArrayList<>();
    private final AtomicBoolean wrongThread = new AtomicBoolean();
    private final ShortestPathBridge bridge = new ShortestPathBridge(plugins, bus, client, () -> {
        if (!EventQueue.isDispatchThread()) wrongThread.set(true);
    });

    @Before
    public void setUp() {
        when(provider.getName()).thenReturn("Shortest Path");
        when(plugins.getPlugins()).thenReturn(List.of(provider));
        when(plugins.isPluginActive(provider)).thenReturn(true);
        doAnswer(call -> {
            pending.add(call.getArgument(0));
            return null;
        }).when(client).invoke(any(Runnable.class));
        bus.register(PluginMessage.class, messages::add, 0);
        bridge.start();
    }

    @After
    public void tearDown() throws Exception {
        bridge.stop();
        EventQueue.invokeAndWait(() -> {});
        assertFalse(wrongThread.get());
    }

    private void flush() {
        while (!pending.isEmpty()) pending.remove().run();
    }

    private void ticks(int count) {
        for (int i = 0; i < count; i++) bridge.tick(null);
    }

    private List<String> sent() {
        return messages.stream().map(PluginMessage::getName).collect(Collectors.toList());
    }

    private Object lastId() {
        return messages.get(messages.size() - 1).getData().get("id");
    }

    private void answer(Object id, List<?> points) {
        bus.post(new PluginMessage("shortestpath", "currentTarget",
            Map.of("id", id, "set", !points.isEmpty(), "target", points)));
        flush();
    }

    private void result(Object id, WorldPoint... steps) {
        bus.post(new PluginMessage("shortestpath", "result", Map.of("id", id, "path", List.of(steps),
            "target", B, "reached", true, "start", steps[0], "closest", B)));
    }

    private void startWalking() {
        bridge.route(B);
        flush();
        result(lastId(), A, A.dx(1), A.dx(2), A.dx(3), B);
        bridge.tick(A);
        bridge.tick(A.dx(2));
        assertEquals(2, bridge.line().first);
    }

    private long count(String name) {
        return sent().stream().filter(name::equals).count();
    }

    @Test
    public void runsAndFloorTransfersAdvanceWithoutSearchingOrPainting() {
        startWalking();
        var steps = bridge.line().steps;
        bridge.tick(A.dx(3));
        assertEquals(3, bridge.line().first);
        bridge.tick(null); // loading
        assertEquals(3, bridge.line().first);
        bridge.tick(B);
        assertEquals(4, bridge.line().first);
        assertSame(steps, bridge.line().steps);
        assertEquals(1, count("query"));
        assertEquals(1, count("path"));
        answer(lastId(), List.of());
        assertFalse(bridge.active());
    }

    @Test
    public void detourRequestsOnlyNewGeometryAndCatchesUpToThePlayer() {
        startWalking();
        Runnable clearAction = bridge.clearAction();
        Object original = lastId();
        WorldPoint away = A.dy(4);
        bridge.tick(away);
        assertTrue(bridge.line().steps.isEmpty());
        assertEquals(B, bridge.target());
        assertEquals(List.of("path", "query", "result", "query"), sent());
        Object detour = lastId();
        assertNotEquals(original, detour);
        assertEquals(Map.of("id", detour, "target", B), messages.get(3).getData());
        bridge.tick(away.dx(2));
        result(original, A, B);
        assertTrue(bridge.line().steps.isEmpty());
        result(detour, away, away.dx(1), away.dx(2), B);
        assertEquals(2, bridge.line().first);
        assertEquals(away, bridge.line().steps.get(0));
        assertSame(clearAction, bridge.clearAction());
        for (int i = 0; i < 30; i++) bridge.tick(away.dx(2));
        assertEquals(2, count("query"));
        assertEquals(1, count("path"));
        assertEquals(0, count("clear"));
    }

    @Test
    public void goingBackOrChangingFloorsDoesNotLeaveTheOldLineBehind() {
        startWalking();
        bridge.tick(A.dx(1));
        assertEquals(2, count("query"));
        result(lastId(), A.dx(1), A.dx(2), B);
        assertEquals(A.dx(1), bridge.line().steps.get(0));
        var upstairs = new WorldPoint(A.getX() + 2, A.getY(), 1);
        bridge.tick(upstairs);
        assertTrue(bridge.line().steps.isEmpty());
        assertEquals(2, count("query")); // minimum interval
        bridge.tick(upstairs);
        assertEquals(3, count("query"));
        result(lastId(), upstairs, B);
        assertEquals(List.of(upstairs, B), bridge.line().steps);
    }

    @Test
    public void delayedAnswerFromBeforeAnotherTurnCannotRestoreAnObsoleteLine() {
        startWalking();
        bridge.tick(A.dy(1));
        Object pendingId = lastId();
        bridge.tick(A.dy(2));
        bridge.tick(A.dy(3));
        assertEquals(2, count("query"));
        result(pendingId, A.dy(1), B);
        assertTrue(bridge.line().steps.isEmpty());
        bridge.tick(A.dy(3));
        assertEquals(3, count("query"));
        result(lastId(), A.dy(3), B);
        assertEquals(A.dy(3), bridge.line().steps.get(0));
    }

    @Test
    public void cancelledAndLostQueriesRetryWithoutFloodingAnIdlePlayer() {
        startWalking();
        WorldPoint away = A.dy(3);
        bridge.tick(away);
        bus.post(new PluginMessage("shortestpath", "result", Map.of("id", lastId(), "reason", "CANCELLED")));
        bridge.tick(away);
        assertEquals(2, count("query"));
        for (int i = 0; i < 50; i++) bridge.tick(away);
        assertEquals(3, count("query"));
        bridge.tick(away.dx(1));
        Object unanswered = lastId();
        assertEquals(4, count("query"));
        for (int i = 0; i < 10; i++) bridge.tick(away.dx(1));
        assertEquals(5, count("query"));
        Object latest = lastId();
        result(unanswered, away.dx(1), B);
        assertTrue(bridge.line().steps.isEmpty());
        result(latest, away.dx(1), B);
        assertEquals(List.of(away.dx(1), B), bridge.line().steps);
    }

    @Test
    public void lateDetourCannotUndoClearLogoutOrANewRoute() {
        for (Runnable end : List.<Runnable>of(bridge::clear, bridge::reset, () -> bridge.route(A),
            () -> bus.post(new PluginMessage("shortestpath", "path", Map.of("target", A))))) {
            startWalking();
            bridge.tick(A.dy(1));
            Object id = lastId();
            end.run();
            flush();
            result(id, A.dy(1), B);
            assertTrue(bridge.line().steps.isEmpty());
            assertNotEquals(B, bridge.target());
        }
    }

    @Test
    public void noProviderOrInactiveProviderIsSilentAndStartupDoesNotTouchExistingPaths() {
        bridge.stop();
        ShortestPathBridge none = new ShortestPathBridge(null, bus, client, () -> fail("unexpected callback"));
        none.start();
        none.route(A);
        none.clear();
        none.stop();
        when(plugins.isPluginActive(provider)).thenReturn(false);
        bridge.start();
        assertFalse(bridge.available());
        bridge.route(A);
        bridge.clear();
        assertFalse(bridge.active());
        when(plugins.isPluginActive(provider)).thenReturn(true);
        bus.post(new PluginChanged(provider, true));
        assertTrue(bridge.available());
        ticks(100);
        flush();
        assertTrue(messages.isEmpty());
    }

    @Test
    public void gestureDisplaysOneRouteAndAsksForOnePreviewWithoutOverridingSettings() {
        bridge.route(B);
        assertTrue(bridge.active());
        assertTrue(messages.isEmpty());
        flush();
        assertEquals(List.of("path", "query"), sent());
        assertEquals("shortestpath", messages.get(0).getNamespace());
        assertEquals("shortestpath", messages.get(1).getNamespace());
        assertEquals(Map.of("target", B), messages.get(0).getData());
        Object id = lastId();
        assertEquals(Map.of("target", B, "id", id), messages.get(1).getData());
        List<WorldPoint> steps = new ArrayList<>(List.of(A, B));
        bus.post(new PluginMessage("shortestpath", "result",
            Map.of("id", id, "path", steps, "reached", true, "target", B)));
        steps.clear();
        assertEquals(List.of(A, B), bridge.line().steps);
        assertTrue(bridge.line().reached);
        assertThrows(UnsupportedOperationException.class, () -> bridge.line().steps.clear());
        assertEquals(B, bridge.target());
    }

    @Test
    public void blockedMarkerGetsTheAdjustedPreviewButClearsTheRequestedTile() {
        var adjusted = B.dy(-1);
        bridge.route(B);
        flush();
        var id = lastId();
        bus.post(new PluginMessage("shortestpath", "result", Map.of("id", id, "path", List.of(A, adjusted),
            "target", adjusted, "start", A, "closest", B)));
        assertTrue(bridge.line().steps.isEmpty());
        bus.post(new PluginMessage("shortestpath", "result", Map.of("id", id, "path", List.of(A, adjusted),
            "target", adjusted, "start", A, "closest", adjusted, "reached", true)));
        assertEquals(List.of(A, adjusted), bridge.line().steps);
        assertEquals(B, bridge.target());
        bridge.clearAction().run();
        flush();
        answer(lastId(), List.of(B));
        assertEquals(List.of("path", "query", "result", "result", "getTarget", "currentTarget", "clear"), sent());
    }

    @Test
    public void staleClearActionCannotCancelANewerDestination() {
        bridge.route(A);
        flush();
        Runnable first = bridge.clearAction();
        assertNotNull(first);
        bridge.route(B);
        flush();
        first.run();
        flush();
        assertTrue(bridge.active());
        assertEquals(B, bridge.target());
        assertEquals(List.of("path", "query", "path", "query"), sent());
    }

    @Test
    public void laterClickWinsAndUnrelatedOrMalformedResultsCannotReplaceTheMap() {
        bridge.route(A);
        flush();
        Object older = lastId();
        bridge.route(B);
        flush();
        Object current = lastId();
        assertNotEquals(older, current);
        bus.post(new PluginMessage("shortestpath", "result",
            Map.of("id", older, "path", List.of(A), "target", A)));
        bus.post(new PluginMessage("other", "result",
            Map.of("id", current, "path", List.of(A), "target", B)));
        bus.post(new PluginMessage("shortestpath", "result",
            Map.of("id", current, "path", List.of(A, "x"), "target", B)));
        assertTrue(bridge.line().steps.isEmpty());
        bus.post(new PluginMessage("shortestpath", "result",
            Map.of("id", current, "path", List.of(A), "target", B, "reached", false)));
        assertEquals(List.of(A), bridge.line().steps);
        assertFalse(bridge.line().reached);
        bus.post(new PluginMessage("shortestpath", "path",
            Map.of("target", B, "config", Map.of("postTransports", true))));
        assertEquals(B, bridge.target());
        bus.post(new PluginMessage("shortestpath", "path", Map.of("target", A)));
        assertFalse(bridge.active());
        assertTrue(bridge.line().steps.isEmpty());
    }

    @Test
    public void messagesFromThePreviousRouteCannotCancelAnUnsentClick() {
        for (PluginMessage previous : List.of(new PluginMessage("shortestpath", "path", Map.of("target", A)),
            new PluginMessage("shortestpath", "clear"))) {
            bridge.route(A);
            flush();
            bridge.route(B);
            bus.post(previous);
            messages.clear();
            flush();
            assertEquals(B, bridge.target());
            assertEquals(List.of("path", "query"), sent());
            assertEquals(B, messages.get(0).getData().get("target"));
        }
    }

    @Test
    public void replacingARouteInvalidatesPendingAndLateTargetConfirmations() {
        bridge.route(A);
        flush();
        ticks(5);
        Object oldPoll = lastId();
        bridge.clear();
        flush();
        Object oldClear = lastId();
        // The reply arrived, but its client thread callback has not run yet.
        bus.post(new PluginMessage("shortestpath", "currentTarget",
            Map.of("id", oldClear, "set", true, "target", List.of(A))));
        bridge.route(B);
        flush();
        ticks(5);
        Object currentPoll = lastId();
        answer(oldPoll, List.of());
        answer(oldClear, List.of(A));
        assertEquals(B, bridge.target());
        assertFalse(sent().contains("clear"));
        answer(currentPoll, List.of());
        assertFalse(bridge.active());
    }

    @Test
    public void readOnlyChecksDetectManualChangesAndCompletionWithoutRerouting() {
        for (List<WorldPoint> other : List.of(List.of(B), List.<WorldPoint>of())) {
            messages.clear();
            bridge.route(A);
            flush();
            ticks(4);
            assertEquals(List.of("path", "query"), sent());
            bridge.tick(null);
            assertEquals("getTarget", messages.get(2).getName());
            Object first = lastId();
            answer(first, List.of(A));
            assertTrue(bridge.active());
            ticks(5);
            answer(lastId(), other);
            assertFalse(bridge.active());
            ticks(25);
            assertEquals(List.of("path", "query", "getTarget", "currentTarget",
                "getTarget", "currentTarget"), sent());
        }
    }

    @Test
    public void clearRequiresANewCheckAndAnExactSingleDestination() {
        bridge.route(A);
        flush();
        ticks(5);
        Object old = lastId();
        bridge.clear();
        assertFalse(bridge.active());
        flush();
        Object confirm = lastId();
        assertNotEquals(old, confirm);
        answer(old, List.of(A));
        assertFalse(sent().contains("clear"));
        answer(confirm, List.of(A));
        assertEquals("clear", messages.get(messages.size() - 1).getName());
        bridge.clear();
        flush();
        assertEquals(1, sent().stream().filter("clear"::equals).count());
    }

    @Test
    public void cannotClearSomeoneElsesPathOrOldProviderWithoutTargetApi() {
        for (List<?> targets : List.of(List.of(B), List.of(A, B), List.of(Map.of("point", A)), List.of())) {
            bridge.route(A);
            flush();
            bridge.clear();
            flush();
            answer(lastId(), targets);
            assertFalse(bridge.active());
        }
        bridge.route(A);
        flush();
        bridge.clear();
        flush();
        Object expired = lastId();
        ticks(15);
        answer(expired, List.of(A));
        assertFalse(sent().contains("clear"));
    }

    @Test
    public void stopLogoutAndQueuedClicksDoNotDispatchOrResurrectWork() {
        bridge.route(A);
        bridge.reset();
        flush();
        bridge.route(B);
        bridge.clear();
        flush();
        bridge.route(A);
        bus.post(new PluginChanged(provider, false));
        flush();
        assertFalse(bridge.available());
        bus.post(new PluginChanged(provider, true));
        assertFalse(bridge.active());
        bridge.route(B);
        bridge.stop();
        flush();
        assertTrue(messages.isEmpty());
        assertFalse(bridge.active());
        assertFalse(bridge.available());
    }

    @Test
    public void externalClearCancelsStaleDelayedClearAndCannotRemoveANewerRequest() {
        bridge.route(A);
        flush();
        bridge.clear();
        flush();
        Object old = lastId();
        bus.post(new PluginMessage("shortestpath", "clear"));
        bridge.route(B);
        flush();
        answer(old, List.of(A));
        assertEquals(B, bridge.target());
        assertEquals(1, sent().stream().filter("clear"::equals).count());
    }

    @Test
    public void clearLeavesAnotherPluginsTemporaryOptionsAlone() {
        bridge.route(A);
        flush();
        bridge.clear();
        flush();
        bus.post(new PluginMessage("shortestpath", "currentTarget",
            Map.of("id", lastId(), "set", true, "target", List.of(A), "config", Map.of("postTransports", true))));
        flush();
        assertFalse(bridge.active());
        assertFalse("Global clear would drop temporary overrides", sent().contains("clear"));
    }

    @Test
    public void emptyOverridesStillAllowNormalClear() {
        bridge.route(A);
        flush();
        bridge.clear();
        flush();
        bus.post(new PluginMessage("shortestpath", "currentTarget",
            Map.of("id", lastId(), "set", true, "target", List.of(A), "config", Map.of())));
        flush();
        assertFalse(bridge.active());
        assertEquals(1, count("clear"));
    }
}

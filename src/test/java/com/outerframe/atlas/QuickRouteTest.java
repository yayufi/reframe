package com.outerframe.atlas;

import static org.junit.Assert.*;

import com.outerframe.OuterFrameConfig;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

/** Exercise the real controller and Clear route button while controlling when each search completes. */
public class QuickRouteTest {
    private static final int START = Tiles.pack(3222, 3218, 0);
    private static final WorldPoint A = new WorldPoint(3212, 3424, 0);
    private static final WorldPoint B = new WorldPoint(3200, 3221, 0);

    private static RouteRequest request(int target) {
        return new RouteRequest(START, target, List.of(), List.of(), -1, true, 300_000, true);
    }

    private static Route found(int tile) {
        var step = new Route.Step(Route.Step.Kind.WALK, new int[]{START, tile}, null, null,
            1, new int[0], List.of(), null, Route.Said.NONE);
        return new Route(Route.Outcome.FOUND, List.of(step), 1, tile, tile, false, false, 2);
    }

    @Test
    public void onlySessionTeleportItemsAreKeptUntilLogout() {
        // No profile manager. Bank awareness must work without reading or writing profile keys.
        var feature = new RouteFeature(null, null, null, null, null, null, null);
        feature.routeItemIds = Set.of(563);
        feature.rememberBank(Map.of(563, 20L, 1511, 50L, 12791, 1L));
        assertEquals(Map.of(563, 20L, 12791, 1L), feature.bankItems);
        feature.pouchRunes = Map.of(563, 1L);
        feature.pouchNamed = Map.of("Law rune", 1L);
        feature.lastCarried = Map.of(563, 3L);
        feature.atBank = true;
        feature.clearBankSnapshot();
        assertTrue(feature.bankItems.isEmpty());
        assertTrue(feature.pouchRunes.isEmpty());
        assertTrue(feature.pouchNamed.isEmpty());
        assertTrue(feature.lastCarried.isEmpty());
        assertFalse(feature.atBank);
    }

    @Test
    public void waitingForPlayerCanBeCancelledBeforeLogin() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var screen = new MapScreen(null, new OuterFrameConfig() {}, () -> WorldData.NONE);
            var feature = new RouteFeature(null, null, null, null, null, null, null);
            feature.screens = new MapScreen[]{screen};
            try {
                feature.routeTo(A);
                assertFalse(screen.clearRoute.isVisible());
                assertEquals("Route data isn't ready yet.", screen.view.toast);
                var c = new RouteController(job -> fail("A search was queued with no player"), Runnable::run, null,
                    target -> null, feature::changed, System::currentTimeMillis);
                feature.controller = c;
                feature.routeTo(B);
                assertTrue(screen.clearRoute.isVisible());
                assertEquals("Waiting for your location.", screen.view.toast);
                screen.clearRoute.doClick(0);
                c.playerMoved(START, true);
                assertFalse(screen.clearRoute.isVisible());
                assertEquals(-1, c.target());
            } finally {
                feature.clearRoute();
                screen.stop();
            }
        });
    }

    @Test
    public void latestDestinationWinsAndClearRejectsLateResults() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var screen = new MapScreen(null, new OuterFrameConfig() {}, () -> WorldData.NONE);
            var feature = new RouteFeature(null, null, null, null, null, null, null);
            feature.screens = new MapScreen[]{screen};
            feature.start = START;
            var jobs = new ArrayDeque<Runnable>();
            var c = new RouteController(jobs::add, Runnable::run, null, QuickRouteTest::request,
                feature::changed, System::currentTimeMillis);
            feature.controller = c;
            try {
                int a = RouteFeature.pack(A), b = RouteFeature.pack(B);
                feature.routeTo(A);
                assertTrue(screen.clearRoute.isVisible());
                var first = c.running;
                feature.routeTo(B);
                assertTrue(first.get());
                assertEquals(b, c.target());
                assertEquals(1, jobs.size());
                c.finished(first, a, request(a), true, found(a));
                assertEquals(2, jobs.size());
                assertNull(feature.shown);
                c.finished(c.running, b, request(b), true, found(b));
                assertEquals(b, feature.shown.target);
                assertTrue(screen.clearRoute.isVisible());

                feature.fading.put(b, System.currentTimeMillis());
                feature.routeTo(A);
                assertNull(feature.shown);
                assertTrue(feature.fading.isEmpty());
                var late = c.running;
                screen.clearRoute.doClick(0);
                assertTrue(late.get());
                assertFalse(screen.clearRoute.isVisible());
                assertEquals(-1, c.target());

                // Even for the same destination, an older result cannot revive a cleared route.
                feature.routeTo(A);
                c.finished(late, a, request(a), true, found(a));
                assertNull(feature.shown);
                c.finished(c.running, a, request(a), true, found(a));
                assertEquals(a, feature.shown.target);
                screen.clearRoute.doClick(0);
                assertNull(feature.shown);
                assertNull(feature.drawn);
                assertFalse(screen.clearRoute.isVisible());

                feature.routeTo(B);
                c.finished(c.running, b, request(b), true,
                    new Route(Route.Outcome.NONE, List.of(), 0, b, -1, false, false, 0));
                assertNull(feature.shown);
                assertFalse(screen.clearRoute.isVisible());
                assertEquals("No route from here.", screen.view.toast);
            } finally {
                feature.clearRoute();
                screen.stop();
            }
        });
    }
}

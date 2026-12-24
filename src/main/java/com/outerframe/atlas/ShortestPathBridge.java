package com.outerframe.atlas;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;

/**
 * Optional Shortest Path integration using only RuneLite's event bus.
 * See Shortest Path's docs/Cross-plugin-communication.md (1b9bc43e).
 * Only a click sets a displayed path. Movement consumes the remaining tiles
 * locally or asks for a new read-only preview from the current player tile.
 */
final class ShortestPathBridge {
    private static final String NAMESPACE = "shortestpath";
    private static final int CHECK_TICKS = 5;
    private static final int QUERY_INTERVAL = 2;
    private static final int QUERY_TIMEOUT = 10;
    private final PluginManager plugins;
    private final EventBus bus;
    private final ClientThread clientThread;
    private final Runnable changed;
    private volatile boolean running;
    private volatile Plugin provider;
    private final AtomicReference<Request> request = new AtomicReference<>();

    /** Publish the tiles and progress together. Swing can reuse the projected tiles on each step. */
    static final class Line {
        static final Line EMPTY = new Line(List.of(), 0, false);
        final List<WorldPoint> steps;
        final int first;
        final boolean reached;

        Line(List<WorldPoint> steps, int first, boolean reached) {
            this.steps = steps;
            this.first = first;
            this.reached = reached;
        }

        Line from(WorldPoint player) {
            for (int i = first; i < steps.size(); i++) {
                if (player.equals(steps.get(i))) return i == first ? this : new Line(steps, i, reached);
            }
            return EMPTY; // Never draw a shortcut across a wall, transport or floor.
        }
    }

    /** Replacing the request invalidates all outstanding callbacks in one step. */
    private final class Request {
        final Runnable cancel = () -> clear(this);
        final WorldPoint target;
        volatile Line line = Line.EMPTY;
        volatile boolean clearing;
        volatile boolean sent;
        WorldPoint player, queryPlayer;
        String queryId;
        int queryTicks;
        boolean retried;
        int ticks;
        String checkId;
        boolean checkClears;

        Request(WorldPoint target) {
            this.target = target;
        }
    }

    ShortestPathBridge(PluginManager plugins, EventBus bus, ClientThread clientThread, Runnable changed) {
        this.plugins = plugins;
        this.bus = bus;
        this.clientThread = clientThread;
        this.changed = changed;
    }

    void start() {
        if (running || plugins == null) return;
        running = true;
        bus.register(this);
        for (Plugin plugin : plugins.getPlugins()) {
            if (isProvider(plugin) && plugins.isPluginActive(plugin)) {
                provider = plugin;
                refresh();
                break;
            }
        }
    }

    void stop() {
        if (!running) return;
        running = false;
        bus.unregister(this);
        provider = null;
        request.set(null);
    }

    private static boolean isProvider(Plugin plugin) {
        return plugin != null && "Shortest Path".equals(plugin.getName());
    }

    @Subscribe
    public void onPluginChanged(PluginChanged event) {
        if (!running || !isProvider(event.getPlugin())) return;
        provider = event.isLoaded() ? event.getPlugin() : null;
        request.set(null);
        refresh();
    }

    boolean available() {
        return provider != null;
    }

    boolean active() {
        return target() != null;
    }

    WorldPoint target() {
        Request r = request.get();
        return r == null || r.clearing ? null : r.target;
    }

    Line line() {
        Request r = request.get();
        return r == null || r.clearing ? Line.EMPTY : r.line;
    }

    /** Called only from a player's map gesture. No config override, custom start or automated walking. */
    void route(WorldPoint tile) {
        if (!available() || tile == null || tile.getX() < 0 || tile.getX() >= 16384
            || tile.getY() < 0 || tile.getY() >= 16384 || tile.getPlane() < 0 || tile.getPlane() > 3) return;
        Request r = new Request(tile);
        request.set(r);
        refresh();
        clientThread.invoke(() -> {
            if (!current(r) || r.clearing) return;
            r.sent = true;
            bus.post(new PluginMessage(NAMESPACE, "path", Map.of("target", tile)));
            // A new displayed path cancels queued queries. The display request must go first.
            query(r);
        });
    }

    private void query(Request r) {
        if (!current(r) || r.clearing) return;
        r.queryId = "reframe-" + UUID.randomUUID();
        r.queryPlayer = r.player;
        r.queryTicks = 0;
        bus.post(new PluginMessage(NAMESPACE, "query", Map.of("target", r.target, "id", r.queryId)));
    }

    /** A global clear also removes another plugin's config overrides, so require a fresh match. */
    void clear() {
        clear(request.get());
    }

    /** Stable while a path is calculating and after its preview arrives. */
    Runnable clearAction() {
        Request r = request.get();
        return r == null || r.clearing ? null : r.cancel;
    }

    private void clear(Request r) {
        if (r == null || r.clearing || request.get() != r) return;
        r.clearing = true;
        refresh();
        clientThread.invoke(() -> {
            if (!current(r)) return;
            if (r.sent) check(r, true);
            else request.compareAndSet(r, null);
        });
    }

    /** Forget local state on logout, external replacement or completion. Never clear on shutdown. */
    void reset() {
        if (request.getAndSet(null) != null) refresh();
    }

    /** Client thread. A panned, hidden or slow-to-paint map must not lose movement. */
    void tick(WorldPoint player) {
        Request r = request.get();
        if (r == null || !r.sent) return;
        if (++r.ticks >= CHECK_TICKS) {
            // Older versions without getTarget cannot confirm a safe clear.
            if (r.clearing) {
                if (r.checkClears) request.compareAndSet(r, null);
            } else check(r, false);
        }
        if (r.clearing || player == null || request.get() != r) return;
        r.queryTicks++;
        if (!player.equals(r.player)) {
            r.player = player;
            r.retried = false;
            Line remaining = r.line.from(player);
            if (remaining != r.line) {
                r.line = remaining;
                refresh();
            }
        }
        if (r.line != Line.EMPTY || r.queryTicks < QUERY_INTERVAL) return;
        // A displayed route can cancel pending queries. Allow one outstanding
        // request and at most one retry per stationary tile if an answer is lost.
        if (r.queryId != null && r.queryTicks < QUERY_TIMEOUT) return;
        if (player.equals(r.queryPlayer)) {
            if (r.retried) return;
            r.retried = true;
        }
        query(r);
    }

    private void check(Request r, boolean clear) {
        r.ticks = 0;
        r.checkClears = clear;
        r.checkId = "reframe-check-" + UUID.randomUUID();
        bus.post(new PluginMessage(NAMESPACE, "getTarget", Map.of("id", r.checkId)));
    }

    private boolean current(Request r) {
        Plugin active = provider;
        return request.get() == r && active != null && plugins.isPluginActive(active);
    }

    @Subscribe
    public void onPluginMessage(PluginMessage event) {
        Request r = request.get();
        // Swing can queue a new destination while the client is still delivering the previous path or clear.
        if (r == null || !r.sent || !NAMESPACE.equals(event.getNamespace())) return;
        String name = event.getName();
        Map<String, Object> data = event.getData();
        if ("clear".equals(name)) {
            if (request.compareAndSet(r, null)) refresh();
        } else if (data != null && "path".equals(name)) {
            // Some peers mirror a request with additional display options. Do not echo it.
            if ((data.get("target") != null && !r.target.equals(data.get("target"))) || data.get("start") != null) {
                if (request.compareAndSet(r, null)) refresh();
            }
        } else if (data != null && "result".equals(name) && r.queryId != null && r.queryId.equals(data.get("id"))) {
            receive(r, data);
        } else if (data != null && "currentTarget".equals(name) && data.get("id") != null) {
            clientThread.invoke(() -> confirm(r, data));
        }
    }

    private void confirm(Request r, Map<String, Object> data) {
        if (!current(r) || r.checkId == null || !r.checkId.equals(data.get("id")) || r.clearing != r.checkClears) return;
        r.checkId = null;
        // A collection means alternatives. A structured target can have item requirements.
        // Neither can be a display request we made, even if one tile happens to match.
        if (!Boolean.TRUE.equals(data.get("set")) || !List.of(r.target).equals(data.get("target"))) {
            if (request.compareAndSet(r, null)) refresh();
        } else if (r.checkClears && request.compareAndSet(r, null)) {
            // We never set overrides. A provider-wide clear would discard another plugin's settings.
            Object overrides = data.get("config");
            if (overrides == null || (overrides instanceof Map<?, ?> && ((Map<?, ?>) overrides).isEmpty())) {
                bus.post(new PluginMessage(NAMESPACE, "clear"));
            }
        }
    }

    private void receive(Request r, Map<String, Object> data) {
        if (r.clearing) return;
        if ("CANCELLED".equals(data.get("reason")) || "ERROR".equals(data.get("reason"))) {
            r.queryId = null;
            return;
        }
        if (!(data.get("target") instanceof WorldPoint)) return;
        Object points = data.get("path");
        if (!(points instanceof List<?>)) return;
        List<?> values = (List<?>) points;
        if (values.isEmpty() || !values.stream().allMatch(WorldPoint.class::isInstance)) return;
        // Shortest Path can move a goal off a blocked tile. The private query id
        // was matched above. For a moved goal also check the provider's endpoints.
        // Keep the requested marker as the destination for the guarded clear.
        if (!r.target.equals(data.get("target")) &&
            (!values.get(0).equals(data.get("start")) || !values.get(values.size() - 1).equals(data.get("closest")))) {
            return;
        }
        @SuppressWarnings("unchecked")
        List<WorldPoint> copy = List.copyOf((List<WorldPoint>) values);
        r.queryId = null;
        Line line = new Line(copy, 0, Boolean.TRUE.equals(data.get("reached")));
        // The player may have run several tiles while Shortest Path was searching.
        // If we've left this answer behind, the next tick requests a fresh one.
        if (r.player != null && !r.player.equals(r.queryPlayer)) {
            line = line.from(r.player);
            if (line == Line.EMPTY) return;
        }
        r.line = line;
        refresh();
    }

    private void refresh() {
        if (SwingUtilities.isEventDispatchThread()) {
            changed.run();
        } else {
            SwingUtilities.invokeLater(() -> {
                if (running) changed.run();
            });
        }
    }
}

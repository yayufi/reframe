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
 * See shortestpath/api/PluginMessageHandler.java at Plugin Hub revision 3db1ae8c.
 * The displayed path and the read-only query are separate. Only the latter
 * supplies geometry, so the map is a snapshot, not a stream of reroutes.
 */
final class ShortestPathBridge {
    private static final String NAMESPACE = "shortestpath";
    private static final int CHECK_TICKS = 5;
    private final PluginManager plugins;
    private final EventBus bus;
    private final ClientThread clientThread;
    private final Runnable changed;
    private volatile boolean running;
    private volatile Plugin provider;
    private final AtomicReference<Request> request = new AtomicReference<>();

    /** Replacing the request invalidates all outstanding callbacks in one step. */
    private final class Request {
        final Runnable cancel = () -> clear(this);
        final WorldPoint target;
        final String id = "reframe-" + UUID.randomUUID();
        volatile List<WorldPoint> path = List.of();
        volatile boolean reached;
        volatile boolean clearing;
        volatile boolean sent;
        boolean received;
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

    List<WorldPoint> path() {
        Request r = request.get();
        return r == null || r.clearing ? List.of() : r.path;
    }

    boolean reached() {
        Request r = request.get();
        return r != null && !r.clearing && r.reached;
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
            if (current(r) && !r.clearing) {
                bus.post(new PluginMessage(NAMESPACE, "query", Map.of("target", tile, "id", r.id)));
            }
        });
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

    /** Client thread. Read the current destination only while our own route is displayed. */
    void tick() {
        Request r = request.get();
        if (r != null && r.sent && ++r.ticks >= CHECK_TICKS) {
            // Older versions without getTarget cannot confirm a safe clear.
            if (r.clearing) {
                if (r.checkClears) request.compareAndSet(r, null);
            } else check(r, false);
        }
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
        } else if (data != null && "result".equals(name) && r.id.equals(data.get("id"))) {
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
            bus.post(new PluginMessage(NAMESPACE, "clear"));
        }
    }

    private void receive(Request r, Map<String, Object> data) {
        if (r.clearing || r.received || !(data.get("target") instanceof WorldPoint)) return;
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
        r.received = true;
        r.reached = Boolean.TRUE.equals(data.get("reached"));
        r.path = copy;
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

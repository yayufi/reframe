package com.outerframe.atlas;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import lombok.RequiredArgsConstructor;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.IndexDataBase;
import com.outerframe.atlas.plus.map.MapCatalog;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.callback.ClientThread;

/**
 * One producer owns the decoded regions. Only the bounded capture callbacks below
 * touch RuneLite. No access to game files, external servers or prior map caches.
 */
@RequiredArgsConstructor
final class LocalScene {
    private final Client client;
    private final ClientThread thread;
    private final BooleanSupplier stopped;
    private final Consumer<List<Marker>> onMarkers;
    private final com.google.gson.Gson gson;

    LocalTerrain terrain;
    LocalMapIndex index;
    private Map<Integer, BufferedImage> scenes;

    // LRU retained only while this map service is alive.
    private static <V> Map<Integer,V> bounded(int limit) {
        return new LinkedHashMap<Integer,V>(limit, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<Integer,V> e) {
                return size() > limit;
            }
        };
    }
    private final Map<Integer, LocalTerrain.Region> ground = bounded(100);
    private final Map<Integer, Map<Integer,List<LocalScenery.Location>>> props = bounded(40);
    private final Map<Integer, LocalScenery.Definition> objects = new HashMap<>();
    private final Set<Integer> registered = new HashSet<>();
    private final Set<Integer> absent = new HashSet<>();

    /** Each client callback yields after its slice. The rendering worker alone waits. */
    private void capture(BooleanSupplier slice) throws Exception {
        if (stopped.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new InterruptedException();
        CompletableFuture<Void> done = new CompletableFuture<>();
        thread.invokeLater(() -> {
            if (done.isDone() || stopped.getAsBoolean()) {
                done.cancel(false);
                return true;
            }
            try {
                if (!slice.getAsBoolean()) return false;
                done.complete(null);
            } catch (RuntimeException failure) {
                done.completeExceptionally(failure);
            }
            return true;
        });
        try {
            done.get(20, TimeUnit.SECONDS);
        } finally {
            done.cancel(false);
        }
    }

    private static final long SLICE_NANOS = 1_600_000L;
    private static final int STARTUP_FILES = 600;

    @RequiredArgsConstructor
    private static final class Group {
        final int archive, group;
        final Map<Integer,byte[]> data = new HashMap<>();
        int[] ids;
        int next;
    }

    /** One resumable client task shares its time and file budget across all groups. */
    private final class Startup implements BooleanSupplier {
        final Group underlays = new Group(2, 1), overlays = new Group(2, 4), textures = new Group(9, 0);
        final Group details = new Group(19, 0), composites = new Group(19, 1), areas = new Group(2, 35);
        final Group[] groups;
        Startup(boolean fallback) {
            groups = fallback ? new Group[]{underlays, overlays, textures} : new Group[]{details, composites, areas};
            if (!fallback) nextSprite = -1;
            else names = Map.of();
        }
        final Map<Integer,BufferedImage> sprites = new HashMap<>();
        Map<Integer,String> names;
        int nextSprite, nextGroup;

        @Override public boolean getAsBoolean() {
            long until = System.nanoTime() + SLICE_NANOS;
            if (client.getGameState().getState() < GameState.LOGIN_SCREEN.getState()) return false;
            int budget = STARTUP_FILES;
            if (names == null) {
                names = LocalMapIndex.keyNames(client);
                if (System.nanoTime() >= until) return false;
            }
            if (nextSprite >= 0) {
                var source = client.getMapScene();
                if (source == null || source.length == 0) return false;
                while (nextSprite < source.length) {
                    if (budget == 0 || System.nanoTime() >= until) return false;
                    int first = nextSprite;
                    nextSprite = Math.min(source.length, first + Math.min(8, budget));
                    var batch = LocalScenery.snapshot(Arrays.copyOfRange(source, first, nextSprite));
                    batch.forEach((id, image) -> sprites.put(first + id, image));
                    budget -= nextSprite - first;
                }
                nextSprite = -1;
            }
            while (nextGroup < groups.length) {
                if (budget == 0 || System.nanoTime() >= until) return false;
                Group item = groups[nextGroup];
                IndexDataBase db = client.getIndex(item.archive);
                if (item.ids == null && db != null) item.ids = db.getFileIds(item.group);
                if (db == null || item.ids == null || item.ids.length == 0) {
                    // Only the short texture palette is optional. Floors have fallback swatches.
                    if (item != textures) {
                        item.ids = null;
                        return false;
                    }
                } else {
                    while (item.next < item.ids.length) {
                        if (budget == 0 || System.nanoTime() >= until) return false;
                        int id = item.ids[item.next];
                        byte[] bytes = db.loadData(item.group, id);
                        if (item == textures) {
                            if (bytes != null && bytes.length >= 4) item.data.put(id, Arrays.copyOf(bytes, 4));
                        } else {
                            if (bytes == null) return false;
                            item.data.put(id, bytes.clone());
                        }
                        item.next++;
                        budget--;
                    }
                }
                nextGroup++;
            }
            return true;
        }
    }

    void open() throws Exception {
        var startup = new Startup(false);
        capture(startup);
        index = LocalMapIndex.decode(startup.details.data, startup.composites.data, startup.areas.data,
            startup.names, MapCatalog.load(gson));
    }

    @RequiredArgsConstructor
    static final class Marker {
        final WorldPoint point;
        final int element;
        final String name;
    }

    @RequiredArgsConstructor
    private static final class Zone {
        final int x, y, worldX, worldY, plane;
        int id() { return ((worldX >> 6) << 8) | (worldY >> 6); }
        int chunk() { return ((worldX >> 3) & 7) * 8 + ((worldY >> 3) & 7); }
    }

    /** A null file from a present archive means pending. Only sparse holes are permanent. */
    private void load(Set<Integer> ids, Set<Integer> detailed) throws Exception {
        Map<Integer,byte[]> floors = new HashMap<>(), locations = new HashMap<>();
        var remaining = new ArrayList<Integer>();
        for (int id : ids) {
            if (absent.contains(id)) continue;
            // Touch both LRUs even on a partial hit. Neither cached half can
            // then fall out while we add the other regions in this batch.
            boolean floor = ground.get(id) != null;
            boolean scenery = !detailed.contains(id) || props.get(id) != null;
            if (!floor || !scenery) remaining.add(id);
        }
        if (!remaining.isEmpty()) capture(new BooleanSupplier() {
            int current;
            public boolean getAsBoolean() {
                long until = System.nanoTime() + SLICE_NANOS;
                IndexDataBase db = client.getIndex(5);
                if (db == null) return false;
                for (int i = 0; current < remaining.size() && i < 12; i++) {
                    int id = remaining.get(current++);
                    int[] files;
                    try {
                        files = db.getFileIds(id);
                    } catch (IndexOutOfBoundsException | NullPointerException e) {
                        files = null; // A gap in the sparse map index.
                    }
                    if (files == null || files.length == 0) {
                        absent.add(id);
                    } else {
                        if (!ground.containsKey(id)) floors.put(id, db.loadData(id, 0));
                        if (detailed.contains(id) && !props.containsKey(id)) {
                            locations.put(id, files.length > 1 ? db.loadData(id, 1) : new byte[]{0});
                        }
                    }
                    if (System.nanoTime() >= until) break;
                }
                return current >= remaining.size();
            }
        });
        for (var entry : floors.entrySet()) {
            if (entry.getValue() != null) ground.put(entry.getKey(), LocalTerrain.decode(entry.getValue()));
        }
        for (var entry : locations.entrySet()) {
            if (entry.getValue() != null) props.put(entry.getKey(), LocalScenery.decode(entry.getValue()));
        }

        // Decode on the worker, then capture each new object definition only once
        // for the combined visible set. Unavailable definitions retry next frame.
        Set<Integer> definitions = new LinkedHashSet<>();
        for (int id : detailed) {
            var chunks = props.get(id);
            if (chunks == null || registered.contains(id)) continue;
            for (var chunk : chunks.values()) {
                for (var p : chunk) if (!objects.containsKey(p.id)) definitions.add(p.id);
            }
        }
        if (!definitions.isEmpty()) {
            var it = definitions.iterator();
            capture(() -> {
                long until = System.nanoTime() + SLICE_NANOS;
                for (int n = 0; it.hasNext() && n < 300; n++) {
                    int id = it.next();
                    var obj = client.getObjectDefinition(id);
                    if (obj != null) objects.put(id, new LocalScenery.Definition(obj));
                    if (System.nanoTime() >= until) break;
                }
                return !it.hasNext();
            });
        }
        List<Marker> markers = new ArrayList<>();
        for (int id : detailed) {
            var groups = props.get(id);
            if (groups == null || registered.contains(id)) continue;
            int start = markers.size();
            boolean complete = true;
            for (var chunk : groups.values()) {
                for (var p : chunk) {
                    var def = objects.get(p.id);
                    if (def == null) {
                        complete = false;
                        continue;
                    }
                    if (def.element < 0) continue;
                    var at = new WorldPoint((id >> 8) * 64 + p.x, (id & 255) * 64 + p.y, p.plane);
                    markers.add(new Marker(at, def.element, def.name));
                }
            }
            if (complete) registered.add(id);
            else markers.subList(start, markers.size()).clear();
        }
        if (!markers.isEmpty()) SwingUtilities.invokeLater(() -> {
            if (!stopped.getAsBoolean()) onMarkers.accept(markers);
        });
    }

    @RequiredArgsConstructor
    static final class Result {
        final BufferedImage image;
        final boolean complete;
    }

    @RequiredArgsConstructor
    private static final class Page {
        final TileCache.Key key;
        final List<Zone> zones = new ArrayList<>();
        final Set<Integer> ids = new LinkedHashSet<>();
        final Set<Integer> detailed = new LinkedHashSet<>();
    }

    private Page plan(TileCache.Key key) {
        int width = TileCache.TILE_SIZE >> key.zoom;
        int originX = key.x * width, originY = key.y * width;
        Page page = new Page(key);
        for (int x = -8; x < width + 8; x += 8) {
            for (int y = -8; y < width + 8; y += 8) {
                int[] src = index.source(key.map, originX+x, originY+y, key.plane);
                if (src == null || src[2] > 3) continue;
                var zone = new Zone(x, y, src[0], src[1], src[2]);
                page.ids.add(zone.id());
                if (x < width && y >= 0) {
                    page.zones.add(zone);
                    if (key.zoom >= 1) page.detailed.add(zone.id());
                }
            }
        }
        return page;
    }

    Result render(TileCache.Key key) throws Exception {
        return renderBatch(Collections.singletonList(key)).get(0);
    }

    /** Batch the union of actual page footprints, never the rectangle between them. */
    List<Result> renderBatch(List<TileCache.Key> keys) throws Exception {
        if (terrain == null) {
            var fallback = new Startup(true);
            capture(fallback);
            scenes = fallback.sprites;
            terrain = LocalTerrain.palette(fallback.underlays.data, fallback.overlays.data, fallback.textures.data);
        }
        List<Result> results = new ArrayList<>(keys.size());
        var pages = new ArrayList<Page>();
        var ids = new LinkedHashSet<Integer>();
        var detailed = new LinkedHashSet<Integer>();
        for (var key : keys) {
            if (stopped.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new InterruptedException();
            var page = plan(key);
            // Keep scattered requests below the LRU limits, even if callers mix zoom levels.
            if (!pages.isEmpty() && (pages.size() == 12 || ids.size() + page.ids.size() > 96
                    || detailed.size() + page.detailed.size() > 40)) {
                renderPages(pages, ids, detailed, results);
                pages.clear();
                ids.clear();
                detailed.clear();
            }
            pages.add(page);
            if (!page.zones.isEmpty()) {
                ids.addAll(page.ids);
                detailed.addAll(page.detailed);
            }
        }
        if (!pages.isEmpty()) renderPages(pages, ids, detailed, results);
        return results;
    }

    private void renderPages(List<Page> pages, Set<Integer> ids, Set<Integer> detailed,
                             List<Result> results) throws Exception {
        load(ids, detailed);
        for (Page page : pages) {
            if (stopped.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new InterruptedException();
            results.add(paint(page));
        }
    }

    private Result paint(Page page) {
        List<Zone> zones = page.zones;
        if (zones.isEmpty()) return new Result(null, true);
        var key = page.key;
        int factor = 1 << key.zoom;
        int width = TileCache.TILE_SIZE / factor;
        // An unresolved file affects only pages that need it, never the other results.
        boolean complete = true;
        for (int id : page.ids) {
            if (absent.contains(id)) continue;
            if (!ground.containsKey(id) || page.detailed.contains(id)
                    && (!props.containsKey(id) || !registered.contains(id))) {
                complete = false;
                break;
            }
        }
        var image = new BufferedImage(256, 256,
            key.plane == 0 ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        boolean hasGround = false;
        try {
            if (key.plane == 0) {
                g.setColor(MapView.BACKGROUND);
                g.fillRect(0, 0, 256, 256);
            }
            for (Zone zone : zones) {
                if (zone.x < 0 || zone.y >= width || ground.get(zone.id()) == null) continue;
                hasGround = true;
                for (int x = 0; x < 8; x++) {
                    for (int y = 0; y < 8; y++) {
                        terrain.paint(image, (zone.x+x)*factor, 256-(zone.y+y+1)*factor, factor,
                            zone.worldX+x, zone.worldY+y, zone.plane, ground);
                    }
                }
            }
            if (!page.detailed.isEmpty() && hasGround) {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                for (Zone zone : zones) objects(g, zone, factor, false);
                for (Zone zone : zones) objects(g, zone, factor, true);
            }
        } finally {
            g.dispose();
        }
        return new Result(hasGround ? image : null, complete);
    }

    private void objects(Graphics2D g, Zone zone, int factor, boolean decorations) {
        var region = ground.get(zone.id());
        var groups = props.get(zone.id());
        if (region == null || groups == null) return;
        var items = groups.get(zone.chunk());
        if (items == null) return;
        for (var p : items) {
            var def = objects.get(p.id);
            if (def == null || !LocalScenery.draws(p, zone.plane, region)) continue;
            int x = (zone.x + (p.x & 7)) * factor;
            int y = 256 - (zone.y + (p.y & 7) + 1) * factor;
            LocalScenery.draw(g, p, def, scenes, x, y, factor, decorations);
        }
    }
}

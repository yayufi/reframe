package com.outerframe.atlas;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.util.Filepath;

/** In-memory map pages. A single producer paints the viewport centre first. */
@Slf4j
class TileCache {
    static final int TILE_SIZE = 256, MIN_ZOOM = 0, MAX_ZOOM = 3;
    static final int MAX_TILES = 384;

    @RequiredArgsConstructor @EqualsAndHashCode
    static class Key {
        final int map, zoom, plane, x, y;
    }

    private final LocalScene renderer;
    private PlusTerrain pictures;

    boolean hasPictures(BaseMap map) {
        return pictures != null && pictures.handles(map);
    }

    boolean paintPictures(java.awt.Graphics2D g, MapView view) {
        return pictures != null && pictures.paint(g, view);
    }
    private final ExecutorService worker;
    private final Runnable repaint;
    private final Map<Key,BufferedImage> memory = new LinkedHashMap<>(128, .75f, true);
    private final Set<Key> blank = new HashSet<>();
    private final Map<Key,Long> incomplete = new HashMap<>();
    private final Deque<Key> pending = new ArrayDeque<>();
    private final Map<Object,Integer> views = new IdentityHashMap<>();
    private final Timer retry;
    private Timer openingRetry;
    private boolean running;
    private Key painting;
    private int capacity = 64;
    private Runnable icons = () -> {};
    private Runnable error = () -> {};
    private volatile boolean stopped;
    volatile String version;

    TileCache(Client client, ClientThread thread, ExecutorService worker, Runnable repaint, com.google.gson.Gson gson) {
        this.worker = worker;
        this.repaint = repaint;
        renderer = new LocalScene(client, thread, () -> stopped, this::markers, gson);
        retry = new Timer(1250, e -> { if (!stopped) repaint.run(); });
        retry.setRepeats(false);
    }

    void setIconListener(Runnable r) { icons = r; }
    void setErrorListener(Runnable r) { error = r; }

    void start(Consumer<LocalMapIndex> ready) {
        start(ready, 0);
    }

    private void start(Consumer<LocalMapIndex> ready, int attempt) {
        var packs = CompletableFuture.supplyAsync(() -> {
            try {
                return PackedMapTiles.open();
            } catch (IOException | RuntimeException ex) {
                log.warn("Cannot read bundled map, using the game cache", ex);
                return null;
            }
        }, worker);
        execute(worker, () -> {
            try {
                renderer.open();
                var source = packs.get();
                SwingUtilities.invokeLater(() -> {
                    if (!stopped) {
                        if (source != null) {
                            pictures = new PlusTerrain(source, renderer.index.catalog, worker, repaint);
                        }
                        version = "local";
                        ready.accept(renderer.index);
                    }
                });
            } catch (Exception ex) {
                if (stopped) return;
                SwingUtilities.invokeLater(() -> {
                    if (stopped) return;
                    // A slow game cache can still be warming up at login. Only
                    // retry timeouts, never malformed or incompatible archives.
                    if (ex instanceof TimeoutException && attempt < 2) {
                        openingRetry = new Timer(1500 * (attempt + 1), event -> {
                            if (!stopped) start(ready, attempt + 1);
                        });
                        openingRetry.setRepeats(false);
                        openingRetry.start();
                    } else {
                        log.warn("Could not read local map definitions", ex);
                        error.run();
                    }
                });
            }
        });
    }

    private void markers(List<LocalScene.Marker> additions) {
        boolean changed = false;
        for (var m : additions) {
            changed |= renderer.index.addIcon(m.point, m.element, m.name) != null;
        }
        if (changed) icons.run();
    }

    static int tileIndex(double world, int zoom) { return (int) Math.floor(world / worldPerTile(zoom)); }
    static double worldPerTile(int zoom) { return TILE_SIZE / Math.pow(2, zoom); }
    static int need(int count) { return count + count / 2 + 16; }
    synchronized boolean fits(Object view, int count) { return need(count) <= MAX_TILES; }

    synchronized void beginFrame(Object view, int count) {
        views.put(view, need(count));
        capacity = Math.min(MAX_TILES, Math.max(64, views.values().stream().mapToInt(Integer::intValue).sum()));
        pending.clear();
    }

    synchronized void closed(Object view) {
        views.remove(view);
        if (views.isEmpty()) {
            pending.clear();
            capacity = 64;
            if (pictures != null) pictures.hide();
            trim();
        }
    }

    private void trim() {
        while (memory.size() > capacity) memory.remove(memory.keySet().iterator().next());
        if (blank.size() > 4096) blank.clear();
        if (incomplete.size() > 512) incomplete.clear();
    }

    synchronized BufferedImage peek(Key key) { return memory.get(key); }
    synchronized boolean isMissing(Key key) { return blank.contains(key); }

    synchronized BufferedImage get(Key key) {
        var image = memory.get(key);
        if (stopped || version == null || blank.contains(key) || key.equals(painting)) return image;
        Long at = incomplete.get(key);
        if (at != null && System.nanoTime() < at) {
            if (!retry.isRunning()) retry.start();
        } else if ((image == null || at != null) && !pending.contains(key)) {
            pending.addFirst(key);
        }
        return image;
    }

    synchronized void endFrame() {
        if (!running && !pending.isEmpty() && !stopped) {
            running = true;
            execute(worker, this::drain);
        }
    }

    private void drain() {
        for (;;) {
            Key key;
            synchronized (this) {
                if (stopped || pending.isEmpty()) {
                    running = false;
                    return;
                }
                painting = key = pending.removeFirst();
            }
            LocalScene.Result result;
            try {
                result = renderer.render(key);
            } catch (Exception failure) {
                if (!stopped) log.debug("Waiting for local map data", failure);
                result = new LocalScene.Result(null, false);
            }
            synchronized (this) {
                painting = null;
                if (stopped) return;
                if (result.image != null) memory.put(key, result.image);
                if (result.complete) {
                    incomplete.remove(key);
                    if (result.image == null) blank.add(key);
                } else {
                    incomplete.put(key, System.nanoTime() + TimeUnit.SECONDS.toNanos(1));
                }
                trim();
            }
            repaint.run();
        }
    }

    synchronized void clear() {
        stopped = true;
        version = null;
        if (pictures != null) {
            pictures.close();
            pictures = null;
        }
        retry.stop();
        if (openingRetry != null) openingRetry.stop();
        pending.clear();
        views.clear();
        memory.clear();
        blank.clear();
        incomplete.clear();
    }

    static boolean execute(Executor executor, Runnable task) {
        try {
            executor.execute(task);
            return true;
        } catch (RejectedExecutionException stopped) {
            return false;
        }
    }

    // Legacy house-plan serialization helpers. No terrain or account data are written by the local renderer.
    private static final String PART_SUFFIX = ".part";
    static void writeSafe(Filepath target, byte[] bytes) throws IOException {
        var folder = target.getParent();
        folder.createDirectories();
        var temp = folder.createTempFile(target.getFileName() + ".", PART_SUFFIX);
        try {
            temp.write(bytes);
            try {
                temp.moveTo(target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                temp.moveTo(target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            temp.deleteIfExists();
        }
    }

    static byte[] read(Filepath file) throws IOException {
        try (InputStream in = file.openInputStream()) {
            return in.readAllBytes();
        }
    }

}

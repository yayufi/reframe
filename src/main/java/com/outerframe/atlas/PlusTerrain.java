package com.outerframe.atlas;

import com.outerframe.atlas.plus.map.MapCatalog;
import com.outerframe.atlas.plus.render.MapRenderer;
import com.outerframe.atlas.plus.tiles.TileSource;
import com.outerframe.atlas.plus.view.ViewTransform;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Executor;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.swing.Timer;
import lombok.extern.slf4j.Slf4j;

/**
 * World Map Plus tile loader and renderer hosted inside Reframe's panel.
 * Pictures are included with this build, so no download or external plugin is required.
 */
@Slf4j
final class PlusTerrain implements TileSource {
    private final PackedMapTiles images;
    private final MapCatalog maps;
    private final com.outerframe.atlas.plus.tiles.TileCache cache;
    private final MapRenderer renderer;
    private final Timer settled;
    private final Timer refresh;
    private int lastX, lastY, lastMap = -1, lastLevel, lastPlane, lastWidth, lastHeight;
    private boolean closed;

    PlusTerrain(PackedMapTiles source, LocalMapIndex index, Executor executor, Runnable repaint) {
        this(index.artwork.images(source), index.catalog, executor, repaint);
    }

    PlusTerrain(PackedMapTiles source, MapCatalog maps, Executor executor, Runnable repaint) {
        this.images = source;
        this.maps = maps;
        cache = new com.outerframe.atlas.plus.tiles.TileCache(this, executor, 32L << 20);
        renderer = new MapRenderer(cache);
        // The upstream renderer normally gets a client frame continuously.
        // Swing only needs a refresh while waiting and one idle prefetch trigger.
        refresh = new Timer(16, e -> { if (!closed) repaint.run(); });
        refresh.setRepeats(false);
        settled = new Timer(180, e -> { if (!closed) repaint.run(); });
        settled.setRepeats(false);
    }

    @Override public boolean exists(int id, int x, int y) {
        return images.contains(id, x, y);
    }

    @Override public BufferedImage load(int id, int x, int y) {
        try {
            return images.load(id, x, y);
        } catch (IOException failure) {
            log.warn("Cannot read bundled map square {} / {} / {}", id, x, y, failure);
            return null;
        }
    }

    /** Overview quarters retain the original map bounds and north-up orientation. */
    @Override public BufferedImage overview(int id) {
        if (id < 0 || id % FLOOR_STRIDE != 0 || id / FLOOR_STRIDE > MAX_FLOOR) return null;
        BufferedImage result = null;
        for (int part = 0; part < 4; part++) {
            try (InputStream in = PlusTerrain.class.getResourceAsStream("plus/overview-" + id + "-" + part + ".png")) {
                if (in == null) return null;
                BufferedImage image;
                try (var stream = new MemoryCacheImageInputStream(in)) {
                    var readers = ImageIO.getImageReaders(stream);
                    if (!readers.hasNext()) return null;
                    var reader = readers.next();
                    try {
                        reader.setInput(stream, true, true);
                        image = reader.read(0);
                    } finally {
                        reader.dispose();
                    }
                }
                if (image == null) return null;
                int width = image.getWidth(), height = image.getHeight();
                if (result == null) result = new BufferedImage(width * 2, height * 2, BufferedImage.TYPE_INT_RGB);
                if (width * 2 != result.getWidth() || height * 2 != result.getHeight()) return null;
                Graphics2D canvas = result.createGraphics();
                try {
                    canvas.drawImage(image, part % 2 * width, part / 2 * height, null);
                } finally {
                    canvas.dispose();
                }
            } catch (IOException e) {
                log.debug("Cannot read overview {}", id, e);
                return null;
            }
        }
        return result;
    }

    boolean handles(BaseMap map) {
        if (closed || map == null || map.id < 0) return false;
        var match = maps.byId(map.id);
        return match != null && map.name.equals(match.getName());
    }

    boolean paint(Graphics2D g, MapView view) {
        var m = maps.byId(view.map.id);
        if (m == null) return false;
        // Prefer current game data if a new room is outside this edition of the atlas.
        int x = (int)Math.floor(view.centerX), y = (int)Math.floor(view.centerY);
        if (view.zoom >= 0 && view.targetZoom >= 0 && m.isStandard() && !m.contains(x, y)
            && view.maps != null && view.maps.local != null
            && view.maps.local.source(view.map.id, x, y, view.plane) != null) {
            hide();
            return false;
        }
        var state = new ViewTransform(view.centerX, view.centerY, view.scale(), 0, 0, view.width(), view.height());
        renderer.paint(g, state, m, view.plane);
        view.drawnTiles = renderer.imagesDrawn();
        view.whole = renderer.complete() && !view.moving && view.zoom == view.targetZoom;
        if (!renderer.complete() && !refresh.isRunning()) refresh.start();
        int z = (int)Math.round(view.zoom * 1000);
        if (view.moving || x != lastX || y != lastY || lastLevel != z || view.map.id != lastMap
            || lastPlane != view.plane || view.width() != lastWidth || view.height() != lastHeight) {
            lastMap = view.map.id;
            lastX = x;
            lastY = y;
            lastLevel = z;
            lastPlane = view.plane;
            lastWidth = view.width();
            lastHeight = view.height();
            settled.restart();
        }
        return true;
    }

    void hide() {
        refresh.stop();
        settled.stop();
        cache.endView();
        lastMap = -1;
    }

    void close() {
        closed = true;
        hide();
        cache.close();
    }
}

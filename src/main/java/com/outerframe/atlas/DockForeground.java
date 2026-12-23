package com.outerframe.atlas;

import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.Rectangle;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.BitSet;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JWindow;
import net.runelite.api.BufferProvider;
import net.runelite.api.Client;
import net.runelite.api.Menu;
import net.runelite.client.ui.overlay.OverlayManager;

/**
 * The dock lives in an owned Swing window. A RuneLite overlay priority alone can't bring
 * the game canvas in front of that window. Expose the canvas where the HUD covers the
 * dock, so the real overlays receive the real mouse events, including Alt drags.
 *
 * One instance per placement. The game thread compares the early and late passes of
 * the same frame. The EDT consumes only changed outlines and owns the native window.
 */
final class DockForeground {
    private static final int CELL = 4;
    private final JWindow window;
    private final Dimension size;
    private final Rectangle dock;
    private final OverlayManager overlays;
    private final int columns;
    private final BitSet cells = new BitSet();
    private final AtomicBoolean pending = new AtomicBoolean();
    private volatile BitSet requested = new BitSet();
    private volatile boolean supported;
    private boolean shaped, closed;

    private int[] before;
    private int[] frame;
    private int stride;
    private boolean started;
    private BufferedImage fallback;
    private boolean hasFallback;

    DockForeground(JWindow window, Dimension size, Rectangle dock, OverlayManager overlays) {
        this.window = window;
        this.size = size;
        this.dock = dock;
        this.overlays = overlays;
        columns = (dock.width + CELL - 1) / CELL;
        GraphicsConfiguration gc = window.getGraphicsConfiguration();
        supported = gc != null && gc.getDevice().isWindowTranslucencySupported(
            GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT);
    }

    boolean fits(Rectangle panel) {
        return panel.width == size.width && panel.height == size.height;
    }

    void clear() {
        closed = true;
        if (shaped) window.setShape(null);
    }

    void begin(Client client) {
        started = true;
        BufferProvider buffer = client.getBufferProvider();
        if (buffer == null || dock.x + dock.width > buffer.getWidth() || dock.y + dock.height > buffer.getHeight()) {
            frame = null;
            return;
        }
        stride = buffer.getWidth();
        frame = buffer.getPixels();
        if (frame == null || frame.length < (long) stride * (dock.y + dock.height)) {
            frame = null;
            return;
        }
        if (before == null) before = new int[dock.width * dock.height];
        for (int y = 0; y < dock.height; y++) {
            System.arraycopy(frame, (dock.y + y) * stride + dock.x, before, y * dock.width, dock.width);
        }
    }

    void finish(Client client) {
        if (!started) return;
        started = false;
        BufferProvider buffer = client.getBufferProvider();
        if (buffer == null || buffer.getPixels() != frame || buffer.getWidth() != stride) frame = null;
        if (supported) {
            cells.clear();
            // Transparent gaps inside a draggable panel must remain part of its hit area.
            overlays.anyMatch(item -> {
                if (item.isMovable()) cover(item.getBounds());
                return false;
            });
            if (client.isMenuOpen()) {
                Menu menu = client.getMenu();
                if (menu != null) cover(new Rectangle(menu.getMenuX(), menu.getMenuY(), menu.getMenuWidth(), menu.getMenuHeight()));
            }
            if (frame != null) coverChanges();
            if (!cells.equals(requested)) {
                requested = (BitSet) cells.clone();
                if (pending.compareAndSet(false, true)) EventQueue.invokeLater(this::apply);
            }
        } else if (frame != null && updateFallback() && pending.compareAndSet(false, true)) {
            EventQueue.invokeLater(() -> {
                pending.set(false);
                if (!closed) window.repaint();
            });
        }
        frame = null;
    }

    private void cover(Rectangle bounds) {
        if (bounds == null || !dock.intersects(bounds)) return;
        int left = Math.max(0, bounds.x - dock.x) / CELL;
        int right = (Math.min(dock.width, bounds.x + bounds.width - dock.x) + CELL - 1) / CELL;
        int top = Math.max(0, bounds.y - dock.y) / CELL;
        int bottom = Math.min(dock.height, bounds.y + bounds.height - dock.y);
        for (int row = top; row * CELL < bottom; row++) {
            cells.set(row * columns + left, row * columns + right);
        }
    }

    // The game and RuneLite can both draw tooltips without reporting any bounds.
    // Compare only the dock. Skip unchanged scanlines and already covered cells.
    private void coverChanges() {
        for (int y = 0; y < dock.height; y++) {
            int a = y * dock.width, b = (dock.y + y) * stride + dock.x;
            int row = y / CELL * columns;
            int x = 0;
            while (x < dock.width) {
                int offset = Arrays.mismatch(before, a + x, a + dock.width, frame, b + x, b + dock.width);
                if (offset < 0) break;
                int cell = row + (x + offset) / CELL;
                cells.set(cell);
                x = (cells.nextClearBit(cell) - row) * CELL;
            }
        }
    }

    private void apply() {
        pending.set(false);
        if (closed || !supported) return;
        BitSet holes = requested;
        try {
            if (holes.isEmpty()) {
                if (shaped) window.setShape(null);
                shaped = false;
                return;
            }
            // Round outward in AWT coordinates. A second HiDPI conversion here would
            // double-scale the outline on a high resolution monitor.
            Path2D path = new Path2D.Double();
            double sx = (double) size.width / dock.width, sy = (double) size.height / dock.height;
            for (int i = holes.nextSetBit(0); i >= 0; ) {
                int row = i / columns;
                int end = Math.min((row + 1) * columns, holes.nextClearBit(i));
                int x = (int) Math.floor((i % columns) * CELL * sx);
                int y = (int) Math.floor(row * CELL * sy);
                int right = (int) Math.ceil((end - row * columns) * CELL * sx);
                int bottom = (int) Math.ceil((row + 1) * CELL * sy);
                path.append(new Rectangle(x, y, right - x, bottom - y), false);
                i = holes.nextSetBit(end);
            }
            Area shape = new Area(new Rectangle(size));
            shape.subtract(new Area(path));
            window.setShape(shape);
            shaped = true;
        } catch (UnsupportedOperationException ex) {
            supported = false;
            if (shaped) window.setShape(null);
            shaped = false;
        }
    }

    // Desktops without shaped windows can still show the foreground. Composite the
    // changed pixels on the display only, never into next frame's dock image.
    private synchronized boolean updateFallback() {
        boolean dirty = false, visible = false;
        for (int y = 0; y < dock.height; y++) {
            int a = y * dock.width, b = (dock.y + y) * stride + dock.x;
            boolean changed = Arrays.mismatch(before, a, a + dock.width, frame, b, b + dock.width) >= 0;
            if (!changed && !hasFallback) continue;
            visible |= changed;
            if (fallback == null) fallback = new BufferedImage(dock.width, dock.height, BufferedImage.TYPE_INT_ARGB);
            int[] dst = ((DataBufferInt) fallback.getRaster().getDataBuffer()).getData();
            for (int x = 0; x < dock.width; x++) {
                int pixel = frame[b + x];
                int value = pixel == before[a + x] ? 0 : pixel | 0xff000000;
                if (dst[a + x] != value) {
                    dst[a + x] = value;
                    dirty = true;
                }
            }
        }
        hasFallback = visible;
        return dirty;
    }

    synchronized void paintFallback(Graphics2D g) {
        if (hasFallback) g.drawImage(fallback, 0, 0, size.width, size.height, null);
    }
}

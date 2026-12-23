package com.outerframe.atlas;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.function.BiConsumer;
import javax.swing.JComponent;
import javax.swing.JWindow;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayManager;

/**
 * RuneLite captures the game canvas, while the interactive panel lives in a separate window.
 * Paint Swing once at device resolution and cache just the panel at the game canvas scale.
 * The game thread never enters Swing or rescales the image.
 */
final class MapPanelOverlay extends Overlay {
    private final Client client;
    private OverlayManager overlays;
    private DockForeground foreground;

    // Only the EDT writes these. The renderer reads the placement and front buffer under the lock.
    private Dimension canvas;
    private Rectangle target;
    private BufferedImage front;
    private BufferedImage back;
    private BufferedImage display;

    MapPanelOverlay(Client client) {
        this.client = client;
        // Observe the final HUD pass without painting over RuneLite's tooltips.
        setPosition(OverlayPosition.TOOLTIP);
        setPriority(PRIORITY_LOW);
        setLayer(OverlayLayer.ALWAYS_ON_TOP);
        setMovable(false);
        setSnappable(false);
    }

    void attach(OverlayManager manager) {
        overlays = manager;
    }

    boolean place(Rectangle view, Dimension logical, Rectangle panel) {
        return place(view, logical, panel, null);
    }

    /** Reuse the existing image when only the position changes, even if the window never repaints. */
    synchronized boolean place(Rectangle view, Dimension logical, Rectangle panel, JWindow window) {
        Rectangle relative = new Rectangle(panel);
        relative.translate(-view.x, -view.y);
        Rectangle next = MapPlacement.physical(relative, view.getSize(), new Rectangle(logical));
        if (next == null) {
            clear();
            return false;
        }
        if (!next.equals(target) || !logical.equals(canvas) || foreground != null && !foreground.fits(panel)) {
            if (foreground != null) foreground.clear();
            foreground = window != null && overlays != null
                ? new DockForeground(window, panel.getSize(), next, overlays) : null;
        }
        boolean resize = target == null || target.width != next.width || target.height != next.height;
        if (resize) front = back = null;
        canvas = new Dimension(logical);
        target = next;
        return resize;
    }

    synchronized void clear() {
        if (foreground != null) foreground.clear();
        foreground = null;
        target = null;
        canvas = null;
        front = back = display = null;
    }

    /** A JLayer receives even the small repaints of individual map controls. EDT only. */
    void paint(Graphics g, JComponent layer, BiConsumer<Graphics, JComponent> painter) {
        Rectangle bounds = target;
        if (bounds == null || !(g instanceof Graphics2D) || layer.getWidth() <= 0 || layer.getHeight() <= 0) {
            painter.accept(g, layer);
            return;
        }

        Graphics2D screen = (Graphics2D) g;
        AffineTransform transform = screen.getTransform();
        double sx = transform.getScaleX(), sy = transform.getScaleY();
        if (sx <= 0 || sy <= 0 || transform.getShearX() != 0 || transform.getShearY() != 0) {
            painter.accept(g, layer);
            return;
        }
        int width = (int) Math.ceil(layer.getWidth() * sx);
        int height = (int) Math.ceil(layer.getHeight() * sy);
        boolean fresh = display == null || display.getWidth() != width || display.getHeight() != height;
        if (fresh) display = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);

        Graphics2D buffer = display.createGraphics();
        try {
            // The last row or column can lie beyond a fractional desktop pixel boundary.
            if (fresh) {
                buffer.setColor(GameSkin.FRAME_EDGE);
                buffer.drawRect(0, 0, width - 1, height - 1);
            }
            buffer.setRenderingHints(screen.getRenderingHints());
            buffer.setFont(screen.getFont());
            buffer.setColor(screen.getColor());
            buffer.scale(sx, sy);
            // Initialize the entire backing image even if the first update is a partial repaint.
            if (!fresh) buffer.setClip(screen.getClip());
            painter.accept(buffer, layer);
        } finally {
            buffer.dispose();
        }
        screen.drawImage(display, AffineTransform.getScaleInstance(1 / sx, 1 / sy), null);
        if (foreground != null) foreground.paintFallback(screen);

        // Prepare the next frame outside the lock. Only swap when the previous copy is no longer in use.
        if (back == null) back = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_RGB);
        Graphics2D copy = back.createGraphics();
        try {
            copy.drawImage(display, 0, 0, bounds.width, bounds.height, null);
        } finally {
            copy.dispose();
        }
        synchronized (this) {
            BufferedImage old = front;
            front = back;
            back = old;
        }
    }

    private boolean current() {
        return target != null && client.getCanvasWidth() == canvas.width && client.getCanvasHeight() == canvas.height;
    }

    synchronized Rectangle dockBounds() {
        return current() ? new Rectangle(target) : null;
    }

    /** Called by the margin overlay before widgets, infoboxes, menus and tooltips. */
    synchronized void paintDock(Graphics2D g) {
        if (front != null && current()) {
            g.drawImage(front, target.x, target.y, null);
            if (foreground != null) foreground.begin(client);
        }
    }

    @Override public Dimension render(Graphics2D g) {
        DockForeground layer;
        synchronized (this) {
            layer = current() ? foreground : null;
        }
        if (layer != null) layer.finish(client);
        return null;
    }
}

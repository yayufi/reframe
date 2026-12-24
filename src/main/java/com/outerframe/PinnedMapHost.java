package com.outerframe;

import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Crosses from the client thread to Swing only when the layout changes.
 * A queued update always consults the latest profile and frame.
 */
public final class PinnedMapHost
{
    // A 765 x 503 canvas can be a native Fixed game, a small resizable
    // window or a Classic frame. The dimensions cannot identify the mode.
    public enum Mode { CLASSIC, MODERN, FIXED }

    public interface Window
    {
        void syncFrame(Rectangle game, Dimension canvas, Mode mode);
        default void syncPanels(Rectangle game, Dimension canvas, Mode mode, PanelLayout panels)
        {
            syncFrame(game, canvas, mode);
        }
        void stop();

        // The client thread reads cached geometry and pixels only.
        default Rectangle dockBounds() { return null; }
        default void paintDock(Graphics2D g) { }
    }

    interface Factory
    {
        Window open() throws Exception;
    }

    private static final Logger LOG = LoggerFactory.getLogger(PinnedMapHost.class);
    private final Factory factory;
    private final AtomicBoolean pending = new AtomicBoolean();
    private final AtomicBoolean reload = new AtomicBoolean();
    private volatile Frame frame;
    private volatile boolean enabled;
    private volatile boolean closed;
    private volatile Window window;
    private boolean failed;

    PinnedMapHost(Factory factory, boolean enabled)
    {
        this.factory = factory;
        this.enabled = enabled;
    }

    boolean enabled()
    {
        return enabled && !closed;
    }

    Rectangle dockBounds()
    {
        Window active = window;
        return enabled() && frame != null && active != null ? active.dockBounds() : null;
    }

    void paintDock(Graphics2D g)
    {
        Window active = window;
        if (enabled() && frame != null && active != null)
        {
            active.paintDock(g);
        }
    }

    void configure(boolean enabled)
    {
        this.enabled = enabled;
        if (!enabled)
        {
            reload.set(true);
        }
        schedule();
    }

    void layoutCanvas(int width, int height, Mode mode, Rectangle floater)
    {
        if (width <= 0 || height <= 0)
        {
            layout(null);
            return;
        }
        int x = 0, y = 0, w = width, h = height;
        if (mode == Mode.MODERN)
        {
            if (floater != null && !floater.isEmpty() && floater.x >= 0 && floater.y >= 0
                && floater.getMaxX() <= width && floater.getMaxY() <= height)
            {
                x = floater.x;
                y = floater.y;
                w = floater.width;
                h = floater.height;
            }
            else
            {
                // During a layout switch the native parent can lag one frame.
                // Use Modern's default inventory and chat insets until it settles.
                w = Math.max(1, width - 215);
                h = Math.max(1, height - 165);
            }
        }
        Frame previous = frame;
        if (previous == null || previous.mode != mode || previous.x != x || previous.y != y
            || previous.width != w || previous.height != h
            || previous.canvasWidth != width || previous.canvasHeight != height)
        {
            layout(new Frame(width, height, x, y, w, h, mode));
        }
    }

    void layout(Frame next)
    {
        if (next != frame)
        {
            frame = next;
            if (enabled)
            {
                schedule();
            }
        }
    }

    void close()
    {
        closed = true;
        if (EventQueue.isDispatchThread())
        {
            stop();
        }
        else
        {
            schedule();
        }
    }

    private void schedule()
    {
        if (pending.compareAndSet(false, true))
        {
            EventQueue.invokeLater(this::sync);
        }
    }

    private void sync()
    {
        pending.set(false);
        boolean restart = reload.getAndSet(false);
        if (closed || !enabled || restart)
        {
            stop();
            failed = false;
        }
        if (closed || !enabled)
        {
            return;
        }
        Frame f = frame;
        try
        {
            if (window == null && f != null && !failed)
            {
                window = factory.open();
            }
            if (window != null)
            {
                Rectangle game = f == null ? null : new Rectangle(f.x, f.y, f.width, f.height);
                Dimension canvas = f == null ? null : new Dimension(f.canvasWidth, f.canvasHeight);
                if (f != null && f.panels != null)
                {
                    window.syncPanels(game, canvas, f.mode, f.panels);
                }
                else
                {
                    window.syncFrame(game, canvas, f == null ? null : f.mode);
                }
            }
        }
        catch (Exception | LinkageError error)
        {
            failed = true;
            stop();
            LOG.warn("Reframe could not open the map. Toggle Enable Reframe's Map to retry.", error);
        }
    }

    private void stop()
    {
        Window old = window;
        window = null;
        if (old != null)
        {
            try
            {
                old.stop();
            }
            catch (RuntimeException | LinkageError error)
            {
                LOG.warn("Reframe could not fully release the map", error);
            }
        }
    }
}

package com.outerframe;

import java.awt.Dimension;
import java.awt.EventQueue;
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
    public interface Window
    {
        void syncFrame(Rectangle game, Dimension canvas);
        void stop();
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
    private Window window;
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

    void configure(boolean enabled)
    {
        this.enabled = enabled;
        if (!enabled)
        {
            reload.set(true);
        }
        schedule();
    }

    void layoutCanvas(int width, int height)
    {
        Frame previous = frame;
        if (previous == null || !previous.fillsCanvas()
            || previous.canvasWidth != width || previous.canvasHeight != height)
        {
            layout(Frame.forCanvas(width, height));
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
                window.syncFrame(f == null ? null : new Rectangle(f.x, f.y, f.width, f.height),
                    f == null ? null : new Dimension(f.canvasWidth, f.canvasHeight));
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

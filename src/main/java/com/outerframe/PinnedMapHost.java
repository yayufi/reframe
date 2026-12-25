package com.outerframe;

import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.Objects;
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
    public enum Mode
    {
        CLASSIC, MODERN, FIXED, FRAMED_MODERN, NATIVE_CLASSIC, LOCKED_SCENE;

        public static boolean framedResizable(Mode mode)
        {
            return mode == FRAMED_MODERN || mode == NATIVE_CLASSIC;
        }

        public static boolean floatingMap(Mode mode)
        {
            return mode == MODERN || framedResizable(mode);
        }
    }

    public interface Window
    {
        void syncFrame(Rectangle game, Dimension canvas, Mode mode);
        void syncLayout(Rectangle game, Dimension canvas, Mode mode, PanelLayout panels, Rectangle floater);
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
    // Publish the game and its native floating area together. A resize can
    // change either one while Swing is still processing the previous frame.
    private static final class Layout
    {
        final Frame frame;
        final Rectangle floater;
        final Mode mode;

        Layout(Frame frame, Rectangle floater, Mode mode)
        {
            this.mode = mode;
            this.frame = frame;
            this.floater = floater == null ? null : new Rectangle(floater);
        }
    }

    private volatile Layout current = new Layout(null, null, null);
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
        return enabled() && current.frame != null && active != null ? active.dockBounds() : null;
    }

    void paintDock(Graphics2D g)
    {
        Window active = window;
        if (enabled() && current.frame != null && active != null)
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

    /** A missing or stale widget during a layout switch should leave the
     * native inventory and chat space clear. All coordinates are logical. */
    public static Rectangle modernArea(Rectangle game, Rectangle floater)
    {
        if (floater != null && !floater.isEmpty() && game.contains(floater))
        {
            return new Rectangle(floater);
        }
        return new Rectangle(game.x, game.y, Math.max(1, game.width - 215), Math.max(1, game.height - 165));
    }

    void layoutCanvas(int width, int height, Mode mode, Rectangle floater)
    {
        if (width <= 0 || height <= 0)
        {
            layout(null);
            return;
        }
        // Keep the whole game for fullscreen, even when only the native floating area changes.
        Frame frame = current.frame;
        if (frame == null || frame.mode != mode || frame.panels != null || frame.outsideHud
            || frame.x != 0 || frame.y != 0 || frame.width != width || frame.height != height
            || frame.canvasWidth != width || frame.canvasHeight != height)
        {
            frame = new Frame(width, height, 0, 0, width, height, mode);
        }
        layout(frame, floater);
    }

    void layout(Frame next)
    {
        layout(next, null);
    }

    void layout(Frame next, Rectangle floater)
    {
        layout(next, floater, next == null ? null : next.mode);
    }

    public static Rectangle classicScene(int x, int y)
    {
        return new Rectangle(x + 4, y + 4, FixedPanels.SCENE_WIDTH, FixedPanels.SCENE_HEIGHT);
    }

    void layoutScene(Frame f, boolean minimized, boolean tall)
    {
        // Transparent chat exposes the world, but only a folded chat frees space for the map.
        int height = f.sceneHeight(false) + (minimized ? FixedPanels.MESSAGE_HEIGHT : 0);
        Layout prev = current;
        boolean same = prev.frame == f && prev.mode == Mode.LOCKED_SCENE && prev.floater.height == height;
        if (f.panels != null && f.panels.floating != null && f.panels.tall != tall)
        {
            f.panels.tall = tall;
            if (same && enabled) schedule();
        }
        if (same) return;
        Rectangle area = f.outsideHud ? new Rectangle(f.x, f.y, f.frontWidth(minimized), height)
            : classicScene(f.x, f.y);
        area.height = height;
        layout(f, area, Mode.LOCKED_SCENE);
    }

    private void layout(Frame next, Rectangle floater, Mode mode)
    {
        Layout previous = current;
        if (next != previous.frame || mode != previous.mode || !Objects.equals(floater, previous.floater))
        {
            current = new Layout(next, floater, mode);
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
        Layout snapshot = current;
        Frame f = snapshot.frame;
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
                if (f != null && (f.panels != null || snapshot.floater != null || Mode.floatingMap(f.mode)))
                {
                    window.syncLayout(game, canvas, snapshot.mode, f.panels, snapshot.floater);
                }
                else
                {
                    window.syncFrame(game, canvas, snapshot.mode);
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

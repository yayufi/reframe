package com.outerframe;

import com.outerframe.OuterFrameConfig.FrameStyle;
import java.awt.Canvas;
import java.awt.Dimension;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.InterfaceID.ToplevelPreEoc;
import net.runelite.api.widgets.Widget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client thread only. Leaves the AWT canvas and RuneLite overlay collection intact. */
final class ClassicLayout
{
    private static final Logger LOG = LoggerFactory.getLogger(ClassicLayout.class);

    // OSRS revision 243. CONTROL's on-load script installs 904 as its resize handler.
    // The handler takes the CONTROL component ID and layout enum, then calls script 909.
    // Review both the HUD and bank script contracts before raising this. Newer revisions
    // still run, but only while the interface matches everything this class checks.
    private static final int CHECKED_REVISION = 243;
    private static final int INIT_HUD = 901;
    private static final int RESIZE_HUD = 904;

    private enum Hud
    {
        CLASSIC(ToplevelOsrsStretch.GAMEFRAME, ToplevelOsrsStretch.CONTROL, ToplevelOsrsStretch.VIEWPORT, 1130),
        MODERN(ToplevelPreEoc.GAMEFRAME, ToplevelPreEoc.CONTROL, ToplevelPreEoc.VIEWPORT, 1131);

        final int game, control, viewport, layout;

        Hud(int game, int control, int viewport, int layout)
        {
            this.game = game;
            this.control = control;
            this.viewport = viewport;
            this.layout = layout;
        }
    }

    private final Client client;
    private final OuterFrameConfig config;
    private final FixedPanels panels;
    private Hud hud;
    private RootBounds control, game;
    private Frame target;
    private int viewWidth, viewHeight;
    private boolean dirty = true;
    private boolean fault;
    private boolean resizeFailed;
    // Fixed-style works in Classic only. In Modern the game keeps its usual layout.
    private boolean fixed;
    private boolean clear;
    private ClearView clearView;
    private boolean largeBank;
    private boolean allowMinimization;

    ClassicLayout(Client client, OuterFrameConfig config)
    {
        this.client = client;
        this.config = config;
        panels = new FixedPanels(client);
    }

    void invalidate()
    {
        dirty = true;
        fault = false;
        resizeFailed = false;
    }

    private Hud currentHud()
    {
        if (!client.isResized()) return null;
        int id = client.getTopLevelInterfaceId();
        if (id == InterfaceID.TOPLEVEL_OSRS_STRETCH) return Hud.CLASSIC;
        return id == InterfaceID.TOPLEVEL_PRE_EOC ? Hud.MODERN : null;
    }

    // Keep layout changes and initial placement in BeforeRender. Between paints,
    // only repair bounds on the same live interface, after scripts have finished.
    Frame repairAfterTick()
    {
        if (game == null || target == null || dirty || fault || client.getGameState() != GameState.LOGGED_IN
            || hud != currentHud() || client.getCanvasWidth() != target.canvasWidth
            || client.getCanvasHeight() != target.canvasHeight
            || game.widget != client.getWidget(hud.game) || control.widget != client.getWidget(hud.control)
            || clearView != null && clearView.viewport != client.getWidget(hud.viewport))
        {
            return target;
        }
        if (!game.matches(target) || !control.matches(target) || fixed && panels.needsRepair()
            || clearView != null && clearView.needsRepair(client))
        {
            return update();
        }
        return target;
    }

    Frame update()
    {
        try
        {
            return layout();
        }
        catch (RuntimeException e)
        {
            LOG.warn("Reframe stopped after a layout error. Toggle the plugin to retry.", e);
            fault = true;
            release();
            return null;
        }
    }

    private Frame layout()
    {
        Hud current = currentHud();
        if (current != hud)
        {
            // Discard the previous dimensions even if its roots never finished loading.
            release();
            hud = current;
            invalidate();
        }
        if (fault || hud == null || client.getGameState() != GameState.LOGGED_IN)
        {
            if (game != null && client.getGameState() != GameState.LOADING)
            {
                release();
            }
            return null;
        }

        // Never guess about older interfaces. A newer one runs if it passes the checks below.
        int revision = client.getRevision();
        if (revision < CHECKED_REVISION)
        {
            LOG.warn("Reframe paused on OSRS revision {}. This version needs {} or later.", revision, CHECKED_REVISION);
            fault = true;
            release();
            return null;
        }

        Widget root = client.getWidget(hud.game);
        Widget ctl = client.getWidget(hud.control);
        if (game != null && (game.widget != root || control.widget != ctl
            || clearView != null && clearView.viewport != client.getWidget(hud.viewport)))
        {
            release();
        }
        if (root == null || ctl == null || root.isHidden() || ctl.isHidden())
        {
            release();
            return null;
        }

        int cw = client.getCanvasWidth();
        int ch = client.getCanvasHeight();
        Canvas canvas = client.getCanvas();
        int vw = canvas == null || canvas.getWidth() <= 0 ? cw : canvas.getWidth();
        int vh = canvas == null || canvas.getHeight() <= 0 ? ch : canvas.getHeight();
        if (dirty || target == null || cw != target.canvasWidth || ch != target.canvasHeight
            || vw != viewWidth || vh != viewHeight)
        {
            boolean next = hud == Hud.CLASSIC && config.frameStyle() == FrameStyle.FIXED_STYLE;
            boolean nextClear = config.frameStyle() == FrameStyle.CLEAR_VIEW
                || config.frameStyle() == FrameStyle.WIDE_VIEW;
            // Restore the old style's widgets before reusing even identical root bounds.
            if (game != null && (fixed != next || clear != nextClear)) release();
            fixed = next;
            clear = nextClear;
            target = fixed ? Frame.fit(cw, ch, config.dx(), config.dy())
                : FrameFit.fit(new Dimension(cw, ch), new Dimension(vw, vh), config, hud == Hud.MODERN);
            viewWidth = vw;
            viewHeight = vh;
            largeBank = config.largeBank();
            allowMinimization = config.allowChatMinimization();
            dirty = false;
        }
        if (target == null)
        {
            release();
            return null;
        }
        if (game == null)
        {
            Widget vp = client.getWidget(hud.viewport);
            Object[] init = ctl.getOnLoadListener();
            if (vp == null || init == null)
            {
                return null; // The interface may still be loading.
            }
            if (vp.getParentId() != hud.game || init.length != 3
                || !Integer.valueOf(INIT_HUD).equals(init[0]) || !Integer.valueOf(hud.layout).equals(init[2]))
            {
                LOG.warn("Reframe: unrecognized Resizable {} interface. No widget changes made.", hud);
                fault = true;
                return null;
            }
            control = new RootBounds(ctl);
            game = new RootBounds(root);
            if (clear) clearView = new ClearView(vp, hud == Hud.MODERN);
        }
        // Clientscripts set some HUD trackers to absolute sizes. Re-run the game's own
        // resize handler after changing both roots, never from a script callback.
        if (!game.matches(target) || !control.matches(target))
        {
            LOG.debug("Reframe: canvas {}x{}, game {}x{} at ({}, {})", cw, ch,
                target.width, target.height, target.x, target.y);
            // The resize script measures the native viewport when it arranges the controls.
            if (clearView != null) clearView.release(client, true);
            game.apply(target);
            control.apply(target);
            resizeHud();
            if (!game.matches(target) || !control.matches(target))
            {
                throw new IllegalStateException("Another layout or the client overrode the game bounds");
            }
        }
        if (fixed) panels.apply(largeBank, allowMinimization);
        if (clearView != null) clearView.apply(client, target);
        return target;
    }

    boolean chatTab(boolean reselected)
    {
        return fixed && panels.chatTab(reselected);
    }

    boolean expanded()
    {
        return fixed && panels.expanded();
    }

    boolean tallScene()
    {
        return fixed && panels.tallScene();
    }

    private void resizeHud()
    {
        // Stays set if the script throws, so release() won't run it again.
        resizeFailed = true;
        client.runScript(RESIZE_HUD, hud.control, hud.layout);
        resizeFailed = false;
    }

    void release()
    {
        target = null;
        dirty = true;
        if (game == null)
        {
            return;
        }
        RootBounds prevGame = game;
        RootBounds prevControl = control;
        ClearView prevView = clearView;
        clearView = null;
        game = null;
        control = null;
        try
        {
            boolean attached = hud == currentHud();
            boolean frameLive = attached && prevGame.widget == client.getWidget(hud.game);
            boolean controlLive = attached && prevControl.widget == client.getWidget(hud.control);
            try
            {
                try
                {
                    if (fixed) panels.release(frameLive);
                    if (prevView != null) prevView.release(client, frameLive);
                }
                finally
                {
                    prevGame.restore(frameLive);
                }
            }
            finally
            {
                prevControl.restore(controlLive);
            }
            if (!resizeFailed && frameLive && controlLive && client.getGameState() == GameState.LOGGED_IN
                && client.getRevision() >= CHECKED_REVISION)
            {
                resizeHud();
            }
        }
        catch (RuntimeException e)
        {
            LOG.warn("Reframe could not refresh the old interface. Switch layouts once to refresh.", e);
        }
    }
}

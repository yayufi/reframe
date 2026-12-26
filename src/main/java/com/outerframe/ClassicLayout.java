package com.outerframe;

import java.awt.Canvas;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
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
    private static final int INIT_CLASSIC = 901;
    private static final int RESIZE_CLASSIC = 904;
    private static final int CLASSIC_LAYOUT_ENUM = 1130;

    private final Client client;
    private final OuterFrameConfig config;
    private final FixedPanels panels;
    private RootBounds control, game;
    private Frame target;
    private int viewWidth, viewHeight;
    private boolean dirty = true;
    private boolean fault;
    private boolean resizeFailed;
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

    private boolean classic()
    {
        return client.isResized() && client.getTopLevelInterfaceId() == InterfaceID.TOPLEVEL_OSRS_STRETCH;
    }

    // Keep layout changes and initial placement in BeforeRender. Between paints,
    // only repair bounds on the same live interface, after scripts have finished.
    Frame repairAfterTick()
    {
        if (game == null || target == null || dirty || fault || client.getGameState() != GameState.LOGGED_IN
            || !classic() || client.getCanvasWidth() != target.canvasWidth
            || client.getCanvasHeight() != target.canvasHeight
            || game.widget != client.getWidget(ToplevelOsrsStretch.GAMEFRAME)
            || control.widget != client.getWidget(ToplevelOsrsStretch.CONTROL))
        {
            return target;
        }
        if (!game.matches(target) || !control.matches(target) || panels.needsRepair())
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
        if (fault || client.getGameState() != GameState.LOGGED_IN || !classic())
        {
            if (game != null && (client.getGameState() != GameState.LOADING || !classic()))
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

        Widget root = client.getWidget(ToplevelOsrsStretch.GAMEFRAME);
        Widget ctl = client.getWidget(ToplevelOsrsStretch.CONTROL);
        if (game != null && (game.widget != root || control.widget != ctl))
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
            target = Frame.fit(cw, ch, config.dx(), config.dy());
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
            Widget vp = client.getWidget(ToplevelOsrsStretch.VIEWPORT);
            Object[] init = ctl.getOnLoadListener();
            if (vp == null || init == null)
            {
                return null; // The interface may still be loading.
            }
            if (vp.getParentId() != ToplevelOsrsStretch.GAMEFRAME
                || init.length != 3 || !Integer.valueOf(INIT_CLASSIC).equals(init[0])
                || !Integer.valueOf(CLASSIC_LAYOUT_ENUM).equals(init[2]))
            {
                LOG.warn("Reframe: unrecognized Resizable Classic interface. No widget changes made.");
                fault = true;
                return null;
            }
            control = new RootBounds(ctl);
            game = new RootBounds(root);
        }
        // Clientscripts set some HUD trackers to absolute sizes. Re-run the game's own
        // resize handler after changing both roots, never from a script callback.
        if (!game.matches(target) || !control.matches(target))
        {
            LOG.debug("Reframe: canvas {}x{}, game {}x{} at ({}, {})", cw, ch,
                target.width, target.height, target.x, target.y);
            game.apply(target);
            control.apply(target);
            resizeHud();
            if (!game.matches(target) || !control.matches(target))
            {
                throw new IllegalStateException("Another layout or the client overrode the game bounds");
            }
        }
        panels.apply(largeBank, allowMinimization);
        return target;
    }

    boolean chatTab(boolean reselected)
    {
        return panels.chatTab(reselected);
    }

    boolean expanded()
    {
        return panels.expanded();
    }

    boolean tallScene()
    {
        return panels.tallScene();
    }

    private void resizeHud()
    {
        // Stays set if the script throws, so release() won't run it again.
        resizeFailed = true;
        client.runScript(RESIZE_CLASSIC, ToplevelOsrsStretch.CONTROL, CLASSIC_LAYOUT_ENUM);
        resizeFailed = false;
    }

    void release()
    {
        if (game == null)
        {
            return;
        }
        RootBounds prevGame = game;
        RootBounds prevControl = control;
        game = null;
        control = null;
        target = null;
        dirty = true;
        try
        {
            boolean attached = classic();
            boolean frameLive = attached && prevGame.widget == client.getWidget(ToplevelOsrsStretch.GAMEFRAME);
            boolean controlLive = attached && prevControl.widget == client.getWidget(ToplevelOsrsStretch.CONTROL);
            try
            {
                try
                {
                    panels.release(frameLive);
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

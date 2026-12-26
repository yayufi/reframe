package com.outerframe;

import com.outerframe.Frame.Mode;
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
    private static final int LOADING_TICKS = 10;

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
    private OutsideHud outside;
    private Hud hud;
    private FrameStyle style;
    private RootBounds control, game;
    private Frame target;
    private int viewWidth, viewHeight;
    private boolean dirty = true;
    private boolean fault;
    private boolean resizeFailed;
    private int reported;
    private int missingSince = -1;
    private boolean largeBank;
    private boolean statusBars = true;
    private boolean allowMinimization;
    private int barWidth = 20;

    int barWidth()
    {
        return statusBars ? barWidth : 0;
    }

    void barWidth(Integer width)
    {
        barWidth = width == null || width < 3 || width > 40 ? 20 : width;
        dirty = true;
    }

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

    /**
     * A layout check failed, or the interface never finished loading, on a game version
     * newer than the one this release was checked with.
     */
    boolean pausedByUpdate()
    {
        return (fault || missingSince >= 0 && client.getTickCount() - missingSince >= LOADING_TICKS)
            && client.getRevision() > CHECKED_REVISION;
    }

    // Keep looking for the interface, but remember when the wait began.
    private Frame missing()
    {
        if (missingSince < 0) missingSince = client.getTickCount();
        return null;
    }

    void statusBars(boolean enabled)
    {
        statusBars = enabled;
        dirty = true;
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
            || outside != null && outside.viewport != client.getWidget(hud.viewport))
        {
            return target;
        }
        if (!game.matches(target) || !control.matches(target)
            || (outside != null ? outside.needsRepair(client) : fixedClassic() && panels.needsRepair()))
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
            missingSince = -1;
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

        // Never guess about older interfaces. A newer one runs if it passes the checks below,
        // so a weekly game update doesn't take the layout away until the next release.
        int revision = client.getRevision();
        if (revision < CHECKED_REVISION)
        {
            LOG.warn("Reframe paused on OSRS revision {}. This version needs {} or later.", revision, CHECKED_REVISION);
            fault = true;
            release();
            return null;
        }
        if (revision > CHECKED_REVISION && revision != reported)
        {
            reported = revision;
            LOG.info("Reframe was checked with OSRS revision {}. Running on {}.", CHECKED_REVISION, revision);
        }

        Widget root = client.getWidget(hud.game);
        Widget ctl = client.getWidget(hud.control);
        if (game != null && (game.widget != root || control.widget != ctl
            || outside != null && outside.viewport != client.getWidget(hud.viewport)))
        {
            release();
        }
        if (root == null || ctl == null)
        {
            release();
            return missing();
        }
        if (root.isHidden() || ctl.isHidden())
        {
            missingSince = -1;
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
            Dimension size = new Dimension(cw, ch), view = new Dimension(vw, vh);
            FrameStyle next = config.frameStyle();
            // Restore the old style's widgets before reusing even identical root bounds.
            if (game != null && style != next) release();
            style = next;
            Mode mode = hud == Hud.MODERN ? Mode.FRAMED_MODERN : Mode.CLASSIC;
            if (fixedStyle())
            {
                target = PanelLayout.fitFixed(size, config, mode, barWidth());
            }
            else if (style == FrameStyle.CLEAR_VIEW)
            {
                target = PanelLayout.fitOutside(size, view, config, hud == Hud.CLASSIC ? Mode.NATIVE_CLASSIC : mode);
            }
            else
            {
                target = hud == Hud.MODERN ? PanelLayout.fitModern(size, view, config)
                    : PanelLayout.fitResizable(size, view, config, Mode.NATIVE_CLASSIC, false);
            }
            viewWidth = vw;
            viewHeight = vh;
            if (fixedStyle())
            {
                largeBank = config.largeBank();
                allowMinimization = fixedClassic() && config.allowChatMinimization();
            }
            dirty = false;
        }
        if (target == null)
        {
            missingSince = -1; // The window is too small, so nothing is waiting to load.
            release();
            return null;
        }
        if (game == null)
        {
            Widget vp = client.getWidget(hud.viewport);
            Object[] init = ctl.getOnLoadListener();
            if (vp == null || init == null)
            {
                return missing(); // The interface may still be loading.
            }
            missingSince = -1;
            if (vp.getParentId() != hud.game || init.length != 3
                || !Integer.valueOf(INIT_HUD).equals(init[0]) || !Integer.valueOf(hud.layout).equals(init[2]))
            {
                LOG.warn("Reframe: unrecognized Resizable {} interface. No widget changes made.", hud);
                fault = true;
                return null;
            }
            control = new RootBounds(ctl);
            game = new RootBounds(root);
            if (target.outsideHud)
            {
                outside = new OutsideHud(vp, hud == Hud.MODERN, fixedStyle() ? new BankLayout(client, true) : null);
            }
        }
        // Clientscripts set some HUD trackers to absolute sizes. Re-run the game's own
        // resize handler after changing both roots, never from a script callback.
        if (!game.matches(target) || !control.matches(target))
        {
            LOG.debug("Reframe: canvas {}x{}, game {}x{} at ({}, {})", cw, ch,
                target.width, target.height, target.x, target.y);
            // The resize script measures the native viewport when it arranges the controls.
            if (outside != null) outside.release(client, true);
            game.apply(target);
            control.apply(target);
            resizeHud();
            if (!game.matches(target) || !control.matches(target))
            {
                throw new IllegalStateException("Another layout or the client overrode the game bounds");
            }
        }
        if (outside != null) outside.apply(client, target, largeBank);
        else if (fixedClassic()) panels.apply(largeBank, allowMinimization);
        return target;
    }

    boolean fixedStyle()
    {
        return style == FrameStyle.FIXED_STYLE;
    }

    private boolean fixedClassic()
    {
        return hud == Hud.CLASSIC && fixedStyle();
    }

    private BankLayout bank()
    {
        return fixedClassic() ? panels.bank : outside == null ? null : outside.bank;
    }

    boolean chatTab(boolean reselected)
    {
        BankLayout bank = bank();
        return bank != null && bank.chatTab(reselected);
    }

    boolean expanded()
    {
        BankLayout bank = bank();
        return bank != null && bank.expanded();
    }

    boolean tallScene()
    {
        return outside != null ? outside.tall : fixedClassic() && panels.tallScene();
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
        OutsideHud prevOutside = outside;
        outside = null;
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
                    if (prevOutside != null)
                    {
                        if (prevOutside.bank != null) prevOutside.bank.release(frameLive);
                        prevOutside.release(client, frameLive);
                    }
                    else if (fixedClassic()) panels.release(frameLive);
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

package com.outerframe;

import com.outerframe.OuterFrameConfig.MapSizing;
import com.outerframe.OuterFrameConfig.Snap;
import com.outerframe.atlas.MapPlacement;
import java.awt.Dimension;
import java.awt.Rectangle;
import net.runelite.api.Constants;

/**
 * One logical layout for the canvas and the Swing dock. Only the inner game
 * rectangle is passed to the game's widgets and used for mouse hit testing.
 */
public final class PanelLayout
{
    static final int CLEAR_TOP = 36, FRAMED_TOP = 32, COLUMN = 210, ROW = 110;
    static final int W = Constants.GAME_FIXED_WIDTH, H = Constants.GAME_FIXED_HEIGHT;
    static final int MODERN_H = H + 24;

    // When bars are active, line the scene trim up with chat. Allow 204 for
    // inventory, 11 for RuneLite's spacing and 3 clear pixels beside the bars.
    static int modernWidth(int barWidth)
    {
        return barWidth == 0 ? W + 20 : Math.max(W, BankLayout.CHAT_WIDTH + 218 + 2 * barWidth);
    }

    final Rectangle top, readout, left, right, bottom, between;
    final Rectangle outer;
    final boolean transparent, clearViewPanel;
    // Empty HUD space has no outer rim. Keep the full board for docking and input.
    final Rectangle floating;
    final int sceneWidth;
    private final Rectangle board;
    private final Rectangle body;
    private final Snap snap;
    private final int gap;
    private final boolean stone;

    private PanelLayout(Rectangle game, Rectangle board, Snap snap, int gap, boolean fill,
                        Dimension canvas, Dimension view, boolean stone, boolean clearBar, boolean clearViewPanel, int sidebar)
    {
        this.clearViewPanel = clearViewPanel;
        floating = sidebar > 0 && !clearViewPanel ? game : null;
        sceneWidth = game.width - sidebar;
        this.board = new Rectangle(board);
        this.snap = snap;
        this.gap = gap;
        this.stone = stone && board.width > game.width;
        int above = game.y - board.y;
        int below = board.y + board.height - game.y - game.height;
        top = above == 0 ? null : new Rectangle(game.x, board.y, game.width, above);
        // Keep XP and its mouse targets above the minimap, even on wider Modern frames.
        readout = top == null || game.width == W ? top : new Rectangle(game.x + game.width - W, board.y, W, above);
        // Reserve the bar even when idle, but keep the outline and columns below transparent text.
        transparent = top != null && clearBar;
        body = transparent ? new Rectangle(board.x, game.y, board.width, board.height - above) : this.board;
        left = board.x == game.x ? null : new Rectangle(board.x, body.y, COLUMN, body.height);
        right = board.x + board.width == game.x + game.width ? null
            : new Rectangle(game.x + game.width, body.y, COLUMN, body.height);
        bottom = below == 0 ? null : new Rectangle(game.x, game.y + game.height, game.width, below);
        // Use the actual clamped gap in canvas coordinates. Do not change it
        // when the dock is minimized or the player temporarily expands the map.
        Rectangle screen = new Rectangle(view);
        Rectangle map = fill ? MapPlacement.logical(dock(game, canvas, screen), screen, canvas) : null;
        between = map == null ? null : space(map.width == board.width ? board : body, map);
        outer = between == null || aboveBar() ? body : body.union(between);
    }

    private boolean aboveBar()
    {
        return transparent && between != null && between.y + between.height == top.y;
    }

    // Above a borderless bar, filled padding belongs to the upper group.
    Rectangle trimBounds(Rectangle dock)
    {
        if (!aboveBar()) return dock;
        return dock == null ? between : dock.union(between);
    }

    // The minimized map key paints a small continuation of this edge on Swing's thread.
    volatile boolean tall;

    public boolean tallScene()
    {
        return tall;
    }

    public Rectangle outline()
    {
        return new Rectangle(outer);
    }

    public Rectangle dock(Rectangle game, Dimension canvas, Rectangle view)
    {
        Rectangle map = MapPlacement.dock(board, game, canvas, view, snap, gap);
        if (transparent && map != null)
        {
            Rectangle visible = MapPlacement.physical(body, canvas, view);
            if (visible != null && (map.getMaxX() <= visible.x || map.x >= visible.getMaxX()))
            {
                map.y = visible.y;
                map.height = visible.height;
            }
        }
        return map;
    }

    /** Only the live map gets a Swing window. Its stone ends stay on the canvas.
     *  Use the resolved edge since a small window can move a dock to another side. */
    public boolean hasDoors(Rectangle game, Rectangle dock)
    {
        return stone && dock != null && game != null
            && (dock.y >= game.y + game.height || dock.y + dock.height <= game.y)
            && dock.x <= game.x && dock.getMaxX() >= game.getMaxX();
    }

    /** Restore the full span for the trim only, when the matching dock is actually visible. */
    Rectangle dockOutline(Frame frame, Rectangle dock)
    {
        if (!stone || dock == null || dock.x != frame.x || dock.width != frame.width
            || dock.y < outer.y + outer.height && dock.y + dock.height > outer.y)
        {
            return dock;
        }
        return new Rectangle(board.x, dock.y, board.width, dock.height);
    }

    private static Rectangle space(Rectangle board, Rectangle map)
    {
        if (map == null) return null;
        if (map.x == board.x && map.width == board.width)
        {
            int start = map.y < board.y ? map.y + map.height : board.y + board.height;
            int end = Math.max(map.y, board.y);
            if (end > start) return new Rectangle(board.x, start, board.width, end - start);
        }
        if (map.y == board.y && map.height == board.height)
        {
            int start = map.x < board.x ? map.x + map.width : board.x + board.width;
            int end = Math.max(map.x, board.x);
            if (end > start) return new Rectangle(start, board.y, end - start, board.height);
        }
        return null;
    }

    static int gap(int requested, boolean fill, boolean vertical)
    {
        return fill && requested == 0 ? (vertical ? COLUMN : 64) : requested;
    }

    static int topHeight(OuterFrameConfig config)
    {
        if (!config.topPanel()) return 0;
        return config.transparentBar() ? CLEAR_TOP : FRAMED_TOP;
    }

    static Frame fit(Dimension canvas, Dimension view, OuterFrameConfig config)
    {
        return fitFixed(canvas, view, config, PinnedMapHost.Mode.CLASSIC, 0);
    }

    static Frame fitFixed(Dimension canvas, Dimension view, OuterFrameConfig config, PinnedMapHost.Mode mode, int barWidth)
    {
        if (canvas.width < W || canvas.height < H) return null;
        boolean modern = mode == PinnedMapHost.Mode.FRAMED_MODERN;
        int width = modern ? modernWidth(barWidth) : W;
        int w = Math.min(canvas.width, width);
        int h = modern ? Math.min(canvas.height, MODERN_H) : H;
        // With no bars the orbs set the edge. The native buttons can overlap the world.
        int side = barWidth == 0 ? 219 : width - BankLayout.CHAT_WIDTH;
        int sidebar = modern ? side + SceneClip.EDGE : 0;
        return fit(canvas, view, config, w, h, mode, sidebar, config.verticalMap());
    }

    static Frame fitModern(Dimension canvas, Dimension view, OuterFrameConfig config)
    {
        return fitResizable(canvas, view, config, PinnedMapHost.Mode.FRAMED_MODERN, false);
    }

    static Frame fitOutside(Dimension canvas, Dimension view, OuterFrameConfig config, PinnedMapHost.Mode mode)
    {
        return fitResizable(canvas, view, config, mode, true);
    }

    static Frame fitResizable(Dimension canvas, Dimension view, OuterFrameConfig config,
                                      PinnedMapHost.Mode mode, boolean outsideHud)
    {
        int cw = canvas.width, ch = canvas.height;
        int requested = ScalePlan.request(config);
        if (requested < 0 || cw < W || ch < H || view.width <= 0 || view.height <= 0) return null;

        // Presets describe the displayed game area. Undo RuneLite's actual stretch
        // once per axis, including canvas rounding. The native UI needs at least W x H.
        double sx = (double) view.width / cw, sy = (double) view.height / ch;
        int hud = topHeight(config);
        if (H + hud > ch) hud = 0;
        int maxW = cw, maxH = ch - hud;
        int sidebar = outsideHud ? Frame.sideWidth(mode) : 0;
        int chat = outsideHud ? Frame.CHAT : 0;
        if (outsideHud)
        {
            if (config.rightPanel() && maxW >= W + COLUMN) maxW -= COLUMN;
            if (config.leftPanel() && maxW >= W + COLUMN) maxW -= COLUMN;
            if (config.bottomPanel() && maxH >= H + ROW) maxH -= ROW;
        }
        // Clear View sizes the world first, then adds the native UI in logical pixels.
        double factor = Math.min(requested / 100.0, Math.min((maxW - sidebar) * sx / W, (maxH - chat) * sy / H));
        int w = Math.max(W, sidebar + (int) Math.round(W * factor / sx));
        int h = Math.max(H, chat + (int) Math.round(H * factor / sy));
        boolean side = config.verticalMap();
        int fullW = w + cw - maxW, fullH = h + ch - maxH;
        if (config.pinnedMap() && OuterFrameConfig.panelEnabled(config) && config.mapSizing() != MapSizing.CUSTOM
            && !MapPlacement.canDock(canvas, view, fullW, fullH, side))
        {
            // Try the other edge with all panels before shrinking the world.
            if (MapPlacement.canDock(canvas, view, fullW, fullH, !side)) side = !side;
            else
            {
                int across = maxW - (int) Math.ceil(MapPlacement.MIN_WIDTH / sx);
                int below = maxH - (int) Math.ceil(MapPlacement.MIN_HEIGHT / sy);
                if (across >= W || below >= H)
                {
                    side = across >= W && (side || below < H);
                    factor = Math.min(factor, side ? (across - sidebar) * sx / W : (below - chat) * sy / H);
                    w = Math.max(W, sidebar + (int) Math.round(W * factor / sx));
                    h = Math.max(H, chat + (int) Math.round(H * factor / sy));
                }
            }
        }
        return fit(canvas, view, config, w, h, mode, sidebar, side);
    }

    private static Frame fit(Dimension canvas, Dimension view, OuterFrameConfig config,
                             int gameWidth, int gameHeight, PinnedMapHost.Mode mode, int sidebar,
                             boolean side)
    {
        int cw = canvas.width, ch = canvas.height;
        if (cw < gameWidth || ch < gameHeight) return null;
        boolean docked = config.pinnedMap() && OuterFrameConfig.panelEnabled(config);
        boolean fixed = docked && config.mapSizing() != MapSizing.CUSTOM;
        int hud = topHeight(config);
        if (ch < gameHeight + hud) hud = 0;
        Snap snap = Snap.from(config);
        // In a narrow or short window the dock may have to change edges.
        // The panels stay on their chosen sides regardless of the map.
        if (fixed && !MapPlacement.canDock(canvas, view, gameWidth, gameHeight + hud, side))
        {
            side = !side;
            fixed = MapPlacement.canDock(canvas, view, gameWidth, gameHeight + hud, side);
        }
        boolean fill = fixed && config.fillGap();
        int gap = gap(config.mapGap(), fill, side);
        // The backdrops belong to the game frame. Only a fixed dock that fits
        // needs space reserved beside them. Free maps retain their own bounds.
        int bottom = config.bottomPanel() && gameHeight + hud + ROW <= ch
            && (!fixed || MapPlacement.canDock(canvas, view, gameWidth, gameHeight + hud + ROW, side)) ? ROW : 0;
        int height = gameHeight + hud + bottom;
        boolean right = config.rightPanel() && gameWidth + COLUMN <= cw
            && (!fixed || MapPlacement.canDock(canvas, view, gameWidth + COLUMN, height, side));
        int width = gameWidth + (right ? COLUMN : 0);
        int left = config.leftPanel() && width + COLUMN <= cw
            && (!fixed || MapPlacement.canDock(canvas, view, width + COLUMN, height, side)) ? COLUMN : 0;
        width += left;
        Rectangle board = new Rectangle((cw - width) / 2, (ch - height) / 2, width, height);
        if (docked)
        {
            MapPlacement.alignGame(board, canvas, view, snap, gap, config.dx(), config.dy(), new Dimension(gameWidth, gameHeight));
        }
        else
        {
            board.x = offset(board.x, config.dx(), cw - width);
            board.y = offset(board.y, config.dy(), ch - height);
        }
        Rectangle game = new Rectangle(board.x + left, board.y + hud, gameWidth, gameHeight);
        boolean backdrop = sidebar > 0 && config.clearViewPanel();
        PanelLayout panels = game.equals(board) && !fill && sidebar == 0 ? null
            : new PanelLayout(game, board, snap, gap, fill, canvas, view,
                fixed && !config.fillPanelCorners(), hud == CLEAR_TOP, backdrop, sidebar);
        return new Frame(cw, ch, game.x, game.y, gameWidth, gameHeight, mode, panels, sidebar);
    }

    private static int offset(int center, int delta, int spare)
    {
        return (int) Math.max(0L, Math.min(spare, center + (long) delta));
    }
}

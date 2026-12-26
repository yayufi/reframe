package com.outerframe;

import java.awt.Dimension;
import java.awt.Rectangle;
import net.runelite.api.Constants;

/** Only the inner game rectangle is passed to the game's widgets and used for mouse hit testing. */
final class PanelLayout
{
    static final int COLUMN = 210, ROW = 110, HEADER_HEIGHT = 32;
    static final int W = Constants.GAME_FIXED_WIDTH, H = Constants.GAME_FIXED_HEIGHT;
    static final int MODERN_H = H + 24;

    // When bars are active, line the scene trim up with chat. Allow 204 for
    // inventory, 11 for RuneLite's spacing and 3 clear pixels beside the bars.
    static int modernWidth(int barWidth)
    {
        return barWidth == 0 ? W + 20 : Math.max(W, BankLayout.CHAT_WIDTH + 218 + 2 * barWidth);
    }

    final Rectangle header, left, right, bottom, outer;
    final boolean clearViewPanel;
    // Floating controls have no outer rim. Keep the full game area for input.
    final Rectangle floating;
    final int sceneWidth;

    private PanelLayout(Rectangle game, Rectangle board, boolean clearViewPanel, int sidebar)
    {
        this.clearViewPanel = clearViewPanel;
        floating = sidebar > 0 && !clearViewPanel ? game : null;
        sceneWidth = game.width - sidebar;
        outer = board;
        int above = game.y - board.y;
        int below = board.height - above - game.height;
        header = above == 0 ? null : new Rectangle(game.x, board.y, game.width, above);
        left = board.x == game.x ? null : new Rectangle(board.x, board.y, COLUMN, board.height);
        right = board.x + board.width == game.x + game.width ? null
            : new Rectangle(game.x + game.width, board.y, COLUMN, board.height);
        bottom = below == 0 ? null : new Rectangle(game.x, game.y + game.height, game.width, below);
    }

    static Frame fit(Dimension canvas, OuterFrameConfig config)
    {
        return fitFixed(canvas, config, Frame.Mode.CLASSIC, 0);
    }

    static Frame fitFixed(Dimension canvas, OuterFrameConfig config, Frame.Mode mode, int barWidth)
    {
        if (canvas.width < W || canvas.height < H) return null;
        boolean modern = mode == Frame.Mode.FRAMED_MODERN;
        int width = modern ? modernWidth(barWidth) : W;
        int w = Math.min(canvas.width, width);
        int h = modern ? Math.min(canvas.height, MODERN_H) : H;
        // With no bars the orbs set the edge. The native buttons can overlap the world.
        int side = barWidth == 0 ? 219 : width - BankLayout.CHAT_WIDTH;
        int sidebar = modern ? side + SceneClip.EDGE : 0;
        return fit(canvas, config, w, h, mode, sidebar, headerHeight(config, canvas.height - h));
    }

    static Frame fitModern(Dimension canvas, Dimension view, OuterFrameConfig config)
    {
        return fitResizable(canvas, view, config, Frame.Mode.FRAMED_MODERN, false);
    }

    static Frame fitOutside(Dimension canvas, Dimension view, OuterFrameConfig config, Frame.Mode mode)
    {
        return fitResizable(canvas, view, config, mode, true);
    }

    static Frame fitResizable(Dimension canvas, Dimension view, OuterFrameConfig config,
                              Frame.Mode mode, boolean outsideHud)
    {
        int cw = canvas.width, ch = canvas.height;
        if (cw < W || ch < H || view.width <= 0 || view.height <= 0
            || config.frameStyle() == OuterFrameConfig.FrameStyle.OFF) return null;

        // Game size describes the displayed game area. Undo RuneLite's actual stretch
        // once per axis, including canvas rounding. The native UI needs at least W x H.
        double sx = (double) view.width / cw, sy = (double) view.height / ch;
        int above = headerHeight(config, ch - H);
        int maxW = cw, maxH = ch - above;
        int sidebar = outsideHud ? Frame.sideWidth(mode) : 0;
        int chat = outsideHud ? Frame.CHAT : 0;
        Dimension size = config.gameSize();
        if (size != null && !config.keepClassicRatio())
        {
            // Give each axis its requested space. Add panels only in the remaining
            // margins so an extra pixel of window width cannot shrink the game.
            int w = (int) Math.round(Math.min(maxW - sidebar, Math.max(W, size.width) / sx));
            int h = (int) Math.round(Math.min(maxH - chat, Math.max(H, size.height) / sy));
            return fit(canvas, config, Math.max(W, sidebar + w), Math.max(H, chat + h), mode, sidebar, above);
        }
        if (outsideHud)
        {
            if (config.rightPanel() && maxW >= W + COLUMN) maxW -= COLUMN;
            if (config.leftPanel() && maxW >= W + COLUMN) maxW -= COLUMN;
            if (config.bottomPanel() && maxH >= H + ROW) maxH -= ROW;
        }
        // Clear View sizes the world first, then adds the native UI in logical pixels.
        double factor = classicScale(config, size, maxW - sidebar, maxH - chat, sx, sy);
        if (factor < 0) return null;
        int w = Math.max(W, sidebar + (int) Math.round(W * factor / sx));
        int h = Math.max(H, chat + (int) Math.round(H * factor / sy));
        return fit(canvas, config, w, h, mode, sidebar, above);
    }

    private static double classicScale(OuterFrameConfig config, Dimension size, int width, int height,
                                       double sx, double sy)
    {
        double limit = Math.min(width * sx / W, height * sy / H);
        if (size == null) return Math.min(limit, ScalePlan.request(config) / 100.0);

        // Only width drives the lock. The saved height is used again when unlocked.
        double wanted = (double) Math.max(W, size.width) / W;
        // If the rounded height already fits, don't let its fraction cost a pixel in width.
        if (Math.round(W * wanted / sx) <= width && Math.round(H * wanted / sy) <= height) return wanted;
        return Math.min(limit, wanted);
    }

    private static int headerHeight(OuterFrameConfig config, int spare)
    {
        return spare >= HEADER_HEIGHT && config.header() ? HEADER_HEIGHT : 0;
    }

    private static Frame fit(Dimension canvas, OuterFrameConfig config, int gameWidth, int gameHeight,
                             Frame.Mode mode, int sidebar, int above)
    {
        int cw = canvas.width, ch = canvas.height;
        if (cw < gameWidth || ch < gameHeight) return null;
        int height = gameHeight + above;
        if (config.bottomPanel() && height + ROW <= ch) height += ROW;
        boolean right = config.rightPanel() && gameWidth + COLUMN <= cw;
        int width = gameWidth + (right ? COLUMN : 0);
        int left = config.leftPanel() && width + COLUMN <= cw ? COLUMN : 0;
        width += left;
        int x = offset((cw - width) / 2, config.dx(), cw - width);
        int y = offset((ch - height) / 2, config.dy(), ch - height);
        Rectangle board = new Rectangle(x, y, width, height);
        Rectangle game = new Rectangle(x + left, y + above, gameWidth, gameHeight);
        PanelLayout panels = game.equals(board) && sidebar == 0 ? null
            : new PanelLayout(game, board, sidebar > 0 && config.clearViewPanel(), sidebar);
        return new Frame(cw, ch, game.x, game.y, gameWidth, gameHeight, mode, panels, sidebar);
    }

    private static int offset(int center, int delta, int spare)
    {
        return (int) Math.max(0L, Math.min(spare, center + (long) delta));
    }
}

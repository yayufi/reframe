package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig.Snap;
import java.awt.Dimension;
import java.awt.Rectangle;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static java.lang.Math.round;

/** Convert between RuneLite game coordinates and the Swing map window's AWT desktop coordinates. */
public final class MapPlacement {
    static final int MIN_WIDTH = 320, MIN_HEIGHT = 200;
    public static final int DEFAULT_GAP = 0, MAX_GAP = 256;
    private static final int PAD = 8;

    private MapPlacement() {}

    /** Clamp profile values too, since imported preferences may bypass the settings spinner. */
    private static int clampGap(int gap) {
        return min(MAX_GAP, max(0, gap));
    }

    /** Auto should leave a readable panel, even if another scale would fit a minimal one. */
    public static boolean hasRoom(int width, int height, int logicalGameWidth, int logicalGameHeight, double scale) {
        return hasRoom(width, height, logicalGameWidth, logicalGameHeight, scale, Snap.BOTTOM);
    }

    public static boolean hasRoom(int width, int height, int logicalGameWidth, int logicalGameHeight,
                                  double scale, Snap snap) {
        return hasRoom(width, height, logicalGameWidth, logicalGameHeight, scale, snap, DEFAULT_GAP);
    }

    public static boolean hasRoom(int width, int height, int logicalGameWidth, int logicalGameHeight,
                                  double scale, Snap snap, int gap) {
        gap = clampGap(gap);
        int logicalWidth = (int) (width / scale);
        int logicalHeight = (int) (height / scale);
        if (logicalWidth < logicalGameWidth || logicalHeight < logicalGameHeight) {
            return false;
        }
        // Use actual drawable pixels after RuneLite truncates the logical dimensions.
        // Reserve a share of the host for the map, capped at its normal compact size
        // on exceptionally tall/wide screens. Fall back to native scale in tight spaces.
        boolean side = snap == Snap.LEFT || snap == Snap.RIGHT;
        int host = side ? width : height;
        int logical = side ? logicalWidth : logicalHeight;
        int game = side ? logicalGameWidth : logicalGameHeight;
        int minimum = side ? MIN_WIDTH : MIN_HEIGHT;
        double stretch = (double) host / logical;
        int spare = host - (int) Math.ceil(game * stretch);
        int span = side ? (int) round((double) height * logicalGameHeight / logicalHeight)
            : (int) round((double) width * logicalGameWidth / logicalWidth);
        int target = min(desired(side, span), (int) round(host * (side ? .25 : .30)));
        int budget = spare - gap - PAD;
        return budget - oppositeMargin(budget - minimum, stretch) >= max(minimum, target);
    }

    private static int oppositeMargin(int extra, double scale) {
        // Keep the scale test and final placement in sync. An overlay still needs room opposite the map.
        return min((int) round(48 * scale), max(0, extra) / 3);
    }

    private static int desired(boolean side, int length) {
        // Match the 842 x 358 reference panel, with a slightly wider portrait variant for search results.
        return (int) round((side ? .70 : .425) * length);
    }

    /**
     * Adjust only the axis next to a chosen dock, using the smallest change that leaves a usable panel.
     * Calculations use the very same screen-pixel scale as the Swing window, including odd canvas sizes.
     */
    public static void alignGame(Rectangle game, Dimension logical, Dimension view, Snap snap) {
        alignGame(game, logical, view, snap, DEFAULT_GAP);
    }

    public static void alignGame(Rectangle game, Dimension logical, Dimension view, Snap snap, int gap) {
        alignGame(game, logical, view, snap, gap, 0, 0);
    }

    /** Fit the dock first. Offsets start at the resulting game position, even on a fallback edge. */
    public static void alignGame(Rectangle game, Dimension logical, Dimension view, Snap snap, int gap,
                                 int dx, int dy) {
        alignGame(game, logical, view, snap, gap, dx, dy, game.getSize());
    }

    /** A wider dock adds terrain, without also making the map taller (and vice versa). */
    public static void alignGame(Rectangle game, Dimension logical, Dimension view, Snap snap, int gap,
                                 int dx, int dy, Dimension content) {
        Rectangle screen = physical(game, logical, new Rectangle(view));
        if (screen == null) {
            return;
        }
        Dimension size = game.getSize().equals(content) ? screen.getSize()
            : new Dimension((int) round(content.width * (double) view.width / logical.width),
                (int) round(content.height * (double) view.height / logical.height));
        Rectangle room = new Rectangle(logical);
        if (view.width >= MIN_WIDTH && view.height >= MIN_HEIGHT) {
            gap = clampGap(gap);
            if (snap == null) {
                snap = Snap.BOTTOM;
            }
            if (!reserveAxis(game, logical, view, size, snap, gap, room)) {
                // Pick the fallback before applying offsets so a single step cannot flip the dock.
                boolean side = snap == Snap.LEFT || snap == Snap.RIGHT;
                Snap alternative = side
                    ? (screen.y > view.height - screen.y - screen.height ? Snap.TOP : Snap.BOTTOM)
                    : (screen.x > view.width - screen.x - screen.width ? Snap.LEFT : Snap.RIGHT);
                reserveAxis(game, logical, view, size, alternative, gap, room);
            }
        }
        // Imported offsets can exceed the normal spinner limits.
        game.x = (int) max(room.x, min(room.x + room.width - game.width, (long) game.x + dx));
        game.y = (int) max(room.y, min(room.y + room.height - game.height, (long) game.y + dy));
    }

    private static boolean reserveAxis(Rectangle game, Dimension logical, Dimension view, Dimension screen,
                                       Snap snap, int gap, Rectangle room) {
        boolean side = snap == Snap.LEFT || snap == Snap.RIGHT;
        int logicalLength = side ? logical.width : logical.height;
        int spare = logicalLength - (side ? game.width : game.height);
        int length = side ? view.width : view.height;
        double scale = (double) length / logicalLength;
        // At a half-pixel boundary the nearer and farther margins differ by one pixel.
        int near = (int) round(spare * scale);
        int far = length - (int) round((logicalLength - spare) * scale);
        int minimum = side ? MIN_WIDTH : MIN_HEIGHT;
        if (snap == Snap.RIGHT && far < minimum && near >= minimum) {
            snap = Snap.LEFT;
        } else if (snap == Snap.BOTTOM && far < minimum && near >= minimum) {
            snap = Snap.TOP;
        }
        int available = snap == Snap.LEFT || snap == Snap.TOP ? near : far;
        if (available < minimum) {
            return false;
        }
        int ideal = max(minimum, desired(side, side ? screen.height : screen.width)) + gap + PAD;
        // Leave some space for an overlay on the opposite side even on smaller displays.
        int oppositeMargin = oppositeMargin(available - minimum - gap - PAD, scale);
        int reserve = min(spare, (int) Math.ceil(min(ideal, available - oppositeMargin) / scale));
        // A manual offset may use the dock's extra space. Keep its minimum size and
        // as much requested padding as fits, using desktop pixels for both.
        int required = min(spare, (int) Math.ceil((minimum + gap) / scale));
        boolean before = snap == Snap.LEFT || snap == Snap.TOP;
        if (side) {
            game.x = before ? max(game.x, reserve) : min(game.x, spare - reserve);
            room.width -= required;
            room.x = before ? required : 0;
        } else {
            game.y = before ? max(game.y, reserve) : min(game.y, spare - reserve);
            room.height -= required;
            room.y = before ? required : 0;
        }
        return true;
    }

    /** Round both endpoints with the same transform, including fractional scaling and negative monitor origins. */
    public static Rectangle physical(Rectangle game, Dimension logical, Rectangle view) {
        if (game == null || game.isEmpty() || logical == null || logical.width < 1 || logical.height < 1
            || view == null || view.isEmpty() || !new Rectangle(logical).contains(game)) {
            return null;
        }
        double sx = (double) view.width / logical.width;
        double sy = (double) view.height / logical.height;
        int x = (int) round(game.x * sx);
        int y = (int) round(game.y * sy);
        int w = (int) round(game.getMaxX() * sx) - x;
        int h = (int) round(game.getMaxY() * sy) - y;
        return w <= 0 || h <= 0 ? null : new Rectangle(view.x + x, view.y + y, w, h);
    }

    /** Leave breathing room where possible, using the whole panel when it is barely wide or tall enough. */
    private static int extent(int space, int desired, int minimum, int gap) {
        return max(minimum, min(desired, space - gap - PAD));
    }

    /**
     * Prefer a wide panel immediately beneath the game. Otherwise use the roomiest usable side or top.
     * A null result asks the host to wait for more room, retaining the current map and search.
     */
    static Rectangle automatic(Rectangle view, Rectangle game) {
        return automatic(view, game, DEFAULT_GAP);
    }

    static Rectangle automatic(Rectangle view, Rectangle game, int gap) {
        return automatic(view, game, gap, game);
    }

    private static Rectangle automatic(Rectangle view, Rectangle game, int gap, Rectangle content) {
        if (game == null || game.isEmpty() || !view.contains(game)
            || view.width < MIN_WIDTH || view.height < MIN_HEIGHT) {
            return null;
        }
        int below = view.y + view.height - game.y - game.height;
        int above = game.y - view.y;
        int left = game.x - view.x;
        int right = view.x + view.width - game.x - game.width;
        int across = max(left, right);
        // Prefer an edge that leaves the entire requested space for infoboxes. If every
        // edge is too tight, keep as much space as possible without hiding the map.
        int spare = max(max(below, above) - MIN_HEIGHT, across - MIN_WIDTH);
        if (spare < 0) {
            return null;
        }
        gap = min(clampGap(gap), spare);
        int panelWidth = max(MIN_WIDTH, game.width);
        int panelLeft = min(game.x, view.x + view.width - panelWidth);
        int desiredHeight = desired(false, max(MIN_WIDTH, content.width));
        if (below >= MIN_HEIGHT + gap) {
            int h = extent(below, desiredHeight, MIN_HEIGHT, gap);
            return new Rectangle(panelLeft, game.y + game.height + gap, panelWidth, h);
        }
        Rectangle side = null;
        if (across >= MIN_WIDTH + gap) {
            int w = extent(across, desired(true, content.height), MIN_WIDTH, gap);
            int h = max(MIN_HEIGHT, game.height);
            int x = right >= left ? game.x + game.width + gap : game.x - w - gap;
            side = new Rectangle(x, min(game.y, view.y + view.height - h), w, h);
        }
        if (above >= MIN_HEIGHT + gap) {
            int h = extent(above, desiredHeight, MIN_HEIGHT, gap);
            if (side == null || (long) panelWidth * h >= (long) side.width * side.height) {
                return new Rectangle(panelLeft, game.y - h - gap, panelWidth, h);
            }
        }
        return side;
    }

    /** Give the chosen edge priority, keeping the panel flush with both ends of the game. */
    private static Rectangle snapped(Rectangle view, Rectangle game, Snap snap, int gap, Rectangle content) {
        if (snap != Snap.TOP && snap != Snap.BOTTOM && snap != Snap.LEFT && snap != Snap.RIGHT) {
            return automatic(view, game, gap, content);
        }
        boolean side = snap == Snap.LEFT || snap == Snap.RIGHT;
        boolean before = snap == Snap.LEFT || snap == Snap.TOP;
        int space = side
            ? (before ? game.x - view.x : view.x + view.width - game.x - game.width)
            : (before ? game.y - view.y : view.y + view.height - game.y - game.height);
        int minimum = side ? MIN_WIDTH : MIN_HEIGHT;
        if (space < minimum || game.width < MIN_WIDTH || game.height < MIN_HEIGHT) {
            return automatic(view, game, gap, content);
        }
        gap = min(clampGap(gap), space - minimum);
        int size = extent(space, desired(side, side ? content.height : content.width), minimum, gap);
        if (side) {
            int left = before ? game.x - size - gap : game.x + game.width + gap;
            return new Rectangle(left, game.y, size, game.height);
        }
        int top = before ? game.y - size - gap : game.y + game.height + gap;
        return new Rectangle(game.x, top, game.width, size);
    }

    static Rectangle resolve(Rectangle game, Dimension logical, Rectangle view, boolean maximised,
                             Snap snap, int gap) {
        Rectangle actual = physical(game, logical, view);
        if (actual == null || view.width < MIN_WIDTH || view.height < MIN_HEIGHT) {
            return null;
        }
        if (maximised) {
            return new Rectangle(view);
        }
        return snapped(view, actual, snap, gap, actual);
    }

    public static Rectangle dock(Rectangle board, Rectangle content, Dimension logical, Rectangle view,
                                  Snap snap, int gap) {
        Rectangle outer = physical(board, logical, view);
        Rectangle actual = physical(content, logical, view);
        if (outer == null || actual == null || view.width < MIN_WIDTH || view.height < MIN_HEIGHT) return null;
        return snapped(view, outer, snap, gap, actual);
    }

    /** Inverse of the dock's endpoint rounding, also used by the cached overlay. */
    public static Rectangle logical(Rectangle panel, Rectangle view, Dimension canvas) {
        if (panel == null) return null;
        Rectangle relative = new Rectangle(panel);
        relative.translate(-view.x, -view.y);
        return physical(relative, view.getSize(), new Rectangle(canvas));
    }

    public static boolean canDock(Dimension logical, Dimension view, int width, int height, boolean side) {
        if (width > logical.width || height > logical.height) return false;
        int axis = side ? logical.width : logical.height;
        int span = side ? width : height;
        int pixels = side ? view.width : view.height;
        double scale = (double) pixels / axis;
        return max(round((axis - span) * scale), pixels - round(span * scale)) >= (side ? MIN_WIDTH : MIN_HEIGHT);
    }
}

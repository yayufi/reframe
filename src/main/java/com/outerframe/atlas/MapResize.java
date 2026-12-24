package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import com.outerframe.OuterFrameConfig.MapSizing;
import com.outerframe.OuterFrameConfig.Snap;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Objects;
import java.util.function.BiConsumer;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import static java.lang.Math.*;

/** Direct manipulation of the dock and Modern floating window on the EDT. */
final class MapResize extends MouseAdapter {
    private static final int GRIP_HALF = 45;
    private static final Point MOVE = new Point();
    // Keep room for the right-hand controls and a usable map beside them.
    private static final int MODERN_WIDTH = 480, MODERN_HEIGHT = 280;

    private final BigWindow host;
    private JPanel frame;
    private Snap edge;
    private boolean editable, overGrip;

    // Only the canvas and the pointer use desktop coordinates. All other bounds are relative
    // to the canvas, so a saved map follows RuneLite across monitors and negative origins.
    private Rectangle canvas, current, initial, preview;
    private String saved;
    private Point start, direction;
    BiConsumer<String, String> save = (key, value) -> {};

    MapResize(BigWindow host) {
        this.host = host;
    }

    Boolean sideDock() {
        return edge == null ? null : edge == Snap.LEFT || edge == Snap.RIGHT;
    }

    static Snap edgeOf(Rectangle game, Rectangle panel) {
        if (panel.y + panel.height <= game.y) return Snap.TOP;
        if (panel.y >= game.y + game.height) return Snap.BOTTOM;
        return panel.x < game.x ? Snap.LEFT : Snap.RIGHT;
    }

    /** Extend only the free end. Preserve the gap and the original span alongside the game. */
    static Rectangle fill(Rectangle canvas, Rectangle base, Snap edge) {
        Rectangle result = new Rectangle(base);
        switch (edge) {
            case TOP:
                result.y = canvas.y;
                result.height += base.y - canvas.y;
                break;
            case BOTTOM:
                result.height = canvas.y + canvas.height - base.y;
                break;
            case LEFT:
                result.x = canvas.x;
                result.width += base.x - canvas.x;
                break;
            case RIGHT:
                result.width = canvas.x + canvas.width - base.x;
                break;
        }
        return result;
    }

    private String stored() {
        return edge == null ? host.screen.config.mapModernBounds() : dockBounds(sideDock());
    }

    private String dockBounds(boolean vertical) {
        return vertical ? host.screen.config.mapVerticalBounds() : host.screen.config.mapHorizontalBounds();
    }

    static Rectangle decode(String text) {
        if (text == null || text.isEmpty() || text.length() > 43) return null;
        String[] fields = text.split(":", -1);
        if (fields.length != 4) return null;
        try {
            Rectangle r = new Rectangle(Integer.parseInt(fields[0]), Integer.parseInt(fields[1]),
                Integer.parseInt(fields[2]), Integer.parseInt(fields[3]));
            return r.x < 0 || r.y < 0 || r.isEmpty() ? null : r;
        } catch (NumberFormatException ignored) {
            // A malformed profile must not prevent the rest of the map from opening.
            return null;
        }
    }

    private static int clamp(int value, int minimum, int maximum) {
        return min(maximum, max(minimum, value));
    }

    private static int minimumHeight(boolean vertical) {
        return vertical ? 270 : MapPlacement.MIN_HEIGHT;
    }

    /** Only the displayed rectangle is clamped. The user's preferred bounds survive a smaller client. */
    static Rectangle fit(Rectangle canvas, Rectangle wanted, boolean vertical) {
        return fit(canvas, wanted, MapPlacement.MIN_WIDTH, minimumHeight(vertical));
    }

    private static Rectangle fit(Rectangle canvas, Rectangle wanted, int minW, int minH) {
        int w = clamp(wanted.width, minW, canvas.width);
        int h = clamp(wanted.height, minH, canvas.height);
        return new Rectangle(clamp(wanted.x, 0, canvas.width - w), clamp(wanted.y, 0, canvas.height - h), w, h);
    }

    /** Keep each opposite edge fixed while dragging. The zero vector represents the move grip. */
    static Rectangle drag(Rectangle canvas, Rectangle box, Point handle, int dx, int dy, boolean vertical) {
        return drag(canvas, box, handle, dx, dy, MapPlacement.MIN_WIDTH, minimumHeight(vertical));
    }

    private static Rectangle drag(Rectangle canvas, Rectangle box, Point handle, int dx, int dy, int minW, int minH) {
        if (handle.equals(MOVE)) {
            return new Rectangle(clamp(box.x + dx, 0, canvas.width - box.width),
                clamp(box.y + dy, 0, canvas.height - box.height), box.width, box.height);
        }
        int left = box.x, top = box.y, right = left + box.width, bottom = top + box.height;
        if (handle.x < 0) left = clamp(left + dx, 0, max(0, right - minW));
        if (handle.x > 0) right = clamp(right + dx, left + minW, canvas.width);
        if (handle.y < 0) top = clamp(top + dy, 0, max(0, bottom - minH));
        if (handle.y > 0) bottom = clamp(bottom + dy, top + minH, canvas.height);
        return new Rectangle(left, top, right - left, bottom - top);
    }

    Rectangle place(Rectangle view, Rectangle game, Rectangle base) {
        OuterFrameConfig config = host.screen.config;
        MapSizing mode = config.mapSizing();
        boolean free = mode == MapSizing.CUSTOM;
        boolean noDock = base == null && (!free || decode(dockBounds(config.verticalMap())) == null);
        if (game == null || noDock || view.width < MapPlacement.MIN_WIDTH
            || view.height < minimumHeight(free && config.verticalMap())) {
            // When the dock cannot fit, keep an in-progress drag on the floating map.
            if (!host.modernFloating()) clear();
            return null;
        }
        // A compact dock may temporarily fall back to another edge. A free window's
        // orientation always comes from the checkbox, even when it is wider than tall.
        Snap next = free ? Snap.from(config) : edgeOf(game, base);
        prepare(view, next, free && !config.lockMapSize());
        if (!free) return mode == MapSizing.FILL ? fill(view, base, edge) : new Rectangle(base);
        return placeFree(view, base);
    }

    Rectangle placeModern(Rectangle view, Rectangle nativeBounds) {
        // A null edge distinguishes the floating map from either dock.
        prepare(view, null, true);
        return placeFree(view, nativeBounds);
    }

    private void prepare(Rectangle view, Snap next, boolean enable) {
        if (edge != next || editable != enable || !view.equals(canvas)) {
            cancel();
            edge = next;
            canvas = new Rectangle(view);
            if (editable != enable) {
                editable = enable;
                listen(enable);
            }
        }
    }

    private Rectangle placeFree(Rectangle view, Rectangle base) {
        String text = stored();
        if (!Objects.equals(saved, text)) {
            cancel();
            saved = text;
        }
        Rectangle wanted = preview != null ? preview : decode(saved);
        if (wanted == null) {
            if (base == null) {
                clear();
                return null;
            }
            wanted = new Rectangle(base.x - view.x, base.y - view.y, base.width, base.height);
        }
        current = edge == null ? fit(view, wanted, MODERN_WIDTH, MODERN_HEIGHT) : fit(view, wanted, sideDock());
        return new Rectangle(view.x + current.x, view.y + current.y, current.width, current.height);
    }

    boolean canEdit() {
        if (!editable) return false;
        if (edge == null) return host.modernFloating() && Objects.equals(saved, stored());
        OuterFrameConfig config = host.screen.config;
        return !host.maximised && !host.minimized() && config.mapSizing() == MapSizing.CUSTOM
            && !config.lockMapSize() && edge == Snap.from(config) && Objects.equals(saved, stored());
    }

    private void hoverGrip(boolean over) {
        if (overGrip == over) return;
        overGrip = over;
        if (frame != null) frame.repaint(0, 0, frame.getWidth(), BigWindow.TOP);
    }

    private void cancel() {
        start = null;
        hoverGrip(false);
        preview = null;
        if (frame != null) {
            frame.setCursor(null);
            frame.setToolTipText(null);
        }
    }

    void clear() {
        cancel();
        if (editable) listen(false);
        editable = false;
        edge = null;
        current = null;
    }

    void attach(JPanel root) {
        if (frame != null) listen(false);
        cancel();
        frame = root;
        if (editable) listen(true);
    }

    /** Only the outer frame participates. The map keeps its normal pan and click behavior. */
    private void listen(boolean on) {
        if (frame == null) return;
        if (on) {
            frame.addMouseListener(this);
            frame.addMouseMotionListener(this);
        } else {
            frame.removeMouseListener(this);
            frame.removeMouseMotionListener(this);
        }
        frame.revalidate();
        frame.repaint();
    }

    private Point handle(MouseEvent event) {
        if (!canEdit() || frame == null || event.getComponent() != frame) return null;
        int x = event.getX(), y = event.getY(), w = frame.getWidth(), h = frame.getHeight();
        if (x < 0 || y < 0 || x >= w || y >= h) return null;
        if (y < BigWindow.TOP && abs(x - w / 2) <= GRIP_HALF) return MOVE;
        int dx = x < BigWindow.EDGE ? -1 : x >= w - BigWindow.EDGE ? 1 : 0;
        int dy = y < BigWindow.TOP ? -1 : y >= h - BigWindow.BOTTOM ? 1 : 0;
        return dx == 0 && dy == 0 ? null : new Point(dx, dy);
    }

    private static int cursor(Point p) {
        if (p.equals(MOVE)) return Cursor.MOVE_CURSOR;
        if (p.x == 0) return p.y < 0 ? Cursor.N_RESIZE_CURSOR : Cursor.S_RESIZE_CURSOR;
        if (p.y == 0) return p.x < 0 ? Cursor.W_RESIZE_CURSOR : Cursor.E_RESIZE_CURSOR;
        if (p.x < 0) return p.y < 0 ? Cursor.NW_RESIZE_CURSOR : Cursor.SW_RESIZE_CURSOR;
        return p.y < 0 ? Cursor.NE_RESIZE_CURSOR : Cursor.SE_RESIZE_CURSOR;
    }

    @Override public void mouseEntered(MouseEvent e) {
        if (start == null) mouseMoved(e);
    }

    @Override public void mouseMoved(MouseEvent e) {
        Point p = handle(e);
        hoverGrip(MOVE.equals(p));
        frame.setCursor(p == null ? null : Cursor.getPredefinedCursor(cursor(p)));
        frame.setToolTipText(p == null ? null : p.equals(MOVE) ? "Drag to move map" : "Drag to resize map");
    }

    @Override public void mouseExited(MouseEvent e) {
        if (start == null) {
            hoverGrip(false);
            e.getComponent().setCursor(null);
        }
    }

    @Override public void mousePressed(MouseEvent e) {
        if (!SwingUtilities.isLeftMouseButton(e) || e.isPopupTrigger()) return;
        Point p = handle(e);
        if (p == null || current == null) return;
        start = e.getLocationOnScreen();
        direction = p;
        initial = current;
        frame.setToolTipText(null);
    }

    @Override public void mouseDragged(MouseEvent e) {
        if (start == null) return;
        if (canEdit()) {
            int dx = e.getXOnScreen() - start.x, dy = e.getYOnScreen() - start.y;
            preview = edge == null ? drag(canvas, initial, direction, dx, dy, MODERN_WIDTH, MODERN_HEIGHT)
                : drag(canvas, initial, direction, dx, dy, sideDock());
        } else {
            cancel();
        }
        host.place();
    }

    @Override public void mouseReleased(MouseEvent e) {
        if (start == null || !SwingUtilities.isLeftMouseButton(e)) return;
        Rectangle result = canEdit() && !e.isPopupTrigger() ? preview : null;
        cancel();
        if (result != null && !result.equals(initial)) {
            // A horizontal edit must not discard the preferred height on a short display, or vice versa.
            Rectangle old = decode(saved);
            if (old != null && result.x == initial.x && result.width == initial.width) {
                result.x = old.x;
                result.width = old.width;
            }
            if (old != null && result.y == initial.y && result.height == initial.height) {
                result.y = old.y;
                result.height = old.height;
            }
            String key = edge == null ? OuterFrameConfig.MAP_MODERN_BOUNDS
                : sideDock() ? "mapVerticalBounds" : "mapHorizontalBounds";
            save.accept(key,
                result.x + ":" + result.y + ":" + result.width + ":" + result.height);
        }
        host.place();
    }

    void paint(Graphics graphics, int w) {
        if (!editable || host.maximised && edge != null) return;
        int center = w / 2;
        graphics.setColor(MapSidebar.INK);
        graphics.fillRoundRect(center - GRIP_HALF, 1, GRIP_HALF * 2, 7, 5, 5);
        graphics.setColor(overGrip ? GameSkin.LIT : MapSidebar.BRONZE);
        graphics.drawRoundRect(center - GRIP_HALF, 1, GRIP_HALF * 2, 6, 5, 5);
        graphics.setColor(overGrip ? GameSkin.LIT : new Color(0xc6b48d));
        for (int i = -39; i <= 39; i += 6) {
            graphics.fillRect(center + i - 1, 3, 2, 3);
        }
    }
}

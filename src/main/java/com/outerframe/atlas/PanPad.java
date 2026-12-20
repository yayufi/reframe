package com.outerframe.atlas;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

import static java.lang.Math.*;

/** A separate pan surface for the map over the game. Only the terrain itself accepts map clicks. */
final class PanPad extends JComponent {
    private static final Color SHADE = new Color(0x18120e);
    private static final Color BRONZE = new Color(0x796044);
    private static final Color RIM = new Color(0xab8755);
    private static final Color SUN = new Color(0xeeb85e);
    private static final Color AMBER = new Color(0x9e631d);
    private static final Color NORTH = new Color(0xec5740);
    private static final Color RED = new Color(0x9d2e1c);
    private static final Color RECESS = new Color(0x58100b07, true);
    private static final String PAN = "Drag to pan", ZOOM = "Scroll to zoom";
    private final MapView view;
    private Point last;
    private boolean dragging;

    PanPad(MapView view) {
        this.view = view;
        setOpaque(true);
        setFocusable(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        MouseAdapter input = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) last = e.getPoint();
            }

            @Override public void mouseDragged(MouseEvent e) {
                if (last == null || !dragging && last.distanceSq(e.getPoint()) <= 9) return;
                if (!dragging) {
                    dragging = true;
                    repaint();
                }
                view.panBy(e.getX() - last.x, e.getY() - last.y);
                last = e.getPoint();
            }

            @Override public void mouseReleased(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) endDrag();
            }

            @Override public void mouseWheelMoved(MouseWheelEvent e) {
                view.zoomBy(-e.getPreciseWheelRotation() * .5);
                e.consume();
            }
        };
        addMouseListener(input);
        addMouseMotionListener(input);
        addMouseWheelListener(input);
    }

    private void endDrag() {
        last = null;
        if (dragging) {
            dragging = false;
            view.finishPan();
            repaint();
        }
    }

    @Override public void setVisible(boolean visible) {
        if (!visible) endDrag();
        super.setVisible(visible);
    }

    @Override public void removeNotify() {
        endDrag();
        super.removeNotify();
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            int w = getWidth(), h = getHeight();
            GameSkin.field(g, w, h, dragging);
            g.setColor(RECESS);
            g.fillRect(2, 2, w - 4, h - 4);
            int cx = w / 2;
            g.setFont(w < 90 ? GameSkin.SMALL : GameSkin.BODY);
            int pan = g.getFontMetrics().stringWidth(PAN), zoom = g.getFontMetrics().stringWidth(ZOOM);
            if (h < 88) {
                // A side panel at minimum height can leave only one line for the pad.
                if (h >= 26) {
                    GameSkin.symbol(g, "CENTRE", cx, h / 2, true, dragging, h);
                    if (cx >= max(pan, zoom) + 32) {
                        GameSkin.text(g, PAN, cx - 21 - pan, h / 2, GameSkin.WHITE);
                        GameSkin.text(g, ZOOM, cx + 21, h / 2, GameSkin.WHITE);
                    }
                }
                return;
            }

            // Center the rose and its one or two lines of instructions as a group.
            boolean wide = w >= pan + zoom + 38;
            int hints = w < max(pan, zoom) + 8 ? 0 : wide ? 28 : 45;
            int cy = (h - hints) / 2;
            int radius = min(min(110, h / 4), min(cx, cy) - 10);
            if (radius >= 10) compass(g, cx, cy, radius);
            if (hints == 0) return;
            int y = cy + radius + 20;
            if (wide) {
                int mid = cx + (pan - zoom) / 2;
                GameSkin.text(g, PAN, mid - 12 - pan, y, GameSkin.WHITE);
                diamond(g, mid, y, 3);
                GameSkin.text(g, ZOOM, mid + 12, y, GameSkin.WHITE);
            } else {
                GameSkin.text(g, PAN, cx - pan / 2, y, GameSkin.WHITE);
                GameSkin.text(g, ZOOM, cx - zoom / 2, y + 17, GameSkin.WHITE);
            }
        } finally {
            g.dispose();
        }
    }

    private static void diamond(Graphics2D g, int x, int y, int r) {
        g.setColor(GameSkin.BRASS);
        for (int j = -r; j <= r; j++) {
            int half = r - abs(j);
            g.fillRect(x - half, y + j, half * 2 + 1, 1);
        }
    }

    private void compass(Graphics2D g, int x, int y, int radius) {
        if (radius < 22) {
            GameSkin.symbol(g, "CENTRE", x, y, true, dragging, radius * 2);
            return;
        }
        g.translate(x, y);
        int r = radius >= 54 ? radius - 16 : radius;
        if (x > radius + 36) {
            for (int sign = -1; sign <= 1; sign += 2) {
                int near = sign * (radius + 6), far = sign * min(x - 24, 340);
                g.setColor(SHADE);
                g.drawLine(near, 0, far, 0);
                g.setColor(BRONZE);
                g.drawLine(near, 1, far, 1);
                diamond(g, far, 0, 3);
            }
        }
        g.setColor(SHADE);
        g.fillOval(-r, -r, 2 * r, 2 * r);
        g.setColor(dragging ? GameSkin.LIT : RIM);
        g.drawOval(-r + 1, -r + 1, 2 * r - 2, 2 * r - 2);
        g.setColor(BRONZE);
        g.drawOval(-r + 4, -r + 4, 2 * r - 8, 2 * r - 8);
        for (int i = 0; i < 32; i++) {
            double angle = i * PI / 16;
            int tip = r - 5, base = tip - (i % 4 == 0 ? 6 : 3);
            g.drawLine((int) round(tip * cos(angle)), (int) round(tip * sin(angle)),
                (int) round(base * cos(angle)), (int) round(base * sin(angle)));
        }
        if (radius >= 54) {
            g.setFont(GameSkin.BOLD);
            GameSkin.text(g, "N", -5, -r - 10, NORTH);
            GameSkin.text(g, "E", r + 7, 0, SUN);
            GameSkin.text(g, "S", -4, r + 10, SUN);
            GameSkin.text(g, "W", -r - 17, 0, SUN);
            g.setFont(GameSkin.BODY);
        }
        int wing = max(4, r / 5);
        for (int i = 0; i < 4; i++) {
            g.setColor(BRONZE);
            g.fillPolygon(new int[]{0, -wing, -r / 2}, new int[]{0, 0, -r / 2}, 3);
            g.setColor(RIM);
            g.fillPolygon(new int[]{0, 0, -r / 2}, new int[]{0, -wing, -r / 2}, 3);
            g.rotate(PI / 2);
        }
        for (int i = 0; i < 4; i++) {
            int tip = 6 - r;
            int side = i < 2 ? wing : -wing;
            g.setColor(SHADE);
            g.fillPolygon(new int[]{0, wing + 1, 0, -wing - 1}, new int[]{tip - 3, -wing, 2, -wing}, 4);
            g.setColor(i == 0 ? NORTH : dragging ? GameSkin.LIT : SUN);
            g.fillPolygon(new int[]{0, -side, 0}, new int[]{tip, -wing, 0}, 3);
            g.setColor(i == 0 ? RED : AMBER);
            g.fillPolygon(new int[]{0, side, 0}, new int[]{tip, -wing, 0}, 3);
            g.rotate(PI / 2);
        }
        GameSkin.symbol(g, "CENTRE", 0, 0, true, dragging, r);
        g.translate(-x, -y);
    }
}

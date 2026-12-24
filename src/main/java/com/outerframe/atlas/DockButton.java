package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig.Snap;
import java.awt.*;
import javax.swing.JButton;

/** The same bronze key and hit target in both states. The bracket belongs to the dock. */
final class DockButton extends JButton {
    static final int SIZE = 45, TAB = 12, SPAN = SIZE + TAB;
    static final int INSET_Y = 5;
    private static final TexturePaint IRON = GameSkin.stone(0x403d37, 6);
    private static final TexturePaint FACE = GameSkin.stone(0x766848, 7);
    private static final TexturePaint HOT = GameSkin.stone(0x9a875d, 7);
    private static final Color INK = new Color(0x18130f);
    private final boolean restore;
    private boolean right, bottom, resizable, floating;

    DockButton(boolean restore) {
        this.restore = restore;
        setFocusable(false);
        setRolloverEnabled(true);
        setBorderPainted(false);
        setOpaque(false);
        setContentAreaFilled(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        getAccessibleContext().setAccessibleName(restore ? "Restore docked map" : "Minimize docked map");
    }

    static Rectangle target(Rectangle bounds, Snap edge) {
        return target(bounds, edge, false);
    }

    static Rectangle target(Rectangle bounds, Snap edge, boolean floating) {
        int x = edge == Snap.LEFT ? bounds.width - SIZE : 0;
        int y = edge == Snap.TOP ? bounds.height - SIZE : 0;
        if (floating) {
            x += 3;
            y += edge == Snap.TOP ? -INSET_Y : INSET_Y;
        }
        return new Rectangle(bounds.x + x, bounds.y + y, SIZE, SIZE);
    }

    void position(int width, int height, Snap edge, boolean resize) {
        position(width, height, edge, resize, false);
    }

    void position(int width, int height, Snap edge, boolean resize, boolean floating) {
        this.floating = floating;
        if (restore) {
            setBounds(0, 0, SIZE, SIZE); // The host already occupies exactly the former hit target.
            return;
        }
        if (floating) {
            right = bottom = resizable = false;
            setBounds(target(new Rectangle(width, height), edge, true));
            return;
        }
        right = edge == Snap.LEFT;
        bottom = edge == Snap.TOP;
        resizable = resize;
        setBounds(right ? width - SPAN : 0, bottom ? height - SPAN : 0, SPAN, SPAN);
    }

    Rectangle face() {
        return new Rectangle(getX() + (right ? TAB : 0), getY() + (bottom ? TAB : 0), SIZE, SIZE);
    }

    @Override public boolean contains(int x, int y) {
        // The two decorative tabs pass through to the resize handles. Keep the
        // outermost pixels usable as a diagonal handle in unlocked custom mode.
        int dx = right ? SPAN - 1 - x : x, dy = bottom ? SPAN - 1 - y : y;
        int margin = resizable ? 4 : 0;
        return dx >= margin && dx < SIZE && dy >= margin && dy < SIZE;
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        GameSkin.crisp(g);
        if (!restore && !floating) {
            Graphics2D rim = (Graphics2D) g.create();
            rim.translate(right ? SPAN : 0, bottom ? SPAN : 0);
            rim.scale(right ? -1 : 1, bottom ? -1 : 1);
            bracket(rim);
            rim.dispose();
            // Keep the rivet highlights and the recessed face lit from the same direction.
            g.translate(right ? TAB : 0, bottom ? TAB : 0);
            rivet(g, right ? -5 : SIZE + 5, bottom ? SIZE - 6 : 6);
            rivet(g, right ? SIZE - 6 : 6, bottom ? -5 : SIZE + 5);
        }
        boolean pressed = getModel().isPressed() && getModel().isArmed();
        g.translate(9, 9);
        face(g, getModel().isRollover() && !pressed, pressed);
        g.dispose();
    }

    static void rivet(Graphics2D g, int x, int y) {
        g.setColor(MapSidebar.INK);
        g.fillOval(x - 3, y - 3, 6, 6);
        g.setColor(MapSidebar.BRONZE);
        g.fillRect(x - 2, y - 2, 3, 3);
    }

    private static void bracket(Graphics2D g) {
        // Native pixels. Both arms follow the stone rim and meet in a bevel.
        int[] x = {0, 56, 56, 49, 44, 44, 38, 16, 11, 11, 0};
        int[] y = {0, 0, 11, 11, 16, 38, 44, 44, 49, 56, 56};
        g.setPaint(IRON);
        g.fillPolygon(x, y, x.length);
        g.setColor(INK);
        g.drawPolygon(x, y, x.length);
        g.setColor(new Color(0x898574));
        g.drawLine(1, 1, 55, 1);
        g.drawLine(1, 1, 1, 55);
        g.setColor(new Color(0x59574e));
        g.drawLine(2, 2, 54, 2);
        g.drawLine(2, 2, 2, 54);
        g.setColor(new Color(0x3f382e));
        g.fillRect(12, 1, 2, 2);
        g.fillRect(1, 27, 1, 2);
        g.fillRect(37, 1, 1, 1);
        g.fillRect(2, 10, 1, 1);
        g.setColor(new Color(0x26231f));
        g.drawPolyline(new int[]{55, 55, 48, 43, 43, 37, 15, 10, 10, 1},
            new int[]{1, 10, 10, 15, 37, 43, 43, 48, 55, 55}, 10);
        g.setColor(new Color(0x716d5f));
        g.drawPolyline(new int[]{54, 47, 42, 42, 37, 14, 9, 9},
            new int[]{9, 9, 14, 37, 42, 42, 47, 54}, 8);
    }

    private void face(Graphics2D g, boolean hot, boolean pressed) {
        g.setColor(new Color(0x716d5f));
        g.drawRect(-1, -1, 28, 28);
        g.setColor(INK);
        g.drawLine(-1, -1, 27, -1);
        g.drawLine(-1, -1, -1, 27);
        g.setColor(new Color(0x110f0b));
        g.fillRect(0, 0, 27, 27);
        g.setColor(new Color(hot ? 0xe8c98e : 0xa38e62));
        g.drawLine(1, 1, 24, 1);
        g.drawLine(1, 1, 1, 24);
        g.setColor(new Color(0x493b28));
        g.drawLine(1, 25, 25, 25);
        g.drawLine(25, 1, 25, 25);
        g.setPaint(hot ? HOT : FACE);
        g.fillRect(2, 2, 23, 23);
        g.setColor(new Color(hot ? 0xcdb184 : 0x907c55));
        g.drawLine(2, 2, 23, 2);
        g.drawLine(2, 3, 2, 23);
        g.setColor(new Color(0x59482e));
        g.drawLine(24, 2, 24, 24);
        g.drawLine(2, 24, 24, 24);
        g.setColor(new Color(0x63543c));
        g.fillRect(4, 3, 2, 1);
        g.fillRect(2, 7, 1, 2);
        g.fillRect(21, 23, 1, 2);
        g.setColor(new Color(0xc3a979));
        g.fillRect(8, 1, 3, 1);
        g.fillRect(1, 20, 1, 2);
        if (pressed) g.translate(0, 1);
        for (int offset = 1; offset >= 0; --offset) {
            g.setColor(offset == 1 ? new Color(0xa08b63) : new Color(0x190f0b));
            g.fillRect(5, 11 + offset, 17, 4);
            if (restore) g.fillRect(11, 5 + offset, 4, 17);
        }
    }
}

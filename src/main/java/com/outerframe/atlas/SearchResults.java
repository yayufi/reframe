package com.outerframe.atlas;

import com.outerframe.atlas.KindIndex.Group;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.LayoutManager;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.ColorScheme;

import static java.util.Comparator.comparingLong;

/** Shared map toolbar, icon key and search destination helpers. */
final class SearchResults {
    static final Color LINK = ColorScheme.GRAND_EXCHANGE_LIMIT;
    private static final Color DOT = new Color(70, 220, 90);
    private static final Color DOT_EDGE = new Color(0, 50, 10, 230);

    private SearchResults() {}

    /** Preserve keyboard focus if a map field already had it. */
    static void keepFocus(JComponent field, Runnable action) {
        boolean typing = field.isFocusOwner();
        action.run();
        if (typing) {
            field.requestFocusInWindow();
        }
    }

    static List<Group> nearestFirst(List<Group> groups, WorldPoint player) {
        var sorted = new ArrayList<>(groups);
        if (player != null) {
            sorted.sort(comparingLong(g -> distance(g.center(), player)));
        }
        return sorted;
    }

    static String plural(int n, String thing) {
        return n + " " + thing + (n == 1 ? "" : "s");
    }

    /** Squared ground distance with dungeon coordinates projected onto the surface. */
    static long distance(WorldPoint a, WorldPoint b) {
        long dx = a.getX() - b.getX(), dy = a.getY() % 6400 - b.getY() % 6400;
        return dx * dx + dy * dy;
    }

    /** Use the assigned map unless the nearest walkable floor changes the destination. */
    static BaseMap mapOf(Group group, BaseMaps maps, Map<WorldPoint, BaseMap> placeMaps, Predicate<WorldPoint> ground) {
        if (maps == null) {
            return null;
        }
        var c = group.center();
        var at = standing(c, ground);
        return at.equals(c) && placeMaps.containsKey(c) ? placeMaps.get(c) : maps.find(at);
    }

    /** Prefer the mapped floor if one can stand nearby, otherwise check the nearest floors first. */
    static WorldPoint standing(WorldPoint p, Predicate<WorldPoint> ground) {
        if (ground == null || groundNear(p, ground)) {
            return p;
        }
        for (int d = 1; d < 4; d++) {
            for (int floor : new int[]{p.getPlane() + d, p.getPlane() - d}) {
                if (floor < 0 || floor >= 4) {
                    continue;
                }
                var other = new WorldPoint(p.getX(), p.getY(), floor);
                if (groundNear(other, ground)) {
                    return other;
                }
            }
        }
        return p;
    }

    /** Ground at the spot or within two tiles of it, on its floor. */
    private static boolean groundNear(WorldPoint p, Predicate<WorldPoint> ground) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (ground.test(new WorldPoint(p.getX() + dx, p.getY() + dy, p.getPlane()))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Small green arrow for a type of place in search results. */
    static BufferedImage dotIcon() {
        return PoiIcons.sprite(14, 14, 1, g -> {
            var arrow = new Path2D.Double();
            arrow.moveTo(7, 13);
            arrow.lineTo(1.72, 6.84);
            arrow.lineTo(5.02, 6.84);
            arrow.lineTo(5.02, 1.56);
            arrow.lineTo(8.98, 1.56);
            arrow.lineTo(8.98, 6.84);
            arrow.lineTo(12.28, 6.84);
            arrow.closePath();
            g.setColor(DOT);
            g.fill(arrow);
            g.setColor(DOT_EDGE);
            g.setStroke(new BasicStroke());
            g.draw(arrow);
        });
    }

    /** A see-through panel, left-aligned in a column. */
    static JPanel panel(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        return panel;
    }

    static JPanel column() {
        JPanel panel = panel(null);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        return panel;
    }

    static void add(JPanel panel, int space, Component c) {
        panel.add(Box.createVerticalStrut(space));
        panel.add(c);
    }

    /** Keep map names as plain text, including any leading {@code <html>}. */
    static JMenuItem plainItem(String text) {
        JMenuItem item = new JMenuItem();
        item.putClientProperty("html.disable", Boolean.TRUE);
        item.setText(text);
        return item;
    }

    /** The same for a choice's names. */
    static <T extends JComboBox<?>> T plainChoices(T box) {
        if (box.getRenderer() instanceof JComponent) {
            ((JComponent) box.getRenderer()).putClientProperty("html.disable", Boolean.TRUE);
        }
        return box;
    }

    static <T extends JComponent> T bold(T label) {
        label.setFont(label.getFont().deriveFont(Font.BOLD));
        return label;
    }
}

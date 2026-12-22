package com.outerframe.atlas;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import net.runelite.api.coords.WorldPoint;

/** The snapshot returned by Shortest Path. Game and minimap overlays remain entirely its own. */
final class RoutePreview implements MapView.Overlay {
    private static final Color WALK = new Color(255, 230, 67);
    private static final Color EDGE = new Color(25, 15, 6, 208);
    private static final Color PARTIAL = new Color(255, 158, 72);
    private static final Color DESTINATION = new Color(229, 60, 49);
    private static final Color TRANSFER = new Color(230, 181, 255);
    private List<WorldPoint> steps = List.of();
    private WorldPoint target, lastPlayer;
    private WorldPoint[] visible;
    private BaseMap projected;
    private int first;
    private boolean reached;

    void set(WorldPoint next, List<WorldPoint> path, boolean complete) {
        target = next;
        steps = path;
        reached = complete;
        projected = null;
        visible = null;
        lastPlayer = null;
        first = 0;
    }

    // Only trim points actually visited. Do not suggest a shortcut if the player
    // leaves the path or a transport jumps between disconnected maps.
    static int progress(List<WorldPoint> path, int from, WorldPoint player) {
        if (player == null) return from;
        for (int i = from; i < path.size(); i++) if (player.equals(path.get(i))) return i;
        return from;
    }

    private WorldPoint locate(MapView view, WorldPoint p) {
        return view.shows(p) ? view.shown(p) : null;
    }

    static boolean adjacent(WorldPoint a, WorldPoint b) {
        return a != null && b != null && a.getPlane() == b.getPlane() && a.distanceTo2D(b) <= 1;
    }

    @Override
    public void paint(Graphics2D g, MapView view) {
        view.routeArrow = null;
        view.routeFlag = null;
        if (target == null || view.map == null) return;
        if (projected != view.map || visible == null) {
            projected = view.map;
            visible = new WorldPoint[steps.size()];
            for (int i = 0; i < steps.size(); i++) visible[i] = locate(view, steps.get(i));
        }
        if (lastPlayer != view.player) {
            lastPlayer = view.player;
            first = progress(steps, first, lastPlayer);
        }
        var line = new Path2D.Double();
        for (int i = first; i < steps.size(); i++) {
            var here = visible[i];
            if (here == null || here.getPlane() != view.plane) continue;
            double x = view.screenX(here.getX() + .5), y = view.screenY(here.getY() + .5);
            if (i == first || !adjacent(visible[i-1], here) || !adjacent(steps.get(i-1), steps.get(i))) {
                line.moveTo(x, y);
            } else line.lineTo(x, y);
        }
        float width = (float) Math.min(4, Math.max(2, view.scale() * .42));
        g.setStroke(new BasicStroke(width + 2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(EDGE);
        g.draw(line);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(reached ? WALK : PARTIAL);
        g.draw(line);
        for (int i = first; i < steps.size(); i++) {
            WorldPoint here = visible[i];
            if (here == null || here.getPlane() != view.plane) continue;
            if (i > first && !adjacent(steps.get(i-1), steps.get(i))
                || i + 1 < steps.size() && !adjacent(steps.get(i+1), steps.get(i))) {
                int x = (int) Math.round(view.screenX(here.getX() + .5));
                int y = (int) Math.round(view.screenY(here.getY() + .5));
                g.setColor(EDGE);
                g.fillOval(x-5, y-5, 10, 10);
                g.setColor(TRANSFER);
                g.fillOval(x-3, y-3, 6, 6);
            }
        }
        paintDestination(g, view, target);
    }

    private void paintDestination(Graphics2D g, MapView view, WorldPoint point) {
        WorldPoint end = locate(view, point);
        RoundRectangle2D hit;
        if (end == null || end.getPlane() != view.plane) {
            // Separate charts and floors have no reliable compass bearing.
            var edge = view.placeRouteArrow(view.width() * .5, view.height() * 2.0, true);
            int x = (int) Math.round(edge.getX()), y = (int) Math.round(edge.getY());
            paintFlag(g, x, y - 5);
            PlayerMarker.label(g, view.text, "Route", x, y + 10);
            hit = flagHit(x, y);
        } else {
            double x = view.screenX(end.getX() + .5), y = view.screenY(end.getY() + .5);
            // If even the flag tip or target dot runs under a button, use a clickable edge marker.
            boolean covered = view.obstructed(x - 13, y - 32, 26, 40);
            if (!covered && x >= 13 && x < view.width() - 13 && y >= 32 && y < view.height() - 8) {
                view.routeFlag = new java.awt.Rectangle((int) Math.round(x) - 13, (int) Math.round(y) - 32, 26, 40);
                paintFlag(g, (int) Math.round(x), (int) Math.round(y));
                return;
            }
            var edge = view.placeRouteArrow(x, y, false);
            double bearing = Math.atan2(y - view.height() * .5, x - view.width() * .5);
            hit = PlayerMarker.pointer(g, view.text, edge.getX(), edge.getY(), bearing, 1, DESTINATION, "Route");
        }

        // A route can be replaced or cleared between mouse press and release.
        view.routeArrow = new MapView.Control(hit, () -> {
            if (point.equals(target)) view.focus(point);
        }, point, "Show route destination");
    }

    static RoundRectangle2D flagHit(int x, int y) {
        return new RoundRectangle2D.Double(x - 22, y - 39, 44, 59, 8, 8);
    }

    private static void paintFlag(Graphics2D g, int x, int y) {
        g.setColor(EDGE);
        g.fillOval(x-6, y-6, 12, 12);
        g.setColor(Color.WHITE);
        g.fillOval(x-5, y-5, 10, 10);
        g.setColor(new Color(219, 53, 43));
        g.fillOval(x-3, y-3, 6, 6);
        int[] px = {x, x-11, x+11}, py = {y-7, y-30, y-30};
        g.setStroke(new BasicStroke(3));
        g.setColor(EDGE);
        g.drawPolygon(px, py, 3);
        g.setColor(DESTINATION);
        g.fillPolygon(px, py, 3);
        g.setStroke(new BasicStroke(1));
        g.setColor(new Color(255, 210, 141));
        g.drawPolygon(px, py, 3);
    }
}

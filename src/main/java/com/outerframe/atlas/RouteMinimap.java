package com.outerframe.atlas;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import net.runelite.api.Perspective;
import net.runelite.api.WorldView;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** A passive route overlay on the game's minimap. RuneLite handles widget position, zoom and rotation. */
final class RouteMinimap extends Overlay {
    private final RouteFeature owner;
    private final RouteFeature.Tint tint = new RouteFeature.Tint();

    RouteMinimap(RouteFeature owner) {
        this.owner = owner;
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        Route route = owner.drawn;
        if ((route == null && owner.fading.isEmpty()) || !owner.config.routeMinimap()) {
            return null;
        }
        var client = owner.client;
        var view = client.getTopLevelWorldView();
        if (view == null || client.getLocalPlayer() == null
            || (view.isInstance() && !owner.house.own() && !owner.inCopy)) {
            return null;
        }
        double zoom = client.getMinimapZoom();
        if (!(zoom > 0)) {
            return null;
        }
        // The native minimap extends 80 pixels from its center. Allow one tile for partial steps.
        int reach = (int) Math.ceil(80.0 / zoom) + 1;
        int me = owner.near();
        int plane = view.getPlane();
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            owner.eachTile(route, me, reach, (point, color, strength) ->
                dot(g, view, plane, point, tint.of(color, 150 * strength), 1.25));

            // Draw the two ends over the walk so the travel action is visible at a shared tile.
            // Never connect a teleport with a line across the minimap.
            if (route != null) {
                int blocked = RouteFeature.RouteText.blockedFrom(route);
                Color jump = owner.jump();
                for (int i = 0; i < route.steps.size(); i++) {
                    Route.Step step = route.steps.get(i);
                    if (!step.isJump() || step.points.length == 0) {
                        continue;
                    }
                    Color color = blocked >= 0 && i >= blocked ? RouteFeature.CANNOT : jump;
                    if (Tiles.distance(step.first(), me) <= reach) {
                        dot(g, view, plane, step.first(), color, 2);
                    }
                    if (step.last() != step.first() && Tiles.distance(step.last(), me) <= reach) {
                        dot(g, view, plane, step.last(), color, 2);
                    }
                }
            }
        } finally {
            g.dispose();
        }
        return null;
    }

    private void dot(Graphics2D g, WorldView view, int plane, int point, Color color, double radius) {
        if (point < 0 || Tiles.isSea(point) || Tiles.z(point) != plane || color.getAlpha() == 0) {
            return;
        }
        var local = owner.yourHouse.local(view, point);
        var pixel = local == null ? null : Perspective.localToMinimap(owner.client, local);
        if (pixel != null) {
            g.setColor(color);
            g.fill(PlayerMarker.circle(pixel.getX(), pixel.getY(), radius));
        }
    }
}

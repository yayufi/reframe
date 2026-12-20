package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Color;
import static com.outerframe.OuterFrameConfig.*;

/** Built-in pathfinding preferences. Old planner settings in upgraded profiles are ignored. */
final class RouteDefaults {
    // The RuneLite config proxy follows the active profile. Only appearance settings are exposed.
    private volatile OuterFrameConfig display = new OuterFrameConfig() {};

    void bind(OuterFrameConfig config) { display = config; }
    boolean routeGame() { return display.routeGame(); }
    boolean routeMinimap() { return display.routeMinimap(); }
    RouteStyle routeStyle() { return display.routeStyle(); }
    int routeLineWidth() { return Math.max(1, Math.min(16, display.routeLineWidth())); }
    Color routeColor() { return display.routeColor(); }
    Color routeJumpColor() { return display.routeJumpColor(); }
    int routeTileFill() { return Math.max(0, Math.min(255, display.routeTileFill())); }
    int routeTileBorder() { return Math.max(0, Math.min(255, display.routeTileBorder())); }
    double routeTileWidth() {
        double width = display.routeTileWidth();
        return Double.isFinite(width) ? Math.max(0.5, Math.min(8.0, width)) : 1.5;
    }
    boolean routeTeleports() { return true; }
    boolean routeSailing() { return true; }
    boolean routeSailToLand() { return false; }
    boolean routeBoatTeleport() { return true; }
    boolean routeDockFirst() { return true; }
    int routeSaveBoatTeleport() { return 150; }
    boolean routeClearOnArrival() { return true; }
    boolean routeAvoidWilderness() { return true; }
    boolean routeBankTeleports() { return true; }
    boolean routeIgnoreLevels() { return false; }
    boolean routeIgnoreItems() { return false; }
    int routeSaveTeleport() { return 10; }
    int routeSaveShortcut() { return 0; }
    int routeSaveTransport() { return 5; }
    int routeSaveCanoe() { return 10; }
    int routeSaveCarpet() { return 10; }
    int routeSaveShip() { return 10; }
    int routeSaveBank() { return 20; }
}

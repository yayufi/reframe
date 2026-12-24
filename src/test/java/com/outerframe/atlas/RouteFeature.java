package com.outerframe.atlas;

import static com.outerframe.atlas.PoiType.t;
import static java.awt.RenderingHints.*;
import static java.util.Collections.*;
import static com.outerframe.atlas.RouteSource.*;
import static com.outerframe.atlas.BankDetour.*;
import static com.outerframe.atlas.Route.Step.Kind.*;
import static com.outerframe.atlas.Tiles.*;
import static com.outerframe.atlas.PlayerMarker.circle;
import static com.outerframe.atlas.SearchResults.plural;
import static com.outerframe.atlas.RouteFeature.RouteText.*;
import static com.outerframe.OuterFrameConfig.*;
import static com.outerframe.atlas.Route.Outcome.*;
import static java.awt.BasicStroke.*;
import static java.util.Locale.ROOT;
import static javax.swing.SwingUtilities.invokeLater;
import static net.runelite.api.gameval.VarbitID.*;
import static java.lang.Math.*;
import static java.lang.System.currentTimeMillis;
import static net.runelite.api.Perspective.*;

import com.outerframe.atlas.Route.*;
import com.outerframe.atlas.Route.Step.*;
import java.awt.*;
import java.awt.geom.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import java.util.stream.*;
import javax.inject.*;
import javax.swing.*;
import javax.swing.Timer;
import lombok.*;
import lombok.extern.slf4j.*;
import net.runelite.api.*;
import net.runelite.api.Point;
import net.runelite.api.coords.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.*;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.callback.*;
import net.runelite.client.config.*;
import net.runelite.client.eventbus.*;
import net.runelite.client.plugins.*;
import net.runelite.client.ui.*;
import net.runelite.client.ui.overlay.*;
import net.runelite.client.ui.overlay.worldmap.*;

/**
 * One map destination at a time. A Shift-click requests directions without sending any game input.
 * The client thread captures player state and the worker performs searches. Swing owns the
 * controller, the destination controls and map drawing.
 */
@Slf4j
@RequiredArgsConstructor(onConstructor_ = @Inject)
public final class RouteFeature {
    /** Per account: the house's features ("box:ornate,glory,portal:Varrock") and its plan. */
    static final String HOUSE_KEY = "routeHouse";
    static final String PLAN_KEY = "housePlan";
    /** VarbitID's RUNE_POUCH_TYPE_1 to 6 and RUNE_POUCH_QUANTITY_1 to 6 (RouteItemsTest checks them). */
    static final int[] POUCH_TYPES = {29, 1622, 1623, 14285, 15373, 15374},
        POUCH_AMOUNTS = {1624, 1625, 1626, 14286, 15375, 15376};
    static final Set<Integer> RUNE_POUCHES = Set.of(12791, 24416, 27281, 27509);
    static final int STATE_TICKS = 3, QUEST_TICKS = 100;

    static final Color CANNOT = new Color(255, 112, 112), SHADOW = new Color(0, 0, 0, 130);

    Color walk() {
        return opaque(config.routeColor(), DEFAULT_WALK_COLOR);
    }

    Color jump() {
        return opaque(config.routeJumpColor(), DEFAULT_JUMP_COLOR);
    }

    static Color opaque(Color c, Color fallback) {
        return c == null ? fallback : new Color(c.getRed(), c.getGreen(), c.getBlue());
    }

    static WorldPoint worldPoint(int node) {
        return new WorldPoint(x(node), y(node), z(node));
    }

    static int pack(WorldPoint p) {
        return Tiles.pack(p.getX(), p.getY(), p.getPlane());
    }

    static Color alpha(Color c, float alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), max(0, min(255, round(alpha))));
    }

    /** A route tile for HD World Markers; {@code alpha}: how visible (fading); null where it cannot be drawn. */
    MarkersBridge.Tile hdTile(int point, float alpha, Color walk) {
        var at = markerPoint(point);
        return at == null ? null : new MarkersBridge.Tile(at, alpha(walk, tileBorder * alpha),
            alpha(walk, tileFill * alpha), tileBorder == 0 ? 0 : tileWidth, null);
    }

    /**
     * Where HD World Markers draws a route tile. A tile of one's house plan is sent as the one instance tile of the
     * scene as loaded now (WorldPoint.fromLocal): a template point would land in every room built alike (the ring's
     * garden and the tree's). Null for a plan tile outside one's own house. Client thread.
     */
    WorldPoint markerPoint(int point) {
        var view = client.getTopLevelWorldView();
        if (!HousePlan.contains(point)) {
            // In an instance copying a place: the template's tile, which HD World Markers finds in the instance.
            var template = view != null && view.isInstance()
                ? InstanceCopies.template(x(point), y(point), z(point)) : null;
            return template != null ? new WorldPoint(template[0], template[1], template[2]) : worldPoint(point);
        }
        var local = view == null || !house.own() ? null : yourHouse.local(view, point);
        return local == null ? null : WorldPoint.fromLocal(view, local.getX(), local.getY(), z(point));
    }

    /** The tiles' look, read once for each message. Client thread. */
    int tileBorder, tileFill, tileWidth;
    static final Color END = new Color(255, 90, 70);
    /** A destination on the sea, where one's boat stops rather than one stands. */
    static final Color SEA_END = new Color(70, 160, 255);

    final Client client;
    final RouteDefaults config = new RouteDefaults();
    final ConfigManager configManager;
    /** The planted spirit trees grown for this account; read near their patches. */
    final Planted planted = new Planted();
    final OverlayManager overlayManager;
    final EventBus eventBus;
    final HouseTracker house = new HouseTracker();
    /** Where the player came from into the Rune essence mine or the Shipyard, whose exits lead back there. */
    final ReturnTracker returns = new ReturnTracker();
    final RouteHouse yourHouse = new RouteHouse(this, house);
    final List<Overlay> overlays = List.of(new GameOverlay(), new RouteMinimap(this));
    /** The Clue Scroll plugin's spots for the clue now and other plugins' world map icons, as the game's map shows them. */
    volatile List<WorldMapPoint> marks = List.of();
    static final Set<String> CORE_POINTS = Set.of("net.runelite.client.plugins.worldmap.MapPoint",
        "net.runelite.client.plugins.party.PartyWorldMapPoint");
    static final String CLUE_POINT = "net.runelite.client.plugins.cluescrolls.ClueScrollWorldMapPoint";
    final WorldMapPointManager worldMapPoints;

    volatile ExecutorService searches;
    volatile MapScreen[] screens = new MapScreen[0];
    volatile RouteController controller;
    volatile RouteSource source;

    void repaint() {
        forScreens(screen -> screen.view.repaint());
    }

    void forScreens(Consumer<MapScreen> action) {
        List.of(screens).forEach(action);
    }
    volatile int[] shipwrights = new int[0];

    void setIcons(List<MapData.Icon> icons) {
        shipwrights = tiles(icons, "Shipwright");
        // The game's icons on the water (the Barracuda Trials' starts), which are sailed to.
        seaSpots = tiles(icons, "Barracuda Trial");
    }

    /** Where the game's icons of a key on its map stand, on the ground floor. */
    static int[] tiles(List<MapData.Icon> icons, String kind) {
        return icons.stream().filter(icon -> kind.equalsIgnoreCase(icon.kind) && icon.location.getPlane() == 0)
            .mapToInt(icon -> pack(icon.location)).distinct().toArray();
    }
    /** The game's icons on the water, as tiles. */
    volatile int[] seaSpots = new int[0];
    volatile PlayerState state = PlayerState.UNKNOWN;
    /** A tile, a sea block, -1 in the house, -2 unknown. Written on the client thread. */
    volatile int start = -2;
    /** The route ahead now, or null; {@link #drawn}: of it what the game shows (up to its next teleport). */
    volatile Route shown, drawn;

    void show(Route route) {
        // The same cut while the route stays: HD World Markers is sent its tiles again only for another.
        drawn = route == null ? null : route == shown && drawn != null ? drawn : route.untilTeleport();
        shown = route;
    }
    Boolean pandemonium;
    int ticks, lastQuest = -QUEST_TICKS;

    final PluginManager pluginManager;
    final ClientThread clientThread;
    volatile WorldPoint lastLocation;

    /** Path style Lines, or Lines with arrows: the walks are drawn as lines through the tiles. */
    boolean lines() {
        return config.routeStyle() != RouteStyle.TILES;
    }

    boolean arrows() {
        return config.routeStyle() == RouteStyle.ARROWS;
    }

    /** The first of these plugins that is on, or null. */
    String pluginOn(List<String> names) {
        return pluginManager.getPlugins().stream()
            .filter(p -> names.contains(p.getName()) && pluginManager.isPluginEnabled(p)).map(Plugin::getName).findFirst()
            .orElse(null);
    }

    /** Whether HD World Markers draws the ground tiles now (checked every 10 ticks). */
    volatile boolean hdTiles;
    boolean hdHome;
    int lastHdCheck = Integer.MIN_VALUE / 2;
    /** The route last sent to HD World Markers. Client thread. */
    Route sentAhead;
    /** The fades as last sent ({@link #fadeSteps}). */
    long sentFade = 1;
    /** When fading alone last sent the tiles. */
    long fadeSent;
    /**
     * How far from the player route tiles go to HD World Markers: as far as our own overlay draws, beyond any
     * scene, also an HD renderer's expanded one; it draws what lies in the scene, the nearest 1000 first.
     */
    static final int MARKER_REACH = Constants.EXTENDED_SCENE_SIZE;
    /** The scene's base when tiles were last sent (one's house moves with it). Client thread. */
    long sentBase;
    /** Whether tiles were sent since the last clear. */
    boolean sentTiles;
    /** Whether the walks went as lines last time (so lines are taken away when tiles come back). */
    boolean sentLines;
    int sentFrom = -1;

    /** HD World Markers does not animate what it was sent: it gets fading tiles again at each of this many steps. */
    static final int FADE_STEPS = 4;

    @Subscribe
    public void onClientTick(ClientTick event) {
        // Also a new cut of the route (a teleport taken: the tick's send ran before it), at the next frame.
        if (hdTiles && (drawn != sentAhead || fadeSteps(fading, appearing, currentTimeMillis()) != sentFade)) {
            updateHdTiles(sentFrom);
        }
    }

    /** Which step each fade is at (one done counts as none): a new value means a visible change. */
    static long fadeSteps(Map<Integer, Long> fading, Map<Integer, Long> appearing, long now) {
        long steps = 1;
        for (long since : fading.values()) {
            long step = (now - since) * FADE_STEPS / FADE_MS;
            steps = step < FADE_STEPS ? steps * 31 + step : steps;
        }
        for (long since : appearing.values()) {
            long step = (now - since) * FADE_STEPS / FADE_IN_MS;
            steps = step < FADE_STEPS ? steps * 31 + step + FADE_STEPS : steps;
        }
        return steps;
    }

    /** HD World Markers dropped every plugin's tiles (logout, world hop, lost connection, profile change): send again. */
    void tileMarkersCleared() {
        clientThread.invokeLater(this::unsent);
    }

    /** Client thread: nothing counts as sent. */
    void unsent() {
        sentAhead = null;
        sentFrom = -1;
        sentTiles = sentLines = false;
        sentHead = null;
        lastHdCheck = Integer.MIN_VALUE / 2;
    }

    /** The text over the head HD World Markers was sent, with its colour; null none. Client thread. */
    String sentHead;

    /** Client thread: the text over the player's head goes to HD World Markers when it changes; null takes it away. */
    void head(String text, Color color, Player player) {
        String now = text == null ? null : text + color;
        if (!Objects.equals(now, sentHead)) {
            sentHead = now;
            eventBus.post(MarkersBridge.head(text, color, player));
        }
    }

    /** Client thread. Repaint the map and refresh the current route without asking the planner again. */
    void displayChanged() {
        repaint();
        if (hdTiles || drawn != null || !fading.isEmpty()) {
            updateHdTiles(start, true);
        }
    }

    void updateHdTiles(int player) {
        updateHdTiles(player, false);
    }

    private void updateHdTiles(int player, boolean restyle) {
        // A pending route update may still arrive after the player switched off scene directions.
        if (!config.routeGame()) {
            if (hdTiles) {
                if (sentTiles || sentLines || sentHead != null) {
                    clearHd();
                }
                hdTiles = hdTexts = false;
                unsent();
            }
            return;
        }
        boolean home = house.own();
        if (ticks - lastHdCheck >= 10 || home != hdHome) {
            hdHome = home;
            lastHdCheck = ticks;
            // Also in one's house: its tiles go as the scene's own instance tiles (markerPoint).
            boolean on = pluginOn(List.of(MarkersBridge.PLUGIN_NAME)) != null;
            hdTexts = on && drawsTexts();
            if (!on && hdTiles) {
                clearHd();
                sentAhead = null;
                sentTiles = sentLines = false;
            }
            hdTiles = on;
        }
        if (!hdTiles) {
            return;
        }
        Route route = drawn;
        // Moved far, or the position became known or unknown; not every tick while it stays unknown (the house).
        boolean moved = player != sentFrom && (player < 0 || sentFrom < 0 || distance(player, sentFrom) > 16);
        // The scene loaded again (a teleport in, building mode): the house's instance tiles lie elsewhere now.
        var scene = client.getTopLevelWorldView();
        long base = scene == null ? 0 : (long) scene.getBaseX() << 32 | scene.getBaseY() & 0xffffffffL;
        moved |= home && base != sentBase;
        sentBase = base;
        long now = currentTimeMillis(), fade = fadeSteps(fading, appearing, now);
        // Fading alone sends again at most once a fade step (each tile's own steps would send several times a second,
        // the whole list each time).
        if (!restyle && route == sentAhead && !moved
            && (fade == sentFade || now - fadeSent < FADE_MS / FADE_STEPS)) {
            return;
        }
        fadeSent = now;
        sentFade = fade;
        sentAhead = route;
        sentFrom = player;
        if (route == null && fading.isEmpty()) {
            if (sentTiles) {
                eventBus.post(MarkersBridge.clear());
            }
            sentTiles = sentLines = false;
            return;
        }
        tileBorder = config.routeTileBorder();
        tileFill = config.routeTileFill();
        tileWidth = (int) max(1, round(config.routeTileWidth()));
        // As a line: the walks go as lines, the tiles keep only the teleports' named tiles.
        boolean asLines = lines();
        var lines = new ArrayList<List<WorldPoint>>();
        var lineColors = new ArrayList<Color>();
        var lineArrows = new ArrayList<Integer>();
        int every = arrows() ? ARROW_EVERY : 0;
        if (asLines) {
            eachLine(route, (points, color) -> {
                var line = new ArrayList<WorldPoint>();
                // One past the end closes the last line.
                for (int i = 0; i <= points.length; i++) {
                    var at = i < points.length && reach(points[i], player) ? markerPoint(points[i]) : null;
                    // Out of reach or not drawable: the line breaks there (HD World Markers joins only neighbours).
                    if (at != null) {
                        line.add(at);
                    } else if (!line.isEmpty()) {
                        lines.add(line);
                        lineColors.add(color);
                        lineArrows.add(every);
                        line = new ArrayList<>();
                    }
                }
            });
            // The pieces fading behind the player: an arrow passed keeps its own (one on its first tile).
            Color walked = walk();
            eachFade(route, now, (piece, alpha) -> {
                var a = markerPoint(piece[0]);
                var b = markerPoint(piece[1]);
                if (a != null && b != null) {
                    lines.add(List.of(a, b));
                    lineColors.add(alpha(walked, walked.getAlpha() * alpha));
                    lineArrows.add(piece[2]);
                }
            });
        }
        if (asLines || sentLines) {
            eventBus.post(MarkersBridge.lines(lines, lineColors, lineArrows, config.routeLineWidth()));
            sentLines = asLines;
        }
        // The teleports' named tiles first: HD World Markers takes 1000.
        var tiles = new ArrayList<MarkersBridge.Tile>();
        int blocked = blockedFrom(route);
        var steps = route == null ? List.<Step>of() : route.steps;
        for (int index = 0; index < steps.size(); index++) {
            Step step = steps.get(index);
            int at = namedAt(step);
            var marked = onItsTile(step) && reach(at, player) ? markerPoint(at) : null;
            if (marked != null) {
                tiles.add(new MarkersBridge.Tile(marked, blocked >= 0 && index >= blocked ? CANNOT : jump(),
                    said(whole(route), step, false)));
            }
        }
        if (!asLines) {
            eachTile(route, player, MARKER_REACH, (point, color, strength) -> tiles.add(hdTile(point, strength, color)));
        }
        tiles.removeIf(Objects::isNull);
        eventBus.post(MarkersBridge.tiles(tiles));
        sentTiles = true;
    }

    /** Takes everything off HD World Markers. Client thread. */
    void clearHd() {
        head(null, null, null);
        eventBus.post(MarkersBridge.clear());
    }

    static boolean reach(int point, int player) {
        return player < 0 || distance(point, player) <= MARKER_REACH;
    }

    /**
     * Runs {@code job} on {@code pool}; its result goes to {@code back} on Swing, null when it threw (logged). False
     * when the pool takes no more work.
     */
    <T> boolean inBackground(ExecutorService pool, Callable<T> job, Consumer<T> back) {
        return TileCache.execute(pool, () -> {
            T result = null;
            try {
                result = job.call();
            } catch (Throwable e) {
                log.warn("A route job failed", e);
            }
            var made = result;
            invokeLater(() -> back.accept(made));
        });
    }

    void start(MapScreen... on) {
        int generation = loads.incrementAndGet();
        screens = on;
        // At the lowest priority a busy client starved searches for seconds.
        searches = Executors.newSingleThreadExecutor(AtlasService.threads("Reframe route",
            Thread.NORM_PRIORITY - 1));
        for (var screen : on) {
            screen.view.addOverlay(this::paintMap);
            // The destination's arrow.
            screen.view.addWidget((g, w, h, bottom, clicks) -> paintDestination(screen.view, g, clicks));
            screen.view.router = this::routeTo;
            screen.setRouteClear(null);
        }
        overlays.forEach(overlayManager::add);
        eventBus.register(this);
        eventBus.register(yourHouse);
        // The map version's route data, when it came before this start.
        loadPlanner();
        // Started while logged in: this account's house, as at login.
        clientThread.invokeLater(() -> {
            if (client.getGameState() == GameState.LOGGED_IN && generation == loads.get()) {
                yourHouse.loadHouse();
            }
        });
    }

    /**
     * Loads the planner from the map version's route.zip (the map server's, {@link RouteFiles}), again for each new one,
     * so the route data is fixed without a plugin update.
     */
    void loadPlanner() {
        int generation = loads.get();
        var on = searches;
        if (on == null || !RouteFiles.available()) {
            return;
        }
        inBackground(on, () -> {
            var pathfinder = new Pathfinder(CollisionMap.load(), SeaMap.load());
            var made = new RouteSource(pathfinder.map, pathfinder.sea, pathfinder.shortcutPassages, pathfinder::pocket);
            if (generation == loads.get()) {
                // A request snaps every place's spot to open ground (a tenth of a second the first time): once here,
                // thrown away, so the first route asked for on Swing finds them done. From where the player is (the
                // walk out of the Wilderness kept too), else from any spot on land.
                int at = max(start, 0);
                try {
                    request(made, at, at, state);
                } catch (RuntimeException e) {
                    log.warn("Could not prepare the route data", e);
                }
            }
            return Map.entry(pathfinder, made);
        }, loaded -> {
            if (loaded == null || generation != loads.get() || searches == null) {
                return; // failed, or stopped (maybe restarted) while loading
            }
            var pathfinder = loaded.getKey();
            var map = pathfinder.map;
            yourHouse.setCollision(map);
            source = loaded.getValue();
            for (var screen : screens) {
                // Entering a dungeon fits the map to its walkable area.
                screen.view.areaBounds = (p -> WalkableArea.bounds(map, p.getX(), p.getY(), p.getPlane(),
                    AREA_LIMIT));
                // A click on ground drawn on another floor than it is walked on asks for that floor.
                screen.view.ground = p -> map.walkable(p.getX(), p.getY(), p.getPlane());
            }
            // A new map version's tables: the route on the way is planned again with them, not dropped.
            var before = controller;
            Optional.ofNullable(before).ifPresent(RouteController::cancelRunning);
            controller = new RouteController(searches, SwingUtilities::invokeLater, pathfinder,
                target -> requestFromPlayer(start, target), this::changed, System::currentTimeMillis);
            if (before != null && before.target() >= 0) {
                controller.setTarget(before.target());
            }
        });
    }

    /** Counts starts and stops, so a load finishing after a stop is dropped. */
    final AtomicInteger loads = new AtomicInteger();

    /** The plugin makes a new RouteFeature for each start: only what reaches outside it is undone here. */
    void stop() {
        loads.incrementAndGet();
        eventBus.unregister(this);
        eventBus.unregister(yourHouse);
        overlays.forEach(overlayManager::remove);
        // Cancel outstanding work before detaching the map and clearing external markers.
        var running = controller;
        if (running != null) {
            running.clear();
        }
        // Work still on its threads finds it is not wanted.
        controller = null;
        fadeTimer.stop();
        itemReroute.stop();
        clearBankSnapshot();
        fading.clear();
        appearing.clear();
        if (hdTiles) {
            hdTiles = false;
            clientThread.invokeLater(this::clearHd);
        }
        if (searches != null) {
            searches.shutdownNow();
            searches = null;
        }
        forScreens(screen -> {
            screen.view.router = null;
            screen.setRouteClear(null);
        });
        // The plugin keeps this until its next start: not the collision map, the planner or the screens.
        screens = new MapScreen[0];
        source = null;
        yourHouse.setCollision(null);
        itemNames = null;
        named = null;
        marks = List.of();
        clientThread.invokeLater(yourHouse::forget);
    }

    // ---- client thread ----

    /** In one's house, its portal outside: where "nearest" counts from. */
    WorldPoint outside() {
        int exit = house.exit();
        return exit < 0 ? null : worldPoint(exit);
    }

    WorldPoint home() {
        int at = yourHouse.inHouse();
        int portal = at >= 0 ? at : !house.inside() ? -1 : house.exit() >= 0 ? house.exit() : house.portal();
        return portal < 0 ? null : worldPoint(portal);
    }

    void tick(WorldPoint location) {
        ticks++;
        var found = new ArrayList<WorldMapPoint>();
        // Other plugins' icons (Slayer task spots, Quest Helper) and the Clue Scroll plugin's spot for the clue now:
        // the list is not public, removeIf only reads it here. RuneLite's own World Map and Party icons are left out.
        worldMapPoints.removeIf(point -> {
            if (CLUE_POINT.equals(point.getClass().getName())) {
                // The clue's picture as the game's map shows it, with a tooltip saying what it is.
                found.add(WorldMapPoint.builder().worldPoint(point.getWorldPoint()).image(point.getImage())
                    .imagePoint(point.getImagePoint()).tooltip(t("rfClue")).snapToEdge(true).build());
            } else if (!CORE_POINTS.contains(point.getClass().getName())) {
                found.add(point);
            }
            return false;
        });
        if (!found.equals(marks)) {
            marks = found;
            repaint();
        }
        var before = lastLocation;
        lastLocation = location;
        if (closedBank) {
            closedBank = false;
            bankClosed();
        }
        bankShut = false;
        Player player = client.getLocalPlayer();
        if (player == null || client.getGameState() != GameState.LOGGED_IN) {
            return;
        }
        var view = player.getWorldView();
        var top = client.getTopLevelWorldView();
        boolean instance = top != null && top.isInstance();
        int node = location == null ? -1 : pack(location);
        // By a planted spirit tree's patch: whether a grown tree stands there now, kept for this account.
        if (location != null && planted.update(location.getRegionID(), client::getVarbitValue)) {
            configManager.setRSProfileConfiguration(GROUP, Planted.KEY, planted.text());
            invokeLater(this::settingsChanged);
        }
        house.update(node, instance, client.getVarbitValue(POH_HOUSE_LOCATION),
            client.getVarbitValue(POH_BUILDING_MODE) == 1);
        returns.update(node);
        if (house.inside()) {
            yourHouse.placeHouse(top);
        }
        if (house.takeScan()) {
            yourHouse.scanHouse();
        }
        if (house.takeChanged()) {
            yourHouse.writeHouse(house.features());
        }
        // Into the house once its rooms are placed (the tile on the plan is right then); out as soon as one is.
        yourHouse.placed &= house.inside();
        boolean inside = house.inside() && yourHouse.placed, entered = inside != wasInside;
        if (entered) {
            wasInside = inside;
            yourHouse.enteredAt = inside ? ticks : -1;
            yourHouse.firstReading = RouteHouse.NONE;
            state = capture();
        }
        // On a ship not one's own (a charter come in at a port): from the dock beside it, where one steps off.
        int from = location == null ? -2 : house.inside() ? yourHouse.inHouse()
            : view == null || view.isTopLevel() ? node : client.getVarbitValue(SAILING_PLAYER_IS_ON_PLAYER_BOAT) == 1
            ? seaAt(location.getX(), location.getY()) : Tiles.pack(location.getX(), location.getY(), 0);
        start = from;
        // Not in other instances (their tiles are copies); in one's own house its plan tells where one is, in an instance
        // copying a place on the map (instance_copies.tsv) that place.
        inCopy = instance && from >= 0 && InstanceCopies.template(x(from), y(from), 0) != null;
        boolean replans = !instance || house.inside() && from >= 0 || inCopy;
        updateHdTiles(from);
        // At once also on coming into (or leaving) the Rune essence mine or the Shipyard: their exits lead back; and after
        // a teleport, which is searched from at once.
        if (ticks % STATE_TICKS == 0 || state == PlayerState.UNKNOWN || returns.exit() != state.returnExit
            || before != null && location != null && before.distanceTo(location) > RouteController.STRAY) {
            state = capture();
        }
        invokeLater(() -> {
            var c = controller;
            if (c != null) {
                if (entered) {
                    c.placeChanged(from);
                }
                if (config.routeClearOnArrival() && c.arrived(from)) {
                    c.clear();
                    return;
                }
                c.playerMoved(from >= 0 ? from : -1, replans);
                updateAhead(c, from);
            }
        });
    }

    /** In an instance copying a place on the map (InstanceCopies): routes and the overlays as on the map. */
    volatile boolean inCopy;

    /** Whether the player was in a house at the last tick. */
    boolean wasInside;

    volatile Route ahead;
    int lastAheadSteps = -1, lastAheadPoints = -1;

    /** Passed tiles fade at once: a step or two behind the player, not a trail. */
    static final long FADE_MS = 600;
    final ConcurrentHashMap<Integer, Long> fading = new ConcurrentHashMap<>();
    final Timer fadeTimer = new Timer(40, e -> fadeStep());

    final ConcurrentHashMap<Integer, Long> appearing = new ConcurrentHashMap<>();
    static final long FADE_IN_MS = 400;

    float fadeIn(int point, long now) {
        Long since = appearing.get(point);
        return since == null ? 1f : max(0.05f, min(1f, (now - since) / (float) FADE_IN_MS));
    }

    void fadeInTiles(Set<Integer> tiles) {
        if (tiles.isEmpty() || tiles.size() > 1000) {
            return;
        }
        long t = currentTimeMillis();
        for (int point : tiles) {
            // Only one fading out a moment ago (walked back) comes back from where it was; a new tile is there at once.
            Long out = fading.remove(point);
            if (out != null) {
                appearing.put(point, t - (long) (fadeAlpha(out, t) * FADE_IN_MS));
            }
        }
        fadeTimer.start(); // no-op while running
    }

    static float fadeAlpha(long since, long now) {
        long elapsed = now - since;
        return elapsed <= 0 ? 1f : max(0f, 1f - elapsed / (float) FADE_MS);
    }

    void fadeStep() {
        long now = currentTimeMillis();
        // Tiles fade all the while a route is walked: a map paints again only round the dots it shows, not whole.
        for (var screen : screens) {
            Rectangle dots = screen.view.isShowing() ? fadingDots(screen.view, fading.keySet()) : null;
            if (dots != null) {
                screen.view.repaint(dots);
            }
        }
        fading.values().removeIf(since -> now - since >= FADE_MS);
        appearing.values().removeIf(since -> now - since >= FADE_IN_MS);
        if (fading.isEmpty() && appearing.isEmpty()) {
            fadeTimer.stop();
        }
    }

    /** Where a map shows these passed tiles' dots (appearing tiles fade in the game only), or null. */
    static Rectangle fadingDots(MapView p, Set<Integer> tiles) {
        int r = (int) ceil(dotRadius(p)) + 2;
        Rectangle dots = null;
        for (int point : tiles) {
            if (visible(p, point)) {
                Rectangle dot = new Rectangle((int) x(p, point) - r, (int) y(p, point) - r, 2 * r, 2 * r);
                dots = dots == null ? dot : dots.union(dot);
            }
        }
        return dots;
    }

    static double dotRadius(MapView p) {
        return max(1.5, pow(2, p.zoom()) * 0.35);
    }

    static void eachWalked(Route route, IntConsumer tile) {
        route.steps.stream().filter(step -> !step.isJump()).flatMapToInt(step -> IntStream.of(tilesOf(step)))
            .forEach(tile);
    }

    static Set<Integer> walked(Route route) {
        var tiles = new HashSet<Integer>();
        if (route != null) {
            eachWalked(route.untilTeleport(), tiles::add);
        }
        return tiles;
    }

    static Set<Integer> minus(Set<Integer> a, Set<Integer> b) {
        var left = new HashSet<Integer>(a);
        left.removeAll(b);
        return left;
    }

    void fadeOut(Set<Integer> tiles) {
        long t = currentTimeMillis();
        if (!tiles.isEmpty() && tiles.size() <= 1000) {
            tiles.forEach(point -> fading.putIfAbsent(point, t));
            fadeTimer.start();
        }
    }

    Route aheadOf, aheadWalkedOf;
    Set<Integer> aheadWalked;

    /** {@link #walked}, cached: each tick asks for the same route again. */
    Set<Integer> walkedAhead(Route route) {
        if (route != aheadWalkedOf || aheadWalked == null) {
            aheadWalkedOf = route;
            aheadWalked = unmodifiableSet(walked(route));
        }
        return aheadWalked;
    }

    static long jumps(Route route) {
        return route.steps.stream().filter(Step::isJump).count();
    }

    void updateAhead(RouteController c, int player) {
        Route route = c.route(), now = route == null ? null : route.ahead(player), before = ahead;
        // As many steps left, and as many points left of the first: the same cut of a route as last tick.
        if (route != null && route == aheadOf && now != null && before != null && now.steps.size() == before.steps.size()
            && (now.steps.isEmpty() || now.steps.get(0).points.length == before.steps.get(0).points.length)) {
            now = before;
        }
        var walkedBefore = walkedAhead(before);
        var walkedNow = now == before ? walkedBefore : walked(now);
        if (route != null && route == aheadOf && before != null && now != null && player >= 0 && !isSea(player)
            && !now.steps.isEmpty() && jumps(now) >= jumps(before) && distance(player, now.steps.get(0).first()) > 2) {
            // Off the way: the route stays as it was, nothing passed (walking away beside it is not walking it) and
            // nothing back, until the player is on it again or a new search's route fades in. A teleport or
            // transport just taken is passed, wherever it put the player.
            return;
        }
        aheadOf = route;
        if (before != null && before != now) {
            fadeOut(minus(walkedBefore, walkedNow));
            fadeInTiles(minus(walkedNow, walkedBefore));
        }
        ahead = now;
        aheadWalkedOf = now;
        // Not wrapped again: on Java 11 the wrappers would nest every tick until the stack overflows.
        aheadWalked = walkedNow == walkedBefore ? walkedBefore : unmodifiableSet(walkedNow);
        show(now);
        int steps = now == null ? -1 : now.steps.size();
        int points = now == null || now.steps.isEmpty() ? -1 : now.steps.get(0).points.length;
        if (steps != lastAheadSteps || points != lastAheadPoints) {
            lastAheadSteps = steps;
            lastAheadPoints = points;
            repaint();
        }
    }

    PlayerState capture() {
        var carried = new HashMap<Integer, Long>();
        var unlimited = new HashSet<Integer>();
        count(client.getItemContainer(InventoryID.INV), carried);
        // The pouch in the inventory (only it counted yet).
        boolean pouch = carried.keySet().stream().anyMatch(RUNE_POUCHES::contains);
        var worn = client.getItemContainer(InventoryID.WORN);
        if (worn != null) {
            count(worn, carried);
            for (var slot : List.of(EquipmentInventorySlot.WEAPON, EquipmentInventorySlot.SHIELD)) {
                Item item = worn.getItem(slot.getSlotIdx());
                if (item != null && item.getId() >= 0) {
                    unlimited.addAll(ItemSnapshot.runesFromWeapon(client.getItemDefinition(item.getId()).getName()));
                }
            }
        }
        // The game keeps what the pouch holds wherever it is: carried, or taken from the bank as the pouch.
        var held = new HashMap<Integer, Long>();
        var runes = client.getEnum(EnumID.RUNEPOUCH_RUNE);
        for (int i = 0; i < POUCH_TYPES.length; i++) {
            int type = client.getVarbitValue(POUCH_TYPES[i]), amount = client.getVarbitValue(POUCH_AMOUNTS[i]);
            int id = type > 0 && runes != null ? runes.getIntValue(type) : -1;
            if (id > 0 && amount > 0) {
                (pouch ? carried : held).merge(id, (long) amount, Long::sum);
            }
        }
        pouchRunes = held;
        var named = new HashMap<String, Long>();
        held.forEach((id, n) -> named.merge(client.getItemDefinition(id).getName(), n, Long::sum));
        pouchNamed = named;
        if (pandemonium == null || ticks - lastQuest >= QUEST_TICKS) {
            lastQuest = ticks;
            pandemonium = Quest.PANDEMONIUM.getState(client) == QuestState.FINISHED;
        }
        // Where each boat lies and its teleport focus; boats at one port count once, with the best focus there.
        var boats = new LinkedHashMap<Integer, Integer>();
        // The five boats' varbits lie 38 apart, each boat's teleport focus (0 none, 1, 2 greater) 10 after its port.
        for (int port = SAILING_BOAT_1_PORT; port <= SAILING_BOAT_5_PORT; port += 38) {
            Integer tile = RouteFiles.tables().ports.get(client.getVarbitValue(port));
            if (tile != null) {
                boats.merge(tile, client.getVarbitValue(port + 10), Math::max);
            }
        }
        return new PlayerState(ItemSnapshot.of(carried, unlimited), client.getRealSkillLevel(Skill.SAILING),
            pandemonium, boats.keySet().stream().mapToInt(Integer::intValue).toArray(), true,
            house.inside(), house.inside() ? house.exit() : house.portal(), house.own(), house.features(),
            client.getVarbitValue(POH_TELE_TOGGLE) == 0)
            .withReturnExit(returns.exit()).withBoatFocus(boats.values().stream().mapToInt(Integer::intValue).toArray());
    }

    @Subscribe
    public void onItemContainerChanged(ItemContainerChanged event) {
        if (client.getGameState() != GameState.LOGGED_IN) {
            return;
        }
        if (event.getContainerId() == InventoryID.BANK) {
            var items = new HashMap<Integer, Long>();
            count(event.getItemContainer(), items);
            // Sent after all: as it is.
            bankShut = false;
            rememberBank(items);
            if (atBank && !bankLooked && shown != null) {
                // Once as it opens, with what it holds: a bank step shows while one can still take its items.
                bankLooked = true;
                invokeLater(() -> {
                    itemReroute.setRepeats(false);
                    itemReroute.restart();
                });
            }
            return;
        }
        var before = state;
        state = capture();
        var carried = new HashMap<Integer, Long>();
        count(client.getItemContainer(InventoryID.INV), carried);
        count(client.getItemContainer(InventoryID.WORN), carried);
        if (bankShut || depositBox) {
            // Banked or taken as the bank closed: the game no longer sends the bank, so it is what left one's hands
            // (the rune pouch put away just before the close, its runes then in the bank). At a deposit box each
            // deposit, as it is made.
            var bank = new HashMap<>(bankItems);
            lastCarried.forEach((id, n) -> bank.merge(id, n, Long::sum));
            carried.forEach((id, n) -> bank.merge(id, -n, Long::sum));
            rememberBank(bank);
        }
        lastCarried = carried;
        // What a route may use changed (a staff banked, a teleport's runes or jewellery picked up): the route is looked
        // for again once the items have settled, and after the bank is closed, so it takes the quicker way, no longer
        // one without what it needs, and a bank step names only what is still to take. Other items (logs, drops) change
        // nothing.
        var used = routeItemAmounts;
        boolean changed = shown != null && (used == null ? !state.items.sameAs(before.items)
            : !state.items.sameFor(before.items, used));
        if (changed) {
            // Not while the bank is open: once it is closed, with what was taken out.
            if (atBank) {
                changedAtBank = true;
            } else if (bankShut || closedBank) {
                // Looked at on this tick, with the bank as it is now.
                closedBank = true;
            } else {
                invokeLater(() -> {
                    itemReroute.setRepeats(false);
                    itemReroute.restart();
                });
            }
        }
    }

    /** Whether the bank or a deposit box is open, and what a route may use changed meanwhile. Client thread. */
    boolean atBank, changedAtBank;
    /** A deposit box is open: each deposit goes to the bank, which the game does not send. Client thread. */
    boolean depositBox;
    /** The route was looked for again with the bank just opened. Client thread. */
    boolean bankLooked;

    @Subscribe
    public void onWidgetLoaded(WidgetLoaded event) {
        if (bank(event.getGroupId()) && !atBank) {
            bankLooked = false;
        }
        atBank |= bank(event.getGroupId());
        depositBox |= event.getGroupId() == InterfaceID.BANK_DEPOSITBOX;
    }

    static boolean bank(int group) {
        return group == InterfaceID.BANKMAIN || group == InterfaceID.BANK_DEPOSITBOX;
    }

    @Subscribe
    public void onWidgetClosed(WidgetClosed event) {
        if (bank(event.getGroupId())) {
            atBank = false;
            depositBox = false;
            bankShut = true;
            if (changedAtBank) {
                changedAtBank = false;
                // Items banked or taken just before the close come with the next tick: one look then.
                closedBank = true;
            }
        }
    }

    /** The bank closed with items changed: looked at on the next tick. Client thread, then Swing. */
    boolean closedBank;
    /** The bank closed since the last tick; what one carried at the last item change. Client thread. */
    boolean bankShut;
    Map<Integer, Long> lastCarried = Map.of();

    void bankClosed() {
        if (atBank) {
            // Opened again meanwhile: looked at when it closes.
            changedAtBank = true;
            return;
        }
        // On at once when what the bank step names is all carried (the route was planned with it); else, with
        // only part taken, the bank step stays. Either way searched again, the items having settled.
        int at = start;
        var names = itemNames;
        var carried = lastCarried;
        var kept = new HashMap<String, Long>();
        if (names != null) {
            carried.forEach((id, n) -> kept.merge(String.valueOf(names.apply(id)).toLowerCase(ROOT), n, Long::sum));
        }
        boolean pouch = carried.keySet().stream().anyMatch(RUNE_POUCHES::contains);
        invokeLater(() -> {
            var c = controller;
            // The whole route: the part ahead, cut at the stand, may no longer have the bank step.
            Route whole = aheadOf, on = allTaken(whole, kept, pouch) ? onFromBank(whole, at) : null;
            if (c != null && on != null) {
                // All taken: the route on was planned with them, nothing to search again.
                c.show(c.target(), at, on);
                return;
            }
            settingsChanged();
        });
    }

    /** Whether everything the route's bank step names ("Rune pouch, 3 × Air rune") is carried; false when it cannot tell. */
    static boolean allTaken(Route route, Map<String, Long> carried, boolean pouch) {
        Step bank = route == null ? null : route.first(BANK);
        if (bank == null || bank.said.taken == null) {
            return false;
        }
        for (String item : bank.said.taken) {
            var m = AMOUNT.matcher(item);
            if (!m.matches()) {
                return false;
            }
            // "runes" or "items for …" name nothing to count.
            if (!(m.group(2).equals("Rune pouch") ? pouch
                : !m.group(2).equals("runes") && !m.group(2).startsWith("items for ")
                && enough(m, carried))) {
                return false;
            }
        }
        return true;
    }

    /** Standing at the route's bank step: the route on from it (planned with the bank's items); else null. */
    static Route onFromBank(Route route, int player) {
        Step bank = route == null ? null : route.first(BANK);
        // At any of its booths, not only the one planned.
        if (bank == null || player < 0 || !Tiles.near(player, bank.first(), RouteController.STRAY)) {
            return null;
        }
        var on = List.copyOf(route.steps.subList(route.steps.indexOf(bank) + 1, route.steps.size()));
        return new Route(route.outcome, on, on.stream().mapToInt(s -> s.cost).sum(), route.target, route.end,
            route.exhausted, route.limited, route.nodes);
    }

    /** Milliseconds what is carried must stay the same before the route is looked for again. */
    static final int ITEM_REROUTE_MS = 600;
    final Timer itemReroute = new Timer(ITEM_REROUTE_MS, e -> settingsChanged());

    /** None for a container not there. */
    static void count(ItemContainer container, Map<Integer, Long> into) {
        for (Item item : container == null ? new Item[0] : container.getItems()) {
            if (item.getId() >= 0) {
                into.merge(item.getId(), (long) item.getQuantity(), Long::sum);
            }
        }
    }

    /** The house's part is {@link RouteHouse#onGameStateChanged}. */
    @Subscribe
    public void onGameStateChanged(GameStateChanged event) {
        if (event.getGameState() == GameState.LOGGED_IN) {
            pandemonium = null;
        } else if (event.getGameState() == GameState.LOGIN_SCREEN) {
            start = -2;
            state = PlayerState.UNKNOWN;
            clearBankSnapshot();
            returns.reset();
            invokeLater(this::clearRoute);
        }
    }

    void settingsChanged() {
        Optional.ofNullable(controller).ifPresent(RouteController::settingsChanged);
    }

    void toast(String text) {
        forScreens(screen -> screen.view.showToast(text));
    }

    // ---- Swing ----

    /** Use a snapshot of the start tile for the direct route and any detour. */
    RouteRequest requestFromPlayer(int begin, int target) {
        return withBank(request(source, begin, target, state), begin, target);
    }

    RouteRequest request(RouteSource from, int begin, int target, PlayerState player) {
        var on = screens;
        if (from == null || begin < -1 || on.length == 0) {
            return null;
        }
        var view = on[0].view;
        var options = new Options(config.routeTeleports(), config.routeSailing(),
            shipwrights, config.routeIgnoreLevels(), config.routeIgnoreItems(), Set.of(),
            new Saving(config.routeSaveTeleport(), config.routeSaveShortcut(),
                config.routeSaveTransport(), config.routeSaveCanoe(), config.routeSaveCarpet(), config.routeSaveShip())
                .withFromBoat(config.routeBoatTeleport() ? config.routeSaveBoatTeleport() : -1)
                .withDockFirst(config.routeDockFirst()),
            false, config.routeAvoidWilderness(), config.routeSailToLand());
        nameItems();
        from.itemNames = itemNames;
        from.plantedTrees = planted.grown();
        return from.request(begin, target, view.pois(), view.unlocks(), player, options, RouteRequest.DEFAULT_NODE_LIMIT);
    }

    /** Compare the plain route with a detour to a bank for items previously seen on this account. */
    RouteRequest withBank(RouteRequest plain, int begin, int target) {
        var bank = new HashMap<>(bankItems);
        var pouch = new HashMap<String, Long>();
        if (bank.keySet().stream().anyMatch(RUNE_POUCHES::contains)) {
            pouchRunes.forEach((id, n) -> bank.merge(id, n, Long::sum));
            pouch.putAll(pouchNamed);
        }
        var on = screens;
        if (plain == null || begin < -1 || bank.isEmpty() || !config.routeBankTeleports() || config.routeIgnoreItems()
            || on.length == 0) {
            return plain;
        }
        var banks = Poi.flatten(on[0].view.pois()).stream().filter(p -> p.type == PoiType.BANK)
            .map(p -> bankStands(pack(p.location))).toArray(int[][]::new);
        // On from the bank: out of the house, with the bank's items; not from a start on its plan, which counts as in
        // it (no teleport back in to its fairy ring). The detour starts these ways only at the bank.
        var player = state.inOwnHouse(false);
        int from = HousePlan.contains(begin) ? -1 : begin;
        var banked = banks.length == 0 ? null : request(source, from, target, player.withBank(bank));
        return banked == null ? plain : plain.withBank(new BankDetour(banks, banked, config.routeSaveBank(), pouch));
    }

    /** Teleport and transport items seen during the current login. Never written to the profile. */
    volatile Map<Integer, Long> bankItems = Map.of();
    /** What the rune pouch holds while not carried (item id to amount); client thread sets it. */
    volatile Map<Integer, Long> pouchRunes = Map.of();
    /** The same by the game's own item names, read where the pouch is (not through the item name cache). */
    volatile Map<String, Long> pouchNamed = Map.of();
    /** The item ids any teleport, transport, gate or own way needs; null before the places are known. */
    volatile Set<Integer> routeItemIds;
    /** The same with the most of each any of them asks for. */
    volatile Map<Integer, Long> routeItemAmounts;

    /** Forget everything learned from the bank when switching accounts, logging out or stopping. */
    void clearBankSnapshot() {
        bankItems = Map.of();
        pouchRunes = Map.of();
        pouchNamed = Map.of();
        lastCarried = Map.of();
        atBank = changedAtBank = bankLooked = depositBox = bankShut = closedBank = false;
    }

    /** Keep only the item counts needed by this login's planner. Client thread. */
    void rememberBank(Map<Integer, Long> bank) {
        if (routeItemIds == null) {
            nameItems();
        }
        var wanted = routeItemIds;
        // Before a map version's tables are read what routes need is not known: the bank kept stays.
        if (wanted == null) {
            return;
        }
        var items = new TreeMap<>(bank);
        items.values().removeIf(n -> n <= 0);
        items.keySet().removeIf(id -> !wanted.contains(id) && !RUNE_POUCHES.contains(id));
        bankItems = unmodifiableMap(items);
    }

    /** The game's item names, so a step says what it lacks by name; set by the plugin. */
    volatile ItemNames itemNames;
    /** The tables whose items were named last. */
    volatile RouteTables named;

    /**
     * Asks the game for the names of the items a map version's teleports, transports, gates, shortcuts and own ways need
     * (also what is kept of the bank), and again for those it had not named yet; a name had later searches the route
     * again, else its steps would say "Item 563".
     */
    void nameItems() {
        var names = itemNames;
        var tables = RouteFiles.tables();
        if (names == null || tables.places.isEmpty()) {
            return;
        }
        if (tables != named) {
            itemTables(tables);
        }
        int had = names.names.size();
        if (!names.names.keySet().containsAll(routeItemIds)) {
            names.resolve(routeItemIds, () -> {
                if (names.names.size() > had) {
                    settingsChanged();
                }
            });
        }
    }

    void itemTables(RouteTables tables) {
        named = tables;
        var most = new HashMap<Integer, Long>();
        fixedNeeds().forEach(needs -> RouteItems.itemAmounts(needs.items, most));
        routeItemAmounts = unmodifiableMap(most);
        routeItemIds = unmodifiableSet(new HashSet<>(most.keySet()));
    }

    /** Only the map's Shift-click handler starts a route. New requests supersede earlier ones. */
    void routeTo(WorldPoint point) {
        var c = controller;
        if (point == null) {
            toast("Choose a location on the map.");
        } else if (c == null) {
            toast("Route data isn't ready yet.");
        } else {
            c.setTarget(node(point));
        }
    }

    void clearRoute() {
        var c = controller;
        if (c != null) {
            c.clear();
        }
    }

    /** Where the planner goes for a spot: its sea block for one {@link #atSea}. */
    int node(WorldPoint p) {
        return atSea(p) ? seaAt(p.getX(), p.getY()) : pack(p);
    }

    /**
     * A spot of the game on the water (a Barracuda Trial's start, salvage) lies here, or beside it (a click on the
     * icon): it is sailed to.
     */
    boolean atSea(WorldPoint point) {
        int at = pack(point);
        var on = screens;
        return point.getPlane() == 0 && (Arrays.stream(seaSpots).anyMatch(spot -> distance(spot, at) <= 2)
            || on.length > 0 && on[0].view.pois().stream()
            .anyMatch(poi -> poi.atSea() && poi.location.getPlane() == 0 && poi.location.distanceTo2D(point) <= 2));
    }

    /** Max tiles of a walkable area to count as one dungeon to fit the map to. */
    static final int AREA_LIMIT = 60_000;

    /** Called by the controller on Swing for pending searches, completed paths and cancellations. */
    void changed(RouteController c) {
        if (c != controller) {
            return;
        }
        Route route = c.route(), before = ahead;
        if (route != null && route.outcome == NONE) {
            toast("No route from here.");
            c.clear();
            return;
        }
        boolean active = c.target() >= 0;
        forScreens(screen -> screen.setRouteClear(active ? this::clearRoute : null));
        if (active && c.noStart) {
            toast("Waiting for your location.");
        }
        if (route != null && route != aheadOf) {
            if (route.viaWild) {
                toast("Route enters the Wilderness.");
            } else if (route.outcome == NEAREST) {
                toast("Route ends at the nearest reachable tile.");
            }
        }
        if (route == null) {
            // A cleared or superseded path must disappear immediately, including any fading footsteps.
            fadeTimer.stop();
            fading.clear();
            appearing.clear();
            aheadWalkedOf = null;
            aheadWalked = null;
            lastAheadSteps = lastAheadPoints = -1;
        }
        // Cut again only for another route: the same one follows the player each tick (and stays while they are off it).
        if (route != aheadOf) {
            ahead = route == null ? null : route.ahead(start);
            aheadOf = route;
            if (before != null && ahead != null && before != ahead) {
                var was = walkedAhead(before);
                var now = walkedAhead(ahead);
                fadeOut(minus(was, now));
                fadeInTiles(minus(now, was));
            }
        }
        show(ahead);
        if (hdTiles) {
            // A new route or look reaches HD World Markers at once, not at the next game tick.
            clientThread.invokeLater(() -> updateHdTiles(start));
        }
        repaint();
    }

    void paintMap(Graphics2D g, MapView p) {
        if (p.map() != null && (p.map().id == BaseMap.SURFACE || p.map().id == BaseMap.FULL)) {
            yourHouse.paintHouse(g, p);
        }
        Route route = ahead;
        if (route != null) {
            paint(g, p, route, walk(), jump());
        }
        long now = currentTimeMillis();
        // Passed dots fade just behind the player.
        Color passed = walk();
        for (var entry : fading.entrySet()) {
            int point = entry.getKey();
            float alpha = fadeAlpha(entry.getValue(), now);
            if (alpha > 0 && visible(p, point)) {
                g.setColor(alpha(passed, alpha * 200));
                g.fill(circle(x(p, point), y(p, point), dotRadius(p)));
            }
        }
    }

    static final double DESTINATION_SCALE = 1.8;

    /**
     * A big arrow above the destination, or at the view's edge pointing at it; on another map at the last of the route
     * this one draws (a way in). A click shows the destination.
     */
    void paintDestination(MapView view, Graphics2D g, MapView.Clicks clicks) {
        var c = controller;
        Route route = ahead;
        int to = route != null && route.end >= 0 ? route.end : c == null ? -1 : c.target();
        // The clue's spots and other plugins' icons, at the view's edge when out of it if they ask; one the route ends
        // by stands for the destination's arrow.
        for (var mark : marks) {
            var point = mark.getWorldPoint();
            var icon = mark.getImage();
            if (icon != null && view.shows(point)) {
                // Drawn over the map, not turned with it: where the turned map shows the spot.
                var on = view.asTurned(x(view, pack(point)), y(view, pack(point)));
                var anchor = mark.getImagePoint();
                int w = icon.getWidth(), h = icon.getHeight();
                int left = (int) on.getX() - (anchor == null ? w / 2 : anchor.getX());
                int top = (int) on.getY() - (anchor == null ? h / 2 : anchor.getY());
                if (mark.isSnapToEdge()) {
                    // Clues anchor at the bottom of the arrow. Position the image by its centre, not the arrow tip.
                    var spot = view.edge(left + w / 2.0, top + h / 2.0, w / 2.0 + 3, h / 2.0 + 3);
                    left = (int) round(spot.getX() - w / 2.0);
                    top = (int) round(spot.getY() - h / 2.0);
                }
                to = to >= 0 && worldPoint(to).distanceTo(point) <= 2 ? -1 : to;
                g.drawImage(icon, left, top, null);
                clicks.add(new RoundRectangle2D.Double(left, top, w, h, 8, 8), point,
                    mark.getTooltip() != null ? mark.getTooltip() : mark.getName());
            }
        }
        int at = to;
        if (to >= 0 && !view.shows(worldPoint(to))) {
            at = -1;
            for (int i = route == null ? 0 : route.steps.size(); --i >= 0 && at < 0; ) {
                var points = route.steps.get(i).points;
                for (int j = points.length; --j >= 0 && at < 0; ) {
                    at = view.shows(worldPoint(points[j])) ? points[j] : -1;
                }
            }
        }
        if (at < 0) {
            return;
        }
        // Its tip just above the route's end dot, on the screen where the turned map shows the dot.
        var dot = view.asTurned(x(view, at), y(view, at));
        double r = 13 * DESTINATION_SCALE;
        double inset = ceil(r) + 3;
        var spot = view.edge(dot.getX(), dot.getY() - 8 - 12 * DESTINATION_SCALE, inset, inset);
        double x = spot.getX(), y = spot.getY();
        double angle = atan2(dot.getY() - y, dot.getX() - x);
        g.setRenderingHint(KEY_ANTIALIASING, VALUE_ANTIALIAS_ON);
        PlayerMarker.pointer(g, view.text, x, y, angle, DESTINATION_SCALE, isSea(to) ? SEA_END : END, null);
        var point = worldPoint(to);
        clicks.add(new RoundRectangle2D.Double(x - r, y - r, 2 * r, 2 * r, 8, 8), point,
            t("rfDestination"));
    }

    /** Whether a step is named on its tile in the game: not a teleport, which is cast anywhere (said over the head). */
    static boolean onItsTile(Step step) {
        return step.isJump() && step.kind != TELEPORT && step.name != null && !isSea(step.first())
            && (step.first() != step.last() || step.kind == BANK);
    }

    /** The tile a step is named on: a bank step's booth or chest, else where it starts. */
    static int namedAt(Step step) {
        return step.kind == BANK ? booth(step.first()) : step.first();
    }

    /** The step to take now: a teleport, or a transport or passage the player stands at; or null. */
    static Step nextAction(Route route, int player) {
        for (Step step : route.steps) {
            if (step.kind != Kind.WALK) {
                return step.kind == TELEPORT || step.kind == Kind.HOUSE || step.kind != Kind.SAIL
                    && step.kind != DISEMBARK && player >= 0 && step.first() >= 0
                    && distance(player, step.first()) <= 3 ? step : null;
            }
            if (step.points.length > 3) {
                return null;
            }
        }
        return null;
    }

    static final int OBSTACLE_AHEAD = 5;

    /** What to do now, such as "Chop-down Vines (bring an axe)", or null. */
    static String nextText(Route route, int player) {
        for (Step step : route.steps) {
            if (step.kind != Kind.WALK) {
                break;
            }
            for (var obstacle : step.obstacles) {
                for (int i = 0; i < step.points.length && i <= OBSTACLE_AHEAD; i++) {
                    if (step.points[i] == obstacle.at) {
                        return obstacle.text;
                    }
                }
            }
            if (step.points.length > OBSTACLE_AHEAD) {
                break;
            }
        }
        Step step = nextAction(route, player);
        return step == null ? null : describe(step);
    }

    /** The whole route {@code cut} is the start of ({@link #drawn}): what a teleport into the house is for comes after it. */
    Route whole(Route cut) {
        Route all = shown;
        return all != null && cut == drawn ? all : cut;
    }

    void paintNextAction(Graphics2D g, Route route, Player player) {
        int at = start;
        Step now = nextAction(route, at);
        // A teleport one walks to (a portal, the box, a fairy ring) is named on it, as HD World Markers names it; over
        // the head only what is cast anywhere, and obstacles on the way.
        Step jump = route.steps.stream().filter(Step::isJump).findFirst().orElse(null);
        boolean onIt = jump != null && jump.kind != TELEPORT && jump.first() >= 0
            && (jump.kind != Kind.HOUSE || HousePlan.contains(jump.first()));
        var view = client.getTopLevelWorldView();
        if (onIt && !hdTiles && view != null) {
            tag(g, yourHouse.local(view, namedAt(jump)), said(whole(route), jump, house.inside()),
                lacks(jump) ? CANNOT : jump(), 0);
        }
        String text = nextText(route, at);
        if (text == null || now != null && now == jump && onIt) {
            return;
        }
        if (now != null && text.equals(describe(now))) {
            // The step itself, not an obstacle on the way: into the house with what to use there.
            text = said(whole(route), now, house.inside());
        }
        Color color = now != null && lacks(now) ? CANNOT : jump();
        // On a boat ours: RuneLite places text over a head in the boat's own scene.
        var boat = player.getWorldView();
        if (hdTiles && hdTexts && (boat == null || boat.isTopLevel())) {
            // Drawn by HD World Markers, as the tiles' names are.
            headSaid = true;
            head(text, color, player);
            return;
        }
        tag(g, player.getLocalLocation(), text, color, player.getLogicalHeight() + 60);
    }

    /** Whether this frame's text over the head was sent to HD World Markers. */
    boolean headSaid;

    /** Whether HD World Markers draws the text over the head ({@link #drawsTexts}); else it is ours. */
    volatile boolean hdTexts;

    /**
     * Whether the HD World Markers on draws the texts sent to it ({@code texts}): since its 1.4.0, the release that also
     * brought its Interact highlight settings ({@code interactStyles}), read from its settings as RuneLite lists them. An
     * older one would leave the text over the head out. Temporary, until players have updated it.
     */
    boolean drawsTexts() {
        return pluginManager.getPlugins().stream().filter(p -> MarkersBridge.PLUGIN_NAME.equals(p.getName())).findFirst()
            .map(pluginManager::getPluginConfigProxy).map(configManager::getConfigDescriptor)
            .map(d -> d.getItems().stream().anyMatch(item -> "interactStyles".equals(item.getItem().keyName())))
            .orElse(false);
    }

    void tag(Graphics2D g, LocalPoint at, String text, Color color, int height) {
        // The font first: the text is centred with it.
        g.setFont(FontManager.getRunescapeSmallFont());
        Point spot = at == null ? null : getCanvasTextLocation(client, g, at, text, height);
        if (spot != null) {
            TextSprites.shadowed(g, text, spot.getX(), spot.getY(), color);
        }
    }

    /**
     * Where the player is for the overlays, as the planner has it: in one's house its plan's tile, in an instance
     * copying a place that place's, on a boat its sea block. Client thread.
     */
    int near() {
        int at = start;
        return at >= 0 ? at : pack(client.getLocalPlayer().getWorldLocation());
    }

    /** The colour last made: tiles side by side share it, so a frame does not make a Color for every tile. */
    static final class Tint {
        Color base;
        int alpha = -1;
        Color made;

        Color of(Color c, float a) {
            int value = max(0, min(255, round(a)));
            if (c != base || value != alpha) {
                base = c;
                alpha = value;
                made = alpha(c, a);
            }
            return made;
        }
    }

    interface TileSink {
        void tile(int point, Color color, float strength);
    }

    /** Only visible ground tiles, followed by recently passed footsteps. */
    void eachTile(Route route, int me, int reach, TileSink sink) {
        var taken = new HashSet<Integer>();
        IntPredicate near = point -> (me < 0 || distance(point, me) <= reach) && taken.add(point);
        long now = currentTimeMillis();
        eachWalk(route, walk(), (points, walk) -> {
            for (int point : points) {
                if (near.test(point)) {
                    sink.tile(point, walk, fadeIn(point, now));
                }
            }
        });
        for (var entry : fading.entrySet()) {
            float alpha = fadeAlpha(entry.getValue(), now);
            if (alpha > 0.05f && near.test(entry.getKey())) {
                sink.tile(entry.getKey(), walk(), alpha);
            }
        }
    }

    /** Each walk as a line, with its colour, in walking order. */
    void eachLine(Route route, BiConsumer<int[], Color> sink) {
        eachWalk(route, walk(), sink);
    }

    /** Each walk of the route in {@code normal}, red from the first step the player cannot take yet. */
    static void eachWalk(Route route, Color normal, BiConsumer<int[], Color> sink) {
        int blocked = blockedFrom(route);
        List<Step> steps = route == null ? List.of() : route.steps;
        for (int index = 0; index < steps.size(); index++) {
            Step step = steps.get(index);
            if (!step.isJump()) {
                sink.accept(tilesOf(step), blocked >= 0 && index >= blocked ? CANNOT : normal);
            }
        }
    }

    /** A walk's tiles; a sail's as water tiles ({@link #sailTiles}). */
    static int[] tilesOf(Step step) {
        return step.kind == Kind.SAIL ? keptSailTiles(step.points) : step.points;
    }

    /** Sails' blocks and tiles as last drawn whole, the newest first. */
    static final java.util.Deque<int[][]> SAILS = new ArrayDeque<>();
    static final int SAILS_KEPT = 8;

    /**
     * A sail's tiles; the rest of one drawn before (the boat on its way, its blocks the end of that one's) that one's
     * tiles from the one nearest the boat's block on: drawn again from there its line would lie elsewhere, the tiles of
     * both showing as the old fade.
     */
    static int[] keptSailTiles(int[] blocks) {
        synchronized (SAILS) {
            for (var sail : SAILS) {
                int[] whole = sail[0], tiles = sail[1];
                int skip = whole.length - blocks.length;
                if (skip >= 0 && blocks.length > 0
                    && Arrays.equals(whole, skip, whole.length, blocks, 0, blocks.length)) {
                    int from = 0;
                    for (int k = 1; k < tiles.length; k++) {
                        if (distance(tiles[k], blocks[0]) < distance(tiles[from], blocks[0])) {
                            from = k;
                        }
                    }
                    return Arrays.copyOfRange(tiles, from, tiles.length);
                }
            }
            int[] tiles = sailTiles(blocks);
            SAILS.addFirst(new int[][]{blocks, tiles});
            if (SAILS.size() > SAILS_KEPT) {
                SAILS.removeLast();
            }
            return tiles;
        }
    }

    /**
     * A sail's way as tiles on the water, so the ground and the minimap show it as they show a walk: its 4×4 sea
     * blocks' centres joined by straight lines, each tile next to the one before.
     */
    static int[] sailTiles(int[] blocks) {
        // A straight sail's blocks step half a block aside where its line falls between them: drawn as the line itself.
        int[] kept = new int[blocks.length];
        int n = 0;
        for (int i = 0, j; i < blocks.length; i = j) {
            kept[n++] = blocks[i];
            for (j = i + 1; j + 1 < blocks.length && straight(blocks, i, j + 1); j++) {
            }
        }
        blocks = Arrays.copyOf(kept, n);
        int count = blocks.length == 0 ? 0 : 1;
        for (int i = 1; i < blocks.length; i++) {
            count += distance(blocks[i - 1], blocks[i]);
        }
        int[] tiles = new int[count];
        n = 0;
        for (int i = 0; i < blocks.length; i++) {
            int from = blocks[i == 0 ? 0 : i - 1], to = blocks[i], steps = distance(from, to);
            int ax = x(from), ay = y(from), dx = x(to) - ax, dy = y(to) - ay;
            for (int k = i == 0 ? 0 : 1; k <= steps && n < count; k++) {
                double t = steps == 0 ? 0 : k / (double) steps;
                tiles[n++] = Tiles.pack(ax + (int) round(dx * t), ay + (int) round(dy * t), z(to));
            }
        }
        return tiles;
    }

    /** Whether blocks i to k lie within half a block of the line from i to k. */
    static boolean straight(int[] blocks, int i, int k) {
        double ax = x(blocks[i]), ay = y(blocks[i]), dx = x(blocks[k]) - ax, dy = y(blocks[k]) - ay;
        return IntStream.range(i + 1, k).allMatch(m -> abs((x(blocks[m]) - ax) * dy - (y(blocks[m]) - ay) * dx)
            <= hypot(dx, dy) * (CELL / 2.0 + 0.1));
    }

    /**
     * The passed tiles still fading, as pieces of line: between two of them next to each other, and from one to the
     * route's first tile; with how visible each is (the fainter end's), as tiles fade.
     */
    void eachFade(Route route, long now, BiConsumer<int[], Float> sink) {
        markArrows(route);
        Step walk = route == null ? null : route.first(Kind.WALK);
        int first = walk == null ? -1 : walk.first();
        for (var entry : fading.entrySet()) {
            int p = entry.getKey();
            float alpha = fadeAlpha(entry.getValue(), now);
            for (int dx = -1; dx <= 1 && alpha > 0.05f; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    int q = Tiles.pack(x(p) + dx, y(p) + dy, z(p));
                    Long other = q == first ? null : fading.get(q);
                    // A passed arrow fades with its piece, pointing as it did: that piece goes its way round.
                    boolean arrow = arrowsTo.getOrDefault(p, -1) == q;
                    if ((dx | dy) != 0 && (q == first || other != null) && (arrow
                        || arrowsTo.getOrDefault(q, -1) != p && (q == first || q > p))) {
                        sink.accept(new int[]{p, q, arrow ? 1 : 0},
                            other == null ? alpha : min(alpha, fadeAlpha(other, now)));
                    }
                }
            }
        }
    }

    /** With arrows: each arrow's tile to the tile it points at, the route's and those passed while they fade. */
    final Map<Integer, Integer> arrowsTo = new ConcurrentHashMap<>();

    /** The route and arrow setting {@link #arrowsTo} was last worked out for, and how many tiles faded then. */
    Route arrowsOf;
    boolean arrowsOn;
    int arrowsFading;

    /**
     * The route's arrows (each walk's every {@link #ARROW_EVERY}th tile from its far end), keeping those fading: worked
     * out again only for another route, the setting, or tiles done fading (each frame asks).
     */
    void markArrows(Route route) {
        boolean on = arrows();
        if (route == arrowsOf && on == arrowsOn && fading.size() >= arrowsFading) {
            arrowsFading = fading.size();
            return;
        }
        arrowsOf = route;
        arrowsOn = on;
        arrowsFading = fading.size();
        arrowsTo.keySet().retainAll(on ? fading.keySet() : Set.of());
        for (Step step : on && route != null ? route.steps : List.<Step>of()) {
            int[] p = step.kind == Kind.WALK ? step.points : new int[0];
            for (int i = 0; i + 1 < p.length; i++) {
                if (arrowAt(p, i)) {
                    arrowsTo.put(p[i], p[i + 1]);
                }
            }
        }
    }

    /**
     * The route as lines through the tiles' centres on the ground, as Shortest Path's Lines: broken where a step is not
     * to a neighbour, off this floor or off the scene.
     */
    void paintLines(Graphics2D g, Route route, WorldView view, int plane) {
        int me = near();
        boolean arrows = arrows();
        g.setStroke(new BasicStroke(config.routeLineWidth(), CAP_ROUND, JOIN_ROUND));
        eachLine(route, (points, color) -> {
            var path = new Path2D.Float();
            var heads = new ArrayList<Runnable>();
            int previous = -1;
            for (int i = 0; i < points.length; i++) {
                int point = points[i];
                Point at = canvas(view, point, plane, me);
                if (at != null && previous >= 0 && distance(previous, point) == 1) {
                    path.lineTo(at.getX(), at.getY());
                } else if (at != null) {
                    path.moveTo(at.getX(), at.getY());
                }
                previous = at == null ? -1 : point;
                // Counted from the walk's far end, which stays as the player walks it: the arrows stay put.
                if (arrows && at != null && arrowAt(points, i)) {
                    var on = yourHouse.local(view, point);
                    int dx = x(points[i + 1]) - x(point), dy = y(points[i + 1]) - y(point);
                    heads.add(() -> arrow(g, on, dx, dy, plane));
                }
            }
            g.setColor(color);
            g.draw(path);
            heads.forEach(Runnable::run);
        });
        Color walked = walk();
        eachFade(route, currentTimeMillis(), (piece, alpha) -> {
            Point a = canvas(view, piece[0], plane, me), b = canvas(view, piece[1], plane, me);
            if (a != null && b != null) {
                g.setColor(alpha(walked, walked.getAlpha() * alpha));
                g.drawLine(a.getX(), a.getY(), b.getX(), b.getY());
                if (piece[2] == 1) {
                    arrow(g, yourHouse.local(view, piece[0]), x(piece[1]) - x(piece[0]),
                        y(piece[1]) - y(piece[0]), plane);
                }
            }
        });
    }

    /** Whether a walk's arrowhead stands at {@code points[i]}, toward the next point (a neighbour on its floor). */
    static boolean arrowAt(int[] points, int i) {
        return i + 1 < points.length && (points.length - 1 - i) % ARROW_EVERY == ARROW_EVERY / 2
            && distance(points[i], points[i + 1]) == 1 && z(points[i]) == z(points[i + 1]);
    }

    /** A route tile's centre on the canvas: on this floor, within the extended scene; else null. */
    Point canvas(WorldView view, int point, int plane, int me) {
        var local = z(point) != plane || distance(point, me) > Constants.EXTENDED_SCENE_SIZE ? null
            : yourHouse.local(view, point);
        return local == null ? null : localToCanvas(client, local, plane);
    }

    /** With Path style Lines with arrows: an arrowhead every this many tiles, as HD World Markers draws them. */
    static final int ARROW_EVERY = 3;
    /** An arrowhead's size in local units (128 a tile), as HD World Markers draws it: tip ahead, back behind, half width. */
    static final int TIP = 26, BACK = 22, HALF = 20;

    /** A small filled arrowhead on the ground around {@code at}, pointing (dx, dy). */
    void arrow(Graphics2D g, LocalPoint at, int dx, int dy, int plane) {
        double length = hypot(dx, dy), ux = dx / length, uy = dy / length;
        double[][] corners = {{ux * TIP, uy * TIP}, {-ux * BACK - uy * HALF, -uy * BACK + ux * HALF},
            {-ux * BACK + uy * HALF, -uy * BACK - ux * HALF}};
        Polygon head = new Polygon();
        for (var corner : corners) {
            Point p = localToCanvas(client, new LocalPoint(at.getX() + (int) round(corner[0]),
                at.getY() + (int) round(corner[1]), at.getWorldView()), plane);
            if (p == null) {
                return;
            }
            head.addPoint(p.getX(), p.getY());
        }
        g.fill(head);
    }

    /** A boat in the scene: its models seen from above and its south-west, south-east and north-west corners (tiles). */
    @RequiredArgsConstructor
    static final class Boat {
        /** Per face, north up in the deck's local units (128 a tile), the lower first: corners, height, colour. */
        final List<double[]> faces;
        /** Its deck's size in tiles. */
        final int tilesX, tilesY;
        final double[] corners;
    }

    /** Per boat's world view, for the world map: the tick its faces were taken at and the faces. Client thread. */
    final Map<Integer, Map.Entry<Integer, List<double[]>>> mapFaces = new HashMap<>();

    /**
     * The boats in the scene as the world map draws them, as the minimap shows them (one's own at its dock too): their
     * models seen from above as the game's minimap draws them (taken again every 5 ticks) and where their corners lie
     * in the world. Client thread.
     */
    List<Boat> boatsOnMap(int tick) {
        var top = client.getTopLevelWorldView();
        var boats = new ArrayList<Boat>();
        for (var boat : top == null ? List.<WorldEntity>of() : top.worldEntities()) {
            var deck = boat.getWorldView();
            if (deck == null || deck.getScene() == null) {
                continue;
            }
            var faces = mapFaces.get(deck.getId());
            if (faces == null || tick - faces.getKey() >= 5 || tick < faces.getKey()) {
                faces = Map.entry(tick, unmodifiableList(deckFaces(deck)));
                mapFaces.put(deck.getId(), faces);
            }
            int w = deck.getSizeX() * 128, h = deck.getSizeY() * 128;
            double[] corners = new double[6];
            boolean placed = true;
            for (int k = 0; k < 3 && placed; k++) {
                var p = boat.transformToMainWorld(new LocalPoint(k == 1 ? w : 0, k == 2 ? h : 0, deck.getId()));
                placed = p != null;
                if (placed) {
                    corners[2 * k] = top.getBaseX() + p.getX() / 128.0;
                    corners[2 * k + 1] = top.getBaseY() + p.getY() / 128.0;
                }
            }
            if (placed) {
                boats.add(new Boat(faces.getValue(), deck.getSizeX(), deck.getSizeY(), corners));
            }
        }
        mapFaces.keySet().removeIf(id -> top == null || top.worldEntities().byIndex(id) == null);
        return boats;
    }

    /**
     * The boat's models' faces seen from above, north up, in the deck's local units (128 a tile), the lower first:
     * per face its corners, how high it lies (floor, then height) and its colour. Client thread.
     */
    List<double[]> deckFaces(WorldView deck) {
        var textures = client.getTextureProvider();
        double brightness = textures == null ? 0.8 : textures.getBrightness();
        int north = deck.getSizeY() * 128;
        // Per face: its corners on the picture, how high it lies (floor, then height) and its colour.
        List<double[]> faces = new ArrayList<>();
        for (var floor : deck.getScene().getTiles()) {
            for (var row : floor) {
                for (var tile : row) {
                    if (tile == null) {
                        continue;
                    }
                    int z = tile.getPlane();
                    for (var object : tile.getGameObjects()) {
                        if (object != null && object.getSceneMinLocation().equals(tile.getSceneLocation())) {
                            faces(faces, object.getRenderable(), object.getLocalLocation(), object.getModelOrientation(),
                                z, north, textures, brightness);
                        }
                    }
                    var wall = tile.getWallObject();
                    if (wall != null) {
                        faces(faces, wall.getRenderable1(), wall.getLocalLocation(), 0, z, north, textures, brightness);
                        faces(faces, wall.getRenderable2(), wall.getLocalLocation(), 0, z, north, textures, brightness);
                    }
                    var ground = tile.getGroundObject();
                    if (ground != null) {
                        faces(faces, ground.getRenderable(), ground.getLocalLocation(), 0, z, north, textures, brightness);
                    }
                    var decoration = tile.getDecorativeObject();
                    if (decoration != null) {
                        faces(faces, decoration.getRenderable(), decoration.getLocalLocation(), 0, z, north, textures,
                            brightness);
                    }
                }
            }
        }
        faces.sort(Comparator.comparingDouble(f -> f[6]));
        return faces;
    }

    /** A model's faces into {@code faces}, turned by {@code orientation} (2048 a turn) and placed at {@code at}. */
    void faces(List<double[]> faces, Renderable renderable, LocalPoint at, int orientation, int floor, int north,
        TextureProvider textures, double brightness) {
        var model = renderable == null ? null : renderable instanceof Model ? (Model) renderable : renderable.getModel();
        if (model == null || at == null) {
            return;
        }
        float[] vx = model.getVerticesX(), vy = model.getVerticesY(), vz = model.getVerticesZ();
        int[] a = model.getFaceIndices1(), b = model.getFaceIndices2(), c = model.getFaceIndices3();
        int[] colors = model.getFaceColors1(), middle = model.getFaceColors2(), last = model.getFaceColors3();
        short[] texture = model.getFaceTextures();
        byte[] see = model.getFaceTransparencies();
        double sin = sin(orientation * PI / 1024), cos = cos(orientation * PI / 1024);
        for (int f = 0; f < model.getFaceCount(); f++) {
            int alpha = see == null ? 255 : 255 - (see[f] & 0xff);
            int[] corners = {a[f], b[f], c[f]};
            double height = -(vy[a[f]] + vy[b[f]] + vy[c[f]]) / 3;
            // Masts, sails and rigging (higher than the railings) left out: from above they covered the hull.
            if (last[f] == -2 || alpha == 0 || colors[f] == 0 || height > 120) {
                continue;
            }
            int rgb;
            if (texture != null && texture[f] != -1 && textures != null) {
                // Textured: its pixels' mean colour, as light as the face is lit (its colour is then a lightness).
                rgb = shade(average(textures, texture[f]), colors[f] & 127);
            } else {
                // The mean of its corners' colours (one colour when the third is -1).
                rgb = last[f] == -1 ? rgb(colors[f], brightness)
                    : mean(rgb(colors[f], brightness), rgb(middle[f], brightness), rgb(last[f], brightness));
            }
            var face = new double[8];
            for (int k = 0; k < 3; k++) {
                int v = corners[k];
                // The game turns a model so: x' = z sin + x cos, z' = z cos - x sin; its y grows downwards.
                face[2 * k] = at.getX() + vz[v] * sin + vx[v] * cos;
                face[2 * k + 1] = north - (at.getY() + vz[v] * cos - vx[v] * sin);
            }
            face[6] = floor * 1e6 + height;
            face[7] = (double) (alpha << 24 | rgb);
            faces.add(face);
        }
    }

    /** The mean of three colours. */
    int mean(int a, int b, int c) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            out = out << 8 | ((a >> shift & 0xff) + (b >> shift & 0xff) + (c >> shift & 0xff)) / 3;
        }
        return out;
    }

    /** Each texture's mean colour, by its id. */
    final Map<Integer, Integer> textureColors = new HashMap<>();

    int average(TextureProvider textures, int id) {
        return textureColors.computeIfAbsent(id, k -> {
            var all = textures.getTextures();
            var pixels = k < all.length && all[k] != null && all[k].isLoaded() ? all[k].getPixels() : null;
            if (pixels == null || pixels.length == 0) {
                return 0x808080;
            }
            long r = 0, g = 0, b = 0;
            for (int p : pixels) {
                r += p >> 16 & 0xff;
                g += p >> 8 & 0xff;
                b += p & 0xff;
            }
            int n = pixels.length;
            return (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
        });
    }

    /** {@code rgb} at the game's light {@code light} (0 to 127; 64 as it is). */
    int shade(int rgb, int light) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            out = out << 8 | min(255, (rgb >> shift & 0xff) * light / 64);
        }
        return out;
    }

    /** The game's colour (hue, saturation, lightness in 16 bits) in RGB, at the game's brightness. */
    int rgb(int hsl, double brightness) {
        double hue = (hsl >> 10 & 63) / 64.0 + 0.0078125, saturation = (hsl >> 7 & 7) / 8.0 + 0.0625;
        double lightness = (hsl & 127) / 128.0, q = lightness < 0.5 ? lightness * (1 + saturation)
            : lightness + saturation - lightness * saturation, p = 2 * lightness - q;
        int rgb = 0;
        for (double t : new double[]{hue + 1 / 3.0, hue, hue - 1 / 3.0}) {
            t = t < 0 ? t + 1 : t > 1 ? t - 1 : t;
            double v = 6 * t < 1 ? p + (q - p) * 6 * t : 2 * t < 1 ? q : 3 * t < 2 ? p + (q - p) * (2 / 3.0 - t) * 6 : p;
            rgb = rgb << 8 | min(255, (int) (pow(v, brightness) * 256));
        }
        return rgb;
    }

    final class GameOverlay extends Overlay {
        final Tint fillTint = new Tint(), borderTint = new Tint();

        GameOverlay() {
            setPosition(OverlayPosition.DYNAMIC);
            setLayer(OverlayLayer.ABOVE_SCENE);
        }

        public Dimension render(Graphics2D g) {
            if (!config.routeGame()) {
                return null;
            }
            Route route = drawn;
            Player player = client.getLocalPlayer();
            if (player == null) {
                return null;
            }
            var view = client.getTopLevelWorldView();
            boolean instance = view == null || view.isInstance();
            headSaid = false;
            if (route != null && (!instance || house.inside() || inCopy)) {
                // Not in other instances (their tiles copy a template); in the house the portal is the next thing.
                paintNextAction(g, route, player);
            }
            if (!headSaid && hdTiles) {
                head(null, null, player);
            }
            // With the route done its tiles still fade away; HD World Markers draws them when it is on.
            if (route == null && fading.isEmpty() || instance && !house.own() && !inCopy || hdTiles) {
                return null;
            }
            int plane = view.getPlane();
            Stroke old = g.getStroke();
            if (lines()) {
                paintLines(g, route, view, plane);
                g.setStroke(old);
                return null;
            }
            int fill = config.routeTileFill(), borderAlpha = config.routeTileBorder();
            double tileWidth = config.routeTileWidth();
            g.setStroke(new BasicStroke((float) max(0.5, min(8, tileWidth))));
            // No scene, also an expanded one, reaches further.
            eachTile(route, near(), Constants.EXTENDED_SCENE_SIZE, (point, color, strength) -> {
                var local = z(point) != plane ? null : yourHouse.local(view, point);
                Polygon tile = local == null ? null : tilePoly(view, local, plane);
                if (tile != null) {
                    g.setColor(fillTint.of(color, fill * strength));
                    g.fill(tile);
                    if (borderAlpha > 0 && tileWidth > 0) {
                        g.setColor(borderTint.of(color, borderAlpha * strength));
                        g.draw(tile);
                    }
                }
            });
            g.setStroke(old);
            return null;
        }
    }


    /** Tiles the extended scene reaches past each edge of the scene. */
    static final int EXPANDED_EDGE = (Constants.EXTENDED_SCENE_SIZE - Constants.SCENE_SIZE) / 2;

    /**
     * A tile's outline on the canvas, also past the scene's edge in an expanded scene: RuneLite's own takes the ground
     * there as flat, so the corners' heights are read from the extended scene's heights.
     */
    Polygon tilePoly(WorldView view, LocalPoint local, int plane) {
        int sx = local.getSceneX(), sy = local.getSceneY();
        if (sx >= 0 && sy >= 0 && sx < view.getSizeX() && sy < view.getSizeY()) {
            return getCanvasTilePoly(client, local);
        }
        var heights = view.getTileHeights();
        int ex = sx + EXPANDED_EDGE, ey = sy + EXPANDED_EDGE;
        if (heights == null || plane < 0 || plane >= heights.length || ex < 0 || ey < 0
            || ex + 1 >= heights[plane].length || ey + 1 >= heights[plane][ex].length) {
            return null;
        }
        int half = LOCAL_TILE_SIZE / 2, x = local.getX(), y = local.getY();
        Polygon poly = new Polygon();
        // The corners south-west, south-east, north-east, north-west: 0 is the tile's west or south side, 1 east or north.
        for (int[] c : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 1}}) {
            Point corner = localToCanvas(client, x + (2 * c[0] - 1) * half, y + (2 * c[1] - 1) * half,
                heights[plane][ex + c[0]][ey + c[1]]);
            if (corner == null) {
                return null;
            }
            poly.addPoint(corner.getX(), corner.getY());
        }
        return poly;
    }

    static final class RouteText {
        static final Color SEA = new Color(64, 200, 255);

        static Color color(Step step, Color walk, Color jump) {
            switch (step.kind) {
                case WALK:
                    return walk;
                case SAIL:
                case BOARD:
                case DISEMBARK:
                    return SEA;
                default:
                    return jump;
            }
        }

        static boolean lacks(Step step) {
            return step.said.lack != null;
        }

        /** The first step the player cannot take yet (drawn red from there on), or -1. */
        static int blockedFrom(Route route) {
            for (int i = 0; route != null && i < route.steps.size(); i++) {
                if (lacks(route.steps.get(i))) {
                    return i;
                }
            }
            return -1;
        }

        static String escape(String text) {
            return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }

        /** How a house step from outside joins the way in to what is used inside. */
        static final String INTO = " → ";
        /** The same in the game, whose font has no "→". */
        static final String THEN = " -> ";

        /**
         * A step's name as said: a house step by what it uses in the house ("Jewellery box 5 Burthorpe"), after its way in
         * and {@code then} unless that is null; a jump to the bank with what is taken there (" → Bank: Dramen staff").
         * {@code brief}: as a long text in the game says it ("Jwlry box 5").
         */
        static String named(Step step, String then, boolean brief) {
            var s = step.said;
            String name = step.kind != Kind.HOUSE || s.inHouse == null ? step.name
                : (then == null || s.into == null ? "" : brief && s.brief != null ? s.brief + ", " : s.into + then)
                + (brief && s.boxed != null ? s.boxed : s.inHouse);
            return s.taken == null || step.kind == Kind.BANK ? name : name + BankDetour.TO_BANK + String.join(", ", s.taken);
        }

        /**
         * A step as said in the game, over the head and on its tile: a house step outside the house by the way in and
         * what to use there ("Teleport to House -> Jewellery box 5 Burthorpe"), inside by what to use; a way into the
         * house with the house step after it; else as {@link #describe}. A long text cut short: "TP house, Jwlry box 2
         * -> Bank: Dramen staff".
         */
        static String said(Route route, Step step, boolean inside) {
            String text = saying(route, step, inside, false);
            // The game's font has no "→" (also in "… → Bank: …").
            return (text.length() > LONG ? saying(route, step, inside, true) : text).replace(INTO, THEN);
        }

        /** Characters above which a text in the game is said {@code brief}. */
        static final int LONG = 50;

        static String saying(Route route, Step step, boolean inside, boolean brief) {
            if (step.kind == Kind.HOUSE && step.name != null) {
                return named(step, inside ? null : THEN, brief);
            }
            int to = step.last();
            if (!inside && step.isJump() && to >= 0 && HousePlan.contains(to)) {
                // Into the house, then past the walk (and stairs) inside to what is used there.
                for (int i = route.steps.indexOf(step) + 1; i < route.steps.size(); i++) {
                    Step next = route.steps.get(i);
                    if (next.kind == Kind.HOUSE && next.name != null) {
                        return (brief && step.said.brief != null ? step.said.brief + ", " : describe(step) + THEN)
                            + named(next, null, brief);
                    }
                    if (next.kind != Kind.WALK && next.kind != Kind.STAIRS) {
                        break;
                    }
                }
            }
            return describe(step);
        }

        static String describe(Step step) {
            switch (step.kind) {
                case WALK:
                    return "Walk " + plural(step.points.length - 1, "tile")
                        + (step.doors.length > 0 ? " (" + plural(step.doors.length, "door") + ")" : "");
                case SAIL:
                    return "Sail about " + (step.points.length - 1) * CELL + " tiles";
                case STAIRS:
                    return step.name + " to floor " + z(step.last());
                default:
                    return step.name != null ? named(step, INTO, false) : step.kind.name().toLowerCase(ROOT);
            }
        }

        static final Color OUTLINE = new Color(0, 0, 0, 140);

        static void paint(Graphics2D g, MapView p, Route route, Color walk, Color jump) {
            float width = (float) max(2.5, min(6, pow(2, p.zoom()) / 2));
            Stroke solid = new BasicStroke(width, CAP_ROUND, JOIN_ROUND);
            Stroke dashed = new BasicStroke(max(2f, width - 1), CAP_ROUND, JOIN_ROUND, 1, new float[]{7, 6}, 0);
            Stroke outline = new BasicStroke(width + 2.5f, CAP_ROUND, JOIN_ROUND);
            int blocked = blockedFrom(route);
            for (int index = 0; index < route.steps.size(); index++) {
                Step step = route.steps.get(index);
                if (blocked >= 0 && index >= blocked) {
                    walk = CANNOT;
                    jump = CANNOT;
                }
                if (step.isJump()) {
                    var at = drawn(p, step.points);
                    int b = 3 * (step.points.length - 1);
                    if (shown(p, at, 0) && shown(p, at, b) && step.first() != step.last()) {
                        g.setStroke(dashed);
                        g.setColor(color(step, walk, jump));
                        g.draw(new Line2D.Double(p.screenX(at[0]), p.screenY(at[1]), p.screenX(at[b]), p.screenY(at[b + 1])));
                    }
                    g.setColor(jump);
                    for (int i : new int[]{0, b}) {
                        if (shown(p, at, i)) {
                            g.fill(circle(p.screenX(at[i]), p.screenY(at[i + 1]), 4));
                        }
                    }
                    continue;
                }
                var line = path(p, step.points, true);
                g.setStroke(outline);
                g.setColor(OUTLINE);
                g.draw(line);
                g.setStroke(solid);
                g.setColor(color(step, walk, jump));
                g.draw(line);
            }
            boolean ends = route.end >= 0 && visible(p, route.end);
            if (ends) {
                var end = circle(x(p, route.end), y(p, route.end), 6);
                g.setStroke(new BasicStroke(2f));
                g.setColor(isSea(route.end) ? SEA_END : END);
                g.fill(end);
                g.setColor(Color.WHITE);
                g.draw(end);
            }
            if (route.snapped() && visible(p, route.target)) {
                // The spot asked for, crossed out, with a thin line to where the route ends.
                double tx = x(p, route.target), ty = y(p, route.target);
                g.setStroke(new BasicStroke(2.5f));
                g.setColor(END);
                g.draw(new Line2D.Double(tx - 6, ty - 6, tx + 6, ty + 6));
                g.draw(new Line2D.Double(tx - 6, ty + 6, tx + 6, ty - 6));
                if (ends) {
                    g.setStroke(new BasicStroke(1.5f, CAP_BUTT, JOIN_MITER, 1, new float[]{3, 4}, 0));
                    g.draw(new Line2D.Double(tx, ty, x(p, route.end), y(p, route.end)));
                }
            }
        }

        /** The points' line where shown, broken where not. */
        static Path2D path(MapView p, int[] points) {
            return path(p, points, false);
        }

        /**
         * The same, {@code inView}: without the pieces wholly past one edge of the view (a long custom route has tens
         * of thousands, a few of them in view). Not for dashes: their pattern would start again where the view begins.
         */
        static Path2D path(MapView p, int[] points, boolean inView) {
            var line = new Path2D.Double();
            var at = drawn(p, points);
            // Past the widest stroke's half: a piece's end there leaves no cap in view.
            double m = 16, right = p.width() + m, bottom = p.height() + m, lastX = 0, lastY = 0;
            boolean drawing = false;
            int lastSide = -1;
            for (int i = 0; i < at.length; i += 3) {
                if (!shown(p, at, i)) {
                    drawing = false;
                    lastSide = -1;
                    continue;
                }
                double x = p.screenX(at[i]), y = p.screenY(at[i + 1]);
                int side = !inView ? 0 : (x < -m ? 1 : x > right ? 2 : 0) | (y < -m ? 4 : y > bottom ? 8 : 0);
                if (lastSide >= 0 && (side & lastSide) == 0) {
                    if (!drawing) {
                        line.moveTo(lastX, lastY);
                        drawing = true;
                    }
                    line.lineTo(x, y);
                } else {
                    drawing = false;
                }
                lastSide = side;
                lastX = x;
                lastY = y;
            }
            return line;
        }

        /**
         * Per map, where routes' points are drawn on it, worked out once per points and map (not per point every
         * frame): the two views may show different maps. Weakly: a version's maps go with it.
         */
        static final Map<BaseMap, Map<int[], float[]>> DRAWN = new WeakHashMap<>();

        /**
         * Per point: its x and y as drawn ({@code NaN} where this map does not show it) and its floor (-1 at sea: shown on
         * every floor).
         */
        static synchronized float[] drawn(MapView p, int[] points) {
            return DRAWN.computeIfAbsent(p.map(), map -> new WeakHashMap<>()).computeIfAbsent(points, k -> {
                float[] at = new float[points.length * 3];
                for (int i = 0; i < points.length; i++) {
                    int node = points[i];
                    boolean sea = isSea(node);
                    var game = worldPoint(node);
                    var shown = sea ? game : p.shown(game);
                    at[3 * i] = !p.shows(game) ? Float.NaN : sea ? Tiles.x(node) : shown.getX() + 0.5f;
                    at[3 * i + 1] = sea ? Tiles.y(node) : shown.getY() + 0.5f;
                    at[3 * i + 2] = sea ? -1 : shown.getPlane();
                }
                return at;
            });
        }

        static boolean shown(MapView p, float[] at, int i) {
            return !Float.isNaN(at[i]) && (at[i + 2] < 0 || at[i + 2] == p.plane());
        }

        static boolean visible(MapView p, int node) {
            var game = worldPoint(node);
            // Where the map draws it: a part drawn elsewhere (the Kalphite Lair) there, on the floor drawn.
            return p.shows(game) && (isSea(node) || p.shown(game).getPlane() == p.plane());
        }

        static double x(MapView p, int node) {
            return p.screenX(isSea(node) ? Tiles.x(node) : p.shown(worldPoint(node)).getX() + 0.5);
        }

        static double y(MapView p, int node) {
            return p.screenY(isSea(node) ? Tiles.y(node) : p.shown(worldPoint(node)).getY() + 0.5);
        }
    }
}

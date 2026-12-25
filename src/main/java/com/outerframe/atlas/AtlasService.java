package com.outerframe.atlas;

import static net.runelite.api.gameval.VarPlayerID.*;
import static net.runelite.api.GameState.*;
import static javax.swing.SwingUtilities.*;
import static com.outerframe.OuterFrameConfig.*;

import com.outerframe.OuterFrameConfig;
import com.outerframe.PanelLayout;
import com.outerframe.PinnedMapHost;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.geom.RoundRectangle2D;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import java.util.stream.*;
import javax.inject.*;
import net.runelite.api.*;
import net.runelite.api.coords.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.*;
import net.runelite.client.callback.*;
import net.runelite.client.config.*;
import net.runelite.client.eventbus.*;
import net.runelite.client.events.*;
import net.runelite.client.game.*;
import net.runelite.client.input.KeyManager;
import net.runelite.client.input.MouseManager;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;

/** Local world map. Cache snapshots belong to the client thread and Swing owns the map panel. */
public final class AtlasService implements PinnedMapHost.Window {
    @Inject EventBus bus;
    @Inject com.google.gson.Gson gson;
    @Inject net.runelite.client.plugins.PluginManager plugins;
    private volatile ShortestPathBridge routes;
    private final RoutePreview preview = new RoutePreview();
    private Runnable displayedRoute;
    private boolean partialNotified;
    @Inject KeyManager keys;
    @Inject MouseManager mouse;
    @Inject OverlayManager overlays;
    private MapShortcuts shortcuts;
    private boolean registered;

    /** Unlocks are read at most this often while things change; quest states this often at all. */
    static final int UNLOCK_TICKS = 5, QUEST_TICKS = 100;

    @Inject
    Client client;

    @Inject
    ClientThread clientThread;

    @Inject
    WorldMapPointManager worldMapPoints;

    @Inject
    ItemManager itemManager;

    @Inject
    SpriteManager spriteManager;

    @Inject
    OuterFrameConfig config;

    @Inject
    ConfigManager configManager;

    ExecutorService io;
    final AtomicBoolean repaintPending = new AtomicBoolean();
    TileCache tiles;
    MapScreen screen;
    volatile BigWindow fullMap;
    IconLayer gameIcons;
    // Location and game flags are captured together on the client thread.
    WorldPoint lastPlayer;
    private WorldPoint approach;
    private MapContext lastContext;
    // The player can arrive before the map data. Resolve again on the EDT once it is available.
    private WorldPoint pendingPlayer;
    private MapContext pendingContext;
    private static final String STATIC_POINT = "net.runelite.client.plugins.worldmap.MapPoint";
    private static final String CLUE_POINT = "net.runelite.client.plugins.cluescrolls.ClueScrollWorldMapPoint";
    private static final String QUEST_POINT = "com.questhelper.tools.QuestHelperWorldMapPoint";

    @lombok.Value
    private static class Marker {
        WorldPoint anchor, target;
        BufferedImage image;
        net.runelite.api.Point imagePoint;
        String label;
        boolean snap, projected;
    }

    private volatile List<Marker> marks = List.of();
    private final Set<Integer> requestedIcons = new HashSet<>();
    /** What the requirements of the data shown read; null before it loads. */
    volatile Unlocks.Watched watched;
    /** Each skill's real level as last seen, so only a level gained marks unlocks for a new look. Client thread. */
    final int[] realLevels = new int[Skill.values().length];
    /** Counts starts and stops, so late callbacks of an earlier run do nothing. */
    final AtomicInteger life = new AtomicInteger();
    Unlocks unlocks;
    /** The quest check under way, else null. Client thread. */
    private Unlocks.QuestPass questPass;
    boolean unlocksDirty = true;
    int ticks, lastUnlockTick = -UNLOCK_TICKS, lastQuestTick = -QUEST_TICKS;

    /** Open lazily when the client has a canvas. EDT only. */
    public void start() {
        int started = life.incrementAndGet();
        io = Executors.newFixedThreadPool(2, threads("Reframe map", Thread.NORM_PRIORITY - 1));
        tiles = new TileCache(client, clientThread, io, this::tileLoaded, gson);
        screen = new MapScreen(tiles, config);
        fullMap = new BigWindow(client, screen);
        fullMap.panelOverlay.attach(overlays);
        overlays.add(fullMap.panelOverlay);
        fullMap.resize.save = (key, value) -> configManager.setConfiguration(GROUP, key, value);
        routes = new ShortestPathBridge(plugins, bus, clientThread, () -> {
            if (started == life.get() && screen != null) refreshRoute();
        });
        screen.view.addOverlay(preview);
        routes.start();
        refreshRoute();
        gameIcons = gameIconLayer(screen);
        MapView view = screen.view;
        view.addWidget((g, w, h, bottom, clicks) -> paintMarks(view, g, clicks));
        clientThread.invoke(() -> {
            if (life.get() == started) {
                checkGrave();
                Player player = client.getLocalPlayer();
                if (player != null && client.getGameState() == LOGGED_IN) {
                    updatePlayer(player);
                }
            }
        });
        screen.view.linesChoice = value -> configManager.setConfiguration(GROUP, "linesOff", value);
        screen.icons.set = (key, value) -> configManager.setConfiguration(GROUP, key, value);
        bus.register(this);
        registered = true;
        shortcuts = new MapShortcuts(client, config, fullMap);
        bus.register(shortcuts);
        keys.registerKeyListener(shortcuts);
        mouse.registerMouseListener(shortcuts);
        // The game's pictures of teleports and runecrafting altars: an item's, or a sprite's (~id).
        PoiIcons.load = (id, done) -> {
            if (id > 0) {
                var image = itemManager.getImage(id);
                image.onLoaded(() -> done.accept(image));
            } else {
                spriteManager.getSpriteAsync(~id, 0, done);
            }
        };
        PoiIcons.loaded = () -> picturesReady(started);
        tiles.setErrorListener(() -> {
            if (started == life.get() && screen != null) {
                screen.view.setMapUnavailable(true);
            }
        });
        tiles.setIconListener(() -> {
            if (started == life.get() && screen != null && screen.data != null) {
                updateIcons(started, screen.data);
                screen.icons.setData(screen.data);
                if (screen.iconsShown && screen.sidebar.active == screen.iconsFloat) {
                    screen.refreshIcons();
                }
            }
        });
        tiles.start(index -> {
            if (started != life.get() || screen == null) return;
            index.activate();
            screen.view.setMapUnavailable(false);
            updateIcons(started, index.data);
            screen.setData(index.maps, index.data);
            if (pendingPlayer != null) {
                screen.view.setPlayer(pendingPlayer, MapContext.resolve(index.maps, pendingPlayer, pendingContext));
            }
        });
    }

    /** Reindex after a batch of scenery adds icons. Never reset zoom or move the player when one arrives. */
    private void updateIcons(int started, MapData data) {
        gameIcons.setIcons(data.icons);
        var reads = new Unlocks.Watched(Stream.concat(Poi.flatten(data.pois).stream(),
            Poi.flatten(data.gameIcons).stream()).flatMap(poi -> Stream.concat(
            poi.members().stream().map(member -> member.needs), poi.links().stream().map(link -> link.needs)))
            .collect(Collectors.toList()));
        Set<Integer> fresh = new LinkedHashSet<>();
        for (MapData.Icon icon : data.icons) {
            if (icon.poi.type == PoiType.QUEST_START) reads.add(icon.poi.name);
            if (icon.element >= 0 && requestedIcons.add(icon.element)) fresh.add(icon.element);
        }
        for (PoiType type : PoiType.values()) {
            if (type.element >= 0 && requestedIcons.add(type.element)) fresh.add(type.element);
        }
        if (watched == null || !watched.quests.equals(reads.quests)
            || !Arrays.equals(watched.varbits, reads.varbits) || !Arrays.equals(watched.varps, reads.varps)) {
            watched = reads;
            clientThread.invokeLater(() -> {
                if (started == life.get()) {
                    unlocksDirty = true;
                    lastQuestTick = ticks - QUEST_TICKS;
                }
            });
        }
        if (!fresh.isEmpty()) {
            whenGameLoaded(started, () -> GameIcons.loadElements(client, fresh), PoiIcons::clearCache);
        }
    }

    void whenGameLoaded(int started, BooleanSupplier load, Runnable after) {
        clientThread.invokeLater(() -> {
            if (started != life.get()) {
                return true;
            }
            if (client.getGameState().getState() < LOGIN_SCREEN.getState() || !load.getAsBoolean()) {
                return false;
            }
            after.run();
            picturesReady(started);
            return true;
        });
    }

    // A key opened before client sprites arrived would otherwise keep its placeholder
    // images until the user closed it. Coalesce multiple client callbacks on the EDT.
    private final AtomicBoolean picturesPending = new AtomicBoolean();

    void picturesReady(int started) {
        if (started != life.get() || !picturesPending.compareAndSet(false, true)) {
            return;
        }
        invokeLater(() -> {
            picturesPending.set(false);
            if (started == life.get() && screen != null) {
                if (screen.iconsShown && screen.sidebar.active == screen.iconsFloat) {
                    screen.refreshIcons();
                }
                screen.view.repaint();
            }
        });
    }

    /** These controls are present only while the separate routing plugin is running. */
    private void refreshRoute() {
        var bridge = routes;
        var view = screen.view;
        var action = bridge.clearAction();
        var line = bridge.line();
        preview.set(bridge.target(), line);
        view.repaint();
        // Progress does not change the controls. Warn once per selected destination.
        if (action != displayedRoute) partialNotified = false;
        if (!line.steps.isEmpty() && !line.reached && !partialNotified) {
            partialNotified = true;
            view.showToast("Partial route to the closest reachable tile");
        }
        if (action != null && action == displayedRoute) return;
        displayedRoute = action;
        view.router = bridge.available() ? point -> {
            if (view.player == null) {
                view.showToast("Waiting for your location");
                return;
            }
            if (point == null || view.map == null) {
                view.showToast("Choose a destination on the map");
                return;
            }
            bridge.route(point);
        } : null;
        screen.setRouteClear(action);
        screen.sidebar.sync();
    }

    IconLayer gameIconLayer(MapScreen on) {
        var layer = new IconLayer(on.view, config::iconSize);
        on.view.addOverlay(layer);
        on.view.hitLayers.add(layer);
        on.view.badgeCover = layer::covers;
        on.view.gameSprite = layer::sprite;
        return layer;
    }

    /** Daemon threads called {@code name} at {@code priority}, for the plugin's own executors. */
    static ThreadFactory threads(String name, int priority) {
        return runnable -> {
            var thread = new Thread(runnable, name);
            thread.setDaemon(true);
            thread.setPriority(priority);
            return thread;
        };
    }

    /** Also safe after a startUp that failed half-way: only what was made is undone. */
    public void stop() {
        if (routes != null) {
            routes.stop();
            routes = null;
            displayedRoute = null;
            preview.set(null, ShortestPathBridge.Line.EMPTY);
        }
        if (shortcuts != null) {
            mouse.unregisterMouseListener(shortcuts);
            keys.unregisterKeyListener(shortcuts);
            bus.unregister(shortcuts);
            shortcuts = null;
        }
        if (registered) {
            bus.unregister(this);
            registered = false;
        }
        life.incrementAndGet();
        if (tiles != null) {
            tiles.clear();
            tiles = null;
        }
        LocalMapIndex.deactivate();
        requestedIcons.clear();
        GameIcons.clear();
        PoiIcons.clearCache();
        PoiIcons.load = (id, done) -> { };
        PoiIcons.loaded = () -> { };
        if (fullMap != null) {
            overlays.remove(fullMap.panelOverlay);
            fullMap.dispose();
        }
        if (screen != null) {
            screen.stop();
        }
        if (io != null) {
            io.shutdownNow();
        }
        marks = List.of();
        lastPlayer = approach = pendingPlayer = null;
        lastContext = pendingContext = null;
        unlocks = null;
        questPass = null;
        unlocksDirty = true;
        watched = null;
        Arrays.fill(realLevels, 0);
        screen = null;
        gameIcons = null;
        fullMap = null;
    }

    void screens(Consumer<MapScreen> change) {
        int started = life.get();
        invokeLater(() -> {
            if (started == life.get() && screen != null) {
                change.accept(screen);
            }
        });
    }

    @Subscribe
    public void onGameTick(GameTick tick) {
        ticks++;
        var player = client.getLocalPlayer();
        WorldPoint location = null;
        if (player != null && client.getGameState() == LOGGED_IN) {
            location = updatePlayer(player);
            updateUnlocks();
        }
        var bridge = routes;
        if (bridge != null) bridge.tick(location);
    }

    /** Keep RuneLite's current clue and quest points separate from route planning. */
    WorldPoint updatePlayer(Player player) {
        var location = playerLocation(player);
        if (location != null) {
            MapContext context = MapContext.detect(client, location, approach);
            if (context == null || !context.house) approach = location;
            if (!location.equals(lastPlayer) || !Objects.equals(context, lastContext)) {
                lastPlayer = location;
                lastContext = context;
                screens(s -> {
                    pendingPlayer = location;
                    pendingContext = context;
                    s.view.setPlayer(location, MapContext.resolve(s.view.maps, location, context));
                });
            }
        }
        updateMarks();
        return location;
    }

    void updateMarks() {
        var next = new ArrayList<Marker>();
        // Snapshot the public data on the client thread. Never snap or mutate the
        // plugin's actual point. The native map may be displaying it at the same time.
        worldMapPoints.removeIf(point -> {
            String type = point.getClass().getName();
            if (STATIC_POINT.equals(type) && !point.isSnapToEdge()) return false;
            var image = point.getImage();
            if (point.getWorldPoint() != null && image != null) {
                boolean clue = CLUE_POINT.equals(type);
                String label = clue ? PoiType.t("rfClue") : point.getTooltip();
                next.add(new Marker(point.getWorldPoint(), point.getTarget(), image, point.getImagePoint(),
                    label != null ? label : point.getName(), clue || point.isSnapToEdge(), QUEST_POINT.equals(type)));
            }
            return false;
        });
        if (!marks.equals(next)) {
            marks = next;
            tileLoaded();
        }
    }

    void paintMarks(MapView view, Graphics2D g, MapView.Clicks clicks) {
        List<Marker> frame = marks;
        if (frame.isEmpty() || view.map == null) return;
        var occupied = new ArrayList<Rectangle>();
        if (view.playerArrow != null) occupied.add(view.playerArrow.shape.getBounds());
        if (view.routeArrow != null) occupied.add(view.routeArrow.shape.getBounds());
        if (!view.dockButton.isEmpty()) occupied.add(view.dockButton);
        if (view.cornerButtons) {
            occupied.add(FloatingMapPane.reserved(view.width(), view.height(), false));
            occupied.add(FloatingMapPane.reserved(view.width(), view.height(), true));
        }
        for (Marker mark : frame) {
            var point = markerWorldPoint(view, mark.anchor, mark.projected);
            if (!view.shows(point)) continue;
            WorldPoint shown = view.shown(point);
            var on = view.asTurned(view.screenX(shown.getX() + 0.5), view.screenY(shown.getY() + 0.5));
            int w = mark.image.getWidth(), h = mark.image.getHeight();
            int x = (int) on.getX() - (mark.imagePoint == null ? w / 2 : mark.imagePoint.getX());
            int y = (int) on.getY() - (mark.imagePoint == null ? h / 2 : mark.imagePoint.getY());
            Rectangle bounds = new Rectangle(x, y, w, h);
            if (mark.snap) {
                var edge = view.edge(x + w / 2.0, y + h / 2.0, w / 2.0 + 3, h / 2.0 + 3);
                bounds.setLocation((int) Math.round(edge.getX() - w / 2.0), (int) Math.round(edge.getY() - h / 2.0));
                if (bounds.x != x || bounds.y != y || view.obstructed(bounds.x, bounds.y, w, h)) {
                    separatePins(bounds, occupied, view.width(), view.height());
                }
            }
            if (!bounds.intersects(0, 0, view.width(), view.height())) continue;
            occupied.add(bounds);
            g.drawImage(mark.image, bounds.x, bounds.y, null);
            // Focus and route to the same destination. Some plugins publish a
            // separate jump target for an icon such as an entrance.
            clicks.add(new RoundRectangle2D.Double(bounds.x, bounds.y, w, h, 8, 8),
                mark.target != null ? mark.target : point, mark.label);
        }
    }

    static WorldPoint markerWorldPoint(MapView view, WorldPoint point, boolean projected) {
        // Quest Helper supplies native chart X/Y and retains the game's plane.
        // Reverse the local chart transform once. Other providers supply world tiles.
        var atlas = WorldMapMoves.local;
        if (!projected || atlas == null || view.map == null) return point;
        var move = atlas.displayMove(view.map.id, point.getX(), point.getY());
        if (move == null || point.getPlane() < move.plane || point.getPlane() >= move.plane + move.planes) {
            return point;
        }
        return point.dx(move.dx).dy(move.dy);
    }

    /** Keep a collision on the same edge, choosing the closest clear slot.
     * Only displaced markers move. Fixed locations retain their exact tile.
     */
    static void separatePins(Rectangle pin, List<Rectangle> occupied, int width, int height) {
        if (occupied.isEmpty() || !overlaps(pin, occupied)) return;
        boolean vertical = Math.min(pin.x, width - pin.x - pin.width) <= Math.min(pin.y, height - pin.y - pin.height);
        // A short edge can fill up when the player, route and quest share a corner.
        // Continue around the corner if every slot on the first edge is occupied.
        if (!moveAlong(pin, occupied, width, height, vertical)) {
            moveAlong(pin, occupied, width, height, !vertical);
        }
    }

    private static boolean moveAlong(Rectangle pin, List<Rectangle> occupied, int width, int height, boolean vertical) {
        int length = vertical ? pin.height : pin.width;
        int limit = (vertical ? height : width) - length - 3;
        int origin = vertical ? pin.y : pin.x;
        int best = origin, distance = Integer.MAX_VALUE;
        Rectangle test = new Rectangle(pin);
        for (Rectangle other : occupied) {
            int before = vertical ? other.y : other.x;
            int after = before + (vertical ? other.height : other.width);
            for (int pos : new int[]{before - 3 - length, after + 3}) {
                if (pos < 3 || pos > limit || Math.abs(pos - origin) >= distance) continue;
                if (vertical) test.y = pos;
                else test.x = pos;
                if (!overlaps(test, occupied)) {
                    best = pos;
                    distance = Math.abs(pos - origin);
                }
            }
        }
        if (distance == Integer.MAX_VALUE) return false;
        if (vertical) pin.y = best;
        else pin.x = best;
        return true;
    }

    private static boolean overlaps(Rectangle pin, List<Rectangle> occupied) {
        for (Rectangle other : occupied) if (pin.intersects(other)) return true;
        return false;
    }

    /** As the game's maps show it: in instances the copied real location, on a boat the boat's main-world place. */
    WorldPoint playerLocation(Player player) {
        var local = player.getLocalLocation();
        var view = player.getWorldView();
        if (local != null && view != null && !view.isTopLevel()) {
            var boat = client.getTopLevelWorldView().worldEntities().byIndex(view.getId());
            local = boat != null ? boat.transformToMainWorld(local) : null;
        }
        if (local == null) return null;
        // The new scene can still be settling during a LOGGED_IN transition.
        var active = client.getWorldView(local.getWorldView());
        if (active == null || active.isInstance() && active.getInstanceTemplateChunks() == null) return null;
        return WorldPoint.fromLocalInstance(client, local);
    }

    void updateUnlocks() {
        var reads = watched;
        if (reads == null || client.getGameState() != LOGGED_IN) {
            return;
        }
        if (questPass != null && questPass.watched != reads) {
            questPass = null;
            lastQuestTick = ticks - QUEST_TICKS;
        }
        if (questPass == null && ticks - lastQuestTick >= QUEST_TICKS) {
            questPass = new Unlocks.QuestPass(reads, unlocks);
            lastQuestTick = ticks;
        }
        // Publish quests together, or the map would rebuild on every tick of a pass.
        boolean quests = questPass != null && questPass.advance(client);
        boolean due = unlocksDirty && ticks - lastUnlockTick >= UNLOCK_TICKS || ticks - lastUnlockTick >= QUEST_TICKS;
        if (!due && !quests || unlocks == null && !quests) {
            return;
        }
        var previous = unlocks;
        unlocks = Unlocks.capture(client, reads, previous, quests ? questPass : null);
        unlocksDirty = false;
        lastUnlockTick = ticks;
        if (quests) {
            questPass = null;
        }
        if (unlocks.equals(previous)) {
            // Varbits change all the time; rebuilding the detail card for nothing made the map stutter.
            unlocks = previous;
            return;
        }
        var current = unlocks;
        screens(s -> s.setUnlocks(current));
    }

    @Subscribe
    public void onStatChanged(StatChanged event) {
        int skill = event.getSkill().ordinal();
        if (realLevels[skill] != event.getLevel()) {
            realLevels[skill] = event.getLevel();
            unlocksDirty = true;
        }
    }

    /** Varbits change all the time; only those (and varps) a requirement reads matter, and the teleport timers. */
    @Subscribe
    public void onVarbitChanged(VarbitChanged event) {
        var reads = watched;
        if (reads != null && (reads.watches(event.getVarbitId()) || reads.watchesVarp(event.getVarpId()))
            || event.getVarpId() == AIDE_TELE_TIMER || event.getVarpId() == SLUG2_REGIONUID) {
            unlocksDirty = true;
        }
        if (event.getVarbitId() == VarbitID.GRAVESTONE_VISIBLE || event.getVarpId() == GRAVESTONE_CREATION_DEATH_COORD) {
            checkGrave();
        }
    }

    /** One's grave from the game: standing while GRAVESTONE_VISIBLE is not 0 (not a flag), on the tile one died on. */
    void checkGrave() {
        int coord = client.getVarpValue(GRAVESTONE_CREATION_DEATH_COORD);
        showGrave(client.getVarbitValue(VarbitID.GRAVESTONE_VISIBLE) != 0 && coord > 0 ? WorldPoint.fromCoord(coord) : null);
    }

    void showGrave(WorldPoint at) {
        invokeLater(() -> {
            if (screen != null) {
                screen.view.setGrave(at);
            }
        });
    }

    @Subscribe
    public void onProfileChanged(ProfileChanged event) {
        screens(s -> {
            if (fullMap != null) {
                fullMap.place();
            }
            if (s.iconsShown) {
                s.refreshIcons();
            }
        });
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event) {
        var game = event.getGameState();
        if (game == LOGGED_IN) {
            unlocksDirty = true;
            lastQuestTick = ticks - QUEST_TICKS;
            var player = client.getLocalPlayer();
            if (player != null) updatePlayer(player);
        }
        if (game == LOADING && lastPlayer != null) {
            lastPlayer = null;
            lastContext = null;
            screens(s -> {
                pendingPlayer = null;
                pendingContext = null;
                s.view.setPlayer(null, null);
            });
        }
        if (game == LOGIN_SCREEN || game == HOPPING || game == CONNECTION_LOST) {
            var bridge = routes;
            if (bridge != null) bridge.reset();
            lastPlayer = approach = null;
            lastContext = null;
            unlocks = null;
            questPass = null;
            marks = List.of();
            showGrave(null);
            screens(s -> {
                pendingPlayer = null;
                pendingContext = null;
                s.view.resetLocation();
                s.setUnlocks(null);
            });
        }
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event) {
        if (!GROUP.equals(event.getGroup())) {
            return;
        }
        switch (event.getKey()) {
            case "fullScreenDefault":
                // Change the next action, never the map the player is browsing.
                screens(s -> {
                    s.sidebar.placeWindow();
                    s.sidebar.window.repaint();
                });
                return;
            case BACKGROUND:
                screens(s -> {
                    if (fullMap != null) fullMap.refreshRestoreBackground();
                });
                return;
            case SHOW_MAP_PANEL:
            case "preset":
            case "mapSizing":
            case "verticalMap":
            case "invertMapSide":
            case "mapGap":
            case "lockMapSize":
            case "mapHorizontalBounds":
            case "mapVerticalBounds":
            case MAP_MODERN_BOUNDS:
                screens(s -> {
                    if (fullMap != null) fullMap.place();
                });
                return;
            case "linesOff":
                screens(s -> s.view.setLinesOff(config.linesOff()));
                return;
            case "iconsOff":
                screens(s -> {
                    s.view.setIconsOff(config.iconsOff());
                    s.icons.changed.run();
                });
                return;
            case "showLabels":
            case "questStatus":
            case "hideCompletedQuests":
            case "markLocked":
            case "onlyUsable":
                screens(s -> s.icons.changed.run());
                break;
            case "iconSize":
                break;
            default:
                // Placement and visibility changes flow through PinnedMapHost.
                return;
        }
        refreshLater();
    }

    void tileLoaded() {
        if (repaintPending.compareAndSet(false, true)) {
            invokeLater(() -> {
                repaintPending.set(false);
                refresh();
            });
        }
    }

    void refreshLater() {
        invokeLater(this::refresh);
    }

    void refresh() {
        if (screen != null) {
            screen.view.repaint();
        }
    }

    @Override public Rectangle dockBounds() {
        BigWindow w = fullMap;
        return w == null ? null : w.panelOverlay.dockBounds();
    }

    @Override public void paintDock(Graphics2D g) {
        BigWindow w = fullMap;
        if (w != null) w.panelOverlay.paintDock(g);
    }

    /** Called only on the EDT. A null game is a temporary suspension. */
    public void syncFrame(java.awt.Rectangle game, java.awt.Dimension canvasSize, PinnedMapHost.Mode mode) {
        if (fullMap != null) {
            fullMap.syncFrame(game, canvasSize, mode);
        }
    }

    @Override public void syncLayout(Rectangle game, java.awt.Dimension canvas, PinnedMapHost.Mode mode,
                                     PanelLayout panels, Rectangle floater) {
        if (fullMap != null) fullMap.syncFrame(game, canvas, mode, panels, floater);
    }
}

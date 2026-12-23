package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;

import static java.awt.Cursor.*;
import static com.outerframe.atlas.IconLayer.*;
import static java.lang.System.*;
import static java.awt.Color.*;
import static com.outerframe.atlas.WorldMapMoves.*;
import static com.outerframe.atlas.BaseMap.FULL;
import static com.outerframe.atlas.BaseMap.SURFACE;
import static java.awt.BasicStroke.*;
import static com.outerframe.atlas.PoiType.*;
import static java.awt.RenderingHints.*;
import static com.outerframe.atlas.HousePlan.*;
import static com.outerframe.atlas.TileCache.*;
import static java.lang.Math.*;

import java.util.concurrent.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import java.util.stream.*;
import javax.swing.*;
import javax.swing.Timer;
import lombok.*;
import lombok.experimental.Accessors;
import com.outerframe.atlas.TileCache.Key;
import net.runelite.api.coords.*;

/** The map: tiles, icons, transport lines and the player. x grows east, y north, one unit per tile; zoom is log2 pixels per tile. */
@Getter
@Accessors(fluent = true)
class MapView extends JComponent {
    interface Overlay {
        void paint(Graphics2D g, MapView projection);
    }

    interface Widget {
        void paint(Graphics2D g, int width, int height, int bottom, Clicks clicks);
    }

    interface Clicks {
        void add(RoundRectangle2D shape, WorldPoint location, String tooltip);

        boolean hovered(RoundRectangle2D shape);
    }

    /** Clickable icons drawn by others (the game's); asked only when none of ours is under the mouse. */
    interface HitLayer {
        Poi hit(Point point, MapView projection);

        default Point2D labelAnchor(Poi poi, MapView projection) {
            return null;
        }

        default Point2D iconCenter(Poi poi, MapView projection) {
            return null;
        }
    }

    @RequiredArgsConstructor
    static class Control {
        final RoundRectangle2D shape;
        final Runnable action;
        final WorldPoint location;
        final String tooltip;
    }

    static final Color CONTROL_FILL = new Color(22, 24, 28, 225), CONTROL_HOVER = new Color(52, 56, 64, 235);
    static final Color CONTROL_EDGE = new Color(255, 255, 255, 45);
    static final Font CONTROL_FONT = GameSkin.BOLD;
    static final int CONTROL = 34;

    static int floorGroupWidth(FontMetrics metrics) {
        return CONTROL * 2 + 4 + metrics.stringWidth("Floor 0") + 24;
    }

    static int widgetBottom(int height) {
        return height - MARGIN - 18 - CONTROL - 8;
    }

    static final int MARGIN = 12;

    static final double MIN_ZOOM = -5, MAX_ZOOM = 5;
    static final Color BACKGROUND = new Color(10, 12, 16), LABEL_BACKGROUND = new Color(41, 35, 29, 235);
    static final Font LABEL_FONT = GameSkin.BOLD, SMALL_FONT = GameSkin.SMALL;
    static final Color NOTICE_TEXT = new Color(200, 200, 200);
    static final BasicStroke THIN = new BasicStroke(1f);
    static final Font REGION_FONT = GameSkin.BOLD;
    static final Color REGION_COLOR = new Color(255, 236, 190);
    /** The game's own colour of its oceans' names; its seas' are lighter here, unlike towns'. */
    static final Color OCEAN_COLOR = new Color(0x1de0e0), SEA_COLOR = new Color(170, 225, 240);
    /** The game's own colour of a floor's name ("Upper level") on a map drawing floors side by side. */
    static final Color FLOOR_COLOR = new Color(0xffff00);
    /** The game's small places ("Altar" in the Ourania Cave), in the game's small size. */
    static final Font SMALL_PLACE_FONT = GameSkin.BODY;

    @RequiredArgsConstructor
    static class Drawn {
        final Poi poi;
        final double x, y, radius;
    }

    final TileCache tiles;
    final OuterFrameConfig config;

    BaseMaps maps;
    BaseMap map;
    int plane;
    /** Volatile: the route's extras thread reads them while Swing sets them. */
    volatile List<Poi> pois = List.of();
    Set<Poi> hidden = Set.of();
    List<Poi> searchExtras = List.of();
    List<MapData.Place> labels = List.of();
    volatile Unlocks unlocks;
    Poi selected;
    Poi hovered;
    WorldPoint player;
    WorldPoint outside;
    // The player's location is independent of the official chart being browsed.
    MapContext context;
    boolean waitingForLocation;
    Runnable stateChanged = () -> { };

    boolean noticeVisible() {
        return following && context != null;
    }

    boolean hasEntrance() {
        return context != null && maps != null && context.anchor != null && context.anchorMap >= 0
            && maps.byId(context.anchorMap) != null;
    }

    /** The player is in a house, shown where it stands. */
    boolean home, following;
    double centerX = 3222, centerY = 3218;
    double zoom = 1;
    double targetX = centerX, targetY = centerY;
    double targetZoom = zoom;
    Point anchorScreen;
    Point2D anchorWorld;
    static final int STEP_MS = 15;
    final Timer animator = new Timer(STEP_MS, e -> step());
    long lastStep;
    /** The animator's step repaints. */
    boolean stepping;

    List<Drawn> drawn = new ArrayList<>();
    List<Control> controls = new ArrayList<>();
    final List<Widget> widgets = new CopyOnWriteArrayList<>();
    /** Kinds whose destination lines are hidden. */
    Set<PoiType> linesOff = EnumSet.noneOf(PoiType.class);
    Consumer<String> linesChoice = value -> { };
    /** Kinds of icons the Icons panel hides (the setting iconsOff). */
    volatile Set<String> iconsOff = Set.of();
    volatile boolean mapUnavailable;
    Control pressedControl, hoveredControl, playerArrow, routeArrow;
    boolean cornerButtons;
    // Shared by the marker and control painters. Empty when the dock button is not over the terrain.
    final Rectangle dockButton = new Rectangle();
    Rectangle routeFlag;
    Control centerButton;
    boolean centerPressed;
    private final MapSidebar.RuneButton centerStamp = new MapSidebar.RuneButton("Center Map", "CENTRE");
    Runnable centerAction = this::centerOnPlayer;
    Point pressed, lastDrag;
    // A native context click can report its popup trigger on either press or release.
    // Decide the gesture only after a possible pan has ended.
    boolean rightPressed;
    int pressedButton;
    // A return to an entrance is a visual cue only. Selection also paints a name and links.
    private WorldPoint highlightedEntrance;

    boolean highlightsEntrance(MapData.Icon icon) {
        return highlightedEntrance != null && icon.map == map && highlightedEntrance.getPlane() == plane
            && highlightedEntrance.equals(icon.drawn);
    }

    boolean canAscend() {
        return maps != null && maps.byId(SURFACE) != null
            && (noticeVisible() || map != null && map.id > SURFACE);
    }

    boolean dragging;
    /** Animating or dragged: tiles scaled the fast way. */
    boolean moving;
    final List<Overlay> overlays = new ArrayList<>();
    final ScaledTiles scaled = new ScaledTiles();
    /** Which of our icons the game's own icon stands for (drawn by IconLayer), so no badge is drawn; once a frame. */
    Function<MapView, Predicate<Poi>> badgeCover;
    /** The game's sprite drawn for a place (IconLayer's), else null. */
    Function<Poi, BufferedImage> gameSprite = poi -> null;
    /** The window over the game, when this is its map. */
    BigWindow windowControls;
    final TextSprites text = new TextSprites();
    /** Shortest Path is optional. Both actions belong to the current map session. */
    Consumer<WorldPoint> router;
    Runnable routeClear;
    final List<HitLayer> hitLayers = new ArrayList<>();

    public int width() {
        return getWidth();
    }

    public int height() {
        return getHeight();
    }

    public boolean shows(WorldPoint point) {
        // One's house: on the surface map, at its edge.
        return point != null && maps != null && map != null && (HousePlan.contains(point.getX(), point.getY())
            ? map.id == SURFACE || map.id == FULL : map.id == FULL
            ? maps.find(point.getX(), point.getY()) != null || WorldMapMoves.drawn(point) != null
            : toDrawn(map.id, point) != null || maps.drawsGame(map, point));
    }

    WorldPoint gamePoint(WorldPoint drawn) {
        if (map == null) {
            return drawn;
        }
        if (HousePlan.contains(drawn.getX() - DRAWN_X + X, drawn.getY() - DRAWN_Y + Y)) {
            return drawn.dx(X - DRAWN_X).dy(Y - DRAWN_Y);
        }
        var game = map.id == FULL ? fromDrawnAnywhere(drawn) : WorldMapMoves.toWorld(map.id, drawn);
        // Ground the map draws on another floor than it is walked on (the region table's floor lines): that floor.
        return maps == null ? game : maps.gameFloor(map, game, drawn.getPlane(), ground);
    }

    /** Whether a game point is ground one stands on (the route data's), to tell which floor a click on the map means. */
    volatile Predicate<WorldPoint> ground;

    public WorldPoint shown(WorldPoint game) {
        return shownOn(map, game);
    }

    static WorldPoint shownOn(BaseMap on, WorldPoint game) {
        if (game == null || on == null) {
            return game;
        }
        if (HousePlan.contains(game.getX(), game.getY())) {
            return game.dx(DRAWN_X - X).dy(DRAWN_Y - Y);
        }
        var moved = on.id == FULL ? WorldMapMoves.drawn(game) : null;
        var drawn = moved != null ? moved.point : on.id == FULL ? game : Objects.requireNonNullElse(toDrawn(on.id, game), game);
        // Ground the map draws on another floor than it is walked on (the region table's floor lines).
        int floor = on.maps == null ? -1 : on.maps.drawnFloor(on, game);
        return floor < 0 || floor == drawn.getPlane() ? drawn : new WorldPoint(drawn.getX(), drawn.getY(), floor);
    }

    /** The map showing a game point (one drawing it elsewhere first), or null. */
    BaseMap mapOf(WorldPoint game) {
        return maps == null || game == null ? null : maps.find(game);
    }

    MapView(TileCache tiles, OuterFrameConfig config) {
        this.tiles = tiles;
        this.config = config;
        setLinesOff(config.linesOff());
        setIconsOff(config.iconsOff());
        following = true;
        filter = new Filter();
        setOpaque(true);
        // Never takes focus, so typing goes to the game.
        setFocusable(false);
        setPreferredSize(new Dimension(225, 300));
        setMinimumSize(new Dimension(120, 120));
        var mouse = new MouseAdapter() {
            public void mousePressed(MouseEvent e) {
                pressedButton = e.getButton();
                rightPressed = pressedButton == MouseEvent.BUTTON3
                    || (pressedButton == MouseEvent.BUTTON1 && e.isPopupTrigger());
                pressedControl = control(e.getPoint());
                centerPressed = centerButton != null && pressedControl == centerButton;
                if (centerPressed) repaint();
                pressed = lastDrag = e.getPoint();
                dragging = false;
                if (rightPressed) e.consume();
            }

            public void mouseDragged(MouseEvent e) {
                if (pressed == null || noticeVisible() || waitingForLocation && following) {
                    return;
                }
                if (!dragging && pressed.distance(e.getPoint()) > 3) {
                    dragging = true;
                    setCursor(getPredefinedCursor(MOVE_CURSOR));
                }
                if (dragging) {
                    panBy(e.getX() - lastDrag.x, e.getY() - lastDrag.y);
                    lastDrag = e.getPoint();
                }
            }

            public void mouseReleased(MouseEvent e) {
                boolean right = rightPressed || (e.getButton() == MouseEvent.BUTTON1 && e.isPopupTrigger());
                if (right) e.consume();
                if (pressedButton == e.getButton() && clicked(e)) {
                    boolean left = e.getButton() == MouseEvent.BUTTON1;
                    if (noticeVisible()) {
                        if (right && canAscend()) viewEntrance();
                    } else if (waitingForLocation && following) {
                        // No stale target during instance rebuilds.
                    } else if (centerPressed) {
                        // This is a button, never a route target or dungeon exit.
                        if (left && !right && centerButton != null && centerButton.shape.contains(e.getPoint())) {
                            centerButton.action.run();
                            centerButton = null;
                        }
                    } else if (right) {
                        if (canAscend()) ascend();
                    } else if (left && e.isShiftDown()) {
                        // Wheel clicks and drags never change a route.
                        toggleRoute(e.getPoint(), pressedControl);
                    } else if (left && e.getClickCount() <= 1) {
                        if (pressedControl != null) {
                            if (pressedControl.shape.contains(e.getPoint())) pressedControl.action.run();
                        } else {
                            Poi hit = iconAt(e.getPoint());
                            var inside = mapBelow(hit);
                            if (inside != null) goIn(inside);
                            else select(hit);
                        }
                    }
                }
                rightPressed = false;
                pressedButton = MouseEvent.NOBUTTON;
                if (centerPressed) repaint();
                centerPressed = false;
                pressedControl = null;
                pressed = null;
                if (dragging) finishPan();
                dragging = false;
                updateHover(e.getPoint());
            }

            private boolean clicked(MouseEvent e) {
                return !dragging && pressed != null && pressed.distance(e.getPoint()) <= 3
                    && contains(e.getPoint());
            }

            public void mouseMoved(MouseEvent e) {
                updateHover(e.getPoint());
            }

            public void mouseExited(MouseEvent e) {
                if (hovered != null || hoveredControl != null) {
                    hovered = null;
                    hoveredControl = null;
                    // Else a control's tooltip would show anywhere over the map afterwards.
                    setToolTipText(null);
                    repaint();
                }
            }

            public void mouseWheelMoved(MouseWheelEvent e) {
                zoomAt(-e.getPreciseWheelRotation() * 0.5, e.getPoint());
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) {
                // Its window closed: the copies go, the tile cache keeps a few, and the next opening reads from disk.
                scaled.clear();
                if (tiles != null) tiles.closed(this);
                drawnTiles = 0;
            }
        });
        addComponentListener(new ComponentAdapter() {
            public void componentResized(ComponentEvent e) {
                double z = clampZoom(targetZoom);
                if (z != targetZoom) {
                    zoom = targetZoom = z;
                }
                clampCenter();
                if (!animator.isRunning()) {
                    targetHere();
                }
                repaint();
            }
        });
    }

    void addOverlay(Overlay overlay) {
        overlays.add(overlay);
        repaint();
    }

    boolean linesShown(PoiType type) {
        return !linesOff.contains(type);
    }

    void setLinesShown(PoiType type, boolean shown) {
        var now = EnumSet.copyOf(linesOff);
        if (shown) {
            now.remove(type);
        } else {
            now.add(type);
        }
        linesOff = now;
        repaint();
        linesChoice.accept(now.stream().map(Enum::name).collect(Collectors.joining(",")));
    }

    /** Setting format: "FAIRY_RING,SPIRIT_TREE". */
    void setLinesOff(String value) {
        var off = EnumSet.noneOf(PoiType.class);
        for (String name : value == null ? new String[0] : value.split(",")) {
            var type = MapData.value(PoiType.class, name.trim());
            if (type != null) {
                off.add(type);
            }
        }
        linesOff = off;
        repaint();
    }

    void setIconsOff(String value) {
        iconsOff = IconFilters.hidden(value);
        repaint();
    }

    /** Whether the Icons panel shows its kind: of a stack of teleports, any one's. */
    boolean kindShown(Poi poi) {
        return poi.members().stream().anyMatch(member -> !iconsOff.contains(member.toggle()));
    }

    /** Of a stack, the picture of the first whose kind shows; 0 none. */
    int picture(Poi poi) {
        return poi.members().stream().filter(m -> !iconsOff.contains(m.toggle())).mapToInt(m -> m.picture).findFirst().orElse(0);
    }

    /** A place's icon as the map draws it, for the card and lists: the game's for it, else its picture, else its type's. */
    BufferedImage image(Poi poi, int size) {
        var game = gameSprite.apply(poi);
        int picture = picture(poi);
        return PoiIcons.image(poi.type, game != null ? game : PoiIcons.picture(picture), game != null || picture < 0, size);
    }

    void addWidget(Widget widget) {
        widgets.add(widget);
        repaint();
    }

    void setMaps(BaseMaps maps) {
        boolean first = map == null;
        if (this.maps != maps) highlightedEntrance = null;
        this.maps = maps;
        var current = map == null ? null : maps.byId(map.id);
        map = current != null ? current : maps.surface();
        shownCache.clear();
        labelsFor = null;
        if (first && following && player != null) {
            // Opened before any map was had: placed as opening does.
            jumpToPlayer();
            if (windowControls != null && windowControls.maximised) browseOnExpand();
        }
        if (noticeVisible()) stateChanged.run();
        repaint();
    }

    /**
     * Ordered so the most useful icons win when they overlap; {@code hidden} icons are not drawn but still serve routes
     * and search.
     */
    void setPois(List<Poi> pois, Set<Poi> hidden) {
        var ordered = new ArrayList<>(pois);
        ordered.sort(Comparator.comparingInt((Poi p) -> p.type.layer.ordinal()));
        this.pois = ordered;
        this.hidden = hidden;
        shownCache.clear();
        repaint();
    }

    void setLabels(List<MapData.Place> labels) {
        this.labels = labels;
        repaint();
    }

    void setUnlocks(Unlocks unlocks) {
        this.unlocks = unlocks;
        repaint();
    }

    static boolean visible(Poi poi, Filter filter) {
        // An icon also stands for what is at the same place (a teleport landing there).
        return filter.shows(poi) || poi.nearby().stream().anyMatch(filter::shows);
    }

    boolean usable(Poi poi) {
        return usable(poi, config.onlyUsable());
    }

    boolean usable(Poi poi, boolean onlyUsable) {
        var known = unlocks;
        if (!onlyUsable || known == null) {
            return true;
        }
        // A loop, not a stream: asked for every game icon in view each frame.
        for (var member : poi.members()) {
            if (known.usable(member.needs)) {
                return true;
            }
        }
        return false;
    }

    /** Gets the game's sign for what one cannot use: a shortcut, mooring or resource whose needs are certainly unmet. */
    boolean locked(Poi poi) {
        return LOCKABLE.contains(poi.type) && unlocks != null && filter.markLocked && !usable(poi, true);
    }

    static final Set<PoiType> LOCKABLE = EnumSet.of(AGILITY_SHORTCUT, MOORING, SALVAGE, GAME_ICON);

    boolean usable(Needs needs) {
        return !config.onlyUsable() || unlocks == null || unlocks.usable(needs);
    }

    void setFollowing(boolean following) {
        if (context != null && this.following && !following) setToolTipText(null);
        if (this.following == following) {
            return;
        }
        this.following = following;
        if (context != null) stateChanged.run();
        if (following) highlightedEntrance = null;
        if (following && player != null) {
            follow();
        }
    }

    void setPlane(int plane) {
        if (plane != this.plane) highlightedEntrance = null;
        this.plane = max(0, min(3, plane));
        repaint();
    }

    /** A floor the user chose: off the character's floor, following would take the view back at their next step. */
    void choosePlane(int plane) {
        int chosen = max(0, min(3, plane));
        if (following && player != null && shown(player).getPlane() != chosen) {
            setFollowing(false);
        }
        setPlane(chosen);
    }

    void showMap(BaseMap map, WorldPoint focus, double zoomLevel) {
        highlightedEntrance = null;
        boolean changed = map != this.map;
        this.map = map;
        if (focus != null) {
            plane = max(0, min(3, focus.getPlane()));
        }
        jumpOrAnimate(changed, focus != null ? focus.getX() + 0.5 : map.centerX, focus != null ? focus.getY() + 0.5
            : map.centerY, zoomLevel);
    }

    void focus(Poi poi) {
        setFollowing(false);
        lookAt(poi.map != null && !poi.isOn(map) ? poi.map : null, poi.drawn());
        select(poi);
    }

    void focus(WorldPoint point) {
        var target = mapOf(point);
        if (target == null && maps != null && maps.local != null) return;
        setFollowing(false);
        lookAt(target != map ? target : null, point);
    }

    void lookAt(BaseMap other, WorldPoint game) {
        if (other == null) {
            other = map;
        }
        showMap(other, shownOn(other, game), max(targetZoom, 1));
    }

    void select(Poi poi) {
        if (poi == selected && highlightedEntrance == null) return;
        highlightedEntrance = null;
        selected = poi;
        repaint();
    }

    /** Both the terrain and the pan pad use screen-pixel deltas. */
    void panBy(double dx, double dy) {
        if (noticeVisible() || (waitingForLocation && following) || dx == 0 && dy == 0) return;
        animator.stop();
        centerX -= dx / scale();
        centerY += dy / scale();
        if (map != null) clampCenter();
        targetHere();
        boolean interruptedZoom = zoom != targetZoom;
        targetZoom = zoom;
        anchorScreen = null;
        setFollowing(false);
        if (interruptedZoom) stateChanged.run();
        moving = true;
        repaint();
    }

    void finishPan() {
        moving = animator.isRunning();
        repaint();
    }

    void zoomBy(double delta) {
        zoomAt(delta, new Point(getWidth() / 2, getHeight() / 2));
    }

    /** Restore the configured scale without moving the map or interrupting a search or follow. */
    void resetZoom() {
        if (noticeVisible() || waitingForLocation && following) return;
        anchorScreen = null;
        zoom = targetZoom = playerZoom();
        stateChanged.run();
        repaint();
    }

    /** A boat in the scene: its models seen from above and its south-west, south-east and north-west corners (tiles). */
    @RequiredArgsConstructor
    static final class Boat {
        /** Per face, north up in the deck's local units (128 a tile), the lower first: corners, height, colour. */
        final List<double[]> faces;
        /** Its deck's size in tiles. */
        final int tilesX, tilesY;
        final double[] corners;

        /** A face's width seen from above: twice its area over its longest side. */
        static double width(double[] f) {
            double area = abs((f[2] - f[0]) * (f[5] - f[1]) - (f[4] - f[0]) * (f[3] - f[1]));
            double longest = max(hypot(f[2] - f[0], f[3] - f[1]), max(hypot(f[4] - f[2], f[5] - f[3]),
                hypot(f[0] - f[4], f[1] - f[5])));
            return longest == 0 ? 0 : area / longest;
        }

        /**
         * A boat at {@code scale} pixels a tile, north up, as the game's minimap shows one: its faces unsmoothed, the
         * higher over the lower, with a dark edge a pixel wide round them. Ropes and faces seen edge on, thinner than
         * half a pixel, are left out: only the edge round them showed (squiggles).
         */
        static BufferedImage picture(List<double[]> faces, int tilesX, int tilesY, int scale) {
            int w = tilesX * scale, h = tilesY * scale;
            var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            var g = image.createGraphics();
            g.scale(scale / 128.0, scale / 128.0);
            var path = new Path2D.Double();
            for (var f : faces) {
                if (width(f) * scale / 128 >= 0.5) {
                    path.reset();
                    path.moveTo(f[0], f[1]);
                    path.lineTo(f[2], f[3]);
                    path.lineTo(f[4], f[5]);
                    path.closePath();
                    g.setColor(new Color((int) f[7], true));
                    g.fill(path);
                }
            }
            g.dispose();
            // The edge: each clear pixel beside a drawn one.
            int[] px = image.getRGB(0, 0, w, h, null, 0, w), out = px.clone();
            for (int i = 0; i < px.length; i++) {
                int x = i % w, y = i / w;
                if (px[i] >>> 24 == 0 && (x > 0 && px[i - 1] >>> 24 != 0 || x < w - 1 && px[i + 1] >>> 24 != 0
                    || y > 0 && px[i - w] >>> 24 != 0 || y < h - 1 && px[i + w] >>> 24 != 0)) {
                    out[i] = 0xff000001;
                }
            }
            image.setRGB(0, 0, w, h, out, 0, w);
            return image;
        }
    }

    List<Boat> boats = List.of();
    /** Each boat's picture, by the faces it was made of. Swing thread. */
    Map<List<double[]>, BufferedImage> boatPictures = new IdentityHashMap<>();

    void setBoats(List<Boat> boats) {
        boolean same = boats.size() == this.boats.size();
        for (int i = 0; same && i < boats.size(); i++) {
            same = boats.get(i).faces == this.boats.get(i).faces
                && Arrays.equals(boats.get(i).corners, this.boats.get(i).corners);
        }
        if (!same) {
            this.boats = boats;
            repaint();
        }
    }

    void setPlayer(WorldPoint player) {
        setPlayer(player, null);
    }

    void setPlayer(WorldPoint next, MapContext nextContext) {
        boolean changed = !Objects.equals(context, nextContext);
        if (!changed && Objects.equals(player, next)) return;
        // The chart can be ready before the first player position. Start at the
        // configured zoom in either load order, just as after an instance change.
        boolean resume = waitingForLocation || player == null;
        player = next;
        context = nextContext;
        waitingForLocation = next == null;
        if (following && (changed || waitingForLocation || resume)) {
            clearPresentation();
            if (next != null) {
                jumpToPlayer();
                // If the map was opened before the cache or player was ready, finish that request now.
                if (windowControls != null && windowControls.maximised) browseOnExpand();
            }
        } else if (following) {
            if (nextContext == null) follow();
        } else {
            repaint();
        }
        if (changed || waitingForLocation || resume) stateChanged.run();
    }

    void resetLocation() {
        following = true;
        waitingForLocation = true;
        player = null;
        context = null;
        clearPresentation();
        stateChanged.run();
    }

    private void clearPresentation() {
        animator.stop();
        moving = dragging = centerPressed = rightPressed = false;
        anchorScreen = pressed = lastDrag = null;
        pressedButton = MouseEvent.NOBUTTON;
        pressedControl = hoveredControl = playerArrow = routeArrow = centerButton = null;
        routeFlag = null;
        hovered = selected = null;
        highlightedEntrance = null;
        drawn = new ArrayList<>();
        controls = List.of();
        setToolTipText(null);
        setCursor(getPredefinedCursor(DEFAULT_CURSOR));
        toast = null;
        toastTimer.stop();
        repaint();
    }

    /** The dock and ordinary right-click both step out to the known parent, if any. */
    void viewEntrance() {
        if (!noticeVisible() || !canAscend()) return;
        if (!hasEntrance()) {
            browseOnExpand();
            return;
        }
        showLocation(maps.byId(context.anchorMap), context.anchor, true);
    }

    /** Jump to the projected tile without moving the player or changing the route. */
    void showLocation(BaseMap destination, WorldPoint position, boolean highlightIcon) {
        clearPresentation();
        setFollowing(false);
        plane = position.getPlane();
        map = destination;
        jumpOrAnimate(true, position.getX() + .5, position.getY() + .5, getWidth() >= 1050 ? 3 : 2);
        if (highlightIcon) highlightedEntrance = position;
        stateChanged.run();
    }

    /** Expand always offers an ordinary interactive surface map from an illustration.
     * Searching or panning first keeps the user's chosen location instead. */
    void browseOnExpand() {
        if (!noticeVisible() || maps == null || maps.byId(SURFACE) == null) return;
        clearPresentation();
        map = maps.byId(SURFACE);
        WorldPoint at = context.surface;
        plane = 0;
        setFollowing(false);
        if (at != null && map.contains(at.getX(), at.getY())) {
            jumpOrAnimate(true, at.getX() + .5, at.getY() + .5, 2);
        } else {
            jumpOrAnimate(true, (map.minX + map.maxX) / 2., (map.minY + map.maxY) / 2.,
                fit(map, max(1, getWidth()), max(1, getHeight())));
        }
        stateChanged.run();
    }

    /** Where "nearest" counts from: the player, in one's house its portal outside. */
    WorldPoint near() {
        return player != null && HousePlan.contains(player.getX(), player.getY()) ? outside : player;
    }

    /** The default zoom on the player: two to the third pixels a tile, setting 6. */
    static final double PLAYER_ZOOM = 3;

    /** Keep 6 at eight pixels per square and use the full 1–5 range below it. */
    double playerZoom() {
        int step = config.defaultZoom() - 6;
        return clampZoom(PLAYER_ZOOM + (step < 0 ? step : step * (MAX_ZOOM - PLAYER_ZOOM) / 3));
    }

    void centerOnPlayer() {
        // Restore live tracking and the default zoom immediately, including after a map search.
        select(null);
        jumpToPlayer();
    }

    void jumpToPlayer() {
        highlightedEntrance = null;
        if (context != null) {
            following = true;
            clearPresentation();
            stateChanged.run();
            return;
        }
        if (player == null) {
            setFollowing(true);
            return;
        }
        var containing = mapOf(player);

        if (containing != null) {
            map = containing;
        }
        var at = shown(player);
        plane = at.getPlane();
        jumpOrAnimate(true, at.getX() + 0.5, at.getY() + 0.5, playerZoom());
        following = true;
        stateChanged.run();
    }

    void follow() {
        if (noticeVisible()) { repaint(); return; }
        var who = player;
        var containing = mapOf(who);
        if (containing != null && containing != map) {
            var area = areaOf(containing, who);
            showMap(containing, shownOn(containing, who), area != null ? fitZoom(area) : targetZoom);
            return;
        }
        var at = shown(who);
        plane = at.getPlane();
        animateTo(at.getX() + 0.5, at.getY() + 0.5, targetZoom);
    }

    double scale() {
        return pow(2, zoom);
    }

    public double margin() {
        return 0;
    }

    /** The map is always north-up. */
    Point2D asTurned(double x, double y) {
        return new Point2D.Double(x, y);
    }

    /**
     * Turns {@code g} back round a spot of the turned map, so what is drawn there next stays upright: the transform to
     * put back, null when {@code g} is not turned. Set exactly upright: turned back by a rotation a trace of the turn
     * stayed (1e-16), so text and icons were drawn as turned pictures, their pixels jumping as the camera turned. On whole
     * pixels at the screen's own scale too: a scale of 0.9999999999999999 and half pixels had every icon resampled each
     * frame (the fast way while turning), rows of its pixels dropped or doubled, so icons jumped and looked lighter.
     */
    static AffineTransform upright(Graphics2D g, double x, double y) {
        var before = g.getTransform();
        if (before.getShearX() == 0 && before.getShearY() == 0 && before.getScaleX() > 0 && before.getScaleY() > 0) {
            return null;
        }
        double sx = rint(hypot(before.getScaleX(), before.getShearY()) * 1000) / 1000;
        double sy = rint(hypot(before.getShearX(), before.getScaleY()) * 1000) / 1000;
        var at = before.transform(new Point2D.Double(x, y), null);
        g.setTransform(new AffineTransform(sx, 0, 0, sy, rint(at.getX() - sx * x), rint(at.getY() - sy * y)));
        return before;
    }

    /** Draws upright round a spot of the turned map ({@link #upright(Graphics2D, double, double)}), then turns back. */
    static void upright(Graphics2D g, double x, double y, Runnable draw) {
        var back = upright(g, x, y);
        draw.run();
        if (back != null) {
            g.setTransform(back);
        }
    }

    public double screenX(double worldX) {
        return getWidth() / 2.0 + (worldX - centerX) * scale();
    }

    public double screenY(double worldY) {
        return getHeight() / 2.0 - (worldY - centerY) * scale();
    }

    Point2D toWorld(Point p) {
        double scale = scale();
        return new Point2D.Double(centerX + (p.x - getWidth() / 2.0) / scale, centerY - (p.y - getHeight() / 2.0) / scale);
    }

    void jumpOrAnimate(boolean jump, double x, double y, double z) {
        if (jump) {
            animator.stop();
            moving = false;
            anchorScreen = null;
            centerX = x;
            centerY = y;
            zoom = targetZoom = clampZoom(z);
            clampCenter();
            targetHere();
            repaint();
        } else {
            animateTo(x, y, z);
        }
    }

    void animateTo(double x, double y, double z) {
        anchorScreen = null;
        targetZoom = clampZoom(z);
        double scale = pow(2, targetZoom);
        boolean sized = map != null && getWidth() > 0 && getHeight() > 0;
        targetX = sized ? clampAxis(x, map.minX, map.maxX) : x;
        targetY = sized ? clampAxis(y, map.minY, map.maxY) : y;
        double pixels = hypot(targetX - centerX, targetY - centerY) * scale;
        if (!isShowing() || getWidth() > 0 && pixels > 3 * max(getWidth(), getHeight())) {
            // Closed (following the player), or far away: flying would load every tile on the way; jump.
            jumpOrAnimate(true, x, y, targetZoom);
            return;
        }
        moving = true;
        animator.start();
    }

    void zoomAt(double delta, Point at) {
        if (noticeVisible() || waitingForLocation && following) return;
        double next = clampZoom(targetZoom + delta);
        if (next == targetZoom) {
            return;
        }
        anchorScreen = at;
        anchorWorld = toWorld(at);
        targetZoom = next;
        moving = true;
        animator.start();
        stateChanged.run();
    }

    double clampZoom(double z) {
        if (!Double.isFinite(z)) {
            // A NaN zoom (broken map bounds) would blank the view for good.
            return Double.isFinite(targetZoom) ? targetZoom : 1;
        }
        return max(minZoom(), min(MAX_ZOOM, z));
    }

    /** The whole map just fits the view, so it never shrinks to a small picture in a black field. */
    double minZoom() {
        return map == null || getWidth() <= 0 || getHeight() <= 0 ? MIN_ZOOM
            : max(tiles != null && tiles.hasPictures(map) ? MIN_ZOOM : 0, min(1, fit(map, getWidth(), getHeight())));
    }

    /** Log2 of the scale at which a map's bounds just fit {@code width} by {@code height}. */
    static double fit(BaseMap map, double width, double height) {
        return log(min(width / max(1, map.maxX - map.minX), height / max(1, map.maxY - map.minY))) / log(2);
    }

    /** Once the view has a size, its centre stays on the map. */
    void clampCenter() {
        if (map == null || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        centerX = clampAxis(centerX, map.minX, map.maxX);
        centerY = clampAxis(centerY, map.minY, map.maxY);
    }

    /** The view stays where it is now. */
    void targetHere() {
        targetX = centerX;
        targetY = centerY;
    }

    /** The map's edge may come as far as the middle of the view: room to look past it, also on a small dungeon map. */
    static double clampAxis(double center, double min, double max) {
        return max(min, min(max, center));
    }

    /**
     * The share of the way left a step covers, {@code steps} animator periods after the last: a late step (after a slow
     * frame) catches up rather than slowing the animation down. A first step, or one after a long stall, counts as one.
     * One period covers 0.28 of the way.
     */
    static double ease(double steps) {
        return 1 - pow(1 - 0.28, steps > 0 && steps <= 4 ? steps : 1);
    }

    void step() {
        long now = nanoTime();
        double ease = ease((now - lastStep) / (STEP_MS * 1e6));
        lastStep = now;
        double dz = targetZoom - zoom;
        boolean done = !(abs(dz) > 0.002);
        zoom = done ? targetZoom : zoom + dz * ease;
        if (anchorScreen != null) {
            double scale = scale();
            centerX = targetX = anchorWorld.getX() - (anchorScreen.x - getWidth() / 2.0) / scale;
            centerY = targetY = anchorWorld.getY() + (anchorScreen.y - getHeight() / 2.0) / scale;
            if (done) {
                anchorScreen = null;
            }
        } else {
            double dx = targetX - centerX, dy = targetY - centerY;
            if (hypot(dx, dy) * scale() > 0.3) {
                centerX += dx * ease;
                centerY += dy * ease;
                done = false;
            } else {
                centerX = targetX;
                centerY = targetY;
            }
        }
        clampCenter();
        if (anchorScreen != null || done) {
            targetHere();
        }
        if (done) {
            animator.stop();
            moving = false;
        }
        stepping = true;
        repaint();
        stepping = false;
    }

    /**
     * While the view animates, its next step (within 15 ms) paints it whole: other repaints, a tile arriving, only added
     * frames, two or three a step zooming out.
     */
    public void repaint(long tm, int x, int y, int width, int height) {
        if (stepping || animator == null || !animator.isRunning()) {
            super.repaint(tm, x, y, width, height);
        }
    }

    void stop() {
        router = null;
        routeClear = null;
        highlightedEntrance = null;
        animator.stop();
        toastTimer.stop();
        scaled.clear();
        shownCache.clear();
    }

    protected void paintComponent(Graphics graphics) {
        var g = (Graphics2D) graphics.create();
        // Drawn from a centre on whole screen pixels, so all of the map moves by the same whole pixels: the tiles are
        // placed rounded down and the icons rounded to the nearest, and from a centre between pixels the icons came a
        // frame after the tiles while the map followed a walking player.
        double realX = centerX, realY = centerY, scale = scale();
        centerX = rint(centerX * scale) / scale;
        centerY = rint(centerY * scale) / scale;
        try {
            g.setColor(BACKGROUND);
            g.fillRect(0, 0, getWidth(), getHeight());
            if (noticeVisible()) {
                MapNotice.paint(g, getWidth(), getHeight(), context);
                return;
            }
            if (map == null || waitingForLocation && following) {
                paintNoMap(g);
                return;
            }
            filter = new Filter();
            var screen = g;
            g = (Graphics2D) g.create();
            paintTiles(g);
            g.setRenderingHint(KEY_ANTIALIASING, VALUE_ANTIALIAS_ON);
            g.setRenderingHint(KEY_STROKE_CONTROL, VALUE_STROKE_PURE);
            g.setRenderingHint(KEY_TEXT_ANTIALIASING, VALUE_TEXT_ANTIALIAS_OFF);
            if (config.showLabels()) {
                paintPlaceNames(g);
            }
            paintLinks(g);
            paintIcons(g);
            routeArrow = null;
            routeFlag = null;
            for (Overlay overlay : new ArrayList<>(overlays)) {
                var layer = (Graphics2D) g.create();
                try {
                    overlay.paint(layer, this);
                } finally {
                    layer.dispose();
                }
            }
            paintSpecial(g);
            paintBoats(g);
            paintPlayer(g);
            if (hovered != null && hovered != selected) {
                paintLabel(g, hovered);
            }
            if (showsLandmarks() && selected != null && selected.isOn(map)) {
                paintLabel(g, selected);
            }
            g.dispose();
            g = screen;
            paintControls(g);
        } finally {
            g.dispose();
            centerX = realX;
            centerY = realY;
        }
    }

    /** {x0, x1, y0, y1}: the tiles of a level in a view centred on a world point, {@code scale} pixels a game tile. */
    int[] tilesInView(int level, double x, double y, double scale) {
        double w = (getWidth() / 2.0 + margin()) / scale, h = (getHeight() / 2.0 + margin()) / scale;
        // Another map's tiles draw beyond the bounds: cut at the edges of the tiles of zoom 1, not at those of the level
        // drawn, or each zoom would end it at another line (Dorgesh-Kaan South Dungeon's agility course).
        int edge = map.tiles != map.id ? (int) worldPerTile(1) : 1;
        return new int[]{max(tileIndex(x - w, level), tileIndex(snap(map.minX, edge), level)),
            min(tileIndex(x + w, level), tileIndex(snap(map.maxX + edge - 1, edge) - 1, level)),
            max(tileIndex(y - h, level), tileIndex(snap(map.minY, edge), level)),
            min(tileIndex(y + h, level), tileIndex(snap(map.maxY + edge - 1, edge) - 1, level))};
    }

    static int snap(int v, int edge) {
        return floorDiv(v, edge) * edge;
    }

    /** A range's tiles, the farthest from its middle first: queued in this order, the middle loads first. */
    static List<int[]> middleLast(int[] range) {
        var order = new ArrayList<int[]>();
        for (int ty = range[2]; ty <= range[3]; ty++) {
            for (int tx = range[0]; tx <= range[1]; tx++) {
                order.add(new int[]{tx, ty});
            }
        }
        double midX = (range[0] + range[1]) / 2.0, midY = (range[2] + range[3]) / 2.0;
        order.sort(Comparator.comparingDouble((int[] t) -> -hypot(t[0] - midX, t[1] - midY)));
        return order;
    }

    /** An upper floor shows the ground floor under it: two tiles a spot. */
    int count(int[] range) {
        return max(0, range[1] - range[0] + 1) * max(0, range[3] - range[2] + 1) * (plane > 0 ? 2 : 1);
    }

    void paintTiles(Graphics2D g) {
        if (tiles.version == null) {
            whole = false;
            notice(g, "Loading map…", getHeight() / 2);
            return;
        }
        if (tiles.hasPictures(map)) {
            if (tiles.paintPictures(g, this)) return;
        }
        int level = tileLevel(zoom);
        double scale = scale();
        var range = tilesInView(level, centerX, centerY, scale);
        // Past the memory cap (a 4K window's upper floor), a coarser level: a quarter of the tiles.
        while (level > TileCache.MIN_ZOOM && !tiles.fits(this, count(range))) {
            range = tilesInView(--level, centerX, centerY, scale);
        }
        // Zooming out, the tiles the zoom ends on load first and stand in for the levels on the way, which are drawn only
        // from memory: loading those too (hundreds of tiles, each shown a few frames) made zooming out stutter, and it
        // flashed black where nothing stood in yet.
        int[] end = null;
        endLevel = level;
        if (targetZoom < zoom && animator.isRunning()) {
            double endScale = pow(2, targetZoom);
            double x = anchorScreen == null ? targetX : anchorWorld.getX() - (anchorScreen.x - getWidth() / 2.0) / endScale;
            double y = anchorScreen == null ? targetY : anchorWorld.getY() + (anchorScreen.y - getHeight() / 2.0) / endScale;
            x = clampAxis(x, map.minX, map.maxX);
            y = clampAxis(y, map.minY, map.maxY);
            endLevel = min(level, tileLevel(targetZoom));
            end = tilesInView(endLevel, x, y, endScale);
            while (endLevel > TileCache.MIN_ZOOM && !tiles.fits(this, count(end))) {
                end = tilesInView(--endLevel, x, y, endScale);
            }
        }
        // Not under an upper floor: the ground floor below it has no stand-ins.
        passing = endLevel < level && plane == 0;
        double span = worldPerTile(level);
        int visible = count(range);
        tiles.beginFrame(this, end == null ? visible : max(visible, count(end)));
        drawnTiles = 0;
        whole = end == null && zoom == targetZoom && !moving;
        scaled.beginFrame(need(visible));
        boolean settled = zoom == targetZoom;
        // Past the most detailed tiles, crisp squares: smoothing blurred them and cost a copy of each.
        boolean smooth = scale * span <= TILE_SIZE * 1.01;
        // Smooth scaling is costly on large windows and invisible while moving.
        g.setRenderingHint(KEY_INTERPOLATION, moving || !smooth
            ? VALUE_INTERPOLATION_NEAREST_NEIGHBOR : VALUE_INTERPOLATION_BILINEAR);
        var order = middleLast(range);
        for (int i = 0; i < order.size(); i++) {
            var t = order.get(i);
            int tx = t[0], ty = t[1], left = (int) floor(screenX(tx * span));
            int right = (int) floor(screenX((tx + 1) * span)), top = (int) floor(screenY((ty + 1) * span));
            int bottom = (int) floor(screenY(ty * span));
            if (plane > 0) {
                paintGroundBelow(g, level, tx, ty, left, top, right, bottom, settled, smooth);
            }
            var key = new Key(map.tiles, level, plane, tx, ty);
            BufferedImage image = passing ? tiles.peek(key) : tiles.get(key);
            // A tile with no local terrain (the sea, void around a map) never comes: else a turned map drew its picture
            // again every frame.
            whole &= image != null || tiles.isMissing(key);
            if (image != null) {
                drawnTiles++;
                scaled.draw(g, key, image, 0, 0, TILE_SIZE, left, top, right - left, bottom - top, settled, smooth);
            } else if (paintFallback(g, key, left, top, right, bottom, settled, smooth)) {
                drawnTiles++;
            }
        }
        if (end != null) {
            for (var t : middleLast(end)) {
                var key = new Key(map.tiles, endLevel, plane, t[0], t[1]);
                // Where nothing stands in yet, it is asked for last below: loaded first.
                if (!standIns.contains(key)) {
                    tiles.get(key);
                }
            }
        }
        // Reuse existing lower-detail pages during zooming. Requesting extra
        // unseen areas just to create fallback tiles slows local cache reads.
        standIns.clear();
        tiles.endFrame();
        // Scaled copies are made a few a frame, so the end of a zoom has no hitch: paint again until all are there.
        if (scaled.endFrame()) {
            whole = false;
            repaint();
        }
    }

    /**
     * Under an upper floor the ground floor, dimmed, as the game's own map draws upper floors: our tiles of a floor hold
     * only what is on it.
     */
    void paintGroundBelow(Graphics2D g, int level, int tx, int ty, int left, int top, int right, int bottom,
        boolean settled, boolean smooth) {
        var ground = new Key(map.tiles, level, 0, tx, ty);
        BufferedImage below = tiles.get(ground);
        if (below != null) {
            scaled.draw(g, ground, below, 0, 0, TILE_SIZE, left, top, right - left, bottom - top, settled, smooth);
            g.setColor(BELOW_SHADE);
            g.fillRect(left, top, right - left, bottom - top);
        }
    }

    static final Color BELOW_SHADE = new Color(0, 0, 0, 150);


    static final int UNDERGROUND_Y = 4800;

    /** True when a coarser or finer tile stood in. */
    boolean paintFallback(Graphics2D g, Key key, int left, int top, int right, int bottom, boolean settled, boolean smooth) {
        int level = key.zoom, tx = key.x, ty = key.y;
        boolean drawn = false;
        int standInLevel = passing ? max(TileCache.MIN_ZOOM, min(endLevel, level - 2)) : level - 2;
        int span = 1 << (level - standInLevel);
        var standIn = new Key(map.tiles, standInLevel, plane, floorDiv(tx, span), floorDiv(ty, span));
        if (standInLevel >= TileCache.MIN_ZOOM) {
            standIns.add(standIn);
        }
        for (int coarser = level - 1; coarser >= TileCache.MIN_ZOOM; coarser--) {
            int factor = 1 << (level - coarser), px = floorDiv(tx, factor), py = floorDiv(ty, factor);
            BufferedImage parent = tiles.peek(new Key(map.tiles, coarser, plane, px, py));
            if (parent != null) {
                int part = TILE_SIZE / factor, sx = (tx - px * factor) * part;
                int sy = (factor - 1 - (ty - py * factor)) * part;
                // Through the scaled copies as a tile of its own: scaling the piece smoothly every frame took 12 ms a
                // frame while the tiles were still rendering.
                scaled.draw(g, key, parent, sx, sy, part, left, top, right - left, bottom - top, settled, smooth);
                drawn = true;
                if (coarser >= standInLevel) {
                    standIns.remove(standIn);
                }
                break;
            }
        }
        // Zooming out, the finer tiles of the level before are usually still loaded: drawn over, so nothing flashes.
        if (level < TileCache.MAX_ZOOM) {
            int midX = (left + right) / 2, midY = (top + bottom) / 2;
            for (int dy = 0; dy < 2; dy++) {
                for (int dx = 0; dx < 2; dx++) {
                    BufferedImage child = tiles.peek(new Key(map.tiles, level + 1, plane, tx * 2 + dx, ty * 2 + dy));
                    if (child != null) {
                        int x0 = dx == 0 ? left : midX, x1 = dx == 0 ? midX : right;
                        // Tile rows grow northwards, screen rows southwards.
                        int y0 = dy == 0 ? midY : top, y1 = dy == 0 ? bottom : midY;
                        g.drawImage(child, x0, y0, x1 - x0, y1 - y0, null);
                        drawn = true;
                    }
                }
            }
        }
        return drawn;
    }

    final LinkedHashSet<Key> standIns = new LinkedHashSet<>();
    int drawnTiles;
    /** The last tiles drawn are all there as they will stay: no stand-in, no copy still to smooth, not moving. */
    boolean whole;
    /** Zooming out, the level the zoom ends on: its tiles stand in for those of the levels passed. */
    int endLevel;
    /** Zooming out through this frame's level: its tiles are drawn only from memory. */
    boolean passing;

    static final Layer[] LAYERS = Layer.values();

    /** This frame's filter, made as the frame starts; before the first frame, the view's first. */
    Filter filter;

    /** Which layers show at the zoom and the icon settings, read once per frame rather than per icon. */
    class Filter {
        final boolean[] layers = new boolean[LAYERS.length];
        final boolean shortcuts, onlyUsable = config.onlyUsable(), markLocked = config.markLocked();
        final boolean questStatus = config.questStatus(), hideCompleted = config.hideCompletedQuests();

        Filter() {
            // Hidden below a zoom level each, so the zoomed-out map stays readable.
            for (Layer layer : LAYERS) {
                layers[layer.ordinal()] = targetZoom >= layer.minZoom;
            }
            shortcuts = targetZoom >= 2;
        }

        /** Shown and usable. */
        boolean shows(Poi poi) {
            return (poi.type == AGILITY_SHORTCUT && poi.type.layer == Layer.SKILLING ? shortcuts
                : layers[poi.type.layer.ordinal()]) && kindShown(poi) && usable(poi, onlyUsable);
        }
    }

    boolean inGroup(Poi poi) {
        return selected != null && selected.type == TELEPORT && poi != selected && selected.group != null
            && poi.hasGroup(selected.group);
    }

    /** Lines from the selected icon to where it leads: one path per style, stroked together (fairy rings have 50+). */
    void paintLinks(Graphics2D g) {
        if (selected == null || !selected.isOn(map) || !linesShown(selected.type)) {
            return;
        }
        var from = shown(selected.drawn());
        var icon = fromLayers(layer -> layer.iconCenter(selected, this));
        double sx = icon != null ? icon.getX() : screenX(from.getX() + 0.5);
        double sy = icon != null ? icon.getY() : screenY(from.getY() + 0.5);
        Color color = selected.type.color;
        var links = selected.links();
        float width = links.size() > 12 ? 1.6f : 2.4f;
        Path2D usableLines = new Path2D.Double(), lockedLines = new Path2D.Double();
        var ends = new ArrayList<double[]>();
        for (var link : links) {
            boolean usable = unlocks == null || unlocks.usable(link.needs);
            if (!onThisMap(link.map) || !usable && filter.onlyUsable) {
                continue;
            }
            var to = shown(link.point);
            double dx = screenX(to.getX() + 0.5), dy = screenY(to.getY() + 0.5);
            if (hypot(dx - sx, dy - sy) < 2) {
                continue;
            }
            double mx = (sx + dx) / 2 - (dy - sy) * 0.18, my = (sy + dy) / 2 + (dx - sx) * 0.18;
            if (max(sx, max(dx, mx)) < -8 || min(sx, min(dx, mx)) > getWidth() + 8
                || max(sy, max(dy, my)) < -8 || min(sy, min(dy, my)) > getHeight() + 8) {
                continue;
            }
            var into = usable ? usableLines : lockedLines;
            into.moveTo(sx, sy);
            into.quadTo(mx, my, dx, dy);
            if (dx > -8 && dy > -8 && dx < getWidth() + 8 && dy < getHeight() + 8) {
                ends.add(new double[]{dx, dy, usable ? 1 : 0});
            }
        }
        // Each stroke costs about 80 ns a pixel of line (fairy rings: 2.4-6.4 ms): no shadow while dragged or zoomed by
        // hand. Following the player keeps it, or it would blink each tick.
        boolean shadow = !dragging && anchorScreen == null;
        // Dashed: a random destination, or a locked one (grey).
        stroke(g, lockedLines, LOCKED_LINK, width, LINK_DASH, shadow);
        stroke(g, usableLines, color, width, selected.type.isRandomDestination() ? LINK_DASH : null, shadow);
        for (var end : ends) {
            PoiIcons.paintDot(g, end[0], end[1], (end[2] > 0 ? color : LOCKED_LINK).darker());
        }
    }

    /** The first hit layer's answer, or null. */
    <T> T fromLayers(Function<HitLayer, T> ask) {
        for (var layer : hitLayers) {
            T at = ask.apply(layer);
            if (at != null) {
                return at;
            }
        }
        return null;
    }

    static final Color LOCKED_LINK = new Color(150, 150, 150);
    static final float[] LINK_DASH = {6f, 5f};
    static final Color LINK_SHADOW = new Color(0, 0, 0, 120);

    static void stroke(Graphics2D g, Path2D lines, Color color, float width, float[] dash, boolean shadow) {
        if (lines.getCurrentPoint() == null) {
            return;
        }
        // Wide antialiased curves are costly: one dark stroke under the colored one, butt caps.
        if (shadow) {
            g.setStroke(linkStroke(width + 2.2f, dash));
            g.setColor(LINK_SHADOW);
            g.draw(lines);
        }
        g.setStroke(linkStroke(width, dash));
        g.setColor(LINK_COLORS.computeIfAbsent(color, c -> new Color(c.getRed(), c.getGreen(), c.getBlue(), 220)));
        g.draw(lines);
    }

    static final Map<String, BasicStroke> LINK_STROKES = new ConcurrentHashMap<>();
    static final Map<Color, Color> LINK_COLORS = new ConcurrentHashMap<>();

    static BasicStroke linkStroke(float width, float[] dash) {
        return LINK_STROKES.computeIfAbsent(width + (dash == null ? "" : Arrays.toString(dash)),
            key -> new BasicStroke(width, CAP_BUTT, JOIN_ROUND, 10f, dash, 0f));
    }

    boolean onThisMap(BaseMap other) {
        return other != null && (map.id == FULL || other == map);
    }

    /** The overview keeps the player, navigation and area names readable at sub-pixel scales. */
    boolean showsLandmarks() {
        return zoom >= 0;
    }

    void paintIcons(Graphics2D g) {
        if (!showsLandmarks()) {
            drawn = List.of();
            special = List.of();
            hovered = null;
            return;
        }
        double size = iconSize(zoom);
        // Pixel art, as large as the game's icons are drawn.
        double pixel = drawnSize(zoom, config.iconSize());
        // Zoomed out, icons need more room. Which make way is decided on a world-fixed grid, in half-zoom steps of the
        // target zoom, so dragging or zoom animation never makes icons blink.
        double step = floor(targetZoom * 2) / 2;
        double cellWorld = iconSize(step) * (step < -1 ? 1.5 : step < 1 ? 1.15 : 0.9) / pow(2, step);
        occupied.clear();
        Predicate<Poi> covered = badgeCover != null ? badgeCover.apply(this) : poi -> false;
        var frame = new ArrayList<Drawn>();
        var last = new ArrayList<Poi>();
        Composite normal = g.getComposite();
        int w = getWidth(), h = getHeight();
        double scale = scale();
        // Farther out of view an icon shares no cell with one in it: skipped before anything else.
        double reach = size + cellWorld * scale;
        var shown = candidates();
        // A hovered place of the map's list that the filter hides is added here, not in the candidates: a hover would
        // make those anew over every place. A game icon's own place (not in the list) is not: the game's sprite is
        // drawn and ringed in the icon layer, and a badge as well drew a second ring beside it.
        if (hovered != null && !hidden.contains(hovered) && hovered.isOn(map) && shownCached(hovered) != null
            && !shown.contains(hovered) && pois.contains(hovered)) {
            shown = new ArrayList<>(shown);
            shown.add(hovered);
        }
        for (var poi : shown) {
            var at = shownCached(poi);
            double x = w / 2.0 + (at.getX() + 0.5 - centerX) * scale, y = h / 2.0 - (at.getY() + 0.5 - centerY) * scale;
            if (x < -reach || y < -reach || x > w + reach || y > h + reach) {
                continue;
            }
            boolean special = poi == selected || poi == hovered || inGroup(poi) || poi == grave;
            // Every icon claims its cell, even hovered or just out of view, so no neighbour pops up in its place.
            boolean free = occupied.add(cellKey(at.getX() + 0.5, at.getY() + 0.5, cellWorld));
            // Where the game's icon is drawn, that acts as this one: no second icon on top, also when selected.
            if (x < -size || y < -size || x > w + size || y > h + size || covered.test(poi)) {
                continue;
            }
            if (special) {
                // The grave under the other emphasised icons.
                last.add(poi == grave ? 0 : last.size(), poi);
            } else if (free) {
                g.setComposite(at.getPlane() == plane ? normal : FADED);
                PoiIcons.paintCached(g, poi.type, picture(poi), x, y, pixel, 0, locked(poi));
                frame.add(new Drawn(poi, x, y, pixel / 2 + 2));
            }
        }
        g.setComposite(normal);
        special = last;
        drawn = frame;
    }

    /** The places a frame may draw (not hidden, on this map and floor, shown by the filter, or selected or of the
     * selected's group), once per change of those rather than for every place every frame. */
    List<Poi> candidates = List.of();
    List<Object> candidatesFor;

    List<Poi> candidates() {
        var on = mapOf(graveAt);
        if (grave == null || grave.map != on) {
            grave = on == null ? null : new Poi(GRAVE, "Your grave", graveAt, on, null, Needs.NONE, "Grave", null, null);
        }
        var key = Arrays.asList(pois, hidden, unlocks, iconsOff, map, plane, targetZoom, filter.onlyUsable, selected, grave);
        if (!key.equals(candidatesFor)) {
            candidatesFor = key;
            candidates = new ArrayList<>();
            for (var poi : pois) {
                var at = hidden.contains(poi) && poi != selected || !poi.isOn(map) ? null : shownCached(poi);
                if (at != null && (poi == selected || inGroup(poi)
                    // Other floors' icons show (faded) above ground when zoomed in, and where the game's map draws a
                    // place's floors flat (Keldagrim's houses); elsewhere underground, floors on one spot are different
                    // places. Further out they crowd the floor in view.
                    || visible(poi, filter) && (at.getPlane() == plane || targetZoom >= 2 && (at.getY() < UNDERGROUND_Y
                    || at.getPlane() < floorsDrawnFlat(poi.map.id, at.getX(), at.getY()))))) {
                    candidates.add(poi);
                }
            }
            // Whatever the filters and the Icons panel hide, on any floor.
            if (grave != null && grave.isOn(map)) {
                candidates.add(grave);
            }
        }
        return candidates;
    }

    /** One's grave while it stands (else null), and its place made once the map list knows its map, again for a new list. */
    WorldPoint graveAt;
    Poi grave;

    void setGrave(WorldPoint at) {
        if (!Objects.equals(at, graveAt)) {
            if (grave != null && selected == grave) {
                select(null);
            }
            graveAt = at;
            grave = null;
            repaint();
        }
    }

    /** The selected, hovered and group icons, in a second pass over the overlays (the game's icons) so none covers them. */
    List<Poi> special = List.of();

    void paintSpecial(Graphics2D g) {
        double pixel = drawnSize(zoom, config.iconSize());
        for (var poi : special) {
            var at = shownCached(poi);
            double x = screenX(at.getX() + 0.5), y = screenY(at.getY() + 0.5);
            double size = poi != grave ? pixel : iconSize(zoom) * (poi == selected ? 1.25 : 1.1);
            int state = poi == selected ? 1 : poi == grave ? 0 : 2;
            PoiIcons.paintCached(g, poi.type, picture(poi), x, y, size, state, locked(poi));
            drawn.add(new Drawn(poi, x, y, size / 2 + 2));
        }
    }

    final Set<Long> occupied = new HashSet<>();
    /** Icons of other floors: one instance, so a run of them keeps the composite set. */
    static final Composite FADED = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f);
    final Map<Poi, WorldPoint> shownCache = new IdentityHashMap<>();
    BaseMap shownCacheMap;

    WorldPoint shownCached(Poi poi) {
        if (shownCacheMap != map) {
            shownCache.clear();
            shownCacheMap = map;
        }
        return shownCache.computeIfAbsent(poi, p -> shown(p.drawn()));
    }

    static long cellKey(double worldX, double worldY, double cellWorld) {
        return ((long) (int) floor(worldX / cellWorld) << 32) | ((int) floor(worldY / cellWorld) & 0xffffffffL);
    }

    double iconSize(double z) {
        return config.iconSize() * iconScale(z);
    }

    /** Icon scale at a zoom, smooth so icons never jump: smaller far out, full from zoom 0, growing past the finest tiles. */
    static double iconScale(double z) {
        return z <= -3 ? 0.75 : z < 0 ? 0.75 + (z + 3) / 3 * 0.25 : z > 3 ? min(3, pow(2, z - 3)) : 1.0;
    }

    /** A label of the game's map on the map in view, where that map draws it. */
    @RequiredArgsConstructor
    static class DrawnLabel {
        final MapData.Place place;
        final WorldPoint at;
        final int pass;
        final Color color;
        /** In its pass's font, measured when first shown. */
        int width = -1;
    }

    List<DrawnLabel> labelsOnMap = List.of();
    BaseMap labelsFor;
    List<MapData.Place> labelsFrom;

    /** The labels on the map in view, found once per map and label list. */
    List<DrawnLabel> labelsOnMap() {
        if (labelsFor != map || labelsFrom != labels) {
            labelsOnMap = labelsOn(maps, map, labels);
            labelsFor = map;
            labelsFrom = labels;
        }
        return labelsOnMap;
    }

    /**
     * The game's labels a map shows, where it draws them: a dungeon map those of its own part of the game (the Ourania
     * Altar's "Altar"), the surface and the map of everything all within their bounds.
     */
    static List<DrawnLabel> labelsOn(BaseMaps maps, BaseMap map, List<MapData.Place> labels) {
        var found = new ArrayList<DrawnLabel>();
        if (map == null) {
            return found;
        }
        for (var place : labels) {
            var at = place.point;
            boolean shown = map.id == FULL || map.id == SURFACE ? map.contains(at.getX(), at.getY())
                : toDrawn(map.id, at) != null || maps != null && maps.drawsGame(map, at);
            if (shown) {
                int kind = KINDS.indexOf(place.kind);
                var drawn = shownOn(map, at);
                // Some cache revisions extend a dungeon beyond the current picture pack.
                var bounds = maps == null || maps.local == null ? null : maps.local.catalog.byId(map.id);
                if (bounds != null && bounds.getName().equals(map.name)
                        && !bounds.contains(drawn.getX(), drawn.getY())) continue;
                found.add(new DrawnLabel(place, drawn, labelPass(place.kind), kind < 0 ? WHITE : KIND_COLORS[kind]));
            }
        }
        return found;
    }

    void paintPlaceNames(Graphics2D g) {
        var taken = new ArrayList<Rectangle2D>();
        int w = getWidth(), h = getHeight();
        double scale = scale();
        // As the game's map: kingdoms and oceans far out, seas between, towns close in, the small places closer still.
        for (int pass = 0; pass < 4; pass++) {
            double z = targetZoom;
            if (!(pass == 0 ? z < -0.5 : pass == 1 ? z >= -2 && z < 2.5 : pass == 2 ? z >= -1.2 && z < 3.5
                // Small places from about three pixels a tile (zoom 1.5): the game's map shows them zoomed in too.
                : z >= 1.5)) {
                continue;
            }
            Font font = pass == 0 ? REGION_FONT : pass == 3 ? SMALL_PLACE_FONT : LABEL_FONT;
            g.setFont(font);
            var metrics = g.getFontMetrics();
            places:
            for (var label : labelsOnMap()) {
                if (label.pass != pass) {
                    continue;
                }
                if (label.width < 0) {
                    label.width = metrics.stringWidth(label.place.name);
                }
                double x = w / 2.0 + (label.at.getX() + 0.5 - centerX) * scale;
                double top = h / 2.0 - (label.at.getY() + 0.5 - centerY) * scale - metrics.getAscent();
                // Most are off screen when zoomed in: no box for them.
                double m = margin();
                if (top > h + m || top + metrics.getHeight() < -m || abs(x - w / 2.0) > (w + label.width) / 2.0 + 3 + m) {
                    continue;
                }
                var box = new Rectangle2D.Double(x - label.width / 2.0 - 3, top, label.width + 6, metrics.getHeight());
                for (var other : taken) {
                    if (other.intersects(box)) {
                        continue places;
                    }
                }
                taken.add(box);
                upright(g, x, top + metrics.getHeight() / 2.0, () -> text.draw(g, label.place.name, font,
                    (float) (x - label.width / 2.0), (float) (top + metrics.getAscent()), label.color));
            }
        }
    }

    /** 0 kingdoms and oceans, 1 seas, 2 towns and floors ("Upper level"), 3 small places ("Altar"); -1 a kind not drawn. */
    static int labelPass(String kind) {
        int at = KINDS.indexOf(kind);
        return at < 0 ? -1 : KIND_PASSES[at];
    }

    /** The label kinds; their passes and colours by index. Not List.of: a label without a kind is -1, no throw. */
    static final List<String> KINDS = Arrays.asList("region", "ocean", "sea", "settlement", "floor", "place");
    static final int[] KIND_PASSES = {0, 0, 1, 2, 2, 3};
    static final Color[] KIND_COLORS = {REGION_COLOR, OCEAN_COLOR, SEA_COLOR, WHITE, FLOOR_COLOR, WHITE};

    void paintPlayer(Graphics2D g) {
        playerArrow = null;
        if (context != null || !onThisMap(mapOf(player))) {
            return;
        }
        var at = shown(player);
        double x = screenX(at.getX() + 0.5), y = screenY(at.getY() + 0.5);
        var edge = pointerEdge(x, y, true);
        if (edge.distanceSq(x, y) < 0.01) {
            // Upright on a turned map: "You" stays under it.
            upright(g, x, y, () -> PlayerMarker.paint(g, text, x, y, zoom, at.getPlane() != plane, home));
            return;
        }
        // The player is beyond the visible terrain.
        double angle = atan2(y - edge.getY(), x - edge.getX());
        if (!dockButton.isEmpty()) {
            Rectangle hit = PlayerMarker.bounds(getFontMetrics(PlayerMarker.FONT), edge, angle, "You");
            fitDockPointer(edge, hit, routeArrow == null ? null : routeArrow.shape.getBounds());
        }
        var button = PlayerMarker.pointer(g, text, edge.getX(), edge.getY(), angle, 1, PlayerMarker.YELLOW, "You");
        playerArrow = new Control(button, centerAction, null, "Center Map");
    }

    /** Pixels a tile of the boat's picture: the minimap's look, blown up. */
    static final int BOAT_SCALE = 8;

    /**
     * The boats on the surface as the game's minimap draws them, turned and placed as they lie: their pixels blown up
     * unsmoothed, sharp squares (smoothed they blurred).
     */
    void paintBoats(Graphics2D g) {
        if (boats.isEmpty() || plane != 0 || map == null || map.id != SURFACE && map.id != FULL) {
            return;
        }
        var made = new IdentityHashMap<List<double[]>, BufferedImage>();
        for (var boat : boats) {
            var picture = boatPictures.get(boat.faces);
            made.put(boat.faces, picture != null ? picture
                : Boat.picture(boat.faces, boat.tilesX, boat.tilesY, BOAT_SCALE));
            paintBoat(g, boat, made.get(boat.faces));
        }
        boatPictures = made;
    }

    void paintBoat(Graphics2D g, Boat boat, BufferedImage boatPicture) {
        double[] c = boat.corners;
        double sx = screenX(c[0]), sy = screenY(c[1]), ex = screenX(c[2]), ey = screenY(c[3]);
        double nx = screenX(c[4]), ny = screenY(c[5]);
        double pw = boatPicture.getWidth(), ph = boatPicture.getHeight();
        var d = (Graphics2D) g.create();
        d.setRenderingHint(KEY_INTERPOLATION, VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        d.drawImage(boatPicture, new AffineTransform((ex - sx) / pw, (ey - sy) / pw, (sx - nx) / ph, (sy - ny) / ph, nx,
            ny), null);
        d.dispose();
    }

    boolean obstructed(double x, double y, double w, double h) {
        return dockButton.intersects(x, y, w, h)
            || cornerButtons && FloatingMapPane.obstructed(getWidth(), getHeight(), x, y, w, h);
    }

    // Includes room for the arrow shadow, its label and the click target.
    private static final int POINTER_PAD = 28;
    private static final int POINTER_INSET = FloatingMapPane.CORNER + POINTER_PAD;

    private boolean dockLeft() {
        return dockButton.getCenterX() < getWidth() / 2.0;
    }

    private boolean dockTop() {
        return dockButton.getCenterY() < getHeight() / 2.0;
    }

    /** Slide along the nearer edge when a corner is occupied. */
    private Point2D pointerEdge(double x, double y, boolean forPlayer) {
        int margin = forPlayer ? 22 : 24;
        Point2D at = edge(x, y, margin, margin);
        // A player still on the map can be hidden by a docked control. Point back to the
        // covered tile. Off-map pointers are fitted using their actual labels below.
        if (forPlayer && at.distanceSq(x, y) < .01 && dockButton.intersects(x - 23, y - 23, 46, 62)) {
            double dx = dockLeft() ? x : getWidth() - x;
            double dy = dockTop() ? y : getHeight() - y;
            double clearX = dockLeft() ? dockButton.getMaxX() + POINTER_PAD : dockButton.x - POINTER_PAD;
            if (dy <= dx && clearX >= margin && clearX <= getWidth() - margin) at.setLocation(clearX, y);
            else at.setLocation(x, dockTop() ? dockButton.getMaxY() + POINTER_PAD : dockButton.y - 40);
        }
        if (cornerButtons && getWidth() - at.getX() < POINTER_INSET) {
            double end = min(at.getY(), getHeight() - at.getY());
            if (end < POINTER_INSET) {
                if (end <= getWidth() - at.getX()) at.setLocation(getWidth() - POINTER_INSET, at.getY());
                else at.setLocation(at.getX(), at.getY() < getHeight() / 2.0
                    ? POINTER_INSET : getHeight() - POINTER_INSET);
            }
        }
        return at;
    }

    /** Move the painted arrow and its click target together, only as far as needed. */
    private void fitDockPointer(Point2D at, Rectangle hit, Rectangle other) {
        int x = hit.x, y = hit.y;
        hit.x = max(3, min(getWidth() - hit.width - 3, x));
        hit.y = max(3, min(getHeight() - hit.height - 3, y));
        AtlasService.separatePins(hit, other == null ? List.of(dockButton) : List.of(dockButton, other),
            getWidth(), getHeight());
        // On a narrow strip the player may be midway between the only two available
        // slots. Put the route at the free end and let the player slide beside it.
        if (hit.intersects(dockButton) || other != null && hit.intersects(other)) {
            if (getHeight() > getWidth()) hit.y = dockTop() ? getHeight() - hit.height - 3 : 3;
            else hit.x = dockLeft() ? getWidth() - hit.width - 3 : 3;
        }
        at.setLocation(at.getX() + hit.x - x, at.getY() + hit.y - y);
    }

    /** Route lines paint below the player. Predict the player's edge position from
     * this frame, so colliding red and yellow pointers stay separately clickable. */
    Point2D placeRouteArrow(double x, double y, boolean flag) {
        var at = pointerEdge(x, y, false);
        Point2D you = null;
        double playerAngle = 0;
        if (context == null && onThisMap(mapOf(player))) {
            var me = shown(player);
            double px = screenX(me.getX() + .5), py = screenY(me.getY() + .5);
            var edge = pointerEdge(px, py, true);
            if (edge.distanceSq(px, py) >= .01) {
                you = edge;
                playerAngle = atan2(py - edge.getY(), px - edge.getX());
            }
        }
        if (!dockButton.isEmpty()) {
            var metrics = getFontMetrics(PlayerMarker.FONT);
            Rectangle playerHit = null;
            if (you != null) {
                playerHit = PlayerMarker.bounds(metrics, you, playerAngle, "You");
                fitDockPointer(you, playerHit, null);
            }
            Rectangle hit = flag ? RoutePreview.flagHit((int) round(at.getX()), (int) round(at.getY())).getBounds()
                : PlayerMarker.bounds(metrics, at, atan2(y - getHeight() * .5, x - getWidth() * .5), "Route");
            fitDockPointer(at, hit, playerHit);
            return at;
        }
        if (you == null || Math.abs(at.getX() - you.getX()) >= 72
            || Math.abs(at.getY() - you.getY()) >= 72) return at;
        double ax = at.getX(), ay = at.getY();
        boolean vertical = ax <= 25 || ax >= getWidth() - 25;
        double start = vertical ? ay : ax;
        double occupied = vertical ? you.getY() : you.getX();
        int end = (vertical ? getHeight() : getWidth()) - 24;
        int low = 24;
        if (cornerButtons) {
            if (vertical && ax >= getWidth() - 25) {
                low = POINTER_INSET;
                end = getHeight() - POINTER_INSET;
            } else if (!vertical && min(ay, getHeight() - ay) <= POINTER_INSET) {
                end = getWidth() - POINTER_INSET;
            }
        }
        double before = occupied - 74, after = occupied + 74;
        double chosen = before >= low && (after > end || start < occupied) ? before : after;
        chosen = Math.max(low, Math.min(end, chosen));
        if (Math.abs(chosen - occupied) < 60 && vertical && getWidth() >= 160) {
            return new Point2D.Double(ax <= 25 ? 103 : getWidth() - 103, ay);
        }
        return vertical ? new Point2D.Double(ax, chosen) : new Point2D.Double(chosen, ay);
    }

    /** Keep the entire marker inside the terrain while preserving its bearing from the center. */
    Point2D edge(double x, double y, double rx, double ry) {
        double cx = getWidth() / 2.0, cy = getHeight() / 2.0, dx = x - cx, dy = y - cy;
        double t = max(0, min(1, min(dx == 0 ? 1 : (cx - rx) / abs(dx), dy == 0 ? 1 : (cy - ry) / abs(dy))));
        return new Point2D.Double(cx + dx * t, cy + dy * t);
    }

    void paintLabel(Graphics2D g, Poi poi) {
        if (!poi.isOn(map)) {
            return;
        }
        var at = shown(poi.drawn());
        var anchor = fromLayers(layer -> layer.labelAnchor(poi, this));
        double x = anchor != null ? anchor.getX() : screenX(at.getX() + 0.5);
        double y = anchor != null ? anchor.getY() : screenY(at.getY() + 0.5) + iconSize(zoom) * 0.62 + 4;
        g.setFont(LABEL_FONT);
        var metrics = g.getFontMetrics();
        int width = metrics.stringWidth(poi.name);
        var back = upright(g, x, y - iconSize(zoom) * 0.62 - 4);
        double left = back != null ? x - width / 2.0 - 5 : max(2, min(getWidth() - width - 12, x - width / 2.0 - 5));
        var box = new RoundRectangle2D.Double(left, y, width + 10, metrics.getHeight() + 4, 8, 8);
        g.setColor(LABEL_BACKGROUND);
        g.fill(box);
        g.setColor(poi.type.color);
        g.setStroke(THIN);
        g.draw(box);
        g.setColor(WHITE);
        text(g, poi.name, left + 5, y + 2 + metrics.getAscent());
        if (back != null) {
            g.setTransform(back);
        }
    }

    /** The icon a click here would take (tests use it as a click). */
    Poi iconAt(Point at) {
        if (!showsLandmarks()) return null;
        var p = at;
        var frame = drawn;
        for (int i = frame.size() - 1; i >= 0; i--) {
            var d = frame.get(i);
            if (hypot(d.x - p.x, d.y - p.y) <= d.radius) {
                if (mapBelow(d.poi) == null) {
                    // One of ours on the game's map link: the click goes where the link does.
                    for (var layer : hitLayers) {
                        var under = layer.hit(p, this);
                        if (under != null && mapBelow(under) != null) {
                            return under;
                        }
                    }
                }
                return d.poi;
            }
        }
        return fromLayers(layer -> layer.hit(p, this));
    }

    /** Painted after the other controls, so those win a click where they overlap. */
    void paintWidgets(Graphics2D g, List<Control> painted, int bottom) {
        var clicks = new Clicks() {
            public void add(RoundRectangle2D shape, WorldPoint location, String tooltip) {
                painted.add(new Control(shape, () -> focus(location), location, tooltip));
            }

            public boolean hovered(RoundRectangle2D shape) {
                return isHovered(shape);
            }
        };
        for (Widget widget : widgets) {
            widget.paint(g, getWidth(), getHeight(), bottom, clicks);
        }
    }

    Control control(Point p) {
        if (centerButton != null && centerButton.shape.contains(p)) return centerButton;
        // Hit-test from the last painted marker toward the background.
        for (int i = controls.size() - 1; i >= 0; i--) {
            if (controls.get(i).shape.contains(p)) return controls.get(i);
        }
        return null;
    }

    void paintControls(Graphics2D g) {
        var painted = new ArrayList<Control>();
        if (routeArrow != null) painted.add(routeArrow);
        if (playerArrow != null) painted.add(playerArrow);
        paintToast(g);
        paintWidgets(g, painted, getHeight() - MARGIN);
        controls = painted;
        centerButton = paintCenterButton(g);
    }

    /** Tracking can be paused even while the player is still in view. */
    private Control paintCenterButton(Graphics2D g) {
        if (following || player == null || map == null) return null;

        Rectangle r = centerButtonBounds();
        if (r == null) return null;
        var shape = new RoundRectangle2D.Double(r.x, r.y, r.width, r.height, 6, 6);
        centerStamp.setSize(r.width, r.height);
        centerStamp.setText(r.width <= 36 ? "" : "Center Map");
        centerStamp.getModel().setRollover(isHovered(shape));
        centerStamp.getModel().setPressed(centerPressed && pressedButton == MouseEvent.BUTTON1);
        Graphics2D local = (Graphics2D) g.create(r.x, r.y, r.width, r.height);
        try {
            centerStamp.paintComponent(local);
        } finally {
            local.dispose();
        }
        return new Control(shape, centerAction, null, "Center Map");
    }

    /** Only the fixed window controls can affect this position. Pins, arrows and
     * the route pass underneath the button, which is painted and hit-tested first. */
    private Rectangle centerButtonBounds() {
        int w = getWidth(), h = getHeight();
        if (w < 38 || h < 38) return null;
        int width = w >= 120 ? min(132, w - 12) : 36;
        int top = min(h - 38, max(12, min(26, h / 14)));
        Rectangle r = new Rectangle((w - width) / 2, top, width, 36);
        if (obstructed(r.x, r.y, width, 36)) {
            // A very narrow side dock may have its minimize tab across the top center.
            r.setBounds((w - 36) / 2, top, 36, 36);
            if (obstructed(r.x, r.y, 36, 36)) {
                r.y = max(dockButton.y + dockButton.height, cornerButtons ? FloatingMapPane.CORNER : 0) + 4;
                if (r.y + 36 > h || obstructed(r.x, r.y, 36, 36)) return null;
            }
        }
        return r;
    }

    void setMapUnavailable(boolean unavailable) {
        mapUnavailable = unavailable;
        repaint();
    }

    void paintNoMap(Graphics2D g) {
        playerArrow = routeArrow = centerButton = null;
        routeFlag = null;
        controls = List.of();
        g.setRenderingHint(KEY_TEXT_ANTIALIASING, VALUE_TEXT_ANTIALIAS_OFF);
        int cy = getHeight() / 2;
        if (!mapUnavailable) {
            notice(g, "Loading map...", cy);
            return;
        }
        String headline = "Map data unavailable";
        String recovery = "Toggle the map to retry.";
        var metrics = g.getFontMetrics(LABEL_FONT);
        boolean compact = getWidth() < metrics.stringWidth(headline) + 6;
        boolean detail = getHeight() >= 50 && getWidth() >= metrics.stringWidth(recovery) + 6;
        notice(g, compact ? "No map data" : headline, detail ? cy - 6 : cy);
        if (detail) notice(g, recovery, cy + 13);
    }

    /** A line of grey text across the middle, its baseline at {@code y}. */
    void notice(Graphics2D g, String text, int y) {
        g.setColor(NOTICE_TEXT);
        g.setFont(LABEL_FONT);
        g.drawString(text, max(2, (getWidth() - g.getFontMetrics().stringWidth(text)) / 2), y);
    }

    /** Short-lived feedback on the map. */
    String toast;
    long toastUntil;
    final Timer toastTimer = new Timer(3000, e -> repaint());

    void showToast(String text) {
        toast = text;
        toastUntil = currentTimeMillis() + 2800;
        toastTimer.setRepeats(false);
        toastTimer.restart();
        repaint();
    }

    void paintToast(Graphics2D g) {
        String text = toast;
        if (text == null || currentTimeMillis() > toastUntil) {
            return;
        }
        g.setFont(CONTROL_FONT);
        var metrics = g.getFontMetrics();
        int width = min(metrics.stringWidth(text) + 24, getWidth() - 8);
        if (width < 36 || getHeight() <= MARGIN + 26) return;
        if (metrics.stringWidth(text) + 24 > width) {
            while (!text.isEmpty() && metrics.stringWidth(text + "...") + 24 > width) {
                text = text.substring(0, text.length() - 1);
            }
            text += "...";
        }
        double x = (getWidth() - width) / 2.0, y = getHeight() - MARGIN - 26;
        var box = new RoundRectangle2D.Double(x, y, width, 26, 10, 10);
        g.setColor(new Color(51, 43, 36, 240));
        g.fill(box);
        g.setColor(CONTROL_EDGE);
        g.draw(box);
        g.setColor(WHITE);
        text(g, text, x + 12, y + 13 + (metrics.getAscent() - metrics.getDescent()) / 2.0);
    }

    boolean isHovered(RoundRectangle2D shape) {
        return hoveredControl != null && hoveredControl.shape.equals(shape);
    }

    /** A rounded box with a soft shadow, as the map's controls and widgets are drawn. */
    static void box(Graphics2D g, RoundRectangle2D shape, Color fill, Color edge) {
        g.setColor(BOX_SHADOW);
        g.fill(new RoundRectangle2D.Double(shape.getX() + 1, shape.getY() + 2, shape.getWidth(), shape.getHeight(), 10, 10));
        g.setColor(fill);
        g.fill(shape);
        g.setColor(edge);
        g.setStroke(THIN);
        g.draw(shape);
    }

    static final Color BOX_SHADOW = new Color(0, 0, 0, 70);

    /** Draws text at a point given in doubles. */
    static void text(Graphics2D g, String text, double x, double y) {
        g.drawString(text, (float) x, (float) y);
    }

    static void text(Graphics2D g, String text, Control control, FontMetrics metrics) {
        GameSkin.text(g, text, (int) round(control.shape.getCenterX() - metrics.stringWidth(text) / 2.0),
            (int) round(control.shape.getCenterY()), GameSkin.WHITE);
    }

    static float middle(double cy, FontMetrics metrics) {
        return (float) (cy + metrics.getAscent() / 2.0 - 2);
    }

    /** A glyph of {@code poi_glyphs.txt} round a control's centre. */
    static void glyph(Graphics2D g, String name, Control on) {
        PoiIcons.glyph(g, name, on.shape.getCenterX(), on.shape.getCenterY());
    }

    /** Repaints only when what is highlighted changes: a full repaint per mouse move is expensive. */
    void updateHover(Point p) {
        if (noticeVisible() || waitingForLocation && following) {
            setToolTipText(noticeVisible() && canAscend() ? hasEntrance()
                ? "Right-click to view the entrance" : "Right-click to view Gielinor" : null);
            return;
        }
        Control overControl = control(p);
        // Controls are made anew every paint: the same button has the same shape.
        boolean full = overControl == null ? hoveredControl != null : !isHovered(overControl.shape);
        if (overControl != hoveredControl) {
            hoveredControl = overControl;
            setToolTipText(overControl == null ? null : overControl.tooltip);
        }
        var hit = overControl == null ? iconAt(p) : null;
        if (hit != hovered) {
            hovered = hit;
            full = true;
        }
        if (overControl != null || !dragging) {
            var cursor = getPredefinedCursor(overControl != null || hit != null ? HAND_CURSOR : DEFAULT_CURSOR);
            // Set only when it changes: each set goes to the window system.
            if (getCursor() != cursor) {
                setCursor(cursor);
            }
        }
        if (full) {
            repaint();
        }
    }

    void toWorld(BaseMap world) {
        setFollowing(false);
        var me = context == null && player != null && world == mapOf(player) ? shownOn(world, player) : null;
        showMap(world, me, me != null ? playerZoom() : min(targetZoom, 1));
    }

    /** Always move outward from the visible room, independently of the player's location or search history. */
    private void ascend() {
        if (!canAscend()) return;
        var door = maps.entrances.nearest(map, centerX, centerY, plane);
        setFollowing(false);
        select(null);
        hovered = null;
        drawn = new ArrayList<>();
        if (door == null) {
            // Some quest scenes and instances have no reliable entrance. Never invent one.
            var surface = maps.byId(SURFACE);
            plane = 0;
            showMap(surface, new WorldPoint((surface.minX + surface.maxX) / 2,
                (surface.minY + surface.maxY) / 2, 0), fit(surface, max(1, getWidth()), max(1, getHeight())));
            showToast("No mapped entrance");
            return;
        }
        // A consistent neighbourhood view leaves room to recognise the approach.
        showMap(door.outside, door.entrance, getWidth() >= 1050 ? 3 : 2);
        highlightedEntrance = door.entrance;
    }

    void goIn(Poi.Link inside) {
        if (map == null || inside == null || inside.map == null || inside.point == null) return;
        select(null);
        hovered = null;
        drawn = new ArrayList<>();
        setFollowing(false);
        var area = areaOf(inside.map, inside.point);
        if (area != null) {
            showMap(inside.map, new WorldPoint((area[0] + area[2]) / 2, (area[1] + area[3]) / 2,
                shownOn(inside.map, inside.point).getPlane()), fitZoom(area));
            return;
        }
        showMap(inside.map, shownOn(inside.map, inside.point), max(targetZoom, playerZoom()));
    }

    /** Walkable area around a point as {minX, minY, maxX, maxY}; null when unknown or too large. Set by the route feature. */
    Function<WorldPoint, int[]> areaBounds = p -> null;

    int[] areaOf(BaseMap on, WorldPoint point) {
        if (on == null || on.id == SURFACE || on.id == FULL) {
            return null;
        }
        var area = areaBounds.apply(point);
        var drawn = shownOn(on, point);
        if (area == null || drawn == point) {
            return area;
        }
        int dx = drawn.getX() - point.getX(), dy = drawn.getY() - point.getY();
        return new int[]{area[0] + dx, area[1] + dy, area[2] + dx, area[3] + dy};
    }

    double fitZoom(int[] area) {
        double w = max(100, getWidth() - 80), h = max(100, getHeight() - 80);
        double fit = min(w / (area[2] - area[0] + 8), h / (area[3] - area[1] + 8));
        return clampZoom(min(playerZoom(), log(fit) / log(2)));
    }

    /** Where an icon leads when that is another map or another dungeon floor; null otherwise. */
    static Poi.Link mapBelow(Poi poi) {
        if (poi == null || poi.target == null && poi.type != DUNGEON_ENTRANCE && poi.type != MAP_EXIT && poi.type != MAP_LINK) {
            return null;
        }
        for (var link : poi.links()) {
            boolean elsewhere = link.map != poi.map || poi.location.getY() >= UNDERGROUND_Y
                && link.point.getPlane() != poi.location.getPlane()
                // The game's map links jump within one map too (Keldagrim's tunnel and city).
                || poi.type == MAP_LINK && (link.point.getPlane() != poi.location.getPlane()
                    || max(abs(link.point.getX() - poi.location.getX()), abs(link.point.getY() - poi.location.getY())) > 12);
            // Also into the map of everything: it draws the ground no other map shows.
            if (link.map != null && elsewhere && (poi.target == null || link.map == poi.target)) {
                return link;
            }
        }
        return null;
    }

    /** Clear the current Reframe route before interpreting a new target. Even
     * a second click on empty terrain or a different icon should cancel it. */
    private void toggleRoute(Point at, Control marker) {
        if (router == null) return;
        if (routeClear != null) {
            routeClear.run();
        } else if (map == null) {
            showToast("Map is still loading");
        } else if (marker != null) {
            // A clue can be pinned to the screen edge, far from its actual tile.
            if (marker.location != null) router.accept(marker.location);
        } else {
            Poi hit = iconAt(at);
            var world = toWorld(at);
            if (hit != null) router.accept(hit.location);
            else if (map.contains((int) floor(world.getX()), (int) floor(world.getY()))) {
                router.accept(gamePoint(new WorldPoint((int) floor(world.getX()), (int) floor(world.getY()), plane)));
            } else showToast("Choose a destination on the map");
        }
    }
}

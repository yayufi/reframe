package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;

import static com.outerframe.atlas.PoiType.t;
import static javax.swing.BorderFactory.*;
import static com.outerframe.atlas.MapView.*;
import static com.outerframe.atlas.PoiIcons.*;
import static com.outerframe.atlas.SearchResults.*;

import static com.outerframe.atlas.SearchIndex.Type.*;
import static java.lang.Math.*;

import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.*;
import javax.swing.Timer;
import net.runelite.api.coords.WorldPoint;
import com.outerframe.atlas.MapData.Place;

/** Map panel with folding controls and a single place search. */
class MapScreen extends JPanel {
    static final int MAX_RESULTS = 20, FLOATING_WIDTH = 290;

    final MapView view;
    final PanPad pad;
    final MapSidebar.RuneButton closeCorner;
    final DockButton minimize = new DockButton(false);
    boolean detached;
    int inlineColumn;
    final HintField search = new HintField(() -> "Search places...");
    final OuterFrameConfig config;

    final MapSidebar sidebar;
    final MapSidebar.RuneButton clearRoute = new MapSidebar.RuneButton("Clear route", "CLOSE");
    private Runnable clearAction;

    MapScreen(TileCache tiles, OuterFrameConfig config) {
        super(null);
        this.config = config;
        setOpaque(false);
        view = new MapView(tiles, config);
        search.setToolTipText("Type a place name and press Enter to center the map.");
        search.getAccessibleContext().setAccessibleName("Search places");
        BigWindow.typable(search);
        search.addActionListener(e -> chooseFirst());
        search.cleared = this::clearSearch;
        // The arrow keys move through the suggestions; Escape closes them, then clears what was typed.
        HintField.bind(search, KeyEvent.VK_DOWN, "down", () -> move(1), () -> true);
        HintField.bind(search, KeyEvent.VK_UP, "up", () -> move(-1), () -> true);
        HintField.bind(search, KeyEvent.VK_ESCAPE, "leave", () -> {
            if (resultsShown()) {
                results.setVisible(false);
                highlighted = -1;
            } else {
                search.setText("");
            }
        }, () -> resultsShown() || !search.getText().isEmpty());
        // Clicked again: what the field holds shows at once, not only after more typing.
        search.addMouseListener(new MouseAdapter() {
            public void mousePressed(MouseEvent e) {
                typing.stop();
                if (!resultsShown()) {
                    showResults();
                }
            }
        });
        HintField.onEdit(search, typing::restart);
        typing.setRepeats(false);
        // The map key uses the same button to enter and leave the panel.
        var header = ((BorderLayout) iconsFloat.getLayout()).getLayoutComponent(BorderLayout.NORTH);
        header.setVisible(false);
        iconsFloat.setOpaque(false);
        iconsFloat.setBorder(null);
        // Let the textured sidebar show through the scrollable category index.
        iconsPanel.setOpaque(false);
        iconsPanel.setBorder(createEmptyBorder());
        iconScroll.setOpaque(false);
        iconScroll.getViewport().setOpaque(false);
        iconScroll.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        iconScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        iconsFloat.setContent(iconScroll);
        icons = new IconPanel(config, () -> {
            if (iconsShown) {
                refreshIcons();
            }
        });
        sidebar = new MapSidebar(this);
        clearRoute.setVisible(false);
        clearRoute.setToolTipText("Clear route (Shift-click anywhere on the map)");
        clearRoute.getAccessibleContext().setAccessibleName("Clear route");
        clearRoute.setForeground(MapSidebar.PAPER);
        clearRoute.addActionListener(e -> {
            if (view.routeClear != null) view.routeClear.run();
        });
        // Index 0 has the highest z-order. A click on the route action never reaches the map.
        add(sidebar.window);
        add(clearRoute);
        add(sidebar);
        detailPanel.setBackground(MapSidebar.SHADE);
        detailPanel.setBorder(createEmptyBorder(6, 7, 6, 7));
        detailScroll.setBorder(createMatteBorder(0, 0, 0, 2, MapSidebar.INK));
        detailScroll.setVisible(false);
        detailScroll.addMouseWheelListener(event -> {
            if (icons.showingList() && !event.isConsumed()) {
                icons.turn(Integer.signum(event.getWheelRotation()));
                event.consume();
            }
        });
        add(detailScroll);
        closeCorner = FloatingMapPane.closeButton(view);
        closeCorner.setVisible(false);
        add(closeCorner, 0);
        minimize.setVisible(false);
        minimize.addActionListener(e -> {
            if (view.windowControls != null) view.windowControls.minimizeDock();
        });
        pad = new PanPad(view);
        pad.setVisible(false);
        add(pad);
        add(view);
    }

    /** Move the one live map between parents, keeping routes and the tile cache intact. */
    boolean present(boolean split, int column, FloatingMapPane terrain) {
        // A native Fixed map already covers the canvas. On a same-size layout
        // switch the corner action can change even if the column does not.
        BigWindow host = view.windowControls;
        boolean showAction = host == null || !host.fixedMode();
        // The split map has its own X on the terrain. All other open maps
        // share this exit, including the client-wide view without an inline column.
        boolean showClose = !split && host != null && host.maximised;
        if (detached == split && inlineColumn == column && sidebar.window.isVisible() == showAction
            && closeCorner.isVisible() == showClose) return false;
        sidebar.window.setVisible(showAction);
        sidebar.window.setEnabled(showAction);
        inlineColumn = column;
        closeCorner.setVisible(showClose);
        if (split != detached) {
            detached = split;
            view.cornerButtons = split;
            view.dockButton.setBounds(0, 0, 0, 0);
            view.setVisible(true);
            if (split) terrain.add(view);
            else add(view);
            terrain.revalidate();
            terrain.repaint();
        }
        revalidate();
        repaint();
        return true;
    }

    /** The route planner runs its UI callbacks on the Swing thread. */
    void setRouteClear(Runnable clear) {
        if (clearAction == clear) return;
        clearAction = clear;
        view.routeClear = clear == null ? null : () -> {
            setRouteClear(null);
            clear.run();
        };
        clearRoute.setVisible(clear != null);
        sidebar.revalidate(); // The action shares the folding rail in compact side docks.
        revalidate();
        repaint();
    }

    private boolean filtersOpen() {
        return sidebar.expanded && sidebar.active == iconsFloat;
    }

    @Override public boolean isOptimizedDrawingEnabled() {
        return false; // Drawer and corner buttons are siblings painted over the stone panel.
    }

    @Override public void doLayout() {
        int w = getWidth(), h = getHeight();
        sidebar.vertical = sidePanel();
        BigWindow host = view.windowControls;
        minimize.setVisible(host != null && minimize.getParent() != null && host.canMinimizeDock());
        if (minimize.isVisible()) {
            minimize.setToolTipText(host.maximised ? "Close the map and minimize the dock"
                : "Minimize the docked map without moving the game");
        }
        Dimension preferred = sidebar.getPreferredSize();
        sidebar.setBounds(w - preferred.width, h - preferred.height, preferred.width, preferred.height);
        if (filtersOpen() && (icons.needsLayout(iconSpace(), iconHeight(), iconMode())
            || lastDetailWidth != detailWidth())) {
            rebuildIcons();
        }
        int details = filtersOpen() && !sidebar.vertical && icons.detail() ? detailWidth() : 0;
        detailScroll.setVisible(details > 0);
        int space = detailInset(details);
        int top = space > 0 && minimize.getY() <= DockButton.INSET_Y ? space : 0;
        detailScroll.setBounds(w - preferred.width - details, top, details, h - space);
        Rectangle terrain = sidebar.vertical
            ? new Rectangle(0, 0, w, max(0, h - preferred.height))
            : new Rectangle(0, 0, max(0, w - preferred.width - details), h);
        // The bracket is attached to the frame. Reserve only its intersection
        // with this map, never space on a separate floating map.
        view.dockButton.setBounds(0, 0, 0, 0);
        if (!detached && minimize.isVisible()) {
            Rectangle button = minimize.getBounds();
            button.translate(-getX(), -getY());
            if (button.intersects(terrain)) view.dockButton.setBounds(button.intersection(terrain));
        }
        pad.setVisible(detached && !terrain.isEmpty());
        if (detached) pad.setBounds(terrain);
        else {
            view.setVisible(!terrain.isEmpty());
            view.setBounds(terrain);
        }
        clearRoute.setVisible(clearAction != null);
        sidebar.placeWindow();
    }

    private boolean sidePanel() {
        BigWindow host = view.windowControls;
        if (!detached && host != null && host.maximised) return false;
        Boolean side = host == null ? null : host.sideDock();
        if (side != null) return side;
        return getHeight() > getWidth();
    }

    private IconPanel.Mode iconMode() {
        if (!detached && view.windowControls != null && view.windowControls.maximised) return IconPanel.Mode.FULL;
        return sidePanel() ? IconPanel.Mode.SIDE : IconPanel.Mode.HORIZONTAL;
    }

    private int iconHeight() {
        return max(0, getHeight() - sidebar.filterTop() - sidebar.filterBottom() - 6);
    }

    int filterWidth() {
        return sidePanel() ? getWidth() : sidebar.controlWidth();
    }

    /** Keep display preferences compact. Icon lists still fill the available terrain on panels. */
    private int detailWidth() {
        int room = max(0, getWidth() - filterWidth());
        boolean options = icons.showingOptions();
        if (!options && iconMode() != IconPanel.Mode.FULL) return room;
        int wanted = icons.preferredDetailWidth(getHeight(), room);
        // Don't leave a sliver of terrain narrower than a usable map.
        int minimumMap = options ? MapSidebar.MIN_TERRAIN : 180;
        return room >= wanted + minimumMap ? wanted : room;
    }

    private int detailInset(int details) {
        // The list may replace the whole map. Keep its first or last row accessible.
        if (details <= 0 || details != getWidth() - filterWidth() || !minimize.isVisible()) return 0;
        int offset = minimize.getWidth() == DockButton.SIZE ? DockButton.INSET_Y : 0;
        return DockButton.SIZE - BigWindow.TOP + 3 + offset;
    }

    private int iconSpace() {
        // Reserve the folding rail and the two 4 px margins of the shared panel.
        return max(0, filterWidth() - 8 - (sidePanel() ? 0 : MapSidebar.RAIL));
    }

    void layOut() {
        revalidate();
    }

    void clearSearch() {
        typing.stop();
        highlighted = -1;
        if (results != null) {
            results.setVisible(false);
            results = null;
        }
    }

    /** Avoid a delayed suggestion popup after navigation. Leave any active route intact. */
    private void finishSearch() {
        if (iconsShown) showIcons(false);
        view.select(null);
        search.setText("");
        clearSearch();
        sidebar.releaseSearch();
    }

    final IconPanel icons;
    final JPanel iconsPanel = new IconPanel.Page();
    private final JScrollPane iconScroll = scroll(iconsPanel);
    final JPanel detailPanel = new JPanel(new BorderLayout());
    final JScrollPane detailScroll = scroll(detailPanel);
    private int lastDetailWidth;
    final Floating iconsFloat = new Floating("Map Icons", () -> showIcons(false));
    boolean iconsShown;

    /** Refresh icon settings without taking focus from a different page. */
    void refreshIcons() {
        rebuildIcons();
        // Each scroll pane validates only its own children. The containing screen
        // must recalculate the split between the terrain and the detail list.
        revalidate();
        repaint();
    }

    private void rebuildIcons() {
        iconsPanel.removeAll();
        JComponent list = icons.section(iconSpace(), iconHeight(), iconMode());
        SidebarSkin.apply(list);
        iconsPanel.add(list, BorderLayout.NORTH);
        iconsPanel.revalidate();
        iconsPanel.repaint();
        lastDetailWidth = detailWidth();
        detailPanel.removeAll();
        if (icons.detail() && iconMode() != IconPanel.Mode.SIDE) {
            int space = max(192, lastDetailWidth - 16);
            int height = getHeight() - detailInset(lastDetailWidth) - 12 - (lastDetailWidth < 208 ? 18 : 0);
            JComponent choices = icons.details(space, height);
            SidebarSkin.apply(choices);
            detailPanel.add(choices, BorderLayout.NORTH);
            detailPanel.setPreferredSize(new Dimension(space + 14, choices.getPreferredSize().height + 12));
        }
        detailPanel.revalidate();
        detailPanel.repaint();
    }

    void backFromIcons() {
        showIcons(false);
    }

    void showIcons(boolean show) {
        iconsShown = show;
        icons.reset();
        detailPanel.removeAll();
        detailScroll.setVisible(false);
        detailScroll.getViewport().setViewPosition(new Point());
        if (show) rebuildIcons();
        else iconsPanel.removeAll();
        sidebar.showPage(iconsFloat, show, true);
        iconScroll.getViewport().setViewPosition(new Point());
    }

    static JScrollPane scroll(JComponent content) {
        var scroll = new JScrollPane(content, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
            ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(createEmptyBorder());
        scroll.setBackground(MapSidebar.SHADE);
        scroll.getViewport().setBackground(MapSidebar.SHADE);
        SidebarSkin.scrollBar(scroll.getVerticalScrollBar());
        SidebarSkin.scrollBar(scroll.getHorizontalScrollBar());
        return scroll;
    }

    void showMapPicker() {
        JPopupMenu menu = quickSearch(view.maps());
        if (menu.getComponentCount() == 0) return;
        menu.show(sidebar.region, 0, sidebar.region.getHeight());
    }

    JPopupMenu quickSearch(BaseMaps maps) {
        var menu = new JPopupMenu();
        if (maps == null) return menu;
        for (String range : t("msRanges").split(" ")) {
            var sub = new JMenu(range);
            char from = range.charAt(0), to = range.charAt(range.length() - 1);
            for (var entry : maps.quickSearch.entries.entrySet()) {
                String name = entry.getKey();
                char first = name.isEmpty() ? ' ' : Character.toUpperCase(name.charAt(0));
                if (first >= from && first <= to || to == 'Z' && (first < 'A' || first > 'Z')) {
                    sub.add(mapItem(name, entry.getValue()));
                }
            }
            if (sub.getItemCount() > 0) {
                menu.add(sub);
            }
        }
        MapSidebar.decorate(menu);
        return menu;
    }

    private JMenuItem mapItem(String label, QuickSearch.Target target) {
        var item = plainItem(label);
        item.addActionListener(e -> {
            if (target.map.maps != view.maps()) return; // The atlas reloaded while the menu was open.
            if (target.position == null) {
                openMap(target.map);
            } else {
                finishSearch();
                view.showLocation(target.map, target.position, target.highlightIcon);
            }
        });
        return item;
    }

    void opened() {
        sidebar.setExpanded(true);
        view.jumpToPlayer();
        if (view.windowControls != null && view.windowControls.maximised) view.browseOnExpand();
    }

    /** What {@link #setData} gave, with the place search and the kinds of places. */
    MapData data;

    void setData(BaseMaps baseMaps, MapData data) {
        var previous = view.selected();
        view.setMaps(baseMaps);
        view.setPois(data.pois, data.hidden);
        view.setLabels(data.labels);
        view.select(previous == null ? null : data.pois.stream()
            .filter(poi -> poi.type == previous.type && poi.location.equals(previous.location)).findFirst().orElse(null));
        this.data = data;
        icons.setData(data);
    }

    void setUnlocks(Unlocks unlocks) {
        view.setUnlocks(unlocks);
    }

    /** A kind of place by its label, from the data shown: never waits for the search index. */
    KindIndex.Kind kind(String label) {
        return data == null ? null : data.kinds.all().stream().filter(kind -> kind.label.equalsIgnoreCase(label))
            .findFirst().orElse(null);
    }

    void stop() {
        typing.stop();
        sidebar.clock.stop();
        view.stop();
        clearSearch();
    }

    BaseMap myMap() {
        return view.context == null ? view.mapOf(view.player()) : null;
    }

    void openMap(BaseMap map) {
        finishSearch();
        view.setFollowing(false);
        boolean mine = myMap() == map;
        if (!mine) view.setPlane(0);
        if (!mine && view.tiles != null && view.tiles.hasPictures(map) && map.maps != null && map.maps.local != null) {
            var image = map.maps.local.catalog.byId(map.id);
            if (image != null) {
                // Fit the actual picture. Some native map rectangles include large empty extensions.
                double fit = min(max(80, view.getWidth() - 20) / (double) max(1, image.getMaxX() - image.getMinX()),
                    max(80, view.getHeight() - 20) / (double) max(1, image.getMaxY() - image.getMinY()));
                var center = new WorldPoint((image.getMinX() + image.getMaxX()) / 2,
                    (image.getMinY() + image.getMaxY()) / 2, 0);
                // Sparse charts may have an empty centre, so retain the known in-bounds focus.
                if (!image.contains(center.getX(), center.getY())) center = new WorldPoint(map.centerX, map.centerY, 0);
                view.showMap(map, center, min(2, Math.log(fit) / Math.log(2)));
                return;
            }
        }
        view.showMap(map, mine ? shownOn(map, view.player()) : null, mine ? view.playerZoom() : fitZoom(map));
    }

    double fitZoom(BaseMap map) {
        // Broken bounds must not make the zoom infinite or NaN.
        double zoom = MapView.fit(map, max(100, view.getWidth()), max(100, view.getHeight()));
        return Double.isFinite(zoom) ? max(MIN_ZOOM, min(2, zoom)) : view.playerZoom();
    }

    /** Results while typing only after a short pause. */
    final Timer typing = new Timer(250, e -> showResults());
    SearchPopup results;

    void showResults() {
        String typed = search.getText().trim();
        if (results != null) {
            results.setVisible(false);
            results = null;
        }
        if (typed.length() < 2 || !search.isShowing()) {
            return;
        }
        var found = placeResults(typed, MAX_RESULTS);
        if (found.isEmpty()) found.add(disabled(data == null ? "Loading places..." : "No places found"));
        var menu = new SearchPopup(found);
        highlighted = -1;
        Canvas canvas = view.windowControls == null ? null : view.windowControls.watchedCanvas;
        if (menu.open(search, canvas)) results = menu;
    }

    boolean resultsShown() {
        return results != null && results.isVisible();
    }

    /** The suggestion the arrow keys moved to, lit in the popup; -1 for none. */
    int highlighted = -1;

    /** Ignore the disabled status row when navigating by keyboard. */
    List<JMenuItem> choosable() {
        var items = new ArrayList<JMenuItem>();
        if (resultsShown()) {
            for (Component item : results.getComponents()) {
                if (item instanceof JMenuItem && item.isEnabled()) {
                    items.add((JMenuItem) item);
                }
            }
        }
        return items;
    }

    /** Lights the suggestion {@code by} places on from the lit one, round the ends. */
    void move(int by) {
        if (!resultsShown()) {
            showResults();
        }
        var items = choosable();
        if (items.isEmpty()) {
            return;
        }
        if (highlighted < 0 || !items.get(highlighted).isVisible()) {
            highlighted = by > 0 ? results.firstVisible() : Math.floorMod(results.firstVisible() - 1, items.size());
        } else {
            highlighted = Math.floorMod(highlighted + by, items.size());
        }
        results.reveal(highlighted);
        for (int i = 0; i < items.size(); i++) {
            items.get(i).setArmed(i == highlighted);
        }
    }

    /** Enter: the suggestion lit by the arrow keys, else the first that can be chosen. */
    void chooseFirst() {
        typing.stop();
        if (!resultsShown()) {
            showResults();
        }
        var menu = results;
        var items = choosable();
        if (menu == null || items.isEmpty()) {
            return;
        }
        var chosen = items.get(highlighted >= 0 && highlighted < items.size() && items.get(highlighted).isVisible()
            ? highlighted : menu.firstVisible());
        menu.setVisible(false);
        chosen.doClick(0);
    }

    List<JMenuItem> placeResults(String query, int max) {
        var menu = new ArrayList<JMenuItem>();
        if (data == null) return menu;
        // Keep the game's own named locations, including labels such as the Wyverns area.
        var hits = data.search.find(query, MAX_RESULTS * 2, hit -> hit.type != ICON
            || ((Poi) hit.target).map != null && view.usable((Poi) hit.target));
        int shown = 0, shownGameIcons = 0;
        for (var hit : hits) {
            // At most 8 game icons.
            if (shown >= max || hit.type == GAME_ICON && ++shownGameIcons > 8) {
                continue;
            }
            shown++;
            var item = plainItem(hit.label);
            if (hit.icon != null) {
                // As the map draws it; a kind of the game's icons ("Task board") as its first place.
                var poi = hit.target instanceof Poi ? (Poi) hit.target
                    : hit.icon == PoiType.GAME_ICON ? ((KindIndex.Kind) hit.target).entries.get(0).poi : null;
                item.setIcon(new ImageIcon(poi != null ? view.image(poi, 14) : image(hit.icon, null, false, 14)));
            } else if (hit.type == KIND || hit.type == KIND_PLACE) {
                item.setIcon(new ImageIcon(dotIcon()));
            }
            item.addActionListener(e -> choose(hit));
            menu.add(item);
        }
        return menu;
    }

    static JMenuItem disabled(String text) {
        var item = new JMenuItem(text);
        item.setEnabled(false);
        return item;
    }

    void choose(SearchIndex.Hit hit) {
        if (hit.type == MAP) {
            openMap((BaseMap) hit.target);
            return;
        }
        finishSearch();
        if (hit.type == PLACE) {
            view.focus(((Place) hit.target).point);
        } else if (hit.type == KIND_PLACE && hit.point != null) {
            // A named result is exact, even when a closer example exists.
            view.focus(hit.point);
        } else if (hit.type == KIND || hit.type == KIND_PLACE) {
            var kind = (KindIndex.Kind) hit.target;
            var groups = new ArrayList<>(kind.groups);
            if (groups.isEmpty()) {
                for (var entry : kind.entries) {
                    if (entry.point != null) groups.add(new KindIndex.Group(List.of(entry.point)));
                }
            }
            if (!nearest(groups)) view.showToast("No mapped location found");
        } else {
            goTo((Poi) hit.target);
        }
    }

    private void goTo(Poi poi) {
        // Center on the same entrance or icon as before, without selecting it or opening a card.
        view.setFollowing(false);
        view.lookAt(poi.map != null && !poi.isOn(view.map) ? poi.map : null, poi.drawn());
    }

    /** Broad queries use the closest mapped example. No second chooser or automatic route. */
    private boolean nearest(List<KindIndex.Group> groups) {
        var maps = view.maps();
        var candidates = new ArrayList<KindIndex.Group>();
        for (var group : groups) if (!group.points.isEmpty()) candidates.add(group);
        for (var group : nearestFirst(candidates, view.near())) {
            var map = SearchResults.mapOf(group, maps, Collections.emptyMap(), view.ground());
            if (map == null) continue;
            var point = standing(group.center(), view.ground());
            view.setFollowing(false);
            view.showMap(map, shownOn(map, point), max(view.targetZoom(), 2));
            return true;
        }
        return false;
    }

    String placeName(WorldPoint point) {
        return placeName(view.maps(), view.labels(), point);
    }

    static String placeName(BaseMaps baseMaps, List<Place> labels, WorldPoint point) {
        var map = baseMaps == null ? null : baseMaps.find(point);
        return map != null && map.id != BaseMap.SURFACE && map.id != BaseMap.FULL ? map.name
            : MapData.settlement(labels, point);
    }

    /** The direction of {@code to} from {@code from}: "north", "south-east", ... */
    static String compass(WorldPoint from, WorldPoint to) {
        double angle = toDegrees(atan2(to.getY() - from.getY(), to.getX() - from.getX()));
        String[] names = {"east", "north-east", "north", "north-west", "west", "south-west", "south", "south-east"};
        return names[floorMod(round(angle / 45), 8)];
    }
}

package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;

import java.awt.*;
import java.awt.image.*;
import java.util.*;
import java.util.function.*;
import javax.swing.*;
import lombok.*;

/** The map's Icons panel: how icons show, and each kind of icon on or off by itself, under its group. Swing thread. */
@RequiredArgsConstructor
class IconPanel {
    final OuterFrameConfig config;
    /** Builds the panel again where it shows. */
    final Runnable changed;
    /** Writes a setting (the plugin's ConfigManager). */
    BiConsumer<String, Object> set = (key, value) -> { };
    /** Each group's kinds on the map, by name, with a picture to know them by. */
    final Map<Layer, Map<String, Supplier<BufferedImage>>> kinds = new EnumMap<>(Layer.class);
    /** Groups unfolded. */
    final Set<Layer> open = EnumSet.noneOf(Layer.class);

    /** Long icon names may increase the page height, but the panel always owns the available width. */
    static final class Page extends JPanel implements Scrollable {
        Page() {
            super(new BorderLayout());
        }

        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }

        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
            return 16;
        }

        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(16, visible.height - 16);
        }
    }

    void setData(MapData data) {
        kinds.clear();
        for (var poi : Poi.flatten(data.pois)) {
            for (var member : data.hidden.contains(poi) ? Collections.<Poi>emptyList() : poi.members()) {
                add(member.type.layer, member.toggle(), () -> {
                    var picture = PoiIcons.picture(member.picture);
                    return picture != null ? picture : PoiIcons.image(member.type, null, false, 15);
                });
            }
        }
        // A single kind can occur at thousands of locations. Look up each distinct element just once per row.
        var elements = new TreeMap<String, Set<Integer>>(String.CASE_INSENSITIVE_ORDER);
        for (var icon : data.icons) {
            add(icon.group, icon.toggle, () -> PoiIcons.image(icon.poi.type, null, false, 14));
            if (icon.element >= 0) {
                elements.computeIfAbsent(icon.toggle, key -> new LinkedHashSet<>()).add(icon.element);
            }
        }
        for (var group : kinds.values()) {
            group.replaceAll((name, fallback) -> {
                var ids = elements.get(name);
                if (ids == null) {
                    return fallback;
                }
                return () -> {
                    for (int id : ids) {
                        var sprite = GameIcons.element(id);
                        if (sprite != null) {
                            return sprite;
                        }
                    }
                    return fallback.get();
                };
            });
        }
        IconFilters.mergeDuplicates(kinds);
        if (selected != null && !kinds.containsKey(selected)) {
            reset();
        }
        open.retainAll(kinds.keySet());
        changed.run();
    }

    void add(Layer group, String name, Supplier<BufferedImage> picture) {
        kinds.computeIfAbsent(group, k -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER)).putIfAbsent(name, picture);
    }

    Set<String> off() {
        return IconFilters.hidden(config.iconsOff());
    }

    /** Built again by the plugin's iconsOff change, as the other map's panel is: not here too. */
    void save(Set<String> off) {
        off.remove("");
        set.accept("iconsOff", String.join("\n", off));
    }

    // The right index stays visible alongside its detail page. Side panels use an accordion.
    enum Mode { HORIZONTAL, SIDE, FULL }
    private Mode mode;
    private Layer selected;
    private Layer reveal;
    private boolean display;
    // The separate Display options page has one title, a spinner, a gap and five checks.
    private static final int OPTION_TITLE = 22, OPTION_SIZE = 26, OPTION_GAP = 4, OPTION_ROW = 20;
    private static final int OPTION_HEADER = OPTION_TITLE + OPTION_SIZE + OPTION_GAP;
    private static final int SINGLE_OPTIONS_HEIGHT = OPTION_HEADER + 5 * OPTION_ROW;
    private static final int TWO_COLUMNS_MIN = 280;

    private int lastWidth, lastHeight;
    private int page, pages;

    void reset() {
        selected = null;
        reveal = null;
        display = false;
        page = 0;
        pages = 1;
    }

    boolean detail() {
        return selected != null || display;
    }

    boolean showingList() {
        return selected != null;
    }

    boolean showingOptions() {
        return display;
    }

    void turn(int direction) {
        int next = Math.max(0, Math.min(pages - 1, page + direction));
        if (next != page) {
            page = next;
            changed.run();
        }
    }

    boolean needsLayout(int width, int height, Mode next) {
        return width != lastWidth || height != lastHeight || next != mode;
    }

    JComponent section(int width, int height, Mode next) {
        if (next == Mode.SIDE && mode != next && selected != null) {
            open.add(selected);
            Layer group = selected;
            reset();
            reveal = group;
        }
        if (next == Mode.SIDE) display = false;
        mode = next;
        lastWidth = width;
        lastHeight = height;
        if (mode == Mode.SIDE) return accordion(Math.max(1, width - 18));
        return categories(width, height);
    }

    /** Use as little terrain as possible while keeping the controls visible. */
    int preferredDetailWidth(int height, int room) {
        // MapScreen pads the detail page by six pixels vertically and seven horizontally,
        // with a two-pixel seam against the index.
        if (display) return height - 12 < SINGLE_OPTIONS_HEIGHT && room - 16 >= TWO_COLUMNS_MIN ? 360 : 218;
        if (selected == null) return 0;
        int rows = Math.max(1, (height - 40) / 21);
        int count = kinds.get(selected).size();
        return count <= rows ? 218 : count <= rows * 2 ? 382 : 560;
    }

    /** The host sizes this independently from the category index on its right. */
    JComponent details(int width, int height) {
        if (display) {
            // If a short client is also too narrow for a second column, tighten the rows.
            int cols = height < SINGLE_OPTIONS_HEIGHT && width >= TWO_COLUMNS_MIN ? 2 : 1;
            int singleRow = Math.max(16, Math.min(OPTION_ROW, (height - OPTION_HEADER) / 5));
            return options(cols, true, singleRow);
        }
        return selected == null ? null : groupPage(width, height);
    }

    private static JLabel caption(String text) {
        return GameSkin.caption(text, MapSidebar.GOLD, GameSkin.BOLD, SwingConstants.CENTER);
    }

    private static void fixedHeight(JComponent component, int h) {
        component.setPreferredSize(new Dimension(1, h));
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
        component.setMinimumSize(new Dimension(1, h));
    }

    private JComponent categories(int width, int height) {
        var panel = SearchResults.column();
        var off = off();
        // Keep the index stable when changing the active group. Short panels get two
        // columns of short names, tall panels have enough room for the counts too.
        int n = kinds.size();
        int cols = n <= 5 || height >= (n + 1) * 21 + n * 2 || width < 208 && height < 101 ? 1 : 2;
        int rows = Math.max(1, (n + cols - 1) / cols);
        int gap = height >= (rows + 1) * 25 ? 3 : height >= (rows + 1) * 21 ? 2 : 1;
        int title = cols == 1 && height >= (rows + 1) * 25 + 22 ? 22 : 0;
        int row = Math.max(16, Math.min(32, (height - title - rows * gap) / (rows + 1)));
        if (title > 0) {
            var heading = caption("Map Icons");
            heading.setAlignmentX(Component.LEFT_ALIGNMENT);
            fixedHeight(heading, title);
            panel.add(heading);
        }
        // The shortest windows scroll to Display options. Keep the final names legible
        // alongside the scrollbar as well as the separate checkbox.
        int usable = width - (title + (rows + 1) * row + rows * gap > height ? 18 : 0);
        int columnGap = usable < 228 ? 4 : 8;
        int widthPerCell = (usable - (cols - 1) * columnGap) / cols;
        var buttons = new JPanel(new GridLayout(0, cols, columnGap, gap)) {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (cols == 2) {
                    // Separate the left group's tick from the next group's arrow.
                    int x = getWidth() / 2;
                    g.setColor(MapSidebar.INK);
                    g.drawLine(x - 1, 0, x - 1, getHeight() - 1);
                    g.setColor(GameSkin.BRASS.darker().darker());
                    g.drawLine(x, 0, x, getHeight() - 1);
                }
            }
        };
        buttons.setOpaque(false);
        buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (Layer group : kinds.keySet()) {
            buttons.add(heading(group, off, widthPerCell));
        }
        if (kinds.isEmpty()) {
            buttons.add(GameSkin.caption("Loading map icons...", MapSidebar.PAPER, GameSkin.BODY, SwingConstants.CENTER));
        } else {
            while (buttons.getComponentCount() % cols != 0) buttons.add(new JLabel());
        }
        fixedHeight(buttons, rows * row + (rows - 1) * gap);
        panel.add(buttons);
        var settings = indexButton("Display options", display);
        settings.setToolTipText("Display options");
        settings.setAlignmentX(Component.LEFT_ALIGNMENT);
        settings.addActionListener(e -> {
            boolean show = !display;
            reset();
            display = show;
            changed.run();
        });
        fixedHeight(settings, row);
        SearchResults.add(panel, gap, settings);
        return panel;
    }

    private static MapSidebar.RuneButton indexButton(String text, boolean active) {
        var button = new MapSidebar.RuneButton(text, "BACK");
        button.setFont(GameSkin.BODY);
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setSelected(active);
        if (active) button.setForeground(MapSidebar.GOLD);
        return button;
    }

    private JComponent options(int cols, boolean separate, int singleRow) {
        var panel = SearchResults.column();
        if (separate) {
            var title = caption("Display options");
            title.setAlignmentX(Component.LEFT_ALIGNMENT);
            fixedHeight(title, OPTION_TITLE);
            panel.add(title);
        }
        var size = new JSpinner(new SpinnerNumberModel(Math.max(10, Math.min(40, config.iconSize())), 10, 40, 1));
        size.getAccessibleContext().setAccessibleName("Icon size");
        size.addChangeListener(e -> set.accept("iconSize", size.getValue()));
        var heading = SearchResults.panel(new BorderLayout(5, 0));
        if (!separate) heading.add(caption("Map key"), BorderLayout.WEST);
        heading.add(caption("Icon size"), BorderLayout.CENTER);
        heading.add(size, BorderLayout.EAST);
        fixedHeight(heading, OPTION_SIZE);
        panel.add(heading);
        var options = SearchResults.panel(new GridLayout(0, cols, 4, 0));
        options.add(check("Place names", "Show place labels", config.showLabels(), on -> set.accept("showLabels", on)));
        options.add(check("Quest status", PoiType.t("t26"), config.questStatus(), on -> set.accept("questStatus", on)));
        options.add(check("Hide completed", "Hide quest icons for finished quests", config.hideCompletedQuests(),
            on -> set.accept("hideCompletedQuests", on)));
        var locks = check("Locked icons in red", "Mark shortcuts and locations in red when you don't meet their requirements",
            config.markLocked(), on -> set.accept("markLocked", on));
        locks.setEnabled(!config.onlyUsable());
        if (!locks.isEnabled()) locks.setToolTipText("Turn off Usable only to see unavailable locations");
        options.add(locks);
        options.add(check("Usable only", PoiType.t("t28"), config.onlyUsable(), on -> set.accept("onlyUsable", on)));
        int rows = (options.getComponentCount() + cols - 1) / cols;
        fixedHeight(options, rows * (cols == 1 ? singleRow : 24));
        SearchResults.add(panel, OPTION_GAP, options);
        return panel;
    }

    private JComponent accordion(int width) {
        var panel = SearchResults.column();
        // Side panels share this space with every category in the same scrolling column.
        panel.add(options(width >= TWO_COLUMNS_MIN ? 2 : 1, false, OPTION_ROW));
        var off = off();
        for (Layer group : kinds.keySet()) {
            var row = heading(group, off, width);
            fixedHeight(row, 26);
            SearchResults.add(panel, 4, row);
            if (open.contains(group)) {
                SearchResults.add(panel, 2, entries(group, off, Math.max(1, width / 188), 0,
                    kinds.get(group).size(), 20));
            }
        }
        return panel;
    }

    /** The tick is a separate component. The title, its count and the arrow only navigate. */
    private JPanel heading(Layer group, Set<String> off, int width) {
        boolean inline = mode == Mode.SIDE;
        boolean folded = !open.contains(group);
        String tooltip = (inline ? (folded ? "Expand " : "Collapse ") : "Open ") + group.title;
        String count = !inline && width < 150 ? "" : " (" + kinds.get(group).size() + ")";
        String title = group == Layer.DUNGEONS ? "Dungeons & paths" : group.title;
        boolean compact = !inline && width < 111;
        var fold = inline ? new MapSidebar.RuneButton("", folded ? "NEXT" : "FLOOR_DOWN")
            : indexButton("", selected == group);
        fold.setFont(compact ? GameSkin.SMALL : GameSkin.BODY);
        fold.setHorizontalAlignment(SwingConstants.LEFT);
        FontMetrics fm = fold.getFontMetrics(fold.getFont());
        int room = width - 52;
        if (fm.stringWidth(title + count) > room) {
            if (group == Layer.DUNGEONS) title = "Dungeons";
            if (group == Layer.GAME_ICONS) title = "Other";
        }
        if (fm.stringWidth(title + count) > room) count = "";
        fold.setText(title + count);
        fold.setToolTipText(tooltip);
        fold.getAccessibleContext().setAccessibleName(tooltip);
        fold.addActionListener(e -> {
            if (inline) {
                if (!open.remove(group)) open.add(group);
                reveal = group;
            } else {
                boolean show = selected != group;
                reset();
                if (show) selected = group;
            }
            changed.run();
        });
        var row = new JPanel(new BorderLayout(compact ? 1 : 2, 0)) {
            @Override public void doLayout() {
                super.doLayout();
                if (inline && reveal == group && getHeight() > 0) {
                    JViewport viewport = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, this);
                    if (viewport != null && viewport.getHeight() > 0) {
                        // Reveal the heading and its first items on this layout pass, including after a resize.
                        int y = SwingUtilities.convertPoint(this, 0, 0, viewport.getView()).y;
                        int last = Math.max(0, viewport.getViewSize().height - viewport.getHeight());
                        viewport.setViewPosition(new Point(0, Math.min(last, Math.max(0, y - 3))));
                        reveal = null;
                    }
                }
            }
        };
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setOpaque(false);
        var box = bulk(group, off);
        if (compact) box.setPreferredSize(new Dimension(16, 16));
        row.add(box, inline ? BorderLayout.WEST : BorderLayout.EAST);
        row.add(fold, BorderLayout.CENTER);
        return row;
    }

    private JCheckBox bulk(Layer group, Set<String> off) {
        var names = kinds.get(group).keySet();
        int enabled = (int) names.stream().filter(name -> !off.contains(name)).count();
        String tip = "Toggle all " + group.title.toLowerCase(Locale.ROOT) + " (" + enabled + "/" + names.size() + " shown)";
        var all = check("", tip, enabled == names.size(), on -> {
            var now = off();
            if (on) names.forEach(now::remove);
            else now.addAll(names);
            save(now);
        });
        all.putClientProperty("mixed", enabled > 0 && enabled < names.size());
        all.getAccessibleContext().setAccessibleName(tip);
        all.setPreferredSize(new Dimension(18, 18));
        all.setBorder(BorderFactory.createEmptyBorder());
        all.setHorizontalAlignment(SwingConstants.CENTER);
        return all;
    }

    /** One category at a time. Page controls stay above the first row, even on short panels. */
    private JComponent groupPage(int width, int height) {
        Layer group = selected;
        var off = off();
        var panel = SearchResults.column();
        int total = kinds.get(group).size();
        int cols = Math.min(total, Math.max(1, width / 173));
        int available = Math.max(17, height - 28);
        int rows = Math.max(1, available / 17);
        // Add a column only when it removes a page and every name still fits at game scale.
        if (rows * cols < total) {
            FontMetrics fm = panel.getFontMetrics(GameSkin.BODY);
            int longest = kinds.get(group).keySet().stream().mapToInt(fm::stringWidth).max().orElse(0);
            int fit = (width + 5) / Math.max(148, longest + 45);
            int singlePage = (total + rows - 1) / rows;
            if (fit >= singlePage) cols = singlePage;
        }
        int capacity = rows * cols;
        pages = (total + capacity - 1) / capacity;
        page = Math.min(page, pages - 1);
        int start = page * capacity;
        int end = Math.min(total, start + capacity);
        int shown = (int) kinds.get(group).keySet().stream().filter(n -> !off.contains(n)).count();
        var header = SearchResults.panel(new BorderLayout(3, 0));
        // The index owns the group's single bulk checkbox, leaving just a title and pager here.
        int pagerWidth = 0;
        if (pages > 1) {
            var pager = SearchResults.panel(new BorderLayout(4, 0));
            pager.add(paging(-1), BorderLayout.WEST);
            pager.add(GameSkin.caption((page + 1) + " / " + pages, MapSidebar.PAPER, GameSkin.BODY, SwingConstants.CENTER),
                BorderLayout.CENTER);
            pager.add(paging(1), BorderLayout.EAST);
            header.add(pager, BorderLayout.EAST);
            pagerWidth = pager.getPreferredSize().width + 3;
        }
        String groupName = group == Layer.DUNGEONS ? "Dungeons & paths" : group.title;
        String tally = "  (" + shown + "/" + total + ")";
        var title = caption(groupName + tally);
        if (title.getPreferredSize().width > width - pagerWidth) {
            title.setText(groupName);
            if (title.getPreferredSize().width > width - pagerWidth) {
                if (group == Layer.DUNGEONS) title.setText("Dungeons");
                if (group == Layer.GAME_ICONS) title.setText("Other icons");
                title.setFont(GameSkin.BODY);
            }
        }
        if (pagerWidth > 0 && title.getPreferredSize().width + 2 * pagerWidth <= width) {
            header.add(Box.createHorizontalStrut(pagerWidth - 3), BorderLayout.WEST);
        }
        header.add(title, BorderLayout.CENTER);
        fixedHeight(header, 24);
        panel.add(header);
        int count = (end - start + cols - 1) / cols;
        int size = Math.min(23, available / Math.max(1, pages == 1 ? count : rows));
        SearchResults.add(panel, 3, entries(group, off, cols, start, end, size));
        return panel;
    }

    private JButton paging(int direction) {
        boolean next = direction > 0;
        var b = new MapSidebar.RuneButton("", next ? "NEXT" : "BACK");
        b.setToolTipText(next ? "Next page" : "Previous page");
        b.getAccessibleContext().setAccessibleName(b.getToolTipText());
        b.setEnabled(next ? page < pages - 1 : page > 0);
        b.setPreferredSize(new Dimension(28, 24));
        b.addActionListener(e -> turn(direction));
        return b;
    }

    private JPanel entries(Layer group, Set<String> off, int cols, int start, int end, int cellHeight) {
        var grid = SearchResults.panel(new GridLayout(0, cols, 5, 0));
        var items = new ArrayList<>(kinds.get(group).entrySet());
        for (int index = start; index < end; index++) {
            var entry = items.get(index);
            String name = entry.getKey();
            var image = entry.getValue().get();
            boolean wide = image.getWidth() >= image.getHeight();
            var picture = new ImageIcon(Math.max(image.getWidth(), image.getHeight()) > 14
                ? image.getScaledInstance(wide ? 14 : -1, wide ? -1 : 14, Image.SCALE_AREA_AVERAGING) : image);
            var box = check(name, "  " + name, !off.contains(name), on -> {
                var now = off();
                if (on) now.remove(name);
                else now.add(name);
                save(now);
            });
            // One hit area and one highlight cover the check, map symbol and name together.
            box.putClientProperty("keyPicture", picture);
            box.setForeground(MapSidebar.GOLD);
            box.setPreferredSize(new Dimension(100, cellHeight));
            box.setBorder(BorderFactory.createEmptyBorder());
            grid.add(box);
        }
        while (grid.getComponentCount() % cols != 0) grid.add(new JLabel());
        fixedHeight(grid, (grid.getComponentCount() / cols) * cellHeight);
        return grid;
    }

    /** Text from a downloaded map is always plain text. */
    static JCheckBox check(String text, String tip, boolean on, Consumer<Boolean> action) {
        var box = new JCheckBox((String) null, on);
        box.putClientProperty("html.disable", Boolean.TRUE);
        box.setText(text);
        box.setOpaque(false);
        box.setFocusable(false);
        box.setForeground(Floating.LIGHT);
        box.setToolTipText(tip);
        box.setAlignmentX(Component.LEFT_ALIGNMENT);
        box.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        box.addActionListener(e -> action.accept(box.isSelected()));
        return box;
    }
}

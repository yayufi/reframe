package com.outerframe.atlas;

import java.awt.*;
import java.awt.event.HierarchyEvent;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.FontManager;
import static java.awt.BorderLayout.*;
import static java.lang.Math.*;

/** Right column on landscape maps and fullscreen, bottom controls on side docks. */
final class MapSidebar extends JPanel {
    static final int RAIL = 22, FOOTER = 48, MIN_TERRAIN = 82;
    // Both portrait rows fold into the divider. The arrows stay on its right end.
    private static final int EDGE = 7, SIDE_GAP = 6, TOP_ROW = 30;
    private static final int RAIL_CLEAR = 112;
    // WindowButton sizes its corner arrows from the button height. Use one size for both docks.
    private static final int FOLDED_WIDTH = 34, FOLDED_HEIGHT = 33;
    private static final int ACTION_GAP = 4, WINDOW_SYMBOL_SPACE = 40;
    static final int COLUMN = 250, FULL_COLUMN = 280, BUTTONS = 214;
    static final Color GOLD = GameSkin.ORANGE, INK = new Color(0x201b16), BRONZE = new Color(0x897b64);
    static final Color PAPER = GameSkin.WHITE, SHADE = new Color(0x493e33);
    static final Font LABEL = FontManager.getRunescapeBoldFont();
    static final TexturePaint STONE = GameSkin.PANEL;

    final MapScreen screen;
    final MapView view;
    final Rail rail = new Rail();
    final JPanel body = new JPanel(new BorderLayout());
    final Tools tools = new Tools();
    final Timer clock = new Timer(240, e -> sync());
    final RuneButton center, icons, zoomIn, zoomOut, up, down, region;
    final WindowButton window;
    final FloorButton floor = new FloorButton();
    final JPanel recenter, search, level;
    boolean expanded, vertical;
    boolean openedFromRail;
    Floating active;

    MapSidebar(MapScreen screen) {
        super(null);
        this.screen = screen;
        view = screen.view;
        setOpaque(true);
        setBackground(INK);
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(3, 4, 3, 4));

        zoomOut = action("", "MINUS", "Zoom out", () -> view.zoomBy(-1));
        zoomIn = action("", "PLUS", "Zoom in", () -> view.zoomBy(1));
        view.centerAction = () -> {
            screen.search.setText("");
            screen.clearSearch();
            releaseSearch();
            view.centerOnPlayer();
            view.repaint();
        };
        center = action("Center Map", "CENTRE", "Return to your character and resume tracking", view.centerAction);
        center.setForeground(PAPER);
        recenter = row(null, center, paired(zoomOut, zoomIn));
        region = action("", "DROP", "Quick search", this::chooseMap);

        screen.search.setFont(FontManager.getRunescapeFont());
        screen.search.setForeground(PAPER);
        screen.search.setCaretColor(GOLD);
        screen.search.setBackground(GameSkin.FIELD);
        screen.search.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(0x1b1612), 2),
            new EmptyBorder(0, 4 + HintField.GLYPH_SPACE, 0, 1 + HintField.GLYPH_SPACE)));
        screen.search.putClientProperty("html.disable", true);
        search = row(null, screen.search, region);

        down = action("", "FLOOR_DOWN", "Floor down", () -> view.choosePlane(view.plane - 1));
        up = action("", "FLOOR_UP", "Floor up", () -> view.choosePlane(view.plane + 1));
        floor.addActionListener(e -> {
            // The player can change floors between a refresh and a click.
            var at = view.shown(view.player());
            if (at != null) view.choosePlane(at.getPlane());
            sync();
        });
        level = row(null, floor, paired(down, up));
        icons = new Drawer();
        icons.addActionListener(e -> {
            if (showingIcons()) screen.backFromIcons();
            else screen.showIcons(true);
        });
        window = new WindowButton();
        window.addActionListener(e -> {
            BigWindow host = view.windowControls;
            if (host == null) return;
            switch (windowAction()) {
                case EXPAND:
                    host.expandFromPanel();
                    break;
                case FULL:
                    host.expand();
                    break;
                case EXIT:
                case RESTORE:
                    host.escape();
                    break;
            }
        });

        tools.add(recenter);
        tools.add(level);
        tools.add(search);
        // One persistent tab for both modes, in screen coordinates.
        screen.add(icons);
        body.add(tools, CENTER);
        add(body);
        add(rail);
        rail.addActionListener(e -> setExpanded(!expanded));
        setExpanded(false);
        // Only the visible tools need live labels.
        tools.addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (tools.isShowing()) {
                    sync();
                    clock.start();
                } else {
                    clock.stop();
                }
            }
        });
    }

    void sync() {
        String name = view.map == null ? "" : view.map.name;
        region.setToolTipText(name.isEmpty() ? "Quick search" : "Quick search  /  " + name);
        down.setEnabled(view.plane > 0);
        up.setEnabled(view.plane < 3);
        var here = view.shown(view.player());
        floor.updateFloor(view.plane, here == null ? -1 : here.getPlane());
        zoomIn.setEnabled(view.targetZoom < MapView.MAX_ZOOM);
        zoomOut.setEnabled(view.targetZoom > view.minZoom());
        var player = view.player();
        String location = player == null ? "" : " (" + player.getX() + ", " + player.getY() + ")";
        center.setToolTipText("Center on your character" + location + " and resume tracking."
            + (view.router == null ? "" : " Shift-click the map to set or clear a route."));
        updateStatus(name, player == null ? "" : "You   " + player.getX() + ", " + player.getY());
    }

    private void chooseMap() {
        screen.typing.stop();
        if (screen.resultsShown()) screen.results.setVisible(false);
        screen.showMapPicker();
    }

    RuneButton action(String text, String glyph, String tooltip, Runnable action) {
        RuneButton button = new RuneButton(text, glyph);
        button.setToolTipText(tooltip);
        button.getAccessibleContext().setAccessibleName(tooltip);
        button.addActionListener(e -> {
            action.run();
            sync();
        });
        return button;
    }

    static JPanel paired(JButton first, JButton second) {
        var pair = new JPanel(new GridLayout(1, 2, 3, 0));
        pair.setOpaque(false);
        pair.add(first);
        pair.add(second);
        return pair;
    }

    static JPanel row(JComponent left, JComponent centre, JComponent right) {
        JPanel p = new JPanel(new BorderLayout(3, 0));
        p.setOpaque(false);
        if (left != null) {
            p.add(left, WEST);
        }
        p.add(centre, CENTER);
        if (right != null) {
            p.add(right, EAST);
        }
        return p;
    }

    /** Background search results and route recalculations must never open a hidden panel. */
    void showPage(Floating page, boolean open, boolean bringUp) {
        page.setVisible(open);
        if (open && bringUp) {
            select(page);
        } else if (!open && active == page) {
            boolean returnToMap = openedFromRail || !expanded;
            select(null);
            if (returnToMap) {
                setExpanded(false);
            }
        }
    }

    void select(Floating page) {
        if (page != null && !page.isVisible()) {
            return;
        }
        if (active == null && page != null) {
            openedFromRail = !expanded;
        }
        if (active != page) {
            body.removeAll();
            active = page;
            body.add(page == null ? tools : page, CENTER);
            if (page != null) {
                releaseSearch();
            }
        }
        setExpanded(true);
    }

    void releaseSearch() {
        screen.typing.stop();
        if (screen.resultsShown()) {
            screen.results.setVisible(false);
        }
        if (view.windowControls != null) {
            SwingUtilities.invokeLater(view.windowControls::giveKeysBack);
        }
    }

    void setExpanded(boolean open) {
        expanded = open;
        view.controlsFolded = !open;
        body.setVisible(open);
        if (!open) {
            releaseSearch();
        } else if (active == null) {
            sync();
        }
        rail.setToolTipText(open ? "Fold map controls" : "Open map controls");
        rail.getAccessibleContext().setAccessibleName(rail.getToolTipText());
        revalidate();
        screen.revalidate();
        screen.repaint();
    }

    private boolean showingIcons() {
        return active != null && active == screen.iconsFloat;
    }

    private boolean large() {
        return view.windowControls != null && view.windowControls.maximised && !view.windowControls.floating;
    }

    int footerHeight() {
        if (vertical) return FOOTER;
        int room = screen.getHeight();
        return min(large() ? 238 : 46, max(30, room - 324));
    }

    private String mapTitle = "", coordinates = "", tip = "";

    private void updateStatus(String name, String position) {
        String newTip = view.canAscend() ? "Right-click to go up"
            : view.router == null ? "" : view.routeClear == null
                ? "Shift-click to set route" : "Shift-click to clear route";
        if (!mapTitle.equals(name) || !coordinates.equals(position) || !tip.equals(newTip)) {
            tip = newTip;
            mapTitle = name;
            coordinates = position;
            repaint();
        }
    }

    private int lineGap() {
        return screen.getHeight() < 220 ? 3 : 4;
    }

    private int lineHeight() {
        if (vertical) return TOP_ROW;
        return min(30, max(22, (screen.getHeight() - 56 - 3 * lineGap()) / 4));
    }

    private int rowsHeight() {
        return vertical ? TOP_ROW + SIDE_GAP : 10 + 4 * lineHeight() + 3 * lineGap();
    }

    private int rowWidth() {
        // Reserve room for the icon tab and the full expand action even at 320 px outside width.
        if (vertical) return min(BUTTONS, max(150, (getWidth() - 2 * EDGE - SIDE_GAP + 1) / 2));
        return max(0, min(BUTTONS, getWidth() - RAIL - 2 * EDGE));
    }

    private int rowX() {
        if (vertical) return getWidth() - rowWidth() - EDGE;
        return (getWidth() + RAIL - rowWidth()) / 2;
    }

    private int leftWidth() {
        return max(0, min(BUTTONS, rowX() - SIDE_GAP - EDGE));
    }

    private int leftX() {
        return rowX() - SIDE_GAP - leftWidth();
    }

    private boolean sideTools() {
        return vertical && expanded && active == null;
    }

    /** Clear route shares the divider when folded or when search needs the extra width. */
    private boolean clearInRail() {
        return vertical && screen.clearRoute.isVisible() && (!expanded || active == null && leftX() - 2 * EDGE < 105);
    }

    int filterTop() {
        if (vertical) return screen.minimize.isVisible() ? DockButton.SIZE : 0;
        return 5 + lineHeight() + lineGap();
    }

    int filterBottom() {
        if (!window.isVisible() && !screen.clearRoute.isVisible()) return 4;
        return vertical ? FOOTER : footerHeight() + 8;
    }

    /** All controls use the space outside the terrain. Clear never moves the map's center. */
    void placeWindow() {
        boolean big = large(), route = screen.clearRoute.isVisible();
        int w = screen.getWidth(), h = screen.getHeight();
        int width, height, x, y;
        int clearWidth = 0, clearX = 0, clearY = 0, clearHeight = 0;
        Font font = actionFont();
        if (vertical && !expanded) {
            width = FOLDED_WIDTH;
            height = FOLDED_HEIGHT;
            x = w - width;
            y = h - height;
            clearWidth = RAIL_CLEAR;
            clearY = y;
            clearHeight = height;
        } else if (vertical) {
            height = FOOTER - 12;
            // Keep the same click target in both directions. Leave a usable Icons button.
            FontMetrics fm = getFontMetrics(font);
            int expand = fm.stringWidth(WindowAction.EXPAND.text) + WINDOW_SYMBOL_SPACE;
            int back = fm.stringWidth(WindowAction.EXIT.text) + WINDOW_SYMBOL_SPACE;
            width = max(expand, min(back, rowWidth() - ACTION_GAP - 44));
            int iconWidth = rowWidth() - ACTION_GAP - width;
            x = w - EDGE - width;
            y = h - height - 6;
            icons.setBounds(rowX(), y, iconWidth, height);
            if (clearInRail()) {
                clearWidth = RAIL_CLEAR;
                clearY = getY();
                clearHeight = RAIL;
            } else {
                int limit = sideTools() ? leftX() : rowX();
                clearWidth = min(124, max(0, limit - 2 * EDGE));
                clearX = limit - EDGE - clearWidth;
                clearY = y;
                clearHeight = height;
            }
        } else if (!expanded) {
            width = getWidth() - 4;
            height = FOLDED_HEIGHT;
            x = w - width - 2;
            y = h - height - 3;
            clearWidth = width;
            clearX = x;
            clearY = screen.closeCorner.isVisible() ? 38 : 3;
            clearHeight = 31;
        } else if (showingIcons()) {
            height = footerHeight();
            int room = getWidth() - RAIL - 14;
            clearWidth = min(100, room - 5 - (big ? 136 : 108));
            width = min(big ? 244 : rowWidth(), room - (route ? clearWidth + 5 : 0));
            x = w - (getWidth() - RAIL - width - (route ? clearWidth + 5 : 0)) / 2 - width;
            y = h - height - 5;
            clearX = x - clearWidth - 5;
            clearY = y;
            clearHeight = min(height, 38);
        } else if (active != null) {
            height = 34;
            int room = getWidth() - RAIL - 12;
            clearWidth = min(86, room - 114);
            width = min(174, room - (route ? clearWidth + 4 : 0));
            x = w - width - 6;
            y = h - height - 3;
            clearX = x - clearWidth - 4;
            clearY = y;
            clearHeight = height;
        } else {
            int free = h - rowsHeight() - 8;
            int available = getWidth() - RAIL - 14;
            width = big ? min(244, available) : rowWidth();
            int start = getX() + (getWidth() + RAIL - width) / 2;
            clearWidth = rowWidth();
            clearX = getX() + rowX();
            clearY = rowsHeight() + 1;
            clearHeight = 30;
            if (route && free < 78) {
                // A shallow panel has room for a single row below search.
                clearWidth = max(36, min(92, width - 5 - (big ? 140 : 108)));
                clearX = start;
                width -= clearWidth + 5;
                height = min(42, free);
                clearY = h - height - 5;
                clearHeight = height;
            } else {
                height = min(big ? 238 : 56, free - (route ? 36 : 0));
            }
            x = start + (route && free < 78 ? clearWidth + 5 : 0);
            y = h - height - 5;
        }
        if (!window.isVisible()) {
            // Folded controls and status text use the button's top as their lower edge.
            // Give them the full height and leave no invisible hit target.
            window.setBounds(0, h, 0, 0);
        } else if (screen.inlineColumn > 0) {
            // Align the compact controls with each other on the inventory column.
            width = height = FloatingMapPane.BUTTON;
            x = w - width - FloatingMapPane.INSET;
            y = h - height - FloatingMapPane.INSET;
        }
        if (window.isVisible()) {
            window.describe(windowAction(), width, font, true);
            window.setBounds(x, y, max(0, width), max(0, height));
        }
        if (route) {
            screen.clearRoute.setText(clearWidth >= 105 ? "Clear route" : clearWidth >= 67 ? "Clear" : "");
            screen.clearRoute.setBounds(clearX, clearY, clearWidth, clearHeight);
        } else {
            screen.clearRoute.setBounds(0, 0, 0, 0);
        }
    }

    private WindowAction windowAction() {
        if (large()) return WindowAction.RESTORE;
        if (screen.detached) return WindowAction.EXIT;
        // The single-window layout puts the corner controls in this column.
        if (view.windowControls != null && view.windowControls.floating) return WindowAction.FULL;
        return screen.config.fullScreenDefault() ? WindowAction.FULL : WindowAction.EXPAND;
    }

    private Font actionFont() {
        if (!vertical) return LABEL;
        FontMetrics bold = getFontMetrics(LABEL);
        int needed = bold.stringWidth("Icons") + 8 + ACTION_GAP
            + bold.stringWidth(WindowAction.EXPAND.text) + WINDOW_SYMBOL_SPACE;
        return rowWidth() >= needed ? LABEL : GameSkin.BODY;
    }

    @Override public Dimension getPreferredSize() {
        int w = screen.getWidth(), h = screen.getHeight();
        if (expanded && showingIcons()) return new Dimension(vertical ? w : controlWidth(), h);
        if (vertical) {
            if (!expanded) return new Dimension(w, FOLDED_HEIGHT);
            int content = active == null ? rowsHeight()
                : min(630, max(0, h - FOOTER - RAIL - 60));
            return new Dimension(w, RAIL + content + FOOTER);
        }
        int width = !expanded ? FOLDED_WIDTH + 4 : active == null ? controlWidth() : RAIL + MapScreen.FLOATING_WIDTH;
        return new Dimension(min(max(0, w - MIN_TERRAIN), width), h);
    }

    /** Switching to the category list never shifts the right panel or the return tab. */
    int controlWidth() {
        int width = screen.inlineColumn > 0 ? screen.inlineColumn : large() ? FULL_COLUMN : COLUMN;
        return min(max(0, screen.getWidth() - MIN_TERRAIN), width);
    }

    @Override public void doLayout() {
        int w = getWidth(), h = getHeight();
        boolean filters = expanded && showingIcons();
        boolean tab = expanded && (vertical || active == null || filters);
        icons.setVisible(tab);
        if (!tab) icons.setBounds(0, 0, 0, 0);
        icons.setFont(actionFont());
        FontMetrics fm = icons.getFontMetrics(icons.getFont());
        boolean shortBack = vertical && icons.getWidth() < fm.stringWidth("Back to Map") + 8;
        String caption = filters ? (shortBack ? "Back" : "Back to Map") : (vertical ? "Icons" : "Map Icons");
        // A narrow side dock keeps the same four-square button beside Expand Map.
        boolean symbolOnly = vertical && !filters && icons.getWidth() < fm.stringWidth(caption) + 30;
        icons.setText(symbolOnly ? "" : caption);
        icons.glyph = filters ? null : "KEY";
        String tip = filters ? "Back to Map" : vertical ? "Map Icons" : "Open map icon categories";
        icons.setToolTipText(tip);
        icons.getAccessibleContext().setAccessibleName(tip);
        boolean hasClose = screen.closeCorner.isVisible();
        if (hasClose) {
            int size = FloatingMapPane.BUTTON;
            int gap = FloatingMapPane.INSET;
            screen.closeCorner.setBounds(getX() + w - size - gap, gap, size, size);
        }
        if (tab && !vertical) {
            int span = hasClose ? min(rowWidth(), screen.closeCorner.getX() - getX() - rowX() - 4) : rowWidth();
            icons.setBounds(getX() + rowX(), 5, span, lineHeight());
        }
        rail.setVisible(!vertical || !filters);
        if (filters) {
            int inset = vertical ? 0 : RAIL;
            body.setBounds(inset, filterTop(), w - inset, max(0, h - filterTop() - filterBottom()));
            rail.setBounds(0, 0, inset, h);
        } else if (vertical) {
            int start = clearInRail() ? RAIL_CLEAR : 0;
            int end = expanded || !window.isVisible() ? w : w - FOLDED_WIDTH;
            int divider = expanded ? RAIL : FOLDED_HEIGHT;
            rail.setBounds(start, 0, end - start, divider);
            body.setBounds(0, divider, w, max(0, h - divider - (active == null ? 0 : FOOTER)));
        } else if (!expanded) {
            int y = (screen.clearRoute.isVisible() ? 37 : 0) + (hasClose ? 38 : 0);
            rail.setBounds((w - RAIL) / 2, y, RAIL, max(0, window.getY() - y - 3));
        } else {
            int limit = active == null ? rowsHeight() : window.getY() - 2;
            body.setBounds(RAIL, 0, max(0, w - RAIL), max(0, limit));
            rail.setBounds(0, 0, RAIL, h);
        }
    }

    /** Show the map name and coordinates only when there is room. */
    private void status(Graphics2D g) {
        if (!expanded || active != null) return;
        int span = vertical ? leftX() - 10 : rowWidth();
        int x = vertical ? leftX() / 2 : (getWidth() + RAIL) / 2;
        int start = vertical ? RAIL + 6 : rowsHeight() + (screen.clearRoute.isVisible() ? 34 : 0);
        int end = vertical ? getHeight() - 6 : window.getY();
        if (vertical && screen.clearRoute.isVisible() && !clearInRail()) end = start + TOP_ROW;
        int room = end - start;
        if (room < 29 || span < 72) return;
        boolean hint = !tip.isEmpty() && room >= 70
            && g.getFontMetrics(GameSkin.BODY).stringWidth(tip) <= span;
        int y = start + room / 2 - (hint ? 10 : 0);
        boolean title = room >= 47 && !mapTitle.isEmpty() && g.getFontMetrics(LABEL).stringWidth(mapTitle) <= span;
        if (title) {
            g.setFont(LABEL);
            label(g, mapTitle, x - g.getFontMetrics().stringWidth(mapTitle) / 2, y - 10, GOLD);
        }
        g.setFont(GameSkin.BODY);
        int length = g.getFontMetrics().stringWidth(coordinates);
        if (length <= span) label(g, coordinates, x - length / 2, y + (title ? 10 : 0), PAPER);
        if (hint) label(g, tip, x - g.getFontMetrics().stringWidth(tip) / 2, y + (title ? 30 : 20), GOLD);
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setPaint(STONE);
        g.fillRect(0, 0, getWidth(), getHeight());
        status(g);
        g.dispose();
    }

    static void decorate(JPopupMenu menu) {
        menu.setBackground(SHADE);
        menu.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(INK),
            BorderFactory.createLineBorder(BRONZE)));
        for (Component c : menu.getComponents()) {
            if (c instanceof JSeparator) {
                JSeparator line = (JSeparator) c;
                line.setForeground(INK);
                line.setBackground(BRONZE);
            }
            if (c instanceof JMenuItem) {
                JMenuItem item = (JMenuItem) c;
                GameSkin.styleMenuItem(item);
                if (item instanceof JMenu) {
                    decorate(((JMenu) item).getPopupMenu());
                }
            }
        }
    }

    /** Reposition the same Swing controls without detaching a focused search field on resize. */
    final class Tools extends JPanel {
        Tools() {
            super(null);
            setOpaque(false);
        }

        @Override public void doLayout() {
            int w = rowWidth();
            int left = rowX() - (vertical ? 0 : RAIL) - 4;
            int row = lineHeight(), step = row + lineGap(), y = vertical ? 3 : 2 + step;
            int navigationWidth = vertical ? leftWidth() : w;
            // Reserve the return label even on the narrowest panel. Keep both pairs aligned.
            FontMetrics metrics = floor.getFontMetrics(GameSkin.BODY);
            int minLabel = metrics.stringWidth("Floor 2") + metrics.stringWidth("My floor") + 30;
            int size = max(23, min(min(34, row), (navigationWidth - minLabel - 6) / 2));
            int title = center.getFontMetrics(LABEL).stringWidth(center.getText()) + 8;
            int captionWidth = navigationWidth - 2 * size - 6;
            center.setFont(captionWidth < title ? GameSkin.BODY : LABEL);
            center.glyph = captionWidth >= title + 22 ? "CENTRE" : null;
            if (zoomOut.getPreferredSize().width != size) {
                for (var control : new JButton[]{zoomOut, zoomIn, up, down, region}) {
                    control.setPreferredSize(new Dimension(size, size));
                }
            }
            if (vertical) {
                // Navigation stays together on the left. Search spans both actions on the right.
                int first = leftX() - 4;
                recenter.setBounds(first, y, navigationWidth, row);
                level.setBounds(first, y + row + SIDE_GAP, navigationWidth, FOOTER - 12);
                search.setBounds(left, y, w, row);
            } else {
                recenter.setBounds(left, y, w, row);
                level.setBounds(left, y + step, w, row);
                search.setBounds(left, y + 2 * step, w, row);
            }
        }
    }

    private static void rose(Graphics2D g, int x, int y) {
        g.setColor(new Color(0x180f09));
        g.fillOval(x - 8, y - 8, 16, 16);
        g.setColor(BRONZE);
        g.drawOval(x - 7, y - 7, 14, 14);
        g.drawLine(x - 8, y, x + 8, y);
        g.drawLine(x, y - 8, x, y + 8);
        g.setColor(new Color(0xe8714d));
        g.fillPolygon(new int[]{x - 3, x + 1, x + 4}, new int[]{y + 2, y - 3, y - 7}, 3);
        g.setColor(PAPER);
        g.fillPolygon(new int[]{x - 3, x + 2, x - 4}, new int[]{y + 1, y - 1, y + 7}, 3);
        g.setColor(GOLD);
        g.fillRect(x - 1, y - 1, 3, 3);
    }

    final class Rail extends JButton {
        Rail() {
            setFocusable(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setPreferredSize(new Dimension(RAIL, 0));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            boolean bottom = vertical;
            if (bottom) {
                g.translate(getWidth(), 0);
                g.rotate(Math.PI / 2);
            }
            int h = bottom ? getWidth() : getHeight();
            int thickness = bottom ? getHeight() : getWidth();
            int x = thickness / 2;
            // The rotated origin is the rail's right edge. Center on the entire dock.
            int y = bottom ? getX() + h - MapSidebar.this.getWidth() / 2 : h / 2;
            boolean hot = getModel().isRollover();
            g.setPaint(STONE);
            g.fillRect(0, 0, thickness, h);
            g.setColor(INK);
            g.fillRect(0, 0, 2, h);
            g.fillRect(thickness - 2, 0, 2, h);
            g.setColor(BRONZE);
            g.drawLine(2, 0, 2, h);
            g.drawLine(thickness - 3, 0, thickness - 3, h);
            // Anchor to the full divider. Swing clips any rivet covered by a button.
            // On a portrait dock the rotated axis runs from right to left.
            int span = bottom ? MapSidebar.this.getWidth() : MapSidebar.this.getHeight();
            int origin = bottom ? getX() + h - span : -getY();
            DockButton.rivet(g, x, origin + 8);
            DockButton.rivet(g, x, origin + span - 9);
            g.setColor(INK);
            g.fillRoundRect(x - RAIL / 2 + 1, y - 26, RAIL - 2, 52, 7, 7);
            g.setColor(hot ? GOLD : BRONZE);
            g.drawRoundRect(x - RAIL / 2 + 1, y - 26, RAIL - 3, 51, 7, 7);
            rose(g, x, y - 12);
            chevrons(g, x, y + 10, expanded ? 1 : -1, false, 1, hot);
            g.dispose();
        }
    }

    /** Draw the single rail arrow in the correct direction. */
    static void chevrons(Graphics2D source, int x, int y, int direction, boolean vertical, int count, boolean hot) {
        Graphics2D g = (Graphics2D) source.create();
        g.translate(x, y);
        if (vertical) {
            g.rotate(Math.PI / 2);
        }
        g.setColor(hot ? Color.YELLOW : GOLD);
        for (int i = 0; i < count; i++) {
            int at = i * 7 - (count - 1) * 3;
            for (int t = -1; t <= 1; t++) {
                g.drawLine(at - 3 * direction + t, -6, at + 2 * direction + t, 0);
                g.drawLine(at - 3 * direction + t, 6, at + 2 * direction + t, 0);
            }
        }
        g.dispose();
    }

    /** The return tab and the icon tab occupy the same edge of the panel. */
    final class Drawer extends RuneButton {
        Drawer() {
            super("Map Icons", "KEY");
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            int w = getWidth(), h = getHeight(), y = h / 2;
            boolean hot = getModel().isRollover() || getModel().isPressed();
            GameSkin.drawer(g, w, h, hot);
            g.setFont(getFont());
            int text = g.getFontMetrics().stringWidth(getText());
            boolean key = glyph != null && (vertical || text + 30 <= w);
            int keySpace = text == 0 ? 12 : 21;
            int x = (w - text - (key ? keySpace : 0)) / 2;
            if (key) {
                g.setColor(GOLD);
                g.fillRect(x, y - 6, 5, 5);
                g.fillRect(x + 7, y + 1, 5, 5);
                g.setColor(PAPER);
                g.fillRect(x, y + 1, 5, 5);
                g.fillRect(x + 7, y - 6, 5, 5);
                x += 21;
            }
            label(g, getText(), x, y, hot ? GOLD : PAPER);
            g.dispose();
        }
    }

    static void label(Graphics2D g, String text, int x, int middle, Color color) {
        GameSkin.text(g, text, x, middle, color);
    }

    /** Only show a return action when the map is on a different level. */
    static final class FloorButton extends RuneButton {
        private int shown = -1, mine = -1;

        FloorButton() {
            super("", null);
            updateFloor(0, -1);
        }

        void updateFloor(int level, int player) {
            if (level == shown && player == mine) return;
            shown = level;
            mine = player;
            boolean back = mine >= 0 && mine != shown;
            setEnabled(mine >= 0);
            setCursor(Cursor.getPredefinedCursor(back ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            setText(mine == shown ? "My floor (" + shown + ")" : "Floor " + shown);
            String tip = mine < 0 ? "Your floor is unavailable"
                : back ? "Return to your floor (" + mine + ") without moving or zooming the map"
                : "You are on this floor. Use the arrows to view another level.";
            setToolTipText(tip);
            getAccessibleContext().setAccessibleName(getText() + ". " + tip);
            repaint();
        }

        @Override protected void paintComponent(Graphics graphics) {
            if (mine < 0) {
                super.paintComponent(graphics);
                return;
            }
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                boolean back = mine != shown;
                boolean hot = back && getModel().isRollover();
                boolean pressed = back && getModel().isPressed();
                int w = getWidth(), h = getHeight(), y = h / 2 + (pressed ? 1 : 0);
                GameSkin.button(g, w, h, false, hot, pressed, true);
                GameSkin.crisp(g);
                g.setFont(LABEL);
                String status = getText(), action = "My floor";
                if (!back) {
                    if (g.getFontMetrics().stringWidth(status) + 8 > w) g.setFont(GameSkin.BODY);
                    label(g, status, (w - g.getFontMetrics().stringWidth(status)) / 2, y, PAPER);
                    return;
                }
                int middle = 24;
                if (g.getFontMetrics().stringWidth(status + action) + middle + 10 > w) {
                    g.setFont(GameSkin.BODY);
                    middle = 20;
                }
                FontMetrics fm = g.getFontMetrics();
                if (fm.stringWidth(status) + fm.stringWidth(action) + middle + 8 > w) {
                    // The viewed level, return arrow and destination remain legible at minimum width.
                    status = Integer.toString(shown);
                    middle = 17;
                }
                int left = fm.stringWidth(status);
                int x = (w - left - middle - fm.stringWidth(action)) / 2;
                label(g, status, x, y, PAPER);
                label(g, action, x + left + middle, y, hot ? Color.YELLOW : GOLD);
                // Pixel-art bent return arrow between the viewed level and the one-click action.
                g.translate(x + left + middle / 2, y);
                for (int shadow = 1; shadow >= 0; shadow--) {
                    g.setColor(shadow == 1 ? GameSkin.EDGE : hot ? GameSkin.LIT : GameSkin.BRASS);
                    g.fillRect(4 + shadow, -5 + shadow, 3, 8);
                    g.fillRect(-3 + shadow, 1 + shadow, 10, 3);
                    for (int i = -4; i <= 4; i++) {
                        g.fillRect(-7 + Math.abs(i) + shadow, 2 + i + shadow, 5 - Math.abs(i), 1);
                    }
                }
            } finally {
                g.dispose();
            }
        }
    }

    enum WindowAction {
        EXPAND("Expand Map", false),
        FULL("Fullscreen", false),
        EXIT("Back to Dock", true),
        RESTORE("Exit Fullscreen", true);

        final String text;
        final boolean closes;

        WindowAction(String text, boolean closes) {
            this.text = text;
            this.closes = closes;
        }
    }

    /** Paired expand and restore actions use the same stone face and opposite corner brackets. */
    static final class WindowButton extends RuneButton {
        WindowButton() {
            super("", "ENLARGE");
        }

        void describe(WindowAction action, int width, Font font, boolean preferSymbol) {
            setFont(font);
            FontMetrics fm = getFontMetrics(font);
            String label = action == WindowAction.EXIT && width < fm.stringWidth(action.text) + WINDOW_SYMBOL_SPACE
                ? "Back" : action.text;
            int textWidth = fm.stringWidth(label);
            boolean caption = width >= textWidth + (action.closes && preferSymbol ? 34 : 8);
            boolean symbol = !caption || preferSymbol && width >= textWidth + 34;
            glyph = symbol ? (action.closes ? "RESTORE" : "ENLARGE") : null;
            setText(caption ? label : "");
            String tip = action.text + (action.closes ? " (Esc)" : "");
            setToolTipText(tip);
            getAccessibleContext().setAccessibleName(tip);
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            int w = getWidth(), h = getHeight();
            boolean back = "RESTORE".equals(glyph), hot = getModel().isRollover();
            boolean pressed = getModel().isPressed();
            GameSkin.button(g, w, h, false, hot, pressed, isEnabled());
            int x = w / 2, y = h / 2 + (pressed ? 1 : 0);
            boolean caption = !getText().isEmpty();
            if (glyph == null && caption) {
                g.setFont(getFont());
                label(g, getText(), x - g.getFontMetrics().stringWidth(getText()) / 2, y, PAPER);
                g.dispose();
                return;
            }
            if (back && caption && h >= 78 && w >= 130) {
                g.setFont(LABEL);
                label(g, getText(), x - g.getFontMetrics().stringWidth(getText()) / 2, y, PAPER);
                int extent = min(w, h);
                int inset = max(8, min(20, extent / 11));
                int length = min(32, extent / 6);
                GameSkin.windowCorners(g, inset, inset + (pressed ? 1 : 0),
                    w - 2 * inset, h - 2 * inset, length, true, hot);
                g.dispose();
                return;
            }
            if (caption) {
                g.setFont(getFont());
                int textWidth = g.getFontMetrics().stringWidth(getText());
                int start = (w - textWidth - 30) / 2;
                label(g, getText(), start + 30, y, PAPER);
                x = start + 11;
            }
            int length = max(5, min(7, h / 2 - 6));
            int span = 2 * length + 6;
            GameSkin.windowCorners(g, x - span / 2, y - span / 2, span, span, length, back, hot);
            g.dispose();
        }
    }

    /** Local game-style controls. The native Swing button model owns all input. */
    static class RuneButton extends JButton {
        String glyph;

        RuneButton(String text, String glyph) {
            super(text);
            putClientProperty("html.disable", true);
            this.glyph = glyph;
            setPreferredSize(new Dimension(30, 26));
            setFont(LABEL);
            setFocusable(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setForeground(PAPER);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            boolean pressed = getModel().isPressed() || isSelected(), hot = getModel().isRollover() && isEnabled();
            int w = getWidth(), h = getHeight();
            boolean drop = "DROP".equals(glyph);
            if (drop) {
                GameSkin.dropdown(g, w, h, hot, pressed);
            } else {
                GameSkin.button(g, w, h, "CLOSE".equals(glyph), hot, pressed, isEnabled());
            }
            Color front = !isEnabled() ? GameSkin.UNAVAILABLE : hot ? Color.YELLOW : getForeground();
            GameSkin.crisp(g);
            int y = h / 2 + (getModel().isPressed() ? 1 : 0);
            if (getIcon() != null) {
                getIcon().paintIcon(this, g, (w - getIcon().getIconWidth()) / 2, y - getIcon().getIconHeight() / 2);
            } else {
                String label = getText();
                g.setFont(getFont());
                FontMetrics fm = g.getFontMetrics();
                boolean narrow = "BACK".equals(glyph) && w < 90;
                int extra = glyph == null || label.isEmpty() ? 0 : drop ? 27 : narrow ? 16 : 22;
                if (!label.isEmpty() && fm.stringWidth(label) > w - extra - 8) {
                    while (!label.isEmpty() && fm.stringWidth(label + "...") > w - extra - 8) {
                        label = label.substring(0, label.length() - 1);
                    }
                    label += "...";
                }
                int x = getHorizontalAlignment() == SwingConstants.LEFT ? (narrow ? 4 : 7) : (w - fm.stringWidth(label) - extra) / 2;
                if (glyph != null && !drop) {
                    int cx = label.isEmpty() ? w / 2 : x + (narrow ? 6 : 9);
                    g.setColor(isEnabled() ? hot ? GameSkin.LIT : GameSkin.BRASS : front);
                    if ("BACK".equals(glyph)) {
                        g.fillPolygon(new int[]{cx + 3, cx + 3, cx - 4}, new int[]{y - 5, y + 5, y}, 3);
                    } else if ("NEXT".equals(glyph)) {
                        g.fillPolygon(new int[]{cx - 3, cx - 3, cx + 4}, new int[]{y - 5, y + 5, y}, 3);
                    } else {
                        GameSkin.symbol(g, glyph, cx, y, isEnabled(), hot, min(w, h));
                    }
                    x += extra;
                }
                label(g, label, x, y, front);
            }
            g.dispose();
        }
    }
}

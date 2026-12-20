package com.outerframe.atlas;

import static javax.swing.SwingUtilities.*;

import com.outerframe.OuterFrameConfig;
import com.outerframe.OuterFrameConfig.Snap;
import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
import javax.swing.plaf.*;
import javax.swing.text.*;
import net.runelite.api.Client;

/**
 * Persistent map host owned by RuneLite's window. It stays sharp at any game scale.
 * All mutations run on Swing's event thread. Hiding the owner only suspends display.
 */
class BigWindow {
    static final int EDGE = 7, TOP = 9, BOTTOM = 9;
    static final Color FRAME = new Color(0x473d30);

    final Client client;
    final MapScreen screen;
    final MapPanelOverlay panelOverlay;
    final MapResize resize = new MapResize(this);
    private Rectangle game;
    private Dimension logicalCanvas;
    private boolean disposed, firstShow = true;
    JWindow window, terrainWindow;
    final FloatingMapPane terrain;
    boolean floating;
    private boolean restoreFold;
    Canvas watchedCanvas;
    Window watchedFrame;
    /** The client's globe and key listeners can read these without touching Swing from another thread. */
    volatile boolean canOpen, visible, maximised;
    MapShortcuts shortcuts;
    /** Focusable while another program is active: the next click decides where the keys go (see FirstClick). */
    boolean fromOutside;
    final ComponentListener follower = new ComponentAdapter() {
        @Override public void componentMoved(ComponentEvent e) { place(); }
        @Override public void componentResized(ComponentEvent e) { place(); }
        @Override public void componentHidden(ComponentEvent e) { suspend(); }
        @Override public void componentShown(ComponentEvent e) { invokeLater(BigWindow.this::place); }
    };
    /** The client window going active or not: see followGame. */
    final WindowAdapter gameFocus = new WindowAdapter() {
        @Override public void windowIconified(WindowEvent e) { suspend(); }
        @Override public void windowDeiconified(WindowEvent e) { invokeLater(BigWindow.this::place); }

        public void windowActivated(WindowEvent e) {
            invokeLater(BigWindow.this::followGame);
        }

        public void windowDeactivated(WindowEvent e) {
            invokeLater(BigWindow.this::followGame);
        }
    };

    BigWindow(Client client, MapScreen screen) {
        this.client = client;
        this.screen = screen;
        panelOverlay = new MapPanelOverlay(client);
        terrain = new FloatingMapPane(screen.view);
        screen.view.windowControls = this;
        screen.layOut();
        screen.view.addMouseListener(new MouseAdapter() {
            public void mouseReleased(MouseEvent e) {
                invokeLater(BigWindow.this::giveKeysBack);
            }
        });
    }

    /** Null when there is no active panel, including the expanded map. */
    Boolean sideDock() {
        return maximised && !screen.detached ? null : resize.sideDock();
    }

    boolean isOpen() {
        return window != null && window.isVisible();
    }

    void setHostBounds(Rectangle screenBounds) {
        if (!window.getBounds().equals(screenBounds)) {
            window.setBounds(screenBounds);
            window.validate();
        }
    }

    static boolean menuOpen() {
        return MenuSelectionManager.defaultManager().getSelectedPath().length > 0;
    }

    static Rectangle onScreen(Component c) {
        return new Rectangle(c.getLocationOnScreen(), c.getSize());
    }

    /** A null game temporarily suspends the map while OSRS changes layout, loads, or logs out. */
    void syncFrame(Rectangle game, Dimension canvasSize) {
        if (disposed) {
            return;
        }
        this.game = game == null ? null : new Rectangle(game);
        this.logicalCanvas = canvasSize == null ? null : new Dimension(canvasSize);
        // A map opened on demand must not reopen over the next session.
        if (game == null || canvasSize == null) {
            endPresentation();
        }
        open();
    }

    void open() {
        if (disposed) {
            return;
        }
        Canvas canvas = client.getCanvas();
        if (canvas == null || game == null || logicalCanvas == null) {
            suspend();
            if (canvas == null) unwatch();
            return;
        }
        Window owner = getWindowAncestor(canvas);
        if (canvas != watchedCanvas || owner != watchedFrame) {
            if (window != null && window.getOwner() != owner) {
                suspend();
                disposeTerrain();
                window.dispose();
                window = null;
            }
            watch(canvas);
        }
        place();
    }

    private void createWindow() {
        window = new JWindow(watchedFrame);
        window.setType(Window.Type.UTILITY);
        window.setAutoRequestFocus(false);
        window.setFocusableWindowState(false);
        window.addComponentListener(new ComponentAdapter() {
            @Override public void componentHidden(ComponentEvent e) { refresh(e); }
            @Override public void componentShown(ComponentEvent e) { refresh(e); }

            private void refresh(ComponentEvent e) {
                if (e.getComponent() == window) {
                    visible = !disposed && canOpen && window.isShowing();
                    if (!visible) panelOverlay.clear();
                }
            }
        });
        window.addWindowFocusListener(new WindowAdapter() {
            @Override public void windowLostFocus(WindowEvent e) {
                e.getWindow().setFocusableWindowState(false);
            }
        });
        window.setContentPane(new JLayer<>(frame(), new FirstClick()));
        // Also cover a window focus transfer where the focus owner is the root pane itself.
        window.getRootPane().registerKeyboardAction(e -> escape(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
            JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private void suspend() {
        canOpen = false;
        hideWindow();
    }

    /** An unpinned but usable map retains its canvas observer, route and current view. */
    private void hideWindow() {
        panelOverlay.clear();
        hideTerrain();
        resize.clear();
        visible = false;
        fromOutside = false;
        if (!isOpen()) return;
        Canvas canvas = watchedCanvas;
        boolean returnFocus = canOpen && window.isFocused();
        window.setFocusableWindowState(false);
        window.setVisible(false);
        if (returnFocus && canvas != null) {
            // Let Swing complete the owner transfer before returning the keys to the game.
            invokeLater(() -> {
                if (canOpen && !isOpen() && canvas == watchedCanvas && canvas.isShowing()
                    && watchedFrame != null && watchedFrame.isActive()) {
                    canvas.requestFocusInWindow();
                }
            });
        }
    }

    void openDefault() {
        if (screen.config.fullScreenDefault()) expand();
        else openFloating();
    }

    void openFloating() {
        openLarge(true, true);
    }

    /** The same panel button must remain under the pointer, even with the rail folded. */
    void expandFromPanel() {
        openLarge(true, false);
    }

    void expand() {
        openLarge(false, false);
    }

    /** A change of surface preserves the selected chart, center and zoom. */
    private void openLarge(boolean asFloating, boolean revealControls) {
        if (disposed || maximised && floating == asFloating) return;
        if (client != null && currentCanvas() == null) {
            suspend();
            return;
        }
        if (!maximised && revealControls && !screen.sidebar.expanded) {
            restoreFold = !firstShow;
            screen.sidebar.setExpanded(true);
        }
        floating = asFloating;
        maximised = true;
        updatePresentation();
    }

    private void endPresentation() {
        maximised = floating = false;
        if (restoreFold) screen.sidebar.setExpanded(false);
        restoreFold = false;
    }

    /**
     * Leaving full screen restores player tracking and the configured zoom. Keep the route.
     * Canvas Escape is forwarded by the plugin only while expanded. Escape originating in
     * this window can additionally dismiss transient map controls in a map panel.
     */
    boolean escape() {
        if (disposed) {
            return false;
        }
        boolean changed = maximised || screen.sidebar.active != null || screen.resultsShown()
            || !screen.search.getText().isEmpty() || screen.view.selected() != null;
        MenuSelectionManager manager = MenuSelectionManager.defaultManager();
        MenuElement[] path = manager.getSelectedPath();
        if (path.length > 0 && path[0] instanceof JPopupMenu) {
            Component invoker = ((JPopupMenu) path[0]).getInvoker();
            if (invoker != null && isDescendingFrom(invoker, screen)) {
                manager.clearSelectedPath();
                changed = true;
            }
        }
        if (changed) {
            screen.search.setText("");
            screen.clearSearch();
            screen.view.select(null);
            if (screen.iconsShown) {
                screen.showIcons(false);
            }
        }
        // Stop pending suggestions after clearing the fields and return text focus to the game.
        screen.sidebar.releaseSearch();
        if (maximised) {
            toggleMaximised();
        }
        return changed;
    }

    void toggleMaximised() {
        if (disposed) {
            return;
        }
        if (!maximised) {
            expand();
            return;
        }
        endPresentation();
        screen.view.centerOnPlayer();
        updatePresentation();
    }

    private void updatePresentation() {
        screen.sidebar.sync();
        screen.revalidate();
        place();
        screen.repaint();
    }

    /** Only text entry needs the keyboard. */
    static void typable(JTextComponent field) {
        // Hand focus back to the client after a search or cancellation.
        field.addKeyListener(new KeyAdapter() {
            @Override public void keyReleased(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    Window host = getWindowAncestor(field);
                    if (host instanceof JWindow) {
                        invokeLater(() -> {
                            if (host.isFocused() && !menuOpen()) {
                                host.setFocusableWindowState(false);
                            }
                        });
                    }
                }
            }
        });
        field.addMouseListener(new MouseAdapter() {
            public void mousePressed(MouseEvent e) {
                Window host = getWindowAncestor(field);
                if (host != null && !host.getFocusableWindowState()) {
                    host.setFocusableWindowState(true);
                    invokeLater(field::requestFocus);
                }
            }
        });
    }

    /**
     * While the game is not active (another program is), the map is focusable, so a click on it makes this program
     * active again; giveKeysBack then hands the keyboard to the game.
     */
    void followGame() {
        Window frame = watchedFrame;
        if (window != null && frame != null && !window.isFocused()) {
            fromOutside = !frame.isActive();
            window.setFocusableWindowState(fromOutside && isOpen());
        }
    }

    /**
     * The first click from another program, on a button, a panel or the frame as on the map: the keys go back
     * to the game, or the window's first field would keep them; on a text field they stay, to type.
     */
    class FirstClick extends LayerUI<JComponent> {
        @Override public void paint(Graphics g, JComponent layer) {
            panelOverlay.paint(g, layer, super::paint);
        }

        public void installUI(JComponent c) {
            super.installUI(c);
            ((JLayer<?>) c).setLayerEventMask(AWTEvent.MOUSE_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
        }

        @Override public void uninstallUI(JComponent c) {
            ((JLayer<?>) c).setLayerEventMask(0);
            super.uninstallUI(c);
        }

        /** A focused search field, filter or spinner receives keys instead of RuneLite's canvas. */
        @Override protected void processKeyEvent(KeyEvent e, JLayer<? extends JComponent> layer) {
            if (shortcuts != null) shortcuts.mapKey(e);
            if (e.getID() == KeyEvent.KEY_PRESSED && e.getKeyCode() == KeyEvent.VK_ESCAPE && !e.isConsumed()) {
                escape();
                e.consume();
            }
        }

        protected void processMouseEvent(MouseEvent e, JLayer<? extends JComponent> layer) {
            if (e.getID() == MouseEvent.MOUSE_RELEASED && fromOutside) {
                fromOutside = false;
                if (!(e.getComponent() instanceof JTextComponent)) {
                    invokeLater(BigWindow.this::giveKeysBack);
                }
            }
        }
    }

    /** After a click on the map itself, the keyboard goes back to the game. */
    void giveKeysBack() {
        Canvas canvas = watchedCanvas;
        // Open, and its window has the keyboard (its owner's last focused part gets it: setFocusableWindowState).
        if (isOpen() && window.isFocused() && !menuOpen() && canvas != null && canvas.isShowing()) {
            window.setFocusableWindowState(false);
        }
    }

    JPanel frame() {
        JPanel root = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                paintFrame(graphics, getWidth(), getHeight());
                resize.paint(graphics, getWidth());
            }
        };
        root.setBackground(FRAME);
        root.setBorder(BorderFactory.createEmptyBorder(TOP, EDGE, BOTTOM, EDGE));
        root.add(screen, BorderLayout.CENTER);
        resize.attach(root);
        return root;
    }

    /** Two bevels with a recessed inner lip. Keep all ornamentation outside the terrain. */
    static void paintFrame(Graphics graphics, int w, int h) {
        Graphics2D g = (Graphics2D) graphics.create();
        GameSkin.frame(g, w, h, EDGE, TOP, BOTTOM);
        g.dispose();
    }

    /** The full canvas can be usable even with no spare room for a panel. */
    private Rectangle currentCanvas() {
        Canvas canvas = watchedCanvas;
        if (disposed || game == null || logicalCanvas == null || canvas == null || !canvas.isShowing()
            || watchedFrame == null || !watchedFrame.isShowing() || watchedFrame instanceof Frame
            && ((((Frame) watchedFrame).getExtendedState() & Frame.ICONIFIED) != 0)) {
            return null;
        }
        Rectangle view = onScreen(canvas);
        return MapPlacement.resolve(game, logicalCanvas, view, true, null, 0);
    }

    private void hideTerrain() {
        if (terrainWindow != null && terrainWindow.isVisible()) terrainWindow.setVisible(false);
        screen.present(false, 0, terrain);
    }

    private void disposeTerrain() {
        if (terrainWindow != null) {
            terrainWindow.dispose();
            terrainWindow = null;
        }
    }

    /** A second owned window keeps the empty margin between the controls and game click-through. */
    private void placeTerrain(Rectangle actual) {
        if (GraphicsEnvironment.isHeadless()) {
            terrain.setBounds(actual);
            terrain.doLayout();
            return;
        }
        if (terrainWindow == null) {
            terrainWindow = new JWindow(watchedFrame);
            terrainWindow.setType(Window.Type.UTILITY);
            terrainWindow.setAutoRequestFocus(false);
            terrainWindow.setFocusableWindowState(false);
            terrainWindow.setContentPane(terrain);
        }
        if (!terrainWindow.getBounds().equals(actual)) terrainWindow.setBounds(actual);
        if (!terrainWindow.isVisible()) terrainWindow.setVisible(true);
        terrainWindow.validate();
    }

    /** Match the classic inventory divider using the same endpoint rounding as the game. */
    private int inventoryColumn(Rectangle view, Rectangle actual) {
        if (game.width != 765) return MapSidebar.COLUMN;
        int divider = (int) Math.round((game.x + 516) * (double) view.width / logicalCanvas.width);
        return Math.max(190, actual.x + actual.width - view.x - divider - EDGE);
    }

    void place() {
        Rectangle view = currentCanvas();
        if (view == null) {
            suspend();
            return;
        }
        canOpen = true;
        boolean panel = OuterFrameConfig.panelEnabled(screen.config);
        if (!maximised && !panel) {
            hideWindow();
            return;
        }
        Boolean previousSide = sideDock();
        Rectangle actual = MapPlacement.physical(game, logicalCanvas, view);
        Rectangle dock = null;
        if (panel && (!maximised || floating)) {
            Rectangle snap = MapPlacement.resolve(game, logicalCanvas, view, false,
                Snap.from(screen.config), screen.config.mapGap());
            dock = resize.place(view, actual, snap);
        } else {
            resize.clear();
        }
        if (!maximised && dock == null) {
            hideWindow();
            return;
        }
        // A personal layout may cover part of the game. Use a single, self-contained
        // surface in that case, without changing the saved panel position.
        boolean compact = maximised && floating && actual.width >= MapPlacement.MIN_WIDTH
            && actual.height >= MapPlacement.MIN_HEIGHT;
        boolean split = compact && dock != null && !dock.intersects(actual);
        Rectangle bounds = !maximised || split ? dock : compact ? actual : view;
        int column = compact && !split ? inventoryColumn(view, actual) : 0;
        if (!split && terrainWindow != null && terrainWindow.isVisible()) terrainWindow.setVisible(false);
        boolean changed = screen.present(split, column, terrain);
        if (split) placeTerrain(actual);
        if (window == null) {
            createWindow();
        }
        if (changed || !java.util.Objects.equals(previousSide, sideDock())) {
            // A custom width and height can stay identical across a dock change.
            screen.revalidate();
            screen.repaint();
        }
        if (maximised || !screen.config.includeMapInScreenshots()) {
            panelOverlay.clear();
        } else if (panelOverlay.place(view, logicalCanvas, bounds)) {
            // Re-enabling capture may leave the window at exactly the same size and position.
            screen.repaint();
        }
        setHostBounds(bounds);
        if (changed) {
            // The panel keeps exactly the same bounds when it changes into a controller.
            screen.doLayout();
            screen.sidebar.doLayout();
            window.validate();
        }
        if (!isOpen()) {
            window.setVisible(true);
            visible = window.isShowing();
            invokeLater(this::place);
            if (firstShow) {
                firstShow = false;
                screen.opened();
            }
        }
    }

    void watch(Canvas canvas) {
        if (canvas == watchedCanvas && getWindowAncestor(canvas) == watchedFrame) {
            return;
        }
        unwatch();
        watchedCanvas = canvas;
        canvas.addComponentListener(follower);
        watchedFrame = getWindowAncestor(canvas);
        if (watchedFrame != null) {
            watchedFrame.addComponentListener(follower);
            watchedFrame.addWindowListener(gameFocus);
        }
    }

    void unwatch() {
        if (watchedCanvas != null) {
            watchedCanvas.removeComponentListener(follower);
        }
        if (watchedFrame != null) {
            watchedFrame.removeComponentListener(follower);
            watchedFrame.removeWindowListener(gameFocus);
        }
        watchedCanvas = null;
        watchedFrame = null;
    }

    void dispose() {
        disposed = true;
        shortcuts = null;
        endPresentation();
        suspend();
        disposeTerrain();
        unwatch();
        if (window != null) {
            window.dispose();
            window = null;
        }
    }
}

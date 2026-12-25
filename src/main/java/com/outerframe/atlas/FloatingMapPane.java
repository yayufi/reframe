package com.outerframe.atlas;

import java.awt.Graphics;
import java.awt.Rectangle;
import javax.swing.JPanel;
import static com.outerframe.atlas.BigWindow.*;

/** The game-sized surface when a separate margin panel hosts all of the controls. */
final class FloatingMapPane extends JPanel {
    static final int BUTTON = 29, INSET = 3;
    // Space reserved inside the terrain, including the button's inner gutter.
    static final int CORNER = INSET + BUTTON + 4;
    final MapSidebar.WindowButton fullScreen = new MapSidebar.WindowButton();
    final MapView map;
    final MapSidebar.RuneButton exit;

    FloatingMapPane(MapView map) {
        super(null);
        this.map = map;
        setBackground(FRAME);
        exit = closeButton(map);
        add(exit);
        fullScreen.describe(MapSidebar.WindowAction.FULL, BUTTON, GameSkin.BOLD, true);
        fullScreen.addActionListener(e -> {
            if (map.windowControls != null) map.windowControls.expandFromMap();
        });
        add(fullScreen);
    }

    static Rectangle reserved(int width, int height, boolean bottom) {
        return new Rectangle(width - CORNER, bottom ? height - CORNER : 0, CORNER, CORNER);
    }

    static boolean obstructed(int width, int height, double x, double y, double w, double h) {
        return x + w > width - CORNER && x < width && y + h > 0 && y < height
            && (y < CORNER || y + h > height - CORNER);
    }

    static MapSidebar.RuneButton closeButton(MapView map) {
        MapSidebar.RuneButton button = new MapSidebar.RuneButton("", "CLOSE");
        button.setToolTipText("Exit Map (Esc)");
        button.getAccessibleContext().setAccessibleName("Exit Map");
        button.addActionListener(e -> {
            if (map.windowControls != null) map.windowControls.escape();
        });
        return button;
    }

    @Override public boolean isOptimizedDrawingEnabled() { return false; }

    @Override public void doLayout() {
        if (map.getParent() != this) return;
        map.setBounds(EDGE, TOP, getWidth() - 2 * EDGE, getHeight() - TOP - BOTTOM);
        int x = getWidth() - EDGE - INSET - BUTTON;
        exit.setBounds(x, TOP + INSET, BUTTON, BUTTON);
        fullScreen.setBounds(x, getHeight() - BOTTOM - INSET - BUTTON, BUTTON, BUTTON);
    }

    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        paintFrame(g, getWidth(), getHeight());
    }
}

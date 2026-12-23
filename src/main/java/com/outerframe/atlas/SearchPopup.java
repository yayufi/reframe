package com.outerframe.atlas;

import java.awt.Canvas;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JScrollBar;
import javax.swing.SwingConstants;

import static java.lang.Math.*;

/** A scrolling window over the ranked matches. Keep real menu items for mouse and keyboard selection. */
final class SearchPopup extends JPopupMenu {
    private static final int LIMIT = 8, GAP = 3;
    private final List<JMenuItem> items;
    private final JScrollBar bar = new JScrollBar(SwingConstants.VERTICAL);
    private final int fullWidth, rowHeight;
    private int rows;

    SearchPopup(List<JMenuItem> items) {
        this.items = items;
        items.forEach(this::add);
        MapSidebar.decorate(this);
        setFocusable(false);
        // Measure all styled items together so long labels and icons don't move the menu as it scrolls.
        fullWidth = getPreferredSize().width;
        rowHeight = items.stream().mapToInt(item -> item.getPreferredSize().height).max().orElse(1);
        SidebarSkin.scrollBar(bar);
        Dimension size = bar.getPreferredSize();
        bar.setPreferredSize(new Dimension(max(12, size.width), size.height));
        bar.setFocusable(false);
        bar.setUnitIncrement(1);
        bar.addAdjustmentListener(e -> updateRows());
        add(bar);
        addMouseWheelListener(e -> {
            bar.setValue(bar.getValue() + e.getWheelRotation());
            e.consume();
        });
    }

    /** Both the field and the usable area are in AWT screen coordinates, including on scaled monitors. */
    boolean open(JComponent field, Canvas canvas) {
        var gc = field.getGraphicsConfiguration();
        if (!field.isShowing() || gc == null) return false;
        var bounds = new Rectangle(gc.getBounds());
        var insets = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        bounds.x += insets.left;
        bounds.y += insets.top;
        bounds.width -= insets.left + insets.right;
        bounds.height -= insets.top + insets.bottom;
        Rectangle anchor = BigWindow.onScreen(field);
        if (canvas != null && canvas.isShowing()) {
            Rectangle client = bounds.intersection(BigWindow.onScreen(canvas));
            if (client.contains(anchor)) bounds = client;
        }
        Rectangle popup = fit(anchor, bounds);
        if (popup == null) return false;
        SearchResults.keepFocus(field, () -> show(field, popup.x - anchor.x, popup.y - anchor.y));
        return true;
    }

    Rectangle fit(Rectangle field, Rectangle usable) {
        Insets edge = getInsets();
        int border = edge.top + edge.bottom;
        int above = field.y - GAP - usable.y;
        int below = usable.y + usable.height - (field.y + field.height + GAP);
        int wanted = min(items.size(), LIMIT);
        boolean up = below < wanted * rowHeight + border && above > below;
        int available = up ? above : below;
        if (wanted == 0 || available < rowHeight + border || usable.width <= 0) return null;
        rows = min(wanted, (available - border) / rowHeight);
        boolean scroll = rows < items.size();
        int barWidth = scroll ? bar.getPreferredSize().width : 0;
        int width = min(usable.width, max(field.width, fullWidth + barWidth));
        int height = border + rows * rowHeight;
        if (width <= edge.left + edge.right + barWidth) return null;
        int x = max(usable.x, min(field.x, usable.x + usable.width - width));
        int y = up ? field.y - GAP - height : field.y + field.height + GAP;
        setPopupSize(new Dimension(width, height));
        bar.setVisible(scroll);
        bar.setBlockIncrement(rows);
        bar.setValues(0, rows, 0, items.size());
        updateRows();
        return new Rectangle(x, y, width, height);
    }

    int firstVisible() {
        return bar.getValue();
    }

    void reveal(int index) {
        if (index < firstVisible()) bar.setValue(index);
        else if (index >= firstVisible() + rows) bar.setValue(index - rows + 1);
    }

    // Attaching an invoker reinstalls Swing's vertical menu layout. Place the
    // scrollbar alongside the visible rows on every layout, including that first one.
    @Override public void doLayout() {
        Insets edge = getInsets();
        int barWidth = bar.isVisible() ? bar.getPreferredSize().width : 0;
        int right = getWidth() - edge.right;
        bar.setBounds(right - barWidth, edge.top, barWidth, max(0, getHeight() - edge.top - edge.bottom));
        int width = max(0, right - barWidth - edge.left);
        for (int row = 0; row < rows; row++) {
            items.get(firstVisible() + row).setBounds(edge.left, edge.top + row * rowHeight, width, rowHeight);
        }
    }

    private void updateRows() {
        for (int i = 0; i < items.size(); i++) {
            JMenuItem item = items.get(i);
            int row = i - firstVisible();
            boolean visible = row >= 0 && row < rows;
            item.setVisible(visible);
            if (!visible) item.setArmed(false);
        }
        doLayout();
        repaint();
    }
}

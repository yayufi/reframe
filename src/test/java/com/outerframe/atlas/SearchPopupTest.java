package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Rectangle;
import java.awt.event.MouseWheelEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.JMenuItem;
import javax.swing.JScrollBar;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.*;

public class SearchPopupTest {
    private static List<JMenuItem> rows(int count) {
        List<JMenuItem> items = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            items.add(SearchResults.plainItem("Destination " + (i + 1)));
        }
        return items;
    }

    private static Rectangle checkFit(SearchPopup popup, Rectangle field, Rectangle usable) {
        Rectangle result = popup.fit(new Rectangle(field), new Rectangle(usable));
        assertNotNull(result);
        assertTrue(usable.contains(result));
        assertFalse(result.intersects(field));
        return result;
    }

    private static int visible(SearchPopup popup, List<JMenuItem> items) {
        int count = 0;
        int previous = -1;
        for (int i = 0; i < items.size(); i++) {
            JMenuItem item = items.get(i);
            assertSame(popup, item.getParent());
            if (item.isVisible()) {
                if (previous >= 0) assertEquals(previous + 1, i);
                previous = i;
                count++;
            }
        }
        return count;
    }

    private static void wheel(SearchPopup popup, int rotation) {
        popup.dispatchEvent(new MouseWheelEvent(popup, MouseWheelEvent.MOUSE_WHEEL,
            System.currentTimeMillis(), 0, 8, 8, 8, 8, 0, false,
            MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, rotation));
    }

    @Test public void opensBelowOrAboveWithoutCoveringFieldOnNegativeOriginMonitor() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Rectangle usable = new Rectangle(-1800, -280, 1500, 900);
            List<JMenuItem> items = rows(20);
            SearchPopup popup = new SearchPopup(items);
            Rectangle top = new Rectangle(-410, -270, 105, 28);
            Rectangle lower = checkFit(popup, top, usable);
            assertTrue(lower.y >= top.getMaxY());
            assertEquals(8, visible(popup, items));
            Rectangle bottom = new Rectangle(-1798, 585, 205, 28);
            Rectangle upper = checkFit(popup, bottom, usable);
            assertTrue(upper.getMaxY() <= bottom.y);
            assertEquals(8, visible(popup, items));
        });
    }

    @Test public void shortListsShrinkAndTightSpacesShowOnlyWholeRows() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Rectangle full = new Rectangle(0, 0, 800, 740);
            Rectangle field = new Rectangle(180, 0, 230, 28);
            List<JMenuItem> one = rows(1), two = rows(2), many = rows(20);
            SearchPopup single = new SearchPopup(one), pair = new SearchPopup(two), popup = new SearchPopup(many);
            Rectangle first = checkFit(single, field, full);
            Rectangle second = checkFit(pair, field, full);
            Rectangle all = checkFit(popup, field, full);
            assertEquals(1, visible(single, one));
            assertEquals(2, visible(pair, two));
            assertTrue(first.height < second.height && second.height < all.height);
            assertEquals(8, visible(popup, many));

            int row = second.height - first.height;
            Rectangle tight = new Rectangle(0, 0, full.width, second.y + second.height + row / 2);
            checkFit(popup, field, tight);
            assertEquals(2, visible(popup, many));
            tight.height = first.y + first.height + row / 2;
            checkFit(popup, field, tight);
            assertEquals(1, visible(popup, many));
            assertNull(popup.fit(field, new Rectangle(0, 0, full.width, field.height + 1)));
            checkFit(popup, field, full);
            assertEquals(8, visible(popup, many));
        });
    }

    @Test public void wheelAndKeyboardReachEveryResultWithoutDetachingMenuItems() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<JMenuItem> items = rows(20);
            SearchPopup popup = new SearchPopup(items);
            checkFit(popup, new Rectangle(50, 20, 230, 28), new Rectangle(0, 0, 800, 640));
            assertTrue(items.get(0).isVisible());
            assertFalse(items.get(8).isVisible());
            Set<JMenuItem> seen = new HashSet<>();
            for (int step = 0; step <= items.size(); step++) {
                assertEquals(8, visible(popup, items));
                for (JMenuItem item : items) if (item.isVisible()) seen.add(item);
                wheel(popup, 1);
            }
            assertTrue(items.get(19).isVisible());
            assertEquals(new HashSet<>(items), seen);
            for (int step = 0; step < items.size(); step++) wheel(popup, -1);
            assertTrue(items.get(0).isVisible());
            for (int index : new int[]{19, 0, 8, 18, 4, 12, 1}) {
                popup.reveal(index);
                assertTrue(items.get(index).isVisible());
                assertEquals(8, visible(popup, items));
            }
        });
    }

    private static void checkLayout(SearchPopup popup, List<JMenuItem> items, int first, int count) {
        popup.doLayout();
        var edge = popup.getInsets();
        int right = popup.getWidth() - edge.right;
        int bottom = popup.getHeight() - edge.bottom;
        JScrollBar bar = null;
        for (var child : popup.getComponents()) {
            if (child instanceof JScrollBar && child.isVisible()) bar = (JScrollBar) child;
        }
        if (count < items.size()) {
            assertNotNull(bar);
            assertEquals(JScrollBar.VERTICAL, bar.getOrientation());
            assertEquals(first, bar.getValue());
            assertEquals(count, bar.getVisibleAmount());
            assertEquals(bar.getPreferredSize().width, bar.getWidth());
            assertEquals(right, bar.getX() + bar.getWidth());
            assertEquals(edge.top, bar.getY());
            assertEquals(bottom, bar.getY() + bar.getHeight());
            right = bar.getX();
        } else {
            assertNull(bar);
        }
        assertEquals(count, visible(popup, items));
        int y = edge.top;
        for (int index = first; index < first + count; index++) {
            JMenuItem item = items.get(index);
            assertTrue(item.isVisible());
            assertEquals(edge.left, item.getX());
            assertEquals(right, item.getX() + item.getWidth());
            assertEquals(y, item.getY());
            assertTrue(item.getHeight() >= item.getPreferredSize().height);
            y += item.getHeight();
        }
        assertEquals(bottom, y);
    }

    @Test public void popupRetainsFullHeightScrollbarAfterSwingInstallsInvokerAndLaysOut() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (int count : new int[]{20, 2}) {
                List<JMenuItem> items = rows(count);
                SearchPopup popup = new SearchPopup(items);
                Rectangle fit = checkFit(popup, new Rectangle(100, 575, 240, 28), new Rectangle(0, 0, 800, 640));
                // JPopupMenu.show installs the invoker after sizing. Swing can reinstall its
                // menu layout at that point, treating the scrollbar as a ninth row.
                popup.setInvoker(new JTextField());
                try {
                    popup.setVisible(true);
                    popup.setSize(fit.getSize());
                    checkLayout(popup, items, 0, Math.min(count, 8));
                    if (count > 8) {
                        wheel(popup, 3);
                        checkLayout(popup, items, 3, 8);
                        popup.reveal(count - 1);
                        checkLayout(popup, items, count - 8, 8);
                    }
                } finally {
                    popup.setVisible(false);
                }
            }
        });
    }

    @Test public void arrowsAndEnterChooseVisibleMatchesAfterScrolling() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = new MapScreen(null, new OuterFrameConfig() {}, () -> WorldData.NONE);
            try {
                List<JMenuItem> items = rows(20);
                List<String> chosen = new ArrayList<>();
                items.forEach(item -> item.addActionListener(e -> chosen.add(item.getText())));
                SearchPopup popup = new SearchPopup(items);
                checkFit(popup, new Rectangle(50, 570, 230, 28), new Rectangle(0, 0, 800, 640));
                screen.results = popup;
                popup.setInvoker(screen.search);
                popup.setVisible(true);
                assertFalse(popup.isFocusable());
                assertEquals(20, screen.choosable().size());
                screen.move(-1);
                assertTrue(items.get(19).isVisible() && items.get(19).isArmed());
                for (int i = 0; i < 20; i++) {
                    screen.move(1);
                    assertTrue(items.get(i).isVisible() && items.get(i).isArmed());
                }
                screen.chooseFirst();
                assertEquals(List.of("Destination 20"), chosen);
                assertFalse(screen.resultsShown());
                popup.setVisible(true);
                wheel(popup, -2);
                assertFalse(items.get(19).isVisible());
                screen.chooseFirst();
                assertEquals(List.of("Destination 20", "Destination 11"), chosen);
            } finally {
                screen.stop();
            }
        });
    }
}

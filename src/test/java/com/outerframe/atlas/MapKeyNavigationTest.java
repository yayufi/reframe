package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Set;
import java.util.function.Predicate;
import javax.swing.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Exercise the map's actual Swing controls with a local stand-in for profile writes. */
public class MapKeyNavigationTest {
    private static final class Profile implements OuterFrameConfig {
        String hidden = "Unrelated icon";
        @Override public String iconsOff() { return hidden; }
    }

    private static MapScreen create(int width, int height) {
        Profile profile = new Profile();
        MapScreen screen = new MapScreen(null, profile, () -> WorldData.NONE);
        new BigWindow(null, screen);
        BufferedImage sprite = new BufferedImage(14, 14, BufferedImage.TYPE_INT_ARGB);
        for (Layer group : Layer.values()) {
            if (group != Layer.SHOPS) {
                screen.icons.add(group, group.title, () -> sprite);
            }
        }
        screen.icons.add(Layer.SHOPS, "Candle shop", () -> sprite);
        screen.icons.add(Layer.SHOPS, "Chainmail shop", () -> sprite);
        for (int i = 0; i < 40; i++) {
            screen.icons.add(Layer.SHOPS, "Store " + i, () -> sprite);
        }
        screen.icons.set = (key, value) -> {
            assertEquals("iconsOff", key);
            profile.hidden = (String) value;
            screen.view.setIconsOff(profile.hidden);
            screen.icons.changed.run();
        };
        screen.setSize(width, height);
        screen.sidebar.setExpanded(true);
        layout(screen);
        return screen;
    }

    private static void layout(Container parent) {
        parent.doLayout();
        for (Component child : parent.getComponents()) {
            if (child instanceof Container) layout((Container) child);
        }
    }

    private static AbstractButton find(Container parent, Predicate<AbstractButton> match) {
        for (Component child : parent.getComponents()) {
            if (child instanceof AbstractButton && match.test((AbstractButton) child)) return (AbstractButton) child;
            if (child instanceof Container) {
                AbstractButton result = find((Container) child, match);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static AbstractButton category(MapScreen screen, String tip) {
        AbstractButton title = find(screen.iconsPanel, b -> b instanceof JButton && tip.equals(b.getToolTipText()));
        assertNotNull(tip, title);
        assertTrue(title.getText(), title.getText().contains("Shops"));
        return title;
    }

    private static AbstractButton bulk(MapScreen screen) {
        AbstractButton box = find(screen.iconsPanel, b -> b instanceof JCheckBox && b.getToolTipText() != null
            && b.getToolTipText().startsWith("Toggle all shops"));
        assertNotNull("Separate shop checkbox", box);
        return box;
    }

    private static AbstractButton item(MapScreen screen, String name) {
        return find(screen.sidebar.vertical ? screen.iconsPanel : screen.detailPanel,
            b -> b instanceof JCheckBox && name.equals(b.getText()));
    }

    /** Scroll a clipped category into view on shallow panels, then verify the actual mouse target. */
    private static Rectangle reachable(MapScreen screen, AbstractButton button) {
        assertNotNull(button);
        button.scrollRectToVisible(new Rectangle(button.getSize()));
        layout(screen);
        Rectangle hit = SwingUtilities.convertRectangle(button.getParent(), button.getBounds(), screen);
        assertTrue(hit.toString(), hit.width > 0 && hit.height > 0);
        assertSame(button.getText() + " at " + hit, button,
            SwingUtilities.getDeepestComponentAt(screen, (int) hit.getCenterX(), (int) hit.getCenterY()));
        return hit;
    }

    private static void click(MapScreen screen, AbstractButton button) {
        reachable(screen, button);
        button.doClick(0);
        layout(screen);
    }

    @Test public void displayOptionsKeepOneColumnUntilFiveRowsNoLongerFit() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean full : new boolean[]{true, false}) {
                int width = full ? 1633 : 973;
                int start = full ? 990 : 243;
                MapScreen screen = create(width, start);
                try {
                    screen.view.windowControls.maximised = full;
                    layout(screen);
                    click(screen, screen.sidebar.icons);
                    click(screen, find(screen.iconsPanel, b -> "Display options".equals(b.getToolTipText())));
                    // Resize the open page both ways across the exact one-column height.
                    for (int h : new int[]{start, 164, 163, 162, 164, start}) {
                        screen.setSize(width, h);
                        layout(screen);
                        boolean single = h >= 164;
                        assertEquals(single ? 218 : 360, screen.detailScroll.getWidth());
                        assertTrue(screen.view.isVisible());
                        assertEquals(screen.sidebar.getX(), screen.detailScroll.getX() + screen.detailScroll.getWidth());
                        assertEquals(screen.detailScroll.getX(), screen.view.getWidth());
                        assertFalse(screen.detailScroll.getHorizontalScrollBar().isVisible());
                        assertFalse(screen.detailScroll.getVerticalScrollBar().isVisible());
                        Rectangle first = reachable(screen, item(screen, "Place names"));
                        Rectangle second = reachable(screen, item(screen, "Quest status"));
                        assertEquals(single, first.x == second.x);
                        assertEquals(single, second.y > first.y);
                        for (String name : new String[]{"Quest status", "Hide completed", "Locked icons in red", "Usable only"}) {
                            Rectangle box = reachable(screen, item(screen, name));
                            assertTrue(screen.detailScroll.getBounds().contains(box));
                            if (single) assertEquals(first.x, box.x);
                        }
                    }
                    click(screen, categoryButton(screen, Layer.SAILING));
                    assertEquals(full, screen.view.isVisible());
                    reachable(screen, item(screen, Layer.SAILING.title));
                } finally {
                    screen.stop();
                }
            }
        });
    }

    @Test public void shortNarrowOptionsTightenRowsInsteadOfClippingTwoColumns() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create(973, 243);
            try {
                click(screen, screen.sidebar.icons);
                click(screen, find(screen.iconsPanel, b -> "Display options".equals(b.getToolTipText())));
                int controls = screen.sidebar.getWidth();
                for (int room : new int[]{295, 296, 218, 239, 441, 442, 296}) {
                    screen.setSize(controls + room, 162);
                    layout(screen);
                    boolean single = room < 296;
                    assertEquals(room >= 442 ? 360 : room, screen.detailScroll.getWidth());
                    assertTrue(screen.view.getWidth() == 0 || screen.view.getWidth() >= 82);
                    assertFalse(screen.detailScroll.getHorizontalScrollBar().isVisible());
                    assertFalse(screen.detailScroll.getVerticalScrollBar().isVisible());
                    Rectangle first = reachable(screen, item(screen, "Place names"));
                    Rectangle last = reachable(screen, item(screen, "Locked icons in red"));
                    assertEquals(single, first.x == last.x);
                    assertTrue(screen.detailScroll.getBounds().contains(last));
                    assertTrue(first.height >= 19);
                }
            } finally {
                screen.stop();
            }
        });
    }

    @Test public void fullScreenUsesOnlyEnoughColumnsToFitTheSelectedGroup() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create(1633, 990);
            try {
                screen.view.windowControls.maximised = true;
                layout(screen);
                click(screen, screen.sidebar.icons);
                click(screen, categoryButton(screen, Layer.SHOPS));
                Rectangle tab = reachable(screen, screen.sidebar.icons);
                assertEquals(218, screen.detailScroll.getWidth());
                assertTrue(reachable(screen, item(screen, "Store 9")).height > 0);
                screen.setSize(1633, 550);
                layout(screen);
                assertEquals(382, screen.detailScroll.getWidth());
                assertEquals(tab, reachable(screen, screen.sidebar.icons));
                click(screen, categoryButton(screen, Layer.SAILING));
                assertEquals(218, screen.detailScroll.getWidth());
                assertTrue(reachable(screen, item(screen, Layer.SAILING.title)).height > 0);
                assertEquals(tab, reachable(screen, screen.sidebar.icons));
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void horizontalCategoryOpensAtFirstItemAndBackRestoresTerrain() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (Dimension size : new Dimension[]{new Dimension(973, 243), new Dimension(828, 340)}) {
                MapScreen screen = create(size.width, size.height);
                try {
                    Rectangle terrain = screen.view.getBounds();
                    Rectangle sidebar = screen.sidebar.getBounds();
                    Rectangle tab = reachable(screen, screen.sidebar.icons);
                    click(screen, screen.sidebar.icons);
                    assertEquals(sidebar, screen.sidebar.getBounds());
                    assertEquals(terrain, screen.view.getBounds());
                    assertTrue(screen.view.isVisible());
                    click(screen, category(screen, "Open Shops"));
                    assertFalse(screen.view.isVisible());
                    assertTrue(screen.detailScroll.isVisible());
                    assertEquals(sidebar, screen.sidebar.getBounds());
                    assertTrue(terrain.contains(screen.detailScroll.getBounds()));
                    assertEquals("Back to Map", screen.sidebar.icons.getText());
                    assertEquals(tab, reachable(screen, screen.sidebar.icons));
                    assertEquals(Set.of("Unrelated icon"), screen.icons.off());
                    click(screen, item(screen, "Candle shop"));
                    assertFalse(item(screen, "Candle shop").isSelected());
                    assertTrue(item(screen, "Chainmail shop").isSelected());
                    assertEquals(Set.of("Unrelated icon", "Candle shop"), screen.icons.off());
                    assertEquals(Boolean.TRUE, bulk(screen).getClientProperty("mixed"));
                    click(screen, screen.sidebar.icons);
                    assertNull(screen.sidebar.active);
                    assertFalse(screen.detailScroll.isVisible());
                    assertTrue(screen.view.isVisible());
                    assertEquals(terrain, screen.view.getBounds());
                    assertEquals(tab, reachable(screen, screen.sidebar.icons));
                } finally {
                    screen.stop();
                }
            }
        });
    }

    @Test
    public void categoriesStayOnRightAndSwitchDetailsWithoutLeavingTheKey() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean full : new boolean[]{false, true}) {
                MapScreen screen = create(full ? 1633 : 973, full ? 990 : 243);
                try {
                    screen.view.windowControls.maximised = full;
                    screen.setRouteClear(() -> fail("Changing categories must not clear a route"));
                    layout(screen);
                    Rectangle terrain = screen.view.getBounds();
                    Rectangle sidebar = screen.sidebar.getBounds();
                    Rectangle toggle = reachable(screen, screen.sidebar.icons);
                    click(screen, screen.sidebar.icons);
                    Rectangle shops = reachable(screen, categoryButton(screen, Layer.SHOPS));
                    Rectangle all = reachable(screen, bulk(screen));
                    assertEquals(shops.getCenterY(), all.getCenterY(), 1);
                    assertTrue(shops.getMaxX() <= all.x);
                    click(screen, categoryButton(screen, Layer.SHOPS));
                    assertEquals(shops, reachable(screen, categoryButton(screen, Layer.SHOPS)));
                    assertEquals(all, reachable(screen, bulk(screen)));
                    assertTrue(reachable(screen, item(screen, "Candle shop")).getMaxX() <= sidebar.x);
                    if (full) {
                        assertTrue(screen.view.isVisible());
                        assertFalse(screen.view.getBounds().intersects(screen.detailScroll.getBounds()));
                        assertTrue(screen.view.getWidth() > terrain.width / 2);
                    }
                    click(screen, categoryButton(screen, Layer.SAILING));
                    assertNull(item(screen, "Candle shop"));
                    assertTrue(reachable(screen, item(screen, Layer.SAILING.title)).getMaxX() <= sidebar.x);
                    assertEquals(sidebar, screen.sidebar.getBounds());
                    assertEquals(toggle, reachable(screen, screen.sidebar.icons));
                    assertEquals("Back to Map", screen.sidebar.icons.getText());
                    assertTrue(screen.clearRoute.isVisible());
                    click(screen, categoryButton(screen, Layer.SAILING));
                    assertTrue(screen.iconsShown);
                    assertFalse(screen.detailScroll.isVisible());
                    assertTrue(screen.view.isVisible());
                    assertEquals(terrain, screen.view.getBounds());
                    assertEquals(Set.of("Unrelated icon"), screen.icons.off());
                    click(screen, screen.sidebar.icons);
                    assertNull(screen.sidebar.active);
                    assertEquals(toggle, reachable(screen, screen.sidebar.icons));
                } finally {
                    screen.stop();
                }
            }
        });
    }

    @Test
    public void rightPanelRailFoldsAndRestoresIndexAndSelectedDetails() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean full : new boolean[]{false, true}) {
                MapScreen screen = create(full ? 1633 : 973, full ? 990 : 243);
                try {
                    screen.view.windowControls.maximised = full;
                    screen.setRouteClear(() -> fail("Folding must keep the route"));
                    layout(screen);
                    MapSidebar bar = screen.sidebar;
                    Rectangle rail = reachable(screen, bar.rail);
                    assertEquals(bar.getX(), rail.x);
                    assertEquals(0, rail.y);
                    assertEquals(screen.getHeight(), rail.height);
                    Rectangle toggle = reachable(screen, bar.icons);
                    assertEquals("Map Icons", bar.icons.getText());
                    click(screen, bar.icons);
                    for (boolean selected : new boolean[]{false, true}) {
                        if (selected) {
                            click(screen, categoryButton(screen, Layer.SHOPS));
                            click(screen, item(screen, "Candle shop"));
                        }
                        assertEquals(rail, reachable(screen, bar.rail));
                        assertTrue(reachable(screen, categoryButton(screen, Layer.SHOPS)).x >= rail.getMaxX());
                        assertEquals(selected, screen.detailScroll.isVisible());
                        Rectangle terrain = screen.view.getBounds();
                        Rectangle choices = screen.detailScroll.getBounds();
                        click(screen, bar.rail);
                        assertFalse(bar.expanded);
                        assertFalse(bar.body.isVisible());
                        assertFalse(bar.icons.isVisible());
                        assertFalse(screen.detailScroll.isVisible());
                        assertTrue(screen.view.isVisible());
                        assertEquals(new Rectangle(0, 0, bar.getX(), screen.getHeight()), screen.view.getBounds());
                        assertTrue(screen.view.getWidth() > terrain.width);
                        assertSame(screen.view, SwingUtilities.getDeepestComponentAt(screen, bar.getX() - 1, 12));
                        reachable(screen, screen.clearRoute);
                        // A late settings update while folded must not reopen the panel or discard its page.
                        screen.icons.changed.run();
                        layout(screen);
                        assertFalse(bar.expanded);
                        assertFalse(screen.detailScroll.isVisible());
                        click(screen, bar.rail);
                        assertTrue(bar.expanded);
                        assertEquals(rail, reachable(screen, bar.rail));
                        assertEquals(toggle, reachable(screen, bar.icons));
                        assertEquals("Back to Map", bar.icons.getText());
                        assertSame(screen.iconsFloat, bar.active);
                        assertEquals(terrain, screen.view.getBounds());
                        assertEquals(selected, screen.detailScroll.isVisible());
                        assertEquals(choices, screen.detailScroll.getBounds());
                        if (selected) {
                            assertFalse(item(screen, "Candle shop").isSelected());
                            reachable(screen, item(screen, "Candle shop"));
                            assertEquals(Boolean.TRUE, bulk(screen).getClientProperty("mixed"));
                        }
                    }
                    click(screen, bar.icons);
                    assertNull(bar.active);
                    assertEquals(rail, reachable(screen, bar.rail));
                    assertEquals("Map Icons", bar.icons.getText());
                } finally {
                    screen.stop();
                }
            }
        });
    }

    @Test
    public void onlySeparateBulkControlTogglesAllAndMixedRestoresAll() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create(973, 243);
            try {
                click(screen, screen.sidebar.icons);
                assertTrue(bulk(screen).isSelected());
                click(screen, bulk(screen));
                assertEquals(43, screen.icons.off().size());
                assertFalse(bulk(screen).isSelected());
                assertNull(item(screen, "Candle shop"));
                click(screen, category(screen, "Open Shops"));
                assertEquals(43, screen.icons.off().size());
                click(screen, item(screen, "Candle shop"));
                assertEquals(Boolean.TRUE, bulk(screen).getClientProperty("mixed"));
                click(screen, bulk(screen));
                assertEquals(Set.of("Unrelated icon"), screen.icons.off());
                assertTrue(item(screen, "Candle shop").isSelected());
                assertTrue(item(screen, "Chainmail shop").isSelected());
                assertTrue(bulk(screen).isSelected());
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void verticalCategoryKeepsInlineDropdownAndDirectReturnToMap() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create(373, 535);
            try {
                Rectangle toggle = reachable(screen, screen.sidebar.icons);
                click(screen, screen.sidebar.icons);
                assertFalse(screen.sidebar.rail.isVisible());
                assertFalse(screen.view.isVisible());
                click(screen, category(screen, "Expand Shops"));
                assertEquals(toggle, reachable(screen, screen.sidebar.icons));
                assertEquals("Back", screen.sidebar.icons.getText());
                assertEquals("Back to Map", screen.sidebar.icons.getToolTipText());
                assertFalse(screen.detailScroll.isVisible());
                assertNotNull(item(screen, "Candle shop"));
                assertNotNull(category(screen, "Collapse Shops"));
                assertEquals(Set.of("Unrelated icon"), screen.icons.off());
                click(screen, screen.sidebar.icons);
                assertNull(screen.sidebar.active);
                assertTrue(screen.view.isVisible());
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void noHiddenCategoriesAndEveryShopFitsThe129PercentPanel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create(973, 243);
            try {
                for (Dimension size : new Dimension[]{new Dimension(306, 176), new Dimension(751, 226),
                    new Dimension(828, 340), new Dimension(973, 243)}) {
                    screen.setSize(size);
                    layout(screen);
                    click(screen, screen.sidebar.icons);
                    var scroll = (JScrollPane) screen.iconsFloat.content;
                    if (size.height >= 226) assertFalse(size.toString(), scroll.getVerticalScrollBar().isVisible());
                    assertFalse(size.toString(), scroll.getHorizontalScrollBar().isVisible());
                    for (Layer group : Layer.values()) {
                        AbstractButton b = categoryButton(screen, group);
                        assertEquals(group.title, "BACK", ((MapSidebar.RuneButton) b).glyph);
                        Rectangle hit = reachable(screen, b);
                        assertTrue(screen.sidebar.getBounds().contains(hit));
                        Rectangle rail = reachable(screen, screen.sidebar.rail);
                        assertTrue(hit.x >= rail.getMaxX());
                        int text = b.getFontMetrics(b.getFont()).stringWidth(b.getText());
                        int arrow = hit.width < 90 ? 16 : 22;
                        assertTrue(b.getText() + " in " + hit + " at " + size, text + arrow + 8 <= hit.width);
                    }
                    click(screen, screen.sidebar.icons);
                }
                click(screen, screen.sidebar.icons);
                click(screen, category(screen, "Open Shops"));
                assertFalse(((JScrollPane) screen.iconsFloat.content).getVerticalScrollBar().isVisible());
                assertFalse(screen.detailScroll.getVerticalScrollBar().isVisible());
                assertFalse(screen.detailScroll.getHorizontalScrollBar().isVisible());
                for (int i = 0; i < 40; i++) {
                    AbstractButton entry = item(screen, "Store " + i);
                    assertNotNull(entry);
                    Point pos = SwingUtilities.convertPoint(entry, 5, 8, screen);
                    assertSame(entry, SwingUtilities.getDeepestComponentAt(screen, pos.x, pos.y));
                    assertTrue(entry.getClientProperty("keyPicture") instanceof ImageIcon);
                }
            } finally {
                screen.stop();
            }
        });
    }

    private static AbstractButton categoryButton(MapScreen screen, Layer group) {
        var b = find(screen.iconsPanel, button -> ("Open " + group.title).equals(button.getToolTipText()));
        assertNotNull(group.name(), b);
        return b;
    }

    @Test
    public void smallestPanelCanPageWhileKeepingTheCategoryListAndBackAction() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create(306, 182); // 320 x 200 including the outer frame
            try {
                Rectangle tab = reachable(screen, screen.sidebar.icons);
                click(screen, screen.sidebar.icons);
                click(screen, categoryButton(screen, Layer.SHOPS));
                assertTrue(screen.detailScroll.isVisible());
                assertFalse(screen.detailScroll.getBounds().intersects(screen.sidebar.getBounds()));
                assertNotNull(item(screen, "Candle shop"));
                click(screen, find(screen.detailPanel, b -> "Next page".equals(b.getToolTipText())));
                assertNull(item(screen, "Candle shop"));
                click(screen, find(screen.detailPanel, b -> "Previous page".equals(b.getToolTipText())));
                assertNotNull(item(screen, "Candle shop"));
                click(screen, categoryButton(screen, Layer.SAILING));
                assertNotNull(item(screen, Layer.SAILING.title));
                assertEquals(tab, reachable(screen, screen.sidebar.icons));
                click(screen, screen.sidebar.icons);
                assertTrue(screen.view.isVisible());
                assertFalse(screen.detailScroll.isVisible());
                assertEquals(tab, reachable(screen, screen.sidebar.icons));
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void pagesAreReachableWithoutScrollingAndSelectionsSurvivePaging() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = create(490, 200);
            try {
                click(screen, screen.sidebar.icons);
                click(screen, category(screen, "Open Shops"));
                AbstractButton next = find(screen.detailPanel, b -> "Next page".equals(b.getToolTipText()));
                assertTrue(next.isEnabled());
                click(screen, next);
                assertNull(item(screen, "Candle shop"));
                var entry = find(screen.detailPanel, b -> b.getClientProperty("keyPicture") != null);
                String hidden = entry.getText();
                click(screen, entry);
                assertFalse(item(screen, hidden).isSelected());
                click(screen, find(screen.detailPanel, b -> "Previous page".equals(b.getToolTipText())));
                assertTrue(item(screen, "Candle shop").isSelected());
                assertTrue(screen.icons.off().contains(hidden));
                assertEquals(Boolean.TRUE, bulk(screen).getClientProperty("mixed"));
            } finally {
                screen.stop();
            }
        });
    }
}

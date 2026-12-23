package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Component;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Set;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static java.awt.event.MouseEvent.*;
import static org.junit.Assert.*;

/** A single place field works even when no external item or monster data exists. */
public class SearchModeTest {
    private static void click(Component target, int button, int modifiers) {
        for (int id : new int[]{MOUSE_PRESSED, MOUSE_RELEASED, MOUSE_CLICKED}) {
            int mask = modifiers | (id == MOUSE_PRESSED ? getMaskForButton(button) : 0);
            target.dispatchEvent(new MouseEvent(target, id, System.currentTimeMillis(), mask,
                12, 12, 12, 12, 1, button == BUTTON3 && id == MOUSE_RELEASED, button));
        }
    }

    @Test
    public void magnifierAndContextClickPreservePlaceQueryWithoutCategoryMenu() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var screen = new MapScreen(null, new OuterFrameConfig() {}, () -> {
                throw new AssertionError("External search should never be consulted");
            });
            try {
                screen.search.setSize(150, 30);
                screen.search.setText("  Asgarnia  ");
                assertTrue(screen.search.getInsets().left > 14);
                assertEquals(2, screen.sidebar.search.getComponentCount());
                assertEquals("Search places", screen.search.getAccessibleContext().getAccessibleName());
                assertEquals("Search places...", screen.search.hint.get());
                assertTrue(screen.placeResults("Asgarnia", 8).isEmpty());
                click(screen.search, BUTTON3, 0);
                assertNull(screen.search.getComponentPopupMenu());
                assertNull(screen.results);
                click(screen.search, BUTTON1, 0);
                assertFalse(screen.typing.isRunning());
                assertEquals("  Asgarnia  ", screen.search.getText());
                assertFalse(screen.clearRoute.isVisible());
            } finally {
                screen.stop();
            }
        });
    }

    @Test
    public void shiftClickWithoutRoutingLeavesThePanelAlone() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var screen = new MapScreen(null, new OuterFrameConfig() {}, () -> WorldData.NONE);
            try {
                var surface = new BaseMap(0, "Gielinor Surface", 2000, 2000, 4000, 4000, 3000, 3000, 0);
                screen.setSize(828, 340);
                screen.setData(new BaseMaps(List.of(surface)), new MapData(List.of(), Set.of(),
                    List.of(), List.of(), List.of(), new KindIndex(List.of()), new SearchIndex(List.of())));
                var view = screen.view;
                view.setPlayer(new WorldPoint(3222, 3218, 0));
                screen.opened();
                screen.doLayout();
                double x = view.targetX, y = view.targetY;
                click(view, BUTTON1, SHIFT_DOWN_MASK);
                assertEquals(x, view.targetX, 0);
                assertEquals(y, view.targetY, 0);
                assertNull(view.toast);
                assertFalse(screen.clearRoute.isVisible());
                assertFalse(screen.sidebar.resetZoom.getToolTipText().contains("route"));
            } finally {
                screen.stop();
            }
        });
    }
}

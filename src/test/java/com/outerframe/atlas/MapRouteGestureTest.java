package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

import static java.awt.event.MouseEvent.*;
import static org.junit.Assert.*;

public class MapRouteGestureTest {
    private static void onMap(Consumer<MapScreen> check) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var screen = new MapScreen(null, new OuterFrameConfig() {}, () -> WorldData.NONE);
            try {
                var view = screen.view;
                view.setSize(600, 350);
                view.setMaps(new BaseMaps(List.of(new BaseMap(0, "Surface",
                    2700, 2700, 3700, 3700, 3200, 3200, 0))));
                view.jumpOrAnimate(true, 3200.5, 3200.5, 3);
                check.accept(screen);
            } finally { screen.stop(); }
        });
    }

    private static void event(MapView v, int id, int button, int mod, int x, int count, boolean popup) {
        v.dispatchEvent(new MouseEvent(v, id, 120, mod, x, 175, count, popup, button));
    }

    private static void click(MapView v, int button, int mod, int x, int count) {
        event(v, MOUSE_PRESSED, button, mod, x, count, false);
        event(v, MOUSE_RELEASED, button, mod, x, count, false);
    }

    @Test public void shiftClickTogglesEvenOnAnotherTileAndTheClearButtonStaysInSync() throws Exception {
        onMap(s -> {
            var v = s.view;
            var targets = new ArrayList<WorldPoint>();
            int[] cleared = {0};
            v.router = tile -> {
                targets.add(tile);
                s.setRouteClear(() -> cleared[0]++);
            };
            click(v, BUTTON1, SHIFT_DOWN_MASK, 300, 1);
            assertEquals(List.of(new WorldPoint(3200, 3200, 0)), targets);
            assertTrue(s.clearRoute.isVisible());
            click(v, BUTTON1, SHIFT_DOWN_MASK, 340, 2);
            assertEquals(1, cleared[0]);
            assertEquals(1, targets.size());
            assertFalse(s.clearRoute.isVisible());
            click(v, BUTTON1, SHIFT_DOWN_MASK, 340, 1);
            assertEquals(new WorldPoint(3205, 3200, 0), targets.get(1));
            s.clearRoute.doClick(0);
            assertEquals(2, cleared[0]);
            assertFalse(s.clearRoute.isVisible());
        });
    }

    @Test public void middleClicksNeverRouteAndPanningWithAnyButtonDoesNotClear() throws Exception {
        onMap(s -> {
            var v = s.view;
            v.router = tile -> fail("Unexpected route to " + tile);
            click(v, BUTTON2, 0, 300, 1);
            click(v, BUTTON2, SHIFT_DOWN_MASK, 300, 1);
            s.setRouteClear(() -> fail("Cancelled a route while panning"));
            click(v, BUTTON2, 0, 300, 1);
            for (int button : new int[]{BUTTON2, BUTTON3, BUTTON1}) {
                int mods = getMaskForButton(button) | (button == BUTTON1 ? SHIFT_DOWN_MASK : 0);
                double start = v.centerX;
                event(v, MOUSE_PRESSED, button, mods, 300, 1, button == BUTTON3);
                event(v, MOUSE_DRAGGED, NOBUTTON, mods, 332, 0, false);
                event(v, MOUSE_RELEASED, button, mods, 332, 1, false);
                assertEquals(start - 4, v.centerX, 0);
            }
            assertTrue(s.clearRoute.isVisible());
        });
    }

    @Test public void noSurfacePopupOnEitherPlatformAndNoDoubleClickZoom() throws Exception {
        onMap(s -> {
            var v = s.view;
            v.router = tile -> fail("Unexpected route to " + tile);
            for (boolean popupOnPress : new boolean[]{false, true}) {
                event(v, MOUSE_PRESSED, BUTTON3, BUTTON3_DOWN_MASK, 310, 1, popupOnPress);
                event(v, MOUSE_RELEASED, BUTTON3, 0, 310, 1, !popupOnPress);
                assertNull(v.getComponentPopupMenu());
            }
            click(v, BUTTON1, 0, 360, 1);
            click(v, BUTTON1, 0, 360, 2);
            assertEquals(3, v.targetZoom, 0);
            assertEquals(3200.5, v.centerX, 0);
            v.dispatchEvent(new MouseWheelEvent(v, MOUSE_WHEEL, 121, 0, 300, 175, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, 1));
            assertEquals(2.5, v.targetZoom, 0);
        });
    }

    @Test public void disconnectedProviderAndReleaseBeyondEdgeIgnoreShiftClick() throws Exception {
        onMap(s -> {
            var v = s.view;
            click(v, BUTTON1, SHIFT_DOWN_MASK, 320, 1);
            assertFalse(s.clearRoute.isVisible());
            v.router = tile -> fail("Release landed outside the map");
            event(v, MOUSE_PRESSED, BUTTON1, SHIFT_DOWN_MASK, 599, 1, false);
            event(v, MOUSE_RELEASED, BUTTON1, SHIFT_DOWN_MASK, 600, 1, false);
        });
    }
}

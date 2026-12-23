package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static java.awt.event.MouseEvent.*;
import static org.junit.Assert.*;

public class DungeonNavigationTest {
    private final BaseMap surface = map(0, "Gielinor Surface");
    private final BaseMap cave = map(46, "Ardent Ocean Underground");
    private final BaseMap deep = map(23, "Mor Ul Rek");

    private static BaseMap map(int id, String name) {
        return new BaseMap(id, name, 0, 0, 16000, 16000, 3000, 3000, id);
    }

    private MapView start() {
        var view = new MapView(null, new OuterFrameConfig() {});
        view.setSize(600, 350);
        view.setMaps(new BaseMaps(List.of(surface, cave, deep)));
        view.setPlane(1);
        view.jumpOrAnimate(true, 2856.375, 3168.25, 2.75);
        return view;
    }

    private static void putLink(MapView view, BaseMap destination, int x, int y, int floor) {
        var point = new WorldPoint((int)view.centerX, (int)view.centerY, view.plane);
        var icon = new Poi(PoiType.MAP_LINK, destination.name, point, view.map, null, Needs.NONE,
            null, destination, null);
        icon.links.add(new Poi.Link(destination.name, new WorldPoint(x, y, floor), destination, Needs.NONE));
        view.drawn = List.of(new MapView.Drawn(icon, 300, 175, 10));
    }

    private static void mouse(MapView v, int type, int button, boolean popup, int mod, int x) {
        v.dispatchEvent(new MouseEvent(v, type, 123, mod, x, 175, 1, popup, button));
    }

    private static void click(MapView v, int button, boolean press, boolean release, int mod) {
        mouse(v, MOUSE_PRESSED, button, press, mod, 300);
        mouse(v, MOUSE_RELEASED, button, release, mod, 300);
    }

    private void chart(MapView v) {
        var entries = v.maps.entrances;
        entries.add(surface, new WorldPoint(2856, 3168, 0), cave, new WorldPoint(2856, 9569, 0), null);
        entries.add(surface, new WorldPoint(3018, 3232, 0), cave, new WorldPoint(3026, 9651, 0), null);
        entries.add(cave, new WorldPoint(2863, 9572, 0), deep, new WorldPoint(2480, 5176, 0), null);
        entries.finish();
    }

    @Test public void directSearchAndBothPopupConventionsAscendExactlyOneLevel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var v = start();
            try {
                chart(v);
                v.setPlayer(new WorldPoint(3200, 3200, 0));
                v.showMap(deep, new WorldPoint(2480, 5176, 0), 3);
                assertTrue(v.canAscend());
                click(v, BUTTON3, false, true, 0);
                assertSame(cave, v.map);
                assertEquals(0, v.plane);
                assertEquals(2863.5, v.centerX, 0);
                assertEquals(9572.5, v.centerY, 0);
                assertEquals(2, v.zoom, 0);
                assertFalse(v.following);
                click(v, BUTTON3, true, false, 0);
                assertSame(surface, v.map);
                assertEquals(2856.5, v.centerX, 0);
                assertEquals(3168.5, v.centerY, 0);
                assertFalse(v.following);
                assertFalse(v.canAscend());
            } finally { v.stop(); }
        });
    }

    @Test public void returningFromADungeonHighlightsWithoutSelectingOrPinningALabel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var v = start();
            try {
                var at = new WorldPoint(2856, 3168, 0);
                var entrance = new MapData.Icon();
                entrance.drawn = at;
                entrance.map = surface;
                entrance.poi = new Poi(PoiType.MAP_LINK, "Dungeon", at, surface, null, Needs.NONE, null, cave, null);
                var inside = new WorldPoint(2856, 9569, 0);
                v.maps.entrances.add(surface, at, cave, inside, entrance.poi);
                v.maps.entrances.finish();
                v.setPlayer(inside);
                v.showMap(cave, inside, 2);
                click(v, BUTTON3, false, true, 0);
                assertTrue(v.highlightsEntrance(entrance));
                assertNull(v.selected());
                entrance.drawn = at.dx(1);
                assertFalse(v.highlightsEntrance(entrance));
                entrance.drawn = at;
                v.setPlane(1);
                v.setPlane(0);
                assertFalse(v.highlightsEntrance(entrance));
            } finally { v.stop(); }
        });
    }

    @Test public void panChoosesAnotherEntranceWhileRightDragAndShiftClickStayPut() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var v = start();
            try {
                chart(v);
                var target = new AtomicReference<WorldPoint>();
                v.router = target::set;
                putLink(v, cave, 2856, 9569, 0);
                click(v, BUTTON1, false, false, SHIFT_DOWN_MASK);
                assertEquals(new WorldPoint(2856, 3168, 1), target.get());
                assertSame(surface, v.map);
                assertFalse(v.canAscend());
                click(v, BUTTON1, false, false, 0);
                mouse(v, MOUSE_PRESSED, BUTTON3, true, BUTTON3_DOWN_MASK, 300);
                mouse(v, MOUSE_DRAGGED, NOBUTTON, false, BUTTON3_DOWN_MASK, 330);
                mouse(v, MOUSE_RELEASED, BUTTON3, false, 0, 330);
                assertSame(cave, v.map);
                assertTrue(v.canAscend());
                v.jumpOrAnimate(true, 3026.5, 9651.5, 3);
                click(v, BUTTON3, false, false, 0);
                assertSame(surface, v.map);
                assertEquals(3018.5, v.centerX, 0);
                assertEquals(3232.5, v.centerY, 0);
            } finally { v.stop(); }
        });
    }

    @Test public void aLeftClickExitLeavesNoRightClickTrail() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var v = start();
            try {
                chart(v);
                putLink(v, cave, 2856, 9569, 0);
                click(v, BUTTON1, false, false, 0);
                assertTrue(v.canAscend());
                putLink(v, surface, 2856, 3168, 0);
                click(v, BUTTON1, false, false, 0);
                assertSame(surface, v.map);
                assertFalse(v.canAscend());
            } finally { v.stop(); }
        });
    }

    @Test public void anUnchartedCycleGivesAnOverviewWithoutAFalseEntrance() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var v = start();
            try {
                var a = new WorldPoint(2863, 9572, 0);
                var b = new WorldPoint(2480, 5176, 0);
                v.maps.entrances.add(cave, a, deep, b, null);
                v.maps.entrances.add(deep, b, cave, a, null);
                v.maps.entrances.finish();
                v.showMap(deep, b, 3);
                click(v, BUTTON3, false, true, 0);
                assertSame(surface, v.map);
                assertEquals("No mapped entrance", v.toast);
                assertEquals(8000.5, v.centerX, 0);
                assertEquals(8000.5, v.centerY, 0);
                assertNull(v.selected());
                assertFalse(v.following);
                assertFalse(v.canAscend());
            } finally { v.stop(); }
        });
    }
}

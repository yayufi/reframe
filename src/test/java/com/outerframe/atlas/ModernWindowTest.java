package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import com.outerframe.PinnedMapHost.Mode;
import com.outerframe.atlas.OnDemandWindowTest.Desktop;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.*;

/** Drive the real frame handles on a client whose desktop origin may be negative. */
public class ModernWindowTest {
    private static void modern(Desktop d) {
        d.host.syncFrame(new Rectangle(d.view.getSize()), d.view.getSize(), Mode.MODERN);
    }

    private static Rectangle local(Desktop d) {
        Rectangle r = new Rectangle(d.shown);
        r.translate(-d.view.x, -d.view.y);
        return r;
    }

    private static void drag(Desktop d, int x, int y, int dx, int dy) {
        Component frame = d.layer.getView();
        assertSame(frame, SwingUtilities.getDeepestComponentAt(frame, x, y));
        int sx = d.shown.x + x, sy = d.shown.y + y;
        String before = d.prefs.modern;
        frame.dispatchEvent(new MouseEvent(frame, MouseEvent.MOUSE_PRESSED, 1, MouseEvent.BUTTON1_DOWN_MASK,
            x, y, sx, sy, 1, false, MouseEvent.BUTTON1));
        frame.dispatchEvent(new MouseEvent(frame, MouseEvent.MOUSE_DRAGGED, 2, MouseEvent.BUTTON1_DOWN_MASK,
            x + dx, y + dy, sx + dx, sy + dy, 0, false, MouseEvent.NOBUTTON));
        assertEquals("Save only on release", before, d.prefs.modern);
        frame.dispatchEvent(new MouseEvent(frame, MouseEvent.MOUSE_RELEASED, 3, 0,
            sx + dx - d.shown.x, sy + dy - d.shown.y, sx + dx, sy + dy, 1, false, MouseEvent.BUTTON1));
    }

    @Test public void fixedStyleLocksOnlyTheSceneAndRestoresTheFloatingLayout() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean docked : new boolean[]{false, true}) {
                try (Desktop d = new Desktop()) {
                    d.view.setBounds(-1800, -121, 1800, 1125);
                    Dimension logical = new Dimension(1440, 900);
                    d.prefs.pinned = docked;
                    d.prefs.modern = "26:50:810:530";
                    d.host.resize.save = (k, v) -> fail("Unexpected write " + k);
                    for (boolean modern : new boolean[]{true, false}) {
                        Rectangle game = new Rectangle(320, 56, modern ? 777 : 765, modern ? 527 : 503);
                        Rectangle area = modern ? new Rectangle(320, 56, 516, 359) : new Rectangle(324, 60, 512, 334);
                        d.host.syncFrame(game, logical, Mode.LOCKED_SCENE, null, area);
                        Rectangle dock = new Rectangle(d.shown);
                        d.host.openDefault();
                        d.browse();
                        d.screen.setRouteClear(() -> fail("Lost route"));
                        for (int fold : new int[]{0, 142, 0}) {
                            Rectangle shown = new Rectangle(area);
                            shown.height += fold;
                            d.host.syncFrame(game, logical, Mode.LOCKED_SCENE, null, shown);
                            assertFalse(d.host.resize.canEdit());
                            assertEquals(docked, d.screen.detached);
                            assertEquals(MapPlacement.physical(shown, logical, d.view),
                                docked ? d.host.terrain.getBounds() : d.shown);
                            if (docked) assertEquals(dock, d.shown);
                            assertEquals(3000.5, d.screen.view.centerX, 0);
                        }
                        if (docked) d.host.terrain.fullScreen.doClick(0);
                        else d.screen.sidebar.window.doClick(0);
                        assertEquals(MapPlacement.physical(game, logical, d.view), d.shown);
                        assertTrue(d.screen.clearRoute.isVisible());
                        assertTrue(d.host.escape());
                        if (docked) assertEquals(dock, d.shown);
                    }
                    d.prefs.pinned = false;
                    modern(d);
                    d.host.openFloating();
                    assertEquals(MapResize.decode(d.prefs.modern), local(d));
                }
            }
        });
    }

    @Test public void clearViewLocksTheSceneAndReturnsToTheLiveLayoutWithoutChangingNativeBounds() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (Mode nativeMode : new Mode[]{Mode.FRAMED_MODERN, Mode.NATIVE_CLASSIC}) {
                try (Desktop d = new Desktop()) {
                    Dimension logical = new Dimension(1581, 957);
                    d.view.setBounds(-2010, -50, 1977, 1196);
                    d.prefs.modern = "115:120:720:426";
                    d.host.resize.save = (k, v) -> fail("Layout change wrote " + k);
                    Rectangle game = new Rectangle(249, 72, nativeMode == Mode.FRAMED_MODERN ? 1030 : 1017, 671);
                    Rectangle scene = new Rectangle(game.x, game.y, 765, 503);
                    d.host.syncFrame(game, logical, nativeMode);
                    d.host.openDefault();
                    assertEquals(MapResize.decode(d.prefs.modern), local(d));
                    assertTrue(d.host.resize.canEdit());
                    d.host.syncFrame(game, logical, Mode.LOCKED_SCENE, null, scene);
                    assertFalse(d.host.resize.canEdit());
                    assertEquals(MapPlacement.physical(scene, logical, d.view), d.shown);
                    d.screen.sidebar.window.doClick(0);
                    assertEquals(MapPlacement.physical(game, logical, d.view), d.shown);
                    d.view.setBounds(127, 111, 1805, 1093);
                    d.host.place();
                    assertEquals(MapPlacement.physical(game, logical, d.view), d.shown);
                    assertEquals("Return to map", d.screen.sidebar.window.getAccessibleContext().getAccessibleName());
                    d.screen.sidebar.window.doClick(0);
                    assertEquals(MapPlacement.physical(scene, logical, d.view), d.shown);
                    assertFalse(d.host.resize.canEdit());
                    d.host.syncFrame(game, logical, nativeMode);
                    assertTrue(d.host.resize.canEdit());
                    assertEquals(new Rectangle(115, 120, 720, 426), local(d));
                    assertTrue(d.host.escape());
                }
            }
        });
    }

    @Test public void framedModernStartsAtNativeAreaUntilThePlayerMovesOrResizesIt() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.view.setSize(1600, 1000);
                Dimension logical = new Dimension(1280, 800);
                Rectangle game = new Rectangle(143, 91, 918, 604);
                Rectangle area = new Rectangle(147, 97, 697, 428);
                d.host.resize.save = (key, value) -> {
                    assertEquals(OuterFrameConfig.MAP_MODERN_BOUNDS, key);
                    d.prefs.modern = value;
                };
                d.host.syncFrame(game, logical, Mode.FRAMED_MODERN, null, area);
                d.host.openDefault();
                assertTrue(d.host.resize.canEdit());
                assertEquals(MapPlacement.physical(area, logical, d.view), d.shown);
                assertTrue(d.prefs.modern.isEmpty());

                Rectangle expected = local(d);
                drag(d, expected.width - 2, expected.height - 2, 50, 25);
                expected.setSize(expected.width + 50, expected.height + 25);
                drag(d, expected.width / 2, 4, 30, 15);
                expected.translate(30, 15);
                assertEquals(expected, MapResize.decode(d.prefs.modern));
                d.host.escape();
                d.host.syncFrame(game, logical, Mode.FRAMED_MODERN, null,
                    new Rectangle(143, 91, 703, 439));
                d.host.openDefault();
                assertEquals(expected, local(d));
                d.host.escape();
                d.prefs.preferFull = true;
                d.host.openDefault();
                assertEquals(MapPlacement.physical(game, logical, d.view), d.shown);
                assertFalse(d.host.resize.canEdit());
                d.host.openFloating();
                assertEquals(expected, local(d));
                assertEquals(expected, MapResize.decode(d.prefs.modern));
            }
        });
    }

    @Test public void framedModernWithoutDockRoomIgnoresStaleOrMissingNativeArea() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.host.resize.save = (key, value) -> fail("Opening the map saved " + key);
                Dimension logical = new Dimension(1248, 776);
                Rectangle game = new Rectangle(81, 59, 1089, 656);
                Rectangle fallback = MapPlacement.physical(new Rectangle(81, 59, 874, 491), logical, d.view);
                // A prior unframed FLOATER still fits the canvas but falls outside this game.
                d.host.syncFrame(game, logical, Mode.FRAMED_MODERN, null, new Rectangle(0, 0, 1033, 611));
                assertFalse(d.host.visible);
                d.host.openFloating();
                assertFalse(d.screen.detached);
                assertEquals(fallback, d.shown);
                d.host.syncFrame(game, logical, Mode.FRAMED_MODERN, null, new Rectangle(game));
                assertEquals(fallback, d.shown);
                d.host.syncFrame(game, logical, Mode.FRAMED_MODERN);
                assertEquals(fallback, d.shown);
                d.host.escape();
                d.host.syncFrame(game, logical, Mode.FRAMED_MODERN, null);
                d.host.openDefault();
                assertEquals(fallback, d.shown);
                assertTrue(d.prefs.modern.isEmpty());
            }
        });
    }

    @Test public void framedModernDocksAndExpandsAgainstTheStretchedFrame() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean vertical : new boolean[]{false, true}) {
                try (Desktop d = new Desktop()) {
                    d.prefs.pinned = true;
                    d.prefs.vertical = vertical;
                    d.prefs.modern = "26:50:810:530";
                    d.view.setSize(1800, 1125);
                    Dimension logical = new Dimension(1440, 900);
                    Rectangle game = new Rectangle(320, 56, 900, 590);
                    Rectangle actual = MapPlacement.physical(game, logical, d.view);
                    d.host.syncFrame(game, logical, Mode.FRAMED_MODERN, null, new Rectangle(320, 56, 685, 425));
                    Rectangle dock = new Rectangle(d.shown);
                    assertEquals(Boolean.valueOf(vertical), d.host.sideDock());
                    if (vertical) {
                        assertEquals(actual.x, dock.x + dock.width + d.prefs.gap);
                        assertEquals(actual.height, dock.height);
                    } else {
                        assertEquals(actual.y + actual.height + d.prefs.gap, dock.y);
                        assertEquals(actual.width, dock.width);
                    }
                    assertTrue(d.screen.minimize.isVisible());
                    d.screen.minimize.doClick(0);
                    assertTrue(d.host.minimized());
                    assertEquals(new Dimension(45, 45), d.shown.getSize());
                    d.host.restore.doClick(0);
                    assertEquals(dock, d.shown);
                    d.host.expandFromPanel();
                    assertTrue(d.screen.detached);
                    assertEquals(MapPlacement.physical(new Rectangle(320, 56, 685, 425), logical, d.view), d.host.terrain.getBounds());
                    assertEquals(dock, d.shown);
                    d.host.expand();
                    assertEquals(actual, d.shown);
                    d.host.escape();
                    assertEquals(dock, d.shown);
                    modern(d);
                    assertFalse(d.host.visible);
                    d.host.openDefault();
                    assertEquals(MapResize.decode(d.prefs.modern), local(d));
                }
            }
        });
    }

    @Test public void framedModernWithoutRoomCanMoveTheMapWithoutChangingDockPreferences() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.prefs.modern = "88:64:810:530";
                d.host.resize.save = (key, value) -> {
                    assertEquals(OuterFrameConfig.MAP_MODERN_BOUNDS, key);
                    d.prefs.modern = value;
                };
                d.host.syncFrame(new Rectangle(d.view.getSize()), d.view.getSize(), Mode.FRAMED_MODERN);
                assertFalse(d.host.visible);
                d.host.openFloating();
                assertFalse(d.screen.detached);
                assertTrue(d.host.resize.canEdit());
                assertEquals(MapResize.decode(d.prefs.modern), local(d));
                drag(d, d.shown.width / 2, 4, 30, 15);
                assertEquals(new Rectangle(118, 79, 810, 530), local(d));
                assertEquals(local(d), MapResize.decode(d.prefs.modern));
                d.prefs.custom = "300:581:765:320";
                d.host.escape();
                d.host.syncFrame(d.game, d.view.getSize(), Mode.FRAMED_MODERN);
                assertEquals(MapResize.decode(d.prefs.custom), local(d));
                d.prefs.pinned = false;
                d.host.syncFrame(d.game, d.view.getSize(), Mode.FRAMED_MODERN);
                d.host.openDefault();
                assertEquals(new Rectangle(118, 79, 810, 530), local(d));
                assertFalse(d.screen.minimize.isVisible());
            }
        });
    }

    @Test public void mapOnlyRemembersMovesAndResizesAcrossFullscreenAndReopening() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            checkMapOnly(Mode.NATIVE_CLASSIC);
            checkMapOnly(Mode.MODERN);
        });
    }

    private static void checkMapOnly(Mode mode) {
        Rectangle expected;
        String saved;
        Dimension canvas = new Dimension(1600, 1000);
        Rectangle nativeArea = new Rectangle(4, 6, 1360, 820);
        try (Desktop d = new Desktop()) {
            d.prefs.scale = OuterFrameConfig.Preset.OFF;
            d.prefs.pinned = true;
            d.host.resize.save = (key, value) -> {
                assertEquals(OuterFrameConfig.MAP_MODERN_BOUNDS, key);
                d.prefs.modern = value;
            };
            d.view.setSize(canvas);
            d.host.syncFrame(new Rectangle(canvas), canvas, mode);
            d.host.openDefault();
            assertTrue(d.host.isOpen());
            assertTrue(d.host.floating);
            assertTrue(d.host.resize.canEdit());
            assertFalse(d.screen.detached);
            assertNull(d.host.sideDock());
            assertEquals(new Rectangle(1385, 835), local(d));
            d.host.syncFrame(new Rectangle(canvas), canvas, mode, null, nativeArea);
            assertEquals(nativeArea, local(d));
            assertTrue(d.prefs.modern.isEmpty());

            expected = local(d);
            drag(d, expected.width - 2, expected.height - 2, 90, 45);
            expected.setSize(expected.width + 90, expected.height + 45);
            assertEquals(expected, local(d));
            drag(d, expected.width / 2, 4, 60, 20);
            expected.translate(60, 20);
            assertEquals(expected, local(d));
            saved = d.prefs.modern;
            assertEquals(expected, MapResize.decode(saved));
            d.screen.sidebar.window.doClick(0);
            assertEquals(d.view, d.shown);
            assertFalse(d.host.resize.canEdit());
            d.screen.sidebar.window.doClick(0);
            assertEquals(expected, local(d));
            assertTrue(d.host.resize.canEdit());
            assertEquals(saved, d.prefs.modern);
            d.screen.closeCorner.doClick(0);
            assertFalse(d.host.isOpen());
            d.host.openFloating();
            assertEquals(expected, local(d));
        }
        try (Desktop d = new Desktop()) {
            d.prefs.scale = OuterFrameConfig.Preset.OFF;
            d.prefs.modern = saved;
            d.view.setBounds(123, -100, 1600, 1000);
            d.host.syncFrame(new Rectangle(canvas), canvas, mode);
            d.host.openDefault();
            assertEquals(expected, local(d));
            d.host.escape();
            d.prefs.preferFull = true;
            d.host.openDefault();
            assertEquals(d.view, d.shown);
            d.screen.sidebar.window.doClick(0);
            assertFalse(d.host.isOpen());
            assertEquals(saved, d.prefs.modern);
        }
    }

    @Test public void stretchedNativeAreaAndFoldSurviveGlobeReopenAndModeChanges() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.view.setSize(1600, 1000);
                Dimension logical = new Dimension(1280, 800);
                Rectangle nativeArea = new Rectangle(4, 6, 1065, 635);
                d.host.syncFrame(new Rectangle(logical), logical, Mode.MODERN, null, nativeArea);
                d.host.openFloating();
                assertEquals(MapPlacement.physical(nativeArea, logical, d.view), d.shown);
                d.screen.sidebar.rail.doClick(0);
                d.screen.closeCorner.doClick(0);
                d.host.openDefault();
                assertFalse(d.screen.sidebar.expanded);
                d.screen.sidebar.window.doClick(0);
                assertEquals(d.view, d.shown);
                assertTrue(d.screen.closeCorner.isVisible());
                assertFalse(d.screen.sidebar.expanded);
                d.screen.closeCorner.doClick(0);
                assertFalse(d.host.visible);
                d.host.openFloating();
                assertEquals(MapPlacement.physical(nativeArea, logical, d.view), d.shown);
                assertFalse(d.screen.sidebar.expanded);
            }
        });
    }

    @Test public void temporaryCanvasClampAndFullscreenKeepThePreferredFloatingBounds() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.modern = "208:100:930:640";
                d.prefs.preferFull = true;
                d.host.resize.save = (key, value) -> fail("Unexpected bounds write " + key);
                modern(d);
                d.host.openDefault();
                assertEquals(d.view, d.shown);
                assertFalse(d.host.resize.canEdit());
                drag(d, 2, 2, 100, 60);
                assertEquals(d.view, d.shown);
                d.host.openFloating();
                Rectangle preferred = MapResize.decode(d.prefs.modern);
                assertEquals(preferred, local(d));
                d.view.setSize(765, 503);
                modern(d);
                assertEquals(d.view, d.shown);
                d.view.setBounds(20, 40, 1530, 970);
                modern(d);
                assertEquals(preferred, local(d));
                d.screen.sidebar.window.doClick(0);
                assertEquals(d.view, d.shown);
                assertFalse(d.host.resize.canEdit());
                d.host.openFloating();
                assertEquals(preferred, local(d));
            }
        });
    }

    @Test public void modernSizeIsIndependentOfClassicDockAndFixedCanvas() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.prefs.custom = "300:581:765:320";
                d.prefs.modern = "88:64:810:530";
                d.host.resize.save = (key, value) -> fail("Changing layouts saved " + key);
                d.sync();
                assertEquals(MapResize.decode(d.prefs.custom), local(d));
                modern(d);
                d.host.openFloating();
                assertEquals(MapResize.decode(d.prefs.modern), local(d));
                assertTrue(d.host.resize.canEdit());
                assertNull(d.host.sideDock());
                assertFalse(d.screen.minimize.isVisible());
                d.host.syncFrame(new Rectangle(765, 503), new Dimension(765, 503), Mode.FIXED);
                assertEquals(MapPlacement.physical(new Rectangle(4, 4, 512, 334), new Dimension(765, 503), d.view), d.shown);
                assertFalse(d.host.resize.canEdit());
                assertTrue(d.screen.sidebar.window.isVisible());
                modern(d);
                assertEquals(MapResize.decode(d.prefs.modern), local(d));
                d.host.escape();
                d.sync();
                assertEquals(MapResize.decode(d.prefs.custom), local(d));
                d.host.openFloating();
                assertTrue(d.screen.detached);
                assertEquals(MapResize.decode(d.prefs.custom), local(d));
            }
        });
    }
}

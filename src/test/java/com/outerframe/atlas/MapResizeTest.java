package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import com.outerframe.OuterFrameConfig.MapSizing;
import com.outerframe.OuterFrameConfig.Snap;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.*;
import net.runelite.client.events.ConfigChanged;
import org.junit.Test;
import static org.junit.Assert.*;

public class MapResizeTest {
    @Test public void automaticModesRespectTheActualGapAndKeepTheCanvasClear() {
        Random random = new Random(193);
        for (int i = 0; i < 1000; ++i) {
            int w = 765 + random.nextInt(1500), h = 503 + random.nextInt(1000);
            Rectangle canvas = new Rectangle(-1920, -120, w, h);
            Rectangle logical = new Rectangle(random.nextInt(w - 764), random.nextInt(h - 502), 765, 503);
            Rectangle game = MapPlacement.physical(logical, canvas.getSize(), canvas);
            for (Snap requested : Snap.values()) {
                Rectangle base = MapPlacement.resolve(logical, canvas.getSize(), canvas, false, requested, i % 257);
                if (base == null) continue;
                Snap edge = MapResize.edgeOf(game, base);
                Rectangle filled = MapResize.fill(canvas, base, edge);
                assertTrue(canvas.contains(filled));
                assertTrue(filled.contains(base));
                assertFalse(game.intersects(filled));
                if (edge == Snap.LEFT || edge == Snap.RIGHT) {
                    assertEquals(game.y, filled.y);
                    assertEquals(game.height, filled.height);
                    assertEquals(edge == Snap.LEFT ? canvas.x : canvas.x + canvas.width,
                        edge == Snap.LEFT ? filled.x : filled.x + filled.width);
                } else {
                    assertEquals(game.x, filled.x);
                    assertEquals(game.width, filled.width);
                    assertEquals(edge == Snap.TOP ? canvas.y : canvas.y + canvas.height,
                        edge == Snap.TOP ? filled.y : filled.y + filled.height);
                }
            }
        }
    }

    @Test public void freeBoundsSurviveClampingAndMalformedProfiles() {
        for (String s : new String[]{null, "", ":1:2:3", "x", "-1:4:550:432", "1:3:4:0",
                "1:1:2:3:4", "0:0:3000000000:90", "1:".repeat(50)}) {
            assertNull(MapResize.decode(s));
        }
        Rectangle huge = MapResize.decode("0:2147483647:2147483647:10");
        Rectangle canvas = new Rectangle(-1000, 0, 900, 400);
        assertEquals(new Rectangle(0, 130, 900, 270), MapResize.fit(canvas, huge, true));
        assertEquals(new Rectangle(0, 200, 900, 200), MapResize.fit(canvas, huge, false));
        Rectangle wanted = new Rectangle(15, 20, 580, 470);
        assertEquals(new Rectangle(15, 0, 580, 400), MapResize.fit(canvas, wanted, true));
        canvas.height = 800;
        assertEquals(wanted, MapResize.fit(canvas, wanted, true));
    }

    @Test public void everyEdgeAndCornerKeepsItsOppositeEdgeFixed() {
        Random rnd = new Random(946);
        for (int i = 0; i < 500; i++) {
            boolean vertical = rnd.nextBoolean();
            Rectangle canvas = new Rectangle(-20, -40, 320 + rnd.nextInt(2000), 270 + rnd.nextInt(1500));
            Rectangle box = MapResize.fit(canvas, new Rectangle(rnd.nextInt(900), rnd.nextInt(650),
                rnd.nextInt(1000), rnd.nextInt(700)), vertical);
            for (int x = -1; x <= 1; ++x) for (int y = -1; y <= 1; ++y) {
                Rectangle r = MapResize.drag(canvas, box, new Point(x, y), rnd.nextInt(6000) - 3000,
                    rnd.nextInt(6000) - 3000, vertical);
                assertTrue(new Rectangle(canvas.getSize()).contains(r));
                assertTrue(r.width >= 320 && r.height >= (vertical ? 270 : 200));
                if (x == 0 && y == 0) {
                    assertEquals(box.getSize(), r.getSize());
                } else {
                    if (x >= 0) assertEquals(box.x, r.x);
                    if (y >= 0) assertEquals(box.y, r.y);
                    if (x <= 0) assertEquals(box.x + box.width, r.x + r.width);
                    if (y <= 0) assertEquals(box.y + box.height, r.y + r.height);
                }
            }
        }
    }

    private static final class Preferences implements OuterFrameConfig {
        MapSizing mode = MapSizing.CUSTOM;
        boolean locked, vertical, invert;
        String horizontalBounds = "", verticalBounds = "";
        @Override public MapSizing mapSizing() { return mode; }
        @Override public boolean lockMapSize() { return locked; }
        @Override public boolean verticalMap() { return vertical; }
        @Override public boolean invertMapSide() { return invert; }
        @Override public String mapHorizontalBounds() { return horizontalBounds; }
        @Override public String mapVerticalBounds() { return verticalBounds; }
    }

    /** Only the native window is replaced. Mouse events go to the component under the cursor. */
    private static final class Fixture implements AutoCloseable {
        final Preferences prefs = new Preferences();
        final MapScreen screen = new MapScreen(null, prefs, () -> WorldData.NONE);
        final Rectangle view = new Rectangle(-1920, -100, 1920, 1300);
        final Rectangle game = new Rectangle(550, 360, 765, 503);
        final BigWindow host;
        final JPanel frame;
        Rectangle shown;
        int saves;
        Fixture() {
            host = new BigWindow(null, screen) {
                @Override void place() {
                    if (maximised) {
                        resize.clear();
                        shown = new Rectangle(view);
                    } else {
                        Rectangle fit = MapPlacement.resolve(game, view.getSize(), view, false, Snap.from(prefs), prefs.mapGap());
                        shown = resize.place(view, MapPlacement.physical(game, view.getSize(), view), fit);
                    }
                    frame.setSize(shown.getSize());
                    frame.doLayout();
                    screen.doLayout();
                    screen.sidebar.doLayout();
                }
            };
            host.resize.save = (key, value) -> {
                assertEquals(prefs.vertical ? "mapVerticalBounds" : "mapHorizontalBounds", key);
                if (prefs.vertical) prefs.verticalBounds = value;
                else prefs.horizontalBounds = value;
                saves++;
            };
            frame = host.frame();
            screen.opened();
            host.place();
        }
        void event(Component c, int type, Point p, int dx, int dy, int button) {
            Point local = SwingUtilities.convertPoint(frame, p, c);
            c.dispatchEvent(new MouseEvent(c, type, 10, MouseEvent.BUTTON1_DOWN_MASK,
                local.x, local.y, p.x + 500 + dx, p.y + 500 + dy, 1, false, button));
        }
        void drag(int x, int y, int dx, int dy) {
            Point p = new Point(x, y);
            Component c = SwingUtilities.getDeepestComponentAt(frame, x, y);
            int before = saves;
            event(c, MouseEvent.MOUSE_PRESSED, p, 0, 0, MouseEvent.BUTTON1);
            event(c, MouseEvent.MOUSE_DRAGGED, p, dx, dy, MouseEvent.NOBUTTON);
            assertEquals(before, saves);
            event(c, MouseEvent.MOUSE_RELEASED, p, dx, dy, MouseEvent.BUTTON1);
        }
        @Override public void close() {
            host.dispose();
            screen.stop();
        }
    }

    @Test public void gripPicksUpWindowAndRemembersPositionAfterMonitorMoveAndFullscreen() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Fixture f = new Fixture()) {
                assertEquals(f.view.y + f.game.y + f.game.height + f.prefs.mapGap(), f.shown.y);
                Rectangle original = new Rectangle(f.shown);
                f.drag(f.frame.getWidth() / 2, 4, -120, -270);
                original.translate(-120, -270);
                assertEquals(original, f.shown);
                assertEquals(1, f.saves);
                f.host.toggleMaximised();
                assertEquals(f.view, f.shown);
                f.drag(f.frame.getWidth() / 2, 4, 100, 100);
                assertEquals(1, f.saves);
                f.host.escape();
                assertEquals(original, f.shown);
                f.view.translate(1920, 220);
                original.translate(1920, 220);
                f.host.place();
                assertEquals(original, f.shown);
                f.drag(f.frame.getWidth() / 2, 4, 20000, -20000);
                assertEquals(f.view.x + f.view.width, f.shown.x + f.shown.width);
                assertEquals(f.view.y, f.shown.y);
                assertEquals(2, f.saves);
            }
        });
    }

    @Test public void compactDefaultAndSavedPositionsAreIndependentOfOrientationAndInversion() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Fixture f = new Fixture()) {
                f.drag(1, 2, 100, -80);
                Rectangle horizontal = new Rectangle(f.shown);
                f.prefs.vertical = true;
                f.host.place();
                assertTrue(f.screen.sidebar.vertical);
                assertEquals(f.view.x + f.game.x - f.prefs.mapGap(), f.shown.x + f.shown.width);
                f.drag(1, 250, -180, 80);
                Rectangle vertical = new Rectangle(f.shown);
                f.prefs.invert = true;
                f.host.place();
                assertEquals(vertical, f.shown);
                f.prefs.mode = MapSizing.FIT;
                f.host.place();
                assertEquals(f.view.x + f.game.x + f.game.width + f.prefs.mapGap(), f.shown.x);
                f.prefs.mode = MapSizing.FILL;
                f.host.place();
                assertEquals(f.view.x + f.view.width, f.shown.x + f.shown.width);
                f.prefs.mode = MapSizing.CUSTOM;
                f.host.place();
                assertEquals(vertical, f.shown);
                assertTrue(f.screen.sidebar.vertical);
                f.prefs.vertical = false;
                f.host.place();
                assertEquals(horizontal, f.shown);
                assertFalse(f.screen.sidebar.vertical);
                assertEquals(2, f.saves);
            }
        });
    }

    @Test public void allFourRimsAndCornersReceiveRealDragsInBothStyles() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Fixture f = new Fixture()) {
                for (boolean side : new boolean[]{false, true}) {
                    f.prefs.vertical = side;
                    String stored = "400:300:750:560";
                    for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
                        f.prefs.horizontalBounds = f.prefs.verticalBounds = stored;
                        f.host.place();
                        // All eight rectangular handles plus the centered grip on the upper edge.
                        int x = dx < 0 ? 2 : dx > 0 ? 748 : dy == 0 ? 375 : 110;
                        int y = dy < 0 ? 2 : dy > 0 ? 557 : dx == 0 ? 4 : 240;
                        assertSame(f.frame, SwingUtilities.getDeepestComponentAt(f.frame, x, y));
                        Rectangle wanted = MapResize.drag(f.view, MapResize.decode(stored),
                            new Point(dx, dy), 35, 25, side);
                        wanted.translate(f.view.x, f.view.y);
                        f.drag(x, y, 35, 25);
                        assertEquals("side=" + side + " handle=" + dx + "," + dy, wanted, f.shown);
                    }
                }
                assertEquals(18, f.saves);
            }
        });
    }

    @Test public void lockAutomaticModesAndQueuedChangesCancelUnfinishedEdits() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Fixture f = new Fixture()) {
                for (MapSizing next : MapSizing.values()) {
                    f.prefs.mode = MapSizing.CUSTOM;
                    f.prefs.locked = false;
                    f.host.place();
                    Point p = new Point(1, 4);
                    f.event(f.frame, MouseEvent.MOUSE_MOVED, p, 0, 0, MouseEvent.NOBUTTON);
                    assertEquals(Cursor.NW_RESIZE_CURSOR, f.frame.getCursor().getType());
                    f.event(f.frame, MouseEvent.MOUSE_PRESSED, p, 0, 0, MouseEvent.BUTTON1);
                    f.event(f.frame, MouseEvent.MOUSE_DRAGGED, p, 70, 45, MouseEvent.NOBUTTON);
                    f.prefs.mode = next;
                    f.prefs.locked = next == MapSizing.CUSTOM;
                    f.event(f.frame, MouseEvent.MOUSE_RELEASED, p, 70, 45, MouseEvent.BUTTON1);
                    assertEquals(Cursor.DEFAULT_CURSOR, f.frame.getCursor().getType());
                    Rectangle locked = new Rectangle(f.shown);
                    f.drag(1, 1, 100, -50);
                    f.drag(f.frame.getWidth() / 2, 2, 230, -50);
                    assertEquals(locked, f.shown);
                    assertEquals(0, f.saves);
                }
            }
        });
    }

    @Test public void editingOneAxisPreservesTemporarilyClampedDimensionsOnTheOther() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Fixture f = new Fixture()) {
                f.prefs.horizontalBounds = "210:450:760:950";
                f.host.place();
                assertEquals(350 + f.view.y, f.shown.y);
                f.drag(759, 240, -60, 0);
                assertEquals("210:450:700:950", f.prefs.horizontalBounds);
                f.view.height += 300;
                f.host.place();
                assertEquals(450 + f.view.y, f.shown.y);
                f.view.setSize(900, 570);
                f.game.setLocation(64, 35);
                f.host.place();
                assertTrue(f.view.contains(f.shown));
                assertEquals(570, f.shown.height);
                assertEquals(1, f.saves);
                assertEquals("210:450:700:950", f.prefs.horizontalBounds);
            }
        });
    }

    @Test public void onlyCurrentSizingSettingsTriggerPlacement() throws Exception {
        Preferences config = new Preferences();
        AtlasService service = new AtlasService();
        AtomicInteger calls = new AtomicInteger();
        SwingUtilities.invokeAndWait(() -> {
            service.screen = new MapScreen(null, config, () -> WorldData.NONE);
            service.fullMap = new BigWindow(null, service.screen) {
                @Override void place() {
                    assertTrue(SwingUtilities.isEventDispatchThread());
                    calls.incrementAndGet();
                }
            };
        });
        try {
            for (String key : new String[]{"lockMapSize", "mapRightSize", "mapTopSize", "mapBottomSize",
                "mapLeftSize", "customMapWidth", "customMapHeight", "mapSizing", "verticalMap",
                "invertMapSide", "mapGap", "mapHorizontalBounds", "mapVerticalBounds"}) {
                ConfigChanged event = new ConfigChanged();
                event.setGroup(OuterFrameConfig.GROUP);
                event.setKey(key);
                service.onConfigChanged(event);
            }
            SwingUtilities.invokeAndWait(() -> assertEquals(7, calls.get()));
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                service.fullMap.dispose();
                service.screen.stop();
            });
        }
    }
}

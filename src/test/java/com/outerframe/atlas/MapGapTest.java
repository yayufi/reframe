package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig.Snap;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

/** Distances are measured along the desktop axes, independent of RuneLite stretch. */
public class MapGapTest {
    private static int distance(Rectangle game, Rectangle panel, Snap edge) {
        switch (edge) {
            case LEFT: return game.x - panel.x - panel.width;
            case RIGHT: return panel.x - game.x - game.width;
            case TOP: return game.y - panel.y - panel.height;
            case BOTTOM: return panel.y - game.y - game.height;
            default: throw new AssertionError(edge);
        }
    }

    private static void verifyGap(Rectangle game, Dimension logical, Rectangle view, Snap edge, int padding,
                                  int dx, int dy) {
        int gap = Math.max(0, Math.min(256, padding));
        boolean side = edge == Snap.LEFT || edge == Snap.RIGHT;
        double scale = side ? view.width / (double) logical.width : view.height / (double) logical.height;
        int length = side ? view.width : view.height;
        int room = edge == Snap.LEFT || edge == Snap.TOP
            ? (int) Math.round(((side ? logical.width : logical.height) - (side ? 765 : 503)) * scale)
            : length - (int) Math.round((side ? 765 : 503) * scale);
        int minimum = side ? 320 : 200;
        MapPlacement.alignGame(game, logical, view.getSize(), edge, padding, dx, dy);
        Rectangle actual = MapPlacement.physical(game, logical, view);
        Rectangle map = MapPlacement.resolve(game, logical, view, false, edge, padding);
        if (map != null) {
            assertTrue(view.contains(map));
            assertFalse(map.intersects(actual));
            assertTrue(map.width >= 320 && map.height >= 200);
        }
        if (room >= minimum) {
            assertNotNull(map);
            assertEquals(Math.min(room - minimum, gap), distance(actual, map, edge));
            assertEquals(side ? actual.y : actual.x, side ? map.y : map.x);
            assertEquals(side ? actual.height : actual.width, side ? map.height : map.width);
        } else if (view.width - Math.ceil(765.0 * view.width / logical.width) >= 320
                || view.height - Math.ceil(503.0 * view.height / logical.height) >= 200) {
            assertNotNull("An alternate edge fits", map);
        }
    }

    @Test
    public void preserveRequestedPixelsOnEveryEdgeAtFractionalScale() {
        Rectangle view = new Rectangle(-1920, 42, 1647, 1008);
        Dimension logical = new Dimension(1497, 916);
        for (int gap : new int[]{Integer.MIN_VALUE, 0, 7, 40, 64, 112, 192, 256, Integer.MAX_VALUE}) {
            for (Snap edge : Snap.values()) {
                verifyGap(new Rectangle(366, 72, 765, 503), logical, view, edge, gap, 0, 0);
            }
        }
    }

    @Test
    public void resizeAndScaleRetainEveryAvailablePixelOfPadding() {
        Random random = new Random(15600);
        for (int i = 0; i < 2000; i++) {
            Dimension logical = new Dimension(765 + random.nextInt(830), 503 + random.nextInt(510));
            double scale = 1 + random.nextInt(301) / 100.0;
            Rectangle view = new Rectangle(-311, -45, (int) (logical.width * scale), (int) (logical.height * scale));
            for (Snap edge : Snap.values()) {
                Rectangle game = new Rectangle(random.nextInt(logical.width - 764),
                    random.nextInt(logical.height - 502), 765, 503);
                verifyGap(game, logical, view, edge, random.nextInt(257), 0, 0);
                Rectangle center = new Rectangle((logical.width - 765) / 2, (logical.height - 503) / 2, 765, 503);
                verifyGap(center, logical, view, edge, random.nextInt(257), random.nextInt(), random.nextInt());
            }
        }
    }

    @Test
    public void offsetsStartAtTheFittedOriginOnEveryEdge() {
        Dimension logical = new Dimension(1247, 899);
        Dimension view = new Dimension(1592, 1148);
        Rectangle center = new Rectangle(241, 198, 765, 503);
        for (Snap edge : Snap.values()) {
            Rectangle fitted = new Rectangle(center);
            MapPlacement.alignGame(fitted, logical, view, edge);
            assertNotEquals(center, fitted);
            for (int step : new int[]{-1, 0, 1}) {
                Rectangle moved = new Rectangle(center);
                MapPlacement.alignGame(moved, logical, view, edge, MapPlacement.DEFAULT_GAP, step, -step);
                assertEquals(fitted.x + step, moved.x);
                assertEquals(fitted.y - step, moved.y);
            }
        }
    }

    @Test
    public void offsetsFollowTheFallbackDockOrUseCenterIfThereIsNoRoom() {
        Dimension shortView = new Dimension(1251, 680);
        Rectangle center = new Rectangle(243, 88, 765, 503);
        Rectangle fitted = new Rectangle(center);
        MapPlacement.alignGame(fitted, shortView, shortView, Snap.BOTTOM);
        assertTrue(fitted.x < center.x);
        Rectangle moved = new Rectangle(center);
        MapPlacement.alignGame(moved, shortView, shortView, Snap.BOTTOM, MapPlacement.DEFAULT_GAP, -1, 1);
        assertEquals(fitted.x - 1, moved.x);
        assertEquals(center.y + 1, moved.y);

        Dimension small = new Dimension(965, 603);
        Rectangle noDock = new Rectangle(100, 50, 765, 503);
        MapPlacement.alignGame(noDock, small, small, Snap.BOTTOM, 48, 12, -5);
        assertEquals(new Rectangle(112, 45, 765, 503), noDock);
        assertNull(MapPlacement.resolve(noDock, small, new Rectangle(small), false, Snap.BOTTOM, 48));
    }

    @Test
    public void shortHostUsesOneSideThenReturnsToRequestedEdge() {
        for (int height : new int[]{1008, 680, 1008}) {
            Rectangle view = new Rectangle(0, 0, 1251, height);
            Rectangle game = new Rectangle(243, (height - 503) / 2, 765, 503);
            MapPlacement.alignGame(game, view.getSize(), view.getSize(), Snap.BOTTOM, 64);
            Rectangle map = MapPlacement.resolve(game, view.getSize(), view, false, Snap.BOTTOM, 64);
            assertNotNull(map);
            assertEquals(64, distance(game, map, height == 680 ? Snap.RIGHT : Snap.BOTTOM));
            assertTrue(view.contains(map));
            assertFalse(game.intersects(map));
            assertEquals(game, MapPlacement.resolve(game, view.getSize(), view, true, Snap.BOTTOM, 64));
        }
    }

    @Test
    public void oppositeEdgeFitsOneExtraPixelAfterEndpointRounding() {
        // 503 × 1.5 rounds up, leaving 199 px below. At the far edge 133 × 1.5 rounds to 200 above.
        Dimension logical = new Dimension(765, 636);
        Rectangle view = new Rectangle(0, 0, 1148, 954);
        Rectangle game = new Rectangle(0, 0, 765, 503);
        MapPlacement.alignGame(game, logical, view.getSize(), Snap.BOTTOM, 60);
        Rectangle map = MapPlacement.resolve(game, logical, view, false, Snap.BOTTOM, 60);
        assertEquals(new Rectangle(0, 0, 1148, 200), map);
        assertEquals(0, distance(MapPlacement.physical(game, logical, view), map, Snap.TOP));
    }

    @Test
    public void scarceSpaceShrinksPaddingBeforeHidingMap() {
        for (int spare : new int[]{199, 200, 201, 245, 248, 255, 325}) {
            Rectangle view = new Rectangle(0, 0, 765, 503 + spare);
            Rectangle game = new Rectangle(0, 0, 765, 503);
            Rectangle map = MapPlacement.resolve(game, view.getSize(), view, false, Snap.BOTTOM, 48);
            if (spare < 200) {
                assertNull(map);
            } else {
                assertEquals(Math.min(48, spare - 200), distance(game, map, Snap.BOTTOM));
                assertTrue(map.height >= 200 && view.contains(map));
            }
        }
    }
}

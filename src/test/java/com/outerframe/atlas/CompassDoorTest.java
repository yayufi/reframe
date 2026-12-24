package com.outerframe.atlas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import org.junit.Test;
import static org.junit.Assert.*;

public class CompassDoorTest {
    private static BufferedImage render(int w, int h, boolean right) {
        BufferedImage image = new BufferedImage(w + 2, h + 2, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(Color.RED);
            CompassDoor.paint(g, new Rectangle(1, 1, w, h), right);
            assertEquals(Color.RED, g.getColor());
            assertTrue(g.getTransform().isIdentity());
            assertNull(g.getClip());
        } finally {
            g.dispose();
        }
        return image;
    }

    @Test public void stoneFrameHasOneContinuousThinEdgeFacingTheMap() {
        for (boolean right : new boolean[]{false, true}) {
            var image = render(210, 324, right);
            for (int y = 1; y <= 324; y++) {
                assertEquals(0xff130e09, image.getRGB(right ? 1 : 210, y));
                assertEquals(right ? 0xff806d50 : 0xff64533d, image.getRGB(right ? 2 : 209, y));
            }
            int trim = GameSkin.FRAME_EDGE.getRGB();
            assertEquals(trim, image.getRGB(right ? 210 : 1, 162));
            assertEquals(trim, image.getRGB(105, 1));
            assertEquals(trim, image.getRGB(105, 324));
        }
    }

    @Test public void clippingHoldsForEmptyTinyScaledAndTallDoors() {
        for (int[] size : new int[][]{{0, 0}, {1, 1}, {7, 4}, {210, 200}, {316, 487}, {210, 1000}}) {
            int w = size[0], h = size[1];
            for (boolean right : new boolean[]{false, true}) {
                var image = render(w, h, right);
                for (int y = 0; y < h + 2; y++) {
                    for (int x = 0; x < w + 2; x++) {
                        boolean inside = x > 0 && x <= w && y > 0 && y <= h;
                        assertEquals(inside ? 255 : 0, image.getRGB(x, y) >>> 24);
                    }
                }
            }
        }
    }

    @Test public void starFacetsTurnWithTheOppositeLeafAndKeepTheirVerticalPoints() {
        var left = render(210, 324, false);
        var right = render(210, 324, true);
        // The west point is lit underneath, the east point on top.
        assertTrue(red(left, 121, 165) > red(left, 121, 160) + 24);
        assertTrue(red(right, 90, 160) > red(right, 90, 165) + 24);
        // The vertical point and hub would both disappear if they had the ring's 24 px crop.
        assertTrue(red(left, 207, 112) > 68);
        assertTrue(red(right, 4, 213) > 68);
        assertTrue(red(left, 205, 163) > 68);
        assertTrue(red(right, 6, 162) > 68);
    }

    private static int red(BufferedImage image, int x, int y) {
        return (image.getRGB(x, y) >> 16) & 255;
    }
}

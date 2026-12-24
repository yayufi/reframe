package com.outerframe.atlas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import org.junit.Test;
import static org.junit.Assert.*;

public class CombatHeaderTest {
    private static final Rectangle TOP = new Rectangle(215, 5, 765, 32);

    private static BufferedImage paint(boolean left, boolean right) {
        BufferedImage image = new BufferedImage(1195, 42, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(Color.RED);
            CombatHeader.paint(g, TOP, left, right);
            assertEquals(Color.RED, g.getColor());
            assertTrue(g.getTransform().isIdentity());
            assertNull(g.getClip());
        } finally {
            g.dispose();
        }
        return image;
    }

    @Test public void platesCoverTheTrimAndOnlyOverlapEnabledPanels() {
        for (int mask = 0; mask < 4; mask++) {
            boolean left = (mask & 1) != 0, right = (mask & 2) != 0;
            BufferedImage image = paint(left, right);
            int start = TOP.x - (left ? 210 : 0);
            int end = TOP.x + TOP.width + (right ? 210 : 0);
            assertEquals(0xff110e0b, image.getRGB(start - 3, 20));
            assertEquals(0xff110e0b, image.getRGB(end + 2, 20));
            assertEquals(0xff110e0b, image.getRGB(start + 10, 2));
            assertEquals(0xff110e0b, image.getRGB(end - 11, 2));
            assertEquals(0xff110e0b, image.getRGB(start + 10, left ? 39 : 36));
            assertEquals(0xff110e0b, image.getRGB(end - 11, right ? 39 : 36));
            for (int x = 0; x < image.getWidth(); x++) {
                boolean plate = left && x >= start - 3 && x < start + 24
                    || right && x >= end - 24 && x < end + 3;
                if (!plate) assertEquals(0, image.getRGB(x, 37));
                assertEquals(0, image.getRGB(x, 40));
                if (x >= start + CombatHeader.INSET && x < end - CombatHeader.INSET)
                    assertEquals(GameSkin.FRAME_EDGE.getRGB(), image.getRGB(x, 36));
            }
        }
    }

    @Test public void cutsAreCenteredOnEachColumnWithConsistentLight() {
        BufferedImage image = paint(true, true);
        for (int x : new int[]{TOP.x - 105, TOP.x + TOP.width + 105}) {
            int y = TOP.y + 15;
            assertEquals(0xff211810, image.getRGB(x - 32, y));
            assertEquals(0xff211810, image.getRGB(x + 32, y));
            assertEquals(0xff150f0a, image.getRGB(x - 1, y - 1));
            assertEquals(0xff2d2118, image.getRGB(x + 1, y - 1));
            assertEquals(0xff271b10, image.getRGB(x - 1, y + 1));
            assertEquals(0xff503d29, image.getRGB(x + 1, y + 1));
        }
    }
}

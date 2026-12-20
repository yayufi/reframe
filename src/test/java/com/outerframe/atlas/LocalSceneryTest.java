package com.outerframe.atlas;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Map;
import net.runelite.api.IndexedSprite;
import net.runelite.api.ObjectComposition;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class LocalSceneryTest {
    @Test
    public void positionDeltasCrossChunksAndResetForNewDefinition() {
        byte[] packed = {
            5, (byte) 0xa2, 0x47, 42, // object 4, (9, 6, 2), type 10 facing 2
            3, 91, 0,                 // same object two tiles north, next chunk
            (byte) 0xff, (byte) 0xff, 1, 1, 0, 0, 0 // id += 32768, back to origin
        };
        var chunks = LocalScenery.decode(packed);
        assertEquals(3, chunks.size());
        var first = chunks.get(8).get(0);
        assertEquals(4, first.id);
        assertEquals(9, first.x);
        assertEquals(6, first.y);
        assertEquals(2, first.plane);
        assertEquals(10, first.type);
        assertEquals(2, first.direction);
        var second = chunks.get(9).get(0);
        assertEquals(4, second.id);
        assertEquals(8, second.y);
        assertEquals(22, second.type);
        assertEquals(3, second.direction);
        var last = chunks.get(0).get(0);
        assertEquals(32772, last.id);
        assertEquals(0, last.x | last.y | last.plane);
    }

    @Test(expected = IllegalArgumentException.class)
    public void positionBeyondFourthPlaneIsRejected() {
        LocalScenery.decode(new byte[]{1, (byte) 0xc0, 1, 0, 0, 0});
    }

    @Test
    public void spriteSnapshotKeepsOffsetsUnsignedIndicesAndTransparency() {
        var sprite = mock(IndexedSprite.class);
        byte[] pixels = {1, 0, (byte) 200, (byte) 255};
        int[] palette = new int[201];
        palette[0] = 0xffffff;
        palette[1] = 0x264519;
        palette[200] = 0x687da9;
        when(sprite.getWidth()).thenReturn(2);
        when(sprite.getHeight()).thenReturn(2);
        when(sprite.getOriginalWidth()).thenReturn(5);
        when(sprite.getOriginalHeight()).thenReturn(4);
        when(sprite.getOffsetX()).thenReturn(2);
        when(sprite.getOffsetY()).thenReturn(1);
        when(sprite.getPixels()).thenReturn(pixels);
        when(sprite.getPalette()).thenReturn(palette);
        var copy = LocalScenery.snapshot(new IndexedSprite[]{null, sprite});
        assertEquals(1, copy.size());
        var image = copy.get(1);
        pixels[0] = 0;
        palette[200] = 0;
        assertEquals(5, image.getWidth());
        assertEquals(4, image.getHeight());
        assertEquals(0, image.getRGB(0, 0));
        assertEquals(0xff264519, image.getRGB(2, 1));
        assertEquals(0, image.getRGB(3, 1));
        assertEquals(0xff687da9, image.getRGB(2, 2));
        assertEquals(0, image.getRGB(3, 2)); // out-of-range palette index
    }

    private static LocalScenery.Definition wall(String action) {
        ObjectComposition def = mock(ObjectComposition.class);
        when(def.getMapSceneId()).thenReturn(-1);
        when(def.getActions()).thenReturn(new String[]{null, "", "Hidden", action});
        return new LocalScenery.Definition(def);
    }

    @Test
    public void greyCornerAndRedDoorStayOnTheirOwnEdges() {
        BufferedImage image = new BufferedImage(16, 8, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            var corner = new LocalScenery.Location(1, 0, 0, 0, 2, 3);
            var door = new LocalScenery.Location(2, 1, 0, 0, 0, 1);
            LocalScenery.draw(graphics, corner, wall(null), Map.of(), 0, 0, 8, false);
            LocalScenery.draw(graphics, door, wall("Open"), Map.of(), 8, 0, 8, false);
        } finally {
            graphics.dispose();
        }
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                assertEquals(x < 2 || y >= 6 ? 0xffcccccc : 0, image.getRGB(x, y));
                assertEquals(y < 2 ? 0xffcc0000 : 0, image.getRGB(x + 8, y));
            }
        }
    }
}

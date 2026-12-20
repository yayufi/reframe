package com.outerframe.atlas;

import java.awt.image.BufferedImage;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class LocalTerrainTest {
    private static final byte[] PATH = {1, 80, 80, 80, 0};
    private static final byte[] TIMBER = {2, 3, 0};
    private static final byte[] WATER = {7, 104, 125, (byte) 170, 5, 2, 1, 0};
    private static final byte[] GRAY = {1, 80, 80, 80, 0};
    private static final byte[] WHITE = {1, (byte) 180, (byte) 180, (byte) 180, 0};
    private static final LocalTerrain PALETTE = LocalTerrain.palette(
        Map.of(0, GRAY, 1, WHITE), Map.of(0, PATH, 1, TIMBER, 2, WATER));

    private static LocalTerrain.Region uniform(int underlay) {
        ByteBuffer data = ByteBuffer.allocate(4096 * 10);
        for (int i = 0; i < 4096; i++) {
            data.putShort((short) (81 + underlay)).putShort((short) 0);
        }
        // The remaining three planes have an implicit height and no floor.
        return LocalTerrain.decode(data.array());
    }

    private static void floor(ByteBuffer src, int shape, int over, int flags) {
        if (flags != 0) src.putShort((short) (49 + flags));
        if (over != 0) src.putShort((short) (2 + shape)).putShort((short) over);
        src.putShort((short) 1).put((byte) 17);
    }

    @Test
    public void paintSourceColorsAndSkipHeight() {
        ByteBuffer src = ByteBuffer.allocate(40000);
        floor(src, 0, 1, 0);
        floor(src, 0, 2, 0);
        floor(src, 0, 3, 0);
        var regions = Map.of(0, LocalTerrain.decode(src.array()));
        var image = new BufferedImage(3, 1, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 3; y++) PALETTE.paint(image, y, 0, 1, 0, y, 0, regions);
        assertEquals(0xff474747, image.getRGB(0, 0));
        assertEquals(0xff4b2b19, image.getRGB(1, 0));
        assertEquals(0xff687da9, image.getRGB(2, 0));
        var withTextures = LocalTerrain.palette(Map.of(), Map.of(1, TIMBER),
            Map.of(3, new byte[]{1, (byte) 194, 18, 28, 1, 0, 0}));
        withTextures.paint(image, 0, 0, 1, 0, 1, 0, regions);
        assertEquals(0xff4b2b19, image.getRGB(0, 0));
    }

    @Test
    public void adjacentRegionsBlendWhenLoadedWithoutRetainingOldSeams() {
        var west = uniform(1);
        var east = uniform(2);
        var image = new BufferedImage(3, 1, BufferedImage.TYPE_INT_RGB);
        PALETTE.paint(image, 0, 0, 1, 63, 42, 0, Map.of(0, west));
        assertEquals(0xff505050, image.getRGB(0, 0));
        var both = Map.of(0, west, 256, east);
        PALETTE.paint(image, 0, 0, 1, 63, 42, 0, both);
        PALETTE.paint(image, 1, 0, 1, 64, 42, 0, both);
        PALETTE.paint(image, 2, 0, 1, 95, 42, 0, both);
        assertEquals(0xff828282, image.getRGB(0, 0)); // 5 west, 5 east
        assertEquals(0xff8c8c8c, image.getRGB(1, 0)); // 4 west, 6 east
        assertEquals(0xffb4b4b4, image.getRGB(2, 0));
    }

    @Test
    public void scaledMaskAndSubimageClipping() {
        ByteBuffer src = ByteBuffer.allocate(40000);
        src.putShort((short) 82);
        floor(src, 4, 1, 0);
        var regions = Map.of(0, LocalTerrain.decode(src.array()));
        var target = new BufferedImage(14, 11, BufferedImage.TYPE_INT_ARGB);
        var dst = target.getSubimage(3, 2, 8, 8);
        PALETTE.paint(dst, 0, 0, 8, 0, 0, 0, regions);
        for (int x = 0; x < 8; x++) {
            for (int y = 0; y < 8; y++) {
                assertEquals(x / 2 <= y / 2 ? 0xff474747 : 0xff505050, dst.getRGB(x, y));
            }
        }
        PALETTE.paint(dst, -2, 7, 4, 0, 0, 0, regions);
        assertEquals(0xff505050, dst.getRGB(0, 7));
        assertEquals(0, target.getRGB(2, 9));
        assertEquals(0, target.getRGB(3, 10));
    }

    @Test
    public void bridgePaintsOverRiverAndFloorAboveIsIndependent() {
        ByteBuffer src = ByteBuffer.allocate(40000);
        floor(src, 0, 3, 0);
        src.position(src.position() + 4095 * 2);
        floor(src, 4, 2, 2);
        src.position(src.position() + 4095 * 2);
        floor(src, 0, 1, 0);
        var region = LocalTerrain.decode(src.array());
        assertEquals(2, region.settings(0, 0, 1));
        var target = new BufferedImage(4, 4, BufferedImage.TYPE_4BYTE_ABGR);
        PALETTE.paint(target, 0, 0, 4, 0, 0, 0, Map.of(0, region));
        assertEquals(0xff4b2b19, target.getRGB(0, 0));
        assertEquals(0xff687da9, target.getRGB(3, 0));
        PALETTE.paint(target, 0, 0, 4, 0, 0, 1, Map.of(0, region));
        assertEquals(0xff474747, target.getRGB(3, 0));
    }

    @Test(expected = BufferUnderflowException.class)
    public void truncatedRegionFailsBeforePublishing() {
        LocalTerrain.decode(new byte[12]);
    }
}

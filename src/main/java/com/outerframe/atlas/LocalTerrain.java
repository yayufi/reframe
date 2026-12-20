package com.outerframe.atlas;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.awt.image.SinglePixelPackedSampleModel;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

/**
 * Ground only. Decoded coordinates are east, north, and floor. Raster coordinates
 * grow to the right and down. Palette and floor-mask conventions follow RuneLite's
 * cache MapImageDumper and JagexColor (see META-INF/LICENSE-runelite).
 */
final class LocalTerrain {
    private static final int SIDE = 64;
    private static final int AREA = SIDE * SIDE;
    private static final int STRIDE = SIDE + 1;

    private final long[] ground;
    private final int[] surface;

    private LocalTerrain(long[] ground, int[] surface) {
        this.ground = ground;
        this.surface = surface;
    }

    static final class Region {
        private final short[] base = new short[4 * AREA];
        private final short[] cover = new short[4 * AREA];
        private final byte[] shape = new byte[4 * AREA];
        private final byte[] flags = new byte[4 * AREA];
        private final long[][] sums = new long[4][];
        private LocalTerrain owner;

        int settings(int x, int y, int plane) {
            return flags[plane * AREA + x * SIDE + y] & 255;
        }

        // Prefix sums stay local to one region, so a newly available neighbour
        // automatically contributes to the next render without invalidating this one.
        private synchronized long[] prefix(LocalTerrain palette, int plane) {
            if (owner != palette) {
                Arrays.fill(sums, null);
                owner = palette;
            }
            if (sums[plane] == null) {
                long[] out = new long[STRIDE * STRIDE];
                for (int x = 0; x < SIDE; x++) {
                    long column = 0;
                    for (int y = 0; y < SIDE; y++) {
                        int id = base[plane * AREA + x * SIDE + y] & 65535;
                        if (id < palette.ground.length) {
                            column += palette.ground[id];
                        }
                        int at = (x + 1) * STRIDE + y + 1;
                        out[at] = column + out[at - STRIDE];
                    }
                }
                sums[plane] = out;
            }
            return sums[plane];
        }
    }

    static Region decode(byte[] file0) {
        ByteBuffer src = ByteBuffer.wrap(file0);
        Region result = new Region();
        for (int i = 0; i < 4 * AREA; i++) {
            while (true) {
                int attribute = src.getShort() & 65535;
                if (attribute <= 1) {
                    if (attribute == 1) {
                        src.get(); // Explicit height does not affect the top-down map.
                    }
                    break;
                }
                if (attribute <= 49) {
                    result.shape[i] = (byte) (attribute - 2);
                    result.cover[i] = src.getShort();
                } else if (attribute <= 81) {
                    result.flags[i] = (byte) (attribute - 49);
                } else {
                    result.base[i] = (short) (attribute - 81);
                }
            }
        }
        return result;
    }

    static LocalTerrain palette(Map<Integer, byte[]> underlays, Map<Integer, byte[]> overlays) {
        return palette(underlays, overlays, Collections.emptyMap());
    }

    static LocalTerrain palette(Map<Integer, byte[]> underlays, Map<Integer, byte[]> overlays,
                                Map<Integer, byte[]> textures) {
        long[] ground = new long[length(underlays)];
        int[] surface = new int[length(overlays)];
        underlays.forEach((id, bytes) -> {
            if (bytes != null && bytes.length >= 4 && bytes[0] == 1) {
                int hsl = hsl(rgb24(ByteBuffer.wrap(bytes, 1, 3)), true);
                // All four sums fit in 16 bits over the 10x10 blend window.
                // Intermediate overflow in a larger prefix cancels on subtraction.
                ground[id + 1] = (1L << 48) + ((hsl >> 16) + 256L << 32)
                    + ((long) (hsl >> 8 & 255) << 16) + (hsl & 255);
            }
        });
        overlays.forEach((id, bytes) -> {
            if (bytes != null && bytes.length > 0) {
                surface[id + 1] = overlay(bytes, textures);
            }
        });
        return new LocalTerrain(ground, surface);
    }

    private static int length(Map<Integer, byte[]> definitions) {
        int last = 0;
        for (int id : definitions.keySet()) {
            if (id < 0 || id >= 65535) {
                throw new IllegalArgumentException("Invalid floor definition " + id);
            }
            last = Math.max(last, id + 1);
        }
        return last + 1;
    }

    private static int rgb24(ByteBuffer src) {
        return ((src.getShort() & 65535) << 8) | src.get() & 255;
    }

    private static int overlay(byte[] bytes, Map<Integer, byte[]> textures) {
        int primary = 0, secondary = -1, texture = -1;
        ByteBuffer src = ByteBuffer.wrap(bytes);
        while (src.hasRemaining()) {
            int code = src.get() & 255;
            if (code == 0) break;
            if (code == 1) primary = rgb24(src);
            else if (code == 2) texture = src.get() & 255;
            else if (code == 7) secondary = rgb24(src);
            else if (code != 5 && code != 8) break;
        }
        if (secondary >= 0) {
            return shade(hsl(secondary, false), false);
        }
        if (texture >= 0) {
            byte[] definition = textures.get(texture);
            if (definition != null && definition.length >= 4) {
                // Since rev 233 the first field is the texture sprite, followed by packed HSL.
                int packed = ByteBuffer.wrap(definition).getShort(2) & 65535;
                return rgb((packed >> 10) * 4, (packed >> 7 & 7) * 32, (int) ((packed & 127) * 2 * .898));
            }
            return textureFallback(texture);
        }
        return primary == 0xff00ff ? 0 : shade(hsl(primary, false), true);
    }

    // Small fallback swatches for floors that specify a texture without map RGB.
    private static int textureFallback(int texture) {
        switch (texture) {
            case 2: return 0xff464646;
            case 3: return 0xff4b2b19;
            case 11: return 0xff3e3e3e;
            case 15: return 0xff666666;
            case 17: return 0xff6096db;
            case 23: case 120: return 0xff302a1d;
            case 25: return 0xff326e57;
            case 31: return 0xfff07c15;
            case 35: return 0xff857350;
            case 43: return 0xff595959;
            case 46: return 0xff545454;
            case 47: return 0xffa29b87;
            case 51: return 0xff7e512a;
            case 91: return 0xffcccccc;
            case 116: return 0xff413327;
            case 117: return 0xff453e36;
            case 118: return 0xff645a4d;
            case 119: return 0xff303030;
            default: return 0xff57483b;
        }
    }

    private static int hsl(int color, boolean base) {
        double r = (color >> 16) / 256.0, g = (color >> 8 & 255) / 256.0, b = (color & 255) / 256.0;
        double lo = Math.min(r, Math.min(g, b)), hi = Math.max(r, Math.max(g, b));
        double delta = hi - lo, light = (hi + lo) * .5;
        double hue = 0, saturation = 0;
        if (delta > 0) {
            hue = (hi == r ? (g - b) / delta : hi == g ? 2 + (b - r) / delta : 4 + (r - g) / delta) / 6;
            saturation = delta / (2 * Math.min(light, 1 - light));
        }
        int weight = Math.max(1, (int) (saturation * Math.min(light, 1 - light) * 512));
        int h = base ? (int) (weight * hue) * 256 / weight : (int) (256 * hue);
        return h << 16 | Math.min(255, (int) (saturation * 256)) << 8 | (int) (light * 256);
    }

    private static int shade(int hsl, boolean darken) {
        int l = hsl & 255;
        return rgb(hsl >> 16, hsl >> 8 & 255, darken ? Math.max(2, (int) (l * .898)) : l);
    }

    private static int rgb(int hue, int saturation, int light) {
        double h = (hue & 255) * (6.0 / 256);
        double c = (128 - Math.abs(light - 128)) * saturation / 128.0;
        double x = c * (1 - Math.abs(h % 2 - 1));
        double low = light - c * .5;
        int a = (int) (low + c), b = (int) (low + x), d = (int) low;
        switch ((int) h) {
            case 0: return 0xff000000 | a << 16 | b << 8 | d;
            case 1: return 0xff000000 | b << 16 | a << 8 | d;
            case 2: return 0xff000000 | d << 16 | a << 8 | b;
            case 3: return 0xff000000 | d << 16 | b << 8 | a;
            case 4: return 0xff000000 | b << 16 | d << 8 | a;
            default: return 0xff000000 | a << 16 | d << 8 | b;
        }
    }

    private int blended(int wx, int wy, int plane, Map<Integer, Region> regions) {
        long sum = 0;
        // The rolling window adds +5 and then drops -5 before the tile is drawn.
        int right = wx + 6, north = wy + 6;
        for (int x = wx - 4; x < right; x = (x | 63) + 1) {
            int x0 = x & 63, x1 = Math.min(64, right - (x & ~63));
            for (int y = wy - 4; y < north; y = (y | 63) + 1) {
                Region region = regions.get((x >> 6) * 256 + (y >> 6));
                if (region == null) continue;
                int y0 = y & 63, y1 = Math.min(64, north - (y & ~63));
                long[] prefix = region.prefix(this, plane);
                sum += prefix[x1 * STRIDE + y1] - prefix[x1 * STRIDE + y0]
                    - prefix[x0 * STRIDE + y1] + prefix[x0 * STRIDE + y0];
            }
        }
        int count = (int) (sum >>> 48);
        if (count == 0) return 0;
        return rgb(((int) (sum >> 32 & 65535) - 256 * count) / count,
            (int) (sum >> 16 & 65535) / count, (int) (sum & 65535) / count);
    }

    void paint(BufferedImage target, int px, int py, int pixelsPerTile, int worldX, int worldY,
               int plane, Map<Integer, Region> regions) {
        Region region = regions.get((worldX >> 6) * 256 + (worldY >> 6));
        if (region == null || plane < 0 || plane > 3 || pixelsPerTile <= 0) return;
        int tile = (worldX & 63) * SIDE + (worldY & 63);
        boolean bridge = (region.flags[AREA + tile] & 2) != 0;
        int z = bridge ? plane + 1 : plane;
        if (z > 3) return;
        if ((region.flags[plane * AREA + tile] & 24) == 0) {
            if (bridge && plane == 0) {
                layer(target, px, py, pixelsPerTile, worldX, worldY, 0, regions, region, tile);
            }
            layer(target, px, py, pixelsPerTile, worldX, worldY, z, regions, region, tile + z * AREA);
        }
        if (z < 3 && (region.flags[(plane + 1) * AREA + tile] & 8) != 0) {
            layer(target, px, py, pixelsPerTile, worldX, worldY, z + 1, regions, region, tile + (z + 1) * AREA);
        }
    }

    private void layer(BufferedImage dst, int left, int top, int size, int x, int y, int z,
                       Map<Integer, Region> regions, Region region, int tile) {
        int overlay = region.cover[tile] & 65535;
        int shape = region.shape[tile] & 255;
        int front = overlay < surface.length ? surface[overlay] : 0;
        int back = region.base[tile] == 0 || (overlay != 0 && shape < 4) ? 0 : blended(x, y, z, regions);
        if (front == 0 && back == 0) return;
        int bottom = Math.min(top + size, dst.getHeight()), right = Math.min(left + size, dst.getWidth());
        int first = Math.max(0, left), start = Math.max(0, top);
        if (first >= right || start >= bottom) return;
        int[] buffer = null;
        int origin = 0, stride = 0;
        if (dst.getType() == BufferedImage.TYPE_INT_ARGB || dst.getType() == BufferedImage.TYPE_INT_RGB
                || dst.getType() == BufferedImage.TYPE_INT_ARGB_PRE) {
            var raster = dst.getRaster();
            DataBufferInt ints = (DataBufferInt) raster.getDataBuffer();
            buffer = ints.getData();
            stride = ((SinglePixelPackedSampleModel) raster.getSampleModel()).getScanlineStride();
            origin = ints.getOffset() - raster.getSampleModelTranslateY() * stride - raster.getSampleModelTranslateX();
        }
        for (int py = start; py < bottom; py++) {
            if (shape < 4 && buffer != null) {
                int offset = origin + py * stride;
                Arrays.fill(buffer, offset + first, offset + right, overlay == 0 ? back : front);
                continue;
            }
            for (int px = first; px < right; px++) {
                int color = overlay != 0 && mask(shape, size, px - left, py - top) ? front : back;
                if (color == 0) continue;
                if (buffer == null) dst.setRGB(px, py, color);
                else buffer[origin + py * stride + px] = color;
            }
        }
    }

    private static boolean mask(int code, int size, int x, int y) {
        int shape = code >> 2, rotation = code & 3;
        if (shape >= 9) {
            rotation = (rotation + (shape == 9 ? 1 : 3)) & 3;
            shape = shape == 11 ? 8 : 1;
        }
        // OSRS tiles are four source pixels wide. At high zoom keep the same
        // pixel edges as map-scene sprites. At low zoom sample each quadrant.
        x = size == 1 ? 1 : x * 4 / size;
        y = size == 1 ? 1 : y * 4 / size;
        size = 4;
        int last = size - 1;
        if (shape == 6) {
            int position = (rotation & 1) == 0 ? x : y;
            return rotation < 2 ? position <= size / 2 : position >= size / 2;
        }
        int a = rotation == 0 ? x : rotation == 1 ? y : rotation == 2 ? last - x : last - y;
        int b = rotation == 0 ? y : rotation == 1 ? last - x : rotation == 2 ? last - y : x;
        switch (shape) {
            case 1: return a <= b;
            case 2: return a <= (last - b) / 2;
            case 3: return last - a <= (last - b) / 2;
            case 4: return (rotation & 1) == 0 ? a >= (last - b) / 2 : 2 * a >= last - b;
            case 5: return (rotation & 1) == 0 ? last - a >= (last - b) / 2 : 2 * (last - a) >= last - b;
            case 7: return a <= b - size / 2;
            case 8: return a >= b - size / 2;
            default: return true;
        }
    }
}

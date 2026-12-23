package com.outerframe.atlas;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/**
 * In-memory index of the local map artwork. Read this once off the client
 * thread. Each entry is an independent zlib stream for a 256 px region.
 * The caller owns the decoded image and decides how long to cache it.
 */
public final class PackedMapTiles {
    private static final int MAGIC = 0x524D5031; // RMP1
    private final int[] argb;
    private final long[] patterns;
    private final Map<Integer,byte[]> data = new HashMap<>();

    public static PackedMapTiles open() throws IOException {
        return read(PackedMapTiles.class.getResourceAsStream("/com/outerframe/atlas/terrain.dat"));
    }

    static PackedMapTiles read(InputStream source) throws IOException {
        if (source == null) throw new IOException("Missing local map artwork");
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(source))) {
            return new PackedMapTiles(in);
        }
    }

    private static int count(DataInputStream in, int limit) throws IOException {
        int n = in.readInt();
        if (n < 1 || n > limit) throw new IOException("Invalid local map length");
        return n;
    }

    private PackedMapTiles(DataInputStream in) throws IOException {
        if (in.readInt() != MAGIC) throw new IOException("Unknown local map format");
        argb = new int[count(in, 1 << 20)];
        for (int i = 0; i < argb.length; i++) argb[i] = in.readInt();
        patterns = new long[count(in, 1 << 20)];
        for (int i = 0; i < patterns.length; i++) patterns[i] = in.readLong();
        byte[][] images = new byte[count(in, 65536)][];
        int remaining = 32 << 20;
        for (int i = 0; i < images.length; i++) {
            int size = count(in, Math.min(remaining, 262144));
            remaining -= size;
            images[i] = new byte[size];
            in.readFully(images[i]);
        }
        int entries = count(in, 65536);
        for (int i = 0; i < entries; i++) {
            int key = in.readInt(), id = in.readInt();
            if (id < 0 || id >= images.length || data.put(key, images[id]) != null) {
                throw new IOException("Invalid local map index");
            }
        }
        if (in.read() != -1) throw new IOException("Trailing local map bytes");
    }

    /** Share the compressed pictures. Read every source from the untouched index so
     * that moving adjacent squares never replaces one still needed by another. */
    private PackedMapTiles(PackedMapTiles original, Map<Integer, Integer> moves) {
        argb = original.argb;
        patterns = original.patterns;
        data.putAll(original.data);
        for (int from : moves.keySet()) data.remove(from);
        moves.forEach((from, to) -> {
            byte[] picture = original.data.get(from);
            if (picture != null) data.put(to, picture);
            else data.remove(to);
        });
    }

    PackedMapTiles relocated(Map<Integer, Integer> moves) {
        return new PackedMapTiles(this, moves);
    }

    private byte[] lookup(int mapId, int x, int y) {
        if ((mapId & ~65535) != 0 || ((x | y) & ~255) != 0) return null;
        return data.get((mapId << 16) | (x << 8) | y);
    }

    public boolean contains(int mapId, int x, int y) {
        return lookup(mapId, x, y) != null;
    }

    /** Sheet IDs include the floor offset. An unmapped region returns null. */
    public BufferedImage load(int mapId, int x, int y) throws IOException {
        byte[] packed = lookup(mapId, x, y);
        if (packed == null) return null;
        Inflater inflater = new Inflater();
        try (var stream = new InflaterInputStream(new ByteArrayInputStream(packed), inflater, 8192)) {
            byte[] raw = stream.readNBytes(1 << 19);
            if (!inflater.finished() || inflater.getRemaining() != 0) throw new IOException("Invalid map image");
            return decode(new Reader(raw));
        } catch (IndexOutOfBoundsException e) {
            throw new IOException("Corrupt map artwork", e);
        } finally {
            inflater.end();
        }
    }

    private static final class Reader {
        private final byte[] bytes;
        private int at;
        Reader(byte[] bytes) { this.bytes = bytes; }
        int next() { return bytes[at++] & 255; }
        // Up to 21 bits, little-endian groups of seven.
        int number() throws IOException {
            int a = next();
            if (a < 128) return a;
            int b = next();
            if (b < 128) return (a & 127) | (b << 7);
            int c = next();
            if (c > 127) throw new IOException("Invalid map integer");
            return (a & 127) | ((b & 127) << 7) | (c << 14);
        }
    }

    private BufferedImage decode(Reader in) throws IOException {
        int colors = in.number();
        if (colors == 0 || colors > 65536) throw new IOException("Invalid map palette");
        int[] palette = new int[colors];
        // Most map tiles are fully opaque. Only request alpha blending when
        // the source contains transparency, such as a floor above ground.
        int type = BufferedImage.TYPE_INT_RGB;
        for (int i = 0; i < colors; i++) {
            palette[i] = argb[in.number()];
            if ((palette[i] >>> 24) != 255) type = BufferedImage.TYPE_INT_ARGB;
        }
        var image = new BufferedImage(256, 256, type);
        int[] pixels = ((DataBufferInt)image.getRaster().getDataBuffer()).getData();
        int[] block = new int[16];
        for (int y = 0; y < 65536; y += 1024) {
            for (int x = y; x < y + 256; x += 4) {
                int solid = in.next();
                if (solid < 255) {
                    int color = palette[solid];
                    for (int row = x; row < x + 1024; row += 256) {
                        pixels[row] = pixels[row + 1] = pixels[row + 2] = pixels[row + 3] = color;
                    }
                    continue;
                }
                // The 16 nibbles index local colours in first-appearance order.
                long bits = patterns[in.number()];
                int count = 0;
                for (int p = 0; p < 16; p++) {
                    int id = (int)bits & 15;
                    bits >>>= 4;
                    if (id == count) block[count++] = palette[colors <= 256 ? in.next() : in.number()];
                    else if (id > count) throw new IOException("Invalid map pattern");
                    pixels[x + (p / 4) * 256 + p % 4] = block[id];
                }
            }
        }
        if (in.at != in.bytes.length) throw new IOException("Trailing map pixels");
        return image;
    }
}

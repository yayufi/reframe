import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

/**
 * Offline build tool for previously verified World Map Plus PNG packs.
 * Run on JDK 11+ with java -Xmx512m PackMaps.java packs terrain.dat
 * Input folders should contain the map pack ZIP files and no other ZIPs.
 * Leaves the original files and all pixels intact. Does not use the network.
 */
public final class PackMaps {
    private static final int MAGIC = 0x524D5031; // RMP1

    private static class Tile {
        final byte[] png;
        final int hash;
        int id;
        Tile(byte[] bytes) { png = bytes; hash = Arrays.hashCode(bytes); }
        public int hashCode() { return hash; }
        public boolean equals(Object o) {
            return o instanceof Tile && Arrays.equals(png, ((Tile)o).png);
        }
    }

    // Encounter order resolves ties. Frequent IDs get the shortest integer codes.
    private static final class Table<T> {
        final Map<T,Integer> ids = new LinkedHashMap<>();
        final List<T> entries = new ArrayList<>();
        void count(T key) { ids.merge(key, 1, Integer::sum); }
        void finish() {
            entries.addAll(ids.keySet());
            entries.sort(Comparator.<T>comparingInt(ids::get).reversed());
            for (int i = 0; i < entries.size(); i++) ids.put(entries.get(i), i);
        }
    }

    private final Table<Integer> colors = new Table<>();
    private final Table<Long> shapes = new Table<>();
    private final Map<Integer,Integer> index = new TreeMap<>();
    private final Map<Tile,Tile> unique = new LinkedHashMap<>();

    private void read(Path path) throws IOException {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            List<? extends ZipEntry> entries = Collections.list(zip.entries());
            entries.sort(Comparator.comparing(ZipEntry::getName));
            for (ZipEntry entry : entries) {
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (!name.matches("[0-9]+/[0-9]+_[0-9]+[.]png")) throw new IOException(name);
                String[] parts = name.substring(0, name.length() - 4).split("[/_]");
                int map = Integer.parseInt(parts[0]), x = Integer.parseInt(parts[1]), y = Integer.parseInt(parts[2]);
                if (map > 65535 || x > 255 || y > 255 || entry.getSize() > 1048576) throw new IOException(name);
                Tile tile;
                try (InputStream in = zip.getInputStream(entry)) { tile = new Tile(in.readAllBytes()); }
                tile.id = unique.size();
                tile = unique.computeIfAbsent(tile, t -> t);
                int key = (map << 16) | (x << 8) | y;
                if (index.putIfAbsent(key, tile.id) != null) throw new IOException("Duplicate " + name);
            }
        }
    }

    private static void integer(ByteArrayOutputStream out, int n) {
        while (n >= 128) {
            out.write((n & 127) | 128);
            n >>>= 7;
        }
        out.write(n);
    }

    /**
     * Each tile contains 64x64 game squares. A square is a 4x4 pixel pattern.
     * Its 16 nibbles select colours in first-appearance order. Reusing the
     * same pattern for different palettes helps preserve fine colour gradients.
     */
    private byte[] encode(Tile tile, boolean counting) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(tile.png));
        if (image == null || image.getWidth() != 256 || image.getHeight() != 256) {
            throw new IOException("Expected a 256 x 256 PNG");
        }
        int[] pixels = image.getRGB(0, 0, 256, 256, null, 0, 256);
        int[] block = new int[16], local = new int[16];
        var palette = new LinkedHashMap<Integer,Integer>();
        var out = new ByteArrayOutputStream(8192);
        if (!counting) {
            for (int rgb : pixels) palette.putIfAbsent(rgb, palette.size());
            integer(out, palette.size());
            for (int rgb : palette.keySet()) integer(out, colors.ids.get(rgb));
        }
        for (int y = 0; y < 256; y += 4) {
            for (int x = 0; x < 256; x += 4) {
                int distinct = 0;
                long shape = 0;
                for (int i = 0; i < 16; i++) {
                    int color = pixels[(y + i / 4) * 256 + x + i % 4];
                    int k = 0;
                    while (k < distinct && block[k] != color) k++;
                    if (k == distinct) block[distinct++] = color;
                    shape |= (long)k << (i * 4);
                }
                if (counting) {
                    shapes.count(shape);
                    for (int j = 0; j < distinct; j++) colors.count(block[j]);
                } else {
                    for (int j = 0; j < distinct; j++) local[j] = palette.get(block[j]);
                    if (shape == 0 && local[0] < 255) {
                        out.write(local[0]);
                    } else {
                        out.write(255);
                        integer(out, shapes.ids.get(shape));
                        for (int j = 0; j < distinct; j++) {
                            if (palette.size() <= 256) out.write(local[j]);
                            else integer(out, local[j]);
                        }
                    }
                }
            }
        }
        return out.toByteArray();
    }

    private void write(Path destination) throws IOException {
        if (index.isEmpty()) throw new IOException("No tiles");
        for (Tile tile : unique.values()) encode(tile, true);
        colors.finish();
        shapes.finish();
        System.out.printf("%d tiles, %d unique images, %d colours, %d patterns%n",
            index.size(), unique.size(), colors.entries.size(), shapes.entries.size());
        Deflater deflate = new Deflater(9);
        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(destination)))) {
            out.writeInt(MAGIC);
            out.writeInt(colors.entries.size());
            for (int argb : colors.entries) out.writeInt(argb);
            out.writeInt(shapes.entries.size());
            for (long shape : shapes.entries) out.writeLong(shape);
            out.writeInt(unique.size());
            byte[] work = new byte[262144];
            for (Tile tile : unique.values()) {
                byte[] src = encode(tile, false);
                deflate.reset();
                deflate.setInput(src);
                deflate.finish();
                int bytes = deflate.deflate(work);
                if (!deflate.finished()) throw new IOException("Oversized tile");
                out.writeInt(bytes);
                out.write(work, 0, bytes);
            }
            out.writeInt(index.size());
            for (var entry : index.entrySet()) {
                out.writeInt(entry.getKey());
                out.writeInt(entry.getValue());
            }
        } finally {
            deflate.end();
        }
        System.out.printf("Wrote %s (%d bytes)%n", destination, Files.size(destination));
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("PackMaps.java packs terrain.dat");
        ImageIO.setUseCache(false);
        PackMaps pack = new PackMaps();
        try (var files = Files.list(Path.of(args[0]))) {
            for (Path zip : files.filter(p -> p.toString().endsWith(".zip")).sorted().toArray(Path[]::new)) {
                pack.read(zip);
            }
        }
        pack.write(Path.of(args[1]));
    }
}

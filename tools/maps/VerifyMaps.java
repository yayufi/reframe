import com.outerframe.atlas.PackedMapTiles;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.zip.*;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Run with java -Xmx512m -cp path/to/plugin.jar VerifyMaps.java packs */
public final class VerifyMaps {
    public static void main(String[] args) throws IOException {
        ImageIO.setUseCache(false);
        var tiles = new ArrayList<int[]>();
        long start = System.nanoTime();
        var source = PackedMapTiles.open();
        System.out.printf("Open time %.2f ms%n", (System.nanoTime()-start)/1e6);
        int[] p = new int[65536], q = new int[65536];
        try (var stream = Files.list(Path.of(args[0]))) {
            for (Path path : stream.filter(f -> f.toString().endsWith(".zip")).sorted().toArray(Path[]::new)) {
                try (ZipFile z = new ZipFile(path.toFile())) {
                    for (var entry : Collections.list(z.entries())) {
                        if (entry.isDirectory()) continue;
                        String name = entry.getName();
                        int[] key = Arrays.stream(name.substring(0, name.length()-4).split("[/_]"))
                            .mapToInt(Integer::parseInt).toArray();
                        if (!source.contains(key[0], key[1], key[2])) throw new AssertionError(name);
                        BufferedImage image = source.load(key[0], key[1], key[2]);
                        image.getRGB(0, 0, 256, 256, p, 0, 256);
                        try (InputStream in = z.getInputStream(entry)) {
                            ImageIO.read(in).getRGB(0, 0, 256, 256, q, 0, 256);
                        }
                        if (!Arrays.equals(p, q)) throw new AssertionError("Pixel mismatch " + name);
                        tiles.add(key);
                    }
                }
            }
        }
        if (tiles.isEmpty()) throw new AssertionError("No images");
        var absent = new int[][] {{65535, 1, 1},{0,-1,0},{0,50,306},{0,306,50},{65536,50,50}};
        for (int[] k : absent) {
            if (source.contains(k[0], k[1], k[2]) || source.load(k[0], k[1], k[2])!=null) {
                throw new AssertionError("Invalid coordinates accepted");
            }
        }
        System.out.printf("%d images, %d ARGB pixels, all matched%n", tiles.size(), tiles.size()*65536L);
        Collections.shuffle(tiles, new Random(123456));
        long[] nanos = new long[tiles.size()];
        int hash = 0;
        for (int i = 0; i < tiles.size(); i++) {
            int[] k = tiles.get(i);
            long then = System.nanoTime();
            BufferedImage im = source.load(k[0], k[1], k[2]);
            nanos[i] = System.nanoTime() - then;
            hash = 31*hash+im.getRGB(125,125);
        }
        Arrays.sort(nanos);
        System.out.printf(Locale.ROOT, "Decoder %.3f ms per tile, median %.3f ms, p95 %.3f ms, p99 %.3f ms, hash %08x%n",
            Arrays.stream(nanos).average().getAsDouble()/1e6, nanos[tiles.size()/2]/1e6,
            nanos[tiles.size()*95/100]/1e6, nanos[tiles.size()*99/100]/1e6, hash);
    }
}

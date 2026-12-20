package com.outerframe.atlas;

import com.google.gson.Gson;
import com.outerframe.OuterFrameConfig;
import com.outerframe.atlas.plus.map.MapCatalog;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlusTerrainTest {
    @Test public void malformedAndMissingPicturesAreRejected() throws Exception {
        assertThrows(IOException.class, () -> PackedMapTiles.read(null));
        assertThrows(IOException.class, () -> PackedMapTiles.read(new ByteArrayInputStream(new byte[12])));
        var pictures = PackedMapTiles.open();
        assertNull(pictures.load(0, -1, 50));
        assertFalse(pictures.contains(65536, 50, 50));
        assertTrue(pictures.contains(0, 50, 50));
        assertEquals(256, pictures.load(0, 50, 50).getWidth());
        assertTrue(pictures.contains(46, 2856 >> 6, 9569 >> 6));
        assertTrue(pictures.contains(23, 2480 >> 6, 5176 >> 6));
    }

    @Test public void fourOverviewsAndFullScalePicturesAreReadyOffline() throws Exception {
        var catalog = MapCatalog.load(new Gson());
        var source = PackedMapTiles.open();
        SwingUtilities.invokeAndWait(() -> {
            var terrain = new PlusTerrain(source, catalog, Runnable::run, () -> {});
            var view = new MapView(null, new OuterFrameConfig() {});
            var canvas = new BufferedImage(768, 544, BufferedImage.TYPE_INT_RGB);
            var g = canvas.createGraphics();
            try {
                var surface = new BaseMap(0, "Gielinor Surface", 960, 2048, 4032, 4224, 2496, 3328, 0);
                view.setMaps(new BaseMaps(List.of(surface)));
                view.setSize(768, 544);
                assertTrue(terrain.handles(surface));
                assertFalse(terrain.handles(new BaseMap(0, "Different", 0, 0, 1, 1, 0, 0, 0)));
                for (int floor = 0; floor < 4; floor++) {
                    var image = terrain.overview(20000 * floor);
                    assertEquals(768, image.getWidth());
                    assertEquals(544, image.getHeight());
                }
                assertNull(terrain.overview(23));
                for (int zoom : new int[]{-2, 3}) {
                    view.centerX = zoom < 0 ? 2496 : 3222;
                    view.centerY = zoom < 0 ? 3136 : 3218;
                    view.zoom = view.targetZoom = zoom;
                    for (int i = 0; i < 12; i++) {
                        assertTrue(terrain.paint(g, view));
                        if (view.whole && view.drawnTiles > 0) break;
                    }
                    assertTrue(view.whole);
                    assertTrue(view.drawnTiles > 0);
                    assertEquals(zoom >= 0, view.showsLandmarks());
                    if (zoom < 0) {
                        view.hitLayers.add((p, v) -> { throw new AssertionError("Invisible icon hit"); });
                        assertNull(view.iconAt(new Point(145, 201)));
                    }
                }
            } finally {
                g.dispose();
                terrain.close();
                view.stop();
            }
            assertFalse(terrain.handles(view.map));
        });
    }
}

package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

import static org.junit.Assert.*;

public class EntranceHighlightTest {
    private static BufferedImage render(MapView view, IconLayer icons) {
        var canvas = new BufferedImage(view.width(), view.height(), BufferedImage.TYPE_INT_ARGB);
        var g = canvas.createGraphics();
        try { icons.paint(g, view); } finally { g.dispose(); }
        return canvas;
    }

    @Test public void viewEntranceChangesOnlyTheExistingSpriteAndHonorsFilters() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var index = LocalMapIndexTest.chartIndex();
            var view = new MapView(null, new OuterFrameConfig() {});
            var layer = new IconLayer(view, () -> 15);
            var anchor = new WorldPoint(3358, 2711, 1);
            var icon = index.data.icons.stream().filter(i -> i.drawn.equals(anchor)).findFirst().orElseThrow();
            var sprite = new BufferedImage(15, 15, BufferedImage.TYPE_INT_ARGB);
            sprite.setRGB(6, 7, 0xff000000);
            sprite.setRGB(7, 7, 0xffbfbfbf);
            sprite.setRGB(8, 7, 0xffef2a2a);
            var old = GameIcons.ELEMENT_SPRITES.put(icon.element, sprite);
            try {
                view.setMaps(index.maps);
                view.setSize(500, 300);
                layer.setIcons(List.of(icon));
                var raid = new WorldPoint(3936, 5408, 0);
                view.setPlayer(raid, MapContext.resolve(index.maps, raid, null));
                view.viewEntrance();
                assertNull(view.selected());
                assertTrue(view.highlightsEntrance(icon));
                var center = IconLayer.center(icon, view);
                assertSame(icon.poi, layer.hit(new java.awt.Point((int) center.getX(), (int) center.getY()), view));
                var highlighted = render(view, layer);
                view.setIconsOff(icon.toggle);
                var hidden = render(view, layer);
                view.setIconsOff("");
                view.hovered = icon.poi;
                var hovered = render(view, layer);
                view.hovered = null;
                view.select(null);
                assertFalse(view.highlightsEntrance(icon));
                var normal = render(view, layer);
                int changed = 0;
                for (int x = 0; x < normal.getWidth(); x++) {
                    for (int y = 0; y < normal.getHeight(); y++) {
                        int a = normal.getRGB(x, y), b = highlighted.getRGB(x, y);
                        assertEquals(0, hidden.getRGB(x, y));
                        assertEquals(b, hovered.getRGB(x, y));
                        if (a != b) {
                            assertEquals(0xffbfbfbf, a);
                            assertEquals(255, b >>> 24);
                            changed++;
                        }
                    }
                }
                assertEquals(1, changed);
                assertEquals(0xffbfbfbf, sprite.getRGB(7, 7));
            } finally {
                if (old == null) GameIcons.ELEMENT_SPRITES.remove(icon.element);
                else GameIcons.ELEMENT_SPRITES.put(icon.element, old);
                view.stop();
            }
        });
    }
}

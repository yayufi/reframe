package com.outerframe.atlas;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class MapPanelOverlayTest {
    @Test public void keepsPartialUpdatesAtFractionalStretchAndMovesWithoutRepainting() throws Exception {
        Client client = mock(Client.class);
        when(client.getCanvasWidth()).thenReturn(1488);
        when(client.getCanvasHeight()).thenReturn(837);
        var mirror = new MapPanelOverlay(client);
        var view = new Rectangle(-1920, -80, 1920, 1080);
        var logical = new Dimension(1488, 837);
        var panel = new Rectangle(-1800, 680, 789, 302);
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(mirror.place(view, logical, panel));
            var layer = new JPanel();
            layer.setSize(panel.getSize());
            var live = new BufferedImage(1578, 604, BufferedImage.TYPE_INT_RGB);
            var g = live.createGraphics();
            try {
                g.scale(2, 2);
                g.setClip(0, 0, 20, 20);
                mirror.paint(g, layer, (brush, c) -> {
                    brush.setColor(Color.GREEN);
                    brush.fillRect(0, 0, c.getWidth(), c.getHeight());
                });
                g.setClip(50, 50, 20, 20);
                mirror.paint(g, layer, (brush, c) -> {
                    brush.setColor(Color.RED);
                    brush.fillRect(0, 0, c.getWidth(), c.getHeight());
                });
                assertEquals(Color.GREEN.getRGB(), live.getRGB(10, 10));
                assertEquals(Color.RED.getRGB(), live.getRGB(120, 120));
            } finally {
                g.dispose();
            }
        });
        // Both endpoints are rounded independently. The negative desktop origin is excluded.
        var capture = render(mirror);
        assertEquals(0, capture.getRGB(92, 589));
        assertEquals(Color.GREEN.getRGB(), capture.getRGB(93, 589));
        assertEquals(Color.RED.getRGB(), capture.getRGB(140, 636));
        assertEquals(Color.GREEN.getRGB(), capture.getRGB(703, 822));
        assertEquals(0, capture.getRGB(704, 822));
        SwingUtilities.invokeAndWait(() -> {
            panel.translate(320, -240);
            assertFalse(mirror.place(view, logical, panel));
        });
        var moved = render(mirror);
        assertEquals(0, moved.getRGB(93, 589));
        assertEquals(Color.RED.getRGB(), moved.getRGB(388, 450));
        when(client.getCanvasWidth()).thenReturn(1487);
        assertEquals(0, render(mirror).getRGB(388, 450));
        when(client.getCanvasWidth()).thenReturn(1488);
        SwingUtilities.invokeAndWait(() -> {
            panel.width += 80;
            assertTrue(mirror.place(view, logical, panel));
        });
        assertEquals(0, render(mirror).getRGB(388, 450));
    }

    @Test public void keepsOuterBorderWhenDisplayScaleEndsOnHalfAPixel() throws Exception {
        Client client = mock(Client.class);
        when(client.getCanvasWidth()).thenReturn(1488);
        when(client.getCanvasHeight()).thenReturn(837);
        var overlay = new MapPanelOverlay(client);
        var logical = new Dimension(1488, 837);
        SwingUtilities.invokeAndWait(() -> {
            var layer = new JPanel();
            layer.setSize(350, 590);
            overlay.place(new Rectangle(logical), logical, new Rectangle(layer.getSize()));
            for (double scale : new double[]{1.25, 1.75}) {
                int w = (int) Math.ceil(350 * scale), h = (int) Math.ceil(590 * scale);
                var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                var g = image.createGraphics();
                try {
                    g.scale(scale, scale);
                    overlay.paint(g, layer, (brush, c) -> {
                        brush.setColor(BigWindow.FRAME);
                        brush.fillRect(0, 0, c.getWidth(), c.getHeight());
                        BigWindow.paintFrame(brush, c.getWidth(), c.getHeight());
                    });
                } finally {
                    g.dispose();
                }
                assertNotEquals(Color.BLACK.getRGB(), image.getRGB(w - 1, h - 1));
                assertNotEquals(Color.BLACK.getRGB(), render(overlay).getRGB(349, 589));
            }
        });
    }

    private static BufferedImage render(MapPanelOverlay overlay) {
        var frame = new BufferedImage(1488, 837, BufferedImage.TYPE_INT_ARGB);
        var g = frame.createGraphics();
        try {
            assertNull(overlay.render(g));
            return frame;
        } finally {
            g.dispose();
        }
    }
}

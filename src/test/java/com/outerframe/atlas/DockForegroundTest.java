package com.outerframe.atlas;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import net.runelite.api.BufferProvider;
import net.runelite.api.Client;
import net.runelite.api.Menu;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class DockForegroundTest {
    private final Client client = mock(Client.class);
    private final JWindow window = mock(JWindow.class);
    private final OverlayManager overlays = mock(OverlayManager.class);
    private final Overlay hud = mock(Overlay.class);
    private final MapPanelOverlay panel = new MapPanelOverlay(client);
    private final Rectangle view = new Rectangle(-1200, -50, 1200, 900);
    private final Dimension logical = new Dimension(800, 600);
    private final Rectangle dock = new Rectangle(-1050, 550, 600, 300);
    private final BufferedImage frame = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
    private final BufferedImage display = new BufferedImage(600, 300, BufferedImage.TYPE_INT_RGB);
    private final AtomicReference<Shape> shape = new AtomicReference<>();

    private void setup(boolean supported) throws Exception {
        BufferProvider provider = mock(BufferProvider.class);
        when(provider.getPixels()).thenReturn(((DataBufferInt) frame.getRaster().getDataBuffer()).getData());
        when(provider.getWidth()).thenReturn(frame.getWidth());
        when(provider.getHeight()).thenReturn(frame.getHeight());
        when(client.getBufferProvider()).thenReturn(provider);
        when(client.getCanvasWidth()).thenReturn(frame.getWidth());
        when(client.getCanvasHeight()).thenReturn(frame.getHeight());
        when(hud.isMovable()).thenReturn(true);
        when(overlays.anyMatch(any())).thenAnswer(call -> {
            Predicate<Overlay> predicate = call.getArgument(0);
            return predicate.test(hud);
        });
        var config = mock(GraphicsConfiguration.class);
        var device = mock(GraphicsDevice.class);
        when(window.getGraphicsConfiguration()).thenReturn(config);
        when(config.getDevice()).thenReturn(device);
        when(device.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT))
            .thenReturn(supported);
        doAnswer(call -> {
            assertTrue(SwingUtilities.isEventDispatchThread());
            shape.set(call.getArgument(0));
            return null;
        }).when(window).setShape(any());
        SwingUtilities.invokeAndWait(() -> {
            panel.attach(overlays);
            panel.place(view, logical, dock, window);
            paintDisplay();
        });
        assertEquals(OverlayLayer.ALWAYS_ON_TOP, panel.getLayer());
        assertEquals(new Rectangle(100, 400, 400, 200), panel.dockBounds());
    }

    private void paintDisplay() {
        var layer = new JPanel();
        layer.setSize(dock.getSize());
        var g = display.createGraphics();
        try {
            panel.paint(g, layer, (brush, c) -> {
                brush.setColor(Color.BLUE);
                brush.fillRect(0, 0, dock.width, dock.height);
            });
        } finally {
            g.dispose();
        }
    }

    private void draw(boolean tooltip) {
        var g = frame.createGraphics();
        try {
            panel.paintDock(g);
            assertEquals(Color.BLUE.getRGB(), frame.getRGB(120, 407));
            if (tooltip) {
                // No overlay bounds exist for a chat tooltip which straddles the top of the dock.
                g.setColor(Color.YELLOW);
                g.fillRect(110, 388, 60, 25);
            }
            assertNull(panel.render(g));
            assertEquals((tooltip ? Color.YELLOW : Color.BLUE).getRGB(), frame.getRGB(120, 407));
        } finally {
            g.dispose();
        }
    }

    @Test public void exposesTooltipsTransparentPanelsAndMenusAtFractionalStretch() throws Exception {
        setup(true);
        when(hud.getBounds()).thenReturn(new Rectangle(225, 500, 44, 26));
        var menu = mock(Menu.class);
        when(client.isMenuOpen()).thenReturn(true);
        when(client.getMenu()).thenReturn(menu);
        when(menu.getMenuX()).thenReturn(482);
        when(menu.getMenuY()).thenReturn(552);
        when(menu.getMenuWidth()).thenReturn(60);
        when(menu.getMenuHeight()).thenReturn(70);
        draw(true);
        SwingUtilities.invokeAndWait(() -> {
            assertFalse(shape.get().contains(30, 10));
            assertFalse(shape.get().contains(205, 155));
            assertFalse(shape.get().contains(599, 299));
            assertTrue(shape.get().contains(400, 80));
        });
        draw(true);
        SwingUtilities.invokeAndWait(() -> verify(window, times(1)).setShape(any()));
        when(hud.getBounds()).thenReturn(new Rectangle(330, 497, 50, 52));
        when(client.isMenuOpen()).thenReturn(false);
        draw(false);
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(shape.get().contains(30, 10));
            assertTrue(shape.get().contains(205, 155));
            assertTrue(shape.get().contains(599, 299));
            assertFalse(shape.get().contains(360, 160));
        });
        when(hud.getBounds()).thenReturn(new Rectangle(0, 0, 16, 16));
        draw(false);
        SwingUtilities.invokeAndWait(() -> assertNull(shape.get()));
    }

    @Test public void clearsOnHideAndRejectsQueuedChangesFromAFormerPlacement() throws Exception {
        setup(true);
        draw(true);
        SwingUtilities.invokeAndWait(() -> {
            assertNotNull(shape.get());
            panel.clear();
            assertNull(shape.get());
            assertNull(panel.dockBounds());
            panel.place(view, logical, dock, window);
            paintDisplay();
            draw(true);
            dock.translate(60, -90);
            panel.place(view, logical, dock, window);
        });
        SwingUtilities.invokeAndWait(() -> {
            assertNull(shape.get());
            assertEquals(new Rectangle(140, 340, 400, 200), panel.dockBounds());
            verify(window, times(2)).setShape(any());
        });
        when(client.getCanvasHeight()).thenReturn(601);
        assertNull(panel.dockBounds());
    }

    @Test public void unsupportedShapesStillShowTooltipWithoutBakingItIntoTheNextMap() throws Exception {
        setup(false);
        draw(true);
        SwingUtilities.invokeAndWait(this::paintDisplay);
        assertEquals(Color.YELLOW.getRGB(), display.getRGB(30, 10));
        assertEquals(Color.BLUE.getRGB(), display.getRGB(220, 250));
        draw(false);
        SwingUtilities.invokeAndWait(this::paintDisplay);
        assertEquals(Color.BLUE.getRGB(), display.getRGB(30, 10));
        verify(window, never()).setShape(any());
    }
}

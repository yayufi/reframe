package com.outerframe.atlas;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static java.awt.event.MouseEvent.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Exercise just the detached-map control surface, without a client or native window. */
public class PanPadTest {
    private static void mouse(PanPad pad, int id, int x, int y, int button, int modifiers) {
        pad.dispatchEvent(new MouseEvent(pad, id, 0, modifiers, x, y, 1, false, button));
    }

    @Test public void dragUsesIncrementalPixelsAndEndsOnceEvenOutsideThePad() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapView view = mock(MapView.class);
            PanPad pad = new PanPad(view);
            pad.setSize(381, 399);
            pad.doLayout();
            mouse(pad, MOUSE_PRESSED, 30, 50, BUTTON1, BUTTON1_DOWN_MASK);
            mouse(pad, MOUSE_DRAGGED, 31, 51, NOBUTTON, BUTTON1_DOWN_MASK);
            verifyNoInteractions(view);
            mouse(pad, MOUSE_DRAGGED, 42, 38, NOBUTTON, BUTTON1_DOWN_MASK);
            mouse(pad, MOUSE_DRAGGED, -8, 40, NOBUTTON, BUTTON1_DOWN_MASK);
            mouse(pad, MOUSE_RELEASED, -8, 40, BUTTON1, 0);
            var order = inOrder(view);
            order.verify(view).panBy(12, -12);
            order.verify(view).panBy(-50, 2);
            order.verify(view).finishPan();
            verifyNoMoreInteractions(view);
        });
    }

    @Test public void clicksNeverSelectOrRouteAndPreciseWheelZoomsAtTheCentre() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapView view = mock(MapView.class);
            PanPad pad = new PanPad(view);
            pad.setSize(578, 348);
            pad.doLayout();
            for (int button : new int[]{BUTTON1, BUTTON2, BUTTON3}) {
                mouse(pad, MOUSE_PRESSED, 30, 50, button, SHIFT_DOWN_MASK);
                mouse(pad, MOUSE_RELEASED, 30, 50, button, SHIFT_DOWN_MASK);
            }
            verifyNoInteractions(view);
            MouseWheelEvent wheel = new MouseWheelEvent(pad, MOUSE_WHEEL, 0, 0, 47, 51, 47, 51,
                0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 0, -.25);
            pad.dispatchEvent(wheel);
            assertTrue(wheel.isConsumed());
            verify(view).zoomBy(.125);
            verifyNoMoreInteractions(view);
        });
    }

    @Test public void closingDuringADragCancelsTheGesture() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapView view = mock(MapView.class);
            PanPad pad = new PanPad(view);
            mouse(pad, MOUSE_PRESSED, 20, 40, BUTTON1, BUTTON1_DOWN_MASK);
            mouse(pad, MOUSE_DRAGGED, 10, 52, NOBUTTON, BUTTON1_DOWN_MASK);
            pad.setVisible(false);
            pad.setVisible(true);
            mouse(pad, MOUSE_DRAGGED, 80, 5, NOBUTTON, BUTTON1_DOWN_MASK);
            mouse(pad, MOUSE_RELEASED, 80, 5, BUTTON1, 0);
            verify(view).panBy(-10, 12);
            verify(view).finishPan();
            verifyNoMoreInteractions(view);
        });
    }

    @Test public void formerButtonAreaSupportsDragAndZoomWithoutChangingViews() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapView view = mock(MapView.class);
            PanPad pad = new PanPad(view);
            pad.setSize(578, 348);
            int x = 289, y = 309; // Center of the former full-screen button.
            assertSame(pad, SwingUtilities.getDeepestComponentAt(pad, x, y));
            mouse(pad, MOUSE_PRESSED, x, y, BUTTON1, BUTTON1_DOWN_MASK);
            mouse(pad, MOUSE_DRAGGED, x - 12, y + 4, NOBUTTON, BUTTON1_DOWN_MASK);
            mouse(pad, MOUSE_RELEASED, x - 12, y + 4, BUTTON1, 0);
            MouseWheelEvent wheel = new MouseWheelEvent(pad, MOUSE_WHEEL, 0, 0, x, y, x, y,
                0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 1, 1);
            pad.dispatchEvent(wheel);
            assertTrue(wheel.isConsumed());
            verify(view).panBy(-12, 4);
            verify(view).finishPan();
            verify(view).zoomBy(-.5);
            verifyNoMoreInteractions(view);
        });
    }

    @Test public void artworkNeverObstructsThePadAtAnySize() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapView view = mock(MapView.class);
            PanPad pad = new PanPad(view);
            for (Dimension size : new Dimension[]{new Dimension(578, 348), new Dimension(381, 399),
                new Dimension(82, 176), new Dimension(306, 40), new Dimension(1100, 660)}) {
                pad.setSize(size);
                pad.doLayout();
                BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = image.createGraphics();
                try {
                    pad.paint(g);
                } finally {
                    g.dispose();
                }
                assertEquals(0, pad.getComponentCount());
                for (int x : new int[]{0, size.width / 2, size.width - 1}) {
                    for (int y : new int[]{0, size.height / 2, size.height - 1}) {
                        assertSame(pad, SwingUtilities.getDeepestComponentAt(pad, x, y));
                    }
                }
                assertEquals(255, image.getRGB(4, 4) >>> 24);
            }
            verifyNoInteractions(view);
        });
    }
}

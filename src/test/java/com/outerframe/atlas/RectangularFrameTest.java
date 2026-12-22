package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.*;

/** Exercise the real outer Swing panel at the narrow, reference and large client sizes. */
public class RectangularFrameTest {
    @Test public void completeRimSurvivesRouteChangesInBothOrientations() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = new MapScreen(null, new OuterFrameConfig() {}, () -> WorldData.NONE);
            BigWindow host = new BigWindow(null, screen);
            try {
                JPanel frame = host.frame();
                screen.opened();
                Rectangle view = new Rectangle(0, 0, 2400, 1600);
                Rectangle game = new Rectangle(1250, 110, 765, 503);
                for (boolean vertical : new boolean[]{false, true}) {
                    for (int width : new int[]{320, 583, 1024}) {
                        int height = width == 320 ? (vertical ? 270 : 200) : 503;
                        Rectangle dock = new Rectangle(0, vertical ? 110 : 630, width, height);
                        host.resize.place(view, game, dock);
                        frame.setSize(width, height);
                        frame.doLayout();
                        for (boolean route : new boolean[]{false, true}) {
                            screen.setRouteClear(route ? () -> fail("Unexpected action") : null);
                            screen.doLayout();
                            screen.sidebar.doLayout();
                            assertEquals(vertical, screen.sidebar.vertical);
                            assertEquals(new Rectangle(BigWindow.EDGE, BigWindow.TOP, width - 2 * BigWindow.EDGE,
                                height - BigWindow.TOP - BigWindow.BOTTOM), screen.getBounds());
                            checkRim(frame, screen.minimize.getBounds());
                        }
                    }
                }
            } finally {
                host.dispose();
                screen.stop();
            }
        });
    }

    private static void checkRim(JPanel frame, Rectangle bracket) {
        int w = frame.getWidth(), h = frame.getHeight();
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            frame.printAll(g);
        } finally {
            g.dispose();
        }
        int rim = image.getRGB(w - 1, h - 1);
        assertEquals(255, rim >>> 24);
        assertNotEquals(0xff000000, rim);
        for (int x = 0; x < w; ++x) {
            if (!bracket.contains(x, 0)) assertEquals(rim, image.getRGB(x, 0));
            if (!bracket.contains(x, h - 1)) assertEquals(rim, image.getRGB(x, h - 1));
        }
        for (int y = 0; y < h; ++y) {
            if (!bracket.contains(0, y)) assertEquals(rim, image.getRGB(0, y));
            if (!bracket.contains(w - 1, y)) assertEquals(rim, image.getRGB(w - 1, y));
        }
    }

    @Test public void onlyTheBorderListensAndTheGripIsCenteredAtOddAndEvenWidths() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            OuterFrameConfig config = new OuterFrameConfig() {
                @Override public MapSizing mapSizing() { return MapSizing.CUSTOM; }
                @Override public boolean verticalMap() { return true; }
            };
            MapScreen screen = new MapScreen(null, config, () -> WorldData.NONE);
            BigWindow host = new BigWindow(null, screen);
            try {
                JPanel frame = host.frame();
                screen.opened();
                for (int width : new int[]{320, 583, 1024}) {
                    host.resize.place(new Rectangle(0, 0, 2200, 800), new Rectangle(1200, 40, 765, 503),
                        new Rectangle(0, 40, width, 503));
                    frame.setSize(width, 503);
                    frame.doLayout();
                    screen.doLayout();
                    assertTrue(Arrays.asList(frame.getMouseListeners()).contains(host.resize));
                    assertFalse(Arrays.asList(screen.getMouseListeners()).contains(host.resize));
                    assertFalse(Arrays.asList(screen.getMouseMotionListeners()).contains(host.resize));
                    int mid = width / 2;
                    for (int x : new int[]{mid - 50, mid, mid + 50}) {
                        frame.dispatchEvent(new MouseEvent(frame, MouseEvent.MOUSE_MOVED, 0, 0, x, 4, 0, false));
                        assertEquals(x == mid ? Cursor.MOVE_CURSOR : Cursor.N_RESIZE_CURSOR, frame.getCursor().getType());
                    }
                }
                host.resize.clear();
                assertFalse(Arrays.asList(frame.getMouseListeners()).contains(host.resize));
                assertFalse(Arrays.asList(frame.getMouseMotionListeners()).contains(host.resize));
                assertNull(frame.getToolTipText());
                assertEquals(Cursor.DEFAULT_CURSOR, frame.getCursor().getType());
            } finally {
                host.dispose();
                screen.stop();
            }
        });
    }
}

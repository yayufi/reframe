package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/**
 * Exercise Swing's actual validation queue. Forcing recursive layouts between clicks
 * can hide stale bounds when a control belongs to a nested JScrollPane.
 */
public class IconInteractionTest {
    private static final class Fixture {
        final MapScreen screen = new MapScreen(mock(TileCache.class), new OuterFrameConfig() {}, () -> WorldData.NONE);
        final BigWindow host = new BigWindow(null, screen);
        final Window desktop = mock(Window.class);
        boolean mounted;
        // Only the native window is simulated. Swing walks up to a displayable
        // Window before it queues a validate root, even on a headless test machine.
        final JPanel root = new JPanel(new BorderLayout()) {
            @Override public boolean isValidateRoot() { return true; }
            @Override public Container getParent() {
                return mounted ? desktop : super.getParent();
            }
        };

        Fixture(boolean full) {
            when(desktop.isDisplayable()).thenReturn(true);
            when(desktop.isVisible()).thenReturn(true);
            when(desktop.getLocationOnScreen()).thenReturn(new Point());
            when(desktop.getLocation()).thenReturn(new Point());
            host.maximised = full;
            BufferedImage image = new BufferedImage(14, 14, BufferedImage.TYPE_INT_ARGB);
            for (Layer group : Layer.values()) screen.icons.add(group, group.name(), () -> image);
            screen.icons.add(Layer.SHOPS, "Candle shop", () -> image);
            root.add(host.frame(), BorderLayout.CENTER);
            root.setSize(full ? 1421 : 842, full ? 559 : 358);
            root.addNotify();
            mounted = true;
            screen.opened();
            root.validate();
        }

        void close() {
            mounted = false;
            root.removeNotify();
            screen.stop();
        }

        AbstractButton find(Container parent, String tip) {
            for (Component c : parent.getComponents()) {
                if (c instanceof AbstractButton && tip.equals(((AbstractButton)c).getToolTipText())) {
                    return (AbstractButton)c;
                }
                if (c instanceof Container) {
                    AbstractButton child = find((Container)c, tip);
                    if (child != null) return child;
                }
            }
            return null;
        }

        void click(AbstractButton button) {
            assertNotNull(button);
            int x = button.getWidth()/2, y = button.getHeight()/2;
            assertTrue(button.getText(), x > 0 && y > 0);
            Point at = SwingUtilities.convertPoint(button, x, y, root);
            assertSame(button.getText(), button, SwingUtilities.getDeepestComponentAt(root, at.x, at.y));
            for (int id : new int[]{MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED}) {
                button.dispatchEvent(new MouseEvent(button, id, System.currentTimeMillis(),
                    id == MouseEvent.MOUSE_PRESSED ? MouseEvent.BUTTON1_DOWN_MASK : 0,
                    x, y, at.x, at.y, 1, false, MouseEvent.BUTTON1));
            }
        }
    }

    private static void run(Runnable action) throws Exception {
        SwingUtilities.invokeAndWait(action);
        // Let pending Swing events and validation callbacks run. No manual resize or layout.
        SwingUtilities.invokeAndWait(() -> {});
        SwingUtilities.invokeAndWait(() -> {});
    }

    @Test public void panelNavigationWithoutManualLayout() throws Exception {
        verifyNavigation(false);
    }

    @Test public void fullscreenNavigationWithoutManualLayout() throws Exception {
        verifyNavigation(true);
    }

    private void verifyNavigation(boolean full) throws Exception {
        AtomicReference<Fixture> holder = new AtomicReference<>();
        run(() -> holder.set(new Fixture(full)));
        Fixture ui = holder.get();
        MapScreen s = ui.screen;
        try {
            run(() -> ui.click(s.sidebar.icons));
            run(() -> ui.click(ui.find(s.iconsPanel, "Open Shops")));
            run(() -> {
                assertTrue(s.icons.showingList());
                assertTrue("Shops selected but options were never shown", s.detailScroll.isShowing());
                assertTrue(s.detailScroll.getWidth() > 0);
                assertEquals(full, s.view.isVisible());
                assertTrue(ui.find(s.detailPanel, "  Candle shop").isShowing());
                ui.click(ui.find(s.iconsPanel, "Open Sailing"));
            });
            run(() -> {
                assertTrue(ui.find(s.detailPanel, "  SAILING").isShowing());
                assertNull(ui.find(s.detailPanel, "  Candle shop"));
                ui.click(s.sidebar.rail);
            });
            run(() -> {
                assertFalse(s.detailScroll.isVisible());
                assertTrue(s.view.isVisible());
                ui.click(s.sidebar.rail);
            });
            run(() -> {
                assertTrue(ui.find(s.detailPanel, "  SAILING").isShowing());
                ui.click(ui.find(s.iconsPanel, "Open Sailing"));
            });
            run(() -> {
                assertFalse(s.detailScroll.isVisible());
                ui.click(ui.find(s.iconsPanel, "Display options"));
            });
            run(() -> {
                assertTrue(s.detailScroll.isShowing());
                assertTrue(ui.find(s.detailPanel, "Show place labels").isShowing());
                ui.click(s.sidebar.icons);
            });
            run(() -> {
                assertFalse(s.detailScroll.isVisible());
                assertTrue(s.view.isVisible());
                assertNull(s.sidebar.active);
            });
        } finally {
            run(ui::close);
        }
    }
}

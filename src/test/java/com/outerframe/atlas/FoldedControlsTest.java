package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Dimension;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.*;

public class FoldedControlsTest {
    @Test public void foldedSearchAndLocationUpdatesKeepControlWidths() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (Dimension size : new Dimension[]{new Dimension(751,306), new Dimension(338,485)}) {
                var screen = new MapScreen(null, new OuterFrameConfig() {}, () -> WorldData.NONE);
                var host = new BigWindow(null, screen);
                var bar = screen.sidebar;
                screen.setSize(size);
                screen.search.setText("Varrock");
                // Use real Swing validation. Forcing layout of every child hides stale bounds.
                screen.addNotify();
                try {
                    screen.opened();
                    screen.validate();
                    var reset = bar.resetZoom.getBounds();
                    var both = bar.zoomRow.getBounds().union(bar.level.getBounds());
                    var floor = bar.floor.getBounds();
                    var field = screen.search.getBounds();
                    var icons = bar.icons.getBounds();
                    var expand = bar.window.getBounds();
                    var plus = bar.zoomIn.getBounds();
                    var region = bar.region.getBounds();
                    assertTrue(reset.width > 60 && field.width > 60);
                    for (int step = 0; step < 2; step++) {
                        bar.rail.doClick(0);
                        screen.validate();
                        assertFalse(bar.expanded);
                        if (step == 0) {
                            assertTrue(host.escape());
                            assertEquals("", screen.search.getText());
                        } else {
                            screen.view.setPlayer(new WorldPoint(3279, 5238, 0),
                                new MapContext("Chambers of Xeric", null, false, false, -1, null, null));
                        }
                        screen.validate();
                        bar.rail.doClick(0);
                        screen.validate();
                        assertTrue(bar.expanded);
                        if (step == 1) {
                            assertTrue(bar.browse.isShowing());
                            assertFalse(bar.zoomRow.isShowing() || bar.level.isShowing());
                            assertEquals(both, bar.browse.getBounds());
                            screen.view.setPlayer(new WorldPoint(3200, 3200, 0));
                            screen.validate();
                        }
                        assertTrue(bar.zoomRow.isShowing() && bar.level.isShowing());
                        assertFalse(bar.browse.isShowing());
                        assertEquals(reset, bar.resetZoom.getBounds());
                        assertEquals(floor, bar.floor.getBounds());
                        assertEquals(field, screen.search.getBounds());
                        assertEquals(icons, bar.icons.getBounds());
                        assertEquals(expand, bar.window.getBounds());
                        assertEquals(plus, bar.zoomIn.getBounds());
                        assertEquals(region, bar.region.getBounds());
                    }
                } finally {
                    screen.removeNotify();
                    host.dispose();
                    screen.stop();
                }
            }
        });
    }
}

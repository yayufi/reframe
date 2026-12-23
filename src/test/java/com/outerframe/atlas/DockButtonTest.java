package com.outerframe.atlas;

import com.outerframe.PinnedMapHost.Mode;
import com.outerframe.atlas.OnDemandWindowTest.Desktop;
import java.awt.Rectangle;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static com.outerframe.atlas.OnDemandWindowTest.assertRestoreBackdrop;
import static com.outerframe.atlas.OnDemandWindowTest.paintPanel;
import static org.junit.Assert.*;

public class DockButtonTest {
    @Test public void floatingKeyKeepsHoverPressAndTheWholeHitTarget() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.sync();
                d.screen.minimize.doClick(0);
                DockButton key = d.host.restore;
                assertEquals("Restore docked map", key.getAccessibleContext().getAccessibleName());
                assertTrue(key.contains(0, 0));
                assertTrue(key.contains(44, 44));
                assertFalse(key.contains(45, 22));
                assertFalse(key.contains(22, 45));
                assertEquals(0xff907c55, paintPanel(d).getRGB(11, 11));
                var model = key.getModel();
                model.setRollover(true);
                var hovered = paintPanel(d);
                assertEquals(0xffcdb184, hovered.getRGB(11, 11));
                assertEquals(0xff190f0b, hovered.getRGB(22, 14));
                model.setArmed(true);
                model.setPressed(true);
                var pressed = paintPanel(d);
                assertNotEquals(0xff190f0b, pressed.getRGB(22, 14));
                assertEquals(0xff190f0b, pressed.getRGB(22, 15));
                model.setPressed(false);
                assertFalse(d.host.minimized());
            }
        });
    }

    @Test public void customResizeKeepsFaceAnchoredEvenWhenPanelOverlapsGame() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.game.setLocation(413, 200);
                for (boolean side : new boolean[]{false, true}) {
                    d.prefs.vertical = side;
                    for (boolean before : new boolean[]{false, true}) {
                        int x = side ? (before ? 52 : 932) : 452;
                        int y = side ? 250 : (before ? 45 : 602);
                        d.prefs.custom = x + ":" + y + ":480:310";
                        d.sync();
                        assertTrue(d.host.resize.canEdit());
                        var face = d.screen.minimize.face();
                        face.translate(d.shown.x, d.shown.y);
                        d.screen.minimize.doClick(0);
                        assertEquals(face, d.shown);
                        assertFalse(d.host.resize.canEdit());
                        d.prefs.custom = x + ":" + y + ":560:360";
                        d.sync();
                        if (before) face.translate(side ? 80 : 0, side ? 0 : 50);
                        assertEquals(face, d.shown);
                        d.host.restore.doClick(0);
                        assertEquals(new Rectangle(d.view.x + x, d.view.y + y, 560, 360), d.shown);
                        assertTrue(d.host.resize.canEdit());
                        face.translate(-d.shown.x, -d.shown.y);
                        assertEquals(face, d.screen.minimize.face());
                    }
                }
            }
        });
    }

    @Test public void gameTrimScalesWithCanvasButRestoreButtonStaysNativeSize() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (Desktop d = new Desktop()) {
                d.prefs.pinned = true;
                d.prefs.gap = 0;
                var logical = d.view.getSize();
                d.view.setSize(2 * logical.width, 2 * logical.height);
                d.host.syncFrame(d.game, logical, Mode.CLASSIC);
                d.screen.minimize.doClick(0);
                assertEquals(45, d.shown.width);
                var image = paintPanel(d);
                int[] lines = {0xff211b16, 0xff5b5040, 0xff141210};
                for (int y = 0; y < 6; y++) assertEquals(lines[y / 2], image.getRGB(22, y));
                assertRestoreBackdrop(d, 2);
                // Resize while minimized. Only the backdrop should follow the fractional scale.
                d.view.setSize(logical.width * 6 / 5, logical.height * 6 / 5);
                d.host.syncFrame(d.game, logical, Mode.CLASSIC);
                assertEquals(45, d.shown.width);
                assertRestoreBackdrop(d, 1.2);
            }
        });
    }
}

package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Headless checks for the actual map painters without relying on pixel snapshots of a particular OS. */
public class GameSkinTest {
    private static BufferedImage render(JComponent control) {
        var image = new BufferedImage(control.getWidth(), control.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            control.paint(g);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static int[] pixels(BufferedImage image, int x, int width) {
        return image.getRGB(x, 0, width, image.getHeight(), null, 0, width);
    }

    @Test
    public void floorButtonHasDistinctStatesAndHonorsDisabledInput() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var button = new MapSidebar.RuneButton("", "FLOOR_UP");
            button.setSize(30, 26);
            int[] clicks = {0};
            button.addActionListener(e -> clicks[0]++);
            int[] normal = pixels(render(button), 0, 30);
            button.getModel().setRollover(true);
            int[] hover = pixels(render(button), 0, 30);
            button.getModel().setArmed(true);
            button.getModel().setPressed(true);
            int[] pressed = pixels(render(button), 0, 30);
            assertFalse(Arrays.equals(normal, hover));
            assertFalse(Arrays.equals(hover, pressed));
            button.getModel().setPressed(false);
            button.getModel().setArmed(false);
            button.getModel().setRollover(false);
            assertArrayEquals(normal, pixels(render(button), 0, 30));
            assertEquals(1, clicks[0]);
            button.setEnabled(false);
            assertFalse(Arrays.equals(normal, pixels(render(button), 0, 30)));
            button.doClick(0);
            assertEquals(1, clicks[0]);
        });
    }

    @Test
    public void longRegionNamesKeepTheFullLabelAndNeverCoverTheDropdownArrow() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var region = new MapSidebar.RuneButton("", "DROP");
            region.setHorizontalAlignment(SwingConstants.LEFT);
            String name = "A very long dungeon name beneath the Kingdom of Asgarnia";
            for (int width : new int[]{110, 210}) {
                region.setSize(width, 30);
                region.setText("");
                BufferedImage blank = render(region);
                region.setText(name);
                BufferedImage labeled = render(region);
                assertEquals(name, region.getText());
                assertEquals(name, region.getAccessibleContext().getAccessibleName());
                assertFalse(Arrays.equals(pixels(blank, 0, width - 22), pixels(labeled, 0, width - 22)));
                assertArrayEquals(pixels(blank, width - 22, 22), pixels(labeled, width - 22, 22));
                region.setSelected(true);
                assertFalse(Arrays.equals(pixels(blank, width - 22, 22), pixels(render(region), width - 22, 22)));
                region.setSelected(false);
            }
        });
    }

    @Test
    public void combatSlabMatchesTheMenuStoneWithoutABrightTopBevel() {
        BufferedImage slab = new BufferedImage(765, 32, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = slab.createGraphics();
        try {
            CombatHeader.paint(g, new Rectangle(0, 0, 765, 32), false, false);
        } finally {
            g.dispose();
        }
        BufferedImage stone = MapSidebar.STONE.getImage();
        for (int x = CombatHeader.INSET; x < 765 - CombatHeader.INSET; x++) {
            assertNotEquals(0xff605748, slab.getRGB(x, 1));
            for (int y = 0; y < 31; y++)
                assertEquals(stone.getRGB(x % stone.getWidth(), y), slab.getRGB(x, y));
        }
    }

    @Test
    public void frameLeavesEveryTerrainPixelUntouched() {
        int side = BigWindow.EDGE, top = BigWindow.TOP, bottom = BigWindow.BOTTOM;
        for (Dimension size : new Dimension[]{new Dimension(840, 340), new Dimension(340, 540)}) {
            int w = size.width, h = size.height;
            var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            try {
                GameSkin.frame(g, w, h, side, top, bottom);
            } finally {
                g.dispose();
            }
            assertTrue(Arrays.stream(image.getRGB(0, 0, w, top, null, 0, w)).allMatch(p -> p >>> 24 == 255));
            int[] terrain = image.getRGB(side, top, w - 2 * side, h - top - bottom, null, 0, w - 2 * side);
            assertTrue(Arrays.stream(terrain).allMatch(p -> p == 0));
        }
    }

    private static void collectPictures(Container parent, List<ImageIcon> images) {
        for (Component c : parent.getComponents()) {
            if (c instanceof JCheckBox && ((JCheckBox) c).getClientProperty("keyPicture") instanceof ImageIcon) {
                images.add((ImageIcon) ((JCheckBox) c).getClientProperty("keyPicture"));
            } else if (c instanceof Container) {
                collectPictures((Container) c, images);
            }
        }
    }

    @Test
    public void mapKeyKeepsNativeSpritesAndScalesFallbacksProportionally() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var key = new IconPanel(new OuterFrameConfig() {}, () -> {});
            var nativeSprite = new BufferedImage(14, 12, BufferedImage.TYPE_INT_ARGB);
            key.add(Layer.SHOPS, "Armour", () -> nativeSprite);
            key.add(Layer.SHOPS, "Bow", () -> new BufferedImage(28, 14, BufferedImage.TYPE_INT_ARGB));
            key.add(Layer.SHOPS, "Cape", () -> new BufferedImage(14, 28, BufferedImage.TYPE_INT_ARGB));
            key.open.add(Layer.SHOPS);
            List<ImageIcon> pictures = new ArrayList<>();
            collectPictures(key.section(720, 530, IconPanel.Mode.SIDE), pictures);
            assertEquals(3, pictures.size());
            assertSame(nativeSprite, pictures.get(0).getImage());
            assertEquals(14, pictures.get(1).getIconWidth());
            assertEquals(7, pictures.get(1).getIconHeight());
            assertEquals(7, pictures.get(2).getIconWidth());
            assertEquals(14, pictures.get(2).getIconHeight());
        });
    }

    @Test
    public void openCategoryResolvesLateSpritesWithoutLosingItsFilter() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var key = new IconPanel(new OuterFrameConfig() {}, () -> {});
            var first = new MapData.Icon();
            first.element = Integer.MAX_VALUE - 1;
            first.toggle = "Bank";
            first.group = PoiType.BANK.layer;
            first.poi = new Poi(PoiType.BANK, first.toggle, null, null, null, Needs.NONE, null, null, null);
            var second = new MapData.Icon();
            second.element = Integer.MAX_VALUE;
            second.toggle = "BANK";
            second.group = first.group;
            second.poi = first.poi;
            key.open.add(first.group);
            key.setData(new MapData(List.of(first.poi), java.util.Set.of(), List.of(), List.of(first, second),
                List.of(), null, null));
            assertEquals(1, key.kinds.get(first.group).size());
            var provider = key.kinds.get(first.group).get("Bank");
            assertNotNull(provider.get());
            var icon = new BufferedImage(14, 14, BufferedImage.TYPE_INT_ARGB);
            try {
                GameIcons.ELEMENT_SPRITES.put(second.element, icon);
                assertSame(icon, provider.get());
                List<ImageIcon> images = new ArrayList<>();
                collectPictures(key.section(330, 530, IconPanel.Mode.SIDE), images);
                assertEquals(1, images.size());
                assertSame(icon, images.get(0).getImage());
                assertTrue(key.open.contains(first.group));
            } finally {
                GameIcons.ELEMENT_SPRITES.remove(second.element, icon);
            }
            assertNotSame(icon, provider.get());
        });
    }

    @Test
    public void exitHasOneClickableSurfaceInTallAndCompactLayouts() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var button = new MapSidebar.WindowButton();
            button.glyph = "RESTORE";
            button.setText("Exit Fullscreen");
            for (int height : new int[]{30, 38, 49, 66, 78, 238}) {
                button.setSize(180, height);
                button.getModel().setRollover(false);
                var normal = render(button);
                button.getModel().setRollover(true);
                var hover = render(button);
                assertFalse(Arrays.equals(pixels(normal, 0, 180), pixels(hover, 0, 180)));
                assertEquals(0, normal.getRGB(0, 0) >>> 24);
                assertEquals(255, normal.getRGB(90, height / 2) >>> 24);
                assertEquals(0, button.getComponentCount());
            }
        });
    }
}

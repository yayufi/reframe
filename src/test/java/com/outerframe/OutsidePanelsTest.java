package com.outerframe;

import com.outerframe.OuterFrameConfig.Background;
import com.outerframe.OuterFrameConfig.PanelBackground;
import com.outerframe.OuterFrameConfig.Preset;
import com.outerframe.Frame.Mode;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class OutsidePanelsTest
{
    private static final Mode[] MODES = {Mode.CLASSIC, Mode.FRAMED_MODERN};
    private static final Dimension VIEW = new Dimension(1920, 1080);
    private static final Dimension WIDE = new Dimension(2560, 1440);
    private final Options config = new Options();

    private static final class Options implements OuterFrameConfig
    {
        boolean right, bottom, left, fill, header;
        Preset size = Preset.MEDIUM;
        @Override public Preset preset() { return size; }
        @Override public Dimension gameSize() { return GameSize.fromPercent(ScalePlan.request(this)); }
        @Override public boolean keepClassicRatio() { return true; }
        @Override public boolean header() { return header; }
        @Override public boolean rightPanel() { return right; }
        @Override public boolean bottomPanel() { return bottom; }
        @Override public boolean leftPanel() { return left; }
        @Override public boolean clearViewPanel() { return fill; }
    }

    private static Rectangle bounds(Frame f)
    {
        return new Rectangle(f.x, f.y, f.width, f.height);
    }

    @Test public void presetSizesTheWorldAndReservesNativeControlsAfterAccountingForStretch()
    {
        for (Mode mode : MODES)
        for (Dimension canvas : new Dimension[]{VIEW, new Dimension(1536, 864), new Dimension(1280, 720)})
        {
            Frame f = PanelLayout.fitOutside(canvas, VIEW, config, mode);
            assertTrue(f.outsideHud);
            assertEquals(mode, f.mode);
            int side = mode == Mode.CLASSIC ? 252 : 265;
            Rectangle scene = new Rectangle(f.x, f.y, f.width - side, f.height - 168);
            if (canvas.equals(VIEW))
                assertEquals(new Dimension(1148, 755), scene.getSize());
            assertEquals(1147.5, (double) scene.width * VIEW.width / canvas.width, 1.5);
            assertEquals(754.5, (double) scene.height * VIEW.height / canvas.height, 1.5);
            config.fill = true;
            assertEquals(bounds(f), bounds(PanelLayout.fitOutside(canvas, VIEW, config, mode)));
            config.fill = false;
        }
    }

    @Test public void nativePresetConvertsTheWholeOriginalFrameIntoThePlayableWorld()
    {
        config.size = Preset.CLASSIC;
        for (Mode mode : MODES)
        {
            Frame original = mode == Mode.CLASSIC ? PanelLayout.fit(VIEW, config)
                : PanelLayout.fitModern(VIEW, VIEW, config);
            Frame f = PanelLayout.fitOutside(VIEW, VIEW, config, mode);
            assertEquals(original.width, f.width - Frame.sideWidth(mode));
            assertEquals(original.height, f.height - Frame.CHAT);
            assertEquals(765, original.width);
            assertEquals(503, original.height);
        }
    }

    @Test public void selectedPanelsFitOnShortDisplaysWhenTheWorldCanShrink()
    {
        config.bottom = config.right = config.fill = true;
        Dimension screen = new Dimension(1647, 1008);
        for (Mode mode : MODES)
        {
            Frame f = PanelLayout.fitOutside(screen, screen, config, mode);
            assertNotNull(f.panels.right);
            assertNotNull(f.panels.bottom);
            assertEquals(screen.height, f.panels.bottom.y + f.panels.bottom.height);
            assertEquals(730, f.height - Frame.CHAT);
            assertEquals(765.0 * 730 / 503, f.width - Frame.sideWidth(mode), 0.5);
        }
    }

    @Test public void smallWindowsCanShrinkTheWorldButKeepTheNativeMinimum()
    {
        for (Mode mode : MODES)
        for (Dimension canvas : new Dimension[]{new Dimension(765, 503), new Dimension(818, 541), new Dimension(1150, 710)})
        {
            Frame f = PanelLayout.fitOutside(canvas, canvas, config, mode);
            assertTrue(f.width >= 765 && f.height >= 503);
            assertTrue(new Rectangle(canvas).contains(bounds(f)));
            assertTrue(f.width - Frame.sideWidth(mode) < 1148);
            assertTrue(f.height - Frame.CHAT < 755);
        }
    }

    @Test public void allThreeOverlayPanelsStayOutsideTheNativeControls()
    {
        for (Mode mode : MODES)
        for (int mask = 0; mask < 16; ++mask)
        {
            config.left = (mask & 1) != 0;
            config.right = (mask & 2) != 0;
            config.bottom = (mask & 4) != 0;
            config.fill = (mask & 8) != 0;
            Frame f = PanelLayout.fitOutside(WIDE, WIDE, config, mode);
            assertEquals(1148 + Frame.sideWidth(mode), f.width);
            assertEquals(755 + Frame.CHAT, f.height);
            PanelLayout p = f.panels;
            if (p == null)
            {
                assertFalse(config.left || config.right || config.bottom);
                continue;
            }
            int height = f.height + (config.bottom ? PanelLayout.ROW : 0);
            assertEquals(config.left ? new Rectangle(f.x - PanelLayout.COLUMN, f.y, PanelLayout.COLUMN, height)
                : null, p.left);
            assertEquals(config.right ? new Rectangle(f.x + f.width, f.y, PanelLayout.COLUMN, height)
                : null, p.right);
            assertEquals(config.bottom ? new Rectangle(f.x, f.y + f.height, f.width, PanelLayout.ROW)
                : null, p.bottom);
        }
    }

    private BufferedImage render(Frame f, Client client)
    {
        MarginOverlay overlay = new MarginOverlay(() -> f, () -> client, () -> false, () -> false);
        overlay.setBackground(Background.WALNUT);
        return paint(f, overlay);
    }

    private BufferedImage paint(Frame f, MarginOverlay overlay)
    {
        BufferedImage image = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try
        {
            g.setColor(Color.MAGENTA);
            g.fillRect(0, 0, f.canvasWidth, f.canvasHeight);
            overlay.render(g);
        }
        finally
        {
            g.dispose();
        }
        return image;
    }

    private static int headerStone(int x, int y)
    {
        BufferedImage tile = PanelSkin.HEADER_STONE.getImage();
        return tile.getRGB(x % tile.getWidth(), y % tile.getHeight());
    }

    @Test public void backdropUsesHeaderStoneWithOrWithoutTheHeader()
    {
        config.size = Preset.CLASSIC;
        config.fill = true;
        for (boolean header : new boolean[]{false, true})
        {
            config.header = header;
            for (Frame f : new Frame[]{PanelLayout.fitOutside(VIEW, VIEW, config, Mode.NATIVE_CLASSIC),
                PanelLayout.fitOutside(VIEW, VIEW, config, Mode.FRAMED_MODERN),
                PanelLayout.fitFixed(VIEW, config, Mode.FRAMED_MODERN, 20)})
            {
                MarginOverlay overlay = new MarginOverlay(() -> f);
                overlay.setPanels(PanelBackground.BLACK);
                BufferedImage image = paint(f, overlay);
                for (int x = 40; x < 104; x++)
                {
                    int right = f.x + f.width - x, bottom = f.y + f.height - 60;
                    assertEquals(headerStone(right, f.y + 16), image.getRGB(right, f.y + 16));
                    assertEquals(headerStone(f.x + x, bottom), image.getRGB(f.x + x, bottom));
                    if (header) assertEquals(headerStone(x, 16), image.getRGB(f.x + x, f.panels.header.y + 16));
                }
            }
        }
    }

    @Test public void panelColorsLeaveTheBackdropMarginsAndTrimUnchanged()
    {
        config.size = Preset.CLASSIC;
        config.left = config.right = config.bottom = config.fill = true;
        Frame f = PanelLayout.fitOutside(VIEW, VIEW, config, Mode.FRAMED_MODERN);
        MarginOverlay overlay = new MarginOverlay(() -> f);
        overlay.setBackground(Background.WALNUT);
        PanelLayout p = f.panels;
        BufferedImage original = paint(f, overlay);
        int x0 = f.x + f.width - 262, y0 = f.y + f.height - 165;
        for (PanelBackground color : PanelBackground.values())
        {
            overlay.setPanels(color);
            BufferedImage image = paint(f, overlay);
            assertEquals(Background.WALNUT.color.getRGB(), image.getRGB(0, 0));
            assertEquals(Color.MAGENTA.getRGB(), image.getRGB(f.x + 1, f.y + 1));
            assertEquals(0xff141210, image.getRGB(x0 - 1, f.y + 1));
            assertEquals(0xff141210, image.getRGB(f.x + 1, y0 - 1));
            assertEquals(headerStone(x0, f.y), image.getRGB(x0, f.y));
            assertEquals(headerStone(f.x, y0), image.getRGB(f.x, y0));
            for (Rectangle r : new Rectangle[]{p.left, p.right, p.bottom})
            {
                assertEquals(original.getRGB(r.x - 1, r.y - 1), image.getRGB(r.x - 1, r.y - 1));
                int variations = 0;
                for (int y = r.y + 16; y < r.y + 44; y++)
                for (int x = r.x + 16; x < r.x + 44; x++)
                {
                    int diff = image.getRGB(x, y) - color.color.getRGB();
                    if (color == PanelBackground.STONE)
                        assertEquals(headerStone(x, y), image.getRGB(x, y));
                    else
                    {
                        assertEquals(0, diff % 0x010101);
                        assertTrue(Math.abs(diff / 0x010101) <= (color == PanelBackground.ESPRESSO ? 3 : 4));
                    }
                    if (diff != 0) variations++;
                }
                if (color != PanelBackground.BLACK) assertTrue(variations > 300);
                else assertEquals(0, variations);
            }
        }
    }

    @Test public void stoneReusesHeaderTextureAndSwitchesWithCachedPanels()
    {
        assertSame(PanelSkin.HEADER_STONE, MarginOverlay.finish(PanelBackground.STONE));
        config.left = config.right = config.bottom = config.header = true;
        Frame f = PanelLayout.fit(VIEW, config);
        MarginOverlay overlay = new MarginOverlay(() -> f);
        for (PanelBackground finish : new PanelBackground[]{PanelBackground.BLACK, PanelBackground.STONE, PanelBackground.BLACK})
        {
            overlay.setPanels(finish);
            for (int pass = 0; pass < 3; pass++)
            {
                BufferedImage image = paint(f, overlay);
                for (Rectangle r : new Rectangle[]{f.panels.left, f.panels.right, f.panels.bottom})
                {
                    int x = r.x + r.width / 2, y = r.y + r.height / 2;
                    assertEquals(finish == PanelBackground.STONE ? headerStone(x, y) : Color.BLACK.getRGB(),
                        image.getRGB(x, y));
                }
            }
        }
    }

    @Test public void grainDoesNotRestartAtAnEdgeOrMoveBetweenFrames()
    {
        config.size = Preset.CLASSIC;
        config.fill = true;
        for (Mode mode : MODES)
        {
            Frame f = PanelLayout.fitOutside(VIEW, VIEW, config, mode);
            MarginOverlay overlay = new MarginOverlay(() -> f);
            overlay.setPanels(PanelBackground.SAND);
            BufferedImage a = paint(f, overlay);
            BufferedImage b = paint(f, overlay);
            int x0 = f.x + f.width - 100, y0 = f.y + f.height - 165;
            for (int y = y0; y < y0 + 40; y++)
            for (int x = x0; x < x0 + 40; x++)
            {
                assertEquals(a.getRGB(x, y), b.getRGB(x, y));
                assertEquals(a.getRGB(x, y - 384), b.getRGB(x, y));
                assertEquals(a.getRGB(x - 384, y), b.getRGB(x, y));
            }
        }
    }

    @Test public void floatingControlsLoseTheirOutlineAndShadowButTheWorldKeepsItsTrim()
    {
        int background = Background.WALNUT.color.getRGB();
        int[] trim = {0xff211b16, 0xff5b5040, 0xff141210};
        for (boolean fill : new boolean[]{false, true})
        {
            config.fill = fill;
            for (Frame f : new Frame[]{PanelLayout.fitOutside(VIEW, VIEW, config, Mode.CLASSIC),
                PanelLayout.fitOutside(VIEW, VIEW, config, Mode.FRAMED_MODERN),
                PanelLayout.fitFixed(VIEW, config, Mode.FRAMED_MODERN, 20)})
            {
                BufferedImage image = render(f, null);
                int right = f.x + f.width, bottom = f.y + f.height;
                for (int i = 0; i < trim.length; i++)
                {
                    assertEquals(trim[i], image.getRGB(f.x - i - 1, f.y + 80));
                    assertEquals(trim[i], image.getRGB(f.x + 80, f.y - i - 1));
                }
                // Sample the outer rim and the first shadow pixel beside the minimap and chat.
                for (int i = 0; i <= trim.length; i++)
                {
                    assertEquals(fill, image.getRGB(right + i, f.y + 80) != background);
                    assertEquals(fill, image.getRGB(right - 80, f.y - i - 1) != background);
                    assertEquals(fill, image.getRGB(f.x + 80, bottom + i) != background);
                    assertEquals(fill, image.getRGB(f.x - i - 1, bottom - 80) != background);
                }
            }
        }
    }

    @Test public void tallModernWorldKeepsItsBottomEdgeOnlyBelowTheScene()
    {
        Frame f = PanelLayout.fitFixed(VIEW, config, Mode.FRAMED_MODERN, 0);
        MarginOverlay overlay = new MarginOverlay(() -> f, () -> null, () -> false, () -> true);
        overlay.setBackground(Background.WALNUT);
        BufferedImage image = paint(f, overlay);
        int bottom = f.y + f.height, edge = f.x + f.sceneWidth;
        assertEquals(Color.MAGENTA.getRGB(), image.getRGB(edge - 1, bottom - 1));
        assertEquals(0xff211b16, image.getRGB(edge - 1, bottom));
        assertEquals(0xff211b16, image.getRGB(edge, bottom - 1));
        assertEquals(Background.WALNUT.color.getRGB(), image.getRGB(edge + 80, bottom));
        assertEquals(Background.WALNUT.color.getRGB(), image.getRGB(edge + 80, bottom + 4));
    }

    @Test public void thinTrimSurroundsOnlyTheWorldAndKeepsGrainOffTheScene()
    {
        Client client = mock(Client.class);
        for (Mode mode : MODES)
        for (int mask = 0; mask < 4; ++mask)
        {
            config.fill = (mask & 1) != 0;
            config.right = config.bottom = (mask & 2) != 0;
            Frame f = PanelLayout.fitOutside(WIDE, WIDE, config, mode);
            BufferedImage image = render(f, client);
            int seam = f.x + f.width - Frame.sideWidth(mode);
            int row = f.y + f.height - Frame.CHAT;
            int expected = Background.WALNUT.color.getRGB();
            int[] trim = {0xff211b16, 0xff5b5040, 0xff141210};
            if (config.right)
            {
                assertEquals(trim[0], image.getRGB(f.x + f.width + PanelLayout.COLUMN, f.y + 80));
                assertEquals(trim[0], image.getRGB(f.x + 80, f.y + f.height + PanelLayout.ROW));
            }
            for (int x : new int[]{f.x, seam - 1, seam, seam + 1, seam + 2, seam + 3, f.x + f.width - 1})
                for (int y : new int[]{f.y, row - 1, row, row + 1, row + 2, row + 3, f.y + f.height - 1})
                {
                    int d = Math.max(x - seam, y - row);
                    if (d >= 3 && config.fill)
                    {
                        assertEquals(headerStone(x, y), image.getRGB(x, y));
                        continue;
                    }
                    int color = d < 0 ? Color.MAGENTA.getRGB() : d < 3 ? trim[d] : expected;
                    assertEquals(color, image.getRGB(x, y));
                }
            assertEquals(Background.WALNUT.color.getRGB(), image.getRGB(0, 0));
        }
        verify(client, never()).getWidgetSpriteOverrides();
    }

    @Test public void fixedModernKeepsTheSceneClearAndMasksBothControlAreas()
    {
        Client client = mock(Client.class);
        for (boolean bars : new boolean[]{false, true})
        for (boolean fill : new boolean[]{false, true})
        {
            config.fill = fill;
            Frame f = PanelLayout.fitFixed(VIEW, config, Mode.FRAMED_MODERN, bars ? 20 : 0);
            assertEquals(bars ? 516 : 563, f.sceneWidth);
            assertTrue(f.outsideHud);
            assertEquals(fill, f.panels != null && f.panels.clearViewPanel);
            BufferedImage image = render(f, client);
            int[] trim = {0xff211b16, 0xff5b5040, 0xff141210};
            for (int y = 0; y < f.height; y++)
            for (int x = 0; x < f.width; x++)
            {
                int pixel = image.getRGB(f.x + x, f.y + y);
                int edge = Math.max(x - f.sceneWidth, y - 359);
                if (edge < 0) assertEquals(Color.MAGENTA.getRGB(), pixel);
                else if (edge < 3) assertEquals(trim[edge], pixel);
                else if (!fill) assertEquals(Background.WALNUT.color.getRGB(), pixel);
                else assertEquals(headerStone(f.x + x, f.y + y), pixel);
            }
        }
        verify(client, never()).getWidgetSpriteOverrides();
    }

    @Test public void fixedModernReservesControlSpaceEvenInTallOrStretchedWindows()
    {
        config.fill = true;
        for (Dimension screen : new Dimension[]{new Dimension(765, 503), new Dimension(770, 512),
            new Dimension(858, 607), new Dimension(997, 1360),
            new Dimension(1366, 768), VIEW, WIDE, new Dimension(3440, 1440)})
        for (int requested : new int[]{100, 118, 150, 200, 400})
        for (int mask = 0; mask < 4; mask++)
        {
            config.right = (mask & 1) != 0;
            config.bottom = (mask & 2) != 0;
            double scale = 1 + (ScalePlan.fit(requested, screen.width, screen.height, 785) - 100) / 100.0;
            Dimension logical = new Dimension((int) (screen.width / scale), (int) (screen.height / scale));
            Frame f = PanelLayout.fitFixed(logical, config, Mode.FRAMED_MODERN, 20);
            Frame compact = PanelLayout.fitFixed(logical, config, Mode.FRAMED_MODERN, 0);
            assertEquals(Math.min(785, screen.width), compact.width);
            assertEquals(compact.width - 222, compact.sceneWidth);
            assertEquals(f.width - 261, f.sceneWidth);
            Frame classic = PanelLayout.fit(logical, config);
            assertEquals(765, classic.width);
            assertEquals(503, classic.height);
            assertEquals(Math.min(777, screen.width), f.width);
            assertEquals(Math.min(527, screen.height), f.height);
            assertTrue(new Rectangle(logical).contains(bounds(f)));
            if (screen.width >= 777) assertEquals(519, f.sceneWidth + SceneClip.EDGE);
            if (screen.height >= 527) assertEquals(359, f.height - Frame.CHAT);
            assertFalse(classic.outsideHud);
            assertTrue(f.panels.clearViewPanel);
            if (f.panels.right != null) assertEquals(f.x + f.width, f.panels.right.x);
            if (f.panels.bottom != null) assertEquals(f.y + f.height, f.panels.bottom.y);
        }
    }

    @Test public void modernFixedFitsConfiguredBarsAndKeepsTrimFlushWithChat()
    {
        for (int width = 3; width <= 40; width++)
        {
            int wanted = Math.max(765, 519 + 218 + 2 * width);
            assertEquals(wanted, PanelLayout.modernWidth(width));
            for (int zoom : new int[]{100, 118, 125, 150, 200, 400})
            {
                int scale = ScalePlan.fit(zoom, 1280, 960, wanted);
                double factor = 1 + (scale - 100) / 100.0;
                Dimension logical = new Dimension((int) (1280 / factor), (int) (960 / factor));
                Frame f = PanelLayout.fitFixed(logical, config, Mode.FRAMED_MODERN, width);
                assertEquals(wanted, f.width);
                assertEquals(519, f.sceneWidth + SceneClip.EDGE);
                assertTrue(f.width - 204 - 11 - 2 * width >= 522);
                assertEquals(527, f.sceneHeight(true));
            }
        }
    }

    @Test public void regularModernIgnoresTheClearViewFill()
    {
        assertTrue(new OuterFrameConfig() {}.clearViewPanel());
        config.fill = true;
        Frame f = PanelLayout.fitModern(VIEW, VIEW, config);
        assertFalse(f.outsideHud);
        BufferedImage image = render(f, mock(Client.class));
        assertEquals(Color.MAGENTA.getRGB(), image.getRGB(f.x + f.width - 1, f.y + f.height - 1));
    }

    @Test public void cameraLetterboxIsMaskedOnlyInsideTheCurrentScene()
    {
        Client client = mock(Client.class);
        for (Mode mode : MODES)
        {
            Frame f = PanelLayout.fitOutside(VIEW, VIEW, config, mode);
            int width = f.width - Frame.sideWidth(mode), height = f.height - Frame.CHAT;
            when(client.getViewportWidth()).thenReturn(width - 16);
            when(client.getViewportHeight()).thenReturn(height);
            when(client.getViewportXOffset()).thenReturn(f.x + 8);
            when(client.getViewportYOffset()).thenReturn(f.y);
            BufferedImage image = render(f, client);
            assertEquals(Color.BLACK.getRGB(), image.getRGB(f.x + 7, f.y));
            assertEquals(Color.MAGENTA.getRGB(), image.getRGB(f.x + 8, f.y));
            assertEquals(Color.BLACK.getRGB(), image.getRGB(f.x + width - 1, f.y));
            assertEquals(0xff211b16, image.getRGB(f.x + width, f.y));
            assertEquals(Background.WALNUT.color.getRGB(), image.getRGB(f.x + width + 3, f.y));
        }
    }
}

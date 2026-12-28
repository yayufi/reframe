package com.outerframe;

import com.outerframe.OuterFrameConfig.Background;
import com.outerframe.OuterFrameConfig.Preset;
import com.outerframe.PinnedMapHost.Mode;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class OutsideHudTest
{
    private static final Dimension VIEW = new Dimension(1920, 1080);
    private static final Dimension WIDE = new Dimension(2560, 1440);
    private final Options config = new Options();

    private static final class Options implements OuterFrameConfig
    {
        boolean fill;
        Preset size = Preset.MEDIUM;
        @Override public Preset preset() { return size; }
        @Override public Dimension gameSize() { return FrameFitTest.size(ScalePlan.request(this)); }
        @Override public boolean keepClassicRatio() { return true; }
        @Override public boolean stoneBackdrop() { return fill; }
    }

    private static Rectangle bounds(Frame f)
    {
        return new Rectangle(f.x, f.y, f.width, f.height);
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

    private static int stone(int x, int y)
    {
        BufferedImage tile = PanelSkin.STONE.getImage();
        return tile.getRGB(x % tile.getWidth(), y % tile.getHeight());
    }

    @Test public void grainDoesNotRestartAtAnEdgeOrMoveBetweenFrames()
    {
        config.size = Preset.CLASSIC;
        config.fill = true;
        Frame f = FrameFitTest.fitFixed(VIEW, config, Mode.MODERN);
        MarginOverlay overlay = new MarginOverlay(() -> f);
        BufferedImage a = paint(f, overlay);
        BufferedImage b = paint(f, overlay);
        int x0 = f.x + f.width - 100, y0 = f.y + f.height - 130;
        for (int y = y0; y < y0 + 40; y++)
        for (int x = x0; x < x0 + 40; x++)
        {
            assertEquals(a.getRGB(x, y), b.getRGB(x, y));
            assertEquals(a.getRGB(x, y - 384), b.getRGB(x, y));
            assertEquals(a.getRGB(x - 384, y), b.getRGB(x, y));
        }
    }

    @Test public void floatingControlsLoseTheirOutlineAndShadowButTheWorldKeepsItsTrim()
    {
        int background = Background.WALNUT.color.getRGB();
        int[] trim = {0xff211b16, 0xff5b5040, 0xff141210};
        for (boolean fill : new boolean[]{false, true})
        {
            config.fill = fill;
            Frame f = FrameFitTest.fitFixed(VIEW, config, Mode.MODERN);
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

    @Test public void tallModernWorldKeepsItsBottomEdgeOnlyBelowTheScene()
    {
        Frame f = FrameFitTest.fitFixed(VIEW, config, Mode.MODERN);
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

    @Test public void fixedModernKeepsTheSceneClearAndMasksBothControlAreas()
    {
        Client client = mock(Client.class);
        for (boolean fill : new boolean[]{false, true})
        {
            config.fill = fill;
            Frame f = FrameFitTest.fitFixed(VIEW, config, Mode.MODERN);
            assertEquals(558, f.sceneWidth);
            assertTrue(f.outsideHud);
            assertEquals(fill, f.backdrop);
            BufferedImage image = render(f, client);
            int[] trim = {0xff211b16, 0xff5b5040, 0xff141210};
            for (int y = 0; y < f.height; y++)
            for (int x = 0; x < f.width; x++)
            {
                int pixel = image.getRGB(f.x + x, f.y + y);
                int edge = Math.max(x - f.sceneWidth, y - 347);
                if (edge < 0) assertEquals(Color.MAGENTA.getRGB(), pixel);
                else if (edge < 3) assertEquals(trim[edge], pixel);
                else if (!fill) assertEquals(Background.WALNUT.color.getRGB(), pixel);
                else assertEquals(stone(f.x + x, f.y + y), pixel);
            }
        }
        verify(client, never()).getWidgetSpriteOverrides();
    }

    @Test public void fixedModernIsTwelvePixelsTallerSoTheInventoryFitsUnderTheMinimap()
    {
        config.fill = true;
        // The game's own minimap, inventory and two rows of tabs.
        assertEquals(168 + 275 + 72, FrameFit.MODERN_HEIGHT);
        for (Dimension screen : new Dimension[]{new Dimension(765, 515), new Dimension(997, 1360), VIEW, WIDE})
        {
            Rectangle classic = bounds(FrameFitTest.fitFixed(screen, config, Mode.CLASSIC));
            Frame modern = FrameFitTest.fitFixed(screen, config, Mode.MODERN);
            assertEquals(new Dimension(765, 503), classic.getSize());
            assertEquals(new Dimension(765, 515), bounds(modern).getSize());
            assertEquals(classic.x, modern.x);
            assertTrue(modern.outsideHud);
            assertTrue(modern.backdrop);
            // Modern's scene continues to the inventory instead of leaving a gap.
            assertEquals(558, modern.sceneWidth);
            assertEquals(347, modern.sceneHeight(false));
            assertEquals(515, modern.sceneHeight(true));
        }
    }

    @Test public void shortWindowsKeepFixedModernAtTheHeightTheyHave()
    {
        config.fill = true;
        for (int height = 503; height <= 515; height++)
        {
            Frame f = FrameFitTest.fitFixed(new Dimension(765, height), config, Mode.MODERN);
            assertEquals(new Rectangle(0, 0, 765, height), bounds(f));
            assertEquals(height - Frame.CHAT, f.sceneHeight(false));
            assertEquals(height, f.sceneHeight(true));
        }
        assertNull(FrameFitTest.fitFixed(new Dimension(764, 600), config, Mode.MODERN));
        assertNull(FrameFitTest.fitFixed(new Dimension(900, 502), config, Mode.MODERN));
    }

    @Test public void nativeModernIgnoresTheStoneBackdrop()
    {
        assertTrue(new OuterFrameConfig() {}.stoneBackdrop());
        config.fill = true;
        Frame f = FrameFitTest.fitModern(VIEW, VIEW, config);
        assertFalse(f.outsideHud);
        BufferedImage image = render(f, mock(Client.class));
        assertEquals(Color.MAGENTA.getRGB(), image.getRGB(f.x + f.width - 1, f.y + f.height - 1));
    }

    @Test public void cameraLetterboxIsMaskedOnlyInsideTheCurrentScene()
    {
        Client client = mock(Client.class);
        Frame f = FrameFitTest.fitFixed(VIEW, config, Mode.MODERN);
        int width = f.sceneWidth, height = f.sceneHeight(false);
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

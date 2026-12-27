package com.outerframe;

import com.outerframe.OuterFrameConfig.Preset;
import java.awt.Canvas;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.client.plugins.stretchedmode.TranslateMouseListener;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ModernFrameTest
{
    private static final class Options implements OuterFrameConfig
    {
        Preset size = Preset.MEDIUM;
        int x, y;
        @Override public Preset preset() { return size; }
        @Override public Dimension gameSize() { return FrameFitTest.size(ScalePlan.request(this)); }
        @Override public boolean keepClassicRatio() { return true; }
        @Override public int dx() { return x; }
        @Override public int dy() { return y; }
    }

    private final Options config = new Options();
    private final Dimension view = new Dimension(1920, 1080);

    private static Rectangle game(Frame f)
    {
        assertEquals(PinnedMapHost.Mode.MODERN, f.mode);
        return new Rectangle(f.x, f.y, f.width, f.height);
    }

    private Rectangle physical(Frame f, Dimension canvas)
    {
        double sx = (double) view.width / canvas.width;
        double sy = (double) view.height / canvas.height;
        int left = (int) Math.round(f.x * sx), top = (int) Math.round(f.y * sy);
        return new Rectangle(left, top, (int) Math.round((f.x + f.width) * sx) - left,
            (int) Math.round((f.y + f.height) * sy) - top);
    }

    @Test public void physicalPresetCancelsFractionalStretchAndRespectsTheNativeMinimum()
    {
        for (Dimension canvas : new Dimension[]{view, new Dimension(1536, 864), new Dimension(1535, 865),
            new Dimension(1280, 720)})
        {
            Frame frame = FrameFitTest.fitModern(canvas, view, config);
            Rectangle seen = physical(frame, canvas);
            assertEquals(1147.5, seen.width, 1.5);
            assertEquals(754.5, seen.height, 1.5);
        }
        config.size = Preset.CLASSIC;
        Frame min = FrameFitTest.fitModern(new Dimension(1280, 720), view, config);
        assertEquals(new Dimension(765, 503), game(min).getSize());
        assertTrue(FrameFitTest.fitModern(new Dimension(765,503), view, config).fillsCanvas());
        assertNull(FrameFitTest.fitModern(new Dimension(764, 700), view, config));
        assertNull(FrameFitTest.fitModern(view, new Dimension(), config));
    }

    @Test public void manualSizeAndAnOversizedPresetStayOnTheCanvas()
    {
        Frame medium = FrameFitTest.fitModern(view, view, config);
        assertEquals(1148, medium.width);
        config.size = Preset.QUAD;
        for (Dimension small : new Dimension[]{new Dimension(1152, 810), new Dimension(900, 600)})
        {
            Frame frame = FrameFitTest.fitModern(small, small, config);
            assertTrue(new Rectangle(small).contains(game(frame)));
        }
    }

    @Test public void stretchedOffsetsAlwaysFitAndLeaveNativeInputInsideTheWholeArea()
    {
        Dimension canvas = new Dimension(1536, 864);
        config.x = Integer.MAX_VALUE;
        config.y = Integer.MIN_VALUE;
        Frame f = FrameFitTest.fitModern(canvas, view, config);
        assertEquals(canvas.width, f.x + f.width);
        assertEquals(0, f.y);
        MarginInput listener = new MarginInput(() -> f, () -> false);
        for (int x : new int[]{f.x - 1, f.x, f.x + f.width - 1, f.x + f.width})
            for (int y : new int[]{f.y - 1, f.y, f.y + f.height - 1, f.y + f.height})
            {
                MouseEvent e = new MouseEvent(new Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, x, y, 1,
                    false, MouseEvent.BUTTON1);
                assertEquals(!game(f).contains(x, y), listener.mousePressed(e).isConsumed());
            }
    }

    @Test public void runeLiteTranslatesStretchedMousePressesOnceBeforeTheMarginCheck()
    {
        Client client = mock(Client.class);
        TranslateMouseListener translator = new TranslateMouseListener(client);
        Canvas canvas = new Canvas();
        canvas.setSize(view);
        Dimension logical = new Dimension(1536, 864);
        when(client.getStretchedDimensions()).thenReturn(view);
        when(client.getRealDimensions()).thenReturn(logical);
        Frame f = FrameFitTest.fitModern(logical, view, config);
        Rectangle screen = physical(f, logical);
        MarginInput input = new MarginInput(() -> f, () -> false);
        for (int x : new int[]{screen.x - 3, screen.x + 3, screen.x + screen.width / 2,
            screen.x + screen.width - 3, screen.x + screen.width + 3})
            for (int y : new int[]{screen.y - 3, screen.y + 3, screen.y + screen.height / 2,
                screen.y + screen.height - 3, screen.y + screen.height + 3})
            {
                MouseEvent display = new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 1L, 0, x, y, 1,
                    false, MouseEvent.BUTTON1);
                MouseEvent translated = translator.mousePressed(display);
                assertEquals((int) (x / 1.25), translated.getX());
                assertEquals((int) (y / 1.25), translated.getY());
                assertEquals(!screen.contains(x, y), input.mousePressed(translated).isConsumed());
            }
    }

    @Test public void sceneMaskDoesNotCoverModernChatInventoryOrMinimap()
    {
        assertNativeArt(FrameFitTest.fitModern(view, view, config));
        assertNativeArt(FrameFitTest.fitResizable(view, view, config, PinnedMapHost.Mode.NATIVE_CLASSIC, false));
    }

    private void assertNativeArt(Frame f)
    {
        BufferedImage buffer = new BufferedImage(view.width, view.height, BufferedImage.TYPE_INT_ARGB);
        Client client = mock(Client.class);
        Graphics2D graphics = buffer.createGraphics();
        try
        {
            new MarginOverlay(() -> f, () -> client, () -> false).render(graphics);
        }
        finally
        {
            graphics.dispose();
        }
        verifyNoInteractions(client);
        assertNotEquals(0, buffer.getRGB(2, 2));
        for (int y = f.y; y < f.y + f.height; y++)
            for (int x = f.x; x < f.x + f.width; x++)
                assertEquals(0, buffer.getRGB(x, y));
    }
}

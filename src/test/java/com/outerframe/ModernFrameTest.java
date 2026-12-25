package com.outerframe;

import com.outerframe.OuterFrameConfig.Preset;
import com.outerframe.atlas.MapPlacement;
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
        boolean dock, portrait, invert, panels, opaque, fill;
        int x, y;
        @Override public Preset preset() { return size; }
        @Override public boolean pinnedMap() { return dock; }
        @Override public boolean showMapPanel() { return dock; }
        @Override public boolean verticalMap() { return portrait; }
        @Override public boolean invertMapSide() { return invert; }
        @Override public boolean topPanel() { return true; }
        @Override public boolean transparentBar() { return !opaque; }
        @Override public boolean leftPanel() { return panels; }
        @Override public boolean rightPanel() { return panels; }
        @Override public boolean bottomPanel() { return panels; }
        @Override public boolean fillGap() { return fill; }
        @Override public int dx() { return x; }
        @Override public int dy() { return y; }
    }

    private final Options config = new Options();
    private final Dimension view = new Dimension(1920, 1080);

    private static Rectangle game(Frame f)
    {
        assertEquals(PinnedMapHost.Mode.FRAMED_MODERN, f.mode);
        return new Rectangle(f.x, f.y, f.width, f.height);
    }

    @Test public void physicalPresetCancelsFractionalStretchAndRespectsTheNativeMinimum()
    {
        for (Dimension canvas : new Dimension[]{view, new Dimension(1536, 864), new Dimension(1535, 865),
            new Dimension(1280, 720)})
        {
            Frame frame = PanelLayout.fitModern(canvas, view, config);
            Rectangle seen = MapPlacement.physical(game(frame), canvas, new Rectangle(view));
            assertEquals(1147.5, seen.width, 1.5);
            assertEquals(754.5, seen.height, 1.5);
            assertEquals(frame.x + frame.width, frame.panels.readout.getMaxX(), 0);
            assertEquals(765, frame.panels.readout.width);
        }
        config.size = Preset.CLASSIC;
        Frame min = PanelLayout.fitModern(new Dimension(1280, 720), view, config);
        assertEquals(new Dimension(765, 503), game(min).getSize());
        assertTrue(PanelLayout.fitModern(new Dimension(765,503), view, config).fillsCanvas());
        assertNull(PanelLayout.fitModern(new Dimension(764, 700), view, config));
        assertNull(PanelLayout.fitModern(view, new Dimension(), config));
        config.size = Preset.OFF;
        assertNull(PanelLayout.fitModern(view, view, config));
    }

    @Test public void fourEdgesKeepTheStripPanelsAndFilledGapWithFractionalStretch()
    {
        Dimension canvas = new Dimension(2048, 1152), screen = new Dimension(2560, 1440);
        config.dock = config.panels = true;
        for (int mask = 0; mask < 16; mask++)
        {
            config.portrait = (mask & 1) != 0;
            config.invert = (mask & 2) != 0;
            config.opaque = (mask & 4) != 0;
            config.fill = (mask & 8) != 0;
            Frame f = PanelLayout.fitModern(canvas, screen, config);
            PanelLayout panels = f.panels;
            Rectangle frame = game(f);
            Rectangle map = panels.dock(frame, canvas, new Rectangle(screen));
            Rectangle logical = MapPlacement.logical(map, new Rectangle(screen), canvas);
            assertFalse(frame.intersects(logical));
            assertTrue(new Rectangle(screen).contains(map));
            assertEquals(f.width, panels.top.width);
            assertEquals(f.width, panels.bottom.width);
            assertEquals(f.x + f.width, panels.right.x);
            assertEquals(config.opaque ? panels.top.y : f.y, panels.left.y);
            assertEquals(config.fill, panels.between != null);
            if (config.portrait)
            {
                assertEquals(config.invert, logical.x > f.x);
                assertEquals(panels.left.y, logical.y);
                assertEquals(panels.left.height, logical.height);
            }
            else
            {
                assertEquals(config.invert, logical.y < f.y);
                assertTrue(panels.hasDoors(frame, logical));
                Rectangle trim = panels.dockOutline(f, new Rectangle(f.x, logical.y, f.width, logical.height));
                assertEquals(f.width + 420, trim.width);
                assertTrue(logical.y >= f.y + f.height || logical.getMaxY() <= panels.top.y);
            }
        }
    }

    @Test public void manualSizeAndAnOversizedPresetStillFitADock()
    {
        config.dock = true;
        config.size = Preset.MEDIUM;
        Frame medium = PanelLayout.fitModern(view, view, config);
        Rectangle map = medium.panels.dock(game(medium), view, new Rectangle(view));
        assertEquals(1148, medium.width);
        assertTrue(map.y >= medium.y + medium.height);
        config.size = Preset.QUAD;
        for (boolean portrait : new boolean[]{true, false})
        {
            config.portrait = portrait;
            Dimension small = new Dimension(1152, 810);
            Frame frame = PanelLayout.fitModern(small, small, config);
            map = frame.panels.dock(game(frame), small, new Rectangle(small));
            assertTrue(new Rectangle(small).contains(map));
            assertFalse(map.intersects(game(frame)));
            assertEquals(portrait, map.x < frame.x);
        }
        Dimension tiny = new Dimension(900, 600);
        Frame frame = PanelLayout.fitModern(tiny, tiny, config);
        assertNull(frame.panels.dock(game(frame), tiny, new Rectangle(tiny)));
    }

    @Test public void stretchedOffsetsAlwaysFitAndLeaveNativeInputInsideTheWholeArea()
    {
        Dimension canvas = new Dimension(1536, 864);
        config.x = Integer.MAX_VALUE;
        config.y = Integer.MIN_VALUE;
        Frame f = PanelLayout.fitModern(canvas, view, config);
        assertEquals(canvas.width, f.x + f.width);
        assertEquals(f.panels.top.height, f.y);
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
        config.dock = true;
        config.portrait = true;
        Frame f = PanelLayout.fitModern(logical, view, config);
        Rectangle screen = MapPlacement.physical(game(f), logical, new Rectangle(view));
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
        assertNativeArt(PanelLayout.fitModern(view, view, config));
        assertNativeArt(PanelLayout.fitResizable(view, view, config, PinnedMapHost.Mode.NATIVE_CLASSIC, false));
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

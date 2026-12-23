package com.outerframe;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.SpritePixels;
import net.runelite.api.gameval.InterfaceID.Toplevel;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.SpriteID;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class FrameTrimTest
{
    private final Client client = mock(Client.class);
    private final Frame f = Frame.fit(1300, 800, -31, 17);
    private final BufferedImage canvas = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_RGB);
    private boolean expanded;
    private final MarginOverlay overlay = new MarginOverlay(() -> f, () -> client, () -> expanded);

    private static SpritePixels pixel(Color color)
    {
        SpritePixels sprite = mock(SpritePixels.class);
        BufferedImage img = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, color.getRGB());
        when(sprite.toBufferedImage()).thenReturn(img);
        return sprite;
    }

    private void paint()
    {
        Graphics2D g = canvas.createGraphics();
        try
        {
            g.setColor(Color.GREEN);
            g.fillRect(0, 0, f.canvasWidth, f.canvasHeight);
            assertNull(overlay.render(g));
            assertEquals(Color.GREEN, g.getColor());
        }
        finally
        {
            g.dispose();
        }
    }

    private void check(int x, int y, Color color)
    {
        assertEquals(color.getRGB(), canvas.getRGB(f.x + x, f.y + y));
    }

    @Test
    public void frameHasNoGapsOrOverlapWithScene()
    {
        SpritePixels stone = pixel(Color.GRAY);
        when(client.getSprites(any(), anyInt(), eq(0))).thenReturn(new SpritePixels[]{stone});
        paint();
        check(-1, 0, new Color(0x211B16));
        check(0, 0, Color.GRAY);
        check(764, 3, Color.GRAY);
        check(516, 159, Color.GRAY);
        check(764, 159, Color.GRAY);
        check(664, 167, Color.GRAY);
        check(519, 338, Color.GRAY);
        check(546, 465, Color.GRAY);
        check(516, 338, Color.BLACK);
        check(3, 337, Color.GRAY);
        check(4, 4, Color.GREEN);
        check(515, 337, Color.GREEN);

        expanded = true;
        paint();
        check(0, 479, Color.GRAY);
        check(518, 479, Color.GRAY);
        check(4, 338, Color.BLACK);
        check(515, 479, Color.BLACK);
        check(515, 337, Color.GREEN);
        check(0, 480, Color.BLACK);
        verify(client, times(7)).getSprites(any(), anyInt(), eq(0));
        verify(stone, times(7)).toBufferedImage();
    }

    @Test
    public void trimFollowsMovedPanelsAndResetWithoutChangingWidgetPositions()
    {
        LayoutTest.Root map = new LayoutTest.Root(false);
        LayoutTest.Root inventory = new LayoutTest.Root(false);
        when(client.getWidget(ToplevelOsrsStretch.MAP_CONTAINER)).thenReturn(map.widget);
        when(client.getWidget(ToplevelOsrsStretch.SIDE_MENU)).thenReturn(inventory.widget);
        Map<Integer, SpritePixels> pieces = Map.of(
            Toplevel.MAPCONTAINER_GRAPHIC0, pixel(Color.BLUE),
            Toplevel.MAPCONTAINER_GRAPHIC1, pixel(Color.ORANGE),
            Toplevel.MAPCONTAINER_GRAPHIC2, pixel(Color.YELLOW),
            Toplevel.GAMEFRAME_GRAPHIC6, pixel(Color.MAGENTA));
        when(client.getWidgetSpriteOverrides()).thenReturn(pieces);
        map.left = 100;
        map.top = 40;
        inventory.left = 250;
        inventory.top = 9;
        paint();
        check(110, 80, Color.ORANGE);
        check(340, 80, Color.YELLOW);
        check(222, 198, Color.BLUE);
        check(260, 181, Color.MAGENTA);
        check(516, 80, Color.BLACK);
        check(725, 80, Color.BLACK);
        check(600, 162, Color.BLACK);
        check(519, 338, Color.BLACK);
        map.top = 340;
        paint();
        check(111, 502, Color.BLUE);
        check(111, 503, new Color(0x211B16));
        map.left = inventory.left = 516;
        map.top = 4;
        inventory.top = 167;
        paint();
        check(110, 80, Color.GREEN);
        check(260, 181, Color.GREEN);
        check(516, 80, Color.ORANGE);
        check(725, 80, Color.YELLOW);
        check(600, 162, Color.BLUE);
        check(519, 338, Color.MAGENTA);
        when(map.widget.isHidden()).thenReturn(true);
        when(inventory.widget.isHidden()).thenReturn(true);
        paint();
        check(516, 80, Color.BLACK);
        check(519, 338, Color.BLACK);
        for (LayoutTest.Root panel : new LayoutTest.Root[]{map, inventory})
        {
            verify(panel.widget, never()).revalidate();
            verify(panel.widget, never()).setForcedPosition(anyInt(), anyInt());
        }
    }

    @Test
    public void runtimeOverridesHavePriorityAndCanBeRemoved()
    {
        Map<Integer, SpritePixels> widgets = new HashMap<>();
        Map<Integer, SpritePixels> sprites = new HashMap<>();
        when(client.getWidgetSpriteOverrides()).thenReturn(widgets);
        when(client.getSpriteOverrides()).thenReturn(sprites);
        paint(); // Cache still loading.
        check(0, 0, Color.BLACK);
        sprites.put(SpriteID.MAIN_TOP, pixel(Color.RED));
        paint();
        check(0, 0, Color.RED);
        widgets.put(Toplevel.GAMEFRAME_GRAPHIC0, pixel(Color.BLUE));
        paint();
        check(0, 0, Color.BLUE);
        widgets.clear();
        paint();
        check(0, 0, Color.RED);
        sprites.clear();
        paint();
        check(0, 0, Color.BLACK);
        check(4, 4, Color.GREEN);
    }

    @Test
    public void minimizedChatExposesAdditionalSceneButStillMasksChannelRow()
    {
        MarginOverlay tall = new MarginOverlay(() -> f, () -> client, () -> false, () -> true);
        when(client.getViewportXOffset()).thenReturn(f.x + 5);
        when(client.getViewportYOffset()).thenReturn(f.y + 5);
        when(client.getViewportWidth()).thenReturn(510);
        when(client.getViewportHeight()).thenReturn(474);
        Graphics2D g = canvas.createGraphics();
        try
        {
            g.setColor(Color.GREEN);
            g.fillRect(0, 0, f.canvasWidth, f.canvasHeight);
            tall.render(g);
            check(4, 340, Color.BLACK);
            check(5, 340, Color.GREEN);
            check(514, 478, Color.GREEN);
            check(515, 478, Color.BLACK);
            check(200, 479, Color.BLACK);
            check(200, 480, Color.BLACK);
            when(client.getViewportWidth()).thenReturn(512);
            when(client.getViewportHeight()).thenReturn(476);
            g.fillRect(0, 0, f.canvasWidth, f.canvasHeight);
            tall.render(g);
            check(3, 479, Color.BLACK);
            check(4, 479, Color.GREEN);
            check(515, 479, Color.GREEN);
            check(516, 479, Color.BLACK);
            check(100, 480, Color.BLACK);
        }
        finally
        {
            g.dispose();
        }
    }
}

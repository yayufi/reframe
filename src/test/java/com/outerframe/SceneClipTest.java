package com.outerframe;

import com.google.inject.Guice;
import com.google.inject.Injector;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Collections;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayRenderer;
import net.runelite.client.ui.overlay.tooltip.TooltipOverlay;
import net.runelite.client.ui.overlay.worldmap.WorldMapOverlay;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Real RuneLite sorting and painting with simulated markers at core overlay priorities. */
public final class SceneClipTest
{
    private final Frame frame = Frame.fit(1647, 1008, 138, -82);
    private final Client client = mock(Client.class);

    private static final class Stripe extends Overlay
    {
        private final int y;

        Stripe(OverlayLayer layer, float priority, int y)
        {
            this.y = y;
            setLayer(layer);
            setPosition(OverlayPosition.DYNAMIC);
            setPriority(priority);
        }

        @Override
        public Dimension render(Graphics2D g)
        {
            g.setColor(Color.YELLOW);
            g.fillRect(0, y, 1700, 2);
            g.drawString("Ground item", 15, y + 18);
            return null;
        }
    }

    private Injector overlayFixture()
    {
        when(client.isResized()).thenReturn(true);
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(client.getCanvasWidth()).thenReturn(frame.canvasWidth);
        when(client.getCanvasHeight()).thenReturn(frame.canvasHeight);
        when(client.getRealDimensions()).thenReturn(new Dimension(frame.canvasWidth, frame.canvasHeight));
        when(client.getViewportWidth()).thenReturn(512);
        when(client.getViewportHeight()).thenReturn(334);
        when(client.getViewportXOffset()).thenReturn(frame.x + 4);
        when(client.getViewportYOffset()).thenReturn(frame.y + 4);
        when(client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(0, 0));
        EventBus bus = new EventBus();
        ConfigManager config = mock(ConfigManager.class);
        return Guice.createInjector(b -> {
            b.bind(Client.class).toProvider(() -> client);
            b.bind(ConfigManager.class).toProvider(() -> config);
            b.bind(RuneLiteConfig.class).toInstance(new RuneLiteConfig() {});
            b.bind(EventBus.class).toInstance(bus);
            b.bind(ClientUI.class).toProvider(() -> mock(ClientUI.class));
            b.bind(ChatMessageManager.class).toProvider(() -> mock(ChatMessageManager.class));
            b.bind(TooltipOverlay.class).toProvider(() -> mock(TooltipOverlay.class));
            b.bind(WorldMapOverlay.class).toProvider(() -> mock(WorldMapOverlay.class));
        });
    }

    @Test
    public void sceneDrawingsStopAtViewportAndPanelsRemainVisible()
    {
        Injector injector = overlayFixture();
        OverlayRenderer renderer = injector.getInstance(OverlayRenderer.class);
        OverlayManager overlays = injector.getInstance(OverlayManager.class);
        int y = frame.y + 10;
        // Add the background between other overlays to ensure ordering is by priority.
        overlays.add(new Stripe(OverlayLayer.ABOVE_SCENE, Overlay.PRIORITY_LOW, y));
        overlays.add(new Stripe(OverlayLayer.UNDER_WIDGETS, Overlay.PRIORITY_HIGHEST, y + 180));
        MarginOverlay margins = new MarginOverlay(() -> frame, () -> client, () -> false);
        margins.setBackground(OuterFrameConfig.Background.BLACK);
        overlays.add(margins);
        overlays.add(new Stripe(OverlayLayer.ABOVE_SCENE, Overlay.PRIORITY_DEFAULT, y + 30));
        overlays.add(new Stripe(OverlayLayer.ABOVE_SCENE, Overlay.PRIORITY_MED, y + 60));
        overlays.add(new Stripe(OverlayLayer.ABOVE_SCENE, Overlay.PRIORITY_MED, frame.y + 408));
        overlays.add(new Stripe(OverlayLayer.UNDER_WIDGETS, Overlay.PRIORITY_LOW, y + 90));
        overlays.add(new Stripe(OverlayLayer.UNDER_WIDGETS, Overlay.PRIORITY_HIGH, y + 150));
        overlays.add(new Stripe(OverlayLayer.ABOVE_WIDGETS, Overlay.PRIORITY_LOW, y + 120));
        BufferedImage image = new BufferedImage(frame.canvasWidth, frame.canvasHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try
        {
            g.setColor(Color.CYAN);
            g.fillRect(0, 0, frame.canvasWidth, frame.canvasHeight);
            renderer.renderOverlayLayer(g, OverlayLayer.ABOVE_SCENE);
            renderer.renderOverlayLayer(g, OverlayLayer.UNDER_WIDGETS);
            for (int row : new int[]{y, y + 30, y + 60, y + 90, y + 150})
            {
                assertEquals(Color.YELLOW.getRGB(), image.getRGB(frame.x + 4, row));
                assertEquals(Color.YELLOW.getRGB(), image.getRGB(frame.x + 515, row));
                for (int x : new int[]{17, frame.x + 3, frame.x + 516, frame.x + 600, frame.canvasWidth - 1})
                {
                    assertEquals(Color.BLACK.getRGB(), image.getRGB(x, row));
                }
                for (int x = 0; x < 150; ++x)
                {
                    for (int dy = 0; dy < 25; ++dy)
                    {
                        assertEquals(Color.BLACK.getRGB(), image.getRGB(x, row + dy));
                    }
                }
            }
            assertEquals(Color.BLACK.getRGB(), image.getRGB(frame.x + 20, frame.y + 408));
            assertEquals(Color.CYAN.getRGB(), image.getRGB(frame.x + 4, frame.y + 4));
            assertEquals(Color.CYAN.getRGB(), image.getRGB(frame.x + 515, frame.y + 337));
            // Keep RuneLite's highest-priority widget feedback and later HUD layers visible.
            assertEquals(Color.YELLOW.getRGB(), image.getRGB(17, y + 180));
            renderer.renderAfterInterface(g, InterfaceID.TOPLEVEL_OSRS_STRETCH, Collections.emptyList());
            assertEquals(Color.YELLOW.getRGB(), image.getRGB(17, y + 120));
        }
        finally
        {
            g.dispose();
        }
    }

    @Test
    public void resourceIconsStopAtAllFourEdgesInEitherPluginOrder()
    {
        int x = frame.x + 260;
        int y = frame.y + 171;
        BufferedImage icon = new BufferedImage(14, 14, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < 14; i++)
            for (int j = 0; j < 14; j++) icon.setRGB(i, j, Color.MAGENTA.getRGB());
        Overlay resources = new Overlay()
        {
            @Override public Dimension render(Graphics2D g)
            {
                for (int cx : new int[]{x - 256, x + 256, 25, frame.canvasWidth - 25})
                    g.drawImage(icon, cx - 7, y - 7, null);
                for (int cy : new int[]{y - 167, y + 167, 25, frame.canvasHeight - 25})
                    g.drawImage(icon, x - 7, cy - 7, null);
                return null;
            }
        };
        resources.setPosition(OverlayPosition.DYNAMIC);
        resources.setPriority(Overlay.PRIORITY_HIGH);
        resources.setLayer(OverlayLayer.UNDER_WIDGETS);
        for (boolean markersFirst : new boolean[]{true, false})
        {
            Injector injector = overlayFixture();
            OverlayRenderer renderer = injector.getInstance(OverlayRenderer.class);
            OverlayManager manager = injector.getInstance(OverlayManager.class);
            if (markersFirst) manager.add(resources);
            manager.add(new MarginOverlay(() -> frame, () -> client, () -> false));
            if (!markersFirst) manager.add(resources);
            BufferedImage canvas = new BufferedImage(frame.canvasWidth, frame.canvasHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = canvas.createGraphics();
            try
            {
                renderer.renderOverlayLayer(g, OverlayLayer.ABOVE_SCENE);
                renderer.renderOverlayLayer(g, OverlayLayer.UNDER_WIDGETS);
            }
            finally
            {
                g.dispose();
            }
            int marked = 0;
            for (int py = 0; py < canvas.getHeight(); py++)
            {
                for (int px = 0; px < canvas.getWidth(); px++)
                {
                    if (canvas.getRGB(px, py) != Color.MAGENTA.getRGB()) continue;
                    assertTrue(px >= x - 256 && px < x + 256 && py >= y - 167 && py < y + 167);
                    marked++;
                }
            }
            assertEquals(4 * 14 * 7, marked);
        }
    }

    @Test
    public void cameraBarsUseActualViewportAndIgnoreStaleCoordinates()
    {
        when(client.getViewportWidth()).thenReturn(480);
        when(client.getViewportHeight()).thenReturn(320);
        when(client.getViewportXOffset()).thenReturn(frame.x + 20, 0);
        when(client.getViewportYOffset()).thenReturn(frame.y + 11, 0);
        BufferedImage image = new BufferedImage(frame.canvasWidth, frame.canvasHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try
        {
            g.setColor(Color.CYAN);
            g.fillRect(0, 0, frame.canvasWidth, frame.canvasHeight);
            SceneClip.paintMargins(g, frame, client);
            assertEquals(Color.BLACK.getRGB(), image.getRGB(frame.x + 19, frame.y + 11));
            assertEquals(Color.BLACK.getRGB(), image.getRGB(frame.x + 20, frame.y + 10));
            assertEquals(Color.CYAN.getRGB(), image.getRGB(frame.x + 20, frame.y + 11));
            assertEquals(Color.CYAN.getRGB(), image.getRGB(frame.x + 499, frame.y + 330));
            assertEquals(Color.BLACK.getRGB(), image.getRGB(frame.x + 500, frame.y + 330));
            assertEquals(Color.BLACK.getRGB(), image.getRGB(frame.x + 499, frame.y + 331));
            g.fillRect(0, 0, frame.canvasWidth, frame.canvasHeight);
            SceneClip.paintMargins(g, frame, client);
            assertEquals(Color.CYAN.getRGB(), image.getRGB(frame.x + 4, frame.y + 4));
            assertEquals(Color.CYAN, g.getColor());
        }
        finally
        {
            g.dispose();
        }
    }
}

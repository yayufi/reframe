package com.outerframe;

import com.google.inject.Guice;
import com.google.inject.Injector;
import com.outerframe.LayoutTest.Root;
import com.outerframe.LayoutTest.Scene;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.gameval.InterfaceID.Chatbox;
import net.runelite.api.gameval.InterfaceID.RaidsOverlay;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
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

/** Exercise RuneLite's real snap corners, widget overlays and layer ordering. */
public final class PanelAlignmentTest
{
    private final Scene scene = new Scene();
    private final Root map = new Root(false);
    private final Root chat = new Root(false);
    private final Root inventory = new Root(false);
    private final ConfigManager config = mock(ConfigManager.class);
    private OverlayManager overlays;
    private ClassicLayout layout;
    private OverlayRenderer renderer;

    private static <T extends Overlay> T unused(Class<T> type)
    {
        T overlay = mock(type);
        when(overlay.getLayer()).thenReturn(OverlayLayer.MANUAL);
        return overlay;
    }

    private void attach(int id, Root panel)
    {
        when(scene.client.getWidget(id)).thenReturn(panel.widget);
        when(panel.widget.getParent()).thenReturn(scene.game.widget);
        when(panel.widget.getBounds()).thenAnswer(i -> new Rectangle(
            scene.game.left + panel.left, scene.game.top + panel.top, panel.width, panel.height));
        doAnswer(i -> {
            panel.left = i.getArgument(0);
            panel.top = i.getArgument(1);
            return null;
        }).when(panel.widget).setForcedPosition(anyInt(), anyInt());
    }

    private static Point position(Root panel)
    {
        return new Point(panel.left, panel.top);
    }

    private void setup(int dx)
    {
        Client client = scene.client;
        when(client.isClientThread()).thenReturn(true);
        when(client.getRealDimensions()).thenReturn(new Dimension(1647, 1008));
        when(client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(0, 0));
        attach(ToplevelOsrsStretch.MAP_CONTAINER, map);
        attach(ToplevelOsrsStretch.CHAT_CONTAINER, chat);
        attach(ToplevelOsrsStretch.SIDE_MENU, inventory);
        when(scene.game.widget.getBounds()).thenAnswer(i -> new Rectangle(
            scene.game.left, scene.game.top, scene.game.width, scene.game.height));
        OuterFrameConfig settings = mock(OuterFrameConfig.class);
        when(settings.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.FIXED_STYLE);
        when(settings.dx()).thenReturn(dx);
        when(settings.dy()).thenReturn(-1008);
        layout = new ClassicLayout(client, settings);
        assertNotNull(layout.update());
        assertEquals(new Point(516, 4), position(map));
        assertEquals(new Point(0, 338), position(chat));
        assertEquals(new Point(516, 167), position(inventory));
        clearInvocations(map.widget, chat.widget, inventory.widget);

        Injector injector = Guice.createInjector(b -> {
            b.bind(Client.class).toProvider(() -> client);
            b.bind(ConfigManager.class).toProvider(() -> config);
            b.bind(RuneLiteConfig.class).toInstance(new RuneLiteConfig() {});
            b.bind(EventBus.class).toInstance(new EventBus());
            b.bind(ClientUI.class).toProvider(() -> mock(ClientUI.class));
            b.bind(ChatMessageManager.class).toProvider(() -> mock(ChatMessageManager.class));
            b.bind(TooltipOverlay.class).toProvider(() -> unused(TooltipOverlay.class));
            b.bind(WorldMapOverlay.class).toProvider(() -> unused(WorldMapOverlay.class));
        });
        renderer = injector.getInstance(OverlayRenderer.class);
        overlays = injector.getInstance(OverlayManager.class);
        overlays.init();
        clearInvocations(config);
    }

    private Point paint()
    {
        assertNotNull(layout.update());
        Graphics2D graphics = new BufferedImage(1647, 1008, BufferedImage.TYPE_INT_RGB).createGraphics();
        try
        {
            renderer.onBeforeRender(new BeforeRender());
            renderer.renderOverlayLayer(graphics, OverlayLayer.UNDER_WIDGETS);
            return position(map);
        }
        finally
        {
            graphics.dispose();
        }
    }

    private Overlay overlay(String name)
    {
        List<Overlay> found = new ArrayList<>();
        assertTrue(name, overlays.anyMatch(o -> name.equals(o.getName()) && found.add(o)));
        return found.get(0);
    }

    private void checkOutline(String name, Root panel)
    {
        assertEquals(name, panel.widget.getBounds(), overlay(name).getBounds());
    }

    private void checkMapPlacement()
    {
        paint(); // RuneLite sizes the widget overlays on the first frame.
        Point moved = paint();
        assertNotEquals(new Point(516, 4), moved);
        checkOutline("RESIZABLE_MINIMAP_STONES_WIDGET", map);
        clearInvocations(map.widget);
        assertNotNull(layout.update());
        assertEquals(moved, position(map));
        assertEquals(moved, paint());
        checkOutline("RESIZABLE_MINIMAP_STONES_WIDGET", map);
        verify(map.widget, never()).setForcedPosition(-1, -1);
        verify(map.widget, never()).revalidate();
        verifyNoInteractions(config);
    }

    @Test
    public void movedSnapCornerAtRightEdge()
    {
        when(config.getConfiguration("runelite", "snapcorner_CANVAS_TOP_RIGHT_location", Point.class))
            .thenReturn(new Point(-70, 65));
        setup(1647);
        assertEquals(1647, scene.game.left + scene.game.width);
        checkMapPlacement();
    }

    @Test
    public void manuallyMovedMinimap()
    {
        when(config.getConfiguration("runelite", "RESIZABLE_MINIMAP_STONES_WIDGET_preferredLocation", Point.class))
            .thenReturn(new Point(560, 28));
        setup(0);
        checkMapPlacement();
    }

    @Test
    public void minimapSnappedToADifferentCorner()
    {
        when(config.getConfiguration("runelite", "RESIZABLE_MINIMAP_STONES_WIDGET_preferredPosition", OverlayPosition.class))
            .thenReturn(OverlayPosition.TOP_LEFT);
        setup(0);
        checkMapPlacement();
    }

    @Test
    public void chatAndInventoryStayWithTheirOutlinesAndOtherOverlaysStayPut()
    {
        Root points = new Root(false);
        points.width = 105;
        points.height = 30;
        attach(RaidsOverlay.DATA, points);
        when(config.getConfiguration("runelite", "RESIZABLE_VIEWPORT_CHATBOX_PARENT_preferredLocation", Point.class))
            .thenReturn(new Point(505, 39));
        when(config.getConfiguration("runelite", "RESIZABLE_VIEWPORT_INVENTORY_PARENT_preferredLocation", Point.class))
            .thenReturn(new Point(650, 95));
        when(config.getConfiguration("runelite", "RAIDS_POINTS_INFOBOX_preferredLocation", Point.class))
            .thenReturn(new Point(755, 42));
        setup(0);
        paint();
        paint();
        Point movedChat = position(chat);
        Point movedInventory = position(inventory);
        Point movedPoints = position(points);
        assertNotEquals(new Point(0, 338), movedChat);
        assertNotEquals(new Point(516, 167), movedInventory);
        assertNotEquals(new Point(), movedPoints);

        clearInvocations(chat.widget, inventory.widget);
        for (int i = 0; i < 2; i++)
        {
            assertEquals(new Point(516, 4), paint());
            assertEquals(movedChat, position(chat));
            assertEquals(movedInventory, position(inventory));
            assertEquals(movedPoints, position(points));
            checkOutline("RESIZABLE_VIEWPORT_CHATBOX_PARENT", chat);
            checkOutline("RESIZABLE_VIEWPORT_INVENTORY_PARENT", inventory);
        }
        for (Root panel : new Root[]{chat, inventory})
        {
            verify(panel.widget, never()).revalidate();
            verify(panel.widget, never()).setForcedPosition(-1, -1);
        }
        verify(points.widget, never()).setForcedPosition(-1, -1);
        verify(map.widget, never()).setForcedPosition(anyInt(), anyInt());
        verifyNoInteractions(config);
    }

    @Test
    public void defaultPanelsNeedNoCorrectionOrExtraDragTarget()
    {
        setup(1647);
        assertEquals(new Point(516, 4), paint());
        for (Root panel : new Root[]{map, chat, inventory})
        {
            verify(panel.widget, never()).setForcedPosition(anyInt(), anyInt());
            verify(panel.widget, never()).revalidate();
        }
        checkOutline("RESIZABLE_MINIMAP_STONES_WIDGET", map);
        checkOutline("RESIZABLE_VIEWPORT_CHATBOX_PARENT", chat);
        checkOutline("RESIZABLE_VIEWPORT_INVENTORY_PARENT", inventory);
        verifyNoInteractions(config);
    }

    @Test
    public void runeLiteResetReturnsMovedPanelsToTheCurrentFrame()
    {
        String name = "RESIZABLE_MINIMAP_STONES_WIDGET";
        when(config.getConfiguration("runelite", name + "_preferredLocation", Point.class))
            .thenReturn(new Point(560, 28));
        setup(0);
        paint();
        assertNotEquals(new Point(516, 4), paint());
        overlays.resetOverlay(overlay(name));
        assertEquals(new Point(516, 4), paint());
        checkOutline(name, map);
        assertEquals(new Point(516, 4), paint());
        verify(map.widget, times(1)).setForcedPosition(-1, -1);
    }

    @Test
    public void movedParentsSurviveCanvasResizeAndResetTogether()
    {
        String[] names = {"RESIZABLE_MINIMAP_STONES_WIDGET", "RESIZABLE_VIEWPORT_CHATBOX_PARENT",
            "RESIZABLE_VIEWPORT_INVENTORY_PARENT"};
        Root[] panels = {map, chat, inventory};
        Point[] requested = {new Point(590, 50), new Point(545, 225), new Point(760, 155)};
        for (int i = 0; i < names.length; i++)
        {
            when(config.getConfiguration("runelite", names[i] + "_preferredLocation", Point.class))
                .thenReturn(requested[i]);
        }
        setup(0);
        paint();
        paint();
        when(scene.client.getCanvasWidth()).thenReturn(1477);
        when(scene.client.getRealDimensions()).thenReturn(new Dimension(1477, 1008));
        paint();
        paint();
        for (int i = 0; i < names.length; i++)
        {
            checkOutline(names[i], panels[i]);
            assertEquals(requested[i], panels[i].widget.getBounds().getLocation());
            clearInvocations(panels[i].widget);
        }
        layout.invalidate();
        assertNotNull(layout.update());
        for (int i = 0; i < names.length; i++)
        {
            checkOutline(names[i], panels[i]);
            verify(panels[i].widget, never()).setForcedPosition(anyInt(), anyInt());
            verify(panels[i].widget, never()).revalidate();
        }
        verifyNoInteractions(config);
        for (String name : names) overlays.resetOverlay(overlay(name));
        paint();
        paint();
        assertEquals(new Point(516, 4), position(map));
        assertEquals(new Point(0, 338), position(chat));
        assertEquals(new Point(516, 167), position(inventory));
        for (int i = 0; i < names.length; i++) checkOutline(names[i], panels[i]);
    }

    @Test
    public void manualPlacementDoesNotDisableSizeOrChildLayoutChecks()
    {
        Root compass = new Root(false);
        when(scene.client.getWidget(ToplevelOsrsStretch.COMPASSCLICK)).thenReturn(compass.widget);
        setup(0);
        map.left = 140;
        compass.left = 999;
        assertNotNull(layout.update());
        assertEquals(140, map.left);
        assertEquals(30, compass.left);
        map.width = 1;
        assertNotNull(layout.update());
        assertEquals(249, map.width);
        map.x = 10;
        assertNotNull(layout.update());
        assertEquals(516, map.x);
    }

    @Test
    public void minimizedChatMovesTheSnapPointOnlyOnce()
    {
        checkMinimizedChat(OverlayPosition.BOTTOM_LEFT);
    }

    @Test
    public void minimizedChatMovesTheRightSnapPointOnlyOnce()
    {
        checkMinimizedChat(OverlayPosition.ABOVE_CHATBOX_RIGHT);
    }

    private void checkMinimizedChat(OverlayPosition position)
    {
        Root area = new Root(false);
        Root buttons = new Root(false);
        Widget prompt = mock(Widget.class);
        when(prompt.isSelfHidden()).thenReturn(true);
        when(scene.client.getWidget(Chatbox.MES_LAYER)).thenReturn(prompt);
        when(scene.client.getWidget(Chatbox.CHATAREA)).thenReturn(area.widget);
        when(scene.client.getWidget(Chatbox.CONTROLS)).thenReturn(buttons.widget);
        when(area.widget.getBounds()).thenAnswer(i -> new Rectangle(
            scene.game.left + chat.left, scene.game.top + chat.top + area.top, area.width, area.height));
        setup(0);
        Overlay marker = new Overlay()
        {
            @Override
            public Dimension render(Graphics2D graphics)
            {
                return new Dimension(20, 20);
            }
        };
        marker.setPosition(position);
        marker.setLayer(OverlayLayer.UNDER_WIDGETS);
        overlays.add(marker);
        paint();
        paint();
        int normal = marker.getBounds().y;
        assertTrue(normal > 0 && normal < chat.top);
        when(scene.client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(FixedPanels.COLLAPSED_CHAT);
        when(area.widget.isSelfHidden()).thenReturn(true);
        paint();
        paint();
        assertEquals(normal + FixedPanels.MESSAGE_HEIGHT, marker.getBounds().y);
        assertEquals(480, chat.top + buttons.top);
        checkOutline("RESIZABLE_VIEWPORT_CHATBOX_PARENT", chat);
        when(scene.client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(0);
        when(area.widget.isSelfHidden()).thenReturn(false);
        paint();
        paint();
        assertEquals(normal, marker.getBounds().y);
    }
}

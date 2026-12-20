package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetInfo;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Exercise real Perspective.localToMinimap with a simulated top-level scene and native widget. */
@SuppressWarnings("deprecation")
public class RouteMinimapTest {
    private final Client client = mock(Client.class);
    private final Player player = mock(Player.class);
    private final WorldView view = mock(WorldView.class);
    private final Widget widget = mock(Widget.class);
    private final RouteFeature feature = new RouteFeature(client, null, null, null, null, null, null);
    private final RouteMinimap overlay = new RouteMinimap(feature);
    private boolean enabled = true;

    @Before
    public void scene() {
        feature.config.bind(new OuterFrameConfig() {
            @Override public boolean routeMinimap() { return enabled; }
            @Override public Color routeColor() { return Color.GREEN; }
            @Override public Color routeJumpColor() { return Color.CYAN; }
        });
        when(view.getId()).thenReturn(WorldView.TOPLEVEL);
        when(view.getBaseX()).thenReturn(3150);
        when(view.getBaseY()).thenReturn(3150);
        when(view.getSizeX()).thenReturn(104);
        when(view.getSizeY()).thenReturn(104);
        when(client.getTopLevelWorldView()).thenReturn(view);
        when(client.getLocalPlayer()).thenReturn(player);
        when(client.getCameraFocusEntity()).thenReturn(player);
        LocalPoint focus = LocalPoint.fromScene(50, 50, view);
        when(player.getCameraFocus()).thenReturn(focus);
        when(client.getMinimapZoom()).thenReturn(4d);
        when(client.isResized()).thenReturn(true);
        when(client.getWidget(WidgetInfo.RESIZABLE_MINIMAP_STONES_DRAW_AREA)).thenReturn(widget);
        when(widget.getCanvasLocation()).thenReturn(new Point(10, 10));
        when(widget.getWidth()).thenReturn(160);
        when(widget.getHeight()).thenReturn(160);
        feature.start = tile(0);
    }

    private static int tile(int east) {
        return Tiles.pack(3200 + east, 3200, 0);
    }

    private static Route.Step step(Route.Step.Kind kind, int... points) {
        return new Route.Step(kind, points, null, null, 1, new int[0], List.of(), null, Route.Said.NONE);
    }

    private void route(Route.Step... steps) {
        int end = steps[steps.length - 1].last();
        feature.show(new Route(Route.Outcome.FOUND, List.of(steps), 1, end, end, false, false, 2));
    }

    private BufferedImage render() {
        var image = new BufferedImage(180, 180, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            g.setColor(Color.PINK);
            assertNull(overlay.render(g));
            assertEquals(Color.PINK, g.getColor());
            return image;
        } finally {
            g.dispose();
        }
    }

    @Test
    public void drawsWalkAndJumpEndpointsWithoutConnectingTeleport() {
        route(step(Route.Step.Kind.WALK, tile(2), tile(3)), step(Route.Step.Kind.TELEPORT, tile(3), tile(10)));
        var image = render();
        var walk = new Color(image.getRGB(98, 90), true);
        assertEquals(Color.GREEN, feature.walk());
        assertEquals(Color.CYAN, feature.jump());
        assertEquals(150, walk.getAlpha());
        assertEquals(feature.walk().getRed(), walk.getRed(), 1);
        assertEquals(feature.walk().getGreen(), walk.getGreen(), 1);
        assertEquals(feature.walk().getBlue(), walk.getBlue(), 1);
        assertEquals(feature.jump().getRGB(), image.getRGB(102, 90));
        assertEquals(0, image.getRGB(114, 90));
        assertEquals(feature.jump().getRGB(), image.getRGB(130, 90));
    }

    @Test
    public void nativeZoomAndRotationControlRangeAndProjection() {
        route(step(Route.Step.Kind.WALK, tile(30)));
        assertEquals(0, render().getRGB(150, 90));
        when(client.getMinimapZoom()).thenReturn(2d);
        assertNotEquals(0, render().getRGB(150, 90));
        when(client.getCameraYawTarget()).thenReturn(4096);
        var image = render();
        assertEquals(0, image.getRGB(150, 90));
        assertNotEquals(0, image.getRGB(90, 150));
    }

    @Test
    public void respectsPreferenceWidgetPlaneAndInstance() {
        route(step(Route.Step.Kind.WALK, tile(2), Tiles.pack(3204, 3200, 1)));
        assertNotEquals(0, render().getRGB(98, 90));
        assertEquals(0, render().getRGB(106, 90));
        enabled = false;
        assertEquals(0, render().getRGB(98, 90));
        enabled = true;
        when(widget.isHidden()).thenReturn(true);
        assertEquals(0, render().getRGB(98, 90));
        when(widget.isHidden()).thenReturn(false);
        when(view.isInstance()).thenReturn(true);
        assertEquals(0, render().getRGB(98, 90));
    }
}

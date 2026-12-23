package com.outerframe;

import com.outerframe.LayoutTest.Root;
import com.outerframe.LayoutTest.Scene;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicReference;
import net.runelite.api.gameval.InterfaceID.HpbarHud;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayRenderer;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Model the Classic 303:0 -> 303:4 -> 303:5 hierarchy and parent-minus sizing. */
public class BossBarLayoutTest
{
    private final Scene scene = new Scene();
    private final Root holder = new Root(false);
    private final Widget root = mock(Widget.class);
    private final Widget bar = mock(Widget.class);
    private int height = 334;

    @Before public void setUp()
    {
        when(scene.client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(1);
        when(scene.client.getWidget(HpbarHud.UNIVERSE)).thenReturn(root);
        when(scene.client.getWidget(HpbarHud.HPDODGER)).thenReturn(holder.widget);
        when(scene.client.getWidget(HpbarHud.HP)).thenReturn(bar);
        when(root.getWidth()).thenReturn(512);
        when(root.getHeight()).thenAnswer(i -> height);
        when(holder.widget.getParentId()).thenReturn(HpbarHud.UNIVERSE);
        when(bar.getParentId()).thenReturn(HpbarHud.HPDODGER);
        doAnswer(i -> {
            holder.width = root.getWidth() - holder.w;
            holder.height = root.getHeight() - holder.h;
            return null;
        }).when(holder.widget).revalidate();
        refreshNative(0, 0);
    }

    private void refreshNative(int top, int bottom)
    {
        holder.w = 250;
        holder.y = top;
        holder.h = 165 + top + bottom;
        holder.widget.revalidate();
    }

    @Test public void freesOnlyTheReservedSpaceAndLeavesDragAndVisibilityToRuneLite()
    {
        assertEquals(262, holder.width);
        assertEquals(169, holder.height);
        assertNotNull(scene.layout.update());
        assertEquals(512, holder.width);
        assertEquals(334, holder.height);
        assertNotNull(scene.layout.update());
        verify(holder.widget, times(1)).revalidateScroll();
        verify(holder.widget, never()).setOriginalX(anyInt());
        verify(holder.widget, never()).setOriginalY(anyInt());
        verify(holder.widget, never()).setHidden(anyBoolean());
        verify(holder.widget, never()).setClickMask(anyInt());
        verify(holder.widget, never()).setNoClickThrough(anyBoolean());
        verify(bar, never()).setOriginalWidth(anyInt());
        verify(bar, never()).setOriginalHeight(anyInt());
        verify(bar, never()).setOriginalX(anyInt());
        verify(bar, never()).setOriginalY(anyInt());
        verify(bar, never()).setRelativeX(anyInt());
        verify(bar, never()).setRelativeY(anyInt());
        verify(bar, never()).setHidden(anyBoolean());
        verify(scene.client, never()).setVarbit(anyInt(), anyInt());
        scene.layout.release();
        assertEquals(250, holder.w);
        assertEquals(165, holder.h);
        assertEquals(1, holder.wm);
        assertEquals(1, holder.hm);
    }

    @Test public void runeLiteCanPlaceTheBarAgainstChatAndMinimap()
    {
        when(scene.client.isClientThread()).thenReturn(true);
        when(scene.client.getRealDimensions()).thenReturn(new Dimension(1647, 1008));
        when(scene.client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(0, 0));
        when(bar.getParent()).thenReturn(holder.widget);
        when(bar.getWidth()).thenReturn(200);
        when(bar.getHeight()).thenReturn(42);
        when(bar.getBounds()).thenReturn(new Rectangle(445, 256, 200, 42));
        when(holder.widget.getBounds()).thenAnswer(i -> new Rectangle(445, 256, holder.width, holder.height));
        var injector = MarginDragTest.overlayInjector(scene.client, mock(ConfigManager.class), new EventBus());
        var manager = injector.getInstance(OverlayManager.class);
        var renderer = injector.getInstance(OverlayRenderer.class);
        manager.init();
        AtomicReference<Overlay> found = new AtomicReference<>();
        assertTrue(manager.anyMatch(o -> "HEALTH_OVERLAY_BAR".equals(o.getName()) && found.compareAndSet(null, o)));
        Overlay overlay = found.get();
        assertEquals(new Rectangle(445, 256, 262, 169), overlay.getParentBounds());
        scene.layout.update();
        assertEquals(new Rectangle(445, 256, 512, 334), overlay.getParentBounds());

        // Ask the real renderer to clamp a saved location past the lower right of the scene.
        overlay.setPreferredLocation(new Point(1200, 750));
        var g = new BufferedImage(1647, 1008, BufferedImage.TYPE_INT_RGB).createGraphics();
        try
        {
            renderer.renderOverlayLayer(g, OverlayLayer.UNDER_WIDGETS);
            renderer.renderOverlayLayer(g, OverlayLayer.UNDER_WIDGETS);
            verify(bar, atLeastOnce()).setForcedPosition(512 - 200, 334 - 42);
        }
        finally
        {
            g.dispose();
        }
        scene.layout.release();
        assertEquals(new Rectangle(445, 256, 262, 169), overlay.getParentBounds());
    }

    @Test public void nativeRelayoutKeepsOtherInsetsAndRestoresLatestValues()
    {
        scene.layout.update();
        height = 476;
        refreshNative(23, 35);
        scene.layout.update();
        assertEquals(23, holder.y);
        assertEquals(512, holder.width);
        assertEquals(476 - 23 - 35, holder.height);
        scene.layout.update();
        assertEquals(58, holder.h);
        when(scene.client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(0);
        scene.layout.update();
        assertEquals(250, holder.w);
        assertEquals(165 + 23 + 35, holder.h);
    }

    @Test public void ignoresOtherBarsHiddenBarsAndUnrecognizedGeometry()
    {
        when(scene.client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(0);
        scene.layout.update();
        when(scene.client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(1);
        when(bar.isHidden()).thenReturn(true);
        scene.layout.update();
        when(bar.isHidden()).thenReturn(false);
        when(root.getWidth()).thenReturn(765);
        scene.layout.update();
        when(root.getWidth()).thenReturn(512);
        height = 503;
        scene.layout.update();
        height = 334;
        holder.wm = 0;
        scene.layout.update();
        holder.wm = 1;
        holder.w = 249;
        scene.layout.update();
        holder.w = 250;
        holder.h = 164;
        scene.layout.update();
        holder.h = 165;
        when(holder.widget.getNoClickThrough()).thenReturn(true);
        scene.layout.update();
        when(holder.widget.getNoClickThrough()).thenReturn(false);
        when(holder.widget.getClickMask()).thenReturn(1);
        scene.layout.update();
        when(holder.widget.getClickMask()).thenReturn(0);
        when(bar.getParentId()).thenReturn(HpbarHud.HPDODGERSIDE);
        scene.layout.update();
        verify(holder.widget, never()).setOriginalWidth(anyInt());
        verify(holder.widget, never()).setOriginalHeight(anyInt());
    }

    @Test public void closingOrReplacingTheInterfaceDoesNotWriteToAnotherWidget()
    {
        scene.layout.update();
        Widget replacement = mock(Widget.class);
        when(scene.client.getWidget(HpbarHud.HPDODGER)).thenReturn(replacement);
        scene.layout.release();
        verifyNoInteractions(replacement);
        verify(holder.widget, times(1)).setOriginalWidth(anyInt());
    }

    @Test public void anotherLayoutCanTakeOwnership()
    {
        scene.layout.update();
        holder.w = 50;
        holder.h = 65;
        scene.layout.release();
        assertEquals(50, holder.w);
        assertEquals(65, holder.h);
    }
}

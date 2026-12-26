package com.outerframe;

import com.outerframe.LayoutTest.Root;
import com.outerframe.LayoutTest.Scene;
import com.outerframe.OuterFrameConfig.FrameStyle;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InterfaceID.Orbs;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.InterfaceID.ToplevelPreEoc;
import net.runelite.api.gameval.InterfaceID.Worldmap;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Model the map's native parents. OSRS runs the map and HUD scripts in game. */
public class NativeWorldMapTest
{
    @Test public void classicKeepsTheGlobeAndMapInsideTheGame()
    {
        for (FrameStyle style : FrameStyle.values()) if (style != FrameStyle.OFF) checkParents(style, false);
    }

    @Test public void modernKeepsTheGlobeAndMapInsideTheGame()
    {
        for (FrameStyle style : FrameStyle.values()) if (style != FrameStyle.OFF) checkParents(style, true);
    }

    private static void checkParents(FrameStyle style, boolean modern)
    {
        Scene s = new Scene();
        int top = modern ? InterfaceID.TOPLEVEL_PRE_EOC : InterfaceID.TOPLEVEL_OSRS_STRETCH;
        int control = modern ? ToplevelPreEoc.CONTROL : ToplevelOsrsStretch.CONTROL;
        if (modern)
        {
            when(s.client.getTopLevelInterfaceId()).thenReturn(top);
            when(s.client.getWidget(ToplevelPreEoc.GAMEFRAME)).thenReturn(s.game.widget);
            when(s.client.getWidget(control)).thenReturn(s.control.widget);
            when(s.client.getWidget(ToplevelPreEoc.VIEWPORT)).thenReturn(s.vp);
            when(s.vp.getParentId()).thenReturn(ToplevelPreEoc.GAMEFRAME);
            when(s.control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1131});
        }
        Root tracker = new Root(false), hud = new Root(false), globe = new Root(false);
        when(s.client.getWidget(modern ? ToplevelPreEoc.VIEWPORT_TRACKER_FRONT
            : ToplevelOsrsStretch.VIEWPORT_TRACKER_FRONT)).thenReturn(tracker.widget);
        when(s.client.getWidget(modern ? ToplevelPreEoc.HUD_CONTAINER_FRONT
            : ToplevelOsrsStretch.HUD_CONTAINER_FRONT)).thenReturn(hud.widget);
        when(s.client.getWidget(Orbs.ORB_WORLDMAP)).thenReturn(globe.widget);
        ClassicLayout layout = new ClassicLayout(s.client, new OuterFrameConfig()
        {
            @Override public FrameStyle frameStyle() { return style; }
            @Override public int dx() { return 40; }
            @Override public int dy() { return -20; }
            @Override public boolean rightPanel() { return true; }
        });

        for (int width : new int[]{1647, 930})
        {
            when(s.client.getCanvasWidth()).thenReturn(width);
            Frame f = layout.update();
            assertNotNull(f);
            bounds(s.game, f.x, f.y, f.width, f.height);
            bounds(s.control, f.x, f.y, f.width, f.height);
            // In revision 243 FLOATER fills HUD_CONTAINER_FRONT. Native leaves
            // its dimensions to script 904. The other styles fit it to the scene.
            if (style == FrameStyle.NATIVE)
            {
                verifyNoInteractions(hud.widget, tracker.widget);
            }
            else if (!modern && style == FrameStyle.FIXED_STYLE)
            {
                bounds(tracker, 4, 4, 512, 334);
                bounds(hud, 0, 0, 512, 334);
                bounds(globe, 196, 115, 30, 30);
            }
            else
            {
                bounds(tracker, 0, 0, f.width, f.height);
                bounds(hud, 0, 0, f.sceneWidth, f.sceneHeight(false));
            }
        }
        verify(s.client, times(2)).runScript(904, control, modern ? 1131 : 1130);
        // A separate display interface owns its full canvas. Reframe must
        // release its previous frame and fit it again when the HUD returns.
        when(s.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_DISPLAY);
        assertNull(layout.update());
        assertEquals(1, s.game.wm);
        assertEquals(1, globe.wm);
        when(s.client.getTopLevelInterfaceId()).thenReturn(top);
        assertNotNull(layout.update());
        verify(s.client, never()).getWidget(Orbs.WORLDMAP);
        verify(s.client, never()).getWidget(Worldmap.UNIVERSE);
        verify(s.client, never()).getWidget(Worldmap.MAP_DISPLAY);
    }

    private static void bounds(Root root, int x, int y, int w, int h)
    {
        assertEquals(x, root.left);
        assertEquals(y, root.top);
        assertEquals(w, root.width);
        assertEquals(h, root.height);
        verify(root.widget, atLeastOnce()).revalidateScroll();
    }
}

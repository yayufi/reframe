package com.outerframe;

import com.outerframe.LayoutTest.Root;
import com.outerframe.LayoutTest.Scene;
import com.outerframe.OuterFrameConfig.Background;
import com.outerframe.OuterFrameConfig.FrameStyle;
import com.outerframe.Frame.Mode;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.InterfaceID.ToplevelPreEoc;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ClearViewTest
{
    private final Scene classic = new Scene();
    private final Client client = classic.client;
    private FrameStyle style = FrameStyle.CLEAR_VIEW;
    private Dimension size = new Dimension(1355, 891);
    private final ClassicLayout layout = new ClassicLayout(client, new OuterFrameConfig()
    {
        @Override public FrameStyle frameStyle() { return style; }
        @Override public Preset preset() { return Preset.CUSTOM; }
        @Override public Dimension customSize() { return size; }
    });

    private Root root(int id)
    {
        Root r = new Root(false);
        when(client.getWidget(id)).thenReturn(r.widget);
        return r;
    }

    private Root modern()
    {
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        root(ToplevelPreEoc.GAMEFRAME);
        Root ctl = root(ToplevelPreEoc.CONTROL);
        when(ctl.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1131});
        Root vp = root(ToplevelPreEoc.VIEWPORT);
        when(vp.widget.getParentId()).thenReturn(ToplevelPreEoc.GAMEFRAME);
        return vp;
    }

    private Frame choose(FrameStyle next)
    {
        style = next;
        layout.invalidate();
        return layout.update();
    }

    private static void size(Root r, int w, int h)
    {
        assertEquals(0, r.left);
        assertEquals(0, r.top);
        assertEquals(w, r.width);
        assertEquals(h, r.height);
    }

    private static void released(Root r)
    {
        assertEquals(1, r.wm);
        assertEquals(1, r.hm);
    }

    @Test public void classicMovesOnlyTheViewAndLeavesTheControlsAlone()
    {
        Root back = root(ToplevelOsrsStretch.VIEWPORT_TRACKER_BACK);
        Root layer = root(ToplevelOsrsStretch.HUD_CONTAINER_BACK);
        Root map = root(ToplevelOsrsStretch.MAP_CONTAINER);
        Root inv = root(ToplevelOsrsStretch.SIDE_MENU);
        Root chat = root(ToplevelOsrsStretch.CHAT_CONTAINER);
        Root bank = root(ToplevelOsrsStretch.MAINMODAL);
        Frame f = layout.update();
        assertEquals(Mode.NATIVE_CLASSIC, f.mode);
        assertEquals(1355, f.width);
        assertEquals(891, f.height);
        size(classic.world, 1195, 779);
        size(back, 1355, 891);
        // The game's own windows stay clear of the inventory and chat, which hang over the view.
        size(layer, 1103, 723);
        assertSame(f, layout.update());
        verify(classic.vp, times(1)).revalidate();
        layout.release();
        released(classic.world);
        released(back);
        released(layer);
        verifyNoInteractions(map.widget, inv.widget, chat.widget, bank.widget);
    }

    @Test public void modernEndsAtTheInventoryAndLeavesTheControlsAlone()
    {
        Root vp = modern();
        Root front = root(ToplevelPreEoc.VIEWPORT_TRACKER_FRONT);
        Root layer = root(ToplevelPreEoc.HUD_CONTAINER_FRONT);
        Root side = root(ToplevelPreEoc.SIDE_CONTAINER);
        Root tabs = root(ToplevelPreEoc.SIDE_MOVABLE_LAYER);
        Root chat = root(ToplevelPreEoc.CHAT_CONTAINER);
        Root bank = root(ToplevelPreEoc.MAINMODAL);
        Frame f = layout.update();
        assertEquals(Mode.MODERN, f.mode);
        size(vp, 1195, 779);
        size(layer, 1148, 723);
        size(front, 1355, 891);
        layer.height = 169;
        assertSame(f, layout.repairAfterTick());
        size(layer, 1148, 723);
        layout.release();
        released(vp);
        released(layer);
        released(front);
        verifyNoInteractions(side.widget, tabs.widget, chat.widget, bank.widget);
        verify(client, never()).setVarcIntValue(anyInt(), anyInt());
        verify(client, never()).setStretchedEnabled(anyBoolean());
    }

    @Test public void fullViewClearsTheControlsAndSwitchesToClearViewLive()
    {
        for (boolean modern : new boolean[]{false, true})
        for (boolean fill : new boolean[]{false, true})
        {
            size = fill ? new Dimension(4000, 4000) : new Dimension(1355, 891);
            Root vp = modern ? modern() : classic.world;
            Root layer = root(modern ? ToplevelPreEoc.HUD_CONTAINER_FRONT : ToplevelOsrsStretch.HUD_CONTAINER_FRONT);
            Root inv = root(modern ? ToplevelPreEoc.SIDE_CONTAINER : ToplevelOsrsStretch.SIDE_MENU);
            Root chat = root(modern ? ToplevelPreEoc.CHAT_CONTAINER : ToplevelOsrsStretch.CHAT_CONTAINER);
            Frame before = choose(FrameStyle.CLEAR_VIEW);
            size(vp, before.width - 160, before.height - 112);
            Frame f = choose(FrameStyle.FULL_VIEW);
            // Both layouts get the same view. The game's own windows stay inside it and above chat.
            size(vp, f.width - 254, f.height - 184);
            size(layer, f.width - 254, f.height - 184);
            // Only the view changes. The whole game keeps its size and place.
            assertEquals(before.width, f.width);
            assertEquals(before.height, f.height);
            assertEquals(before.x, f.x);
            assertEquals(before.y, f.y);
            assertSame(f, layout.update());
            assertSame(f, layout.repairAfterTick());
            choose(FrameStyle.CLEAR_VIEW);
            size(vp, before.width - 160, before.height - 112);
            verifyNoInteractions(inv.widget, chat.widget);
            choose(FrameStyle.NATIVE);
            released(vp);
        }
    }

    @Test public void fullViewKeepsRoomForTheBankAtTheSmallestSize()
    {
        for (boolean modern : new boolean[]{false, true})
        {
            size = new Dimension(765, 503);
            Root vp = modern ? modern() : classic.world;
            Root layer = root(modern ? ToplevelPreEoc.HUD_CONTAINER_FRONT : ToplevelOsrsStretch.HUD_CONTAINER_FRONT);
            choose(FrameStyle.FULL_VIEW);
            size(vp, 511, 319);
            size(layer, 512, 334);
        }
    }

    @Test public void fullViewKeepsSplitPrivateChatOffItsEdge()
    {
        for (boolean modern : new boolean[]{false, true})
        for (Dimension whole : new Dimension[]{new Dimension(765, 503), new Dimension(956, 629), new Dimension(4000, 4000)})
        {
            size = whole;
            if (modern) modern();
            Root pm = root(modern ? ToplevelPreEoc.PM_CONTAINER : ToplevelOsrsStretch.PM_CONTAINER);
            Frame f = choose(FrameStyle.FULL_VIEW);
            assertEquals(0, pm.left);
            assertTrue(pm.width <= 519 && pm.width <= f.sceneWidth);
            // The game measures a line's bottom edge up from the bottom of its parent: 169 above open chat.
            int bottom = pm.top + pm.height;
            assertEquals(f.sceneHeight - 4, bottom - 169);
            // It's 27 above minimized chat. Up to six rows of 13 pixels fit in the margin, below the shadow.
            assertTrue(bottom - 27 - 6 * 13 > f.sceneHeight + 13);
            // Switching styles or turning Reframe off puts the box back where the game has it.
            for (FrameStyle next : new FrameStyle[]{FrameStyle.CLEAR_VIEW, FrameStyle.NATIVE})
            {
                choose(FrameStyle.FULL_VIEW);
                assertEquals(0, pm.hm);
                choose(next);
                released(pm);
            }
            choose(FrameStyle.FULL_VIEW);
            layout.release();
            released(pm);
        }
    }

    @Test public void switchingStylesAndLayoutsAlwaysHandsTheViewBack()
    {
        layout.update();
        choose(FrameStyle.NATIVE);
        released(classic.world);
        choose(FrameStyle.FIXED_STYLE);
        assertEquals(512, classic.world.width);
        choose(FrameStyle.CLEAR_VIEW);
        size(classic.world, 1195, 779);
        Root vp = modern();
        layout.update();
        released(classic.world);
        size(vp, 1195, 779);
        // Fixed-style keeps acting as Native in Modern.
        choose(FrameStyle.FIXED_STYLE);
        released(vp);
        choose(FrameStyle.CLEAR_VIEW);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        layout.update();
        released(vp);
        size(classic.world, 1195, 779);
    }

    @Test public void aLostOrReplacedViewportReleasesTheOldOne()
    {
        Root vp = modern();
        assertNotNull(layout.update());
        when(client.getWidget(ToplevelPreEoc.VIEWPORT)).thenReturn(null);
        assertNull(layout.update());
        released(vp);
        Root replacement = root(ToplevelPreEoc.VIEWPORT);
        when(replacement.widget.getParentId()).thenReturn(ToplevelOsrsStretch.GAMEFRAME);
        assertNull(layout.update());
        verify(replacement.widget, never()).revalidate();
    }

    @Test public void trimSurroundsTheViewAndTheControlsStayClickable()
    {
        int[] trim = {0xff211b16, 0xff5b5040, 0xff141210};
        for (boolean modern : new boolean[]{false, true})
        {
            if (modern) modern();
            Frame f = layout.update();
            BufferedImage image = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setColor(Color.MAGENTA);
            g.fillRect(0, 0, f.canvasWidth, f.canvasHeight);
            MarginOverlay overlay = new MarginOverlay(() -> f, () -> client, () -> false);
            overlay.setBackground(Background.WALNUT);
            overlay.render(g);
            g.dispose();
            int right = f.x + f.sceneWidth, bottom = f.y + f.sceneHeight;
            assertEquals(Color.MAGENTA.getRGB(), image.getRGB(f.x, f.y));
            assertEquals(Color.MAGENTA.getRGB(), image.getRGB(right - 1, bottom - 1));
            for (int i = 0; i < trim.length; i++)
            {
                assertEquals(trim[i], image.getRGB(right + i, f.y + 80));
                assertEquals(trim[i], image.getRGB(f.x + 80, bottom + i));
                assertEquals(trim[i], image.getRGB(f.x - 1 - i, f.y + 80));
            }
            assertEquals(Background.WALNUT.color.getRGB(), image.getRGB(f.x + f.width - 1, f.y + f.height - 1));
            MarginInput guard = new MarginInput(() -> f, () -> false);
            for (int[] p : new int[][]{{20, f.height - 40}, {f.width - 80, 70}, {f.width - 1, f.height - 1}, {0, 0}})
            {
                MouseEvent click = new MouseEvent(new Canvas(), MouseEvent.MOUSE_PRESSED, 0, 0,
                    f.x + p[0], f.y + p[1], 1, false, MouseEvent.BUTTON1);
                assertFalse(guard.mousePressed(click).isConsumed());
            }
        }
    }
}

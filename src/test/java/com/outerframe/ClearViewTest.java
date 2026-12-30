package com.outerframe;

import com.outerframe.LayoutTest.Root;
import com.outerframe.LayoutTest.Scene;
import com.outerframe.OuterFrameConfig.Background;
import com.outerframe.OuterFrameConfig.FrameStyle;
import com.outerframe.PinnedMapHost.Mode;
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
    private final ClassicLayout layout = new ClassicLayout(client, new OuterFrameConfig()
    {
        @Override public FrameStyle frameStyle() { return style; }
        @Override public Dimension gameSize() { return new Dimension(1148, 755); }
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
        size(classic.world, 1148, 755);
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
        size(vp, 1148, 755);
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

    @Test public void switchingStylesAndLayoutsAlwaysHandsTheViewBack()
    {
        layout.update();
        choose(FrameStyle.NATIVE);
        released(classic.world);
        choose(FrameStyle.FIXED_STYLE);
        assertEquals(512, classic.world.width);
        choose(FrameStyle.CLEAR_VIEW);
        size(classic.world, 1148, 755);
        Root vp = modern();
        layout.update();
        released(classic.world);
        size(vp, 1148, 755);
        // Fixed-style keeps acting as Native in Modern.
        choose(FrameStyle.FIXED_STYLE);
        released(vp);
        choose(FrameStyle.CLEAR_VIEW);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        layout.update();
        released(vp);
        size(classic.world, 1148, 755);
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

    @Test public void stoneFillsOnlyTheSpaceBesideTheViewInClearView()
    {
        for (boolean modern : new boolean[]{false, true})
        {
            if (modern) modern();
            for (FrameStyle style : FrameStyle.values())
            {
                choose(style);
                Frame f = layout.update();
                for (Background color : Background.values())
                {
                    BufferedImage plain = paint(f, color, false), stone = paint(f, color, true);
                    int right = f.x + f.sceneWidth, bottom = f.y + f.sceneHeight;
                    int changed = 0;
                    for (int y = 0; y < f.canvasHeight; y++)
                    {
                        for (int x = 0; x < f.canvasWidth; x++)
                        {
                            boolean same = plain.getRGB(x, y) == stone.getRGB(x, y);
                            if (style != FrameStyle.CLEAR_VIEW || x >= f.x && x < right && y >= f.y && y < bottom)
                            {
                                assertTrue(same);
                            }
                            boolean beside = !f.outside(x, y) && (x >= right + 3 || y >= bottom + 3);
                            if (style == FrameStyle.CLEAR_VIEW && beside)
                            {
                                assertEquals(PanelSkin.STONE.getImage().getRGB(x & 63, y & 63), stone.getRGB(x, y));
                                changed++;
                            }
                        }
                    }
                    assertEquals(style == FrameStyle.CLEAR_VIEW, changed > 0);
                    // The trim still runs around the 3D view, and now around the whole frame too.
                    assertEquals(0xff211b16, stone.getRGB(right, f.y + 80));
                    assertEquals(0xff211b16, stone.getRGB(f.x + 80, bottom));
                    assertEquals(0xff211b16, stone.getRGB(f.x + f.width, f.y + 80));
                    assertEquals(0xff211b16, stone.getRGB(f.x + 80, f.y + f.height));
                }
            }
        }
    }

    private BufferedImage paint(Frame f, Background color, boolean backdrop)
    {
        BufferedImage image = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.MAGENTA);
        g.fillRect(0, 0, f.canvasWidth, f.canvasHeight);
        MarginOverlay overlay = new MarginOverlay(() -> f, () -> client, () -> false);
        overlay.setBackground(color);
        overlay.setBackdrop(backdrop);
        overlay.render(g);
        g.dispose();
        return image;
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

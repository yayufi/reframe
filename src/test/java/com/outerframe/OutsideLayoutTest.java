package com.outerframe;

import java.awt.Dimension;

import com.outerframe.LayoutTest.Root;
import com.outerframe.LayoutTest.Scene;
import com.outerframe.PinnedMapHost.Mode;
import java.awt.Canvas;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.api.ScriptID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InterfaceID.Bankmain;
import net.runelite.api.gameval.InterfaceID.Chatbox;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.InterfaceID.ToplevelPreEoc;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class OutsideLayoutTest
{
    private final Scene classic = new Scene();
    private final Client client = classic.client;
    private boolean outside = true;
    private final ClassicLayout layout = new ClassicLayout(client, new OuterFrameConfig() {
        @Override public FrameStyle frameStyle() { return outside ? FrameStyle.CLEAR_VIEW : FrameStyle.FIXED_STYLE; }
        @Override public Preset preset() { return Preset.MEDIUM; }
        @Override public Dimension gameSize() { return FrameFitTest.size(ScalePlan.request(this)); }
        @Override public boolean keepClassicRatio() { return true; }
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

    private static void size(Root r, int w, int h)
    {
        assertEquals(0, r.left);
        assertEquals(0, r.top);
        assertEquals(w, r.width);
        assertEquals(h, r.height);
    }

    @Test public void classicUntouchedSideWidgetsAndFullTrackerForNativeBossInsets()
    {
        Root back = root(ToplevelOsrsStretch.VIEWPORT_TRACKER_BACK);
        Root layer = root(ToplevelOsrsStretch.HUD_CONTAINER_BACK);
        Root map = root(ToplevelOsrsStretch.MAP_CONTAINER);
        Root inv = root(ToplevelOsrsStretch.SIDE_MENU);
        Root chat = root(ToplevelOsrsStretch.CHAT_CONTAINER);
        Frame f = layout.update();
        assertTrue(f.outsideHud);
        assertEquals(Mode.NATIVE_CLASSIC, f.mode);
        assertEquals(1355, f.width);
        assertEquals(891, f.height);
        size(classic.world, 1148, 755);
        size(back, 1355, 891);
        // The game's own windows stay clear of the inventory and chat, which hang over the scene.
        size(layer, 1103, 723);
        assertSame(f, layout.update());
        verify(classic.vp, times(1)).revalidate();
        verifyNoInteractions(map.widget, inv.widget, chat.widget);
        verify(client, never()).getWidget(ToplevelOsrsStretch.MINIMAP);
        layout.release();
        assertEquals(1, classic.world.wm);
        assertEquals(1, back.hm);
        assertEquals(1, layer.hm);
    }

    @Test public void modernEndsAtTheInventoryAndKeepsBothRowsUnderGameControl()
    {
        Root vp = modern();
        Root front = root(ToplevelPreEoc.VIEWPORT_TRACKER_FRONT);
        Root layer = root(ToplevelPreEoc.HUD_CONTAINER_FRONT);
        Root side = root(ToplevelPreEoc.SIDE_CONTAINER);
        Root tabs = root(ToplevelPreEoc.SIDE_MOVABLE_LAYER);
        Root other = root(ToplevelPreEoc.SIDE_STATIC_LAYER);
        Frame f = layout.update();
        assertTrue(f.outsideHud);
        assertEquals(Mode.MODERN, f.mode);
        size(vp, 1148, 755);
        size(layer, 1148, 723);
        size(front, 1355, 891);
        assertEquals(204 + SceneClip.EDGE, f.width - vp.width);
        // Force the logical game width under the native two-row breakpoint.
        Canvas canvas = new Canvas();
        canvas.setSize(3294, 2016);
        when(client.getCanvas()).thenReturn(canvas);
        Frame stretched = layout.update();
        assertTrue(stretched.width < 949);
        size(vp, stretched.width - 207, stretched.height - 136);
        size(front, stretched.width, stretched.height);
        verifyNoInteractions(side.widget, tabs.widget, other.widget);
        verify(client, never()).setStretchedEnabled(anyBoolean());
        verify(client, never()).setScalingFactor(anyInt());
        outside = false;
        layout.invalidate();
        Frame fixed = layout.update();
        assertTrue(fixed.outsideHud);
        assertEquals(765, fixed.width);
        assertEquals(503, fixed.height);
        size(vp, 558, 335);
        size(layer, 558, 335);
        size(front, 765, 503);
        assertArrayEquals(new int[]{561, 168, 204, 263}, new int[]{side.left, side.top, side.width, side.height});
        verifyNoInteractions(tabs.widget, other.widget);
        layout.release();
        assertEquals(1, vp.wm);
        assertEquals(1, layer.hm);
        assertEquals(1, front.wm);
        assertEquals(1, side.wm);
    }

    @Test public void switchingRestoresFixedArtThenHandsItBackToNativeClassic()
    {
        Root mask = root(ToplevelOsrsStretch.MINIMAP);
        mask.sprite = 77;
        outside = false;
        layout.update();
        assertNotEquals(77, mask.sprite);
        sizeAtFixedOffset();
        outside = true;
        layout.invalidate();
        layout.update();
        assertEquals(77, mask.sprite);
        size(classic.world, 1148, 755);
        Root vp = modern();
        layout.update();
        assertEquals(1, classic.world.hm);
        size(vp, 1148, 755);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        layout.update();
        assertEquals(1, vp.hm);
        size(classic.world, 1148, 755);
        outside = false;
        layout.invalidate();
        layout.update();
        sizeAtFixedOffset();
        layout.release();
        assertEquals(77, mask.sprite);
    }

    private void sizeAtFixedOffset()
    {
        assertEquals(4, classic.world.left);
        assertEquals(4, classic.world.top);
        assertEquals(512, classic.world.width);
        assertEquals(334, classic.world.height);
    }

    private void minimize()
    {
        root(ToplevelPreEoc.CHAT_CONTAINER);
        root(Chatbox.CONTROLS);
        Root area = root(Chatbox.CHATAREA), prompt = root(Chatbox.MES_LAYER);
        when(area.widget.isSelfHidden()).thenReturn(true);
        when(prompt.widget.isSelfHidden()).thenReturn(true);
        when(client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(1337);
    }

    private void checkTrim(Frame f, int height)
    {
        BufferedImage image = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try
        {
            new MarginOverlay(() -> f, () -> client, layout::expanded, layout::tallScene).render(g);
        }
        finally
        {
            g.dispose();
        }
        for (int x : new int[]{f.x, f.x + f.sceneWidth - 1})
        {
            assertEquals(0, image.getRGB(x, f.y + height - 1));
            assertEquals(0xff211b16, image.getRGB(x, f.y + height));
            assertNotEquals(0, image.getRGB(x, f.y + height + 3));
        }
        assertEquals(0xff211b16, image.getRGB(f.x + f.sceneWidth, f.y + height - 1));
    }

    @Test public void modernFoldMovesHudAndTrimTogetherWithoutReframingOrMovingTheTabs()
    {
        outside = false;
        Root world = modern(), back = root(ToplevelPreEoc.HUD_CONTAINER_BACK);
        Root front = root(ToplevelPreEoc.HUD_CONTAINER_FRONT), tracker = root(ToplevelPreEoc.VIEWPORT_TRACKER_FRONT);
        Frame f = layout.update();
        size(world, 558, 335);
        checkTrim(f, 335);
        minimize();
        for (int i = 0; i < 2; i++)
        {
            assertSame(f, layout.update());
            assertTrue(layout.tallScene());
            size(world, 558, 503);
            size(front, 513, 477);
            size(back, 558, 503);
            size(tracker, 765, 503);
        }
        checkTrim(f, 503);
        checkControls(f);
        verify(world.widget, times(2)).revalidate();
        when(client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(0);
        assertSame(f, layout.update());
        size(world, 558, 335);
        checkTrim(f, 335);
        verify(client).runScript(904, ToplevelPreEoc.CONTROL, 1131);
        verify(client, never()).setVarcIntValue(anyInt(), anyInt());
        verify(client.getWidget(Chatbox.CONTROLS), never()).revalidate();
        verify(client.getWidget(Chatbox.CHATAREA), never()).setHidden(anyBoolean());
    }

    @Test public void modernBankRepairsEachClippingParentWithoutResizingTheGame()
    {
        outside = false;
        Root world = modern();
        minimize();
        root(ToplevelPreEoc.VIEWPORT_TRACKER_FRONT);
        Root hud = root(ToplevelPreEoc.HUD_CONTAINER_FRONT);
        Root modal = root(ToplevelPreEoc.MAINMODAL);
        Root layer = root(Bankmain.INFINITE);
        Root bank = root(Bankmain.UNIVERSE);
        when(bank.widget.getParentId()).thenReturn(Bankmain.INFINITE);
        when(bank.widget.getOnLoadListener()).thenReturn(new Object[]{ScriptID.BANKMAIN_INIT});
        root(Bankmain.ITEMS);
        root(Bankmain.SCROLLBAR);
        Frame f = layout.update();
        assertTrue(layout.expanded());
        clearInvocations(client);
        for (Root reset : new Root[]{hud, modal, layer})
        {
            reset.height = 169;
            assertSame(f, layout.repairAfterTick());
            size(reset, 513, 477);
            size(world, 558, 503);
            assertTrue(layout.expanded());
            assertSame(f, layout.repairAfterTick());
        }
        verify(client, never()).runScript(904, ToplevelPreEoc.CONTROL, 1131);
        verify(client, times(2)).runScript(839, Bankmain.UNIVERSE, Bankmain.INFINITE,
            Integer.MIN_VALUE, Integer.MIN_VALUE, Bankmain.SCROLLBAR, Bankmain.ITEMS);
        verify(client.getWidget(Chatbox.CONTROLS), never()).revalidate();
    }

    @Test public void promptsDialogueAndIncompleteChatKeepTheStandardArea()
    {
        outside = false;
        Root world = modern();
        minimize();
        layout.update();
        size(world, 558, 503);
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(1);
        layout.update();
        size(world, 558, 335);
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0);
        when(client.getWidget(Chatbox.MES_LAYER).isSelfHidden()).thenReturn(false);
        layout.update();
        size(world, 558, 335);
        when(client.getWidget(Chatbox.MES_LAYER).isSelfHidden()).thenReturn(true);
        when(client.getWidget(Chatbox.CHATAREA).isSelfHidden()).thenReturn(false);
        layout.update();
        size(world, 558, 335);
        when(client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(1);
        when(client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(0);
        layout.update();
        size(world, 558, 335);
        minimize();
        layout.update();
        size(world, 558, 503);
        when(client.getWidget(Chatbox.CONTROLS)).thenReturn(null);
        layout.update();
        size(world, 558, 335);
    }

    @Test public void modernTransparentChatExtendsTheWorldButKeepsMessagesAndInput()
    {
        outside = false;
        Root world = modern(), front = root(ToplevelPreEoc.HUD_CONTAINER_FRONT);
        Root back = root(ToplevelPreEoc.HUD_CONTAINER_BACK);
        Root chat = root(ToplevelPreEoc.CHAT_CONTAINER), buttons = root(Chatbox.CONTROLS);
        Root messages = root(Chatbox.CHATAREA), display = root(Chatbox.CHATDISPLAY);
        Root prompt = root(Chatbox.MES_LAYER), normal = root(Chatbox.MES_LAYER_HIDE);
        when(prompt.widget.isSelfHidden()).thenReturn(true);
        Frame f = layout.update();
        size(world, 558, 335);
        when(client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(1);
        for (int clicks : new int[]{0, 1})
        {
            when(client.getVarbitValue(VarbitID.TRANSPARENT_CHATBOX_BLOCKCLICK)).thenReturn(clicks);
            assertSame(f, layout.update());
            front.height = 169;
            assertSame(f, layout.repairAfterTick());
            size(world, 558, 503);
            size(back, 558, 503);
            size(front, 558, 335);
            checkTrim(f, 503);
            checkControls(f);
        }
        when(client.getVarcIntValue(VarClientID.CRM_OVERLAY_ACTIVE)).thenReturn(1);
        layout.update();
        size(world, 558, 335);
        when(client.getVarcIntValue(VarClientID.CRM_OVERLAY_ACTIVE)).thenReturn(0);
        when(display.widget.isHidden()).thenReturn(true);
        layout.update();
        size(world, 558, 335);
        when(display.widget.isHidden()).thenReturn(false);
        when(normal.widget.isSelfHidden()).thenReturn(true);
        layout.update();
        size(world, 558, 335);
        when(normal.widget.isSelfHidden()).thenReturn(false);
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(1);
        layout.update();
        size(world, 558, 335);
        when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0);
        layout.update();
        size(world, 558, 503);
        when(client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(0);
        layout.update();
        size(world, 558, 335);
        for (Root slot : new Root[]{messages, chat, buttons})
        {
            verify(slot.widget, never()).setHidden(anyBoolean());
            verify(slot.widget, never()).revalidate();
            verify(slot.widget, never()).setNoClickThrough(anyBoolean());
            verify(slot.widget, never()).setNoScrollThrough(anyBoolean());
        }
        verify(client, never()).setVarbit(anyInt(), anyInt());
        verify(client, never()).setVarcIntValue(anyInt(), anyInt());
    }

    @Test public void switchingToClearViewOrDisablingReleasesTheExpandedScene()
    {
        Root world = modern();
        minimize();
        outside = false;
        layout.update();
        size(world, 558, 503);
        outside = true;
        layout.invalidate();
        layout.update();
        assertFalse(layout.tallScene());
        size(world, 1148, 755);
        outside = false;
        layout.invalidate();
        layout.update();
        size(world, 558, 503);
        layout.release();
        assertFalse(layout.tallScene());
        assertEquals(1, world.hm);
    }

    @Test public void lostOrReplacedViewportCannotKeepAnInvisibleInputRegion()
    {
        Root vp = modern();
        Frame f = layout.update();
        assertNotNull(f);
        when(client.getWidget(ToplevelPreEoc.VIEWPORT)).thenReturn(null);
        assertNull(layout.update());
        assertEquals(1, vp.wm);
        Root replacement = root(ToplevelPreEoc.VIEWPORT);
        when(replacement.widget.getParentId()).thenReturn(ToplevelOsrsStretch.GAMEFRAME);
        assertNull(layout.update());
        verify(replacement.widget, never()).revalidate();
    }

    @Test public void chatMapInventoryAndBottomRowRemainClickable()
    {
        modern();
        checkControls(layout.update());
        outside = false;
        layout.invalidate();
        checkControls(layout.update());
    }

    private void checkControls(Frame f)
    {
        MarginInput guard = new MarginInput(() -> f, () -> false);
        for(int[] p : new int[][]{{20, f.height-40}, {f.width-80, 70}, {f.width-30, f.height-130},
            {f.width-428, f.height-20}, {f.width-1, f.height-1}, {0, 0}})
        {
            MouseEvent click = new MouseEvent(new Canvas(), MouseEvent.MOUSE_PRESSED, 0, 0,
                f.x+p[0], f.y+p[1], 1, false, MouseEvent.BUTTON1);
            assertFalse(guard.mousePressed(click).isConsumed());
        }
    }
}

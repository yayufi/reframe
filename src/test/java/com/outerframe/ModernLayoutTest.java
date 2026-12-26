package com.outerframe;

import java.awt.Dimension;

import com.outerframe.LayoutTest.Root;
import com.outerframe.LayoutTest.Scene;
import com.outerframe.Frame.Mode;
import java.awt.Canvas;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.InterfaceID.ToplevelPreEoc;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Model the roots and resize calls. The OSRS scripts themselves run only in game. */
public class ModernLayoutTest
{
    private final Scene classic = new Scene();
    private final Client client = classic.client;
    private final Root game = new Root(false);
    private final Root control = new Root(true);
    private final Root scene = new Root(false);
    private OuterFrameConfig.FrameStyle style = OuterFrameConfig.FrameStyle.NATIVE;
    private final ClassicLayout layout = new ClassicLayout(client, new OuterFrameConfig()
    {
        @Override public FrameStyle frameStyle() { return style; }
        @Override public Preset preset() { return Preset.MEDIUM; }
        @Override public Dimension gameSize() { return GameSize.fromPercent(ScalePlan.request(this)); }
        @Override public boolean keepClassicRatio() { return true; }
    });

    @Before public void modern()
    {
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        when(client.getWidget(ToplevelPreEoc.GAMEFRAME)).thenReturn(game.widget);
        when(client.getWidget(ToplevelPreEoc.CONTROL)).thenReturn(control.widget);
        when(client.getWidget(ToplevelPreEoc.VIEWPORT)).thenReturn(scene.widget);
        when(scene.widget.getParentId()).thenReturn(ToplevelPreEoc.GAMEFRAME);
        when(control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1131});
    }

    private static void fitted(Frame f, Root root)
    {
        assertEquals(f.x, root.left);
        assertEquals(f.y, root.top);
        assertEquals(f.width, root.width);
        assertEquals(f.height, root.height);
        assertEquals(0, root.wm);
        assertEquals(0, root.hm);
    }

    @Test public void modernChangesOnlyTheRootsAndKeepsTheNativeViewportAndClickMasks()
    {
        Frame f = layout.update();
        assertEquals(Mode.FRAMED_MODERN, f.mode);
        assertTrue(f.width > 765 && f.height > 503);
        fitted(f, game);
        fitted(f, control);
        assertSame(f, layout.update());
        assertFalse(layout.tallScene());
        assertFalse(layout.expanded());
        assertFalse(layout.chatTab(true));
        verify(client).runScript(904, ToplevelPreEoc.CONTROL, 1131);
        verify(client, never()).getWidget(intThat(id -> id != ToplevelPreEoc.CONTROL
            && id != ToplevelPreEoc.GAMEFRAME && id != ToplevelPreEoc.VIEWPORT));
        verify(scene.widget).getParentId();
        verifyNoMoreInteractions(scene.widget);
    }

    @Test public void offOrDisableRestoresNativeBoundsAndResizesOnlyOnce()
    {
        assertNotNull(layout.update());
        layout.release();
        layout.release();
        assertEquals(1647, game.width);
        assertEquals(1008, control.height);
        assertEquals(1, game.wm);
        assertEquals(1, control.hm);
        assertEquals(1, control.xm);
        assertEquals(0, game.xm);
        verify(client, times(2)).runScript(904, ToplevelPreEoc.CONTROL, 1131);
    }

    @Test public void everyModernStyleRepairsEitherRootBeforeTheNextRender()
    {
        for (OuterFrameConfig.FrameStyle next : OuterFrameConfig.FrameStyle.values())
        {
            if (next == OuterFrameConfig.FrameStyle.OFF) continue;
            style = next;
            layout.invalidate();
            Frame f = layout.update();
            assertNotNull(f);
            clearInvocations(client);
            for (Root reset : new Root[]{game, control})
            {
                reset.width = f.canvasWidth;
                reset.height = f.canvasHeight;
                assertSame(f, layout.repairAfterTick());
                fitted(f, game);
                fitted(f, control);
                assertSame(f, layout.repairAfterTick());
            }
            verify(client, times(2)).runScript(904, ToplevelPreEoc.CONTROL, 1131);
        }
    }

    @Test public void switchingAtConstantCanvasSizeRestoresTheOldRootsWithoutRunningDetachedScripts()
    {
        Frame first = layout.update();
        style = OuterFrameConfig.FrameStyle.FIXED_STYLE;
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        Frame fixed = layout.update();
        assertEquals(Mode.CLASSIC, fixed.mode);
        assertEquals(765, fixed.width);
        assertEquals(512, classic.world.width);
        assertEquals(1, game.wm);
        assertEquals(1, control.hm);
        style = OuterFrameConfig.FrameStyle.NATIVE;
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        Frame again = layout.update();
        assertEquals(first.width, again.width);
        assertEquals(Mode.FRAMED_MODERN, again.mode);
        fitted(again, game);
        assertEquals(1, classic.game.wm);
        assertEquals(1, classic.world.wm);
        verify(client, times(2)).runScript(904, ToplevelPreEoc.CONTROL, 1131);
        verify(client).runScript(904, ToplevelOsrsStretch.CONTROL, 1130);
    }

    @Test public void partialModernLoadCannotLeakItsSizeIntoClassic()
    {
        when(client.getWidget(ToplevelPreEoc.VIEWPORT)).thenReturn(null, scene.widget);
        assertNull(layout.update());
        style = OuterFrameConfig.FrameStyle.FIXED_STYLE;
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        Frame f = layout.update();
        assertEquals(Mode.CLASSIC, f.mode);
        assertEquals(765, f.width);
        verify(game.widget, never()).revalidate();
        verify(client, never()).runScript(904, ToplevelPreEoc.CONTROL, 1131);
    }

    @Test public void unknownScriptParentOrRevisionLeavesModernAlone()
    {
        when(control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1130});
        assertNull(layout.update());
        layout.invalidate();
        when(control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1131});
        when(scene.widget.getParentId()).thenReturn(ToplevelOsrsStretch.GAMEFRAME);
        assertNull(layout.update());
        layout.invalidate();
        when(scene.widget.getParentId()).thenReturn(ToplevelPreEoc.GAMEFRAME);
        when(client.getRevision()).thenReturn(242);
        assertNull(layout.update());
        verify(game.widget, never()).revalidate();
        verify(control.widget, never()).revalidate();
        verify(client, never()).runScript(any(Object[].class));
    }

    @Test public void resizeAndStretchedDisplayChangesRefitBothRoots()
    {
        Canvas display = new Canvas();
        display.setSize(1647, 1008);
        when(client.getCanvas()).thenReturn(display);
        Frame initial = layout.update();
        display.setSize(2059, 1260);
        Frame next = layout.update();
        assertTrue(next.width < initial.width && next.height < initial.height);
        fitted(next, game);
        fitted(next, control);
        when(client.getCanvasWidth()).thenReturn(1600);
        Frame resized = layout.update();
        fitted(resized, game);
        fitted(resized, control);
        verify(client, never()).setStretchedEnabled(anyBoolean());
        verify(client, never()).setScalingFactor(anyInt());
    }

    @Test public void restoredOnInterfaceReplacementAndLogin()
    {
        assertNotNull(layout.update());
        when(client.getGameState()).thenReturn(GameState.LOADING);
        assertNull(layout.update());
        assertEquals(0, game.wm);
        Root replacement = new Root(false);
        when(client.getWidget(ToplevelPreEoc.GAMEFRAME)).thenReturn(replacement.widget);
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        fitted(layout.update(), replacement);
        assertEquals(1, game.wm);
        when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
        assertNull(layout.update());
        assertEquals(1, replacement.wm);
        assertEquals(1, control.hm);
        verify(client, times(2)).runScript(904, ToplevelPreEoc.CONTROL, 1131);
    }

    @Test public void previewReservesModernControlSpaceAndOnlyClassicChangesArtwork()
    {
        Root mask = new Root(false), side = new Root(false);
        mask.sprite = 61;
        side.sprite = 62;
        when(client.getWidget(ToplevelOsrsStretch.MINIMAP)).thenReturn(mask.widget);
        when(client.getWidget(ToplevelOsrsStretch.SIDE_BACKGROUND)).thenReturn(side.widget);
        style = OuterFrameConfig.FrameStyle.FIXED_STYLE;
        Frame preview = layout.update();
        assertTrue(layout.fixedStyle());
        assertEquals(Mode.FRAMED_MODERN, preview.mode);
        assertEquals(777, preview.width);
        assertEquals(527, preview.height);
        assertTrue(preview.outsideHud);
        assertTrue(preview.panels.clearViewPanel);
        assertEquals(516, scene.width);
        assertEquals(359, scene.height);
        verify(client, never()).getWidget(intThat(id -> id != ToplevelPreEoc.CONTROL
            && id != ToplevelPreEoc.GAMEFRAME && id != ToplevelPreEoc.VIEWPORT
            && id != ToplevelPreEoc.VIEWPORT_TRACKER_FRONT && id != ToplevelPreEoc.VIEWPORT_TRACKER_BACK
            && id != ToplevelPreEoc.HUD_CONTAINER_FRONT && id != ToplevelPreEoc.HUD_CONTAINER_BACK
            && id != InterfaceID.Bankmain.UNIVERSE));
        verifyNoInteractions(mask.widget, side.widget);
        verify(scene.widget).revalidate();
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        Frame fixed = layout.update();
        assertEquals(Mode.CLASSIC, fixed.mode);
        assertFalse(fixed.outsideHud);
        assertNull(fixed.panels);
        assertEquals(1, scene.wm);
        assertEquals(512, classic.world.width);
        assertEquals(334, classic.world.height);
        fitted(fixed, classic.game);
        assertEquals(765, fixed.width);
        assertEquals(503, fixed.height);
        assertEquals(preview.x + 6, fixed.x);
        assertEquals(preview.y + 12, fixed.y);
        assertNotEquals(61, mask.sprite);
        assertNotEquals(62, side.sprite);
        style = OuterFrameConfig.FrameStyle.NATIVE;
        layout.invalidate();
        Frame nativeFrame = layout.update();
        assertEquals(Mode.NATIVE_CLASSIC, nativeFrame.mode);
        assertFalse(layout.fixedStyle());
        assertEquals(61, mask.sprite);
        assertEquals(62, side.sprite);
        assertEquals(1, classic.world.wm);
        assertEquals(1148, nativeFrame.width);
        verify(client, never()).setScalingFactor(anyInt());
    }

    @Test public void nativeClassicAndModernUseIdenticalSizingWithoutTouchingTheScene()
    {
        Frame modern = layout.update();
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        Frame nativeFrame = layout.update();
        assertEquals(Mode.NATIVE_CLASSIC, nativeFrame.mode);
        fitted(modern, classic.game);
        assertFalse(layout.chatTab(true));
        verify(classic.vp, never()).revalidate();
        verify(client, never()).getWidget(ToplevelOsrsStretch.SIDE_MENU);
        verify(client, never()).getWidget(ToplevelOsrsStretch.MAP_CONTAINER);
        verify(client, never()).getWidget(ToplevelOsrsStretch.CHAT_CONTAINER);
        verify(client).runScript(904, ToplevelOsrsStretch.CONTROL, 1130);
    }
}

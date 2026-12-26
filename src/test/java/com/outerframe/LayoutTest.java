package com.outerframe;

import java.awt.Canvas;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.widgets.Widget;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class LayoutTest
{
    @Test
    public void nativePresetAndScreenshotGeometry()
    {
        OuterFrameConfig cfg = new OuterFrameConfig() {};
        assertEquals(100, ScalePlan.request(cfg));
        Frame f = Frame.fit(1647, 1008, 0, 0);
        assertEquals(441, f.x);
        assertEquals(252, f.y);
        assertFalse(f.outside(441, 252));
        assertFalse(f.outside(1205, 754));
        assertTrue(f.outside(1206, 754));
        assertTrue(f.outside(441, 755));
        assertTrue(f.outside(440, 252));
        assertTrue(f.outside(441, 251));
    }

    @Test
    public void smallAndExtremeCanvases()
    {
        assertNull(Frame.fit(0, 0, 0, 0));
        assertNull(Frame.fit(1100, 502, 0, 0));
        assertTrue(Frame.fit(765, 503, 0, 0).fillsCanvas());
        for (int w : new int[]{765, 799, 864, 900, 1647, 1920, 3841})
        {
            for (int h : new int[]{503, 544, 600, 1008, 2160})
            {
                for (int d : new int[]{Integer.MIN_VALUE, -60, 0, 10, Integer.MAX_VALUE})
                {
                    Frame f = Frame.fit(w, h, d, d);
                    assertEquals(765, f.width);
                    assertEquals(503, f.height);
                    assertTrue(f.x >= 0 && f.y >= 0 && f.x + f.width <= w && f.y + f.height <= h);
                }
            }
        }
    }

    @Test
    public void blackMarginsLeaveTheEntireGameUntouchedWithAsymmetricOffsets()
    {
        Frame f = Frame.fit(1211, 749, 52, -31);
        BufferedImage img = new BufferedImage(f.canvasWidth, f.canvasHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try
        {
            g.setColor(Color.BLUE);
            g.fillRect(0, 0, f.canvasWidth, f.canvasHeight);
            MarginOverlay overlay = new MarginOverlay(() -> f);
            overlay.setBackground(OuterFrameConfig.Background.BLACK);
            assertNull(overlay.render(g));
            assertEquals(Color.BLUE, g.getColor());
            Rectangle trim = new Rectangle(f.x - 3, f.y - 3, f.width + 6, f.height + 6);
            for (int x = 0; x < f.canvasWidth; x++)
            {
                for (int y = 0; y < f.canvasHeight; y++)
                {
                    if (!f.outside(x, y) || !trim.contains(x, y))
                    {
                        assertEquals((f.outside(x, y) ? Color.BLACK : Color.BLUE).getRGB(), img.getRGB(x, y));
                    }
                }
            }
        }
        finally
        {
            g.dispose();
        }
    }

    private final Canvas source = new Canvas();

    private MouseEvent press(int x, int y, int modifiers, int button)
    {
        return new MouseEvent(source, MouseEvent.MOUSE_PRESSED, 1, modifiers, x, y, 1, false, button);
    }

    @Test
    public void inputGuardLeavesMenusAndReleasesAlone()
    {
        Frame f = Frame.fit(1647, 1008, 0, 0);
        MarginInput guard = new MarginInput(() -> f, () -> false);
        assertFalse(guard.mousePressed(press(f.x, f.y, 0, 1)).isConsumed());
        assertTrue(guard.mousePressed(press(20, 150, 0, 1)).isConsumed());
        assertTrue(guard.mousePressed(press(20, 150, 0, 2)).isConsumed());
        assertTrue(guard.mousePressed(press(20, 150, 0, 3)).isConsumed());
        assertFalse(guard.mousePressed(press(20, 150, MouseEvent.SHIFT_DOWN_MASK, 3)).isConsumed());
        assertFalse(guard.mouseReleased(new MouseEvent(source, MouseEvent.MOUSE_RELEASED,
            2, 0, 20, 150, 1, false, 1)).isConsumed());
        assertTrue(guard.mouseWheelMoved(new MouseWheelEvent(source, MouseEvent.MOUSE_WHEEL,
            2, 0, 20, 150, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, 1)).isConsumed());
        assertFalse(new MarginInput(() -> f, () -> true).mousePressed(press(20, 150, 0, 1)).isConsumed());
        assertFalse(new MarginInput(() -> null, () -> false).mousePressed(press(20, 150, 0, 1)).isConsumed());
    }

    // A small stateful model of the two root widgets. Does not implement the game scripts.
    static final class Root
    {
        final Widget widget = mock(Widget.class);
        int x, y, w, h, xm, ym, wm = 1, hm = 1;
        int left, top, width, height, sprite;

        Root(boolean centered)
        {
            xm = ym = centered ? 1 : 0;
            when(widget.getSpriteId()).thenAnswer(i -> sprite);
            when(widget.setSpriteId(anyInt())).thenAnswer(i -> {sprite = i.getArgument(0); return widget;});
            when(widget.getOriginalX()).thenAnswer(i -> x);
            when(widget.getOriginalY()).thenAnswer(i -> y);
            when(widget.getOriginalWidth()).thenAnswer(i -> w);
            when(widget.getOriginalHeight()).thenAnswer(i -> h);
            when(widget.getRelativeX()).thenAnswer(i -> left);
            when(widget.getRelativeY()).thenAnswer(i -> top);
            when(widget.getWidth()).thenAnswer(i -> width);
            when(widget.getHeight()).thenAnswer(i -> height);
            when(widget.getXPositionMode()).thenAnswer(i -> xm);
            when(widget.getYPositionMode()).thenAnswer(i -> ym);
            when(widget.getWidthMode()).thenAnswer(i -> wm);
            when(widget.getHeightMode()).thenAnswer(i -> hm);
            when(widget.setOriginalX(anyInt())).thenAnswer(i -> {x = i.getArgument(0); return widget;});
            when(widget.setOriginalY(anyInt())).thenAnswer(i -> {y = i.getArgument(0); return widget;});
            when(widget.setOriginalWidth(anyInt())).thenAnswer(i -> {w = i.getArgument(0); return widget;});
            when(widget.setOriginalHeight(anyInt())).thenAnswer(i -> {h = i.getArgument(0); return widget;});
            when(widget.setXPositionMode(anyInt())).thenAnswer(i -> {xm = i.getArgument(0); return widget;});
            when(widget.setYPositionMode(anyInt())).thenAnswer(i -> {ym = i.getArgument(0); return widget;});
            when(widget.setWidthMode(anyInt())).thenAnswer(i -> {wm = i.getArgument(0); return widget;});
            when(widget.setHeightMode(anyInt())).thenAnswer(i -> {hm = i.getArgument(0); return widget;});
            doAnswer(i -> {
                left = x; top = y; width = wm == 1 ? 1647 - w : w; height = hm == 1 ? 1008 - h : h;
                return null;
            }).when(widget).revalidate();
        }
    }

    static final class Scene
    {
        final Client client = mock(Client.class);
        final Root game = new Root(false);
        final Root control = new Root(true);
        final Root world = new Root(false);
        final Widget vp = world.widget;
        final ClassicLayout layout = new ClassicLayout(client, new OuterFrameConfig() {
            @Override public FrameStyle frameStyle() { return FrameStyle.FIXED_STYLE; }
        });

        Scene()
        {
            when(client.getRevision()).thenReturn(243);
            when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
            when(client.isResized()).thenReturn(true);
            when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
            when(client.getCanvasWidth()).thenReturn(1647);
            when(client.getCanvasHeight()).thenReturn(1008);
            when(client.getWidget(ToplevelOsrsStretch.GAMEFRAME)).thenReturn(game.widget);
            when(client.getWidget(ToplevelOsrsStretch.CONTROL)).thenReturn(control.widget);
            when(client.getWidget(ToplevelOsrsStretch.VIEWPORT)).thenReturn(vp);
            when(vp.getParentId()).thenReturn(ToplevelOsrsStretch.GAMEFRAME);
            when(control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1130});
        }
    }

    @Test
    public void offsetsMoveImmediatelyFromTheCenteredFrame()
    {
        Scene scene = new Scene();
        OuterFrameConfig cfg = mock(OuterFrameConfig.class);
        when(cfg.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.FIXED_STYLE);
        ClassicLayout layout = new ClassicLayout(scene.client, cfg);
        Frame fitted = layout.update();
        assertEquals(252, fitted.y);
        for (int offset : new int[]{-1, -2, -3, 0, 1, 2, 3, 0})
        {
            when(cfg.dy()).thenReturn(offset);
            layout.invalidate();
            Frame moved = layout.update();
            assertEquals(fitted.y + offset, moved.y);
            assertEquals(moved.y, scene.game.top);
            assertEquals(moved.y, scene.control.top);
            assertSame(moved, layout.update());
        }
    }

    @Test
    public void offsetsUseTheLogicalCanvasWhenStretched()
    {
        Scene scene = new Scene();
        Canvas display = new Canvas();
        display.setSize(1647, 1008);
        when(scene.client.getCanvas()).thenReturn(display);
        when(scene.client.getCanvasWidth()).thenReturn(1497);
        when(scene.client.getCanvasHeight()).thenReturn(916);
        OuterFrameConfig cfg = mock(OuterFrameConfig.class);
        when(cfg.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.FIXED_STYLE);
        when(cfg.dy()).thenReturn(-2);
        ClassicLayout layout = new ClassicLayout(scene.client, cfg);
        Frame original = layout.update();
        assertEquals(366, original.x);
        assertEquals(204, original.y);
        assertSame(original, layout.update());
    }

    @Test
    public void repairUsesOnlyTheActiveClassicFrame()
    {
        for (OuterFrameConfig.FrameStyle style : OuterFrameConfig.FrameStyle.values())
        {
            if (style == OuterFrameConfig.FrameStyle.OFF) continue;
            Scene s = new Scene();
            ClassicLayout layout = new ClassicLayout(s.client, new OuterFrameConfig() {
                @Override public FrameStyle frameStyle() { return style; }
            });
            assertNull(layout.repairAfterTick());
            Frame f = layout.update();
            assertNotNull(f);
            clearInvocations(s.client);
            s.game.width = f.canvasWidth;
            s.control.height = f.canvasHeight;
            assertSame(f, layout.repairAfterTick());
            assertEquals(f.width, s.game.width);
            assertEquals(f.height, s.control.height);
            assertSame(f, layout.repairAfterTick());
            verify(s.client).runScript(904, ToplevelOsrsStretch.CONTROL, 1130);
            layout.release();
            assertNull(layout.repairAfterTick());
            assertEquals(1, s.game.wm);
        }
    }

    @Test
    public void leaveTransitionalBoundsForTheNextPaint()
    {
        Scene s = new Scene();
        Frame f = s.layout.update();
        clearInvocations(s.client);
        s.game.width = f.canvasWidth;
        when(s.client.getGameState()).thenReturn(GameState.LOADING);
        assertSame(f, s.layout.repairAfterTick());
        when(s.client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(s.client.getCanvasHeight()).thenReturn(800);
        assertSame(f, s.layout.repairAfterTick());
        when(s.client.getCanvasHeight()).thenReturn(f.canvasHeight);
        when(s.client.isResized()).thenReturn(false);
        assertSame(f, s.layout.repairAfterTick());
        when(s.client.isResized()).thenReturn(true);
        Widget other = mock(Widget.class);
        when(s.client.getWidget(ToplevelOsrsStretch.CONTROL)).thenReturn(other);
        assertSame(f, s.layout.repairAfterTick());
        when(s.client.getWidget(ToplevelOsrsStretch.CONTROL)).thenReturn(s.control.widget);
        s.layout.invalidate();
        assertSame(f, s.layout.repairAfterTick());
        verify(s.client, never()).runScript(any(Object[].class));
        assertEquals(f.canvasWidth, s.game.width);
        assertEquals(f.width, s.layout.update().width);
        assertEquals(f.width, s.game.width);
    }

    @Test
    public void failedEarlyResizeUsesNormalUpdateProtectionAndDoesNotRetry()
    {
        Scene s = new Scene();
        when(s.client.getRevision()).thenReturn(251);
        assertNotNull(s.layout.update());
        clearInvocations(s.client);
        doThrow(new IllegalStateException("changed")).when(s.client).runScript(any(Object[].class));
        s.game.width = 1647;
        assertNull(s.layout.repairAfterTick());
        assertTrue(s.layout.pausedByUpdate());
        assertNull(s.layout.repairAfterTick());
        assertNull(s.layout.update());
        verify(s.client).runScript(any(Object[].class));
        assertEquals(1, s.game.wm);
    }

    @Test
    public void olderRevisionLeavesWidgetsAlone()
    {
        for (int revision : new int[]{0, 200, 242})
        {
            Scene s = new Scene();
            when(s.client.getRevision()).thenReturn(revision);
            assertNull(s.layout.update());
            assertNull(s.layout.update());
            assertFalse(s.layout.pausedByUpdate());
            verify(s.client, never()).getWidget(anyInt());
            verify(s.game.widget, never()).revalidate();
            verify(s.control.widget, never()).revalidate();
            verify(s.client, never()).runScript(any(Object[].class));
        }
    }

    @Test
    public void newerRevisionRunsWhileTheInterfaceStillMatches()
    {
        Scene s = new Scene();
        when(s.client.getRevision()).thenReturn(251);
        Frame f = s.layout.update();
        assertNotNull(f);
        assertSame(f, s.layout.update());
        assertFalse(s.layout.pausedByUpdate());
        verify(s.client, times(1)).runScript(904, ToplevelOsrsStretch.CONTROL, 1130);
        // Turning it off must still hand the native layout back.
        s.layout.release();
        assertEquals(1, s.game.wm);
        assertEquals(1, s.control.hm);
        verify(s.client, times(2)).runScript(904, ToplevelOsrsStretch.CONTROL, 1130);
    }

    @Test
    public void newerRevisionWithAChangedInterfacePausesWithoutTouchingIt()
    {
        Scene s = new Scene();
        when(s.client.getRevision()).thenReturn(251);
        when(s.control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1130, 7});
        assertNull(s.layout.update());
        assertNull(s.layout.update());
        assertTrue(s.layout.pausedByUpdate());
        verify(s.game.widget, never()).revalidate();
        verify(s.client, never()).runScript(any(Object[].class));
        // The same failure on the checked revision isn't a game update.
        when(s.client.getRevision()).thenReturn(243);
        assertFalse(s.layout.pausedByUpdate());
    }

    @Test
    public void newerRevisionWithAFailingScriptRestoresTheBounds()
    {
        Scene s = new Scene();
        when(s.client.getRevision()).thenReturn(251);
        doThrow(new IllegalStateException("changed")).when(s.client).runScript(any(Object[].class));
        assertNull(s.layout.update());
        assertTrue(s.layout.pausedByUpdate());
        assertEquals(1, s.game.wm);
        assertEquals(1, s.control.hm);
        // Recovery restores the bounds without running the failed script again.
        verify(s.client, times(1)).runScript(any(Object[].class));
        clearInvocations(s.client);
        assertNull(s.layout.update());
        verify(s.client, never()).runScript(any(Object[].class));
        // A retry that works must hand the native layout back as usual.
        doNothing().when(s.client).runScript(any(Object[].class));
        s.layout.invalidate();
        assertNotNull(s.layout.update());
        s.layout.release();
        verify(s.client, times(2)).runScript(904, ToplevelOsrsStretch.CONTROL, 1130);
    }

    @Test
    public void newerRevisionReportsAnInterfaceThatNeverLoads()
    {
        for (int part = 0; part < 4; part++)
        {
            Scene s = new Scene();
            when(s.client.getRevision()).thenReturn(251);
            when(s.client.getTickCount()).thenReturn(100);
            if (part == 0) when(s.client.getWidget(ToplevelOsrsStretch.GAMEFRAME)).thenReturn(null);
            if (part == 1) when(s.client.getWidget(ToplevelOsrsStretch.CONTROL)).thenReturn(null);
            if (part == 2) when(s.client.getWidget(ToplevelOsrsStretch.VIEWPORT)).thenReturn(null);
            if (part == 3) when(s.control.widget.getOnLoadListener()).thenReturn(null);
            assertNull(s.layout.update());
            assertFalse(s.layout.pausedByUpdate());
            when(s.client.getTickCount()).thenReturn(109);
            // Crossing a region reloads the layout, but doesn't restart the wait.
            s.layout.invalidate();
            assertNull(s.layout.update());
            assertFalse(s.layout.pausedByUpdate());
            when(s.client.getTickCount()).thenReturn(110);
            assertTrue(s.layout.pausedByUpdate());
            when(s.client.getRevision()).thenReturn(243);
            assertFalse(s.layout.pausedByUpdate());
            when(s.client.getRevision()).thenReturn(251);
            verify(s.game.widget, never()).revalidate();
            verify(s.client, never()).runScript(any(Object[].class));
            // An interface that turns up late still gets its frame.
            when(s.client.getWidget(ToplevelOsrsStretch.GAMEFRAME)).thenReturn(s.game.widget);
            when(s.client.getWidget(ToplevelOsrsStretch.CONTROL)).thenReturn(s.control.widget);
            when(s.client.getWidget(ToplevelOsrsStretch.VIEWPORT)).thenReturn(s.vp);
            when(s.control.widget.getOnLoadListener()).thenReturn(new Object[]{901, -2147483645, 1130});
            assertNotNull(s.layout.update());
            assertFalse(s.layout.pausedByUpdate());
        }
    }

    @Test
    public void hiddenInterfaceIsNotReportedAsAGameUpdate()
    {
        Scene s = new Scene();
        when(s.client.getRevision()).thenReturn(251);
        when(s.game.widget.isHidden()).thenReturn(true);
        assertNull(s.layout.update());
        when(s.client.getTickCount()).thenReturn(500);
        assertNull(s.layout.update());
        assertFalse(s.layout.pausedByUpdate());
    }

    @Test
    public void changingRevisionRestoresBoundsWithoutCallingUnknownScripts()
    {
        Scene s = new Scene();
        assertNotNull(s.layout.update());
        clearInvocations(s.client);
        when(s.client.getRevision()).thenReturn(242);
        assertNull(s.layout.update());
        assertEquals(1, s.game.wm);
        assertEquals(1, s.control.hm);
        verify(s.client, never()).runScript(any(Object[].class));
    }

    @Test
    public void noResizeChurnAndRestoreOnDisable()
    {
        Scene s = new Scene();
        Frame first = s.layout.update();
        assertEquals(441, first.x);
        assertEquals(252, first.y);
        assertSame(first, s.layout.update());
        verify(s.client, times(1)).runScript(904, ToplevelOsrsStretch.CONTROL, 1130);
        assertEquals(765, s.game.width);
        assertEquals(503, s.control.height);
        s.layout.release();
        s.layout.release();
        assertEquals(1, s.game.wm);
        assertEquals(1, s.control.hm);
        assertEquals(1, s.control.xm);
        assertEquals(0, s.game.xm);
        assertEquals(0, s.control.x);
        assertEquals(1647, s.game.width);
        verify(s.client, times(2)).runScript(904, ToplevelOsrsStretch.CONTROL, 1130);
    }

    @Test
    public void sidebarReloadAndModeChanges()
    {
        Scene s = new Scene();
        assertNotNull(s.layout.update());
        when(s.client.getCanvasWidth()).thenReturn(1920);
        assertEquals(577, s.layout.update().x);
        when(s.client.getGameState()).thenReturn(GameState.LOADING);
        assertNull(s.layout.update());
        when(s.client.getGameState()).thenReturn(GameState.LOGGED_IN);
        assertNotNull(s.layout.update());
        Root replacement = new Root(false);
        when(s.client.getWidget(ToplevelOsrsStretch.GAMEFRAME)).thenReturn(replacement.widget);
        assertNotNull(s.layout.update());
        assertEquals(1, s.game.wm);
        assertEquals(0, replacement.wm);
        when(s.client.isResized()).thenReturn(false);
        assertNull(s.layout.update());
        assertEquals(1, replacement.wm);
        assertEquals(1, s.control.xm);
    }

    @Test
    public void incompatibleInterfaceAndFixedModeAreLeftAlone()
    {
        Scene s = new Scene();
        when(s.client.isResized()).thenReturn(false);
        assertNull(s.layout.update());
        when(s.client.isResized()).thenReturn(true);
        when(s.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        assertNull(s.layout.update());
        when(s.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        when(s.control.widget.getOnLoadListener()).thenReturn(new Object[]{901, 1, 1234});
        assertNull(s.layout.update());
        verify(s.game.widget, never()).setOriginalWidth(anyInt());
    }

    @Test
    public void partialWidgetLoadDoesNotDisableLaterFrames()
    {
        Scene s = new Scene();
        when(s.client.getWidget(ToplevelOsrsStretch.VIEWPORT)).thenReturn(null, s.vp);
        assertNull(s.layout.update());
        assertNotNull(s.layout.update());
    }

    @Test
    public void changedSettingsAndRewrittenRootsAreReapplied()
    {
        Scene s = new Scene();
        OuterFrameConfig cfg = mock(OuterFrameConfig.class);
        when(cfg.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.FIXED_STYLE);
        when(cfg.preset()).thenReturn(OuterFrameConfig.Preset.ROOMY);
        ClassicLayout custom = new ClassicLayout(s.client, cfg);
        assertEquals(765, custom.update().width);
        s.game.w = 1234;
        assertEquals(765, custom.update().width);
        assertEquals(765, s.game.w);
        when(cfg.preset()).thenReturn(OuterFrameConfig.Preset.CUSTOM);
        when(cfg.percent()).thenReturn(180);
        when(cfg.dx()).thenReturn(50);
        custom.invalidate();
        assertEquals(491, custom.update().x);
        assertEquals(503, s.game.height);
        when(s.client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
        assertNull(custom.update());
        assertEquals(1, s.game.wm);
    }
}
